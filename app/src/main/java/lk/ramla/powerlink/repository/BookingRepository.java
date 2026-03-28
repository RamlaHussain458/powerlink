package lk.ramla.powerlink.repository;

import android.content.Context;
import android.util.Log;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import lk.ramla.powerlink.database.BookingDatabaseHelper;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.Resource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * BookingRepository — updated to dual-write Firestore + SQLite.
 *
 * Every Firestore snapshot is also synced to the local SQLite database via
 * BookingDatabaseHelper so the app satisfies the SQLite requirement and
 * users see cached bookings instantly even with no internet.
 *
 * Flow:
 *   1. Snapshot arrives from Firestore real-time listener.
 *   2. List is posted to LiveData (UI updates).
 *   3. List is synced to SQLite on a background thread (non-blocking).
 *   4. On next cold launch with no internet, the ViewModel can read from
 *      SQLite directly (see getUserBookingsCached / getProviderBookingsCached).
 */
public class BookingRepository {

    private static final String TAG = "BookingRepo";

    private static BookingRepository instance;
    private final FirebaseFirestore    db;
    private final BookingDatabaseHelper sqliteDb;

    private ListenerRegistration userBookingsListener;
    private ListenerRegistration providerBookingsListener;

    private BookingRepository(Context context) {
        db       = FirebaseFirestore.getInstance();
        sqliteDb = BookingDatabaseHelper.getInstance(context);
    }

    public static synchronized BookingRepository getInstance(Context context) {
        if (instance == null) instance = new BookingRepository(context.getApplicationContext());
        return instance;
    }

    // Keep no-arg getInstance for callers that already have an instance
    public static synchronized BookingRepository getInstance() {
        if (instance == null) throw new IllegalStateException(
                "Call getInstance(Context) first");
        return instance;
    }

    // ── Create ────────────────────────────────────────────────────────────

    public void createBooking(Booking booking, MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        String bookingId = UUID.randomUUID().toString();
        booking.setBookingId(bookingId);
        booking.setCreatedAt(Timestamp.now());
        db.collection("bookings").document(bookingId).set(booking)
                .addOnSuccessListener(unused -> {
                    // Also write to SQLite immediately
                    new Thread(() -> sqliteDb.upsertBooking(booking)).start();
                    result.setValue(Resource.success(true));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    // ── Real-time user bookings ───────────────────────────────────────────

    public void listenUserBookings(String userId,
                                   MutableLiveData<Resource<List<Booking>>> result) {
        removeUserBookingsListener();
        result.setValue(Resource.loading(null));

        // Serve SQLite cache instantly while Firestore loads
        new Thread(() -> {
            List<Booking> cached = sqliteDb.getUserBookings(userId);
            if (!cached.isEmpty()) {
                result.postValue(Resource.success(cached));
            }
        }).start();

        userBookingsListener = db.collection("bookings")
                .whereEqualTo("userId", userId)
                .addSnapshotListener((querySnapshot, error) -> {
                    if (error != null) {
                        result.setValue(Resource.error(error.getMessage(), null));
                        return;
                    }
                    List<Booking> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (QueryDocumentSnapshot doc : querySnapshot) {
                            list.add(doc.toObject(Booking.class));
                        }
                    }
                    result.setValue(Resource.success(list));
                    // Sync to SQLite in background
                    new Thread(() -> sqliteDb.syncBookings(userId, list)).start();
                });
    }

    public void removeUserBookingsListener() {
        if (userBookingsListener != null) {
            userBookingsListener.remove();
            userBookingsListener = null;
        }
    }

    // ── Real-time provider bookings ───────────────────────────────────────

    public void listenProviderBookings(String providerId,
                                       MutableLiveData<Resource<List<Booking>>> result) {
        removeProviderBookingsListener();
        result.setValue(Resource.loading(null));

        // Serve SQLite cache instantly
        new Thread(() -> {
            List<Booking> cached = sqliteDb.getProviderBookings(providerId);
            if (!cached.isEmpty()) {
                result.postValue(Resource.success(cached));
            }
        }).start();

        providerBookingsListener = db.collection("bookings")
                .whereEqualTo("providerId", providerId)
                .addSnapshotListener((querySnapshot, error) -> {
                    if (error != null) {
                        result.setValue(Resource.error(error.getMessage(), null));
                        return;
                    }
                    List<Booking> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (QueryDocumentSnapshot doc : querySnapshot) {
                            list.add(doc.toObject(Booking.class));
                        }
                    }
                    result.setValue(Resource.success(list));
                    new Thread(() -> sqliteDb.syncBookings(providerId, list)).start();
                });
    }

    public void removeProviderBookingsListener() {
        if (providerBookingsListener != null) {
            providerBookingsListener.remove();
            providerBookingsListener = null;
        }
    }

    // ── SQLite-only reads (offline fallback) ──────────────────────────────

    public List<Booking> getUserBookingsCached(String userId) {
        return sqliteDb.getUserBookings(userId);
    }

    public List<Booking> getProviderBookingsCached(String providerId) {
        return sqliteDb.getProviderBookings(providerId);
    }

    // ── Legacy one-shot methods ───────────────────────────────────────────

    public void getUserBookings(String userId,
                                MutableLiveData<Resource<List<Booking>>> result) {
        db.collection("bookings").whereEqualTo("userId", userId).get()
                .addOnSuccessListener(query -> {
                    List<Booking> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) list.add(doc.toObject(Booking.class));
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderBookings(String providerId,
                                    MutableLiveData<Resource<List<Booking>>> result) {
        db.collection("bookings").whereEqualTo("providerId", providerId).get()
                .addOnSuccessListener(query -> {
                    List<Booking> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) list.add(doc.toObject(Booking.class));
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getActiveProviderBookings(String providerId,
                                          MutableLiveData<Resource<Integer>> result) {
        db.collection("bookings")
                .whereEqualTo("providerId", providerId)
                .whereEqualTo("status", "confirmed").get()
                .addOnSuccessListener(query -> result.setValue(Resource.success(query.size())))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void updateBookingStatus(String bookingId, String newStatus,
                                    MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        db.collection("bookings").document(bookingId)
                .update("status", newStatus)
                .addOnSuccessListener(u -> {
                    // Keep SQLite in sync
                    new Thread(() -> sqliteDb.updateStatus(bookingId, newStatus)).start();
                    result.setValue(Resource.success(true));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

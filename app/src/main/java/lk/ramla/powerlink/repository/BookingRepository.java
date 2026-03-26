package lk.ramla.powerlink.repository;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.Resource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * UPDATED BookingRepository.
 *
 * Root fix for the "booking doesn't appear until re-login" bug:
 *
 *   OLD:  .get()  (one-shot fetch — only runs once, misses writes that happen afterwards)
 *   NEW:  .addSnapshotListener()  (real-time — pushes any new/changed document to the UI
 *         immediately without any re-login or manual refresh)
 *
 * The ListenerRegistrations must be removed when the ViewModel is cleared (see
 * BookingViewModel.onCleared()) to avoid memory leaks.
 */
public class BookingRepository {

    private static BookingRepository instance;
    private final FirebaseFirestore db;

    // Hold listener references so they can be cancelled
    private ListenerRegistration userBookingsListener;
    private ListenerRegistration providerBookingsListener;

    private BookingRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public static synchronized BookingRepository getInstance() {
        if (instance == null) instance = new BookingRepository();
        return instance;
    }

    // -------------------------------------------------------------------------
    // Create booking (unchanged)
    // -------------------------------------------------------------------------

    public void createBooking(Booking booking, MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        String bookingId = UUID.randomUUID().toString();
        booking.setBookingId(bookingId);
        booking.setCreatedAt(Timestamp.now());
        db.collection("bookings").document(bookingId).set(booking)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    // -------------------------------------------------------------------------
    // Real-time user bookings  ← THE KEY FIX
    // -------------------------------------------------------------------------

    /**
     * Attaches a real-time snapshot listener for the given user's bookings.
     * Any booking written to Firestore (including ones created in BookingCheckoutActivity)
     * will be pushed to {@code result} immediately — no re-login needed.
     *
     * Call {@link #removeUserBookingsListener()} when the observer is no longer needed.
     */
    public void listenUserBookings(String userId, MutableLiveData<Resource<List<Booking>>> result) {
        // Cancel any previous listener first
        removeUserBookingsListener();

        result.setValue(Resource.loading(null));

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
                            Booking b = doc.toObject(Booking.class);
                            list.add(b);
                        }
                    }
                    result.setValue(Resource.success(list));
                });
    }

    public void removeUserBookingsListener() {
        if (userBookingsListener != null) {
            userBookingsListener.remove();
            userBookingsListener = null;
        }
    }

    // -------------------------------------------------------------------------
    // Real-time provider bookings  ← THE KEY FIX
    // -------------------------------------------------------------------------

    /**
     * Same as above but for the provider side.
     * When a user books, the provider's bookings tab updates in real-time.
     */
    public void listenProviderBookings(String providerId,
                                       MutableLiveData<Resource<List<Booking>>> result) {
        removeProviderBookingsListener();

        result.setValue(Resource.loading(null));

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
                            Booking b = doc.toObject(Booking.class);
                            list.add(b);
                        }
                    }
                    result.setValue(Resource.success(list));
                });
    }

    public void removeProviderBookingsListener() {
        if (providerBookingsListener != null) {
            providerBookingsListener.remove();
            providerBookingsListener = null;
        }
    }

    // -------------------------------------------------------------------------
    // Legacy one-shot methods (kept for any other callers, e.g. dashboard stats)
    // -------------------------------------------------------------------------

    public void getUserBookings(String userId, MutableLiveData<Resource<List<Booking>>> result) {
        db.collection("bookings")
                .whereEqualTo("userId", userId)
                .get()
                .addOnSuccessListener(query -> {
                    List<Booking> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        list.add(doc.toObject(Booking.class));
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderBookings(String providerId,
                                    MutableLiveData<Resource<List<Booking>>> result) {
        db.collection("bookings")
                .whereEqualTo("providerId", providerId)
                .get()
                .addOnSuccessListener(query -> {
                    List<Booking> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        list.add(doc.toObject(Booking.class));
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getActiveProviderBookings(String providerId,
                                          MutableLiveData<Resource<Integer>> result) {
        db.collection("bookings")
                .whereEqualTo("providerId", providerId)
                .whereEqualTo("status", "confirmed")
                .get()
                .addOnSuccessListener(query -> result.setValue(Resource.success(query.size())))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    // -------------------------------------------------------------------------
    // Update booking status (confirm, cancel, delivered, completed)
    // -------------------------------------------------------------------------

    /**
     * Updates the "status" field of a single booking document.
     *
     * Used by:
     *   • Provider → "Mark Delivered"  (newStatus = Constants.BOOKING_DELIVERED)
     *   • Provider → "Confirm Booking" (newStatus = Constants.BOOKING_CONFIRMED)
     *   • User     → "Cancel Booking"  (newStatus = Constants.BOOKING_CANCELLED)
     *
     * A Firestore Cloud Function listens for these changes and sends an
     * FCM push notification to the other party automatically.
     */
    public void updateBookingStatus(String bookingId, String newStatus,
                                    MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        db.collection("bookings").document(bookingId)
                .update("status", newStatus)
                .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

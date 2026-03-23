package lk.ramla.powerlink.repository;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.Resource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class BookingRepository {

    private static BookingRepository instance;
    private final FirebaseFirestore db;

    private BookingRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public static synchronized BookingRepository getInstance() {
        if (instance == null) instance = new BookingRepository();
        return instance;
    }

    public void createBooking(Booking booking, MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        String bookingId = UUID.randomUUID().toString();
        booking.setBookingId(bookingId);
        booking.setCreatedAt(Timestamp.now());
        db.collection("bookings").document(bookingId).set(booking)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getUserBookings(String userId, MutableLiveData<Resource<List<Booking>>> result) {
        db.collection("bookings")
                .whereEqualTo("userId", userId)
                .get()
                .addOnSuccessListener(query -> {
                    List<Booking> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Booking b = doc.toObject(Booking.class);
                        list.add(b);
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderBookings(String providerId, MutableLiveData<Resource<List<Booking>>> result) {
        db.collection("bookings")
                .whereEqualTo("providerId", providerId)
                .get()
                .addOnSuccessListener(query -> {
                    List<Booking> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Booking b = doc.toObject(Booking.class);
                        list.add(b);
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getActiveProviderBookings(String providerId, MutableLiveData<Resource<Integer>> result) {
        db.collection("bookings")
                .whereEqualTo("providerId", providerId)
                .whereEqualTo("status", "confirmed")
                .get()
                .addOnSuccessListener(query -> result.setValue(Resource.success(query.size())))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

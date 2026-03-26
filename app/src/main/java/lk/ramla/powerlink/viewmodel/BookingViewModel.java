package lk.ramla.powerlink.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.repository.BookingRepository;
import lk.ramla.powerlink.utils.Resource;

import java.util.List;

/**
 * UPDATED BookingViewModel.
 *
 * loadUserBookings / loadProviderBookings now call the REAL-TIME listener variants
 * in BookingRepository. This means:
 *
 *   → When a user taps "Book Now" and pays → the booking appears in UserBookingsFragment
 *     instantly (no logout/login required).
 *   → Provider's Bookings tab also updates in real-time.
 *
 * Listeners are released in onCleared() to avoid memory leaks.
 */
public class BookingViewModel extends AndroidViewModel {

    private final BookingRepository repository;

    public final MutableLiveData<Resource<Boolean>>       bookingResult      = new MutableLiveData<>();
    public final MutableLiveData<Resource<Boolean>>       statusUpdateResult = new MutableLiveData<>();
    public final MutableLiveData<Resource<List<Booking>>> userBookings       = new MutableLiveData<>();
    public final MutableLiveData<Resource<List<Booking>>> providerBookings   = new MutableLiveData<>();

    public BookingViewModel(@NonNull Application application) {
        super(application);
        repository = BookingRepository.getInstance();
    }

    public void createBooking(Booking booking) {
        repository.createBooking(booking, bookingResult);
    }

    /**
     * Start real-time listening for a user's bookings.
     * The UI will be updated automatically whenever Firestore changes.
     */
    public void loadUserBookings(String userId) {
        repository.listenUserBookings(userId, userBookings);
    }

    /**
     * Start real-time listening for a provider's bookings.
     */
    public void loadProviderBookings(String providerId) {
        repository.listenProviderBookings(providerId, providerBookings);
    }

    /**
     * Update the status of a booking (e.g. delivered, confirmed, cancelled).
     * Observe {@link #statusUpdateResult} for success/error feedback.
     */
    public void updateBookingStatus(String bookingId, String newStatus) {
        repository.updateBookingStatus(bookingId, newStatus, statusUpdateResult);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        // Remove Firestore listeners to avoid callbacks after ViewModel is destroyed
        repository.removeUserBookingsListener();
        repository.removeProviderBookingsListener();
    }
}

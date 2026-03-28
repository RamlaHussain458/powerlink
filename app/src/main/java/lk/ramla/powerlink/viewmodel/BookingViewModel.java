package lk.ramla.powerlink.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.repository.BookingRepository;
import lk.ramla.powerlink.utils.Resource;

import java.util.List;

public class BookingViewModel extends AndroidViewModel {

    private final BookingRepository repository;

    public final MutableLiveData<Resource<Boolean>>       bookingResult      = new MutableLiveData<>();
    public final MutableLiveData<Resource<Boolean>>       statusUpdateResult = new MutableLiveData<>();
    public final MutableLiveData<Resource<List<Booking>>> userBookings       = new MutableLiveData<>();
    public final MutableLiveData<Resource<List<Booking>>> providerBookings   = new MutableLiveData<>();

    public BookingViewModel(@NonNull Application application) {
        super(application);
        // Pass context so BookingRepository can initialise SQLite
        repository = BookingRepository.getInstance(application);
    }

    public void createBooking(Booking booking) {
        repository.createBooking(booking, bookingResult);
    }

    public void loadUserBookings(String userId) {
        repository.listenUserBookings(userId, userBookings);
    }

    public void loadProviderBookings(String providerId) {
        repository.listenProviderBookings(providerId, providerBookings);
    }

    public void updateBookingStatus(String bookingId, String newStatus) {
        repository.updateBookingStatus(bookingId, newStatus, statusUpdateResult);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        repository.removeUserBookingsListener();
        repository.removeProviderBookingsListener();
    }
}

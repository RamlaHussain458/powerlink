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
    public MutableLiveData<Resource<Boolean>> bookingResult = new MutableLiveData<>();
    public MutableLiveData<Resource<List<Booking>>> userBookings = new MutableLiveData<>();
    public MutableLiveData<Resource<List<Booking>>> providerBookings = new MutableLiveData<>();

    public BookingViewModel(@NonNull Application application) {
        super(application);
        repository = BookingRepository.getInstance();
    }

    public void createBooking(Booking booking) {
        repository.createBooking(booking, bookingResult);
    }

    public void loadUserBookings(String userId) {
        repository.getUserBookings(userId, userBookings);
    }

    public void loadProviderBookings(String providerId) {
        repository.getProviderBookings(providerId, providerBookings);
    }
}

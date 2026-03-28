package lk.ramla.powerlink.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.repository.BookingRepository;
import lk.ramla.powerlink.repository.EquipmentRepository;
import lk.ramla.powerlink.repository.ProviderRepository;
import lk.ramla.powerlink.utils.Resource;

import java.util.List;

public class ProviderViewModel extends AndroidViewModel {

    private final ProviderRepository  providerRepository;
    private final BookingRepository   bookingRepository;
    private final EquipmentRepository equipmentRepository;

    public MutableLiveData<Resource<List<Provider>>> approvedProviders  = new MutableLiveData<>();
    public MutableLiveData<Resource<Provider>>       providerDetail      = new MutableLiveData<>();
    public MutableLiveData<Resource<Integer>>        activeBookingCount  = new MutableLiveData<>();
    public MutableLiveData<Resource<Boolean>>        updateResult        = new MutableLiveData<>();
    // FIX: separate LiveData for location updates so the profile save and
    //      location save don't share the same observer and trigger duplicate toasts.
    public MutableLiveData<Resource<Boolean>>        locationUpdateResult = new MutableLiveData<>();

    public ProviderViewModel(@NonNull Application application) {
        super(application);
        providerRepository  = ProviderRepository.getInstance(application);
        bookingRepository   = BookingRepository.getInstance(application);
        equipmentRepository = EquipmentRepository.getInstance();
    }

    public void loadApprovedProviders() {
        providerRepository.getApprovedProviders(approvedProviders);
    }

    public void loadProviderById(String uid) {
        providerRepository.getProviderById(uid, providerDetail);
    }

    public void loadActiveBookingCount(String providerId) {
        bookingRepository.getActiveProviderBookings(providerId, activeBookingCount);
    }

    public void updateProfile(String uid, String name, String businessName,
                              String location, android.net.Uri imageUri) {
        providerRepository.updateProviderProfile(uid, name, businessName, location,
                imageUri, updateResult);
    }

    // FIX: exposes updateProviderLocation from the repository.
    //      Called by ProviderProfileFragment after the user picks a pin on the map.
    public void updateLocation(String uid, double latitude, double longitude, String address) {
        providerRepository.updateProviderLocation(uid, latitude, longitude,
                address, locationUpdateResult);
    }
}
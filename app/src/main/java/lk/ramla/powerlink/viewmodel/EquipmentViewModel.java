package lk.ramla.powerlink.viewmodel;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import java.util.List;

import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.model.EquipmentListing;
import lk.ramla.powerlink.repository.EquipmentRepository;
import lk.ramla.powerlink.utils.Resource;

public class EquipmentViewModel extends AndroidViewModel {

    private final EquipmentRepository repository;

    public final MutableLiveData<Resource<Boolean>> addResult = new MutableLiveData<>();
    public final MutableLiveData<Resource<List<Equipment>>> equipmentList = new MutableLiveData<>();
    public final MutableLiveData<Resource<Boolean>> updateResult = new MutableLiveData<>();
    public final MutableLiveData<Resource<Boolean>> deleteResult = new MutableLiveData<>();
    public final MutableLiveData<Resource<List<EquipmentListing>>> allListings = new MutableLiveData<>();


    private boolean isDashboardViewModel = false;

    public EquipmentViewModel(@NonNull Application application) {
        super(application);
        repository = EquipmentRepository.getInstance();
    }


    public void loadProviderEquipment(String providerId) {
        isDashboardViewModel = true;
        repository.getProviderEquipment(providerId, equipmentList);
    }


    public void loadEquipmentForProvider(String providerId) {
        repository.getEquipmentForProvider(providerId, equipmentList);
    }


    public void loadAllEquipment() {
        repository.getAllListings(allListings);
    }


    public void addEquipment(String providerId, Equipment equipment, Uri imageUri) {
        repository.addEquipment(providerId, equipment, imageUri, addResult);
    }

    public void toggleAvailability(String providerId, String equipmentId, boolean available) {
        repository.updateEquipmentAvailability(providerId, equipmentId, available, updateResult);
    }

    public void updatePrice(String providerId, String equipmentId, double price) {
        repository.updateEquipmentPrice(providerId, equipmentId, price, updateResult);
    }

    public void updateEquipment(String providerId, String equipmentId,
                                String name, String type, double price, String description,
                                Uri imageUri) {
        repository.updateEquipment(providerId, equipmentId, name, type, price,
                description, imageUri, updateResult);
    }

    public void deleteEquipment(String providerId, String equipmentId) {
        repository.deleteEquipment(providerId, equipmentId, deleteResult);
    }


    @Override
    protected void onCleared() {
        super.onCleared();

        if (isDashboardViewModel) {
            repository.detachProviderEquipmentListener();
        }
    }
}
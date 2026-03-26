package lk.ramla.powerlink.viewmodel;

import android.app.Application;
import android.net.Uri;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.repository.EquipmentRepository;
import lk.ramla.powerlink.utils.Resource;

import java.util.List;

public class EquipmentViewModel extends AndroidViewModel {

    private final EquipmentRepository repository;
    public MutableLiveData<Resource<Boolean>> addResult = new MutableLiveData<>();
    public MutableLiveData<Resource<List<Equipment>>> equipmentList = new MutableLiveData<>();
    public MutableLiveData<Resource<Boolean>> updateResult = new MutableLiveData<>();
    public MutableLiveData<Resource<Boolean>> deleteResult = new MutableLiveData<>();

    public EquipmentViewModel(@NonNull Application application) {
        super(application);
        repository = EquipmentRepository.getInstance();
    }

    public void addEquipment(String providerId, Equipment equipment, Uri imageUri) {
        repository.addEquipment(providerId, equipment, imageUri, addResult);
    }

    public void loadProviderEquipment(String providerId) {
        repository.getProviderEquipment(providerId, equipmentList);
    }

    public void loadEquipmentForProvider(String providerId) {
        repository.getEquipmentForProvider(providerId, equipmentList);
    }

    public void toggleAvailability(String providerId, String equipmentId, boolean available) {
        repository.updateEquipmentAvailability(providerId, equipmentId, available, updateResult);
    }

    public void updatePrice(String providerId, String equipmentId, double price) {
        repository.updateEquipmentPrice(providerId, equipmentId, price, updateResult);
    }

    public void deleteEquipment(String providerId, String equipmentId) {
        repository.deleteEquipment(providerId, equipmentId, deleteResult);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        // Remove Firestore real-time listener to avoid callbacks after ViewModel is destroyed
        repository.removeProviderEquipmentListener();
    }
}

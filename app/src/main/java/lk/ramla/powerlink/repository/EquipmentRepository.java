package lk.ramla.powerlink.repository;

import android.net.Uri;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.utils.Resource;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class EquipmentRepository {

    private static EquipmentRepository instance;
    private final FirebaseFirestore db;
    private final FirebaseStorage storage;

    private EquipmentRepository() {
        db = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();
    }

    public static synchronized EquipmentRepository getInstance() {
        if (instance == null) instance = new EquipmentRepository();
        return instance;
    }

    public void addEquipment(String providerId, Equipment equipment, Uri imageUri,
                             MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        if (imageUri != null) {
            String fileName = "equipment/" + providerId + "/" + UUID.randomUUID().toString();
            StorageReference ref = storage.getReference().child(fileName);
            ref.putFile(imageUri)
                    .addOnSuccessListener(taskSnapshot -> ref.getDownloadUrl()
                            .addOnSuccessListener(uri -> {
                                equipment.setImageUrl(uri.toString());
                                saveEquipmentToFirestore(providerId, equipment, result);
                            })
                            .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null))))
                    .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
        } else {
            saveEquipmentToFirestore(providerId, equipment, result);
        }
    }

    private void saveEquipmentToFirestore(String providerId, Equipment equipment,
                                          MutableLiveData<Resource<Boolean>> result) {
        String equipmentId = UUID.randomUUID().toString();
        equipment.setEquipmentId(equipmentId);
        equipment.setProviderId(providerId);
        equipment.setCreatedAt(Timestamp.now());
        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .set(equipment)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderEquipment(String providerId, MutableLiveData<Resource<List<Equipment>>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment").get()
                .addOnSuccessListener(query -> {
                    List<Equipment> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Equipment e = doc.toObject(Equipment.class);
                        list.add(e);
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void updateEquipmentAvailability(String providerId, String equipmentId, boolean available,
                                            MutableLiveData<Resource<Boolean>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .update("available", available)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void updateEquipmentPrice(String providerId, String equipmentId, double price,
                                     MutableLiveData<Resource<Boolean>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .update("pricePerDay", price)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void deleteEquipment(String providerId, String equipmentId,
                                MutableLiveData<Resource<Boolean>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .delete()
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getEquipmentForProvider(String providerId, MutableLiveData<Resource<List<Equipment>>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment")
                .whereEqualTo("available", true)
                .get()
                .addOnSuccessListener(query -> {
                    List<Equipment> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Equipment e = doc.toObject(Equipment.class);
                        list.add(e);
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

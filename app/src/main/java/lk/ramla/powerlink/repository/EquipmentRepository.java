package lk.ramla.powerlink.repository;

import android.net.Uri;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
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

    private ListenerRegistration providerEquipmentListener;
    private String activeListenerProviderId;
    private MutableLiveData<Resource<List<Equipment>>> activeEquipmentLiveData;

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
            String fileName = "equipment/" + providerId + "/" + UUID.randomUUID();
            StorageReference ref = storage.getReference().child(fileName);
            ref.putFile(imageUri)
                    .addOnSuccessListener(snap -> ref.getDownloadUrl()
                            .addOnSuccessListener(uri -> {
                                equipment.setImageUrl(uri.toString());
                                saveEquipmentToFirestore(providerId, equipment, result);
                            })
                            .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null))))
                    .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null)));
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
                .addOnSuccessListener(u -> result.postValue(Resource.success(true)))
                .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null)));
    }


    public void getProviderEquipment(String providerId,
                                     MutableLiveData<Resource<List<Equipment>>> liveData) {
        if (providerEquipmentListener != null && providerId.equals(activeListenerProviderId)) {
            activeEquipmentLiveData = liveData;
            return;
        }
        detachProviderEquipmentListener();
        activeListenerProviderId = providerId;
        activeEquipmentLiveData = liveData;
        liveData.setValue(Resource.loading(null));

        providerEquipmentListener = db.collection("providers").document(providerId)
                .collection("equipment")
                .addSnapshotListener((querySnapshot, error) -> {
                    MutableLiveData<Resource<List<Equipment>>> target = activeEquipmentLiveData;
                    if (target == null) return;
                    if (error != null) {
                        target.postValue(Resource.error(error.getMessage(), null));
                        return;
                    }
                    List<Equipment> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (QueryDocumentSnapshot doc : querySnapshot) {
                            list.add(doc.toObject(Equipment.class));
                        }
                    }
                    target.postValue(Resource.success(list));
                });
    }


    public void detachProviderEquipmentListener() {
        if (providerEquipmentListener != null) {
            providerEquipmentListener.remove();
            providerEquipmentListener = null;
        }
        activeListenerProviderId = null;
        activeEquipmentLiveData = null;
    }


    public void updateEquipmentAvailability(String providerId, String equipmentId, boolean available,
                                            MutableLiveData<Resource<Boolean>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .update("available", available)
                .addOnSuccessListener(u -> result.postValue(Resource.success(true)))
                .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null)));
    }


    public void updateEquipmentPrice(String providerId, String equipmentId, double price,
                                     MutableLiveData<Resource<Boolean>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .update("pricePerDay", price)
                .addOnSuccessListener(u -> result.postValue(Resource.success(true)))
                .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null)));
    }


    public void deleteEquipment(String providerId, String equipmentId,
                                MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        db.collection("bookings")
                .whereEqualTo("equipmentId", equipmentId)
                .whereEqualTo("status", "confirmed")
                .get()
                .addOnSuccessListener(query -> {
                    if (!query.isEmpty()) {
                        // Active booking exists — mark unavailable instead.
                        db.collection("providers").document(providerId)
                                .collection("equipment").document(equipmentId)
                                .update("available", false)
                                .addOnSuccessListener(u -> result.postValue(Resource.error(
                                        "Equipment has an active booking. " +
                                                "It's been marked unavailable — " +
                                                "you can delete it once the booking is completed.",
                                        null)))
                                .addOnFailureListener(e -> result.postValue(
                                        Resource.error(e.getMessage(), null)));
                    } else {
                        db.collection("providers").document(providerId)
                                .collection("equipment").document(equipmentId)
                                .delete()
                                .addOnSuccessListener(u -> result.postValue(Resource.success(true)))
                                .addOnFailureListener(e -> result.postValue(
                                        Resource.error(e.getMessage(), null)));
                    }
                })
                .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null)));
    }


    public void updateEquipment(String providerId, String equipmentId,
                                String name, String type, double price, String description,
                                Uri imageUri,
                                MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        if (imageUri != null) {
            String fileName = "equipment/" + providerId + "/" + equipmentId + ".jpg";
            StorageReference ref = storage.getReference().child(fileName);
            ref.putFile(imageUri)
                    .addOnSuccessListener(snap -> ref.getDownloadUrl()
                            .addOnSuccessListener(uri -> saveEquipmentUpdate(
                                    providerId, equipmentId, name, type,
                                    price, description, uri.toString(), result))
                            .addOnFailureListener(e -> result.postValue(
                                    Resource.error(e.getMessage(), null))))
                    .addOnFailureListener(e -> result.postValue(
                            Resource.error(e.getMessage(), null)));
        } else {
            saveEquipmentUpdate(providerId, equipmentId, name, type, price, description, null, result);
        }
    }

    private void saveEquipmentUpdate(String providerId, String equipmentId,
                                     String name, String type, double price, String description,
                                     String imageUrl, MutableLiveData<Resource<Boolean>> result) {
        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put("name", name);
        updates.put("type", type);
        updates.put("pricePerDay", price);
        updates.put("description", description);
        if (imageUrl != null) updates.put("imageUrl", imageUrl);

        db.collection("providers").document(providerId)
                .collection("equipment").document(equipmentId)
                .update(updates)
                .addOnSuccessListener(u -> result.postValue(Resource.success(true)))
                .addOnFailureListener(e -> result.postValue(Resource.error(e.getMessage(), null)));
    }


    public void getEquipmentForProvider(String providerId,
                                        MutableLiveData<Resource<List<Equipment>>> result) {
        db.collection("providers").document(providerId)
                .collection("equipment")
                .whereEqualTo("available", true)
                .get()
                .addOnSuccessListener(query -> {
                    List<Equipment> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        list.add(doc.toObject(Equipment.class));
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}
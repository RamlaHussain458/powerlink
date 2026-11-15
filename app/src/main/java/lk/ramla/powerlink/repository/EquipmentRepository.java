package lk.ramla.powerlink.repository;

import android.net.Uri;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.model.EquipmentListing;
import lk.ramla.powerlink.utils.Resource;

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


    /**
     * Flat list of every AVAILABLE equipment item across all APPROVED providers
     * (not grouped by provider). Uses a collection-group query on "equipment" with no
     * filters, so no extra Firestore index is needed; filtering happens here.
     */
    public void getAllListings(MutableLiveData<Resource<List<EquipmentListing>>> result) {
        result.setValue(Resource.loading(null));
        db.collection("providers")
                .whereEqualTo("status", "approved")
                .get()
                .addOnSuccessListener(providerSnap -> {
                    java.util.Map<String, String> approved = new java.util.HashMap<>();
                    for (QueryDocumentSnapshot p : providerSnap) {
                        String name = p.getString("businessName");
                        approved.put(p.getId(), name != null ? name : "");
                    }
                    db.collectionGroup("equipment")
                            .get()
                            .addOnSuccessListener(eqSnap -> {
                                List<EquipmentListing> list = new ArrayList<>();
                                for (QueryDocumentSnapshot doc : eqSnap) {
                                    Equipment e = doc.toObject(Equipment.class);
                                    if (e.getEquipmentId() == null) e.setEquipmentId(doc.getId());
                                    if (e.getProviderId() == null
                                            && doc.getReference().getParent().getParent() != null) {
                                        e.setProviderId(doc.getReference().getParent().getParent().getId());
                                    }
                                    if (!e.isAvailable()) continue;
                                    String providerName = approved.get(e.getProviderId());
                                    if (providerName == null) continue; // provider not approved
                                    list.add(new EquipmentListing(e, providerName));
                                }
                                java.util.Collections.sort(list, (a, b) -> {
                                    Timestamp ta = a.getEquipment().getCreatedAt();
                                    Timestamp tb = b.getEquipment().getCreatedAt();
                                    if (ta == null && tb == null) return 0;
                                    if (ta == null) return 1;
                                    if (tb == null) return -1;
                                    return tb.compareTo(ta);
                                });
                                result.setValue(Resource.success(list));
                            })
                            .addOnFailureListener(e ->
                                    result.setValue(Resource.error(e.getMessage(), null)));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

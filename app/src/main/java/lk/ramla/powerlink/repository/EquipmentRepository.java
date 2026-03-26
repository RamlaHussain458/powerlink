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

    // Real-time listener reference so it can be cancelled
    private ListenerRegistration providerEquipmentListener;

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

    /**
     * Attaches a real-time snapshot listener for the provider's equipment.
     * The RecyclerView and equipment count update immediately when equipment
     * is added, deleted, or toggled — no screen switch needed.
     * Call {@link #removeProviderEquipmentListener()} when the ViewModel is cleared.
     */
    public void getProviderEquipment(String providerId, MutableLiveData<Resource<List<Equipment>>> result) {
        removeProviderEquipmentListener();

        result.setValue(Resource.loading(null));

        providerEquipmentListener = db.collection("providers").document(providerId)
                .collection("equipment")
                .addSnapshotListener((querySnapshot, error) -> {
                    if (error != null) {
                        result.setValue(Resource.error(error.getMessage(), null));
                        return;
                    }
                    List<Equipment> list = new ArrayList<>();
                    if (querySnapshot != null) {
                        for (QueryDocumentSnapshot doc : querySnapshot) {
                            Equipment e = doc.toObject(Equipment.class);
                            list.add(e);
                        }
                    }
                    result.setValue(Resource.success(list));
                });
    }

    public void removeProviderEquipmentListener() {
        if (providerEquipmentListener != null) {
            providerEquipmentListener.remove();
            providerEquipmentListener = null;
        }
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

    /**
     * FIX 3: Safe equipment delete with active-booking guard.
     *
     * Logic:
     *  - If any booking with status "confirmed" exists for this equipment →
     *    automatically mark the equipment as unavailable (available = false)
     *    so no new users can book it, but the existing booking record is preserved.
     *    Result is returned as an error so the UI can show the provider an
     *    explanation ("Equipment marked unavailable — delete once booking is done").
     *
     *  - If no active bookings exist → delete immediately.
     *
     * This solves the case where a provider no longer has the equipment:
     * they can't delete it mid-booking, but it's hidden from users right away.
     * Once the confirmed booking is completed, the provider can delete it.
     */
    public void deleteEquipment(String providerId, String equipmentId,
                                MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));

        // Check for any active (confirmed) bookings on this equipment
        db.collection("bookings")
                .whereEqualTo("equipmentId", equipmentId)
                .whereEqualTo("status", "confirmed")
                .get()
                .addOnSuccessListener(query -> {
                    if (!query.isEmpty()) {
                        // Active bookings exist — mark unavailable instead of deleting,
                        // so new users can't book but the ongoing booking is safe.
                        db.collection("providers").document(providerId)
                                .collection("equipment").document(equipmentId)
                                .update("available", false)
                                .addOnSuccessListener(u ->
                                        // Use error so the UI shows an explanation toast
                                        result.setValue(Resource.error(
                                                "Equipment has an active booking. " +
                                                "It's been marked unavailable — " +
                                                "you can delete it once the booking is completed.",
                                                null)))
                                .addOnFailureListener(e ->
                                        result.setValue(Resource.error(e.getMessage(), null)));
                    } else {
                        // No active bookings — safe to delete permanently
                        db.collection("providers").document(providerId)
                                .collection("equipment").document(equipmentId)
                                .delete()
                                .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                                .addOnFailureListener(e ->
                                        result.setValue(Resource.error(e.getMessage(), null)));
                    }
                })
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

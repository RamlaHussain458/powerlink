package lk.ramla.powerlink.repository;

import android.net.Uri;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.utils.Resource;

import java.util.ArrayList;
import java.util.List;

public class ProviderRepository {

    private static ProviderRepository instance;
    private final FirebaseFirestore db;
    private final FirebaseStorage storage;

    private ProviderRepository() {
        db = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();
    }

    public static synchronized ProviderRepository getInstance() {
        if (instance == null) instance = new ProviderRepository();
        return instance;
    }

    public void getApprovedProviders(MutableLiveData<Resource<List<Provider>>> result) {
        db.collection("providers")
                .whereEqualTo("status", "approved")
                .get()
                .addOnSuccessListener(query -> {
                    List<Provider> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Provider p = doc.toObject(Provider.class);
                        list.add(p);
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderById(String uid, MutableLiveData<Resource<Provider>> result) {
        db.collection("providers").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Provider p = doc.toObject(Provider.class);
                        result.setValue(Resource.success(p));
                    } else {
                        result.setValue(Resource.error("Provider not found", null));
                    }
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    // Bug fix #4: accept an optional imageUri — upload it first if present, then update Firestore
    public void updateProviderProfile(String uid, String name, String businessName, String location,
                                      Uri imageUri, MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        if (imageUri != null) {
            // Use the uid as the filename so it always overwrites the old profile pic
            StorageReference ref = storage.getReference()
                    .child("provider_profiles/" + uid + ".jpg");
            ref.putFile(imageUri)
                    .addOnSuccessListener(snap -> ref.getDownloadUrl()
                            .addOnSuccessListener(uri ->
                                    saveProviderFields(uid, name, businessName, location, uri.toString(), result))
                            .addOnFailureListener(e -> result.setValue(Resource.error(
                                    "Failed to get image URL: " + e.getMessage(), null))))
                    .addOnFailureListener(e -> result.setValue(Resource.error(
                            "Image upload failed: " + e.getMessage(), null)));
        } else {
            saveProviderFields(uid, name, businessName, location, null, result);
        }
    }

    private void saveProviderFields(String uid, String name, String businessName, String location,
                                    String imageUrl, MutableLiveData<Resource<Boolean>> result) {
        com.google.firebase.firestore.DocumentReference ref = db.collection("providers").document(uid);
        if (imageUrl != null) {
            ref.update("name", name, "businessName", businessName, "location", location,
                            "profileImageUrl", imageUrl)
                    .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                    .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
        } else {
            ref.update("name", name, "businessName", businessName, "location", location)
                    .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                    .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
        }
    }
}

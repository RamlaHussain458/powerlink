package lk.ramla.powerlink.repository;

import android.content.Context;
import android.net.Uri;
import android.util.Log;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.utils.DocumentUploader;
import lk.ramla.powerlink.utils.OfflineCacheManager;
import lk.ramla.powerlink.utils.Resource;
import lk.ramla.powerlink.utils.SessionManager;

public class ProviderRepository {

    private static final String TAG = "ProviderRepo";

    private static ProviderRepository instance;
    private final FirebaseFirestore db;
    private final FirebaseStorage storage;
    private final OfflineCacheManager cache;
    private final SessionManager session;

    private ProviderRepository(Context context) {
        db = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();
        cache = OfflineCacheManager.getInstance(context);
        session = SessionManager.getInstance(context);
    }

    public static synchronized ProviderRepository getInstance(Context context) {
        if (instance == null) instance = new ProviderRepository(context.getApplicationContext());
        return instance;
    }

    public void getApprovedProviders(MutableLiveData<Resource<List<Provider>>> result) {
        result.setValue(Resource.loading(null));

        List<Provider> cached = cache.loadProviders();
        if (!cached.isEmpty()) {
            result.setValue(Resource.success(cached));
        }

        db.collection("providers")
                .whereEqualTo("status", "approved")
                .get()
                .addOnSuccessListener(query -> {
                    List<Provider> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Provider p = doc.toObject(Provider.class);
                        list.add(p);
                    }
                    cache.saveProviders(list);
                    session.stampProviderCache();
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "getApprovedProviders network error", e);
                    if (cached.isEmpty()) {
                        result.setValue(Resource.error(e.getMessage(), null));
                    }
                });
    }


    public void getProviderById(String uid, MutableLiveData<Resource<Provider>> result) {
        Provider cachedProvider = cache.loadProviderDetail(uid);
        if (cachedProvider != null) result.setValue(Resource.success(cachedProvider));

        db.collection("providers").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Provider p = doc.toObject(Provider.class);
                        cache.saveProviderDetail(p);
                        result.setValue(Resource.success(p));
                    } else {
                        if (cachedProvider == null)
                            result.setValue(Resource.error("Provider not found", null));
                    }
                })
                .addOnFailureListener(e -> {
                    if (cachedProvider == null)
                        result.setValue(Resource.error(e.getMessage(), null));
                });
    }


    public void updateProviderProfile(String uid, String name, String businessName, String location,
                                      Uri imageUri, MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        if (imageUri != null) {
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
        Map<String, Object> updates = new HashMap<>();
        updates.put("name", name);
        updates.put("businessName", businessName);
        updates.put("location", location);
        updates.put("address", location);
        if (imageUrl != null) updates.put("profileImageUrl", imageUrl);

        ref.update(updates)
                .addOnSuccessListener(u -> {
                    session.updateUserName(name);
                    result.setValue(Resource.success(true));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void updateProviderLocation(String uid, double latitude, double longitude, String address,
                                       MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));

        Map<String, Object> updates = new HashMap<>();
        updates.put("latitude", latitude);
        updates.put("longitude", longitude);
        updates.put("address", address);
        updates.put("location", address);

        db.collection("providers").document(uid)
                .update(updates)
                .addOnSuccessListener(u -> {
                    cache.clearProviders();
                    result.setValue(Resource.success(true));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }


    /**
     * Adds verification documents for an existing provider (used from the
     * "Pending approval" screen, e.g. providers who registered before document
     * upload existed, or who want to send more proof).
     */
    public void addVerificationDocuments(Context context, String uid, List<Uri> uris,
                                         MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        DocumentUploader.uploadAll(context, uid, uris, new DocumentUploader.Callback() {
            @Override
            public void onSuccess(List<Map<String, Object>> uploadedDocs) {
                com.google.firebase.firestore.DocumentReference providerRef =
                        db.collection("providers").document(uid);
                com.google.firebase.firestore.WriteBatch batch = db.batch();
                for (Map<String, Object> d : uploadedDocs) {
                    batch.set(providerRef.collection(Constants.COLLECTION_VERIFICATION_DOCS)
                            .document((String) d.get("id")), d);
                }
                batch.update(providerRef,
                        "documentsSubmitted", true,
                        "documentCount", com.google.firebase.firestore.FieldValue
                                .increment(uploadedDocs.size()));
                batch.commit()
                        .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                        .addOnFailureListener(e -> {
                            for (Map<String, Object> d : uploadedDocs) {
                                Object path = d.get("storagePath");
                                if (path instanceof String) {
                                    storage.getReference().child((String) path).delete();
                                }
                            }
                            result.setValue(Resource.error(e.getMessage(), null));
                        });
            }

            @Override
            public void onError(String message) {
                result.setValue(Resource.error(message, null));
            }
        });
    }
}

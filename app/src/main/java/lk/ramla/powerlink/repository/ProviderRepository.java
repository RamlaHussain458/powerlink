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
import lk.ramla.powerlink.utils.OfflineCacheManager;
import lk.ramla.powerlink.utils.Resource;
import lk.ramla.powerlink.utils.SessionManager;

/**
 * ProviderRepository — updated (v2)
 * ──────────────────────────────────
 * Adds offline caching via {@link OfflineCacheManager} and
 * {@link SessionManager} for SharedPreferences-backed cache metadata.
 *
 * Cache strategy:
 *   1. Emit cached data immediately so the UI shows something straight away.
 *   2. Fire a Firestore request in the background.
 *   3. On success: update the UI, write to cache, stamp the timestamp.
 *   4. On failure: if fresh cache data was already emitted, stay silent
 *      (the user sees slightly stale data); otherwise emit error.
 *
 * Also adds {@link #updateProviderLocation} to write lat/lng/address to
 * Firestore when the provider uses the LocationPickerActivity.
 */
public class ProviderRepository {

    private static final String TAG = "ProviderRepo";

    private static ProviderRepository instance;
    private final FirebaseFirestore    db;
    private final FirebaseStorage      storage;
    private final OfflineCacheManager  cache;
    private final SessionManager       session;

    private ProviderRepository(Context context) {
        db      = FirebaseFirestore.getInstance();
        storage = FirebaseStorage.getInstance();
        cache   = OfflineCacheManager.getInstance(context);
        session = SessionManager.getInstance(context);
    }

    public static synchronized ProviderRepository getInstance(Context context) {
        if (instance == null) instance = new ProviderRepository(context.getApplicationContext());
        return instance;
    }

    // ── Approved providers list (with offline cache) ──────────────────────

    /**
     * Load the list of approved providers.
     *
     * Immediately emits any cached data so the RecyclerView is populated
     * before the network responds.  A network refresh is always attempted;
     * on success the cache is updated and fresh data is emitted.
     */
    public void getApprovedProviders(MutableLiveData<Resource<List<Provider>>> result) {
        result.setValue(Resource.loading(null));

        // 1 — Serve cached data right away
        List<Provider> cached = cache.loadProviders();
        if (!cached.isEmpty()) {
            result.setValue(Resource.success(cached));
        }

        // 2 — Fetch from Firestore
        db.collection("providers")
                .whereEqualTo("status", "approved")
                .get()
                .addOnSuccessListener(query -> {
                    List<Provider> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Provider p = doc.toObject(Provider.class);
                        list.add(p);
                    }
                    // 3 — Update cache + stamp timestamp
                    cache.saveProviders(list);
                    session.stampProviderCache();
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "getApprovedProviders network error", e);
                    // If we already emitted cached data, don't surface an error
                    if (cached.isEmpty()) {
                        result.setValue(Resource.error(e.getMessage(), null));
                    }
                });
    }

    // ── Single provider (with cache) ──────────────────────────────────────

    public void getProviderById(String uid, MutableLiveData<Resource<Provider>> result) {
        // Serve from cache first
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

    // ── Profile update ────────────────────────────────────────────────────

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
        updates.put("name",         name);
        updates.put("businessName", businessName);
        updates.put("location",     location);
        updates.put("address",      location);
        if (imageUrl != null) updates.put("profileImageUrl", imageUrl);

        ref.update(updates)
                .addOnSuccessListener(u -> {
                    session.updateUserName(name);
                    result.setValue(Resource.success(true));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    // ── Location update (NEW) ─────────────────────────────────────────────

    /**
     * Update a provider's map coordinates and address in Firestore.
     * Called after the provider selects a location in LocationPickerActivity.
     */
    public void updateProviderLocation(String uid, double latitude, double longitude, String address,
                                       MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));

        Map<String, Object> updates = new HashMap<>();
        updates.put("latitude",  latitude);
        updates.put("longitude", longitude);
        updates.put("address",   address);
        updates.put("location",  address); // keep legacy field in sync

        db.collection("providers").document(uid)
                .update(updates)
                .addOnSuccessListener(u -> {
                    // Invalidate the cached provider detail so it refreshes on next load
                    cache.clearProviders();
                    result.setValue(Resource.success(true));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}
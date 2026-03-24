package lk.ramla.powerlink.repository;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.model.User;
import lk.ramla.powerlink.utils.Resource;

import java.util.HashMap;
import java.util.Map;

public class AuthRepository {

    private static AuthRepository instance;
    private final FirebaseAuth firebaseAuth;
    private final FirebaseFirestore db;

    private AuthRepository() {
        firebaseAuth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public static synchronized AuthRepository getInstance() {
        if (instance == null) instance = new AuthRepository();
        return instance;
    }

    // Fix #4: allow the singleton to be cleared on logout so stale Firebase state
    // doesn't persist, and so tests can inject a fresh instance.
    public static synchronized void clearInstance() {
        instance = null;
    }

    public FirebaseUser getCurrentUser() {
        return firebaseAuth.getCurrentUser();
    }

    public void loginWithEmail(String email, String password, MutableLiveData<Resource<FirebaseUser>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> result.setValue(Resource.success(authResult.getUser())))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void registerUser(String name, String email, String phone, String password,
                             MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    String uid = authResult.getUser().getUid();
                    User user = new User(uid, name, email, phone, "", "user", Timestamp.now());
                    db.collection("users").document(uid).set(user)
                            .addOnSuccessListener(unused -> result.setValue(Resource.success("user")))
                            .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void registerProvider(String name, String email, String phone, String businessName,
                                 String password, MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    String uid = authResult.getUser().getUid();
                    Provider provider = new Provider(uid, name, email, phone, businessName, "", "", "pending");
                    provider.setCreatedAt(Timestamp.now());
                    db.collection("providers").document(uid).set(provider)
                            .addOnSuccessListener(unused -> result.setValue(Resource.success("provider")))
                            .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void signInWithCredential(AuthCredential credential, MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    String uid = firebaseUser.getUid();
                    db.collection("users").document(uid).get()
                            .addOnSuccessListener(doc -> {
                                if (!doc.exists()) {
                                    // New Google user — create document
                                    Map<String, Object> userData = new HashMap<>();
                                    userData.put("uid", uid);
                                    userData.put("name", firebaseUser.getDisplayName() != null ? firebaseUser.getDisplayName() : "");
                                    userData.put("email", firebaseUser.getEmail());
                                    userData.put("profileImageUrl", firebaseUser.getPhotoUrl() != null ? firebaseUser.getPhotoUrl().toString() : "");
                                    userData.put("phone", "");
                                    userData.put("role", "user");
                                    userData.put("createdAt", Timestamp.now());
                                    db.collection("users").document(uid).set(userData)
                                            .addOnSuccessListener(unused -> result.setValue(Resource.success("user")))
                                            .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
                                } else {
                                    result.setValue(Resource.success("user"));
                                }
                            })
                            .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void determineUserRole(String uid, MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));

        // Try the Firestore local cache first — this returns instantly and requires no
        // network. If the cache has the document, we navigate immediately. Only if the
        // cache misses do we fall back to a real network fetch. This eliminates the
        // long splash hang when the device has a slow or unavailable connection.
        db.collection("providers").document(uid)
                .get(com.google.firebase.firestore.Source.CACHE)
                .addOnSuccessListener(providerDoc -> {
                    if (providerDoc.exists()) {
                        String status = providerDoc.getString("status");
                        result.setValue(Resource.success("provider:" + status));
                    } else {
                        // Not found in cache as a provider — check users cache
                        db.collection("users").document(uid)
                                .get(com.google.firebase.firestore.Source.CACHE)
                                .addOnSuccessListener(userDoc -> {
                                    if (userDoc.exists()) {
                                        result.setValue(Resource.success("user"));
                                    } else {
                                        // Cache miss entirely — fall back to network
                                        fetchRoleFromNetwork(uid, result);
                                    }
                                })
                                .addOnFailureListener(e -> fetchRoleFromNetwork(uid, result));
                    }
                })
                .addOnFailureListener(e -> fetchRoleFromNetwork(uid, result));
    }

    /** Network fallback for determineUserRole — used when cache misses (first install, cleared data). */
    private void fetchRoleFromNetwork(String uid, MutableLiveData<Resource<String>> result) {
        db.collection("providers").document(uid).get()
                .addOnSuccessListener(providerDoc -> {
                    if (providerDoc.exists()) {
                        String status = providerDoc.getString("status");
                        result.setValue(Resource.success("provider:" + status));
                    } else {
                        db.collection("users").document(uid).get()
                                .addOnSuccessListener(userDoc -> {
                                    if (userDoc.exists()) {
                                        result.setValue(Resource.success("user"));
                                    } else {
                                        result.setValue(Resource.error("User not found", null));
                                    }
                                })
                                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
                    }
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void sendPasswordResetEmail(String email, MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void logout() {
        firebaseAuth.signOut();
        clearInstance(); // Fix #4: reset singleton so next login gets a fresh instance
    }

    /** Clears any stale/expired Firebase Auth session without destroying the repository
     *  singleton. Use this before attempting a fresh sign-in on the Login screen. */
    public void signOutSilently() {
        firebaseAuth.signOut();
    }

    public void updateUserProfile(String uid, String name, String phone,
                                  android.net.Uri imageUri,
                                  MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        if (imageUri != null) {
            com.google.firebase.storage.StorageReference ref =
                    com.google.firebase.storage.FirebaseStorage.getInstance()
                            .getReference().child("user_profiles/" + uid + ".jpg");
            ref.putFile(imageUri)
                    .addOnSuccessListener(snap -> ref.getDownloadUrl()
                            .addOnSuccessListener(uri ->
                                    saveUserFields(uid, name, phone, uri.toString(), result))
                            .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null))))
                    .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
        } else {
            saveUserFields(uid, name, phone, null, result);
        }
    }

    private void saveUserFields(String uid, String name, String phone,
                                String imageUrl, MutableLiveData<Resource<Boolean>> result) {
        com.google.firebase.firestore.DocumentReference ref = db.collection("users").document(uid);
        if (imageUrl != null) {
            ref.update("name", name, "phone", phone, "profileImageUrl", imageUrl)
                    .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                    .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
        } else {
            ref.update("name", name, "phone", phone)
                    .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                    .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
        }
    }

    public void getUserData(String uid, MutableLiveData<Resource<User>> result) {
        db.collection("users").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        User user = doc.toObject(User.class);
                        result.setValue(Resource.success(user));
                    } else {
                        result.setValue(Resource.error("User not found", null));
                    }
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderData(String uid, MutableLiveData<Resource<Provider>> result) {
        db.collection("providers").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Provider provider = doc.toObject(Provider.class);
                        result.setValue(Resource.success(provider));
                    } else {
                        result.setValue(Resource.error("Provider not found", null));
                    }
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

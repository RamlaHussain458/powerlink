package lk.ramla.powerlink.repository;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.model.User;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.utils.DocumentUploader;
import lk.ramla.powerlink.utils.Resource;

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

    public static synchronized void clearInstance() {
        instance = null;
    }


    public FirebaseUser getCurrentUser() {
        return firebaseAuth.getCurrentUser();
    }


    public void loginWithEmail(String email, String password,
                               MutableLiveData<Resource<FirebaseUser>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult ->
                        result.setValue(Resource.success(authResult.getUser())))
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }


    public void registerUser(String name, String email, String phone, String password,
                             MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    String uid = authResult.getUser().getUid();
                    User user = new User(uid, name, email, phone, "", "user", Timestamp.now());
                    db.collection("users").document(uid).set(user)
                            .addOnSuccessListener(unused -> {
                                firebaseAuth.signOut();
                                result.setValue(Resource.success("user"));
                            })
                            .addOnFailureListener(e -> {
                                firebaseAuth.signOut();
                                result.setValue(Resource.error(e.getMessage(), null));
                            });
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void registerProvider(String name, String email, String phone,
                                 String businessName, String password,
                                 MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    String uid = authResult.getUser().getUid();
                    Provider provider = new Provider(
                            uid, name, email, phone, businessName, "", "", "pending");
                    provider.setCreatedAt(Timestamp.now());
                    db.collection("providers").document(uid).set(provider)
                            .addOnSuccessListener(unused -> {
                                firebaseAuth.signOut();
                                result.setValue(Resource.success("provider"));
                            })
                            .addOnFailureListener(e -> {
                                firebaseAuth.signOut();
                                result.setValue(Resource.error(e.getMessage(), null));
                            });
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }

    /**
     * Provider registration WITH verification documents.
     * Flow: create auth account -> upload documents -> write provider doc + document
     * records in one batch -> sign out. If anything fails after the account was created,
     * the account (and any uploaded files) are removed so the person can simply retry
     * with the same email.
     */
    public void registerProvider(android.content.Context context,
                                 String name, String email, String phone,
                                 String businessName, String password,
                                 List<android.net.Uri> documents,
                                 MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    String uid = fbUser.getUid();

                    DocumentUploader.uploadAll(context, uid, documents,
                            new DocumentUploader.Callback() {
                                @Override
                                public void onSuccess(List<Map<String, Object>> uploadedDocs) {
                                    Provider provider = new Provider(
                                            uid, name, email, phone, businessName, "", "", "pending");
                                    provider.setCreatedAt(Timestamp.now());
                                    provider.setDocumentsSubmitted(true);
                                    provider.setDocumentCount(uploadedDocs.size());

                                    com.google.firebase.firestore.WriteBatch batch = db.batch();
                                    com.google.firebase.firestore.DocumentReference providerRef =
                                            db.collection("providers").document(uid);
                                    batch.set(providerRef, provider);
                                    for (Map<String, Object> d : uploadedDocs) {
                                        batch.set(providerRef
                                                        .collection(Constants.COLLECTION_VERIFICATION_DOCS)
                                                        .document((String) d.get("id")),
                                                d);
                                    }
                                    batch.commit()
                                            .addOnSuccessListener(unused -> {
                                                firebaseAuth.signOut();
                                                result.setValue(Resource.success("provider"));
                                            })
                                            .addOnFailureListener(e -> {
                                                deleteUploadedFiles(uploadedDocs);
                                                fbUser.delete();
                                                firebaseAuth.signOut();
                                                result.setValue(Resource.error(e.getMessage(), null));
                                            });
                                }

                                @Override
                                public void onError(String message) {
                                    fbUser.delete();
                                    firebaseAuth.signOut();
                                    result.setValue(Resource.error(message, null));
                                }
                            });
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }

    private void deleteUploadedFiles(List<Map<String, Object>> docs) {
        for (Map<String, Object> d : docs) {
            Object path = d.get("storagePath");
            if (path instanceof String) {
                com.google.firebase.storage.FirebaseStorage.getInstance()
                        .getReference().child((String) path).delete();
            }
        }
    }


    public void signInWithCredential(String email, AuthCredential credential,
                                     MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));

        firebaseAuth.fetchSignInMethodsForEmail(email)
                .addOnSuccessListener(signInMethods -> {
                    List<String> methods = signInMethods.getSignInMethods();

                    boolean hasPasswordProvider = methods != null
                            && methods.contains(EmailAuthProvider.EMAIL_PASSWORD_SIGN_IN_METHOD);

                    if (hasPasswordProvider) {
                        result.setValue(Resource.error("NEEDS_LINKING", null));
                    } else {
                        proceedWithGoogleSignIn(credential, result);
                    }
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }

    private void proceedWithGoogleSignIn(AuthCredential credential,
                                         MutableLiveData<Resource<String>> result) {
        firebaseAuth.signInWithCredential(credential)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    String uid = firebaseUser.getUid();

                    // Check providers collection FIRST.
                    db.collection("providers").document(uid).get()
                            .addOnSuccessListener(providerDoc -> {
                                if (providerDoc.exists()) {
                                    String status = providerDoc.getString("status");
                                    if (status == null) status = "pending";
                                    result.setValue(Resource.success("provider:" + status));
                                } else {
                                    db.collection("users").document(uid).get()
                                            .addOnSuccessListener(userDoc -> {
                                                if (!userDoc.exists()) {
                                                    // Brand-new Google user — create profile.
                                                    Map<String, Object> userData = new HashMap<>();
                                                    userData.put("uid", uid);
                                                    userData.put("name", firebaseUser.getDisplayName() != null
                                                            ? firebaseUser.getDisplayName() : "");
                                                    userData.put("email", firebaseUser.getEmail());
                                                    userData.put("profileImageUrl",
                                                            firebaseUser.getPhotoUrl() != null
                                                                    ? firebaseUser.getPhotoUrl().toString() : "");
                                                    userData.put("phone", "");
                                                    userData.put("role", "user");
                                                    userData.put("createdAt", Timestamp.now());
                                                    db.collection("users").document(uid).set(userData)
                                                            .addOnSuccessListener(unused ->
                                                                    result.setValue(Resource.success("user")))
                                                            .addOnFailureListener(e ->
                                                                    result.setValue(Resource.error(e.getMessage(), null)));
                                                } else {
                                                    // Existing user — nothing to create.
                                                    result.setValue(Resource.success("user"));
                                                }
                                            })
                                            .addOnFailureListener(e ->
                                                    result.setValue(Resource.error(e.getMessage(), null)));
                                }
                            })
                            .addOnFailureListener(e ->
                                    result.setValue(Resource.error(e.getMessage(), null)));
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void linkGoogleToExistingAccount(String email, String password,
                                            AuthCredential googleCred,
                                            MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    authResult.getUser().linkWithCredential(googleCred)
                            .addOnSuccessListener(linkResult -> {
                                String uid = linkResult.getUser().getUid();
                                determineUserRole(uid, result);
                            })
                            .addOnFailureListener(e -> {

                                String uid = authResult.getUser().getUid();
                                determineUserRole(uid, result);
                            });
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error("Incorrect password. Please try again.", null)));
    }


    public void determineUserRole(String uid, MutableLiveData<Resource<String>> result) {
        result.setValue(Resource.loading(null));
        fetchRoleFromNetwork(uid, result);
    }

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
                                .addOnFailureListener(e ->
                                        result.setValue(Resource.error(e.getMessage(), null)));
                    }
                })
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }


    public void sendPasswordResetEmail(String email,
                                       MutableLiveData<Resource<Boolean>> result) {
        result.setValue(Resource.loading(null));
        firebaseAuth.sendPasswordResetEmail(email)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }


    public void logout() {
        firebaseAuth.signOut();
        clearInstance();
    }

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
                            .addOnFailureListener(e ->
                                    result.setValue(Resource.error(e.getMessage(), null))))
                    .addOnFailureListener(e ->
                            result.setValue(Resource.error(e.getMessage(), null)));
        } else {
            saveUserFields(uid, name, phone, null, result);
        }
    }

    private void saveUserFields(String uid, String name, String phone,
                                String imageUrl, MutableLiveData<Resource<Boolean>> result) {
        com.google.firebase.firestore.DocumentReference ref =
                db.collection("users").document(uid);
        if (imageUrl != null) {
            ref.update("name", name, "phone", phone, "profileImageUrl", imageUrl)
                    .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                    .addOnFailureListener(e ->
                            result.setValue(Resource.error(e.getMessage(), null)));
        } else {
            ref.update("name", name, "phone", phone)
                    .addOnSuccessListener(u -> result.setValue(Resource.success(true)))
                    .addOnFailureListener(e ->
                            result.setValue(Resource.error(e.getMessage(), null)));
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
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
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
                .addOnFailureListener(e ->
                        result.setValue(Resource.error(e.getMessage(), null)));
    }
}
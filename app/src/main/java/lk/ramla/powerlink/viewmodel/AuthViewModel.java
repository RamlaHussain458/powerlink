package lk.ramla.powerlink.viewmodel;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseUser;

import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.model.User;
import lk.ramla.powerlink.repository.AuthRepository;
import lk.ramla.powerlink.utils.Resource;
import lk.ramla.powerlink.utils.SingleLiveEvent;

public class AuthViewModel extends AndroidViewModel {

    private final AuthRepository authRepository;

    public SingleLiveEvent<Resource<FirebaseUser>> loginResult = new SingleLiveEvent<>();
    public SingleLiveEvent<Resource<String>> registerResult = new SingleLiveEvent<>();
    public SingleLiveEvent<Resource<String>> googleSignInResult = new SingleLiveEvent<>();
    public SingleLiveEvent<Resource<String>> roleResult = new SingleLiveEvent<>();
    public SingleLiveEvent<Resource<String>> linkResult = new SingleLiveEvent<>();

    public MutableLiveData<Resource<User>> userData = new MutableLiveData<>();
    public MutableLiveData<Resource<Provider>> providerData = new MutableLiveData<>();
    public MutableLiveData<Resource<Boolean>> updateUserResult = new MutableLiveData<>();
    public SingleLiveEvent<Resource<Boolean>> forgotPasswordResult = new SingleLiveEvent<>();

    public AuthViewModel(@NonNull Application application) {
        super(application);
        authRepository = AuthRepository.getInstance();
    }

    public FirebaseUser getCurrentUser() {
        return authRepository.getCurrentUser();
    }

    public void login(String email, String password) {
        authRepository.loginWithEmail(email, password, loginResult);
    }

    public void registerUser(String name, String email, String phone, String password) {
        authRepository.registerUser(name, email, phone, password, registerResult);
    }

    public void registerProvider(String name, String email, String phone, String businessName, String password) {
        authRepository.registerProvider(name, email, phone, businessName, password, registerResult);
    }


    public void registerProvider(String name, String email, String phone, String businessName,
                                 String password, java.util.List<android.net.Uri> documents) {
        authRepository.registerProvider(getApplication(), name, email, phone, businessName,
                password, documents, registerResult);
    }


    public void signInWithGoogle(String email, AuthCredential credential) {
        authRepository.signInWithCredential(email, credential, googleSignInResult);
    }

    public void determineRole(String uid) {
        authRepository.determineUserRole(uid, roleResult);
    }

    public void fetchUserData(String uid) {
        authRepository.getUserData(uid, userData);
    }

    public void updateUserProfile(String uid, String name, String phone, android.net.Uri imageUri) {
        authRepository.updateUserProfile(uid, name, phone, imageUri, updateUserResult);
    }

    public void fetchProviderData(String uid) {
        authRepository.getProviderData(uid, providerData);
    }

    public void sendPasswordResetEmail(String email) {
        authRepository.sendPasswordResetEmail(email, forgotPasswordResult);
    }

    public void logout() {
        authRepository.logout();
    }

    public void signOutSilently() {
        authRepository.signOutSilently();
    }

    public void linkGoogleToExistingAccount(String email, String password, AuthCredential googleCred) {
        authRepository.linkGoogleToExistingAccount(email, password, googleCred, linkResult);
    }
}
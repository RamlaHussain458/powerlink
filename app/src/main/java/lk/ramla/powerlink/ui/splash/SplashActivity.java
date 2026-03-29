package lk.ramla.powerlink.ui.splash;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.messaging.FirebaseMessaging;

import lk.ramla.powerlink.service.PowerLinkMessagingService;
import lk.ramla.powerlink.databinding.ActivitySplashBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.ui.common.PendingApprovalActivity;
import lk.ramla.powerlink.ui.common.SuspendedActivity;
import lk.ramla.powerlink.ui.provider.ProviderDashboardActivity;
import lk.ramla.powerlink.ui.user.UserDashboardActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;


public class SplashActivity extends AppCompatActivity {

    private AuthViewModel authViewModel;
    private ActivitySplashBinding binding;
    private boolean navigated = false;

    private static final long ROLE_CHECK_TIMEOUT_MS = 5000;
    private final Handler timeoutHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            FirebaseUser user = authViewModel.getCurrentUser();
            if (user != null) {
                checkUserRole(user.getUid());
            } else {
                goToGuestDashboard();
            }
        }, 1500);
    }

    private void checkUserRole(String uid) {
        timeoutHandler.postDelayed(() -> {
            if (!navigated) {
                authViewModel.logout();
                goToLogin();
            }
        }, ROLE_CHECK_TIMEOUT_MS);

        authViewModel.determineRole(uid);
        authViewModel.roleResult.observe(this, resource -> {
            if (navigated) return;
            if (resource.isLoading()) return;

            timeoutHandler.removeCallbacksAndMessages(null);
            navigated = true;

            if (resource.isSuccess()) {
                FirebaseMessaging.getInstance().getToken()
                        .addOnSuccessListener(PowerLinkMessagingService::saveFcmToken);

                String role = resource.data;
                Intent intent;
                if (role.equals("user")) {
                    intent = new Intent(this, UserDashboardActivity.class);
                } else if (role.startsWith("provider:")) {
                    String status = role.split(":")[1];
                    switch (status) {
                        case "approved":
                            intent = new Intent(this, ProviderDashboardActivity.class);
                            break;
                        case "pending":
                            intent = new Intent(this, PendingApprovalActivity.class);
                            break;
                        case "suspended":
                            intent = new Intent(this, SuspendedActivity.class);
                            break;
                        default:
                            intent = new Intent(this, LoginActivity.class);
                    }
                } else {
                    intent = new Intent(this, LoginActivity.class);
                }
                startActivity(intent);
                finish();
            } else if (resource.isError()) {
                authViewModel.logout();
                goToLogin();
            }
        });
    }

    private void goToGuestDashboard() {
        if (navigated) return;
        navigated = true;
        timeoutHandler.removeCallbacksAndMessages(null);
        startActivity(new Intent(this, UserDashboardActivity.class));
        finish();
    }

    private void goToLogin() {
        if (navigated) return;
        navigated = true;
        timeoutHandler.removeCallbacksAndMessages(null);
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        timeoutHandler.removeCallbacksAndMessages(null);
    }
}

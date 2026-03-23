package lk.ramla.powerlink.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.auth.api.signin.GoogleSignIn;
import com.google.android.gms.auth.api.signin.GoogleSignInAccount;
import com.google.android.gms.auth.api.signin.GoogleSignInClient;
import com.google.android.gms.auth.api.signin.GoogleSignInOptions;
import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.GoogleAuthProvider;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ActivityLoginBinding;
import lk.ramla.powerlink.ui.common.PendingApprovalActivity;
import lk.ramla.powerlink.ui.common.SuspendedActivity;
import lk.ramla.powerlink.ui.provider.ProviderDashboardActivity;
import lk.ramla.powerlink.ui.user.UserDashboardActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private AuthViewModel authViewModel;
    private GoogleSignInClient googleSignInClient;

    // Fix #1: 'navigated' flag removed — SingleLiveEvent in AuthViewModel now
    // guarantees roleResult never re-fires a stale value on screen re-entry.

    private final ActivityResultLauncher<Intent> googleSignInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    firebaseAuthWithGoogle(account.getIdToken());
                } catch (ApiException e) {
                    Toast.makeText(this, "Google sign-in failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    setLoading(false);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        setupGoogleSignIn();
        setupObservers();
        setupClickListeners();
    }

    private void setupGoogleSignIn() {
        GoogleSignInOptions gso = new GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);
    }

    private void setupClickListeners() {
        binding.btnLogin.setOnClickListener(v -> {
            String email = binding.etEmail.getText().toString().trim();
            String password = binding.etPassword.getText().toString().trim();
            if (validateInputs(email, password)) {
                setLoading(true);
                authViewModel.login(email, password);
            }
        });

        binding.btnGoogleSignIn.setOnClickListener(v -> {
            setLoading(true);
            Intent signInIntent = googleSignInClient.getSignInIntent();
            googleSignInLauncher.launch(signInIntent);
        });

        binding.tvRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
    }

    private void setupObservers() {
        authViewModel.loginResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess() && resource.data != null) {
                authViewModel.determineRole(resource.data.getUid());
            } else if (resource.isError()) {
                Toast.makeText(this, resource.message, Toast.LENGTH_LONG).show();
            }
        });

        authViewModel.googleSignInResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {
                // Fix #6: null-guard getCurrentUser() before calling getUid()
                if (authViewModel.getCurrentUser() != null) {
                    authViewModel.determineRole(authViewModel.getCurrentUser().getUid());
                } else {
                    Toast.makeText(this, "Sign-in error. Please try again.", Toast.LENGTH_SHORT).show();
                }
            } else if (resource.isError()) {
                Toast.makeText(this, resource.message, Toast.LENGTH_LONG).show();
            }
        });

        authViewModel.roleResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            if (resource.isSuccess()) {
                navigateByRole(resource.data);
            } else if (resource.isError()) {
                Toast.makeText(this, "Error: " + resource.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void firebaseAuthWithGoogle(String idToken) {
        authViewModel.signInWithGoogle(GoogleAuthProvider.getCredential(idToken, null));
    }

    private void navigateByRole(String role) {
        Intent intent;
        if (role == null || role.isEmpty()) {
            // Fix #8: show error instead of silently doing nothing
            Toast.makeText(this, "Unknown account type. Please contact support.", Toast.LENGTH_LONG).show();
            return;
        }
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
                    // Fix #9: explicit suspended case (was falling through to default)
                    intent = new Intent(this, SuspendedActivity.class);
                    break;
                default:
                    // Fix #8: unknown future status — show error, don't silently return
                    Toast.makeText(this, "Unrecognised account status: " + status, Toast.LENGTH_LONG).show();
                    return;
            }
        } else {
            // Fix #8: unknown role string
            Toast.makeText(this, "Unknown account type. Please contact support.", Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(intent);
        finish();
    }

    private boolean validateInputs(String email, String password) {
        if (email.isEmpty()) {
            binding.tilEmail.setError("Email is required");
            return false;
        }
        if (password.isEmpty()) {
            binding.tilPassword.setError("Password is required");
            return false;
        }
        binding.tilEmail.setError(null);
        binding.tilPassword.setError(null);
        return true;
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnLogin.setEnabled(!loading);
        binding.btnGoogleSignIn.setEnabled(!loading);
    }

    // Fix #1: onResume override removed — SingleLiveEvent makes 'navigated' reset unnecessary.
}


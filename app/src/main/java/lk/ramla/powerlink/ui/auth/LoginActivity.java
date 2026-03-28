package lk.ramla.powerlink.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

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

import java.util.regex.Pattern;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ActivityLoginBinding;
import lk.ramla.powerlink.ui.common.PendingApprovalActivity;
import lk.ramla.powerlink.ui.common.SuspendedActivity;
import lk.ramla.powerlink.ui.provider.ProviderDashboardActivity;
import lk.ramla.powerlink.ui.user.UserDashboardActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

public class LoginActivity extends AppCompatActivity {

    // RFC 5322 simplified — covers all realistic email formats
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$"
    );

    // Minimum 6 chars — matches Firebase's own minimum requirement
    private static final int PASSWORD_MIN_LENGTH = 6;

    private ActivityLoginBinding binding;
    private AuthViewModel authViewModel;
    private GoogleSignInClient googleSignInClient;

    private final ActivityResultLauncher<Intent> googleSignInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    authViewModel.signInWithGoogle(GoogleAuthProvider.getCredential(account.getIdToken(), null));
                } catch (ApiException e) {
                    setLoading(false);
                    Toast.makeText(this, "Google sign-in failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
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
        // Clear errors as the user types so they get instant feedback
        binding.etEmail.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilEmail.setError(null)));
        binding.etPassword.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilPassword.setError(null)));

        binding.btnLogin.setOnClickListener(v -> {
            String email    = binding.etEmail.getText().toString().trim();
            String password = binding.etPassword.getText().toString();   // don't trim passwords
            if (validateInputs(email, password)) {
                setLoading(true);
                authViewModel.login(email, password);
            }
        });

        binding.btnGoogleSignIn.setOnClickListener(v -> {
            setLoading(true);
            // Sign out of Google client first so the account picker always appears
            googleSignInClient.signOut().addOnCompleteListener(task ->
                    googleSignInLauncher.launch(googleSignInClient.getSignInIntent()));
        });

        binding.tvRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));

        binding.tvForgotPassword.setOnClickListener(v -> showForgotPasswordDialog());
    }

    private void setupObservers() {
        authViewModel.loginResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess() && resource.data != null) {
                authViewModel.determineRole(resource.data.getUid());
            } else if (resource.isError()) {
                Toast.makeText(this,
                        resource.message != null ? resource.message : "Login failed",
                        Toast.LENGTH_LONG).show();
            }
        });

        authViewModel.googleSignInResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {
                if (authViewModel.getCurrentUser() != null) {
                    authViewModel.determineRole(authViewModel.getCurrentUser().getUid());
                } else {
                    Toast.makeText(this, "Sign-in error. Please try again.", Toast.LENGTH_SHORT).show();
                }
            } else if (resource.isError()) {
                String msg = resource.message != null ? resource.message : "";
                if (msg.contains("account-exists-with-different-credential")
                        || msg.contains("already exists")) {
                    Toast.makeText(this,
                            "This email is registered with a password. Please sign in with email & password.",
                            Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                }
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

        authViewModel.forgotPasswordResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            if (resource.isSuccess()) {
                Toast.makeText(this,
                        "Password reset email sent. Check your inbox.",
                        Toast.LENGTH_LONG).show();
            } else if (resource.isError()) {
                Toast.makeText(this,
                        resource.message != null ? resource.message : "Failed to send reset email",
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    private void navigateByRole(String role) {
        Intent intent;
        if (role == null || role.isEmpty()) {
            Toast.makeText(this, "Unknown account type. Please contact support.", Toast.LENGTH_LONG).show();
            return;
        }
        if (role.equals("user")) {
            intent = new Intent(this, UserDashboardActivity.class);
        } else if (role.startsWith("provider:")) {
            String status = role.split(":")[1];
            switch (status) {
                case "approved":  intent = new Intent(this, ProviderDashboardActivity.class); break;
                case "pending":   intent = new Intent(this, PendingApprovalActivity.class);   break;
                case "suspended": intent = new Intent(this, SuspendedActivity.class);         break;
                default:
                    Toast.makeText(this, "Unrecognised account status: " + status, Toast.LENGTH_LONG).show();
                    return;
            }
        } else {
            Toast.makeText(this, "Unknown account type. Please contact support.", Toast.LENGTH_LONG).show();
            return;
        }
        startActivity(intent);
        finish();
    }

    // ── Validation ────────────────────────────────────────────────────────────

    private boolean validateInputs(String email, String password) {
        boolean valid = true;

        // Email — must not be blank and must match RFC pattern
        if (email.isEmpty()) {
            binding.tilEmail.setError("Email is required");
            valid = false;
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            binding.tilEmail.setError("Enter a valid email address");
            valid = false;
        } else {
            binding.tilEmail.setError(null);
        }

        // Password — must not be blank; length checked against Firebase minimum
        if (password.isEmpty()) {
            binding.tilPassword.setError("Password is required");
            valid = false;
        } else if (password.length() < PASSWORD_MIN_LENGTH) {
            binding.tilPassword.setError("Password must be at least " + PASSWORD_MIN_LENGTH + " characters");
            valid = false;
        } else {
            binding.tilPassword.setError(null);
        }

        return valid;
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnLogin.setEnabled(!loading);
        binding.btnGoogleSignIn.setEnabled(!loading);
    }

    private void showForgotPasswordDialog() {
        EditText emailInput = new EditText(this);
        emailInput.setHint("Enter your email address");
        emailInput.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                | android.text.InputType.TYPE_CLASS_TEXT);
        // Pre-fill with whatever is already in the email field
        String existing = binding.etEmail.getText().toString().trim();
        if (!existing.isEmpty()) emailInput.setText(existing);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        emailInput.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Reset Password")
                .setMessage("We'll send a password reset link to your email address.")
                .setView(emailInput)
                .setPositiveButton("Send Reset Link", (dialog, which) -> {
                    String email = emailInput.getText().toString().trim();
                    if (email.isEmpty()) {
                        Toast.makeText(this, "Please enter your email address", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!EMAIL_PATTERN.matcher(email).matches()) {
                        Toast.makeText(this, "Please enter a valid email address", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    authViewModel.sendPasswordResetEmail(email);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ── Tiny helper — inline TextWatcher that only implements afterTextChanged ──

    private static class SimpleTextWatcher implements android.text.TextWatcher {
        private final Runnable action;
        SimpleTextWatcher(Runnable action) { this.action = action; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(android.text.Editable s) { action.run(); }
    }
}
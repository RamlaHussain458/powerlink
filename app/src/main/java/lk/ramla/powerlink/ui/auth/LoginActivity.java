package lk.ramla.powerlink.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import lk.ramla.powerlink.utils.PLToast;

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
import com.google.firebase.auth.AuthCredential;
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

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$"
    );

    private static final int PASSWORD_MIN_LENGTH = 6;

    private ActivityLoginBinding binding;
    private AuthViewModel authViewModel;
    private GoogleSignInClient googleSignInClient;

    private AuthCredential pendingGoogleCredential;
    private String pendingGoogleEmail;

    private final ActivityResultLauncher<Intent> googleSignInLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                Task<GoogleSignInAccount> task = GoogleSignIn.getSignedInAccountFromIntent(result.getData());
                try {
                    GoogleSignInAccount account = task.getResult(ApiException.class);
                    AuthCredential cred = GoogleAuthProvider.getCredential(account.getIdToken(), null);


                    pendingGoogleCredential = cred;
                    pendingGoogleEmail = account.getEmail();

                    authViewModel.signInWithGoogle(account.getEmail(), cred);
                } catch (ApiException e) {
                    setLoading(false);
                    PLToast.show(this, "Google sign-in failed: " + e.getMessage(), PLToast.SHORT);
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
        GoogleSignInOptions gso = new GoogleSignInOptions
                .Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build();
        googleSignInClient = GoogleSignIn.getClient(this, gso);
    }

    private void setupClickListeners() {
        binding.etEmail.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilEmail.setError(null)));
        binding.etPassword.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilPassword.setError(null)));

        binding.btnLogin.setOnClickListener(v -> {
            String email = binding.etEmail.getText().toString().trim();
            String password = binding.etPassword.getText().toString();
            if (validateInputs(email, password)) {
                setLoading(true);
                authViewModel.login(email, password);
            }
        });

        binding.btnGoogleSignIn.setOnClickListener(v -> {
            pendingGoogleCredential = null;
            pendingGoogleEmail = null;
            setLoading(true);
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
                PLToast.show(this,
                        resource.message != null ? resource.message : "Login failed",
                        PLToast.LONG);
            }
        });

        authViewModel.googleSignInResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {
                if (authViewModel.getCurrentUser() != null) {
                    authViewModel.determineRole(authViewModel.getCurrentUser().getUid());
                } else {
                    PLToast.show(this, "Sign-in error. Please try again.", PLToast.SHORT);
                }
            } else if (resource.isError()) {
                String msg = resource.message != null ? resource.message : "";


                if (msg.equals("NEEDS_LINKING")
                        || msg.contains("account-exists-with-different-credential")
                        || msg.contains("already exists with different")) {
                    if (pendingGoogleCredential != null) {
                        showLinkAccountDialog();
                    } else {
                        PLToast.show(this,
                                "Please sign in with your email and password.", PLToast.LONG);
                    }
                } else {
                    PLToast.show(this, msg, PLToast.LONG);
                }
            }
        });

        authViewModel.roleResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            if (resource.isSuccess()) {
                navigateByRole(resource.data);
            } else if (resource.isError()) {
                PLToast.show(this, "Error: " + resource.message, PLToast.SHORT);
            }
        });

        authViewModel.linkResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {

                pendingGoogleCredential = null;
                pendingGoogleEmail = null;
                navigateByRole(resource.data);
            } else if (resource.isError()) {
                PLToast.show(this,
                        resource.message != null ? resource.message : "Linking failed",
                        PLToast.LONG);
            }
        });

        authViewModel.forgotPasswordResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            if (resource.isSuccess()) {
                PLToast.show(this,
                        "Password reset email sent. Check your inbox.", PLToast.LONG);
            } else if (resource.isError()) {
                PLToast.show(this,
                        resource.message != null ? resource.message : "Failed to send reset email",
                        PLToast.LONG);
            }
        });
    }


    private void navigateByRole(String role) {
        if (role == null || role.isEmpty()) {
            PLToast.show(this, "Unknown account type. Please contact support.", PLToast.LONG);
            return;
        }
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
                    PLToast.show(this, "Unrecognised account status: " + status, PLToast.LONG);
                    return;
            }
        } else {
            PLToast.show(this, "Unknown account type. Please contact support.", PLToast.LONG);
            return;
        }
        startActivity(intent);
        finish();
    }


    private void showLinkAccountDialog() {
        EditText passwordInput = new EditText(this);
        passwordInput.setHint("Your existing password");
        passwordInput.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT |
                        android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        passwordInput.setPadding(pad, pad, pad, pad);

        new AlertDialog.Builder(this)
                .setTitle("Link Your Accounts")
                .setMessage("You already have an account with this email.\n"
                        + "Enter your password to connect Google Sign-In to it.")
                .setView(passwordInput)
                .setPositiveButton("Link & Sign In", (dialog, which) -> {
                    String password = passwordInput.getText().toString();
                    if (password.isEmpty()) {
                        PLToast.show(this, "Please enter your password", PLToast.SHORT);
                        return;
                    }
                    if (pendingGoogleCredential == null || pendingGoogleEmail == null) {
                        PLToast.show(this, "Something went wrong. Please try again.", PLToast.SHORT);
                        return;
                    }
                    setLoading(true);
                    authViewModel.linkGoogleToExistingAccount(
                            pendingGoogleEmail, password, pendingGoogleCredential);
                })
                .setNegativeButton("Cancel", (dialog, which) -> {
                    pendingGoogleCredential = null;
                    pendingGoogleEmail = null;
                })
                .setCancelable(false)
                .show();
    }

    private void showForgotPasswordDialog() {
        EditText emailInput = new EditText(this);
        emailInput.setHint("Enter your email address");
        emailInput.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                | android.text.InputType.TYPE_CLASS_TEXT);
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
                        PLToast.show(this, "Please enter your email address", PLToast.SHORT);
                        return;
                    }
                    if (!EMAIL_PATTERN.matcher(email).matches()) {
                        PLToast.show(this, "Please enter a valid email address", PLToast.SHORT);
                        return;
                    }
                    authViewModel.sendPasswordResetEmail(email);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    private boolean validateInputs(String email, String password) {
        boolean valid = true;

        if (email.isEmpty()) {
            binding.tilEmail.setError("Email is required");
            valid = false;
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            binding.tilEmail.setError("Enter a valid email address");
            valid = false;
        } else {
            binding.tilEmail.setError(null);
        }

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

    private static class SimpleTextWatcher implements android.text.TextWatcher {
        private final Runnable action;

        SimpleTextWatcher(Runnable action) {
            this.action = action;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {
        }

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
        }

        @Override
        public void afterTextChanged(android.text.Editable s) {
            action.run();
        }
    }
}
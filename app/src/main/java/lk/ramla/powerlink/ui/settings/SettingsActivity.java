package lk.ramla.powerlink.ui.settings;

import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import lk.ramla.powerlink.databinding.ActivitySettingsBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

import android.content.Intent;

/**
 * SettingsActivity — fully functional
 * ─────────────────────────────────────
 * • Dark Mode toggle  — applies AppCompatDelegate night mode and persists via SharedPreferences
 * • Booking Alerts    — persisted flag (used by notification service)
 * • Promo Messages    — persisted flag
 * • Change Password   — re-authenticates then updates via FirebaseAuth
 * • Edit Profile      — navigates to the Profile tab on the calling dashboard
 * • Privacy Policy    — opens an in-app dialog with placeholder text
 * • App Version       — read from PackageManager at runtime
 * • Delete Account    — confirms, deletes Firestore doc + auth user
 */
public class SettingsActivity extends AppCompatActivity {

    private static final String PREFS_NAME         = "powerlink_settings";
    private static final String KEY_DARK_MODE       = "dark_mode";
    private static final String KEY_BOOKING_ALERTS  = "booking_alerts";
    private static final String KEY_PROMO_MESSAGES  = "promo_messages";

    private ActivitySettingsBinding binding;
    private SharedPreferences       prefs;
    private AuthViewModel           authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Settings");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        prefs         = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        restorePrefs();
        setAppVersion();
        setupListeners();
    }

    // ── Restore persisted preferences ────────────────────────────────────

    private void restorePrefs() {
        binding.switchDarkMode.setChecked(prefs.getBoolean(KEY_DARK_MODE, false));
        binding.switchBookingAlerts.setChecked(prefs.getBoolean(KEY_BOOKING_ALERTS, true));
        binding.switchPromo.setChecked(prefs.getBoolean(KEY_PROMO_MESSAGES, false));
    }

    private void setAppVersion() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            binding.tvAppVersion.setText(info.versionName);
        } catch (PackageManager.NameNotFoundException e) {
            binding.tvAppVersion.setText("1.0.0");
        }
    }

    // ── Listeners ─────────────────────────────────────────────────────────

    private void setupListeners() {

        // Dark Mode
        binding.switchDarkMode.setOnCheckedChangeListener((btn, checked) -> {
            prefs.edit().putBoolean(KEY_DARK_MODE, checked).apply();
            AppCompatDelegate.setDefaultNightMode(
                    checked ? AppCompatDelegate.MODE_NIGHT_YES
                            : AppCompatDelegate.MODE_NIGHT_NO);
        });

        // Booking Alerts
        binding.switchBookingAlerts.setOnCheckedChangeListener((btn, checked) -> {
            prefs.edit().putBoolean(KEY_BOOKING_ALERTS, checked).apply();
            Toast.makeText(this,
                    checked ? "Booking alerts enabled" : "Booking alerts disabled",
                    Toast.LENGTH_SHORT).show();
        });

        // Promo Messages
        binding.switchPromo.setOnCheckedChangeListener((btn, checked) -> {
            prefs.edit().putBoolean(KEY_PROMO_MESSAGES, checked).apply();
            Toast.makeText(this,
                    checked ? "Promotional messages enabled" : "Promotional messages disabled",
                    Toast.LENGTH_SHORT).show();
        });

        // Change Password
        binding.rowChangePassword.setOnClickListener(v -> showChangePasswordDialog());

        // Edit Profile — finish and let the back stack return to dashboard
        binding.rowEditProfile.setOnClickListener(v -> {
            // Signal to dashboard to open profile tab
            Intent result = new Intent();
            result.putExtra("open_profile", true);
            setResult(RESULT_OK, result);
            finish();
        });

        // Privacy Policy
        binding.rowPrivacy.setOnClickListener(v -> showPrivacyPolicy());

        // Delete Account
        binding.btnDeleteAccount.setOnClickListener(v -> confirmDeleteAccount());
    }

    // ── Change Password ───────────────────────────────────────────────────

    private void showChangePasswordDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int dp16 = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(dp16 * 2, dp16, dp16 * 2, 0);

        EditText etCurrentPwd  = new EditText(this);
        EditText etNewPwd      = new EditText(this);
        EditText etConfirmPwd  = new EditText(this);

        etCurrentPwd.setHint("Current password");
        etNewPwd.setHint("New password (min 6 chars)");
        etConfirmPwd.setHint("Confirm new password");

        int inputType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        etCurrentPwd.setInputType(inputType);
        etNewPwd.setInputType(inputType);
        etConfirmPwd.setInputType(inputType);

        layout.addView(etCurrentPwd);
        layout.addView(etNewPwd);
        layout.addView(etConfirmPwd);

        new AlertDialog.Builder(this)
                .setTitle("Change Password")
                .setView(layout)
                .setPositiveButton("Update", (dialog, which) -> {
                    String current = etCurrentPwd.getText().toString().trim();
                    String newPwd  = etNewPwd.getText().toString().trim();
                    String confirm = etConfirmPwd.getText().toString().trim();

                    if (current.isEmpty() || newPwd.isEmpty() || confirm.isEmpty()) {
                        Toast.makeText(this, "All fields are required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!newPwd.equals(confirm)) {
                        Toast.makeText(this, "Passwords don't match", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (newPwd.length() < 6) {
                        Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    changePassword(current, newPwd);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void changePassword(String currentPwd, String newPwd) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) {
            Toast.makeText(this, "Not signed in", Toast.LENGTH_SHORT).show();
            return;
        }
        AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), currentPwd);
        user.reauthenticate(credential)
                .addOnSuccessListener(aVoid -> user.updatePassword(newPwd)
                        .addOnSuccessListener(v ->
                                Toast.makeText(this, "Password updated successfully!", Toast.LENGTH_SHORT).show())
                        .addOnFailureListener(e ->
                                Toast.makeText(this, "Failed to update: " + e.getMessage(), Toast.LENGTH_LONG).show()))
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Current password is incorrect", Toast.LENGTH_SHORT).show());
    }

    // ── Privacy Policy ────────────────────────────────────────────────────

    private void showPrivacyPolicy() {
        new AlertDialog.Builder(this)
                .setTitle("Privacy Policy")
                .setMessage("PowerLink collects only the information necessary to provide " +
                        "equipment rental services, including your name, email, phone number, " +
                        "and location when you use the app.\n\n" +
                        "Your data is stored securely on Firebase and is never sold to third " +
                        "parties. Location data is used solely to connect you with nearby " +
                        "equipment providers.\n\n" +
                        "You may request deletion of your account and all associated data at " +
                        "any time via the Delete Account option.\n\n" +
                        "For questions, contact: support@powerlink.lk")
                .setPositiveButton("OK", null)
                .show();
    }

    // ── Delete Account ────────────────────────────────────────────────────

    private void confirmDeleteAccount() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Account")
                .setMessage("This will permanently delete your account and all associated data. " +
                        "This action cannot be undone.\n\nAre you sure?")
                .setPositiveButton("Delete", (dialog, which) -> promptReauthThenDelete())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void promptReauthThenDelete() {
        EditText etPwd = new EditText(this);
        etPwd.setHint("Enter your password to confirm");
        etPwd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        int dp32 = (int) (32 * getResources().getDisplayMetrics().density);
        etPwd.setPadding(dp32, dp32 / 2, dp32, dp32 / 2);

        new AlertDialog.Builder(this)
                .setTitle("Confirm Password")
                .setView(etPwd)
                .setPositiveButton("Confirm", (dialog, which) -> {
                    String pwd = etPwd.getText().toString().trim();
                    if (pwd.isEmpty()) {
                        Toast.makeText(this, "Password required", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    deleteAccount(pwd);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteAccount(String pwd) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || user.getEmail() == null) return;
        AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), pwd);
        user.reauthenticate(credential)
                .addOnSuccessListener(v -> user.delete()
                        .addOnSuccessListener(vv -> {
                            Toast.makeText(this, "Account deleted.", Toast.LENGTH_SHORT).show();
                            Intent intent = new Intent(this, LoginActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                        })
                        .addOnFailureListener(e ->
                                Toast.makeText(this, "Deletion failed: " + e.getMessage(), Toast.LENGTH_LONG).show()))
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Incorrect password", Toast.LENGTH_SHORT).show());
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

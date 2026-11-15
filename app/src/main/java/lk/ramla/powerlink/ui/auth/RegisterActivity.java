package lk.ramla.powerlink.ui.auth;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import lk.ramla.powerlink.databinding.ActivityRegisterBinding;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.utils.DocumentUploader;
import lk.ramla.powerlink.utils.PLToast;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

public class RegisterActivity extends AppCompatActivity {


    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$"
    );

    private static final Pattern SL_PHONE_PATTERN = Pattern.compile(
            "^(\\+94|0094)?0?7[0-9]{8}$|^[0-9]{7,15}$"
    );

    private static final Pattern PASSWORD_UPPERCASE = Pattern.compile(".*[A-Z].*");
    private static final Pattern PASSWORD_LOWERCASE = Pattern.compile(".*[a-z].*");
    private static final Pattern PASSWORD_DIGIT = Pattern.compile(".*[0-9].*");
    private static final Pattern PASSWORD_SPECIAL = Pattern.compile(".*[^a-zA-Z0-9].*");
    private static final int PASSWORD_MIN_LENGTH = 8;

    private static final Pattern NAME_PATTERN = Pattern.compile(
            "^[\\p{L}\\s'\\-]{2,}$"
    );

    private static final Pattern BUSINESS_NAME_PATTERN = Pattern.compile(
            "^[\\p{L}0-9\\s'&.,()\\-]{2,}$"
    );

    private ActivityRegisterBinding binding;
    private AuthViewModel authViewModel;

    // Verification documents picked by a provider (uploaded on Register)
    private final List<Uri> selectedDocs = new ArrayList<>();

    private final ActivityResultLauncher<String[]> docPicker =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                String problem = null;
                for (Uri uri : uris) {
                    if (selectedDocs.contains(uri)) continue;
                    if (selectedDocs.size() >= Constants.MAX_VERIFICATION_DOCS) {
                        problem = "You can attach up to " + Constants.MAX_VERIFICATION_DOCS + " files.";
                        break;
                    }
                    DocumentUploader.FileInfo info = DocumentUploader.getFileInfo(this, uri);
                    if (info.size > Constants.MAX_VERIFICATION_DOC_BYTES) {
                        problem = "\"" + info.name + "\" is larger than 5 MB and was skipped.";
                        continue;
                    }
                    try {
                        getContentResolver().takePersistableUriPermission(
                                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (Exception ignored) {
                    }
                    selectedDocs.add(uri);
                }
                renderSelectedDocs();
                if (problem != null) {
                    binding.tvDocsError.setText(problem);
                    binding.tvDocsError.setVisibility(View.VISIBLE);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        setupObservers();
        setupClickListeners();
    }

    private void setupClickListeners() {
        binding.etName.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilName.setError(null)));
        binding.etEmail.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilEmail.setError(null)));
        binding.etPhone.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilPhone.setError(null)));
        binding.etPassword.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilPassword.setError(null)));
        binding.etBusinessName.addTextChangedListener(new SimpleTextWatcher(() ->
                binding.tilBusinessName.setError(null)));

        binding.btnRegister.setOnClickListener(v -> {
            String name = binding.etName.getText().toString().trim();
            String email = binding.etEmail.getText().toString().trim();
            String phone = binding.etPhone.getText().toString().trim();
            String password = binding.etPassword.getText().toString(); // do NOT trim passwords
            boolean isProvider = binding.rgRole.getCheckedRadioButtonId() == binding.rbProvider.getId();
            String businessName = binding.etBusinessName.getText().toString().trim();

            if (!validateInputs(name, email, phone, password, isProvider, businessName)) return;

            setLoading(true);
            if (isProvider) {
                authViewModel.registerProvider(name, email, phone, businessName, password,
                        new ArrayList<>(selectedDocs));
            } else {
                authViewModel.registerUser(name, email, phone, password);
            }
        });

        binding.tvLogin.setOnClickListener(v -> finish());

        binding.rgRole.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == binding.rbProvider.getId()) {
                binding.tilBusinessName.setVisibility(View.VISIBLE);
                binding.llDocumentsSection.setVisibility(View.VISIBLE);
            } else {
                binding.tilBusinessName.setVisibility(View.GONE);
                binding.tilBusinessName.setError(null);
                binding.llDocumentsSection.setVisibility(View.GONE);
            }
        });

        binding.btnAttachDocs.setOnClickListener(v -> {
            binding.tvDocsError.setVisibility(View.GONE);
            docPicker.launch(new String[]{"image/*", "application/pdf"});
        });

        binding.tvDocsClear.setOnClickListener(v -> {
            selectedDocs.clear();
            binding.tvDocsError.setVisibility(View.GONE);
            renderSelectedDocs();
        });
    }

    private void setupObservers() {
        authViewModel.registerResult.observe(this, resource -> {
            if (resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {
                String role = resource.data;
                if ("provider".equals(role)) {
                    PLToast.show(this, "Registration successful! Your account is pending approval.", PLToast.LONG);
                } else {
                    PLToast.show(this, "Registration successful! Please sign in.", PLToast.LONG);
                }
                finish();
            } else if (resource.isError()) {
                PLToast.show(this, resource.message, PLToast.LONG);
            }
        });
    }


    private boolean validateInputs(String name, String email, String phone,
                                   String password, boolean isProvider, String businessName) {
        boolean valid = true;

        if (name.isEmpty()) {
            binding.tilName.setError("Name is required");
            valid = false;
        } else if (name.length() < 2) {
            binding.tilName.setError("Name must be at least 2 characters");
            valid = false;
        } else if (!NAME_PATTERN.matcher(name).matches()) {
            binding.tilName.setError("Name can only contain letters, spaces, hyphens and apostrophes");
            valid = false;
        } else {
            binding.tilName.setError(null);
        }


        if (email.isEmpty()) {
            binding.tilEmail.setError("Email is required");
            valid = false;
        } else if (!EMAIL_PATTERN.matcher(email).matches()) {
            binding.tilEmail.setError("Enter a valid email address (e.g. name@example.com)");
            valid = false;
        } else {
            binding.tilEmail.setError(null);
        }

        String rawPhone = phone.replaceAll("[\\s\\-()]", "");
        if (rawPhone.isEmpty()) {
            binding.tilPhone.setError("Phone number is required");
            valid = false;
        } else if (!SL_PHONE_PATTERN.matcher(rawPhone).matches()) {
            binding.tilPhone.setError("Enter a valid phone number (e.g. 0712345678 or +94712345678)");
            valid = false;
        } else {
            binding.tilPhone.setError(null);
        }


        if (password.isEmpty()) {
            binding.tilPassword.setError("Password is required");
            valid = false;
        } else if (password.length() < PASSWORD_MIN_LENGTH) {
            binding.tilPassword.setError("Password must be at least " + PASSWORD_MIN_LENGTH + " characters");
            valid = false;
        } else if (!PASSWORD_UPPERCASE.matcher(password).matches()) {
            binding.tilPassword.setError("Password must contain at least one uppercase letter (A–Z)");
            valid = false;
        } else if (!PASSWORD_LOWERCASE.matcher(password).matches()) {
            binding.tilPassword.setError("Password must contain at least one lowercase letter (a–z)");
            valid = false;
        } else if (!PASSWORD_DIGIT.matcher(password).matches()) {
            binding.tilPassword.setError("Password must contain at least one number (0–9)");
            valid = false;
        } else if (!PASSWORD_SPECIAL.matcher(password).matches()) {
            binding.tilPassword.setError("Password must contain at least one special character (e.g. @#$!)");
            valid = false;
        } else {
            binding.tilPassword.setError(null);
        }

        if (isProvider) {
            if (businessName.isEmpty()) {
                binding.tilBusinessName.setError("Business name is required for providers");
                valid = false;
            } else if (businessName.length() < 2) {
                binding.tilBusinessName.setError("Business name must be at least 2 characters");
                valid = false;
            } else if (!BUSINESS_NAME_PATTERN.matcher(businessName).matches()) {
                binding.tilBusinessName.setError("Business name contains invalid characters");
                valid = false;
            } else {
                binding.tilBusinessName.setError(null);
            }

            if (selectedDocs.isEmpty()) {
                binding.tvDocsError.setText("Please attach at least one verification document");
                binding.tvDocsError.setVisibility(View.VISIBLE);
                valid = false;
            } else {
                binding.tvDocsError.setVisibility(View.GONE);
            }
        }

        return valid;
    }

    private void renderSelectedDocs() {
        if (selectedDocs.isEmpty()) {
            binding.tvDocsList.setVisibility(View.GONE);
            binding.tvDocsClear.setVisibility(View.GONE);
            binding.btnAttachDocs.setText("Attach documents");
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Uri uri : selectedDocs) {
            sb.append("\u2022 ").append(DocumentUploader.getFileInfo(this, uri).name).append("\n");
        }
        binding.tvDocsList.setText(sb.toString().trim());
        binding.tvDocsList.setVisibility(View.VISIBLE);
        binding.tvDocsClear.setVisibility(View.VISIBLE);
        binding.btnAttachDocs.setText("Add more documents (" + selectedDocs.size() + " attached)");
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnRegister.setEnabled(!loading);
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
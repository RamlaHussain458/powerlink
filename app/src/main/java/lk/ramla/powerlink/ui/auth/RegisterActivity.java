package lk.ramla.powerlink.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;

import lk.ramla.powerlink.databinding.ActivityRegisterBinding;
import lk.ramla.powerlink.ui.common.PendingApprovalActivity;
import lk.ramla.powerlink.ui.user.UserDashboardActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

public class RegisterActivity extends AppCompatActivity {

    private ActivityRegisterBinding binding;
    private AuthViewModel authViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        setupObservers();
        setupClickListeners();
    }

    private void setupClickListeners() {
        binding.btnRegister.setOnClickListener(v -> {
            String name = binding.etName.getText().toString().trim();
            String email = binding.etEmail.getText().toString().trim();
            String phone = binding.etPhone.getText().toString().trim();
            String password = binding.etPassword.getText().toString().trim();
            boolean isProvider = binding.rgRole.getCheckedRadioButtonId() == binding.rbProvider.getId();

            if (!validateInputs(name, email, phone, password)) return;

            setLoading(true);
            if (isProvider) {
                String businessName = binding.etBusinessName.getText().toString().trim();
                authViewModel.registerProvider(name, email, phone, businessName, password);
            } else {
                authViewModel.registerUser(name, email, phone, password);
            }
        });

        binding.tvLogin.setOnClickListener(v -> finish());

        binding.rgRole.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == binding.rbProvider.getId()) {
                binding.tilBusinessName.setVisibility(View.VISIBLE);
            } else {
                binding.tilBusinessName.setVisibility(View.GONE);
            }
        });
    }

    private void setupObservers() {
        authViewModel.registerResult.observe(this, resource -> {
            setLoading(false);
            if (resource.isSuccess()) {
                String role = resource.data;
                if (role.equals("user")) {
                    startActivity(new Intent(this, UserDashboardActivity.class));
                } else {
                    startActivity(new Intent(this, PendingApprovalActivity.class));
                }
                finish();
            } else if (resource.isError()) {
                Toast.makeText(this, resource.message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private boolean validateInputs(String name, String email, String phone, String password) {
        boolean valid = true;
        if (name.isEmpty()) { binding.tilName.setError("Name required"); valid = false; }
        else binding.tilName.setError(null);
        if (email.isEmpty()) { binding.tilEmail.setError("Email required"); valid = false; }
        else binding.tilEmail.setError(null);
        if (phone.isEmpty()) { binding.tilPhone.setError("Phone required"); valid = false; }
        else binding.tilPhone.setError(null);
        if (password.length() < 6) { binding.tilPassword.setError("Min 6 characters"); valid = false; }
        else binding.tilPassword.setError(null);
        return valid;
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnRegister.setEnabled(!loading);
    }
}

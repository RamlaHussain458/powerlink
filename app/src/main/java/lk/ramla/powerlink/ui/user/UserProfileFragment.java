package lk.ramla.powerlink.ui.user;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.FragmentUserProfileBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

/**
 * UserProfileFragment — updated to load and save the new
 * "emergencyContact" field (used by SosActivity).
 *
 * The field is stored at users/{uid}/emergencyContact in Firestore.
 * It is read directly here (separate from the AuthViewModel's User model
 * to avoid changing the model class) and written on Save alongside the
 * other profile fields.
 */
public class UserProfileFragment extends Fragment {

    private FragmentUserProfileBinding binding;
    private AuthViewModel authViewModel;
    private Uri selectedImageUri = null;
    private String uid;

    private final ActivityResultLauncher<String> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    Glide.with(this).load(uri)
                            .placeholder(R.drawable.ic_account_circle)
                            .into(binding.ivProfile);
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentUserProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        authViewModel = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);
        uid = authViewModel.getCurrentUser().getUid();

        authViewModel.fetchUserData(uid);

        // Tap profile photo to pick a new one
        binding.ivProfile.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));

        // ── Load existing profile data ─────────────────────────────────
        authViewModel.userData.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.etName.setText(resource.data.getName());
                binding.etPhone.setText(resource.data.getPhone());
                binding.tvEmail.setText(resource.data.getEmail());
                if (selectedImageUri == null
                        && resource.data.getProfileImageUrl() != null
                        && !resource.data.getProfileImageUrl().isEmpty()) {
                    Glide.with(this).load(resource.data.getProfileImageUrl())
                            .placeholder(R.drawable.ic_account_circle)
                            .into(binding.ivProfile);
                }
            }
        });

        // ── Load emergencyContact directly from Firestore ──────────────
        FirebaseFirestore.getInstance()
                .collection("users").document(uid)
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists() && binding != null) {
                        String ec = doc.getString("emergencyContact");
                        if (ec != null) binding.etEmergencyContact.setText(ec);
                    }
                });

        // ── Save ───────────────────────────────────────────────────────
        binding.btnSave.setOnClickListener(v -> {
            String name             = binding.etName.getText().toString().trim();
            String phone            = binding.etPhone.getText().toString().trim();
            String emergencyContact = binding.etEmergencyContact.getText().toString().trim();

            if (name.isEmpty()) {
                Toast.makeText(requireContext(), "Name cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }

            // Save name, phone, and profile image via existing ViewModel
            authViewModel.updateUserProfile(uid, name, phone, selectedImageUri);

            // Save emergencyContact directly — it's a simple extra field
            if (!emergencyContact.isEmpty()) {
                Map<String, Object> update = new HashMap<>();
                update.put("emergencyContact", emergencyContact);
                FirebaseFirestore.getInstance()
                        .collection("users").document(uid)
                        .update(update)
                        .addOnFailureListener(e ->
                                Toast.makeText(requireContext(),
                                        "Emergency contact save failed",
                                        Toast.LENGTH_SHORT).show());
            }
        });

        authViewModel.updateUserResult.observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isLoading()) return;
            if (resource.isSuccess()) {
                selectedImageUri = null;
                Toast.makeText(requireContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                authViewModel.fetchUserData(uid);
            } else if (resource.isError()) {
                Toast.makeText(requireContext(),
                        "Update failed: " + resource.message, Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnLogout.setOnClickListener(v -> {
            authViewModel.logout();
            Intent intent = new Intent(requireActivity(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

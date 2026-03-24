package lk.ramla.powerlink.ui.provider;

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
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.FragmentProviderProfileBinding;
import lk.ramla.powerlink.repository.EquipmentRepository;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

public class ProviderProfileFragment extends Fragment {

    private FragmentProviderProfileBinding binding;
    private AuthViewModel authViewModel;
    private ProviderViewModel providerViewModel;
    private String providerId;
    private Uri selectedImageUri = null;

    // Bug fix #4: image picker launcher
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
        binding = FragmentProviderProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        authViewModel = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);
        providerId = authViewModel.getCurrentUser().getUid();

        // Bug fix #4: tap profile picture to pick a new one
        binding.ivProfile.setOnClickListener(v ->
                imagePickerLauncher.launch("image/*"));

        providerViewModel.loadProviderById(providerId);
        providerViewModel.providerDetail.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.etName.setText(resource.data.getName());
                binding.etBusinessName.setText(resource.data.getBusinessName());
                binding.etLocation.setText(resource.data.getLocation());
                binding.tvEmail.setText(resource.data.getEmail());
                if (selectedImageUri == null // don't overwrite a freshly picked image
                        && resource.data.getProfileImageUrl() != null
                        && !resource.data.getProfileImageUrl().isEmpty()) {
                    Glide.with(this).load(resource.data.getProfileImageUrl())
                            .placeholder(R.drawable.ic_account_circle)
                            .into(binding.ivProfile);
                }
            }
        });

        binding.btnSave.setOnClickListener(v -> {
            String name = binding.etName.getText().toString().trim();
            String biz = binding.etBusinessName.getText().toString().trim();
            String loc = binding.etLocation.getText().toString().trim();
            // Bug fix #4: pass selectedImageUri so profile picture gets uploaded
            providerViewModel.updateProfile(providerId, name, biz, loc, selectedImageUri);
        });

        providerViewModel.updateResult.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isSuccess()) {
                selectedImageUri = null; // clear after successful upload
                Toast.makeText(requireContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                // Bug fix #5: re-fetch provider data so the nav drawer name updates too
                authViewModel.fetchProviderData(providerId);
                // Reload profile to get the new image URL from Firestore
                providerViewModel.loadProviderById(providerId);
            } else if (resource.isError()) {
                Toast.makeText(requireContext(), "Update failed: " + resource.message, Toast.LENGTH_SHORT).show();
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

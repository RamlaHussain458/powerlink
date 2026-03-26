package lk.ramla.powerlink.ui.provider;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.FragmentProviderProfileBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.ui.map.LocationPickerActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

public class ProviderProfileFragment extends Fragment {

    private FragmentProviderProfileBinding binding;
    private AuthViewModel authViewModel;
    private ProviderViewModel providerViewModel;
    private String providerId;
    private Uri selectedImageUri = null;

    // Picked map coordinates (0.0 = not yet picked this session)
    private double pickedLat = 0.0;
    private double pickedLng = 0.0;
    private String pickedAddress = "";

    // ── Image picker ──────────────────────────────────────────────────────
    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    Glide.with(this).load(uri)
                            .placeholder(R.drawable.ic_account_circle)
                            .into(binding.ivProfile);
                }
            });

    // ── Location picker ───────────────────────────────────────────────────
    // FIX: wire up LocationPickerActivity result so the provider can set their
    //      map coordinates from the Profile screen.
    private final ActivityResultLauncher<Intent> locationPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(),
                    (ActivityResult result) -> {
                        if (result.getResultCode() == android.app.Activity.RESULT_OK
                                && result.getData() != null) {
                            Intent data = result.getData();
                            pickedLat     = data.getDoubleExtra(LocationPickerActivity.EXTRA_LATITUDE, 0.0);
                            pickedLng     = data.getDoubleExtra(LocationPickerActivity.EXTRA_LONGITUDE, 0.0);
                            pickedAddress = data.getStringExtra(LocationPickerActivity.EXTRA_ADDRESS);
                            if (pickedAddress == null) pickedAddress = "";

                            // Show address in the read-only field and coords hint
                            binding.etLocation.setText(pickedAddress);
                            if (pickedLat != 0.0 || pickedLng != 0.0) {
                                binding.tvLocationCoords.setVisibility(View.VISIBLE);
                                binding.tvLocationCoords.setText(
                                        String.format("📍 %.5f, %.5f", pickedLat, pickedLng));
                            }
                        }
                    });

    // ── Lifecycle ─────────────────────────────────────────────────────────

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
        authViewModel    = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);
        providerId = authViewModel.getCurrentUser().getUid();

        // Tap profile picture to pick a new one
        binding.ivProfile.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));

        // FIX: tap "Set My Location on Map" to open the location picker
        binding.btnPickLocation.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), LocationPickerActivity.class);
            // Pre-fill with current coords if already set
            if (pickedLat != 0.0 || pickedLng != 0.0) {
                intent.putExtra(LocationPickerActivity.EXTRA_INITIAL_LAT, pickedLat);
                intent.putExtra(LocationPickerActivity.EXTRA_INITIAL_LNG, pickedLng);
            }
            locationPickerLauncher.launch(intent);
        });

        providerViewModel.loadProviderById(providerId);
        providerViewModel.providerDetail.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.etName.setText(resource.data.getName());
                binding.etBusinessName.setText(resource.data.getBusinessName());
                // Show stored address (prefer the new address field, fall back to legacy location)
                String addr = resource.data.getAddress();
                if (addr == null || addr.isEmpty()) addr = resource.data.getLocation();
                binding.etLocation.setText(addr);
                binding.tvEmail.setText(resource.data.getEmail());

                // Pre-populate coords so the map picker opens at the right place
                if (pickedLat == 0.0 && pickedLng == 0.0) {
                    pickedLat     = resource.data.getLatitude();
                    pickedLng     = resource.data.getLongitude();
                    pickedAddress = addr != null ? addr : "";
                    if (pickedLat != 0.0 || pickedLng != 0.0) {
                        binding.tvLocationCoords.setVisibility(View.VISIBLE);
                        binding.tvLocationCoords.setText(
                                String.format("📍 %.5f, %.5f", pickedLat, pickedLng));
                    }
                }

                if (selectedImageUri == null
                        && resource.data.getProfileImageUrl() != null
                        && !resource.data.getProfileImageUrl().isEmpty()) {
                    Glide.with(this).load(resource.data.getProfileImageUrl())
                            .placeholder(R.drawable.ic_account_circle)
                            .into(binding.ivProfile);
                }
            }
        });

        // FIX: Save button now also saves lat/lng when the provider picked a location
        binding.btnSave.setOnClickListener(v -> {
            String name = binding.etName.getText().toString().trim();
            String biz  = binding.etBusinessName.getText().toString().trim();
            String loc  = binding.etLocation.getText().toString().trim();

            // Save text profile fields (name, business, address, image)
            providerViewModel.updateProfile(providerId, name, biz, loc, selectedImageUri);

            // FIX: also persist lat/lng to Firestore if the provider set a location this session
            if (pickedLat != 0.0 || pickedLng != 0.0) {
                providerViewModel.updateLocation(providerId, pickedLat, pickedLng,
                        pickedAddress.isEmpty() ? loc : pickedAddress);
            }
        });

        providerViewModel.updateResult.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isSuccess()) {
                selectedImageUri = null; // clear after successful upload
                Toast.makeText(requireContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                authViewModel.fetchProviderData(providerId);
                providerViewModel.loadProviderById(providerId);
            } else if (resource.isError()) {
                Toast.makeText(requireContext(), "Update failed: " + resource.message,
                        Toast.LENGTH_SHORT).show();
            }
        });

        providerViewModel.locationUpdateResult.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isError()) {
                Toast.makeText(requireContext(), "Location save failed: " + resource.message,
                        Toast.LENGTH_SHORT).show();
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
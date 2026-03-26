package lk.ramla.powerlink.ui.provider;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;

import lk.ramla.powerlink.databinding.ActivityAddEquipmentBinding;
import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.ui.map.LocationPickerActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;

/**
 * AddEquipmentActivity — updated (v2)
 * ────────────────────────────────────
 * Adds support for:
 *   • Picking an equipment-specific location via LocationPickerActivity
 *   • Saving latitude, longitude, address to the Equipment model
 *
 * All existing fields (name, type, price, description, image) are unchanged.
 */
public class AddEquipmentActivity extends AppCompatActivity {

    private ActivityAddEquipmentBinding binding;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel      authViewModel;

    private Uri    selectedImageUri = null;
    private double pickedLat        = 0.0;
    private double pickedLng        = 0.0;
    private String pickedAddress    = "";

    // ── Launchers ─────────────────────────────────────────────────────────

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    Glide.with(this).load(uri).into(binding.ivEquipmentImage);
                    binding.tvImageHint.setVisibility(View.GONE);
                }
            });


    // ── Lifecycle ─────────────────────────────────────────────────────────

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddEquipmentBinding.inflate(getLayoutInflater());
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(binding.getRoot());

        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        authViewModel      = new ViewModelProvider(this).get(AuthViewModel.class);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Add Equipment");
        }

        setupTypeDropdown();

        binding.ivEquipmentImage.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));


        binding.btnSave.setOnClickListener(v -> saveEquipment());

        equipmentViewModel.addResult.observe(this, resource -> {
            setLoading(false);
            if (resource.isSuccess()) {
                Toast.makeText(this, "Equipment added!", Toast.LENGTH_SHORT).show();
                finish();
            } else if (resource.isError()) {
                Toast.makeText(this, "Error: " + resource.message, Toast.LENGTH_LONG).show();
            }
        });
    }

    // ── UI helpers ────────────────────────────────────────────────────────

    private void setupTypeDropdown() {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                lk.ramla.powerlink.R.array.equipment_types,
                android.R.layout.simple_dropdown_item_1line);
        binding.etType.setAdapter(adapter);
    }



    // ── Save ──────────────────────────────────────────────────────────────

    private void saveEquipment() {
        String name        = binding.etName.getText().toString().trim();
        String type        = binding.etType.getText().toString().trim();
        String priceStr    = binding.etPrice.getText().toString().trim();
        String description = binding.etDescription.getText().toString().trim();

        if (name.isEmpty())    { binding.tilName.setError("Required");       return; }
        if (type.isEmpty())    { binding.tilType.setError("Required");       return; }
        if (priceStr.isEmpty()){ binding.tilPrice.setError("Required");      return; }

        double price;
        try {
            price = Double.parseDouble(priceStr);
        } catch (NumberFormatException e) {
            binding.tilPrice.setError("Invalid price");
            return;
        }

        binding.tilName.setError(null);
        binding.tilType.setError(null);
        binding.tilPrice.setError(null);

        String providerId = authViewModel.getCurrentUser().getUid();
        Equipment equipment = new Equipment(null, providerId, name, type, price, description, "", true);

        // Attach location if the provider picked one
        if (pickedLat != 0.0 || pickedLng != 0.0) {
            equipment.setLatitude(pickedLat);
            equipment.setLongitude(pickedLng);
            equipment.setAddress(pickedAddress);
        }

        setLoading(true);
        equipmentViewModel.addEquipment(providerId, equipment, selectedImageUri);
    }

    private void setLoading(boolean loading) {
        binding.progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.btnSave.setEnabled(!loading);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
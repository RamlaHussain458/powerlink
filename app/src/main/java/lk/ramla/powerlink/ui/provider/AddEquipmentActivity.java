package lk.ramla.powerlink.ui.provider;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;

import lk.ramla.powerlink.utils.PLToast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;

import lk.ramla.powerlink.databinding.ActivityAddEquipmentBinding;
import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;


public class AddEquipmentActivity extends AppCompatActivity {

    // Pass these extras to open in edit mode
    public static final String EXTRA_EQUIPMENT_ID = "equipment_id";
    public static final String EXTRA_NAME = "equipment_name";
    public static final String EXTRA_TYPE = "equipment_type";
    public static final String EXTRA_PRICE = "equipment_price";
    public static final String EXTRA_DESCRIPTION = "equipment_description";
    public static final String EXTRA_IMAGE_URL = "equipment_image_url";

    private ActivityAddEquipmentBinding binding;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel authViewModel;

    private Uri selectedImageUri = null;
    private boolean isEditMode = false;
    private String editEquipmentId = null;
    private String existingImageUrl = null;

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    Glide.with(this).load(uri).into(binding.ivEquipmentImage);
                    binding.tvImageHint.setVisibility(View.GONE);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddEquipmentBinding.inflate(getLayoutInflater());
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(binding.getRoot());

        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        editEquipmentId = getIntent().getStringExtra(EXTRA_EQUIPMENT_ID);
        isEditMode = (editEquipmentId != null && !editEquipmentId.isEmpty());

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(isEditMode ? "Edit Equipment" : "Add Equipment");
        }
        binding.btnSave.setText(isEditMode ? "Update Equipment" : "Save Equipment");


        if (isEditMode) {
            prefillForm();
        }

        setupTypeDropdown();
        binding.ivEquipmentImage.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        binding.btnSave.setOnClickListener(v -> saveEquipment());

        equipmentViewModel.addResult.observe(this, resource -> {
            if (resource == null || resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {
                PLToast.show(this, "Equipment added!", PLToast.SHORT);
                setResult(RESULT_OK);
                finish();
            } else if (resource.isError()) {
                PLToast.show(this, "Error: " + resource.message, PLToast.LONG);
            }
        });

        equipmentViewModel.updateResult.observe(this, resource -> {
            if (resource == null || resource.isLoading()) return;
            setLoading(false);
            if (resource.isSuccess()) {
                PLToast.show(this, "Equipment updated!", PLToast.SHORT);
                setResult(RESULT_OK);
                finish();
            } else if (resource.isError()) {
                PLToast.show(this, "Error: " + resource.message, PLToast.LONG);
            }
        });
    }


    private void prefillForm() {
        String name = getIntent().getStringExtra(EXTRA_NAME);
        String type = getIntent().getStringExtra(EXTRA_TYPE);
        double price = getIntent().getDoubleExtra(EXTRA_PRICE, 0);
        String description = getIntent().getStringExtra(EXTRA_DESCRIPTION);
        existingImageUrl = getIntent().getStringExtra(EXTRA_IMAGE_URL);

        if (name != null) binding.etName.setText(name);
        if (description != null) binding.etDescription.setText(description);
        if (price > 0) binding.etPrice.setText(String.valueOf(price));


        if (type != null) binding.etType.setText(type, false);

        if (existingImageUrl != null && !existingImageUrl.isEmpty()) {
            Glide.with(this).load(existingImageUrl)
                    .placeholder(lk.ramla.powerlink.R.drawable.ic_equipment)
                    .into(binding.ivEquipmentImage);
            binding.tvImageHint.setVisibility(View.GONE);
        }
    }

    private void setupTypeDropdown() {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                lk.ramla.powerlink.R.array.equipment_types,
                android.R.layout.simple_dropdown_item_1line);
        binding.etType.setAdapter(adapter);
    }

    private void saveEquipment() {
        String name = binding.etName.getText().toString().trim();
        String type = binding.etType.getText().toString().trim();
        String priceStr = binding.etPrice.getText().toString().trim();
        String description = binding.etDescription.getText().toString().trim();

        if (name.isEmpty()) {
            binding.tilName.setError("Required");
            return;
        }
        if (type.isEmpty()) {
            binding.tilType.setError("Required");
            return;
        }
        if (priceStr.isEmpty()) {
            binding.tilPrice.setError("Required");
            return;
        }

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
        setLoading(true);

        if (isEditMode) {

            equipmentViewModel.updateEquipment(
                    providerId, editEquipmentId,
                    name, type, price, description,
                    selectedImageUri);
        } else {
            Equipment equipment = new Equipment(
                    null, providerId, name, type, price, description, "", true);
            equipmentViewModel.addEquipment(providerId, equipment, selectedImageUri);
        }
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
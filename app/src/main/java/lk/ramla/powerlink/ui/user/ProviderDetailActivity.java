package lk.ramla.powerlink.ui.user;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.EquipmentUserAdapter;
import lk.ramla.powerlink.databinding.ActivityProviderDetailBinding;
import lk.ramla.powerlink.model.CartItem;
import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

import java.util.Calendar;
import java.util.Locale;

/**
 * ProviderDetailActivity — updated for Pre-Booking Call (Context 1).
 *
 * A "Call Provider" button is shown once the provider's phone number is
 * loaded from Firestore. The number is shown masked (first 6 digits only)
 * on the detail screen; tapping "Call Provider" dials directly.
 *
 * Privacy note: the full phone number is fetched from the providers/{id}
 * Firestore document (field: "phone"). It is only visible in this screen
 * (pre-booking enquiry) and on active booking cards (post-booking). It is
 * never exposed to unauthenticated users — the Firestore rules enforce this.
 */
public class ProviderDetailActivity extends AppCompatActivity {

    private static final int CALL_PERMISSION_RC = 102;

    private ActivityProviderDetailBinding binding;
    private ProviderViewModel  providerViewModel;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel      authViewModel;
    private EquipmentUserAdapter equipmentAdapter;
    private String  providerId;
    private String  providerName  = "";
    private String  providerPhone = null; // set once provider data arrives

    private final ActivityResultLauncher<Intent> checkoutLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    Toast.makeText(this,
                            "Booking placed! The provider will confirm shortly.",
                            Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProviderDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        providerId = getIntent().getStringExtra(Constants.EXTRA_PROVIDER_ID);
        if (providerId == null) providerId = getIntent().getStringExtra("provider_id");

        providerViewModel  = new ViewModelProvider(this).get(ProviderViewModel.class);
        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        authViewModel      = new ViewModelProvider(this).get(AuthViewModel.class);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        binding.fabCart.setOnClickListener(v ->
                startActivity(new Intent(this, CartActivity.class)));

        // "Call Provider" button — hidden until phone number is available
        binding.btnCallProvider.setVisibility(View.GONE);
        binding.btnCallProvider.setOnClickListener(v -> dialProvider());

        setupEquipmentRecyclerView();
        loadProviderDetails();
        loadEquipment();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateFabCartBadge();
    }

    // ── RecyclerView ──────────────────────────────────────────────────────

    private void setupEquipmentRecyclerView() {
        equipmentAdapter = new EquipmentUserAdapter(this::showDatePicker, this::handleAddToCart);
        binding.rvEquipment.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEquipment.setAdapter(equipmentAdapter);
    }

    // ── Cart ──────────────────────────────────────────────────────────────

    private void handleAddToCart(Equipment equipment) {
        CartItem item = new CartItem(equipment, providerId, providerName);
        boolean added = CartManager.getInstance().addItem(item);
        Toast.makeText(this,
                added ? "\"" + equipment.getName() + "\" added to cart!"
                      : "\"" + equipment.getName() + "\" is already in your cart.",
                Toast.LENGTH_SHORT).show();
        updateFabCartBadge();
    }

    private void updateFabCartBadge() {
        int count = CartManager.getInstance().getItemCount();
        if (count > 0) {
            binding.tvFabCartCount.setVisibility(View.VISIBLE);
            binding.tvFabCartCount.setText(count > 99 ? "99+" : String.valueOf(count));
        } else {
            binding.tvFabCartCount.setVisibility(View.GONE);
        }
    }

    // ── Data loading ──────────────────────────────────────────────────────

    private void loadProviderDetails() {
        providerViewModel.loadProviderById(providerId);
        providerViewModel.providerDetail.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                Provider p = resource.data;
                providerName = p.getBusinessName();
                binding.tvProviderName.setText(providerName);
                binding.tvProviderLocation.setText(p.getLocation());
                binding.ratingBar.setRating(p.getRating());
                binding.tvRating.setText(
                        String.format(Locale.getDefault(), "%.1f", p.getRating()));

                // Show masked phone + enable Call button
                if (p.getPhone() != null && !p.getPhone().isEmpty()) {
                    providerPhone = p.getPhone();
                    String masked = maskPhone(providerPhone);
                    binding.tvProviderPhone.setText("📞 " + masked);
                    binding.tvProviderPhone.setVisibility(View.VISIBLE);
                    binding.btnCallProvider.setVisibility(View.VISIBLE);
                } else {
                    binding.tvProviderPhone.setVisibility(View.GONE);
                    binding.btnCallProvider.setVisibility(View.GONE);
                }

                if (p.getProfileImageUrl() != null && !p.getProfileImageUrl().isEmpty()) {
                    Glide.with(this)
                            .load(p.getProfileImageUrl())
                            .placeholder(R.drawable.ic_person)
                            .into(binding.ivProviderImage);
                }
            }
        });
    }

    private void loadEquipment() {
        equipmentViewModel.loadEquipmentForProvider(providerId);
        equipmentViewModel.equipmentList.observe(this, resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess()) {
                equipmentAdapter.submitList(resource.data);
            }
        });
    }

    // ── Call Provider ─────────────────────────────────────────────────────

    private void dialProvider() {
        if (providerPhone == null) return;
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.CALL_PHONE}, CALL_PERMISSION_RC);
            return;
        }
        placeCall();
    }

    private void placeCall() {
        startActivity(new Intent(Intent.ACTION_CALL,
                Uri.parse("tel:" + providerPhone)));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CALL_PERMISSION_RC
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            placeCall();
        } else {
            Toast.makeText(this, "Phone call permission denied", Toast.LENGTH_SHORT).show();
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /** Shows first 6 digits then ****. E.g. "077123****" */
    private String maskPhone(String phone) {
        if (phone.length() <= 6) return phone;
        return phone.substring(0, 6) + "****";
    }

    // ── Book Now flow ─────────────────────────────────────────────────────

    private void showDatePicker(Equipment equipment) {
        Calendar cal = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(this,
                (view, year, month, day) -> {
                    String date = String.format(Locale.getDefault(), "%04d-%02d-%02d",
                            year, month + 1, day);
                    openCheckout(equipment, date);
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.show();
    }

    private void openCheckout(Equipment equipment, String date) {
        String userEmail = (authViewModel.getCurrentUser() != null)
                ? authViewModel.getCurrentUser().getEmail() : "";

        Intent intent = new Intent(this, BookingCheckoutActivity.class);
        intent.putExtra(Constants.EXTRA_EQUIPMENT_ID,                  equipment.getEquipmentId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_EQUIPMENT_NAME,  equipment.getName());
        intent.putExtra(Constants.EXTRA_PROVIDER_ID,                   providerId);
        intent.putExtra(BookingCheckoutActivity.EXTRA_BOOKING_DATE,    date);
        intent.putExtra(BookingCheckoutActivity.EXTRA_USER_EMAIL,      userEmail);
        intent.putExtra(BookingCheckoutActivity.EXTRA_PRICE_PER_DAY,   equipment.getPricePerDay());
        checkoutLauncher.launch(intent);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

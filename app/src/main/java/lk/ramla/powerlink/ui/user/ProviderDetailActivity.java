package lk.ramla.powerlink.ui.user;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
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
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import androidx.core.util.Pair;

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

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class ProviderDetailActivity extends AppCompatActivity {

    private static final int CALL_PERMISSION_RC = 102;

    private ActivityProviderDetailBinding binding;
    private ProviderViewModel  providerViewModel;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel      authViewModel;
    private EquipmentUserAdapter equipmentAdapter;
    private String  providerId;
    private String  providerName  = "";
    private String  providerPhone = null;
    private double  providerLat   = 0.0;
    private double  providerLng   = 0.0;
    private String  providerAddress = "";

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
                binding.collapsingToolbar.setTitle(providerName);
                binding.tvProviderLocation.setText(p.getLocation());
                // Only show a meaningful rating if at least one user has rated
                if (p.getTotalRatings() > 0) {
                    binding.ratingBar.setRating(p.getRating());
                    binding.tvRating.setText(
                            String.format(Locale.getDefault(), "%.1f (%d)", p.getRating(), p.getTotalRatings()));
                } else {
                    binding.ratingBar.setRating(0);
                    binding.tvRating.setText("No ratings yet");
                }

                // Store coordinates for directions button
                providerLat     = p.getLatitude();
                providerLng     = p.getLongitude();
                providerAddress = p.getAddress() != null ? p.getAddress()
                        : (p.getLocation() != null ? p.getLocation() : "");

                boolean hasLocation = providerLat != 0.0 || providerLng != 0.0
                        || !providerAddress.isEmpty();
                boolean hasPhone = p.getPhone() != null && !p.getPhone().isEmpty();

                // ── Phone button ──────────────────────────────────────────
                if (hasPhone) {
                    providerPhone = p.getPhone();
                    binding.tvProviderPhone.setText("📞 " + maskPhone(providerPhone));
                    binding.tvProviderPhone.setVisibility(View.VISIBLE);
                    binding.btnCallProvider.setVisibility(View.VISIBLE);
                } else {
                    binding.tvProviderPhone.setVisibility(View.GONE);
                    binding.btnCallProvider.setVisibility(View.GONE);
                }

                // ── View on Map button ────────────────────────────────────
                // Shows the provider's pin on the map so the user can see
                // where they are located before booking. Turn-by-turn
                // directions live on the Provider Dashboard (delivery flow).
                if (hasLocation) {
                    binding.btnDirections.setVisibility(View.VISIBLE);
                    binding.btnDirections.setText("View on Map");
                    binding.btnDirections.setOnClickListener(v -> openProviderOnMap());
                } else {
                    binding.btnDirections.setVisibility(View.GONE);
                }

                // ── Fix button widths ─────────────────────────────────────
                // If only one button is visible, give it full width.
                // If both are visible, they share the row equally (weight=1 each).
                adjustButtonWidths(hasPhone && hasLocation, hasPhone, hasLocation);

                if (p.getProfileImageUrl() != null && !p.getProfileImageUrl().isEmpty()) {
                    Glide.with(this)
                            .load(p.getProfileImageUrl())
                            .placeholder(R.drawable.ic_person)
                            .into(binding.ivProviderImage);
                }
            }
        });
    }

    /**
     * Adjusts button layout_width so text is never clipped.
     * - Both visible  → weight=1 each, share the row
     * - Only call     → call takes full width
     * - Only map      → map takes full width
     * - Neither       → nothing to do
     */
    private void adjustButtonWidths(boolean bothVisible, boolean callVisible, boolean mapVisible) {
        LinearLayout.LayoutParams callParams =
                (LinearLayout.LayoutParams) binding.btnCallProvider.getLayoutParams();
        LinearLayout.LayoutParams mapParams  =
                (LinearLayout.LayoutParams) binding.btnDirections.getLayoutParams();

        if (bothVisible) {
            // Equal split
            callParams.width  = 0;
            callParams.weight = 1;
            callParams.setMarginEnd((int)(8 * getResources().getDisplayMetrics().density));
            mapParams.width   = 0;
            mapParams.weight  = 1;
        } else if (callVisible) {
            // Call alone — full width
            callParams.width  = LinearLayout.LayoutParams.MATCH_PARENT;
            callParams.weight = 0;
            callParams.setMarginEnd(0);
        } else if (mapVisible) {
            // Map alone — full width
            mapParams.width  = LinearLayout.LayoutParams.MATCH_PARENT;
            mapParams.weight = 0;
        }

        binding.btnCallProvider.setLayoutParams(callParams);
        binding.btnDirections.setLayoutParams(mapParams);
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

    // ── Book Now flow — date range picker ─────────────────────────────────

    private void showDatePicker(Equipment equipment) {
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(DateValidatorPointForward.now())
                .build();

        MaterialDatePicker<Pair<Long, Long>> picker =
                MaterialDatePicker.Builder.<Pair<Long, Long>>dateRangePicker()
                        .setTitleText("Select rental dates for " + equipment.getName())
                        .setCalendarConstraints(constraints)
                        .setSelection(Pair.create(
                                MaterialDatePicker.todayInUtcMilliseconds(),
                                MaterialDatePicker.todayInUtcMilliseconds()))
                        .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection.first == null || selection.second == null) return;
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
            String startDate = sdf.format(new Date(selection.first));
            long diffMs  = selection.second - selection.first;
            int  numDays = Math.max(1, (int)(diffMs / (1000L * 60 * 60 * 24)) + 1);
            openCheckout(equipment, startDate, numDays);
        });

        picker.show(getSupportFragmentManager(), "DATE_RANGE_PICKER");
    }

    private void openCheckout(Equipment equipment, String startDate, int numDays) {
        String userEmail = (authViewModel.getCurrentUser() != null)
                ? authViewModel.getCurrentUser().getEmail() : "";

        Intent intent = new Intent(this, BookingCheckoutActivity.class);
        intent.putExtra(Constants.EXTRA_EQUIPMENT_ID,                  equipment.getEquipmentId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_EQUIPMENT_NAME,  equipment.getName());
        intent.putExtra(Constants.EXTRA_PROVIDER_ID,                   providerId);
        intent.putExtra(BookingCheckoutActivity.EXTRA_BOOKING_DATE,    startDate);
        intent.putExtra(BookingCheckoutActivity.EXTRA_NUM_DAYS,        numDays);
        intent.putExtra(BookingCheckoutActivity.EXTRA_USER_EMAIL,      userEmail);
        intent.putExtra(BookingCheckoutActivity.EXTRA_PRICE_PER_DAY,   equipment.getPricePerDay());
        checkoutLauncher.launch(intent);
    }

    // ── View on Map ───────────────────────────────────────────────────────
    // Opens the providers map focused on this provider's pin.
    // The user can see where the provider is located (useful before booking).
    // Turn-by-turn directions are NOT shown here — they live on the
    // Provider Dashboard, where the provider navigates TO the customer.

    private void openProviderOnMap() {
        if (providerLat == 0.0 && providerLng == 0.0 && providerAddress.isEmpty()) {
            Toast.makeText(this, "Location not available for this provider",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(this, lk.ramla.powerlink.ui.map.ProvidersMapActivity.class);
        intent.putExtra("focus_provider_id", providerId);
        intent.putExtra("focus_lat",         providerLat);
        intent.putExtra("focus_lng",         providerLng);
        startActivity(intent);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
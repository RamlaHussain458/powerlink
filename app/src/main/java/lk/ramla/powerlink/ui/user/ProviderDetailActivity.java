package lk.ramla.powerlink.ui.user;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.ui.auth.RegisterActivity;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.utils.PLToast;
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
    private ProviderViewModel providerViewModel;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel authViewModel;
    private EquipmentUserAdapter equipmentAdapter;
    private String providerId;
    private String providerName = "";
    private String providerPhone = null;
    private double providerLat = 0.0;
    private double providerLng = 0.0;
    private String providerAddress = "";

    private final ActivityResultLauncher<Intent> checkoutLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    PLToast.show(this, "Booking placed! The provider will confirm shortly.", PLToast.LONG);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProviderDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        providerId = getIntent().getStringExtra(Constants.EXTRA_PROVIDER_ID);
        if (providerId == null) providerId = getIntent().getStringExtra("provider_id");

        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);
        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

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


    private void setupEquipmentRecyclerView() {
        equipmentAdapter = new EquipmentUserAdapter(this::showDatePicker, this::handleAddToCart);
        binding.rvEquipment.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEquipment.setAdapter(equipmentAdapter);
    }


    private void handleAddToCart(Equipment equipment) {
        CartItem item = new CartItem(equipment, providerId, providerName);
        boolean added = CartManager.getInstance().addItem(item);
        PLToast.show(this,
                added ? "\"" + equipment.getName() + "\" added to cart!"
                        : "\"" + equipment.getName() + "\" is already in your cart.",
                PLToast.SHORT);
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


    private void loadProviderDetails() {
        providerViewModel.loadProviderById(providerId);
        providerViewModel.providerDetail.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                Provider p = resource.data;
                providerName = p.getBusinessName();
                binding.tvProviderName.setText(providerName);
                binding.collapsingToolbar.setTitle(providerName);
                binding.tvProviderLocation.setText(p.getLocation());

                if (p.getTotalRatings() > 0) {
                    binding.ratingBar.setRating(p.getRating());
                    binding.tvRating.setText(
                            String.format(Locale.getDefault(), "%.1f (%d)", p.getRating(), p.getTotalRatings()));
                } else {
                    binding.ratingBar.setRating(0);
                    binding.tvRating.setText("No ratings yet");
                }

                providerLat = p.getLatitude();
                providerLng = p.getLongitude();
                providerAddress = p.getAddress() != null ? p.getAddress()
                        : (p.getLocation() != null ? p.getLocation() : "");

                boolean hasLocation = providerLat != 0.0 || providerLng != 0.0 || !providerAddress.isEmpty();
                boolean hasPhone = p.getPhone() != null && !p.getPhone().isEmpty();

                if (hasPhone) {
                    providerPhone = p.getPhone();
                    binding.tvProviderPhone.setText("📞 " + maskPhone(providerPhone));
                    binding.tvProviderPhone.setVisibility(View.VISIBLE);
                    binding.btnCallProvider.setVisibility(View.VISIBLE);
                } else {
                    binding.tvProviderPhone.setVisibility(View.GONE);
                    binding.btnCallProvider.setVisibility(View.GONE);
                }

                if (hasLocation) {
                    binding.btnDirections.setVisibility(View.VISIBLE);
                    binding.btnDirections.setText("View on Map");
                    binding.btnDirections.setOnClickListener(v -> openProviderOnMap());
                } else {
                    binding.btnDirections.setVisibility(View.GONE);
                }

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

    private void adjustButtonWidths(boolean bothVisible, boolean callVisible, boolean mapVisible) {
        LinearLayout.LayoutParams callParams =
                (LinearLayout.LayoutParams) binding.btnCallProvider.getLayoutParams();
        LinearLayout.LayoutParams mapParams =
                (LinearLayout.LayoutParams) binding.btnDirections.getLayoutParams();

        if (bothVisible) {
            callParams.width = 0;
            callParams.weight = 1;
            callParams.setMarginEnd((int) (8 * getResources().getDisplayMetrics().density));
            mapParams.width = 0;
            mapParams.weight = 1;
        } else if (callVisible) {
            callParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
            callParams.weight = 0;
            callParams.setMarginEnd(0);
        } else if (mapVisible) {
            mapParams.width = LinearLayout.LayoutParams.MATCH_PARENT;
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
        startActivity(new Intent(Intent.ACTION_CALL, Uri.parse("tel:" + providerPhone)));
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
            PLToast.show(this, "Phone call permission denied", PLToast.SHORT);
        }
    }


    private String maskPhone(String phone) {
        if (phone.length() <= 6) return phone;
        return phone.substring(0, 6) + "****";
    }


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
            long diffMs = selection.second - selection.first;
            int numDays = Math.max(1, (int) (diffMs / (1000L * 60 * 60 * 24)) + 1);
            openCheckout(equipment, startDate, numDays);
        });

        picker.show(getSupportFragmentManager(), "DATE_RANGE_PICKER");
    }

    private void openCheckout(Equipment equipment, String startDate, int numDays) {
        if (authViewModel.getCurrentUser() == null) {
            showLoginRequiredForCheckout();
            return;
        }

        String userEmail = authViewModel.getCurrentUser().getEmail();

        Intent intent = new Intent(this, BookingCheckoutActivity.class);
        intent.putExtra(Constants.EXTRA_EQUIPMENT_ID, equipment.getEquipmentId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_EQUIPMENT_NAME, equipment.getName());
        intent.putExtra(Constants.EXTRA_PROVIDER_ID, providerId);
        intent.putExtra(BookingCheckoutActivity.EXTRA_BOOKING_DATE, startDate);
        intent.putExtra(BookingCheckoutActivity.EXTRA_NUM_DAYS, numDays);
        intent.putExtra(BookingCheckoutActivity.EXTRA_USER_EMAIL, userEmail);
        intent.putExtra(BookingCheckoutActivity.EXTRA_PRICE_PER_DAY, equipment.getPricePerDay());
        checkoutLauncher.launch(intent);
    }

    private void showLoginRequiredForCheckout() {
        new AlertDialog.Builder(this)
                .setTitle("Login Required")
                .setMessage("Please log in or create an account to complete your booking.")
                .setPositiveButton("Login", (d, w) ->
                        startActivity(new Intent(this, LoginActivity.class)))
                .setNegativeButton("Register", (d, w) ->
                        startActivity(new Intent(this, RegisterActivity.class)))
                .setNeutralButton("Cancel", null)
                .show();
    }


    private void openProviderOnMap() {
        if (providerLat == 0.0 && providerLng == 0.0 && providerAddress.isEmpty()) {
            PLToast.show(this, "Location not available for this provider", PLToast.SHORT);
            return;
        }
        Intent intent = new Intent(this, lk.ramla.powerlink.ui.map.ProvidersMapActivity.class);
        intent.putExtra("focus_provider_id", providerId);
        intent.putExtra("focus_lat", providerLat);
        intent.putExtra("focus_lng", providerLng);
        startActivity(intent);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

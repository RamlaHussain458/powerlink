package lk.ramla.powerlink.ui.user;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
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
 * ProviderDetailActivity
 *
 * Shows a provider's profile and equipment list.
 * Each equipment row has two actions:
 *   • "Book Now" — date picker → BookingCheckoutActivity
 *   • "Add to Cart" — adds equipment to CartManager (singleton); shows snackbar
 *
 * Cart icon in the toolbar opens CartActivity directly from this screen.
 */
public class ProviderDetailActivity extends AppCompatActivity {

    private ActivityProviderDetailBinding binding;
    private ProviderViewModel  providerViewModel;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel      authViewModel;
    private EquipmentUserAdapter equipmentAdapter;
    private String  providerId;
    private String  providerName = "";   // filled when provider details arrive

    // Result launcher — react to checkout completion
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

        // Cart icon in toolbar → open CartActivity
        binding.fabCart.setOnClickListener(v ->
                startActivity(new Intent(this, CartActivity.class)));

        setupEquipmentRecyclerView();
        loadProviderDetails();
        loadEquipment();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Update toolbar cart badge whenever we return from CartActivity
        updateFabCartBadge();
    }

    // =========================================================================
    // RecyclerView
    // =========================================================================

    private void setupEquipmentRecyclerView() {
        equipmentAdapter = new EquipmentUserAdapter(this::showDatePicker, this::handleAddToCart);
        binding.rvEquipment.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEquipment.setAdapter(equipmentAdapter);
    }

    // =========================================================================
    // Cart
    // =========================================================================

    private void handleAddToCart(Equipment equipment) {
        CartItem item = new CartItem(equipment, providerId, providerName);
        boolean added = CartManager.getInstance().addItem(item);
        if (added) {
            Toast.makeText(this,
                    "\"" + equipment.getName() + "\" added to cart!",
                    Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this,
                    "\"" + equipment.getName() + "\" is already in your cart.",
                    Toast.LENGTH_SHORT).show();
        }
        updateFabCartBadge();
    }

    /** Shows item count on the floating cart button. */
    private void updateFabCartBadge() {
        int count = CartManager.getInstance().getItemCount();
        if (count > 0) {
            binding.tvFabCartCount.setVisibility(View.VISIBLE);
            binding.tvFabCartCount.setText(count > 99 ? "99+" : String.valueOf(count));
        } else {
            binding.tvFabCartCount.setVisibility(View.GONE);
        }
    }

    // =========================================================================
    // Data loading
    // =========================================================================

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

    // =========================================================================
    // Book Now flow
    // =========================================================================

    /** Step 1 — pick a date, then go to checkout */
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
        // Only allow future dates
        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.show();
    }

    /** Step 2 — launch BookingCheckoutActivity */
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
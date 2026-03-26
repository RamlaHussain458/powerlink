package lk.ramla.powerlink.ui.user;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;
import java.util.Locale;

import lk.ramla.powerlink.adapter.CartAdapter;
import lk.ramla.powerlink.databinding.ActivityCartBinding;
import lk.ramla.powerlink.model.CartItem;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.utils.Constants;

/**
 * CartActivity — shows all items the user has added to their cart.
 *
 * Fixes applied:
 *  • WindowCompat.setDecorFitsSystemWindows(false) draws behind system bars so
 *    the toolbar respects the status bar and the checkout button respects the nav bar.
 *  • WindowInsets listener on btn_checkout adds exact nav-bar bottom padding at runtime.
 *  • DatePickerDialog in CartAdapter now blocks past dates via setMinDate().
 */
public class CartActivity extends AppCompatActivity {

    private ActivityCartBinding binding;
    private CartAdapter         adapter;
    private CartManager         cartManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Draw edge-to-edge so the toolbar sits under the status bar correctly
        // and we can apply precise insets to the checkout button.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityCartBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        cartManager = CartManager.getInstance();

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("My Cart");
        }

        // Push the checkout button up by exactly the system navigation bar height
        // so it never overlaps the gesture bar or 3-button nav.
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            binding.btnCheckout.setPadding(
                    binding.btnCheckout.getPaddingLeft(),
                    binding.btnCheckout.getPaddingTop(),
                    binding.btnCheckout.getPaddingRight(),
                    navBarHeight + getResources().getDimensionPixelSize(
                            com.google.android.material.R.dimen.m3_btn_content_padding_bottom));
            return insets;
        });

        setupRecyclerView();
        updateTotal();

        binding.btnCheckout.setOnClickListener(v -> attemptCheckout());
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    // -------------------------------------------------------------------------
    // RecyclerView
    // -------------------------------------------------------------------------

    private void setupRecyclerView() {
        List<CartItem> items = cartManager.getItems();

        if (items.isEmpty()) {
            showEmptyState();
            return;
        }

        adapter = new CartAdapter(items, position -> {
            cartManager.removeItem(position);
            adapter.notifyItemRemoved(position);
            updateTotal();
            if (cartManager.isEmpty()) showEmptyState();
        });

        binding.rvCart.setLayoutManager(new LinearLayoutManager(this));
        binding.rvCart.setAdapter(adapter);
        binding.rvCart.setVisibility(View.VISIBLE);
        binding.tvEmptyCart.setVisibility(View.GONE);
        binding.btnCheckout.setVisibility(View.VISIBLE);
    }

    private void showEmptyState() {
        binding.rvCart.setVisibility(View.GONE);
        binding.tvEmptyCart.setVisibility(View.VISIBLE);
        binding.tvGrandTotal.setVisibility(View.GONE);
        binding.btnCheckout.setVisibility(View.GONE);
    }

    private void updateTotal() {
        double total = cartManager.grandTotal();
        binding.tvGrandTotal.setText(
                String.format(Locale.getDefault(), "Total: Rs. %.2f", total));
        binding.tvGrandTotal.setVisibility(View.VISIBLE);
    }

    // -------------------------------------------------------------------------
    // Checkout
    // -------------------------------------------------------------------------

    private void attemptCheckout() {
        List<CartItem> items = cartManager.getItems();

        // Validate every item has a date
        for (CartItem item : items) {
            if (item.getBookingDate().isEmpty()) {
                Toast.makeText(this,
                        "Please select a booking date for: " + item.getEquipment().getName(),
                        Toast.LENGTH_LONG).show();
                return;
            }
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        CartItem first = items.get(0);

        Intent intent = new Intent(this, BookingCheckoutActivity.class);
        intent.putExtra(Constants.EXTRA_EQUIPMENT_ID,    first.getEquipment().getEquipmentId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_EQUIPMENT_NAME, first.getEquipment().getName());
        intent.putExtra(Constants.EXTRA_PROVIDER_ID,     first.getProviderId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_BOOKING_DATE,   first.getBookingDate());
        intent.putExtra(BookingCheckoutActivity.EXTRA_USER_EMAIL,     user.getEmail());
        intent.putExtra(BookingCheckoutActivity.EXTRA_PRICE_PER_DAY,  first.getEquipment().getPricePerDay());
        intent.putExtra("cart_items_json", buildCartJson(items));
        startActivityForResult(intent, 100);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK) {
            cartManager.clear();
            Toast.makeText(this, "Checkout complete!", Toast.LENGTH_SHORT).show();
            finish();
        }
    }

    private String buildCartJson(List<CartItem> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            CartItem c = items.get(i);
            if (i > 0) sb.append(",");
            sb.append("{")
                    .append("\"equipmentId\":\"").append(esc(c.getEquipment().getEquipmentId())).append("\",")
                    .append("\"equipmentName\":\"").append(esc(c.getEquipment().getName())).append("\",")
                    .append("\"providerId\":\"").append(esc(c.getProviderId())).append("\",")
                    .append("\"bookingDate\":\"").append(esc(c.getBookingDate())).append("\",")
                    .append("\"pricePerDay\":").append(c.getEquipment().getPricePerDay())
                    .append("}");
        }
        return sb.append("]").toString();
    }

    private String esc(String s) { return s == null ? "" : s.replace("\"", "\\\""); }
}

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

public class CartActivity extends AppCompatActivity {

    private ActivityCartBinding binding;
    private CartAdapter         adapter;
    private CartManager         cartManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityCartBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        cartManager = CartManager.getInstance();

        // Toolbar
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("My Cart");
        }

        // Apply nav bar inset to checkout button bottom margin
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) binding.btnCheckout.getLayoutParams();
            lp.bottomMargin = navBarHeight + (int)(16 * getResources().getDisplayMetrics().density);
            binding.btnCheckout.setLayoutParams(lp);
            return insets;
        });

        // "Browse Equipment" CTA on the empty state goes back to the previous screen
        binding.btnBrowse.setOnClickListener(v -> finish());

        setupRecyclerView();

        binding.btnCheckout.setOnClickListener(v -> attemptCheckout());
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    // ── RecyclerView ──────────────────────────────────────────────────────────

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
        showCartState();
    }

    private void showEmptyState() {
        binding.layoutEmptyCart.setVisibility(View.VISIBLE);
        binding.rvCart.setVisibility(View.GONE);
        binding.layoutCartFooter.setVisibility(View.GONE);
    }

    private void showCartState() {
        binding.layoutEmptyCart.setVisibility(View.GONE);
        binding.rvCart.setVisibility(View.VISIBLE);
        binding.layoutCartFooter.setVisibility(View.VISIBLE);
        binding.btnCheckout.setVisibility(View.VISIBLE);
        updateTotal();
    }

    private void updateTotal() {
        double total = cartManager.grandTotal();
        binding.tvGrandTotal.setText(
                String.format(Locale.getDefault(), "Rs. %.2f", total));
    }

    // ── Checkout ──────────────────────────────────────────────────────────────

    private void attemptCheckout() {
        List<CartItem> items = cartManager.getItems();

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

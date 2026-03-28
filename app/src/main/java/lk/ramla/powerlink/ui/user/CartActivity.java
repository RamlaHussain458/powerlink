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

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import lk.ramla.powerlink.adapter.CartAdapter;
import lk.ramla.powerlink.databinding.ActivityCartBinding;
import lk.ramla.powerlink.model.BookingDetails;
import lk.ramla.powerlink.model.CartItem;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.utils.Constants;

/**
 * CartActivity
 *
 * Multi-item checkout flow:
 *   1. User sets a start date AND number of days per item in the cart.
 *   2. Footer shows per-item subtotals, one delivery charge for the whole order,
 *      and grand total — all updating live as the user adjusts days.
 *   3. "Proceed to Checkout" validates every item has a date, then opens
 *      BookingCheckoutActivity with the FIRST item's details + the full cart
 *      JSON so payment covers the grand total.
 *   4. On payment success, BookingCheckoutActivity returns RESULT_OK and
 *      CartActivity writes one Firestore booking document per cart item,
 *      each with its own bookingDate, endDate, numberOfDays, and subtotal.
 *      The single delivery charge is recorded on the first item only.
 */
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

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("My Cart");
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) binding.btnCheckout.getLayoutParams();
            lp.bottomMargin = navBarHeight + (int)(16 * getResources().getDisplayMetrics().density);
            binding.btnCheckout.setLayoutParams(lp);
            return insets;
        });

        binding.btnBrowse.setOnClickListener(v -> finish());
        setupRecyclerView();
        binding.btnCheckout.setOnClickListener(v -> attemptCheckout());
    }

    @Override
    public boolean onSupportNavigateUp() { finish(); return true; }

    // ── RecyclerView ──────────────────────────────────────────────────────

    private void setupRecyclerView() {
        List<CartItem> items = cartManager.getItems();
        if (items.isEmpty()) { showEmptyState(); return; }

        adapter = new CartAdapter(
                items,
                position -> {
                    cartManager.removeItem(position);
                    adapter.notifyItemRemoved(position);
                    refreshFooter();
                    if (cartManager.isEmpty()) showEmptyState();
                },
                this::refreshFooter   // called whenever date or days change
        );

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
        refreshFooter();
    }

    /** Recomputes and displays subtotal, delivery charge, and grand total. */
    private void refreshFooter() {
        double subtotal  = cartManager.itemsSubtotal();
        double delivery  = cartManager.deliveryCharge();
        double grand     = cartManager.grandTotal();

        binding.tvSubtotal.setText(String.format(Locale.getDefault(), "Rs. %.2f", subtotal));

        if (delivery > 0) {
            binding.layoutDeliveryCharge.setVisibility(View.VISIBLE);
            binding.tvDeliveryCharge.setText(
                    String.format(Locale.getDefault(), "Rs. %.2f", delivery));
        } else {
            binding.layoutDeliveryCharge.setVisibility(View.GONE);
        }

        binding.tvGrandTotal.setText(
                String.format(Locale.getDefault(), "Rs. %.2f", grand));
    }

    // ── Checkout ──────────────────────────────────────────────────────────

    private void attemptCheckout() {
        List<CartItem> items = cartManager.getItems();

        // Validate every item has a start date
        for (CartItem item : items) {
            if (item.getBookingDate().isEmpty()) {
                Toast.makeText(this,
                        "Please select a start date for: " + item.getEquipment().getName(),
                        Toast.LENGTH_LONG).show();
                return;
            }
        }

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        // Send the first item to BookingCheckoutActivity for PayHere payment.
        // The TOTAL passed is the cart grand total (all items + delivery).
        CartItem first = items.get(0);
        double grandTotal = cartManager.grandTotal();

        Intent intent = new Intent(this, BookingCheckoutActivity.class);
        intent.putExtra(Constants.EXTRA_EQUIPMENT_ID,                   first.getEquipment().getEquipmentId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_EQUIPMENT_NAME,   first.getEquipment().getName());
        intent.putExtra(Constants.EXTRA_PROVIDER_ID,                    first.getProviderId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_BOOKING_DATE,     first.getBookingDate());
        intent.putExtra(BookingCheckoutActivity.EXTRA_USER_EMAIL,       user.getEmail());
        intent.putExtra(BookingCheckoutActivity.EXTRA_PRICE_PER_DAY,    first.getEquipment().getPricePerDay());
        intent.putExtra(BookingCheckoutActivity.EXTRA_NUM_DAYS,         first.getNumberOfDays());
        intent.putExtra(BookingCheckoutActivity.EXTRA_CART_GRAND_TOTAL, grandTotal);
        intent.putExtra(BookingCheckoutActivity.EXTRA_IS_CART_CHECKOUT, true);
        startActivityForResult(intent, 100);
    }

    /**
     * Called after PayHere confirms payment.
     * Creates one Firestore booking document per cart item.
     * Delivery charge is recorded on the first item only (it's per-order).
     */
    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 100 && resultCode == RESULT_OK) {
            String paymentOrderId   = (data != null) ? data.getStringExtra("payment_order_id") : "";
            String shippingName     = (data != null) ? data.getStringExtra("shipping_name")    : "";
            String deliveryAddress  = (data != null) ? data.getStringExtra("delivery_address") : "";
            saveAllBookings(
                    paymentOrderId    != null ? paymentOrderId   : "",
                    shippingName      != null ? shippingName     : "",
                    deliveryAddress   != null ? deliveryAddress  : "");
        }
    }

    private void saveAllBookings(String paymentOrderId, String shippingName, String deliveryAddress) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        List<CartItem> items    = cartManager.getItems();
        FirebaseFirestore db    = FirebaseFirestore.getInstance();
        double delivery         = cartManager.deliveryCharge();
        AtomicInteger remaining = new AtomicInteger(items.size());

        for (int i = 0; i < items.size(); i++) {
            CartItem item    = items.get(i);
            boolean isFirst  = (i == 0);
            String bookingId = UUID.randomUUID().toString();

            BookingDetails details = new BookingDetails();
            details.setBookingId(bookingId);
            details.setUserId(user.getUid());
            details.setProviderId(item.getProviderId());
            details.setEquipmentId(item.getEquipment().getEquipmentId());
            details.setEquipmentName(item.getEquipment().getName());
            details.setProviderName(item.getProviderName());
            details.setUserEmail(user.getEmail() != null ? user.getEmail() : "");
            details.setPricePerDay(item.getEquipment().getPricePerDay());
            details.setBookingDate(item.getBookingDate());
            details.setEndDate(computeEndDate(item.getBookingDate(), item.getNumberOfDays()));
            details.setNumberOfDays(item.getNumberOfDays());
            details.setStatus(Constants.BOOKING_CONFIRMED);
            details.setCreatedAt(Timestamp.now());
            details.setPaymentStatus("PAID");
            details.setPaymentOrderId(paymentOrderId);
            details.setDeliveryAddress(deliveryAddress);

            double itemSubtotal = item.subtotal();
            // Delivery charge only on the first item to avoid double-counting
            double itemDelivery = isFirst ? delivery : 0.0;
            details.setSubtotal(itemSubtotal);
            details.setDeliveryCharge(itemDelivery);
            details.setTotalAmount(itemSubtotal + itemDelivery);

            db.collection(Constants.COLLECTION_BOOKINGS)
                    .document(bookingId)
                    .set(details)
                    .addOnSuccessListener(unused -> {
                        // Notify the provider — use the shipping name the user typed,
                        // which is more reliable than Firebase Auth displayName.
                        saveProviderNotification(db, item.getProviderId(),
                                item.getEquipment().getName(),
                                item.getBookingDate(), item.getNumberOfDays(),
                                user.getEmail() != null ? user.getEmail() : "",
                                shippingName);
                        if (remaining.decrementAndGet() == 0) {
                            onAllBookingsSaved();
                        }
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this,
                                "Failed to save booking for: " + item.getEquipment().getName(),
                                Toast.LENGTH_SHORT).show();
                        if (remaining.decrementAndGet() == 0) {
                            onAllBookingsSaved();
                        }
                    });
        }
    }

    private void onAllBookingsSaved() {
        cartManager.clear();
        Toast.makeText(this, "All bookings confirmed!", Toast.LENGTH_LONG).show();
        finish();
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /** Inclusive end date = startDate + (numberOfDays - 1). */
    private String computeEndDate(String startDate, int numberOfDays) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            java.util.Date start = sdf.parse(startDate);
            Calendar cal = Calendar.getInstance();
            cal.setTime(start);
            cal.add(Calendar.DAY_OF_YEAR, numberOfDays - 1);
            return sdf.format(cal.getTime());
        } catch (Exception e) {
            return startDate;
        }
    }

    private void saveProviderNotification(FirebaseFirestore db,
                                          String providerId,
                                          String equipmentName,
                                          String startDate,
                                          int numberOfDays,
                                          String userEmail,
                                          String userName) {
        if (providerId == null || providerId.isEmpty()) return;
        String docId = db.collection("providers").document(providerId)
                .collection("notifications").document().getId();
        // Use the shipping name typed during checkout; fall back to email prefix if blank.
        String displayName = (userName != null && !userName.isEmpty())
                ? userName
                : (userEmail.contains("@") ? userEmail.substring(0, userEmail.indexOf('@')) : userEmail);
        String message = "New booking from " + displayName
                + " (" + userEmail + ")"
                + "\nEquipment: " + equipmentName
                + "\nDate: " + startDate
                + (numberOfDays > 1 ? " \u00b7 " + numberOfDays + " days" : "");
        Map<String, Object> data = new HashMap<>();
        data.put("notificationId", docId);
        data.put("type",           "booking");
        data.put("title",          "New Booking");
        data.put("message",        message);
        data.put("read",           false);
        data.put("createdAt",      Timestamp.now());
        db.collection("providers").document(providerId)
                .collection("notifications").document(docId)
                .set(data)
                .addOnFailureListener(e ->
                        android.util.Log.e("CartActivity", "saveProviderNotif failed", e));
    }
}

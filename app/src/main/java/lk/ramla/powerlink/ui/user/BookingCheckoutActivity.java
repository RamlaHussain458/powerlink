package lk.ramla.powerlink.ui.user;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Locale;
import java.util.UUID;

import androidx.core.util.Pair;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;

import lk.payhere.androidsdk.PHConstants;
import lk.payhere.androidsdk.PHMainActivity;
import lk.payhere.androidsdk.PHResponse;
import lk.payhere.androidsdk.model.InitRequest;
import lk.payhere.androidsdk.model.StatusResponse;
import lk.ramla.powerlink.databinding.ActivityBookingCheckoutBinding;
import lk.ramla.powerlink.model.BookingDetails;
import lk.ramla.powerlink.utils.Constants;

/**
 * Full checkout screen for PowerLink bookings.
 *
 * Receives via Intent extras:
 *   EXTRA_EQUIPMENT_ID, EXTRA_EQUIPMENT_NAME, EXTRA_PROVIDER_ID,
 *   "price_per_day" (double), "booking_date" (String), "user_email" (String)
 *
 * Flow:
 *   1. User fills shipping details (+ optional billing)
 *   2. Tap "Pay Now" → PayHere sandbox
 *   3. On success → save BookingDetails to Firestore with status CONFIRMED → finish with RESULT_OK
 *   4. On cancel / failure → show error, stay on screen
 *
 * FIX 1: Status is now set to BOOKING_CONFIRMED (not BOOKING_PENDING) immediately
 *        after a successful payment. Payment is proof of intent — no provider
 *        approval step is needed.
 */
public class BookingCheckoutActivity extends AppCompatActivity {
    private String currentOrderId;

    // Intent extras keys
    public static final String EXTRA_EQUIPMENT_NAME     = "equipment_name";
    public static final String EXTRA_PRICE_PER_DAY      = "price_per_day";
    public static final String EXTRA_BOOKING_DATE       = "booking_date";
    public static final String EXTRA_USER_EMAIL         = "user_email";
    /** Number of days pre-selected in the cart (optional; defaults to 1). */
    public static final String EXTRA_NUM_DAYS           = "num_days";
    /**
     * When coming from CartActivity, the grand total covers ALL cart items.
     * BookingCheckoutActivity uses this for PayHere instead of computing its own total.
     */
    public static final String EXTRA_CART_GRAND_TOTAL   = "cart_grand_total";
    /** True when launched from CartActivity (multi-item flow). */
    public static final String EXTRA_IS_CART_CHECKOUT   = "is_cart_checkout";

    // PayHere sandbox credentials — replace with your real merchant credentials
    private static final String PAYHERE_MERCHANT_ID = "1227014";
    private static final String PAYHERE_MERCHANT_SECRET = "MjUwMTUxNzQzNjM0MjY5ODcwNTUxMjEwOTI2Mjc4Mjc5Nzc4OTg5NQ==";

    private ActivityBookingCheckoutBinding binding;
    private FirebaseFirestore db;
    private FirebaseAuth auth;

    private String equipmentId;
    private String equipmentName;
    private String providerId;
    private String bookingDate;
    private String userEmail;
    private double pricePerDay;

    private int    numberOfDays    = 1;     // user-selectable, min 1
    private double subtotal        = 0;     // pricePerDay * numberOfDays
    private double deliveryCharge  = 0;     // flat fee when subtotal < threshold
    private double totalAmount     = 0;     // subtotal + deliveryCharge

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Draw edge-to-edge so status bar and nav bar are handled via insets
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityBookingCheckoutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Apply nav bar inset to Pay Now button so it never hides behind gesture bar
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBarHeight = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) binding.btnPayNow.getLayoutParams();
            lp.bottomMargin = navBarHeight + (int)(8 * getResources().getDisplayMetrics().density);
            binding.btnPayNow.setLayoutParams(lp);
            return insets;
        });

        db   = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        // --- Read extras ---
        equipmentId   = getIntent().getStringExtra(Constants.EXTRA_EQUIPMENT_ID);
        equipmentName = getIntent().getStringExtra(EXTRA_EQUIPMENT_NAME);
        providerId    = getIntent().getStringExtra(Constants.EXTRA_PROVIDER_ID);
        bookingDate   = getIntent().getStringExtra(EXTRA_BOOKING_DATE);
        userEmail     = getIntent().getStringExtra(EXTRA_USER_EMAIL);
        pricePerDay   = getIntent().getDoubleExtra(EXTRA_PRICE_PER_DAY, 0);
        numberOfDays  = getIntent().getIntExtra(EXTRA_NUM_DAYS, 1);

        boolean isCartCheckout = getIntent().getBooleanExtra(EXTRA_IS_CART_CHECKOUT, false);
        double cartGrandTotal  = getIntent().getDoubleExtra(EXTRA_CART_GRAND_TOTAL, -1);

        // Initial pricing
        recalculatePricing();

        // When launched from CartActivity the grand total covers ALL cart items.
        // Override our single-item calculation so PayHere charges the right amount.
        if (isCartCheckout && cartGrandTotal > 0) {
            totalAmount = cartGrandTotal;
        }

        // --- Toolbar ---
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Checkout");
        }

        // --- Summary card ---
        binding.tvEquipmentName.setText(equipmentName);
        refreshSummaryUI();

        // --- Date-range picker (replaces +/- stepper) ---
        if (binding.btnDaysDecrease != null) binding.btnDaysDecrease.setVisibility(View.GONE);
        if (binding.tvDaysCount     != null) binding.tvDaysCount.setVisibility(View.GONE);
        if (binding.btnDaysIncrease != null) binding.btnDaysIncrease.setVisibility(View.GONE);
        // tvBookingDate now acts as the "Select dates" chip
        binding.tvBookingDate.setOnClickListener(v -> openDateRangePicker());

        // --- Collapsible shipping section ---
        binding.btnToggleShipping.setOnClickListener(v -> {
            if (binding.layoutShippingBody.getVisibility() == View.GONE) {
                binding.layoutShippingBody.setVisibility(View.VISIBLE);
                binding.btnToggleShipping.setRotation(180f);
            } else {
                binding.layoutShippingBody.setVisibility(View.GONE);
                binding.btnToggleShipping.setRotation(0f);
            }
        });

        // --- Collapsible billing section ---
        binding.btnToggleBilling.setOnClickListener(v -> {
            if (binding.layoutBillingBody.getVisibility() == View.GONE) {
                binding.layoutBillingBody.setVisibility(View.VISIBLE);
                binding.btnToggleBilling.setRotation(180f);
            } else {
                binding.layoutBillingBody.setVisibility(View.GONE);
                binding.btnToggleBilling.setRotation(0f);
            }
        });

        // --- "Same as shipping" checkbox ---
        binding.checkSameAsShipping.setOnCheckedChangeListener((btn, checked) -> {
            binding.layoutBilling.setVisibility(checked ? View.GONE : View.VISIBLE);
            if (!checked) binding.layoutBillingBody.setVisibility(View.VISIBLE);
        });

        // --- Pay Now ---
        binding.btnPayNow.setOnClickListener(v -> {
            if (!validateShipping()) return;
            launchPayHere();
        });
    }

    // -------------------------------------------------------------------------
    // Multi-day pricing helpers
    // -------------------------------------------------------------------------

    /**
     * Recomputes subtotal, deliveryCharge and totalAmount based on
     * current numberOfDays and pricePerDay.
     *
     * Delivery charge rule:
     *   If subtotal < DELIVERY_FEE_THRESHOLD → add DELIVERY_FEE flat charge.
     *   Otherwise delivery is free.
     */
    private void recalculatePricing() {
        subtotal = pricePerDay * numberOfDays;
        deliveryCharge = (subtotal < Constants.DELIVERY_FEE_THRESHOLD)
                ? Constants.DELIVERY_FEE : 0.0;
        totalAmount = subtotal + deliveryCharge;
    }

    /**
     * Computes the end date (inclusive) by adding (numberOfDays - 1) days
     * to bookingDate. Returns bookingDate unchanged for a 1-day booking.
     */
    private String computeEndDate() {
        try {
            java.text.SimpleDateFormat sdf =
                    new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            java.util.Date start = sdf.parse(bookingDate);
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTime(start);
            cal.add(java.util.Calendar.DAY_OF_YEAR, numberOfDays - 1);
            return sdf.format(cal.getTime());
        } catch (Exception e) {
            return bookingDate; // fallback
        }
    }

    /** Refreshes the booking summary card (dates, breakdown, total). */
    @SuppressLint("SetTextI18n")
    private void refreshSummaryUI() {
        String endDate = computeEndDate();
        if (bookingDate == null || bookingDate.isEmpty()) {
            binding.tvBookingDate.setText("\uD83D\uDCC5  Tap to select rental dates");
        } else if (numberOfDays == 1) {
            binding.tvBookingDate.setText("\uD83D\uDCC5  " + bookingDate + "  \u00b7  1 day");
        } else {
            binding.tvBookingDate.setText("\uD83D\uDCC5  " + bookingDate
                    + "  \u2192  " + endDate + "  \u00b7  " + numberOfDays + " days");
        }
        if (binding.tvDaysCount != null) binding.tvDaysCount.setText(String.valueOf(numberOfDays));
        binding.tvPriceBreakdown.setText(
                String.format(Locale.US, "LKR %,.2f/day × %d day%s = LKR %,.2f",
                        pricePerDay, numberOfDays,
                        numberOfDays == 1 ? "" : "s", subtotal));
        if (deliveryCharge > 0) {
            binding.tvDeliveryCharge.setVisibility(View.VISIBLE);
            binding.tvDeliveryCharge.setText(
                    String.format(Locale.US, "Delivery: LKR %,.2f", deliveryCharge));
        } else {
            binding.tvDeliveryCharge.setVisibility(View.GONE);
        }
        binding.tvTotalAmount.setText(
                String.format(Locale.US, "Total: LKR %,.2f", totalAmount));
    }

    // -------------------------------------------------------------------------
    // Date-range picker
    // -------------------------------------------------------------------------

    private void openDateRangePicker() {
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(DateValidatorPointForward.now())
                .build();

        MaterialDatePicker<Pair<Long, Long>> picker =
                MaterialDatePicker.Builder.<Pair<Long, Long>>dateRangePicker()
                        .setTitleText("Select rental period")
                        .setCalendarConstraints(constraints)
                        .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection.first == null || selection.second == null) return;
            java.text.SimpleDateFormat sdf =
                    new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            bookingDate  = sdf.format(new java.util.Date(selection.first));
            long diffMs  = selection.second - selection.first;
            numberOfDays = Math.max(1, (int)(diffMs / (1000L * 60 * 60 * 24)) + 1);
            recalculatePricing();
            refreshSummaryUI();
        });

        picker.show(getSupportFragmentManager(), "CHECKOUT_DATE_RANGE");
    }

    // -------------------------------------------------------------------------
    // Validation
    // -------------------------------------------------------------------------

    private boolean validateShipping() {
        // Must pick dates before paying
        if (bookingDate == null || bookingDate.isEmpty()) {
            Toast.makeText(this, "Please select your rental dates first", Toast.LENGTH_SHORT).show();
            openDateRangePicker();
            return false;
        }
        String name    = binding.etShippingName.getText().toString().trim();
        String email   = binding.etShippingEmail.getText().toString().trim();
        String contact = binding.etShippingContact.getText().toString().trim();
        String address = binding.etShippingAddress1.getText().toString().trim();
        String city    = binding.etShippingCity.getText().toString().trim();

        if (name.isEmpty())    { binding.etShippingName.setError("Required");    return false; }
        if (email.isEmpty())   { binding.etShippingEmail.setError("Required");   return false; }
        if (contact.isEmpty()) { binding.etShippingContact.setError("Required"); return false; }
        if (address.isEmpty()) { binding.etShippingAddress1.setError("Required");return false; }
        if (city.isEmpty())    { binding.etShippingCity.setError("Required");    return false; }
        return true;
    }

    // -------------------------------------------------------------------------
    // PayHere launch
    // -------------------------------------------------------------------------

    private void launchPayHere() {
        currentOrderId = "PL-" + System.currentTimeMillis();

        InitRequest req = new InitRequest();
        req.setSandBox(true);                          // ← set false for production
        req.setMerchantId(PAYHERE_MERCHANT_ID);
        req.setMerchantSecret(PAYHERE_MERCHANT_SECRET);
        req.setCurrency("LKR");
        req.setAmount(totalAmount);
        req.setOrderId(currentOrderId);
        req.setItemsDescription("Booking: " + equipmentName);

        // Pre-fill customer from shipping form
        req.getCustomer().setFirstName(binding.etShippingName.getText().toString().trim());
        req.getCustomer().setLastName("");
        req.getCustomer().setEmail(binding.etShippingEmail.getText().toString().trim());
        req.getCustomer().setPhone(binding.etShippingContact.getText().toString().trim());
        req.getCustomer().getAddress().setAddress(
                binding.etShippingAddress1.getText().toString().trim());
        req.getCustomer().getAddress().setCity(
                binding.etShippingCity.getText().toString().trim());
        req.getCustomer().getAddress().setCountry("Sri Lanka");

        Intent intent = new Intent(this, PHMainActivity.class);
        intent.putExtra(PHConstants.INTENT_EXTRA_DATA, req);
        payhereLauncher.launch(intent);
    }

    // -------------------------------------------------------------------------
    // PayHere result
    // -------------------------------------------------------------------------

    private final ActivityResultLauncher<Intent> payhereLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Intent data = result.getData();
                    if (data.hasExtra(PHConstants.INTENT_EXTRA_RESULT)) {
                        PHResponse<StatusResponse> response =
                                (PHResponse<StatusResponse>) data.getSerializableExtra(
                                        PHConstants.INTENT_EXTRA_RESULT);
                        if (response != null && response.isSuccess()) {
                            saveBooking(response.getData());
                        } else {
                            String msg = (response != null && response.getData() != null)
                                    ? response.getData().getMessage() : "Payment failed";
                            Toast.makeText(this, "Payment failed: " + msg, Toast.LENGTH_LONG).show();
                        }
                    }
                } else if (result.getResultCode() == Activity.RESULT_CANCELED) {
                    Toast.makeText(this, "Payment cancelled.", Toast.LENGTH_SHORT).show();
                }
            });

    // -------------------------------------------------------------------------
    // Save booking to Firestore
    // -------------------------------------------------------------------------

    /**
     * FIX — Double-booking + date-range picker update.
     *
     * Cart flow: return RESULT_OK with payment_order_id + shipping_name.
     * CartActivity.saveAllBookings() does the single Firestore write.
     *
     * Single-item flow: write once here, notify the provider.
     */
    private void saveBooking(StatusResponse payResponse) {
        boolean isCartCheckout = getIntent().getBooleanExtra(EXTRA_IS_CART_CHECKOUT, false);

        if (isCartCheckout) {
            Intent result = new Intent();
            result.putExtra("payment_order_id", currentOrderId != null ? currentOrderId : "");
            result.putExtra("shipping_name", binding.etShippingName.getText().toString().trim());
            setResult(Activity.RESULT_OK, result);
            finish();
            return;
        }

        // Single-item flow only from here
        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnPayNow.setEnabled(false);

        String uid       = auth.getCurrentUser().getUid();
        String bookingId = UUID.randomUUID().toString();

        BookingDetails details = new BookingDetails();
        details.setBookingId(bookingId);
        details.setUserId(uid);
        details.setProviderId(providerId);
        details.setEquipmentId(equipmentId);
        details.setEquipmentName(equipmentName);
        details.setUserEmail(userEmail);
        details.setPricePerDay(pricePerDay);
        details.setBookingDate(bookingDate);
        details.setEndDate(computeEndDate());
        details.setNumberOfDays(numberOfDays);
        details.setStatus(Constants.BOOKING_CONFIRMED);
        details.setCreatedAt(Timestamp.now());
        details.setPaymentStatus("PAID");
        details.setPaymentOrderId(currentOrderId != null ? currentOrderId : "");
        details.setSubtotal(subtotal);
        details.setDeliveryCharge(deliveryCharge);
        details.setTotalAmount(totalAmount);

        BookingDetails.Address shipping = new BookingDetails.Address(
                binding.etShippingName.getText().toString().trim(),
                binding.etShippingEmail.getText().toString().trim(),
                binding.etShippingContact.getText().toString().trim(),
                binding.etShippingAddress1.getText().toString().trim(),
                binding.etShippingAddress2.getText().toString().trim(),
                binding.etShippingCity.getText().toString().trim(),
                binding.etShippingPostcode.getText().toString().trim()
        );
        details.setShippingAddress(shipping);

        if (!binding.checkSameAsShipping.isChecked()) {
            BookingDetails.Address billing = new BookingDetails.Address(
                    binding.etBillingName.getText().toString().trim(),
                    binding.etBillingEmail.getText().toString().trim(),
                    binding.etBillingContact.getText().toString().trim(),
                    binding.etBillingAddress1.getText().toString().trim(),
                    binding.etBillingAddress2.getText().toString().trim(),
                    binding.etBillingCity.getText().toString().trim(),
                    binding.etBillingPostcode.getText().toString().trim()
            );
            details.setBillingAddress(billing);
        }

        db.collection(Constants.COLLECTION_BOOKINGS)
                .document(bookingId)
                .set(details)
                .addOnSuccessListener(unused -> {
                    String customerName = binding.etShippingName.getText().toString().trim();
                    String notifMsg = "New booking from " + customerName
                            + " (" + userEmail + ")"
                            + "\nEquipment: " + equipmentName
                            + "\nDate: " + bookingDate
                            + (numberOfDays > 1 ? " \u00b7 " + numberOfDays + " days" : "");
                    saveProviderNotification(providerId, "New Booking", notifMsg);

                    binding.progressBar.setVisibility(View.GONE);
                    Toast.makeText(this,
                            "Booking confirmed! The provider will deliver your equipment.",
                            Toast.LENGTH_LONG).show();
                    setResult(Activity.RESULT_OK);
                    // Auto-finish after 1.5 s — avoids the PayHere "Done" button
                    // being obscured by the system navigation bar
                    new android.os.Handler(android.os.Looper.getMainLooper())
                            .postDelayed(this::finish, 1500);
                })
                .addOnFailureListener(e -> {
                    binding.progressBar.setVisibility(View.GONE);
                    binding.btnPayNow.setEnabled(true);
                    Toast.makeText(this,
                            "Failed to save booking: " + e.getMessage(),
                            Toast.LENGTH_LONG).show();
                });
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    // -------------------------------------------------------------------------
    // Provider bell notification
    // -------------------------------------------------------------------------

    /**
     * Writes a notification document to providers/{providerId}/notifications/
     * so only the provider's bell panel shows the new booking alert.
     */
    private void saveProviderNotification(String providerId, String title, String message) {
        if (providerId == null || providerId.isEmpty()) return;
        String docId = db.collection("providers").document(providerId)
                .collection("notifications").document().getId();
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("notificationId", docId);
        data.put("type",           "booking");
        data.put("title",          title);
        data.put("message",        message);
        data.put("read",           false);
        data.put("createdAt",      Timestamp.now());
        db.collection("providers").document(providerId)
                .collection("notifications").document(docId)
                .set(data)
                .addOnFailureListener(e ->
                        android.util.Log.e("BookingCheckout", "saveProviderNotification failed", e));
    }
}

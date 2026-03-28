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
 * FIX — Keyboard hides City/Postcode/Pay Now button:
 *   The app runs edge-to-edge (WindowCompat.setDecorFitsSystemWindows = false),
 *   so android:windowSoftInputMode="adjustResize" is silently ignored on API 30+.
 *   The system no longer resizes the window; instead it dispatches an IME inset.
 *   We attach a WindowInsetsCompat listener to the NestedScrollView and update
 *   its bottom padding to match the keyboard height every time it changes.
 *   This lets the scroll view shrink correctly above the keyboard so every field
 *   and the Pay Now button remain reachable by scrolling.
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

    private int    numberOfDays    = 1;
    private double subtotal        = 0;
    private double deliveryCharge  = 0;
    private double totalAmount     = 0;

    @SuppressLint("SetTextI18n")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Tell the window manager this activity draws edge-to-edge.
        // This makes AppBarLayout consume the status-bar inset via
        // fitsSystemWindows="true" in the layout, so the toolbar sits
        // below the status bar instead of colliding with it.
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityBookingCheckoutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        db   = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();

        // ── KEY FIX: listen for IME (keyboard) inset changes and apply them as
        //    bottom padding on the NestedScrollView so it always scrolls above
        //    the keyboard. This is required because the app is edge-to-edge —
        //    adjustResize does nothing on API 30+ in that mode.
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, windowInsets) -> {
            // IME inset height = keyboard height (0 when hidden)
            int imeHeight = windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            // Navigation-bar inset so we don't double-count when keyboard is hidden
            int navBarHeight = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            // Use whichever is taller: keyboard pushes everything up, nav bar gives minimum clearance
            int bottomPadding = Math.max(imeHeight, navBarHeight);
            // Apply to the NestedScrollView (id: nestedScrollView in the layout)
            binding.nestedScrollView.setPadding(
                    binding.nestedScrollView.getPaddingLeft(),
                    binding.nestedScrollView.getPaddingTop(),
                    binding.nestedScrollView.getPaddingRight(),
                    bottomPadding
            );
            return WindowInsetsCompat.CONSUMED;
        });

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

    private void recalculatePricing() {
        subtotal = pricePerDay * numberOfDays;
        deliveryCharge = (subtotal < Constants.DELIVERY_FEE_THRESHOLD)
                ? Constants.DELIVERY_FEE : 0.0;
        totalAmount = subtotal + deliveryCharge;
    }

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
            return bookingDate;
        }
    }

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
        req.setSandBox(true);
        req.setMerchantId(PAYHERE_MERCHANT_ID);
        req.setMerchantSecret(PAYHERE_MERCHANT_SECRET);
        req.setCurrency("LKR");
        req.setAmount(totalAmount);
        req.setOrderId(currentOrderId);
        req.setItemsDescription("Booking: " + equipmentName);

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

    private void saveBooking(StatusResponse payResponse) {
        boolean isCartCheckout = getIntent().getBooleanExtra(EXTRA_IS_CART_CHECKOUT, false);

        if (isCartCheckout) {
            String addr1 = binding.etShippingAddress1.getText().toString().trim();
            String addr2 = binding.etShippingAddress2.getText().toString().trim();
            String city  = binding.etShippingCity.getText().toString().trim();
            String post  = binding.etShippingPostcode.getText().toString().trim();
            StringBuilder deliveryAddressBuilder = new StringBuilder(addr1);
            if (!addr2.isEmpty()) deliveryAddressBuilder.append(", ").append(addr2);
            if (!city.isEmpty())  deliveryAddressBuilder.append(", ").append(city);
            if (!post.isEmpty())  deliveryAddressBuilder.append(" ").append(post);

            Intent result = new Intent();
            result.putExtra("payment_order_id", currentOrderId != null ? currentOrderId : "");
            result.putExtra("shipping_name",    binding.etShippingName.getText().toString().trim());
            result.putExtra("delivery_address", deliveryAddressBuilder.toString());
            setResult(Activity.RESULT_OK, result);
            finish();
            return;
        }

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

        String addr1 = binding.etShippingAddress1.getText().toString().trim();
        String addr2 = binding.etShippingAddress2.getText().toString().trim();
        String city  = binding.etShippingCity.getText().toString().trim();
        String post  = binding.etShippingPostcode.getText().toString().trim();
        StringBuilder deliveryAddressBuilder = new StringBuilder(addr1);
        if (!addr2.isEmpty())  deliveryAddressBuilder.append(", ").append(addr2);
        if (!city.isEmpty())   deliveryAddressBuilder.append(", ").append(city);
        if (!post.isEmpty())   deliveryAddressBuilder.append(" ").append(post);
        details.setDeliveryAddress(deliveryAddressBuilder.toString());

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
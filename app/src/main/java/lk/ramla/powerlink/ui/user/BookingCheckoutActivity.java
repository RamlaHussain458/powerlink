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
    public static final String EXTRA_EQUIPMENT_NAME = "equipment_name";
    public static final String EXTRA_PRICE_PER_DAY  = "price_per_day";
    public static final String EXTRA_BOOKING_DATE   = "booking_date";
    public static final String EXTRA_USER_EMAIL     = "user_email";

    // PayHere sandbox credentials — replace with your real merchant credentials
    private static final String PAYHERE_MERCHANT_ID     = "1227014";
    private static final String PAYHERE_MERCHANT_SECRET =
            "MjUwMTUxNzQzNjM0MjY5ODcwNTUxMjEwOTI2Mjc4Mjc5Nzc4OTg5NQ==";

    private ActivityBookingCheckoutBinding binding;
    private FirebaseFirestore db;
    private FirebaseAuth auth;

    private String equipmentId;
    private String equipmentName;
    private String providerId;
    private String bookingDate;
    private String userEmail;
    private double pricePerDay;
    private double totalAmount;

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

        // Simple pricing: 1 day for now (extend to multi-day later)
        totalAmount = pricePerDay;

        // --- Toolbar ---
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Checkout");
        }

        // --- Summary card ---
        binding.tvEquipmentName.setText(equipmentName);
        binding.tvBookingDate.setText("Date: " + bookingDate);
        binding.tvTotalAmount.setText(
                String.format(Locale.US, "Total: LKR %,.2f", totalAmount));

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
    // Validation
    // -------------------------------------------------------------------------

    private boolean validateShipping() {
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

    private void saveBooking(StatusResponse payResponse) {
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

        // FIX 1: Payment is already complete — mark as CONFIRMED immediately.
        // There is no manual provider approval step. The provider's active
        // bookings count and real-time listener will pick this up instantly.
        details.setStatus(Constants.BOOKING_CONFIRMED);

        details.setCreatedAt(Timestamp.now());
        details.setPaymentStatus("PAID");
        details.setPaymentOrderId(currentOrderId != null ? currentOrderId : "");
        details.setTotalAmount(totalAmount);

        // Shipping address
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

        // Billing address (only if different)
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

        // Write to Firestore
        db.collection(Constants.COLLECTION_BOOKINGS)
                .document(bookingId)
                .set(details)
                .addOnSuccessListener(unused -> {
                    binding.progressBar.setVisibility(View.GONE);
                    Toast.makeText(this,
                            "Booking confirmed! The provider will deliver your equipment.",
                            Toast.LENGTH_LONG).show();
                    setResult(Activity.RESULT_OK);
                    finish();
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
}

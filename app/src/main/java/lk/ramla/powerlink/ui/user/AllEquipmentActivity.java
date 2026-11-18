package lk.ramla.powerlink.ui.user;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.util.Pair;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.TreeSet;
import java.util.Locale;
import java.util.TimeZone;

import lk.ramla.powerlink.adapter.AllEquipmentAdapter;
import lk.ramla.powerlink.databinding.ActivityAllEquipmentBinding;
import lk.ramla.powerlink.model.CartItem;
import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.model.EquipmentListing;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.ui.auth.RegisterActivity;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.utils.PLToast;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;

/**
 * Flat list of ALL available equipment from approved providers, not grouped by provider.
 * Book Now / Add to Cart behave exactly like on the provider detail screen.
 */
public class AllEquipmentActivity extends AppCompatActivity {

    private ActivityAllEquipmentBinding binding;
    private EquipmentViewModel equipmentViewModel;
    private AuthViewModel authViewModel;
    private AllEquipmentAdapter adapter;

    private List<EquipmentListing> allItems = new ArrayList<>();

    // Filter + sort state
    private String selectedType = null; // null = all types
    private int sortMode = 0;
    private static final String[] SORT_LABELS = {
            "Newest", "Price: low to high", "Price: high to low", "Name: A to Z"
    };

    private final ActivityResultLauncher<Intent> checkoutLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == Activity.RESULT_OK) {
                    PLToast.show(this, "Booking placed! The provider will confirm shortly.", PLToast.LONG);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAllEquipmentBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        adapter = new AllEquipmentAdapter(this::showDatePicker, this::handleAddToCart);
        binding.rvEquipment.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEquipment.setAdapter(adapter);

        binding.tvSort.setOnClickListener(v ->
                new AlertDialog.Builder(this)
                        .setTitle("Sort by")
                        .setSingleChoiceItems(SORT_LABELS, sortMode, (dialog, which) -> {
                            sortMode = which;
                            binding.tvSort.setText("Sort: " + SORT_LABELS[which] + " \u25BE");
                            applyFilter(currentQuery());
                            dialog.dismiss();
                        })
                        .show());

        binding.fabCart.setOnClickListener(v ->
                startActivity(new Intent(this, CartActivity.class)));

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter(s.toString());
            }
        });

        equipmentViewModel.allListings.observe(this, resource -> {
            if (resource == null || resource.isLoading()) {
                binding.progressBar.setVisibility(View.VISIBLE);
                return;
            }
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess() && resource.data != null) {
                allItems = resource.data;
                buildTypeChips();
                applyFilter(currentQuery());
            } else if (resource.isError()) {
                binding.tvEmpty.setText("Couldn't load equipment.\n" + resource.message);
                binding.tvEmpty.setVisibility(View.VISIBLE);
                binding.tvCount.setText("");
            }
        });

        equipmentViewModel.loadAllEquipment();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateFabCartBadge();
    }

    private String currentQuery() {
        return binding.etSearch.getText() != null
                ? binding.etSearch.getText().toString() : "";
    }

    /** One chip per equipment type found in the data, plus "All". */
    private void buildTypeChips() {
        binding.chipGroupTypes.removeAllViews();
        binding.chipGroupTypes.setOnCheckedStateChangeListener(null);

        TreeSet<String> types = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (EquipmentListing l : allItems) {
            String t = l.getEquipment().getType();
            if (t != null && !t.trim().isEmpty()) types.add(t.trim());
        }

        addTypeChip("All", null, selectedType == null);
        for (String t : types) {
            addTypeChip(t, t, t.equalsIgnoreCase(selectedType));
        }

        binding.chipGroupTypes.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            Chip chip = group.findViewById(checkedIds.get(0));
            selectedType = chip != null ? (String) chip.getTag() : null;
            applyFilter(currentQuery());
        });
    }

    private void addTypeChip(String label, String type, boolean checked) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(label);
        chip.setTag(type);
        chip.setCheckable(true);
        chip.setChecked(checked);
        binding.chipGroupTypes.addView(chip);
    }

    private void applyFilter(String query) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.getDefault());
        List<EquipmentListing> filtered = new ArrayList<>();
        for (EquipmentListing l : allItems) {
            Equipment e = l.getEquipment();
            if (selectedType != null && !selectedType.equalsIgnoreCase(
                    e.getType() == null ? "" : e.getType().trim())) {
                continue;
            }
            if (q.isEmpty()
                    || contains(e.getName(), q)
                    || contains(e.getType(), q)
                    || contains(l.getProviderName(), q)) {
                filtered.add(l);
            }
        }

        // allItems already arrives newest first, so sort 0 keeps that order
        switch (sortMode) {
            case 1:
                Collections.sort(filtered, (a, b) -> Double.compare(
                        a.getEquipment().getPricePerDay(), b.getEquipment().getPricePerDay()));
                break;
            case 2:
                Collections.sort(filtered, (a, b) -> Double.compare(
                        b.getEquipment().getPricePerDay(), a.getEquipment().getPricePerDay()));
                break;
            case 3:
                Collections.sort(filtered, (a, b) -> {
                    String na = a.getEquipment().getName() == null ? "" : a.getEquipment().getName();
                    String nb = b.getEquipment().getName() == null ? "" : b.getEquipment().getName();
                    return na.compareToIgnoreCase(nb);
                });
                break;
            default:
                break;
        }

        adapter.submitList(filtered);
        binding.tvCount.setText(filtered.size() + (filtered.size() == 1 ? " item" : " items"));
        if (filtered.isEmpty()) {
            binding.tvEmpty.setText(allItems.isEmpty()
                    ? "No equipment is listed yet."
                    : "No equipment matches your search.");
            binding.tvEmpty.setVisibility(View.VISIBLE);
        } else {
            binding.tvEmpty.setVisibility(View.GONE);
        }
    }

    private boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.getDefault()).contains(q);
    }

    private void handleAddToCart(EquipmentListing listing) {
        Equipment equipment = listing.getEquipment();
        CartItem item = new CartItem(equipment, equipment.getProviderId(), listing.getProviderName());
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

    private void showDatePicker(EquipmentListing listing) {
        Equipment equipment = listing.getEquipment();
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
            new AlertDialog.Builder(this)
                    .setTitle("Login Required")
                    .setMessage("Please log in or create an account to complete your booking.")
                    .setPositiveButton("Login", (d, w) ->
                            startActivity(new Intent(this, LoginActivity.class)))
                    .setNegativeButton("Register", (d, w) ->
                            startActivity(new Intent(this, RegisterActivity.class)))
                    .setNeutralButton("Cancel", null)
                    .show();
            return;
        }

        Intent intent = new Intent(this, BookingCheckoutActivity.class);
        intent.putExtra(Constants.EXTRA_EQUIPMENT_ID, equipment.getEquipmentId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_EQUIPMENT_NAME, equipment.getName());
        intent.putExtra(Constants.EXTRA_PROVIDER_ID, equipment.getProviderId());
        intent.putExtra(BookingCheckoutActivity.EXTRA_BOOKING_DATE, startDate);
        intent.putExtra(BookingCheckoutActivity.EXTRA_NUM_DAYS, numDays);
        intent.putExtra(BookingCheckoutActivity.EXTRA_USER_EMAIL,
                authViewModel.getCurrentUser().getEmail());
        intent.putExtra(BookingCheckoutActivity.EXTRA_PRICE_PER_DAY, equipment.getPricePerDay());
        checkoutLauncher.launch(intent);
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

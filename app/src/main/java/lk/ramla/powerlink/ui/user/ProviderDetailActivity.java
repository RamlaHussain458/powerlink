package lk.ramla.powerlink.ui.user;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.EquipmentUserAdapter;
import lk.ramla.powerlink.databinding.ActivityProviderDetailBinding;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

import java.util.Calendar;
import java.util.Locale;

public class ProviderDetailActivity extends AppCompatActivity {

    private ActivityProviderDetailBinding binding;
    private ProviderViewModel providerViewModel;
    private EquipmentViewModel equipmentViewModel;
    private BookingViewModel bookingViewModel;
    private AuthViewModel authViewModel;
    private EquipmentUserAdapter equipmentAdapter;
    private String providerId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProviderDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        providerId = getIntent().getStringExtra("provider_id");

        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);
        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        bookingViewModel = new ViewModelProvider(this).get(BookingViewModel.class);
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        setupEquipmentRecyclerView();
        loadProviderDetails();
        loadEquipment();
        observeBookingResult();
    }

    private void setupEquipmentRecyclerView() {
        equipmentAdapter = new EquipmentUserAdapter(this::showBookingDialog);
        binding.rvEquipment.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEquipment.setAdapter(equipmentAdapter);
    }

    private void loadProviderDetails() {
        providerViewModel.loadProviderById(providerId);
        providerViewModel.providerDetail.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.tvProviderName.setText(resource.data.getBusinessName());
                binding.tvProviderLocation.setText(resource.data.getLocation());
                binding.ratingBar.setRating(resource.data.getRating());
                binding.tvRating.setText(String.format(Locale.getDefault(), "%.1f", resource.data.getRating()));
                if (resource.data.getProfileImageUrl() != null && !resource.data.getProfileImageUrl().isEmpty()) {
                    Glide.with(this).load(resource.data.getProfileImageUrl())
                            .placeholder(R.drawable.ic_person).into(binding.ivProviderImage);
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

    private void showBookingDialog(Equipment equipment) {
        Calendar calendar = Calendar.getInstance();
        DatePickerDialog dialog = new DatePickerDialog(this,
                (view, year, month, day) -> {
                    String date = day + "/" + (month + 1) + "/" + year;
                    confirmBooking(equipment, date);
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH));
        dialog.getDatePicker().setMinDate(System.currentTimeMillis());
        dialog.setTitle("Select Booking Date");
        dialog.show();
    }

    private void confirmBooking(Equipment equipment, String date) {
        new AlertDialog.Builder(this)
                .setTitle("Confirm Booking")
                .setMessage("Book " + equipment.getName() + " on " + date + "?\nPrice: $" + equipment.getPricePerDay() + "/day")
                .setPositiveButton("Confirm", (d, w) -> {
                    String userId = authViewModel.getCurrentUser().getUid();
                    String userEmail = authViewModel.getCurrentUser().getEmail();
                    Booking booking = new Booking(null, userId, providerId, equipment.getEquipmentId(),
                            equipment.getName(), "", userEmail, equipment.getPricePerDay(),
                            date, Constants.BOOKING_PENDING);
                    bookingViewModel.createBooking(booking);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void observeBookingResult() {
        bookingViewModel.bookingResult.observe(this, resource -> {
            if (resource.isSuccess()) {
                Toast.makeText(this, "Booking created successfully!", Toast.LENGTH_SHORT).show();
            } else if (resource.isError()) {
                Toast.makeText(this, "Booking failed: " + resource.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

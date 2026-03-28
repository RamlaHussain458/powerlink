package lk.ramla.powerlink.ui.provider;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import lk.ramla.powerlink.adapter.ProviderBookingAdapter;
import lk.ramla.powerlink.databinding.FragmentProviderBookingsBinding;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;


public class ProviderBookingsFragment extends Fragment {

    private FragmentProviderBookingsBinding binding;
    private BookingViewModel bookingViewModel;
    private AuthViewModel    authViewModel;
    private ProviderBookingAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProviderBookingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Activity scope keeps the real-time listener alive across tab switches
        bookingViewModel = new ViewModelProvider(requireActivity()).get(BookingViewModel.class);
        authViewModel    = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        // ProviderBookingAdapter wires up the "Mark Delivered" button
        // FIX 2: callback receives the full Booking so we can extract userId
        adapter = new ProviderBookingAdapter(booking -> confirmDelivery(booking));

        binding.rvBookings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookings.setAdapter(adapter);

        String uid = authViewModel.getCurrentUser().getUid();

        // Real-time listener — new bookings appear without re-login
        bookingViewModel.loadProviderBookings(uid);

        bookingViewModel.providerBookings.observe(getViewLifecycleOwner(), resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess()) {
                // Show ONLY active (confirmed) bookings so the provider can't miss them.
                // Sort by booking date ascending so the soonest job is always at the top.
                List<Booking> active = new ArrayList<>();
                if (resource.data != null) {
                    for (Booking b : resource.data) {
                        if (Constants.BOOKING_CONFIRMED.equals(b.getStatus())) {
                            active.add(b);
                        }
                    }
                }
                Collections.sort(active, (a, b) -> {
                    if (a.getBookingDate() == null) return 1;
                    if (b.getBookingDate() == null) return -1;
                    return a.getBookingDate().compareTo(b.getBookingDate());
                });
                adapter.submitList(active);
                binding.tvEmpty.setVisibility(active.isEmpty() ? View.VISIBLE : View.GONE);
            } else if (resource.isError()) {
                Toast.makeText(requireContext(),
                        "Error: " + resource.message, Toast.LENGTH_SHORT).show();
            }
        });

        // Observe status update result (from Mark Delivered)
        bookingViewModel.statusUpdateResult.observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                Toast.makeText(requireContext(),
                        "Booking marked as delivered ✓", Toast.LENGTH_SHORT).show();
            } else if (resource.isError()) {
                Toast.makeText(requireContext(),
                        "Failed to update: " + resource.message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Shows a confirmation dialog before marking delivered (prevents accidental taps). */
    private void confirmDelivery(Booking booking) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Mark as Delivered?")
                .setMessage("This will notify the user that the equipment is on its way.")
                .setPositiveButton("Yes, Mark Delivered", (dialog, which) -> {
                    // FIX — Double notification root cause:
                    // Previously this called both updateBookingStatus() AND saveUserNotification().
                    // The Cloud Function already listens on bookings/{id} for status → "delivered"
                    // and writes to users/{userId}/notifications automatically.
                    // Calling saveUserNotification() here as well produced TWO bell entries
                    // for the user at the exact same moment.
                    // Fix: only update status. Let the Cloud Function handle the notification.
                    bookingViewModel.updateBookingStatus(
                            booking.getBookingId(), Constants.BOOKING_DELIVERED);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

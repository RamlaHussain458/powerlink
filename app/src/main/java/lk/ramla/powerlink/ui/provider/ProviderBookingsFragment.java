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

import lk.ramla.powerlink.adapter.ProviderBookingAdapter;
import lk.ramla.powerlink.databinding.FragmentProviderBookingsBinding;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;

/**
 * ProviderBookingsFragment
 *
 * Uses ProviderBookingAdapter (instead of the plain BookingAdapter) so that
 * "confirmed" bookings show a "Mark as Delivered" button.
 *
 * Flow when provider taps "Mark as Delivered":
 *   1. Confirmation dialog shown (prevents accidental taps)
 *   2. BookingViewModel.updateBookingStatus(id, "delivered") called
 *   3. Firestore document updated → real-time listener refreshes the list
 *   4. Cloud Function detects status change → sends FCM push to the user
 */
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
        adapter = new ProviderBookingAdapter(booking -> confirmDelivery(booking.getBookingId()));

        binding.rvBookings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookings.setAdapter(adapter);

        String uid = authViewModel.getCurrentUser().getUid();

        // Real-time listener — new bookings appear without re-login
        bookingViewModel.loadProviderBookings(uid);

        bookingViewModel.providerBookings.observe(getViewLifecycleOwner(), resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess()) {
                adapter.submitList(resource.data);
                binding.tvEmpty.setVisibility(
                        resource.data.isEmpty() ? View.VISIBLE : View.GONE);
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
    private void confirmDelivery(String bookingId) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Mark as Delivered?")
                .setMessage("This will notify the user that the equipment is on its way.")
                .setPositiveButton("Yes, Mark Delivered", (dialog, which) ->
                        bookingViewModel.updateBookingStatus(
                                bookingId, Constants.BOOKING_DELIVERED))
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

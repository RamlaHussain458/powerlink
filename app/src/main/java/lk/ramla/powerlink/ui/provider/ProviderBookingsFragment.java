package lk.ramla.powerlink.ui.provider;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import lk.ramla.powerlink.utils.PLToast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.ramla.powerlink.adapter.ProviderBookingAdapter;
import lk.ramla.powerlink.databinding.FragmentProviderBookingsBinding;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;

public class ProviderBookingsFragment extends Fragment {

    private static final String ARG_ACTIVE_ONLY = "active_only";

    public static ProviderBookingsFragment newActiveOnly() {
        ProviderBookingsFragment f = new ProviderBookingsFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_ACTIVE_ONLY, true);
        f.setArguments(args);
        return f;
    }

    public static ProviderBookingsFragment newAllBookings() {
        ProviderBookingsFragment f = new ProviderBookingsFragment();
        Bundle args = new Bundle();
        args.putBoolean(ARG_ACTIVE_ONLY, false);
        f.setArguments(args);
        return f;
    }

    private FragmentProviderBookingsBinding binding;
    private BookingViewModel bookingViewModel;
    private AuthViewModel authViewModel;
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

        bookingViewModel = new ViewModelProvider(requireActivity()).get(BookingViewModel.class);
        authViewModel = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        adapter = new ProviderBookingAdapter(this::confirmDelivery);

        binding.rvBookings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookings.setAdapter(adapter);

        String uid = authViewModel.getCurrentUser().getUid();
        bookingViewModel.loadProviderBookings(uid);

        bookingViewModel.providerBookings.observe(getViewLifecycleOwner(), resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess()) {
                boolean activeOnly = getArguments() != null
                        && getArguments().getBoolean(ARG_ACTIVE_ONLY, false);

                List<Booking> list = new ArrayList<>();
                if (resource.data != null) {
                    for (Booking b : resource.data) {
                        String status = b.getStatus();
                        if (activeOnly) {
                            if (Constants.BOOKING_PENDING.equals(status)
                                    || Constants.BOOKING_CONFIRMED.equals(status)) {
                                list.add(b);
                            }
                        } else {
                            list.add(b);
                        }
                    }
                }
                Collections.sort(list, (a, b) -> {
                    if (a.getBookingDate() == null) return 1;
                    if (b.getBookingDate() == null) return -1;
                    return a.getBookingDate().compareTo(b.getBookingDate());
                });
                adapter.submitList(list);
                binding.layoutEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
            } else if (resource.isError()) {
                PLToast.show(requireContext(), "Error: " + resource.message, PLToast.SHORT);
            }
        });

        bookingViewModel.statusUpdateResult.observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;
            if (resource.isSuccess()) {
                PLToast.show(requireContext(), "Booking marked as delivered ✓", PLToast.SHORT);
            } else if (resource.isError()) {
                PLToast.show(requireContext(), "Failed to update: " + resource.message, PLToast.SHORT);
            }
        });
    }

    private void confirmDelivery(Booking booking) {
        new AlertDialog.Builder(requireContext())
                .setTitle("Mark as Delivered?")
                .setMessage("This will notify the user that the equipment is on its way.")
                .setPositiveButton("Yes, Mark Delivered", (dialog, which) -> {
                    // Update booking status
                    bookingViewModel.updateBookingStatus(
                            booking.getBookingId(), Constants.BOOKING_DELIVERED);

                    writeDeliveryNotificationForUser(booking);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void writeDeliveryNotificationForUser(Booking booking) {
        String userId = booking.getUserId();
        if (userId == null || userId.isEmpty()) return;

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String docId = db.collection("users").document(userId)
                .collection("notifications").document().getId();

        String equipmentName = booking.getEquipmentName() != null
                ? booking.getEquipmentName() : "Equipment";
        String providerName = booking.getProviderName() != null
                ? booking.getProviderName() : "Your provider";

        Map<String, Object> data = new HashMap<>();
        data.put("notificationId", docId);
        data.put("type", "delivery");
        data.put("title", "Equipment On Its Way! 🚚");
        data.put("message", providerName + " has dispatched your " + equipmentName
                + ". It's on its way to your delivery address.");
        data.put("read", false);
        data.put("createdAt", Timestamp.now());

        db.collection("users").document(userId)
                .collection("notifications").document(docId)
                .set(data)
                .addOnFailureListener(e ->
                        android.util.Log.e("ProviderBookings",
                                "Failed to write delivery notification", e));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

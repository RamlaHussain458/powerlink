package lk.ramla.powerlink.adapter;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Locale;

import lk.ramla.powerlink.databinding.ItemBookingBinding;
import lk.ramla.powerlink.model.Booking;

/**
 * BookingAdapter — Post-Booking Call (Context 2).
 *
 * BUG FIX: The original used Intent.ACTION_CALL directly from inside the adapter,
 * which requires CALL_PHONE permission to be already granted. If the user had never
 * opened ProviderDetailActivity first (which does the permission request), the app
 * would crash with a SecurityException.
 *
 * FIX: Switched to Intent.ACTION_DIAL. This opens the phone dialer pre-filled with
 * the number — the user taps the green call button themselves. No CALL_PHONE permission
 * needed, works 100% reliably, and is actually better UX (user confirms before dialling).
 */
public class BookingAdapter extends ListAdapter<Booking, BookingAdapter.ViewHolder> {

    public BookingAdapter() {
        super(new DiffUtil.ItemCallback<Booking>() {
            @Override
            public boolean areItemsTheSame(@NonNull Booking a, @NonNull Booking b) {
                return a.getBookingId().equals(b.getBookingId());
            }
            @Override
            public boolean areContentsTheSame(@NonNull Booking a, @NonNull Booking b) {
                return a.getStatus().equals(b.getStatus());
            }
        });
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemBookingBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemBookingBinding b;

        ViewHolder(ItemBookingBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Booking booking) {
            b.tvEquipmentName.setText(booking.getEquipmentName());
            b.tvProviderName.setText(booking.getProviderName());
            b.tvBookingDate.setText(booking.getBookingDate());
            b.tvPrice.setText(String.format(Locale.getDefault(),
                    "Rs. %.2f/day", booking.getPricePerDay()));

            String status = booking.getStatus();
            b.chipStatus.setText(status != null ? capitalize(status) : "Pending");

            switch (status != null ? status : "") {
                case "confirmed":
                case "delivered":
                case "completed":
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_approved);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                case "cancelled":
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_suspended);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                default:
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_pending);
                    b.chipStatus.setTextColor(Color.BLACK);
            }

            // ── "Call Provider" button — only for active bookings ────────
            boolean isActive = "confirmed".equals(status) || "delivered".equals(status);
            if (isActive && booking.getProviderId() != null) {
                b.btnCallProvider.setVisibility(View.VISIBLE);
                b.btnCallProvider.setOnClickListener(v -> fetchPhoneAndDial(booking.getProviderId(), v));
            } else {
                b.btnCallProvider.setVisibility(View.GONE);
            }
        }

        /**
         * Fetches the provider's phone from Firestore then opens the dialler.
         *
         * FIX: Uses ACTION_DIAL instead of ACTION_CALL.
         *   - ACTION_CALL requires CALL_PHONE permission and would crash if not granted.
         *   - ACTION_DIAL opens the dialer pre-filled — no permission needed, no crash risk.
         */
        private void fetchPhoneAndDial(String providerId, View view) {
            FirebaseFirestore.getInstance()
                    .collection("providers").document(providerId)
                    .get()
                    .addOnSuccessListener(doc -> {
                        String phone = doc.getString("phone");
                        if (phone != null && !phone.isEmpty()) {
                            // ACTION_DIAL: opens dialer pre-filled, user taps call themselves
                            Intent dialIntent = new Intent(Intent.ACTION_DIAL,
                                    Uri.parse("tel:" + phone));
                            view.getContext().startActivity(dialIntent);
                        } else {
                            android.widget.Toast.makeText(view.getContext(),
                                    "Provider has no phone number on record",
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    })
                    .addOnFailureListener(e ->
                            android.widget.Toast.makeText(view.getContext(),
                                    "Could not load provider contact",
                                    android.widget.Toast.LENGTH_SHORT).show());
        }

        private String capitalize(String s) {
            if (s == null || s.isEmpty()) return s;
            return s.substring(0, 1).toUpperCase() + s.substring(1);
        }
    }
}

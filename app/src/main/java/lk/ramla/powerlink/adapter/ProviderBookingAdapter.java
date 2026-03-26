package lk.ramla.powerlink.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import lk.ramla.powerlink.databinding.ItemBookingProviderBinding;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.Constants;

import java.util.Locale;

/**
 * ProviderBookingAdapter
 *
 * Extends the plain BookingAdapter concept for the provider side.
 * Key difference: shows a "Mark as Delivered" button on every booking
 * that is currently in "confirmed" status.
 *
 * When the provider taps the button:
 *   1. onDeliverListener.onDeliver(booking) is called
 *   2. ProviderBookingsFragment calls BookingViewModel.updateBookingStatus()
 *   3. Firestore updates the booking document
 *   4. The Cloud Function fires an FCM push to the user notifying them
 */
public class ProviderBookingAdapter
        extends ListAdapter<Booking, ProviderBookingAdapter.ViewHolder> {

    /** Called when the provider taps "Mark as Delivered" */
    public interface OnDeliverListener {
        void onDeliver(Booking booking);
    }

    private final OnDeliverListener deliverListener;

    public ProviderBookingAdapter(OnDeliverListener deliverListener) {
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
        this.deliverListener = deliverListener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(
                ItemBookingProviderBinding.inflate(
                        LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemBookingProviderBinding b;

        ViewHolder(ItemBookingProviderBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Booking booking) {
            b.tvEquipmentName.setText(booking.getEquipmentName());
            b.tvUserEmail.setText(booking.getUserEmail());
            b.tvBookingDate.setText(booking.getBookingDate());
            b.tvPrice.setText(String.format(
                    Locale.getDefault(), "Rs. %.2f/day", booking.getPricePerDay()));

            String status = booking.getStatus();
            b.chipStatus.setText(status != null ? capitalize(status) : "Pending");
            applyStatusColor(status);

            // Show "Mark Delivered" only for confirmed bookings
            boolean showDeliverBtn = Constants.BOOKING_CONFIRMED.equals(status);
            b.btnMarkDelivered.setVisibility(showDeliverBtn ? View.VISIBLE : View.GONE);
            if (showDeliverBtn) {
                b.btnMarkDelivered.setOnClickListener(v -> deliverListener.onDeliver(booking));
            }
        }

        private void applyStatusColor(String status) {
            if (status == null) return;
            switch (status) {
                case Constants.BOOKING_CONFIRMED:
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_approved);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                case Constants.BOOKING_CANCELLED:
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_suspended);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                case Constants.BOOKING_DELIVERED:
                case Constants.BOOKING_COMPLETED:
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_approved);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                default: // pending
                    b.chipStatus.setChipBackgroundColorResource(
                            lk.ramla.powerlink.R.color.status_pending);
                    b.chipStatus.setTextColor(Color.BLACK);
            }
        }

        private String capitalize(String s) {
            if (s == null || s.isEmpty()) return s;
            return s.substring(0, 1).toUpperCase() + s.substring(1);
        }
    }
}

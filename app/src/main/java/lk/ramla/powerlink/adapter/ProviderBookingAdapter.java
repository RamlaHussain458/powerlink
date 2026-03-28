package lk.ramla.powerlink.adapter;

import android.content.Intent;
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
 * Shows per-booking cards for the provider's bookings list.
 * Displays: equipment name, renter email, date range, days badge,
 * rate/day, TOTAL earned, status chip, and Mark Delivered button.
 */
public class ProviderBookingAdapter
        extends ListAdapter<Booking, ProviderBookingAdapter.ViewHolder> {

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
            // ── Basic info ────────────────────────────────────────────────
            b.tvEquipmentName.setText(booking.getEquipmentName());
            b.tvUserEmail.setText(booking.getUserEmail());

            // ── Date range ────────────────────────────────────────────────
            // Booking.endDate and numberOfDays may be null/0 on older records
            // that pre-date the date-range picker. Fall back gracefully.
            String startDate = booking.getBookingDate();
            String endDate   = booking.getEndDate();        // may be null
            int    days      = booking.getNumberOfDays();   // may be 0
            if (days < 1) days = 1;

            if (endDate == null || endDate.isEmpty() || endDate.equals(startDate)) {
                b.tvBookingDate.setText(startDate != null ? startDate : "—");
            } else {
                b.tvBookingDate.setText((startDate != null ? startDate : "?")
                        + "  →  " + endDate);
            }

            // Days badge
            b.tvDaysBadge.setText(days + (days == 1 ? " day" : " days"));

            // ── Pricing ───────────────────────────────────────────────────
            double perDay = booking.getPricePerDay();
            b.tvPrice.setText(String.format(Locale.getDefault(), "Rs. %.2f/day", perDay));

            // Total: use stored totalAmount if available, otherwise derive it
            double total = booking.getTotalAmount();
            if (total <= 0) total = perDay * days;
            b.tvTotalAmount.setText(String.format(Locale.getDefault(), "Rs. %.2f", total));

            // ── Status chip ───────────────────────────────────────────────
            String status = booking.getStatus();
            b.chipStatus.setText(status != null ? capitalize(status) : "Pending");
            applyStatusColor(status);

            // ── Mark Delivered button + Directions button ────────────────
            boolean showDeliverBtn = Constants.BOOKING_CONFIRMED.equals(status);
            b.layoutActionButtons.setVisibility(showDeliverBtn ? View.VISIBLE : View.GONE);

            if (showDeliverBtn) {
                b.btnMarkDelivered.setOnClickListener(v -> deliverListener.onDeliver(booking));

                String deliveryAddr = booking.getDeliveryAddress();
                String label = booking.getUserEmail() != null
                        ? "Customer: " + booking.getUserEmail() : "Customer Location";

                b.btnGetDirections.setOnClickListener(v -> {
                    Intent intent = new Intent(v.getContext(),
                            lk.ramla.powerlink.ui.map.ProvidersMapActivity.class);
                    intent.putExtra(lk.ramla.powerlink.ui.map.ProvidersMapActivity.EXTRA_MODE,
                            lk.ramla.powerlink.ui.map.ProvidersMapActivity.MODE_DELIVERY);
                    intent.putExtra(lk.ramla.powerlink.ui.map.ProvidersMapActivity.EXTRA_DEST_ADDRESS,
                            deliveryAddr != null ? deliveryAddr : "");
                    intent.putExtra(lk.ramla.powerlink.ui.map.ProvidersMapActivity.EXTRA_DEST_LABEL, label);
                    v.getContext().startActivity(intent);
                });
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
                            lk.ramla.powerlink.R.color.status_delivered);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                default:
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

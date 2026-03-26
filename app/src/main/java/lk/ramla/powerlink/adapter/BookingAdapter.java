package lk.ramla.powerlink.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import lk.ramla.powerlink.databinding.ItemBookingBinding;
import lk.ramla.powerlink.model.Booking;

import java.util.Locale;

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
            b.tvPrice.setText(String.format(Locale.getDefault(), "Rs. %.2f/day", booking.getPricePerDay()));

            String status = booking.getStatus();
            b.chipStatus.setText(status != null ? capitalize(status) : "Pending");

            // Color chip by status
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
        }

        private String capitalize(String s) {
            if (s == null || s.isEmpty()) return s;
            return s.substring(0, 1).toUpperCase() + s.substring(1);
        }
    }
}

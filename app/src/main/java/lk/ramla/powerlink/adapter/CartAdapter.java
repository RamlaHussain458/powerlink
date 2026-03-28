package lk.ramla.powerlink.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.util.Pair;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;

import java.util.List;
import java.util.Locale;

import lk.ramla.powerlink.databinding.ItemCartBinding;
import lk.ramla.powerlink.model.CartItem;

/**
 * CartAdapter — updated to use MaterialDatePicker date-range picker.
 *
 * The old UX had two separate controls:
 *   1. A single-date DatePickerDialog  (start date only)
 *   2. A +/− stepper                   (number of days)
 *
 * These are replaced by a single "Select dates" chip that opens a
 * two-calendar Material date-range picker. The user taps a start date
 * and an end date; numberOfDays is derived automatically.
 *
 * The days stepper views (btnDaysDecrease, tvDaysCount, btnDaysIncrease)
 * should be GONE in item_cart.xml — they are no longer used here.
 * The tvCartDate / tvDateLabel view is repurposed as the "Select dates" chip.
 */
public class CartAdapter extends RecyclerView.Adapter<CartAdapter.ViewHolder> {

    public interface OnRemoveListener { void onRemove(int position); }
    public interface OnItemChanged    { void onChanged(); }

    private final List<CartItem>   items;
    private final OnRemoveListener removeListener;
    private final OnItemChanged    changeListener;

    public CartAdapter(List<CartItem> items,
                       OnRemoveListener removeListener,
                       OnItemChanged changeListener) {
        this.items          = items;
        this.removeListener = removeListener;
        this.changeListener = changeListener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemCartBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() { return items.size(); }

    // ─────────────────────────────────────────────────────────────────────
    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemCartBinding b;

        ViewHolder(ItemCartBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(CartItem item) {
            b.tvCartName.setText(item.getEquipment().getName());
            b.tvCartProvider.setText(item.getProviderName());
            b.tvCartPrice.setText(String.format(
                    Locale.getDefault(), "Rs. %.2f / day",
                    item.getEquipment().getPricePerDay()));

            refreshDateLabel(item);
            refreshSubtotal(item);

            // ── Date-range picker ─────────────────────────────────────────
            // Tapping the date chip opens a two-calendar Material range picker.
            // Past dates are disabled via CalendarConstraints.
            b.tvCartDate.setOnClickListener(v -> {
                // Only FragmentActivity hosts can show a DialogFragment
                if (!(v.getContext() instanceof FragmentActivity)) return;
                FragmentActivity activity = (FragmentActivity) v.getContext();

                // Constrain: no dates before today (UTC midnight)
                CalendarConstraints constraints = new CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointForward.now())
                        .build();

                MaterialDatePicker<Pair<Long, Long>> picker =
                        MaterialDatePicker.Builder.<Pair<Long, Long>>dateRangePicker()
                                .setTitleText("Select rental period")
                                .setCalendarConstraints(constraints)
                                .build();

                picker.addOnPositiveButtonClickListener(selection -> {
                    if (selection.first == null || selection.second == null) return;
                    // setDateRange derives bookingDate, endDate, numberOfDays in one call
                    item.setDateRange(selection.first, selection.second);
                    refreshDateLabel(item);
                    refreshSubtotal(item);
                    notifyItemChanged(getAdapterPosition());
                    changeListener.onChanged();
                });

                picker.show(activity.getSupportFragmentManager(), "DATE_RANGE_" + getAdapterPosition());
            });

            // ── Remove ────────────────────────────────────────────────────
            b.btnRemoveCart.setOnClickListener(v ->
                    removeListener.onRemove(getAdapterPosition()));

            // Hide the old stepper controls — they are superseded by the range picker.
            // If your item_cart.xml still has these views, hide them here so
            // existing layouts don't need an immediate redesign:
            if (b.btnDaysDecrease != null) b.btnDaysDecrease.setVisibility(android.view.View.GONE);
            if (b.tvDaysCount     != null) b.tvDaysCount.setVisibility(android.view.View.GONE);
            if (b.btnDaysIncrease != null) b.btnDaysIncrease.setVisibility(android.view.View.GONE);
        }

        /** Shows the selected date range, or a prompt if not yet chosen. */
        private void refreshDateLabel(CartItem item) {
            String start = item.getBookingDate();
            String end   = item.getEndDate();
            if (start == null || start.isEmpty()) {
                b.tvDateLabel.setText("Tap to select rental dates");
            } else if (start.equals(end) || end == null || end.isEmpty()) {
                b.tvDateLabel.setText(start + "  ·  1 day");
            } else {
                b.tvDateLabel.setText(start + "  →  " + end + "  ·  " + item.getNumberOfDays() + " days");

            }
        }

        /** Updates the per-item subtotal line. */
        private void refreshSubtotal(CartItem item) {
            b.tvItemSubtotal.setText(String.format(Locale.getDefault(),
                    "Rs. %.2f × %d day%s = Rs. %.2f",
                    item.getEquipment().getPricePerDay(),
                    item.getNumberOfDays(),
                    item.getNumberOfDays() == 1 ? "" : "s",
                    item.subtotal()));
        }
    }
}

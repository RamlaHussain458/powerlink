package lk.ramla.powerlink.adapter;

import android.app.DatePickerDialog;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import lk.ramla.powerlink.databinding.ItemCartBinding;
import lk.ramla.powerlink.model.CartItem;

public class CartAdapter extends RecyclerView.Adapter<CartAdapter.ViewHolder> {

    public interface OnRemoveListener { void onRemove(int position); }

    private final List<CartItem>   items;
    private final OnRemoveListener removeListener;

    public CartAdapter(List<CartItem> items, OnRemoveListener removeListener) {
        this.items          = items;
        this.removeListener = removeListener;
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

            // Update date label
            updateDateLabel(item.getBookingDate());

            // Date picker — min date = today, no past dates
            b.tvCartDate.setOnClickListener(v -> {
                Calendar cal = Calendar.getInstance();
                DatePickerDialog dialog = new DatePickerDialog(
                        v.getContext(),
                        (dp, y, m, d) -> {
                            String picked = String.format(Locale.getDefault(),
                                    "%04d-%02d-%02d", y, m + 1, d);
                            item.setBookingDate(picked);
                            updateDateLabel(picked);
                            notifyItemChanged(getAdapterPosition());
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH));
                dialog.getDatePicker().setMinDate(cal.getTimeInMillis());
                dialog.show();
            });

            b.btnRemoveCart.setOnClickListener(v ->
                    removeListener.onRemove(getAdapterPosition()));
        }

        private void updateDateLabel(String date) {
            if (date == null || date.isEmpty()) {
                b.tvDateLabel.setText("Tap to select booking date");
            } else {
                b.tvDateLabel.setText("Booking date: " + date);
            }
        }
    }
}

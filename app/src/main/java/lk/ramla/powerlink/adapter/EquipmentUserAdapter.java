package lk.ramla.powerlink.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ItemEquipmentUserBinding;
import lk.ramla.powerlink.model.Equipment;

import java.util.Locale;

/**
 * EquipmentUserAdapter  (UPDATED)
 *
 * Now surfaces two actions instead of one:
 *   • "Book Now"     — original direct-checkout flow (unchanged)
 *   • "Add to Cart"  — adds the item to CartManager and shows a badge
 */
public class EquipmentUserAdapter extends ListAdapter<Equipment, EquipmentUserAdapter.ViewHolder> {

    public interface OnBookClickListener    { void onBook(Equipment equipment); }
    public interface OnAddCartClickListener { void onAddToCart(Equipment equipment); }

    private final OnBookClickListener    bookListener;
    private final OnAddCartClickListener cartListener;

    public EquipmentUserAdapter(OnBookClickListener bookListener,
                                OnAddCartClickListener cartListener) {
        super(new DiffUtil.ItemCallback<Equipment>() {
            @Override
            public boolean areItemsTheSame(@NonNull Equipment a, @NonNull Equipment b) {
                return a.getEquipmentId().equals(b.getEquipmentId());
            }
            @Override
            public boolean areContentsTheSame(@NonNull Equipment a, @NonNull Equipment b) {
                return a.isAvailable() == b.isAvailable();
            }
        });
        this.bookListener = bookListener;
        this.cartListener = cartListener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemEquipmentUserBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemEquipmentUserBinding b;

        ViewHolder(ItemEquipmentUserBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Equipment equipment) {
            b.tvName.setText(equipment.getName());
            b.tvType.setText(equipment.getType());
            b.tvPrice.setText(String.format(Locale.getDefault(),
                    "Rs. %.2f/day", equipment.getPricePerDay()));
            b.tvDescription.setText(equipment.getDescription());

            if (equipment.getImageUrl() != null && !equipment.getImageUrl().isEmpty()) {
                Glide.with(b.getRoot())
                        .load(equipment.getImageUrl())
                        .placeholder(R.drawable.ic_equipment)
                        .into(b.ivEquipment);
            }

            // Direct checkout (original flow)
            b.btnBook.setOnClickListener(v -> bookListener.onBook(equipment));

            // Add to cart (new flow)
            b.btnAddToCart.setOnClickListener(v -> {
                cartListener.onAddToCart(equipment);
                // Brief visual feedback
                b.btnAddToCart.setText("Added ✓");
                b.btnAddToCart.postDelayed(() -> b.btnAddToCart.setText("Add to Cart"), 1500);
            });
        }
    }
}
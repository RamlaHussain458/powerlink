package lk.ramla.powerlink.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;

import java.util.Locale;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ItemEquipmentAllBinding;
import lk.ramla.powerlink.model.EquipmentListing;

/** Adapter for the flat "All Equipment" list (shows the provider name on each card). */
public class AllEquipmentAdapter
        extends ListAdapter<EquipmentListing, AllEquipmentAdapter.ViewHolder> {

    public interface OnBookClickListener {
        void onBook(EquipmentListing listing);
    }

    public interface OnAddCartClickListener {
        void onAddToCart(EquipmentListing listing);
    }

    private final OnBookClickListener bookListener;
    private final OnAddCartClickListener cartListener;

    public AllEquipmentAdapter(OnBookClickListener bookListener,
                               OnAddCartClickListener cartListener) {
        super(new DiffUtil.ItemCallback<EquipmentListing>() {
            @Override
            public boolean areItemsTheSame(@NonNull EquipmentListing a, @NonNull EquipmentListing b) {
                return a.getEquipment().getEquipmentId()
                        .equals(b.getEquipment().getEquipmentId());
            }

            @Override
            public boolean areContentsTheSame(@NonNull EquipmentListing a, @NonNull EquipmentListing b) {
                return a.getEquipment().isAvailable() == b.getEquipment().isAvailable()
                        && a.getEquipment().getPricePerDay() == b.getEquipment().getPricePerDay();
            }
        });
        this.bookListener = bookListener;
        this.cartListener = cartListener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemEquipmentAllBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemEquipmentAllBinding b;

        ViewHolder(ItemEquipmentAllBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(EquipmentListing listing) {
            lk.ramla.powerlink.model.Equipment equipment = listing.getEquipment();
            b.tvName.setText(equipment.getName());
            b.tvProvider.setText(listing.getProviderName());
            b.tvType.setText(equipment.getType());
            b.tvPrice.setText(String.format(Locale.getDefault(),
                    "Rs. %.2f/day", equipment.getPricePerDay()));
            b.tvDescription.setText(equipment.getDescription());

            if (equipment.getImageUrl() != null && !equipment.getImageUrl().isEmpty()) {
                Glide.with(b.getRoot())
                        .load(equipment.getImageUrl())
                        .placeholder(R.drawable.ic_equipment)
                        .into(b.ivEquipment);
            } else {
                b.ivEquipment.setImageResource(R.drawable.ic_placeholder);
            }

            b.btnBook.setOnClickListener(v -> bookListener.onBook(listing));

            b.btnAddToCart.setOnClickListener(v -> {
                cartListener.onAddToCart(listing);
                b.btnAddToCart.setText("Added \u2713");
                b.btnAddToCart.postDelayed(() -> b.btnAddToCart.setText("Add to Cart"), 1500);
            });
        }
    }
}

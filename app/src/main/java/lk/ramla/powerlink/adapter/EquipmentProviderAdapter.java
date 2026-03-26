package lk.ramla.powerlink.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ItemEquipmentProviderBinding;
import lk.ramla.powerlink.model.Equipment;

import java.util.Locale;

public class EquipmentProviderAdapter extends ListAdapter<Equipment, EquipmentProviderAdapter.ViewHolder> {

    public interface OnToggleListener { void onToggle(Equipment equipment); }
    public interface OnDeleteListener { void onDelete(Equipment equipment); }

    private final OnToggleListener toggleListener;
    private final OnDeleteListener deleteListener;

    public EquipmentProviderAdapter(OnToggleListener toggle, OnDeleteListener delete) {
        super(new DiffUtil.ItemCallback<Equipment>() {
            @Override
            public boolean areItemsTheSame(@NonNull Equipment a, @NonNull Equipment b) {
                return a.getEquipmentId().equals(b.getEquipmentId());
            }
            @Override
            public boolean areContentsTheSame(@NonNull Equipment a, @NonNull Equipment b) {
                return a.isAvailable() == b.isAvailable() && a.getPricePerDay() == b.getPricePerDay();
            }
        });
        this.toggleListener = toggle;
        this.deleteListener = delete;
    }

    // Fix #10: optimistic removal — update the list immediately without waiting for Firestore
    public void removeItem(Equipment equipment) {
        java.util.List<Equipment> current = new java.util.ArrayList<>(getCurrentList());
        current.remove(equipment);
        submitList(current);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemEquipmentProviderBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemEquipmentProviderBinding b;

        ViewHolder(ItemEquipmentProviderBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Equipment equipment) {
            b.tvName.setText(equipment.getName());
            b.tvType.setText(equipment.getType());
            b.tvPrice.setText(String.format(Locale.getDefault(), "Rs. %.2f/day", equipment.getPricePerDay()));

            if (equipment.isAvailable()) {
                b.tvStatus.setText("Available");
                b.tvStatus.setTextColor(Color.parseColor("#4CAF50"));
                // Eye icon = currently visible/available → tap to hide/make unavailable
                b.btnToggle.setIconResource(R.drawable.ic_visibility);
                b.btnToggle.setContentDescription("Mark unavailable");
            } else {
                b.tvStatus.setText("Unavailable");
                b.tvStatus.setTextColor(Color.parseColor("#F44336"));
                // Eye-off icon = currently hidden → tap to show/make available
                b.btnToggle.setIconResource(R.drawable.ic_visibility_off);
                b.btnToggle.setContentDescription("Mark available");
            }

            if (equipment.getImageUrl() != null && !equipment.getImageUrl().isEmpty()) {
                Glide.with(b.getRoot()).load(equipment.getImageUrl())
                        .placeholder(R.drawable.ic_equipment).into(b.ivEquipment);
            }

            b.btnToggle.setOnClickListener(v -> toggleListener.onToggle(equipment));
            b.btnDelete.setOnClickListener(v -> deleteListener.onDelete(equipment));
        }
    }
}

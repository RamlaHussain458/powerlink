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
import java.util.Objects;

public class EquipmentProviderAdapter extends ListAdapter<Equipment, EquipmentProviderAdapter.ViewHolder> {

    public interface OnToggleListener {
        void onToggle(Equipment equipment);
    }

    public interface OnDeleteListener {
        void onDelete(Equipment equipment);
    }

    public interface OnEditListener {
        void onEdit(Equipment equipment);
    }

    private final OnToggleListener toggleListener;
    private final OnDeleteListener deleteListener;
    private final OnEditListener editListener;

    public EquipmentProviderAdapter(OnToggleListener toggle,
                                    OnDeleteListener delete,
                                    OnEditListener edit) {
        super(DIFF_CALLBACK);
        this.toggleListener = toggle;
        this.deleteListener = delete;
        this.editListener = edit;
    }

    private static final DiffUtil.ItemCallback<Equipment> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Equipment>() {

                @Override
                public boolean areItemsTheSame(@NonNull Equipment a, @NonNull Equipment b) {
                    // Same document in Firestore?
                    return Objects.equals(a.getEquipmentId(), b.getEquipmentId());
                }

                @Override
                public boolean areContentsTheSame(@NonNull Equipment a, @NonNull Equipment b) {

                    return a.isAvailable() == b.isAvailable()
                            && Double.compare(a.getPricePerDay(), b.getPricePerDay()) == 0
                            && Objects.equals(a.getName(), b.getName())
                            && Objects.equals(a.getType(), b.getType())
                            && Objects.equals(a.getDescription(), b.getDescription())
                            && Objects.equals(a.getImageUrl(), b.getImageUrl());
                }
            };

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
            b.tvPrice.setText(String.format(Locale.getDefault(),
                    "Rs. %.2f/day", equipment.getPricePerDay()));

            if (equipment.isAvailable()) {
                b.tvStatus.setText("Available");
                b.tvStatus.setTextColor(Color.parseColor("#4CAF50"));
                b.btnToggle.setIconResource(R.drawable.ic_visibility);
                b.btnToggle.setContentDescription("Mark unavailable");
            } else {
                b.tvStatus.setText("Unavailable");
                b.tvStatus.setTextColor(Color.parseColor("#F44336"));
                b.btnToggle.setIconResource(R.drawable.ic_visibility_off);
                b.btnToggle.setContentDescription("Mark available");
            }


            String imageUrl = equipment.getImageUrl();
            if (imageUrl != null && !imageUrl.isEmpty()) {
                Glide.with(b.getRoot().getContext())
                        .load(imageUrl)
                        .placeholder(R.drawable.ic_equipment)
                        .into(b.ivEquipment);
            } else {
                Glide.with(b.getRoot().getContext())
                        .load(R.drawable.ic_equipment)
                        .into(b.ivEquipment);
            }

            b.btnEdit.setOnClickListener(v -> editListener.onEdit(equipment));
            b.btnToggle.setOnClickListener(v -> toggleListener.onToggle(equipment));
            b.btnDelete.setOnClickListener(v -> deleteListener.onDelete(equipment));
        }
    }
}
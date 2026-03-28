package lk.ramla.powerlink.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ItemProviderBinding;
import lk.ramla.powerlink.model.Provider;

import java.util.Locale;
import java.util.Objects;

public class ProviderAdapter extends ListAdapter<Provider, ProviderAdapter.ViewHolder> {

    public interface OnProviderClickListener {
        void onClick(Provider provider);
    }

    private final OnProviderClickListener listener;

    public ProviderAdapter(OnProviderClickListener listener) {
        super(new DiffUtil.ItemCallback<Provider>() {
            @Override
            public boolean areItemsTheSame(@NonNull Provider a, @NonNull Provider b) {
                return Objects.equals(a.getUid(), b.getUid());
            }
            @Override
            public boolean areContentsTheSame(@NonNull Provider a, @NonNull Provider b) {
                return Objects.equals(a.getUid(), b.getUid())
                        && Objects.equals(a.getName(), b.getName())
                        && Objects.equals(a.getBusinessName(), b.getBusinessName())
                        && Objects.equals(a.getLocation(), b.getLocation())
                        && a.getRating() == b.getRating();
            }
        });
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(ItemProviderBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemProviderBinding b;

        ViewHolder(ItemProviderBinding b) {
            super(b.getRoot());
            this.b = b;
        }

        void bind(Provider provider) {
            b.tvProviderName.setText(provider.getBusinessName() != null ?
                    provider.getBusinessName() : provider.getName());
            b.tvLocation.setText(provider.getLocation() != null ? provider.getLocation() : "Location not set");

            // Only show a rating when at least one user has rated.
            // Showing "★ 0.0" before any rating exists looks broken and misleading.
            int totalRatings = provider.getTotalRatings();
            if (totalRatings > 0) {
                b.tvRating.setText(String.format(Locale.getDefault(),
                        "★ %.1f", provider.getRating()));
            } else {
                b.tvRating.setText("★ New");
            }
            if (provider.getProfileImageUrl() != null && !provider.getProfileImageUrl().isEmpty()) {
                Glide.with(b.getRoot()).load(provider.getProfileImageUrl())
                        .placeholder(R.drawable.ic_person).into(b.ivProvider);
            } else {
                b.ivProvider.setImageResource(R.drawable.ic_person);
            }
            b.getRoot().setOnClickListener(v -> listener.onClick(provider));
        }
    }
}

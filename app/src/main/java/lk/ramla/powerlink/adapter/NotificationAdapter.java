package lk.ramla.powerlink.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.model.AppNotification;

/**
 * NotificationAdapter — displays AppNotification objects in NotificationsActivity.
 *
 * Uses type-specific icons:
 *   booking     → ic_bookings
 *   power_alert → ic_power_alert
 *   sos         → ic_sos
 *   fcm / other → ic_notifications  (bell)
 *
 * Unread items have a highlighted background (bg_notification_unread).
 */
public class NotificationAdapter
        extends ListAdapter<AppNotification, NotificationAdapter.ViewHolder> {

    private static final SimpleDateFormat SDF =
            new SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault());

    public NotificationAdapter() {
        super(new DiffUtil.ItemCallback<AppNotification>() {
            @Override
            public boolean areItemsTheSame(@NonNull AppNotification a,
                                           @NonNull AppNotification b) {
                return a.getNotificationId().equals(b.getNotificationId());
            }
            @Override
            public boolean areContentsTheSame(@NonNull AppNotification a,
                                              @NonNull AppNotification b) {
                return a.isRead() == b.isRead()
                        && a.getTitle().equals(b.getTitle());
            }
        });
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_notification, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        private final ImageView ivIcon;
        private final TextView  tvTitle;
        private final TextView  tvMessage;
        private final TextView  tvTime;

        ViewHolder(View itemView) {
            super(itemView);
            ivIcon    = itemView.findViewById(R.id.ivNotifIcon);
            tvTitle   = itemView.findViewById(R.id.tvNotifTitle);
            tvMessage = itemView.findViewById(R.id.tvNotifMessage);
            tvTime    = itemView.findViewById(R.id.tvNotifTime);
        }

        void bind(AppNotification n) {
            tvTitle.setText(n.getTitle());
            tvMessage.setText(n.getMessage());

            if (n.getCreatedAt() != null) {
                Date d = n.getCreatedAt().toDate();
                tvTime.setText(SDF.format(d));
            } else {
                tvTime.setText("");
            }

            // Type-specific icon
            int iconRes;
            switch (n.getType() != null ? n.getType() : "") {
                case "booking":     iconRes = R.drawable.ic_bookings;       break;
                case "power_alert": iconRes = R.drawable.ic_power_alert;    break;
                case "sos":         iconRes = R.drawable.ic_sos;            break;
                default:            iconRes = R.drawable.ic_notifications;  break;
            }
            ivIcon.setImageResource(iconRes);

            // Unread highlight
            itemView.setBackgroundResource(
                    n.isRead() ? android.R.color.transparent
                               : R.drawable.bg_notification_unread);
        }
    }
}

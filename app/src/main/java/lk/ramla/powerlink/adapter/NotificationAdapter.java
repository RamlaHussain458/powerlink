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
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.model.AppNotification;

/**
 * NotificationAdapter — Instagram-style grouped notifications.
 *
 * Items are grouped into time buckets rendered as section headers:
 *   • Today
 *   • Yesterday
 *   • This Week   (2–6 days ago)
 *   • Earlier
 *
 * The adapter works with a flat sealed list (NotifItem) that is built
 * in buildGroupedList() before being submitted to RecyclerView.
 *
 * Usage:
 *   adapter.submitGrouped(rawNotificationList);
 */
public class NotificationAdapter
        extends ListAdapter<NotificationAdapter.NotifItem, RecyclerView.ViewHolder> {

    // ── View types ────────────────────────────────────────────────────────
    private static final int TYPE_HEADER       = 0;
    private static final int TYPE_NOTIFICATION = 1;

    private static final SimpleDateFormat TIME_FMT =
            new SimpleDateFormat("hh:mm a", Locale.getDefault());
    private static final SimpleDateFormat DATE_FMT =
            new SimpleDateFormat("dd MMM", Locale.getDefault());

    // ── Sealed list item ──────────────────────────────────────────────────

    public static abstract class NotifItem {
        public abstract int type();

        /** Section header (e.g. "Today", "Yesterday") */
        public static class Header extends NotifItem {
            public final String label;
            Header(String label) { this.label = label; }
            @Override public int type() { return TYPE_HEADER; }
        }

        /** Actual notification row */
        public static class Row extends NotifItem {
            public final AppNotification notification;
            Row(AppNotification n) { this.notification = n; }
            @Override public int type() { return TYPE_NOTIFICATION; }
        }
    }

    // ── DiffUtil ──────────────────────────────────────────────────────────

    public NotificationAdapter() {
        super(new DiffUtil.ItemCallback<NotifItem>() {
            @Override
            public boolean areItemsTheSame(@NonNull NotifItem a, @NonNull NotifItem b) {
                if (a.type() != b.type()) return false;
                if (a instanceof NotifItem.Header && b instanceof NotifItem.Header) {
                    return ((NotifItem.Header) a).label.equals(((NotifItem.Header) b).label);
                }
                if (a instanceof NotifItem.Row && b instanceof NotifItem.Row) {
                    return ((NotifItem.Row) a).notification.getNotificationId()
                            .equals(((NotifItem.Row) b).notification.getNotificationId());
                }
                return false;
            }

            @Override
            public boolean areContentsTheSame(@NonNull NotifItem a, @NonNull NotifItem b) {
                if (a instanceof NotifItem.Row && b instanceof NotifItem.Row) {
                    AppNotification na = ((NotifItem.Row) a).notification;
                    AppNotification nb = ((NotifItem.Row) b).notification;
                    return na.isRead() == nb.isRead()
                            && na.getTitle().equals(nb.getTitle())
                            && na.getMessage().equals(nb.getMessage());
                }
                return true; // headers don't change content
            }
        });
    }

    // ── Public API ────────────────────────────────────────────────────────

    /**
     * Call this instead of submitList(). Groups raw notifications by time bucket
     * and inserts section header items automatically.
     */
    public void submitGrouped(List<AppNotification> notifications) {
        submitList(buildGroupedList(notifications));
    }

    // ── ViewHolder factory ────────────────────────────────────────────────

    @Override
    public int getItemViewType(int position) {
        return getItem(position).type();
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inf = LayoutInflater.from(parent.getContext());
        if (viewType == TYPE_HEADER) {
            View v = inf.inflate(R.layout.item_notification_header, parent, false);
            return new HeaderViewHolder(v);
        } else {
            View v = inf.inflate(R.layout.item_notification, parent, false);
            return new NotifViewHolder(v);
        }
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof HeaderViewHolder) {
            ((HeaderViewHolder) holder).bind((NotifItem.Header) getItem(position));
        } else {
            ((NotifViewHolder) holder).bind(((NotifItem.Row) getItem(position)).notification);
        }
    }

    // ── Header ViewHolder ─────────────────────────────────────────────────

    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvLabel;

        HeaderViewHolder(View itemView) {
            super(itemView);
            tvLabel = itemView.findViewById(R.id.tv_notif_header_label);
        }

        void bind(NotifItem.Header header) {
            tvLabel.setText(header.label);
        }
    }

    // ── Notification row ViewHolder ───────────────────────────────────────

    static class NotifViewHolder extends RecyclerView.ViewHolder {
        private final ImageView ivIcon;
        private final TextView  tvTitle;
        private final TextView  tvMessage;
        private final TextView  tvTime;

        NotifViewHolder(View itemView) {
            super(itemView);
            ivIcon    = itemView.findViewById(R.id.ivNotifIcon);
            tvTitle   = itemView.findViewById(R.id.tvNotifTitle);
            tvMessage = itemView.findViewById(R.id.tvNotifMessage);
            tvTime    = itemView.findViewById(R.id.tvNotifTime);
        }

        void bind(AppNotification n) {
            tvTitle.setText(n.getTitle());
            tvMessage.setText(n.getMessage());

            // Format timestamp — show time if today, date otherwise
            if (n.getCreatedAt() != null) {
                Date d = n.getCreatedAt().toDate();
                if (isToday(d)) {
                    tvTime.setText(TIME_FMT.format(d));
                } else {
                    tvTime.setText(DATE_FMT.format(d));
                }
            } else {
                tvTime.setText("");
            }

            // Type-specific icon
            int iconRes;
            switch (n.getType() != null ? n.getType() : "") {
                case "booking":     iconRes = R.drawable.ic_bookings;      break;
                case "power_alert": iconRes = R.drawable.ic_power_alert;   break;
                case "sos":         iconRes = R.drawable.ic_sos;           break;
                default:            iconRes = R.drawable.ic_notifications; break;
            }
            ivIcon.setImageResource(iconRes);

            // Unread highlight
            itemView.setBackgroundResource(
                    n.isRead() ? android.R.color.transparent
                               : R.drawable.bg_notification_unread);
        }

        private static boolean isToday(Date date) {
            Calendar today = Calendar.getInstance();
            Calendar cal   = Calendar.getInstance();
            cal.setTime(date);
            return today.get(Calendar.YEAR)         == cal.get(Calendar.YEAR)
                && today.get(Calendar.DAY_OF_YEAR)  == cal.get(Calendar.DAY_OF_YEAR);
        }
    }

    // ── Grouping logic ────────────────────────────────────────────────────

    /**
     * Sorts notifications newest-first, then groups them into time buckets.
     * Returns a flat list interleaved with Header items.
     *
     * Buckets (in order):
     *   Today      — same calendar day
     *   Yesterday  — one calendar day ago
     *   This Week  — 2–6 days ago
     *   Earlier    — 7+ days ago
     */
    private static List<NotifItem> buildGroupedList(List<AppNotification> raw) {
        List<NotifItem> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return result;

        // Sort newest first (defensive — Firestore query is already ordered)
        List<AppNotification> sorted = new ArrayList<>(raw);
        sorted.sort((a, b) -> {
            if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
            if (a.getCreatedAt() == null) return 1;
            if (b.getCreatedAt() == null) return -1;
            return b.getCreatedAt().compareTo(a.getCreatedAt()); // desc
        });

        // Bucket boundaries
        Calendar now       = Calendar.getInstance();
        Calendar startOfToday     = dayStart(now, 0);
        Calendar startOfYesterday = dayStart(now, -1);
        Calendar startOfWeek      = dayStart(now, -6); // "This Week" = last 7 days

        String lastHeader = null;

        for (AppNotification n : sorted) {
            String bucket = getBucket(n, startOfToday, startOfYesterday, startOfWeek);
            if (!bucket.equals(lastHeader)) {
                result.add(new NotifItem.Header(bucket));
                lastHeader = bucket;
            }
            result.add(new NotifItem.Row(n));
        }

        return result;
    }

    private static String getBucket(AppNotification n,
                                    Calendar startOfToday,
                                    Calendar startOfYesterday,
                                    Calendar startOfWeek) {
        if (n.getCreatedAt() == null) return "Earlier";
        long ts = n.getCreatedAt().toDate().getTime();
        if (ts >= startOfToday.getTimeInMillis())     return "Today";
        if (ts >= startOfYesterday.getTimeInMillis()) return "Yesterday";
        if (ts >= startOfWeek.getTimeInMillis())      return "This Week";
        return "Earlier";
    }

    /** Returns a Calendar set to midnight (start of day) for today − offsetDays. */
    private static Calendar dayStart(Calendar base, int offsetDays) {
        Calendar c = (Calendar) base.clone();
        c.add(Calendar.DAY_OF_YEAR, offsetDays);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }
}

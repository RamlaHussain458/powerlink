package lk.ramla.powerlink.adapter;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.RatingBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ItemBookingBinding;
import lk.ramla.powerlink.model.Booking;
import lk.ramla.powerlink.utils.PLToast;

public class BookingAdapter extends ListAdapter<BookingAdapter.BookingItem, RecyclerView.ViewHolder> {

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_BOOKING = 1;

    private static final SimpleDateFormat TIME_FMT =
            new SimpleDateFormat("hh:mm a", Locale.getDefault());
    private static final SimpleDateFormat DATE_FMT =
            new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());


    public static abstract class BookingItem {
        public abstract int type();

        public static class Header extends BookingItem {
            public final String label;

            Header(String label) {
                this.label = label;
            }

            @Override
            public int type() {
                return TYPE_HEADER;
            }
        }

        public static class Row extends BookingItem {
            public final Booking booking;

            Row(Booking b) {
                this.booking = b;
            }

            @Override
            public int type() {
                return TYPE_BOOKING;
            }
        }
    }


    private boolean sheetShownThisSession = false;
    private final List<PendingRating> pendingRatingQueue = new ArrayList<>();
    private int pendingChecks = 0;

    private static class PendingRating {
        final Booking booking;
        final ItemBookingBinding cardBinding;

        PendingRating(Booking b, ItemBookingBinding cb) {
            booking = b;
            cardBinding = cb;
        }
    }

    public BookingAdapter() {
        super(new DiffUtil.ItemCallback<BookingItem>() {
            @Override
            public boolean areItemsTheSame(@NonNull BookingItem a, @NonNull BookingItem b) {
                if (a.type() != b.type()) return false;
                if (a instanceof BookingItem.Header && b instanceof BookingItem.Header)
                    return ((BookingItem.Header) a).label.equals(((BookingItem.Header) b).label);
                if (a instanceof BookingItem.Row && b instanceof BookingItem.Row)
                    return ((BookingItem.Row) a).booking.getBookingId()
                            .equals(((BookingItem.Row) b).booking.getBookingId());
                return false;
            }

            @Override
            public boolean areContentsTheSame(@NonNull BookingItem a, @NonNull BookingItem b) {
                if (a instanceof BookingItem.Row && b instanceof BookingItem.Row) {
                    Booking ba = ((BookingItem.Row) a).booking;
                    Booking bb = ((BookingItem.Row) b).booking;
                    return ba.getStatus().equals(bb.getStatus());
                }
                return true;
            }
        });
    }


    public void submitBookings(List<Booking> bookings) {
        sheetShownThisSession = false;
        pendingRatingQueue.clear();
        pendingChecks = 0;
        super.submitList(buildGroupedList(bookings));
    }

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
        }
        return new BookingViewHolder(
                ItemBookingBinding.inflate(inf, parent, false), this);
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof HeaderViewHolder) {
            ((HeaderViewHolder) holder).bind((BookingItem.Header) getItem(position));
        } else {
            ((BookingViewHolder) holder).bind(((BookingItem.Row) getItem(position)).booking);
        }
    }

    void onUnratedBookingFound(Booking booking, ItemBookingBinding cardBinding) {
        pendingRatingQueue.add(new PendingRating(booking, cardBinding));
        pendingChecks--;
        maybeShowSheet(cardBinding.getRoot().getContext());
    }

    void onRatingCheckComplete() {
        pendingChecks--;
    }

    void incrementPendingChecks() {
        pendingChecks++;
    }

    private void maybeShowSheet(Context ctx) {
        if (pendingChecks > 0 || sheetShownThisSession || pendingRatingQueue.isEmpty()) return;
        sheetShownThisSession = true;
        PendingRating first = pendingRatingQueue.get(0);
        showRatingBottomSheet(ctx, first.booking, first.cardBinding);
    }

    private void showRatingBottomSheet(Context ctx, Booking booking, ItemBookingBinding cardBinding) {
        BottomSheetDialog sheet = new BottomSheetDialog(ctx,
                com.google.android.material.R.style.Theme_Material3_Light_BottomSheetDialog);
        View sheetView = LayoutInflater.from(ctx).inflate(R.layout.dialog_rate_provider, null);
        sheet.setContentView(sheetView);

        TextView tvHint = sheetView.findViewById(R.id.tvRatingHint);
        if (tvHint != null) {
            String name = booking.getProviderName();
            tvHint.setText((name != null && !name.isEmpty()) ? "How was " + name + "?" : "How was your experience?");
        }

        RatingBar ratingBar = sheetView.findViewById(R.id.ratingBarDialog);
        TextInputEditText etComment = sheetView.findViewById(R.id.etRatingComment);
        Button btnSubmit = sheetView.findViewById(R.id.btnRateSubmit);
        Button btnSkip = sheetView.findViewById(R.id.btnRateSkip);

        if (btnSkip != null) btnSkip.setOnClickListener(v -> sheet.dismiss());
        if (btnSubmit != null) {
            btnSubmit.setOnClickListener(v -> {
                if (ratingBar == null || ratingBar.getRating() == 0) {
                    PLToast.show(ctx, "Please tap a star to rate", PLToast.SHORT);
                    return;
                }
                float stars = ratingBar.getRating();
                String comment = (etComment != null && etComment.getText() != null)
                        ? etComment.getText().toString().trim() : "";
                btnSubmit.setEnabled(false);
                submitRating(booking.getBookingId(), booking.getProviderId(),
                        stars, comment, cardBinding, ctx, sheet);
            });
        }
        sheet.show();
    }

    private void submitRating(String bookingId, String providerId,
                              float stars, String comment,
                              ItemBookingBinding cardBinding,
                              Context ctx, BottomSheetDialog sheet) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.runTransaction(tx -> {
            com.google.firebase.firestore.DocumentSnapshot provSnap =
                    tx.get(db.collection("providers").document(providerId));
            Double ratingObj = provSnap.getDouble("rating");
            Long totalObj = provSnap.getLong("totalRatings");
            float currentRating = (ratingObj != null) ? ratingObj.floatValue() : 0f;
            int totalRatings = (totalObj != null) ? totalObj.intValue() : 0;
            int newTotal = totalRatings + 1;
            float newAvg = ((currentRating * totalRatings) + stars) / newTotal;
            tx.update(provSnap.getReference(), "rating", (double) newAvg, "totalRatings", (long) newTotal);
            java.util.Map<String, Object> updates = new java.util.HashMap<>();
            updates.put("userRating", (double) stars);
            if (!comment.isEmpty()) updates.put("userRatingComment", comment);
            tx.update(db.collection("bookings").document(bookingId), updates);
            return null;
        }).addOnSuccessListener(unused -> {
            sheet.dismiss();
            PLToast.show(ctx, "Thanks for rating! ⭐", PLToast.SHORT);
            cardBinding.ratingBar.setRating(stars);
            cardBinding.ratingBar.setIsIndicator(true);
            cardBinding.tvRatingLabel.setText("Your rating");
            cardBinding.btnSubmitRating.setVisibility(View.GONE);
        }).addOnFailureListener(e -> {
            PLToast.show(ctx, "Could not save rating. Try again.", PLToast.SHORT);
            sheet.dismiss();
        });
    }

    private static List<BookingItem> buildGroupedList(List<Booking> raw) {
        List<BookingItem> result = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return result;

        List<Booking> sorted = new ArrayList<>(raw);
        sorted.sort((a, b) -> {
            if (a.getCreatedAt() == null && b.getCreatedAt() == null) return 0;
            if (a.getCreatedAt() == null) return 1;
            if (b.getCreatedAt() == null) return -1;
            return b.getCreatedAt().compareTo(a.getCreatedAt()); // newest first
        });

        Calendar now = Calendar.getInstance();
        Calendar startOfToday = dayStart(now, 0);
        Calendar startOfYesterday = dayStart(now, -1);
        Calendar startOfWeek = dayStart(now, -6);
        Calendar startOfMonth = dayStart(now, -29);

        String lastHeader = null;
        for (Booking b : sorted) {
            String bucket = getBucket(b, startOfToday, startOfYesterday, startOfWeek, startOfMonth);
            if (!bucket.equals(lastHeader)) {
                result.add(new BookingItem.Header(bucket));
                lastHeader = bucket;
            }
            result.add(new BookingItem.Row(b));
        }
        return result;
    }

    private static String getBucket(Booking b,
                                    Calendar startOfToday,
                                    Calendar startOfYesterday,
                                    Calendar startOfWeek,
                                    Calendar startOfMonth) {
        if (b.getCreatedAt() == null) return "Earlier";
        long ts = b.getCreatedAt().toDate().getTime();
        if (ts >= startOfToday.getTimeInMillis()) return "Today";
        if (ts >= startOfYesterday.getTimeInMillis()) return "Yesterday";
        if (ts >= startOfWeek.getTimeInMillis()) return "This Week";
        if (ts >= startOfMonth.getTimeInMillis()) return "This Month";
        return "Earlier";
    }

    private static Calendar dayStart(Calendar base, int offsetDays) {
        Calendar c = (Calendar) base.clone();
        c.add(Calendar.DAY_OF_YEAR, offsetDays);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }


    static class HeaderViewHolder extends RecyclerView.ViewHolder {
        private final TextView tvLabel;

        HeaderViewHolder(View v) {
            super(v);
            tvLabel = v.findViewById(R.id.tv_notif_header_label);
        }

        void bind(BookingItem.Header h) {
            tvLabel.setText(h.label);
        }
    }

    static class BookingViewHolder extends RecyclerView.ViewHolder {
        private final ItemBookingBinding b;
        private final BookingAdapter adapter;

        BookingViewHolder(ItemBookingBinding b, BookingAdapter adapter) {
            super(b.getRoot());
            this.b = b;
            this.adapter = adapter;
        }

        void bind(Booking booking) {
            b.tvEquipmentName.setText(booking.getEquipmentName());
            b.tvProviderName.setText(booking.getProviderName());
            b.tvBookingDate.setText(booking.getBookingDate());
            b.tvPrice.setText(String.format(Locale.getDefault(),
                    "Rs. %.2f/day", booking.getPricePerDay()));

            String status = booking.getStatus();
            b.chipStatus.setText(status != null ? capitalize(status) : "Pending");

            switch (status != null ? status : "") {
                case "confirmed":
                case "delivered":
                case "completed":
                    b.chipStatus.setChipBackgroundColorResource(R.color.status_approved);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                case "cancelled":
                    b.chipStatus.setChipBackgroundColorResource(R.color.status_suspended);
                    b.chipStatus.setTextColor(Color.WHITE);
                    break;
                default:
                    b.chipStatus.setChipBackgroundColorResource(R.color.status_pending);
                    b.chipStatus.setTextColor(Color.BLACK);
            }

            boolean isActive = "confirmed".equals(status) || "delivered".equals(status);
            if (isActive && booking.getProviderId() != null) {
                b.btnCallProvider.setVisibility(View.VISIBLE);
                b.btnCallProvider.setOnClickListener(v -> fetchPhoneAndDial(booking.getProviderId(), v));
            } else {
                b.btnCallProvider.setVisibility(View.GONE);
            }

            boolean isCompleted = "delivered".equals(status) || "completed".equals(status);
            if (!isCompleted) {
                b.layoutRating.setVisibility(View.GONE);
                return;
            }

            adapter.incrementPendingChecks();
            FirebaseFirestore.getInstance()
                    .collection("bookings").document(booking.getBookingId())
                    .get()
                    .addOnSuccessListener(doc -> {
                        if (doc.contains("userRating")) {
                            double savedRating = doc.getDouble("userRating");
                            b.layoutRating.setVisibility(View.VISIBLE);
                            b.ratingBar.setRating((float) savedRating);
                            b.ratingBar.setIsIndicator(true);
                            b.tvRatingLabel.setText("Your rating");
                            b.btnSubmitRating.setVisibility(View.GONE);
                            adapter.onRatingCheckComplete();
                        } else {
                            showRatingPromptInCard(booking);
                            adapter.onUnratedBookingFound(booking, b);
                        }
                    })
                    .addOnFailureListener(e -> adapter.onRatingCheckComplete());
        }

        private void showRatingPromptInCard(Booking booking) {
            b.layoutRating.setVisibility(View.VISIBLE);
            b.ratingBar.setRating(0);
            b.ratingBar.setIsIndicator(true);
            b.tvRatingLabel.setText("How was your experience?");
            b.btnSubmitRating.setText("⭐  Rate Now");
            b.btnSubmitRating.setVisibility(View.VISIBLE);
            b.btnSubmitRating.setOnClickListener(v ->
                    adapter.showRatingBottomSheet(v.getContext(), booking, b));
        }

        private void fetchPhoneAndDial(String providerId, View view) {
            FirebaseFirestore.getInstance()
                    .collection("providers").document(providerId)
                    .get()
                    .addOnSuccessListener(doc -> {
                        String phone = doc.getString("phone");
                        if (phone != null && !phone.isEmpty()) {
                            view.getContext().startActivity(
                                    new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone)));
                        } else {
                            PLToast.show(view.getContext(), "Provider has no phone number on record", PLToast.SHORT);
                        }
                    })
                    .addOnFailureListener(e ->
                            PLToast.show(view.getContext(), "Could not load provider contact", PLToast.SHORT));
        }

        private String capitalize(String s) {
            if (s == null || s.isEmpty()) return s;
            return s.substring(0, 1).toUpperCase() + s.substring(1);
        }
    }
}
package lk.ramla.powerlink.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.repository.NotificationRepository;
import lk.ramla.powerlink.ui.splash.SplashActivity;

/**
 * PowerLinkMessagingService — updated.
 *
 * Changes vs original:
 *   • Every message that passes the role-check is now ALSO written to Firestore
 *     (users/{uid}/notifications/) via NotificationRepository.saveNotification().
 *     This feeds the bell-icon panel (NotificationsActivity) so users can review
 *     notification history even after swiping the system notification away.
 *
 *   • FIX: setSmallIcon changed from ic_bookings → ic_logo so the app's own
 *     logo appears in the status bar / notification shade when a push arrives.
 *
 * Role-based filtering logic unchanged — provider notifications are silently
 * dropped when the current account is a user and vice versa.
 */
public class PowerLinkMessagingService extends FirebaseMessagingService {

    private static final String TAG        = "PLMessaging";
    private static final String CHANNEL_ID = "bookings";

    private final NotificationRepository notifRepo = new NotificationRepository();

    // ── Message received ──────────────────────────────────────────────────

    @Override
    public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message);

        String title = "PowerLink";
        String body  = "";

        if (message.getNotification() != null) {
            if (message.getNotification().getTitle() != null)
                title = message.getNotification().getTitle();
            if (message.getNotification().getBody() != null)
                body  = message.getNotification().getBody();
        }

        if (body.isEmpty() && message.getData().containsKey("body")) {
            body  = message.getData().get("body");
            title = message.getData().containsKey("title")
                    ? message.getData().get("title") : title;
        }

        String targetRole = message.getData().get("target_role");
        if (targetRole == null || targetRole.isEmpty()) {
            // No role specified — show the push notification in the status bar only.
            // Do NOT write to any Firestore bell collection: we don't know whether
            // this user is a user or a provider, so saving to users/{uid}/notifications
            // would incorrectly surface provider-targeted alerts in the user's bell.
            showNotification(title, body);
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) return;

        final String uid    = currentUser.getUid();
        final String fTitle = title;
        final String fBody  = body;
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("users").document(uid).get()
                .addOnSuccessListener(userDoc -> {
                    if (userDoc.exists()) {
                        if ("user".equals(targetRole)) {
                            // User role — show notification and save to users/{uid}/notifications
                            showAndSaveNotification(fTitle, fBody);
                        } else {
                            Log.d(TAG, "Notification for provider dropped (current role: user)");
                        }
                    } else {
                        db.collection("providers").document(uid).get()
                                .addOnSuccessListener(providerDoc -> {
                                    if (providerDoc.exists()) {
                                        if ("provider".equals(targetRole)) {
                                            // Provider role — show the system notification and
                                            // persist to providers/{uid}/notifications for the bell.
                                            showNotification(fTitle, fBody);
                                            saveProviderNotification(uid, fTitle, fBody);
                                        } else {
                                            Log.d(TAG, "Notification for user dropped (current role: provider)");
                                        }
                                    } else {
                                        // Unknown role — show push only, don't write to any bell.
                                        showNotification(fTitle, fBody);
                                    }
                                })
                                .addOnFailureListener(e -> showNotification(fTitle, fBody));
                    }
                })
                .addOnFailureListener(e -> showNotification(fTitle, fBody));
    }

    /**
     * Posts the system notification AND writes the event to the USER's Firestore
     * notifications so it appears in their bell-icon panel.
     */
    private void showAndSaveNotification(String title, String body) {
        showNotification(title, body);
        notifRepo.saveNotification("fcm", title, body);
    }

    /**
     * FIX 1/2: Writes a notification to providers/{uid}/notifications/
     * so provider alerts are completely separated from user alerts.
     */
    private void saveProviderNotification(String uid, String title, String body) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String docId = db.collection("providers").document(uid)
                .collection("notifications").document().getId();
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("notificationId", docId);
        data.put("type",           "fcm");
        data.put("title",          title);
        data.put("message",        body);
        data.put("read",           false);
        data.put("createdAt",      com.google.firebase.Timestamp.now());
        db.collection("providers").document(uid)
                .collection("notifications").document(docId)
                .set(data)
                .addOnFailureListener(e -> Log.e(TAG, "saveProviderNotification failed", e));
    }

    private void showNotification(String title, String body) {
        createChannel();

        Intent intent = new Intent(this, SplashActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int flags = PendingIntent.FLAG_ONE_SHOT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;

        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent, flags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                // FIX: was R.drawable.ic_bookings — now R.drawable.ic_logo so the
                // app's own logo shows in the status bar when the notification pops.
                .setSmallIcon(R.drawable.ic_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent);

        try {
            NotificationManagerCompat.from(this)
                    .notify((int) System.currentTimeMillis(), builder.build());
        } catch (SecurityException e) {
            Log.w(TAG, "Notification permission missing: " + e.getMessage());
        }
    }

    // ── Token refresh ─────────────────────────────────────────────────────

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        Log.d(TAG, "FCM token refreshed");
        saveFcmToken(token);
    }

    public static void saveFcmToken(String token) {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null || token == null) return;
        String uid = currentUser.getUid();
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("users").document(uid)
                .update("fcmToken", token)
                .addOnFailureListener(e -> Log.d(TAG, "users token save skipped"));
        db.collection("providers").document(uid)
                .update("fcmToken", token)
                .addOnFailureListener(e -> Log.d(TAG, "providers token save skipped"));
    }

    // ── Channel ───────────────────────────────────────────────────────────

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Booking Notifications",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Alerts for new bookings and delivery updates");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }
}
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
import lk.ramla.powerlink.ui.splash.SplashActivity;

/**
 * PowerLinkMessagingService  (FIXED)
 *
 * Bug fixed: when testing on a single device with two accounts (user + provider),
 * both accounts share the same FCM token. This caused provider-targeted push
 * notifications to show up on the user account and vice versa.
 *
 * Fix: Cloud Functions now include a "target_role" field ("user" or "provider")
 * in the FCM data payload. onMessageReceived() reads this field and looks up the
 * current account's role in Firestore. If the roles don't match, the notification
 * is silently dropped — so each account only sees its own notifications.
 */
public class PowerLinkMessagingService extends FirebaseMessagingService {

    private static final String TAG        = "PLMessaging";
    private static final String CHANNEL_ID = "bookings";

    // -------------------------------------------------------------------------
    // Message received → role-check, then show notification
    // -------------------------------------------------------------------------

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

        // NEW: role-based filtering to prevent cross-account notification leakage
        // on the same device. If no target_role is present, always show (safe default).
        String targetRole = message.getData().get("target_role");
        if (targetRole == null || targetRole.isEmpty()) {
            showNotification(title, body);
            return;
        }

        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            // No one signed in — drop it
            return;
        }

        final String uid   = currentUser.getUid();
        final String fTitle = title;
        final String fBody  = body;
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        // Check "users" collection first
        db.collection("users").document(uid).get()
                .addOnSuccessListener(userDoc -> {
                    if (userDoc.exists()) {
                        // Current account is a regular user
                        if ("user".equals(targetRole)) {
                            showNotification(fTitle, fBody);
                        } else {
                            Log.d(TAG, "Notification for provider dropped (current role: user)");
                        }
                    } else {
                        // Not in "users" — check "providers" collection
                        db.collection("providers").document(uid).get()
                                .addOnSuccessListener(providerDoc -> {
                                    if (providerDoc.exists()) {
                                        // Current account is a provider
                                        if ("provider".equals(targetRole)) {
                                            showNotification(fTitle, fBody);
                                        } else {
                                            Log.d(TAG, "Notification for user dropped (current role: provider)");
                                        }
                                    } else {
                                        // Role unknown — show anyway rather than lose the notification
                                        showNotification(fTitle, fBody);
                                    }
                                })
                                .addOnFailureListener(e -> showNotification(fTitle, fBody));
                    }
                })
                .addOnFailureListener(e -> {
                    // Firestore unavailable — show the notification rather than lose it
                    showNotification(fTitle, fBody);
                });
    }

    private void showNotification(String title, String body) {
        createChannel();

        Intent intent = new Intent(this, SplashActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int flags = PendingIntent.FLAG_ONE_SHOT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, intent, flags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bookings)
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

    // -------------------------------------------------------------------------
    // Token refreshed → save to Firestore
    // -------------------------------------------------------------------------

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
                .addOnFailureListener(e -> Log.d(TAG, "users token save skipped (not a user doc)"));

        db.collection("providers").document(uid)
                .update("fcmToken", token)
                .addOnFailureListener(e -> Log.d(TAG, "providers token save skipped (not a provider doc)"));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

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
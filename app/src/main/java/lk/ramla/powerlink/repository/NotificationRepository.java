package lk.ramla.powerlink.repository;

import android.util.Log;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.util.HashMap;
import java.util.Map;

import lk.ramla.powerlink.model.AppNotification;

/**
 * NotificationRepository
 *
 * Persists notifications to Firestore: users/{uid}/notifications/{id}
 * and provides helpers for reading unread count and marking all read.
 *
 * Called from:
 *   • PowerCutReceiver      — power_alert type
 *   • SosManager            — sos type
 *   • PowerLinkMessagingService — fcm type
 */
public class NotificationRepository {

    private static final String TAG = "NotificationRepo";

    private static final String COL_USERS         = "users";
    private static final String COL_NOTIFICATIONS = "notifications";

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    // ── Write ─────────────────────────────────────────────────────────────

    /**
     * Saves a notification for the currently signed-in user.
     * If no user is signed in the call is a no-op.
     */
    public void saveNotification(String type, String title, String message) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        String uid  = user.getUid();
        String docId = db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS).document().getId();

        Map<String, Object> data = new HashMap<>();
        data.put("notificationId", docId);
        data.put("type",           type);
        data.put("title",          title);
        data.put("message",        message);
        data.put("read",           false);
        data.put("createdAt",      Timestamp.now());

        db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS).document(docId)
                .set(data)
                .addOnFailureListener(e -> Log.e(TAG, "saveNotification failed", e));
    }

    /**
     * Overload used when the uid is known but no Firebase session exists
     * (e.g., called from a BroadcastReceiver before auth is re-established).
     */
    public void saveNotification(String uid, String type, String title, String message) {
        if (uid == null || uid.isEmpty()) return;

        String docId = db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS).document().getId();

        Map<String, Object> data = new HashMap<>();
        data.put("notificationId", docId);
        data.put("type",           type);
        data.put("title",          title);
        data.put("message",        message);
        data.put("read",           false);
        data.put("createdAt",      Timestamp.now());

        db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS).document(docId)
                .set(data)
                .addOnFailureListener(e -> Log.e(TAG, "saveNotification(uid) failed", e));
    }

    // ── Read ──────────────────────────────────────────────────────────────

    /**
     * Returns a real-time Query for all notifications ordered newest-first.
     * Callers attach their own addSnapshotListener().
     */
    public Query getNotificationsQuery(String uid) {
        return db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS)
                .orderBy("createdAt", Query.Direction.DESCENDING);
    }

    /**
     * Returns a real-time Query for unread notifications only — used to
     * count unread for the bell badge.
     */
    public Query getUnreadQuery(String uid) {
        return db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS)
                .whereEqualTo("read", false);
    }

    // ── Mark all read ─────────────────────────────────────────────────────

    public void markAllRead(String uid) {
        db.collection(COL_USERS).document(uid)
                .collection(COL_NOTIFICATIONS)
                .whereEqualTo("read", false)
                .get()
                .addOnSuccessListener(snapshot -> {
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        doc.getReference().update("read", true)
                                .addOnFailureListener(e -> Log.w(TAG, "markRead failed", e));
                    }
                });
    }
}

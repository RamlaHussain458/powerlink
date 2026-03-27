package lk.ramla.powerlink.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import lk.ramla.powerlink.repository.NotificationRepository;
import lk.ramla.powerlink.service.PowerAlertManager;

/**
 * PowerCutReceiver
 *
 * Registered in AndroidManifest for ACTION_POWER_DISCONNECTED.
 * Fires immediately when the charger is unplugged — used as a proxy for
 * site/generator power cuts in a field/construction context.
 *
 * On trigger:
 *   1. Reads real battery level via BatteryManager.
 *   2. Posts a high-priority system notification via PowerAlertManager.
 *   3. Sets a SharedPreferences flag ("power_cut_pending") so
 *      UserDashboardActivity.onResume() can show an in-app dialog even if
 *      the user was in another app when the cut happened.
 *   4. Persists the event to Firestore via NotificationRepository.
 */
public class PowerCutReceiver extends BroadcastReceiver {

    private static final String TAG   = "PowerCutReceiver";

    /** SharedPreferences file shared with UserDashboardActivity */
    public static final String PREFS_POWER  = "powerlink_power_prefs";
    public static final String KEY_PENDING  = "power_cut_pending";
    public static final String KEY_BATTERY  = "power_cut_battery_pct";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_POWER_DISCONNECTED.equals(intent.getAction())) return;

        int batteryPct = readBatteryLevel(context);
        Log.d(TAG, "Power disconnected. Battery: " + batteryPct + "%");

        // 1. System notification
        PowerAlertManager.postPowerCutNotification(context, batteryPct);

        // 2. SharedPreferences flag for onResume() dialog
        SharedPreferences prefs = context.getSharedPreferences(PREFS_POWER, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_PENDING, true)
                .putInt(KEY_BATTERY, batteryPct)
                .apply();

        // 3. Firestore persistence
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            String title   = "Power disruption detected";
            String message = "Charger disconnected. Battery at " + batteryPct
                    + "%. Find nearby providers?";
            new NotificationRepository().saveNotification(
                    user.getUid(), "power_alert", title, message);
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private int readBatteryLevel(Context context) {
        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) {
            int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (pct >= 0 && pct <= 100) return pct;
        }
        return -1; // unknown
    }
}

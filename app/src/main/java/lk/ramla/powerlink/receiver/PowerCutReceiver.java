package lk.ramla.powerlink.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.util.Log;

import lk.ramla.powerlink.service.PowerAlertManager;

/**
 * PowerCutReceiver
 *
 * Registered in AndroidManifest for both ACTION_POWER_CONNECTED and
 * ACTION_POWER_DISCONNECTED.
 *
 * On POWER_DISCONNECTED:
 *   1. Reads real battery level via BatteryManager.
 *   2. Posts a high-priority system notification via PowerAlertManager
 *      with a "Find Providers" action that opens the map.
 *   3. Sets a SharedPreferences flag ("power_cut_pending") so
 *      UserDashboardActivity.onResume() can show an in-app dialog even
 *      if the user was in another app when the cut happened.
 *
 * On POWER_CONNECTED:
 *   Clears the pending flag only — no Firestore write.
 *
 * Charger events are intentionally NOT written to Firestore:
 * plug/unplug can fire repeatedly and would flood the in-app bell panel.
 * The system status-bar notification is the correct channel for these.
 */
public class PowerCutReceiver extends BroadcastReceiver {

    private static final String TAG   = "PowerCutReceiver";

    /** SharedPreferences file shared with UserDashboardActivity */
    public static final String PREFS_POWER  = "powerlink_power_prefs";
    public static final String KEY_PENDING  = "power_cut_pending";
    public static final String KEY_BATTERY  = "power_cut_battery_pct";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();

        // FIX 6: Handle both connected and disconnected states.
        // Previously only ACTION_POWER_DISCONNECTED was handled, so plugging in
        // the charger never fired this receiver and the app always showed "not charging".
        if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
            int batteryPct = readBatteryLevel(context);
            Log.d(TAG, "Charger connected. Battery: " + batteryPct + "%");

            // Clear the power-cut pending flag — device is now charging.
            // We do NOT write a Firestore notification here: charger plug/unplug
            // events are transient and would flood the bell panel. The system
            // status-bar notification from PowerAlertManager is sufficient.
            SharedPreferences prefs = context.getSharedPreferences(PREFS_POWER, Context.MODE_PRIVATE);
            prefs.edit()
                    .putBoolean(KEY_PENDING, false)
                    .putInt(KEY_BATTERY, batteryPct)
                    .apply();
            return;
        }

        if (!Intent.ACTION_POWER_DISCONNECTED.equals(action)) return;

        int batteryPct = readBatteryLevel(context);
        Log.d(TAG, "Power disconnected. Battery: " + batteryPct + "%");

        // 1. System notification (high-priority, directs user to map)
        PowerAlertManager.postPowerCutNotification(context, batteryPct);

        // 2. SharedPreferences flag for onResume() dialog
        SharedPreferences prefs = context.getSharedPreferences(PREFS_POWER, Context.MODE_PRIVATE);
        prefs.edit()
                .putBoolean(KEY_PENDING, true)
                .putInt(KEY_BATTERY, batteryPct)
                .apply();

        // NOTE: We intentionally do NOT write to Firestore here.
        // Charger-connect/disconnect events fire repeatedly and would flood
        // the in-app notification bell. The system status-bar notification
        // from PowerAlertManager is the correct channel for this transient event.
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

package lk.ramla.powerlink.receiver;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.util.Log;

import lk.ramla.powerlink.service.PowerAlertManager;

public class PowerCutReceiver extends BroadcastReceiver {

    private static final String TAG = "PowerCutReceiver";

    public static final String PREFS_POWER = "powerlink_power_prefs";
    public static final String KEY_PENDING = "power_cut_pending";
    public static final String KEY_BATTERY = "power_cut_battery_pct";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;

        int batteryPct = readBatteryLevel(context);

        if (Intent.ACTION_POWER_CONNECTED.equals(action)) {
            Log.d(TAG, "Charger connected. Battery: " + batteryPct + "%");
            context.getSharedPreferences(PREFS_POWER, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_PENDING, false)
                    .putInt(KEY_BATTERY, batteryPct)
                    .apply();
            return;
        }

        if (Intent.ACTION_POWER_DISCONNECTED.equals(action)) {
            Log.d(TAG, "Power disconnected. Battery: " + batteryPct + "%");

            PowerAlertManager.postPowerCutNotification(context, batteryPct);

            context.getSharedPreferences(PREFS_POWER, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_PENDING, true)
                    .putInt(KEY_BATTERY, batteryPct)
                    .apply();
        }
    }

    private int readBatteryLevel(Context context) {
        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (bm != null) {
            int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (pct >= 0 && pct <= 100) return pct;
        }
        return -1;
    }
}

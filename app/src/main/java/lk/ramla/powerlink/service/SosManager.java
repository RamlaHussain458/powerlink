package lk.ramla.powerlink.service;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.util.Log;

/**
 * SosManager
 *
 * Wraps the lecturer's accelerometer sensor integration and adds fall/impact
 * detection for the SOS feature.
 *
 * Algorithm:
 *   Computes the magnitude of the 3-axis acceleration vector.
 *   If magnitude > IMPACT_THRESHOLD (meaning a sudden strong jolt) AND the
 *   last event was less than IMPACT_WINDOW_MS ago, the impact callback fires.
 *
 * Usage (register in Activity / Service onResume/onPause):
 *   SosManager sos = new SosManager(context, () -> showSosDialog());
 *   sos.register();   // in onResume
 *   sos.unregister(); // in onPause / onDestroy
 *
 * Battery level is read on demand so the SOS screen can warn "Low battery".
 */
public class SosManager implements SensorEventListener {

    private static final String TAG = "SosManager";

    // Threshold in m/s² — gravity is ~9.8, so anything above ~25 is a hard knock
    private static final float IMPACT_THRESHOLD = 25.0f;
    // Minimum ms between successive triggers (prevents repeated alerts)
    private static final long  COOLDOWN_MS      = 10_000L;

    public interface OnImpactDetectedListener {
        void onImpactDetected(int batteryPct);
    }

    private final SensorManager             sensorManager;
    private final Sensor                    accelerometer;
    private final Context                   context;
    private final OnImpactDetectedListener  listener;

    private long lastImpactTime = 0;

    public SosManager(Context context, OnImpactDetectedListener listener) {
        this.context      = context.getApplicationContext();
        this.listener     = listener;
        this.sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        this.accelerometer = (sensorManager != null)
                ? sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) : null;
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────

    public void register() {
        if (accelerometer == null) {
            Log.w(TAG, "No accelerometer on this device — SOS detection disabled");
            return;
        }
        sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_NORMAL);
        Log.d(TAG, "SosManager registered");
    }

    public void unregister() {
        if (sensorManager != null) sensorManager.unregisterListener(this);
        Log.d(TAG, "SosManager unregistered");
    }

    // ── SensorEventListener ───────────────────────────────────────────────

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];
        float magnitude = (float) Math.sqrt(x * x + y * y + z * z);

        if (magnitude > IMPACT_THRESHOLD) {
            long now = System.currentTimeMillis();
            if (now - lastImpactTime > COOLDOWN_MS) {
                lastImpactTime = now;
                int battery = readBatteryLevel();
                Log.d(TAG, "Impact detected! Magnitude=" + magnitude + " Battery=" + battery + "%");
                if (listener != null) listener.onImpactDetected(battery);
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) { /* no-op */ }

    // ── Battery ───────────────────────────────────────────────────────────

    /**
     * Reads battery percentage synchronously — safe to call from any thread.
     * Returns -1 if BatteryManager is unavailable.
     */
    public int readBatteryLevel() {
        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (bm == null) return -1;
        int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return (pct >= 0 && pct <= 100) ? pct : -1;
    }

    /**
     * Returns true if the device is currently charging (USB or AC).
     */
    public boolean isCharging() {
        BatteryManager bm = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        if (bm == null) return false;
        return bm.isCharging();
    }
}

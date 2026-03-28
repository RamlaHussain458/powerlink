package lk.ramla.powerlink.ui.sos;

import android.Manifest;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.repository.NotificationRepository;
import lk.ramla.powerlink.service.SosManager;

/**
 * SosActivity
 *
 * Triggered by accelerometer impact detection (via SosManager) or
 * manually by the user. Shows:
 *   • Low-battery warning banner when battery < LOW_BATTERY_THRESHOLD
 *   • Charging state
 *   • "Call Emergency Contact" button — dials the number stored in the
 *     user's Firestore profile under the field "emergencyContact"
 *   • "I'm OK" dismiss button
 *
 * The emergency contact is stored in the user doc (users/{uid}/emergencyContact),
 * not the provider's phone — this is personal SOS, not provider contact.
 */
public class SosActivity extends AppCompatActivity {

    private static final String TAG                  = "SosActivity";
    private static final int    LOW_BATTERY_THRESHOLD = 20;
    private static final int    CALL_PERMISSION_RC    = 101;

    public static final String EXTRA_BATTERY_PCT = "battery_pct";

    private TextView tvBatteryWarning;
    private TextView tvBatteryValue;
    private TextView tvChargingState;
    private TextView tvEmergencyContact;
    private Button   btnCall;
    private Button   btnDismiss;

    private String  emergencyPhone = null;
    private int     batteryPct     = -1;
    private SosManager sosManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sos);

        batteryPct = getIntent().getIntExtra(EXTRA_BATTERY_PCT, -1);

        tvBatteryWarning   = findViewById(R.id.tvSosBatteryWarning);
        tvBatteryValue     = findViewById(R.id.tvSosBatteryValue);
        tvChargingState    = findViewById(R.id.tvSosChargingState);
        tvEmergencyContact = findViewById(R.id.tvSosEmergencyContact);
        btnCall            = findViewById(R.id.btnSosCall);
        btnDismiss         = findViewById(R.id.btnSosDismiss);

        // SosManager gives us live battery + charging state
        sosManager = new SosManager(this, (bPct) -> { /* no re-trigger inside SOS screen */ });

        bindBatteryUI();
        loadEmergencyContact();

        btnCall.setOnClickListener(v -> dialEmergencyContact());
        btnDismiss.setOnClickListener(v -> finish());

        // Save SOS event to notification history
        saveNotification();
    }

    // ── Battery UI ────────────────────────────────────────────────────────

    private void bindBatteryUI() {
        // Use the sticky battery-changed intent — this is always accurate regardless
        // of whether the receiver has fired recently. BatteryManager.isCharging()
        // can return stale data in some OEM ROMs; the sticky intent never lies.
        Intent batteryStatus = registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

        // Live battery percentage
        int live = sosManager.readBatteryLevel();
        if (live >= 0) batteryPct = live;

        if (batteryPct >= 0) {
            tvBatteryValue.setText("Battery: " + batteryPct + "%");
        } else {
            tvBatteryValue.setText("Battery level unknown");
        }

        if (batteryPct >= 0 && batteryPct <= LOW_BATTERY_THRESHOLD) {
            tvBatteryWarning.setVisibility(View.VISIBLE);
            tvBatteryWarning.setText("⚠️ Low battery — call may disconnect soon");
        } else {
            tvBatteryWarning.setVisibility(View.GONE);
        }

        // Derive charging state from the sticky intent (fixes "Not charging" bug)
        boolean charging = false;
        if (batteryStatus != null) {
            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL);
        }
        tvChargingState.setText(charging ? "🔋 Charging" : "🔋 Not charging");
    }

    // ── Emergency Contact ─────────────────────────────────────────────────

    private void loadEmergencyContact() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            tvEmergencyContact.setText("No emergency contact set");
            btnCall.setEnabled(false);
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("users").document(user.getUid())
                .get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        String contact = doc.getString("emergencyContact");
                        if (contact != null && !contact.isEmpty()) {
                            emergencyPhone = contact;
                            tvEmergencyContact.setText("Emergency contact: " + contact);
                            btnCall.setEnabled(true);
                        } else {
                            tvEmergencyContact.setText("No emergency contact set in profile");
                            btnCall.setEnabled(false);
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    tvEmergencyContact.setText("Could not load contact");
                    btnCall.setEnabled(false);
                });
    }

    private void dialEmergencyContact() {
        if (emergencyPhone == null) return;

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CALL_PHONE}, CALL_PERMISSION_RC);
            return;
        }
        placeCall();
    }

    private void placeCall() {
        Intent callIntent = new Intent(Intent.ACTION_CALL,
                Uri.parse("tel:" + emergencyPhone));
        startActivity(callIntent);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CALL_PERMISSION_RC
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            placeCall();
        } else {
            Toast.makeText(this,
                    "Phone call permission denied — dial manually",
                    Toast.LENGTH_SHORT).show();
        }
    }

    // ── Notification history ──────────────────────────────────────────────

    private void saveNotification() {
        String msg = (batteryPct >= 0)
                ? "Impact detected. Battery at " + batteryPct + "%."
                : "Impact detected.";
        new NotificationRepository().saveNotification(
                "sos", "SOS Triggered", msg);
    }
}

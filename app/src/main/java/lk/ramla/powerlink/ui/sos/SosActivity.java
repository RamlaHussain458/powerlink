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

import lk.ramla.powerlink.utils.PLToast;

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


public class SosActivity extends AppCompatActivity {

    private static final String TAG = "SosActivity";
    private static final int LOW_BATTERY_THRESHOLD = 20;
    private static final int CALL_PERMISSION_RC = 101;

    public static final String EXTRA_BATTERY_PCT = "battery_pct";

    private TextView tvBatteryWarning;
    private TextView tvBatteryValue;
    private TextView tvChargingState;
    private TextView tvEmergencyContact;
    private Button btnCall;
    private Button btnDismiss;

    private String emergencyPhone = null;
    private int batteryPct = -1;
    private SosManager sosManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_sos);

        batteryPct = getIntent().getIntExtra(EXTRA_BATTERY_PCT, -1);

        tvBatteryWarning = findViewById(R.id.tvSosBatteryWarning);
        tvBatteryValue = findViewById(R.id.tvSosBatteryValue);
        tvChargingState = findViewById(R.id.tvSosChargingState);
        tvEmergencyContact = findViewById(R.id.tvSosEmergencyContact);
        btnCall = findViewById(R.id.btnSosCall);
        btnDismiss = findViewById(R.id.btnSosDismiss);

        sosManager = new SosManager(this, (bPct) -> {
        });

        bindBatteryUI();
        loadEmergencyContact();

        btnCall.setOnClickListener(v -> dialEmergencyContact());
        btnDismiss.setOnClickListener(v -> finish());

        saveNotification();
    }


    private void bindBatteryUI() {

        Intent batteryStatus = registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));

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

        boolean charging = false;
        if (batteryStatus != null) {
            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            charging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL);
        }
        tvChargingState.setText(charging ? "🔋 Charging" : "🔋 Not charging");
    }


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
            PLToast.show(this, "Phone call permission denied — dial manually", PLToast.SHORT);
        }
    }


    private void saveNotification() {
        String msg = (batteryPct >= 0)
                ? "Impact detected. Battery at " + batteryPct + "%."
                : "Impact detected.";
        new NotificationRepository().saveNotification(
                "sos", "SOS Triggered", msg);
    }
}

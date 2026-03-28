package lk.ramla.powerlink.ui.provider;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.NotificationAdapter;
import lk.ramla.powerlink.model.AppNotification;

/**
 * ProviderNotificationsActivity — FIX 3
 *
 * Opened when the provider taps the bell icon on the toolbar.
 * Reads from providers/{uid}/notifications/ (NOT users/{uid}/notifications/)
 * so provider alerts (new bookings) are completely separate from user alerts.
 *
 * Mirrors the structure of NotificationsActivity (user side) but points to
 * the providers Firestore collection.
 */
public class ProviderNotificationsActivity extends AppCompatActivity {

    private RecyclerView         rvNotifications;
    private TextView             tvEmpty;
    private ProgressBar          progressBar;
    private NotificationAdapter  adapter;
    private ListenerRegistration listenerReg;
    private String               uid;

    private boolean firstLoadDone = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications); // reuse the same layout

        // FIX 5: Wire the layout's Toolbar so status bar collision is resolved
        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Notifications");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        rvNotifications = findViewById(R.id.rvNotifications);
        tvEmpty         = findViewById(R.id.tvNotificationsEmpty);
        progressBar     = findViewById(R.id.progressBarNotifications);

        adapter = new NotificationAdapter();
        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        rvNotifications.setAdapter(adapter);

        tvEmpty.setVisibility(View.GONE);
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        uid = user.getUid();

        startListening();
    }

    private void startListening() {
        // FIX 3: Query providers/{uid}/notifications, NOT users/{uid}/notifications
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Query query = db.collection("providers").document(uid)
                .collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING);

        listenerReg = query.addSnapshotListener((snapshot, error) -> {
            if (error != null || snapshot == null) {
                if (progressBar != null) progressBar.setVisibility(View.GONE);
                tvEmpty.setVisibility(View.VISIBLE);
                return;
            }

            List<AppNotification> list = new ArrayList<>();
            for (DocumentSnapshot doc : snapshot.getDocuments()) {
                AppNotification n = doc.toObject(AppNotification.class);
                if (n != null) list.add(n);
            }

            adapter.submitList(list);
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);

            // Mark all read after first render
            if (!firstLoadDone) {
                firstLoadDone = true;
                markAllRead(db);
            }
        });
    }

    private void markAllRead(FirebaseFirestore db) {
        db.collection("providers").document(uid)
                .collection("notifications")
                .whereEqualTo("read", false)
                .get()
                .addOnSuccessListener(snapshot -> {
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        doc.getReference().update("read", true);
                    }
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (listenerReg != null) listenerReg.remove();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

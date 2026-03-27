package lk.ramla.powerlink.ui.user;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.NotificationAdapter;
import lk.ramla.powerlink.model.AppNotification;
import lk.ramla.powerlink.repository.NotificationRepository;

/**
 * NotificationsActivity — opened when the user taps the bell icon.
 *
 * Shows all notifications in reverse chronological order with type-specific
 * icons. Marks everything read on open so the badge resets.
 *
 * Data source: real-time Firestore snapshot (users/{uid}/notifications/).
 */
public class NotificationsActivity extends AppCompatActivity {

    private RecyclerView          rvNotifications;
    private TextView              tvEmpty;
    private NotificationAdapter   adapter;
    private NotificationRepository repo;
    private ListenerRegistration  listenerReg;
    private String                uid;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Notifications");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        rvNotifications = findViewById(R.id.rvNotifications);
        tvEmpty         = findViewById(R.id.tvNotificationsEmpty);

        repo    = new NotificationRepository();
        adapter = new NotificationAdapter();

        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        rvNotifications.setAdapter(adapter);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        uid = user.getUid();

        startListening();
        // Mark all notifications read as soon as the panel opens
        repo.markAllRead(uid);
    }

    private void startListening() {
        listenerReg = repo.getNotificationsQuery(uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) return;

                    List<AppNotification> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        AppNotification n = doc.toObject(AppNotification.class);
                        if (n != null) list.add(n);
                    }
                    adapter.submitList(list);
                    tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);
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

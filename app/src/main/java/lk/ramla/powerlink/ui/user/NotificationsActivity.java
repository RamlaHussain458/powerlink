package lk.ramla.powerlink.ui.user;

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
 * BUG FIXES:
 *   1. Added ProgressBar shown while waiting for first Firestore snapshot.
 *      Previously the screen appeared blank/white before data arrived because
 *      the RecyclerView was empty and tvEmpty was VISIBLE by default in XML.
 *      Fix: hide tvEmpty initially; show/hide ProgressBar around first load.
 *
 *   2. markAllRead() moved from onCreate() to after the first snapshot is
 *      delivered so we only mark notifications as read once they are actually
 *      rendered on screen — not pre-emptively before data arrives.
 */
public class NotificationsActivity extends AppCompatActivity {

    private RecyclerView         rvNotifications;
    private TextView             tvEmpty;
    private ProgressBar          progressBar;
    private NotificationAdapter  adapter;
    private NotificationRepository repo;
    private ListenerRegistration listenerReg;
    private String               uid;

    /** Tracks whether we have received at least one snapshot (first load guard). */
    private boolean firstLoadDone = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications);

        // FIX 5: The layout now owns the Toolbar (inside AppBarLayout) so content
        // starts below the status bar. Wire it in here so setTitle / back arrow work.
        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);

        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Notifications");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        rvNotifications = findViewById(R.id.rvNotifications);
        tvEmpty         = findViewById(R.id.tvNotificationsEmpty);
        progressBar     = findViewById(R.id.progressBarNotifications);

        repo    = new NotificationRepository();
        adapter = new NotificationAdapter();

        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        rvNotifications.setAdapter(adapter);

        // FIX 1: Hide the empty-state label while data is loading so we don't
        // show a blank / "No new notifications" screen before Firestore responds.
        tvEmpty.setVisibility(View.GONE);
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        uid = user.getUid();

        startListening();
        // NOTE: markAllRead() is now called inside startListening() after the
        // first snapshot arrives (see FIX 2 below).
    }

    private void startListening() {
        listenerReg = repo.getNotificationsQuery(uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        // Hide loader even on error so we don't spin forever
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

                    // FIX 1 cont.: Hide loader, then show real empty state if needed
                    if (progressBar != null) progressBar.setVisibility(View.GONE);
                    tvEmpty.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);

                    // FIX 2: Mark all read AFTER first data batch is rendered,
                    // not before (previously called in onCreate() before data arrived).
                    if (!firstLoadDone) {
                        firstLoadDone = true;
                        repo.markAllRead(uid);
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

package lk.ramla.powerlink.ui.user;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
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
 * NotificationsActivity — Instagram-style grouped notifications with Clear All.
 *
 * Notifications are grouped by time bucket (Today / Yesterday / This Week / Earlier)
 * via NotificationAdapter.submitGrouped().
 *
 * The Toolbar overflow menu has a single "Clear All" item that deletes all
 * notifications from Firestore after a confirmation dialog.
 */
public class NotificationsActivity extends AppCompatActivity {

    private RecyclerView        rvNotifications;
    private View                layoutEmpty;
    private ProgressBar         progressBar;
    private NotificationAdapter adapter;
    private NotificationRepository repo;
    private ListenerRegistration   listenerReg;
    private String                 uid;

    /** Guards against showing Clear All before data arrives. */
    private boolean firstLoadDone = false;
    /** Current list — kept so we can check isEmpty() for menu visibility. */
    private List<AppNotification> currentList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notifications);

        Toolbar toolbar = findViewById(R.id.toolbar);
        if (toolbar != null) setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Notifications");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        rvNotifications = findViewById(R.id.rvNotifications);
        layoutEmpty     = findViewById(R.id.layout_empty_notifications);
        progressBar     = findViewById(R.id.progressBarNotifications);

        repo    = new NotificationRepository();
        adapter = new NotificationAdapter();

        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        rvNotifications.setAdapter(adapter);

        // Hide empty state while loading
        if (layoutEmpty != null) layoutEmpty.setVisibility(View.GONE);
        if (progressBar != null) progressBar.setVisibility(View.VISIBLE);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        uid = user.getUid();

        startListening();
    }

    // ── Options menu — "Clear All" ─────────────────────────────────────────

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Only show Clear All when there are notifications
        if (firstLoadDone && !currentList.isEmpty()) {
            menu.add(Menu.NONE, R.id.menu_clear_all, Menu.NONE, "Clear All")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_clear_all) {
            confirmClearAll();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void confirmClearAll() {
        new AlertDialog.Builder(this)
                .setTitle("Clear All Notifications")
                .setMessage("Remove all " + currentList.size() + " notification"
                        + (currentList.size() == 1 ? "" : "s") + "? This can't be undone.")
                .setPositiveButton("Clear All", (d, w) -> deleteAllNotifications())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteAllNotifications() {
        if (listenerReg != null) listenerReg.remove(); // stop updates during delete

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("users").document(uid)
                .collection("notifications")
                .get()
                .addOnSuccessListener(snapshot -> {
                    com.google.firebase.firestore.WriteBatch batch =
                            com.google.firebase.firestore.FirebaseFirestore.getInstance().batch();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        batch.delete(doc.getReference());
                    }
                    batch.commit().addOnCompleteListener(task -> {
                        // Resume listening — snapshot will be empty, showing empty state
                        startListening();
                    });
                });
    }

    // ── Real-time listener ────────────────────────────────────────────────

    private void startListening() {
        listenerReg = repo.getNotificationsQuery(uid)
                .addSnapshotListener((snapshot, error) -> {
                    if (progressBar != null) progressBar.setVisibility(View.GONE);

                    if (error != null || snapshot == null) {
                        showEmpty(true);
                        return;
                    }

                    List<AppNotification> list = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        AppNotification n = doc.toObject(AppNotification.class);
                        if (n != null) list.add(n);
                    }

                    currentList = list;
                    adapter.submitGrouped(list);

                    showEmpty(list.isEmpty());

                    if (!firstLoadDone) {
                        firstLoadDone = true;
                        repo.markAllRead(uid);
                        invalidateOptionsMenu(); // show/hide Clear All
                    } else {
                        invalidateOptionsMenu();
                    }
                });
    }

    private void showEmpty(boolean empty) {
        if (rvNotifications != null)
            rvNotifications.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (layoutEmpty != null)
            layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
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

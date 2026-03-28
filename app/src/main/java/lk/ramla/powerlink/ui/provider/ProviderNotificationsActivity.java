package lk.ramla.powerlink.ui.provider;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ProgressBar;

import androidx.appcompat.app.AlertDialog;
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
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.NotificationAdapter;
import lk.ramla.powerlink.model.AppNotification;

/**
 * ProviderNotificationsActivity — provider-side notifications.
 *
 * Reads from providers/{uid}/notifications/ (separate from user notifications).
 * Uses the same grouped NotificationAdapter (Today / Yesterday / This Week / Earlier).
 * Supports Clear All via overflow menu.
 */
public class ProviderNotificationsActivity extends AppCompatActivity {

    private RecyclerView        rvNotifications;
    private View                layoutEmpty;
    private ProgressBar         progressBar;
    private NotificationAdapter adapter;
    private ListenerRegistration listenerReg;
    private String               uid;

    private boolean              firstLoadDone = false;
    private List<AppNotification> currentList  = new ArrayList<>();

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

        adapter = new NotificationAdapter();
        rvNotifications.setLayoutManager(new LinearLayoutManager(this));
        rvNotifications.setAdapter(adapter);

        if (layoutEmpty  != null) layoutEmpty.setVisibility(View.GONE);
        if (progressBar  != null) progressBar.setVisibility(View.VISIBLE);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) { finish(); return; }
        uid = user.getUid();

        startListening();
    }

    // ── Options menu — Clear All ──────────────────────────────────────────

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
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
        if (listenerReg != null) listenerReg.remove();
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("providers").document(uid)
                .collection("notifications")
                .get()
                .addOnSuccessListener(snapshot -> {
                    WriteBatch batch = db.batch();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) batch.delete(doc.getReference());
                    batch.commit().addOnCompleteListener(task -> startListening());
                });
    }

    // ── Listener ─────────────────────────────────────────────────────────

    private void startListening() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Query query = db.collection("providers").document(uid)
                .collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING);

        listenerReg = query.addSnapshotListener((snapshot, error) -> {
            if (progressBar != null) progressBar.setVisibility(View.GONE);
            if (error != null || snapshot == null) { showEmpty(true); return; }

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
                markAllRead(db);
                invalidateOptionsMenu();
            } else {
                invalidateOptionsMenu();
            }
        });
    }

    private void showEmpty(boolean empty) {
        if (rvNotifications != null) rvNotifications.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (layoutEmpty     != null) layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void markAllRead(FirebaseFirestore db) {
        db.collection("providers").document(uid)
                .collection("notifications")
                .whereEqualTo("read", false)
                .get()
                .addOnSuccessListener(snapshot -> {
                    for (DocumentSnapshot doc : snapshot.getDocuments())
                        doc.getReference().update("read", true);
                });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (listenerReg != null) listenerReg.remove();
    }

    @Override
    public boolean onSupportNavigateUp() { finish(); return true; }
}


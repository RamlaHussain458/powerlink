package lk.ramla.powerlink.ui.provider;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import lk.ramla.powerlink.utils.PLToast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.EquipmentProviderAdapter;
import lk.ramla.powerlink.databinding.ActivityProviderDashboardBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.ui.help.HelpActivity;
import lk.ramla.powerlink.ui.settings.SettingsActivity;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;

import de.hdodenhof.circleimageview.CircleImageView;

public class ProviderDashboardActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener {

    private ActivityProviderDashboardBinding binding;
    private AuthViewModel authViewModel;
    private EquipmentViewModel equipmentViewModel;
    private BookingViewModel bookingViewModel;
    private EquipmentProviderAdapter equipmentAdapter;
    private String providerId;

    private ListenerRegistration bellBadgeListener;
    private ListenerRegistration ratingListener;

    private final ActivityResultLauncher<String> notifPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
            });

    private final ActivityResultLauncher<Intent> addEditLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
            });

    private ProviderBookingsFragment bookingsFragment;
    private ProviderBookingsFragment activeBookingsFragment;
    private ProviderProfileFragment profileFragment;
    private boolean suppressBottomNav = false;

    private final ActivityResultLauncher<Intent> settingsLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null
                        && result.getData().getBooleanExtra("open_profile", false)) {
                    showProfile();
                    suppressBottomNav = true;
                    binding.bottomNav.setSelectedItemId(R.id.nav_profile);
                    suppressBottomNav = false;
                }
                deselectDrawerItems();
            });


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProviderDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav, (v, insets) -> {
            int bottom = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bottom);
            return insets;
        });

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        equipmentViewModel = new ViewModelProvider(this).get(EquipmentViewModel.class);
        bookingViewModel = new ViewModelProvider(this).get(BookingViewModel.class);

        if (authViewModel.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }
        providerId = authViewModel.getCurrentUser().getUid();

        setupToolbar();
        setupDrawer();
        setupBottomNav();
        setupEquipmentList();
        setupObservers();
        loadProviderData();
        loadDashboardStats();
        showHome();

        binding.btnGoAddEquipment.setOnClickListener(v ->
                addEditLauncher.launch(new Intent(this, AddEquipmentActivity.class)));

        // Notifications bell
        if (binding.btnNotifications != null) {
            binding.btnNotifications.setOnClickListener(v ->
                    startActivity(new Intent(this, ProviderNotificationsActivity.class)));
        }

        setupBellBadge();
        setupRatingListener();

        if (binding.cardActiveBookings != null) {
            binding.cardActiveBookings.setOnClickListener(v -> {
                showActiveBookings();
                suppressBottomNav = true;
                binding.bottomNav.setSelectedItemId(R.id.nav_bookings);
                suppressBottomNav = false;
            });
        }

        requestNotificationPermissionIfNeeded();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bellBadgeListener != null) bellBadgeListener.remove();
        if (ratingListener != null) ratingListener.remove();
    }


    private void setupBellBadge() {
        bellBadgeListener = FirebaseFirestore.getInstance()
                .collection("providers").document(providerId)
                .collection("notifications")
                .whereEqualTo("read", false)
                .addSnapshotListener((snapshot, e) -> {
                    if (snapshot == null || binding == null) return;
                    int unread = snapshot.size();
                    runOnUiThread(() -> {
                        if (binding.tvBellBadge == null) return;
                        if (unread > 0) {
                            binding.tvBellBadge.setVisibility(View.VISIBLE);
                            binding.tvBellBadge.setText(unread > 99 ? "99+" : String.valueOf(unread));
                        } else {
                            binding.tvBellBadge.setVisibility(View.GONE);
                        }
                    });
                });
    }


    private void setupRatingListener() {
        ratingListener = FirebaseFirestore.getInstance()
                .collection("providers").document(providerId)
                .addSnapshotListener((snap, e) -> {
                    if (snap == null || binding == null || binding.tvDashboardRating == null)
                        return;
                    Long total = snap.getLong("totalRatings");
                    Double rating = snap.getDouble("rating");
                    runOnUiThread(() -> {
                        if (total != null && total > 0 && rating != null) {
                            binding.tvDashboardRating.setText(
                                    String.format(java.util.Locale.getDefault(),
                                            "%.1f / 5.0", rating));
                            if (binding.tvRatingCount != null)
                                binding.tvRatingCount.setText(
                                        total + " rating" + (total == 1 ? "" : "s"));
                            updateStarColors(rating.floatValue());
                        } else {
                            binding.tvDashboardRating.setText("—");
                            if (binding.tvRatingCount != null)
                                binding.tvRatingCount.setText("No ratings yet");
                            updateStarColors(0f);
                        }
                    });
                });
    }

    private void updateStarColors(float rating) {
        ImageView[] stars = {
                binding.ivStar1, binding.ivStar2, binding.ivStar3,
                binding.ivStar4, binding.ivStar5
        };
        if (stars[0] == null) return;
        int filled = Color.parseColor("#FFC107");
        int empty = Color.parseColor("#D1D1D1");
        for (int i = 0; i < 5; i++) {
            if (stars[i] == null) continue;
            if (rating >= i + 1) stars[i].setColorFilter(filled, PorterDuff.Mode.SRC_IN);
            else if (rating >= i + 0.5f)
                stars[i].setColorFilter(Color.parseColor("#FFD54F"), PorterDuff.Mode.SRC_IN);
            else stars[i].setColorFilter(empty, PorterDuff.Mode.SRC_IN);
        }
    }


    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
            }
        }
    }


    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Dashboard");
    }

    private void setupDrawer() {
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, binding.drawerLayout, binding.toolbar,
                R.string.app_name, R.string.app_name);
        binding.drawerLayout.addDrawerListener(toggle);
        toggle.syncState();
        binding.navView.setNavigationItemSelectedListener(this);
    }

    private void setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener(item -> {
            if (suppressBottomNav) return true;
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                showHome();
                return true;
            } else if (id == R.id.nav_equipment) {
                showEquipment();
                return true;
            } else if (id == R.id.nav_bookings) {
                showBookings();
                return true;
            } else if (id == R.id.nav_profile) {
                showProfile();
                return true;
            }
            return false;
        });
    }

    private void setupEquipmentList() {
        equipmentAdapter = new EquipmentProviderAdapter(
                equipment -> equipmentViewModel.toggleAvailability(
                        providerId, equipment.getEquipmentId(), !equipment.isAvailable()),

                equipment -> new androidx.appcompat.app.AlertDialog.Builder(this)
                        .setTitle("Delete Equipment")
                        .setMessage("Delete \"" + equipment.getName() + "\"?\n\n"
                                + "If this equipment has an active booking, it will be "
                                + "marked unavailable instead and you can delete it once done.")
                        .setPositiveButton("Delete", (d, w) ->
                                equipmentViewModel.deleteEquipment(
                                        providerId, equipment.getEquipmentId()))
                        .setNegativeButton("Cancel", null)
                        .show(),

                equipment -> {
                    Intent intent = new Intent(this, AddEquipmentActivity.class);
                    intent.putExtra(AddEquipmentActivity.EXTRA_EQUIPMENT_ID, equipment.getEquipmentId());
                    intent.putExtra(AddEquipmentActivity.EXTRA_NAME, equipment.getName());
                    intent.putExtra(AddEquipmentActivity.EXTRA_TYPE, equipment.getType());
                    intent.putExtra(AddEquipmentActivity.EXTRA_PRICE, equipment.getPricePerDay());
                    intent.putExtra(AddEquipmentActivity.EXTRA_DESCRIPTION, equipment.getDescription());
                    intent.putExtra(AddEquipmentActivity.EXTRA_IMAGE_URL, equipment.getImageUrl());
                    addEditLauncher.launch(intent);
                }
        );
        binding.rvEquipment.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEquipment.setAdapter(equipmentAdapter);
    }

    private void setupObservers() {

        equipmentViewModel.equipmentList.observe(this, resource -> {
            if (resource == null) return;
            if (resource.isSuccess() && resource.data != null) {
                binding.tvTotalEquipment.setText(String.valueOf(resource.data.size()));
                equipmentAdapter.submitList(new java.util.ArrayList<>(resource.data));
            }
        });

        equipmentViewModel.updateResult.observe(this, resource -> {
            if (resource == null || resource.isLoading()) return;
            if (resource.isError()) {
                PLToast.show(this, "Update failed: " + resource.message, PLToast.SHORT);
            }
        });

        equipmentViewModel.deleteResult.observe(this, resource -> {
            if (resource == null || resource.isLoading()) return;
            if (resource.isError()) {
                PLToast.show(this, resource.message, PLToast.LONG);
            } else if (resource.isSuccess()) {
                PLToast.show(this, "Equipment deleted.", PLToast.SHORT);
            }
        });

        bookingViewModel.providerBookings.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                long active = resource.data.stream()
                        .filter(b -> Constants.BOOKING_PENDING.equals(b.getStatus())
                                || Constants.BOOKING_CONFIRMED.equals(b.getStatus()))
                        .count();
                binding.tvActiveBookings.setText(String.valueOf(active));
            }
        });

        authViewModel.providerData.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.tvWelcome.setText("Welcome, " + resource.data.getName() + "!");
                View header = binding.navView.getHeaderView(0);
                ((TextView) header.findViewById(R.id.tv_drawer_name)).setText(resource.data.getName());
                ((TextView) header.findViewById(R.id.tv_drawer_email)).setText(resource.data.getEmail());
                String photo = resource.data.getProfileImageUrl();
                if (photo != null && !photo.isEmpty()) {
                    Glide.with(this).load(photo)
                            .placeholder(R.drawable.ic_account_circle)
                            .into((CircleImageView) header.findViewById(R.id.iv_drawer_profile));
                }
            }
        });
    }

    private void loadProviderData() {
        authViewModel.fetchProviderData(providerId);
    }

    private void loadDashboardStats() {
        equipmentViewModel.loadProviderEquipment(providerId);
        bookingViewModel.loadProviderBookings(providerId);
    }


    private void showHome() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Dashboard");
        binding.layoutDashboard.setVisibility(View.VISIBLE);
        binding.layoutEquipment.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.GONE);
    }

    private void showEquipment() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("My Equipment");
        binding.layoutDashboard.setVisibility(View.GONE);
        binding.layoutEquipment.setVisibility(View.VISIBLE);
        binding.fragmentContainer.setVisibility(View.GONE);
        binding.fabAddEquipment.setOnClickListener(v ->
                addEditLauncher.launch(new Intent(this, AddEquipmentActivity.class)));

    }

    private void showBookings() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Booking Requests");
        binding.layoutDashboard.setVisibility(View.GONE);
        binding.layoutEquipment.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.VISIBLE);
        showFragment(getOrCreateBookingsFragment(), "bookings");
    }

    private void showActiveBookings() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Active Bookings");
        binding.layoutDashboard.setVisibility(View.GONE);
        binding.layoutEquipment.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.VISIBLE);
        showFragment(getOrCreateActiveBookingsFragment(), "active_bookings");
    }

    private void showProfile() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Profile");
        binding.layoutDashboard.setVisibility(View.GONE);
        binding.layoutEquipment.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.VISIBLE);
        showFragment(getOrCreateProfileFragment(), "profile");
    }

    private void openSettings() {
        settingsLauncher.launch(new Intent(this, SettingsActivity.class));
    }

    private void deselectDrawerItems() {
        for (int i = 0; i < binding.navView.getMenu().size(); i++)
            binding.navView.getMenu().getItem(i).setChecked(false);
    }

    private ProviderBookingsFragment getOrCreateBookingsFragment() {
        if (bookingsFragment == null) bookingsFragment = ProviderBookingsFragment.newAllBookings();
        return bookingsFragment;
    }

    private ProviderBookingsFragment getOrCreateActiveBookingsFragment() {
        if (activeBookingsFragment == null)
            activeBookingsFragment = ProviderBookingsFragment.newActiveOnly();
        return activeBookingsFragment;
    }

    private ProviderProfileFragment getOrCreateProfileFragment() {
        if (profileFragment == null) profileFragment = new ProviderProfileFragment();
        return profileFragment;
    }

    private void showFragment(Fragment target, String tag) {
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        for (Fragment f : getSupportFragmentManager().getFragments()) ft.hide(f);
        if (!target.isAdded()) ft.add(R.id.fragment_container, target, tag);
        else ft.show(target);
        ft.commit();
    }


    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        suppressBottomNav = true;
        if (id == R.id.drawer_home) {
            showHome();
            binding.bottomNav.setSelectedItemId(R.id.nav_home);
        } else if (id == R.id.drawer_equipment) {
            showEquipment();
            binding.bottomNav.setSelectedItemId(R.id.nav_equipment);
        } else if (id == R.id.drawer_bookings) {
            showBookings();
            binding.bottomNav.setSelectedItemId(R.id.nav_bookings);
        } else if (id == R.id.drawer_profile) {
            showProfile();
            binding.bottomNav.setSelectedItemId(R.id.nav_profile);
        } else if (id == R.id.drawer_settings) {
            openSettings();
        } else if (id == R.id.drawer_logout) {
            logout();
        } else if (id == R.id.drawer_help) {
            startActivity(new Intent(this, HelpActivity.class));
        }
        suppressBottomNav = false;
        binding.drawerLayout.closeDrawer(GravityCompat.START);
        return true;
    }

    private void logout() {
        authViewModel.logout();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
    }

    @Override
    public void onBackPressed() {
        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START))
            binding.drawerLayout.closeDrawer(GravityCompat.START);
        else
            super.onBackPressed();
    }
}
//package lk.ramla.powerlink.ui.user;
//
//import android.Manifest;
//import android.content.BroadcastReceiver;
//import android.content.Context;
//import android.content.Intent;
//import android.content.IntentFilter;
//import android.content.SharedPreferences;
//import android.content.pm.PackageManager;
//import android.location.Location;
//import android.os.Bundle;
//import android.view.MenuItem;
//import android.view.View;
//import android.widget.TextView;
//
//import androidx.activity.result.ActivityResultLauncher;
//import androidx.activity.result.contract.ActivityResultContracts;
//import androidx.annotation.NonNull;
//import androidx.appcompat.app.ActionBarDrawerToggle;
//import androidx.appcompat.app.AlertDialog;
//import androidx.appcompat.app.AppCompatActivity;
//import androidx.core.content.ContextCompat;
//import androidx.core.view.GravityCompat;
//import androidx.core.view.ViewCompat;
//import androidx.core.view.WindowInsetsCompat;
//import androidx.fragment.app.Fragment;
//import androidx.fragment.app.FragmentTransaction;
//import androidx.lifecycle.ViewModelProvider;
//import androidx.recyclerview.widget.LinearLayoutManager;
//
//import com.bumptech.glide.Glide;
//import com.google.android.gms.location.FusedLocationProviderClient;
//import com.google.android.gms.location.LocationServices;
//import com.google.android.material.badge.BadgeDrawable;
//import com.google.android.material.navigation.NavigationView;
//import com.google.firebase.auth.FirebaseAuth;
//import com.google.firebase.firestore.FirebaseFirestore;
//import com.google.firebase.firestore.ListenerRegistration;
//
//import java.util.ArrayList;
//import java.util.List;
//
//import de.hdodenhof.circleimageview.CircleImageView;
//import lk.ramla.powerlink.R;
//import lk.ramla.powerlink.adapter.ProviderAdapter;
//import lk.ramla.powerlink.databinding.ActivityUserDashboardBinding;
//import lk.ramla.powerlink.model.Provider;
//import lk.ramla.powerlink.receiver.PowerCutReceiver;
//import lk.ramla.powerlink.service.SosManager;
//import lk.ramla.powerlink.ui.auth.LoginActivity;
//import lk.ramla.powerlink.ui.auth.RegisterActivity;
//import lk.ramla.powerlink.ui.help.HelpActivity;
//import lk.ramla.powerlink.ui.map.ProvidersMapActivity;
//import lk.ramla.powerlink.ui.settings.SettingsActivity;
//import lk.ramla.powerlink.ui.sos.SosActivity;
//import lk.ramla.powerlink.utils.CartManager;
//import lk.ramla.powerlink.utils.PLToast;
//import lk.ramla.powerlink.viewmodel.AuthViewModel;
//import lk.ramla.powerlink.viewmodel.ProviderViewModel;
//
//
//public class UserDashboardActivity extends AppCompatActivity
//        implements NavigationView.OnNavigationItemSelectedListener,
//        CartManager.CartChangeListener {
//
//    private static final float NEARBY_RADIUS_KM = 50f;
//
//    private ActivityUserDashboardBinding binding;
//    private AuthViewModel authViewModel;
//    private ProviderViewModel providerViewModel;
//    private ProviderAdapter providerAdapter;
//
//    private UserBookingsFragment bookingsFragment;
//    private UserProfileFragment profileFragment;
//
//    private boolean suppressBottomNav = false;
//    private boolean isGuest = false;
//
//    private TextView tvDrawerCartBadge;
//
//    private Location userLocation = null;
//    private FusedLocationProviderClient fusedClient;
//
//    private SosManager sosManager;
//    private PowerCutReceiver powerCutReceiver;
//    private ListenerRegistration bellBadgeListener;
//    private String currentUid;
//
//    private final ActivityResultLauncher<String> locationPermLauncher =
//            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
//                if (granted) fetchUserLocation();
//            });
//
//    private final ActivityResultLauncher<Intent> settingsLauncher =
//            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
//                if (result.getResultCode() == RESULT_OK && result.getData() != null
//                        && result.getData().getBooleanExtra("open_profile", false)) {
//                    showProfile();
//                    suppressBottomNav = true;
//                    binding.bottomNav.setSelectedItemId(R.id.nav_profile);
//                    suppressBottomNav = false;
//                }
//                deselectDrawerItems();
//            });
//
//
//    @Override
//    protected void onCreate(Bundle savedInstanceState) {
//        super.onCreate(savedInstanceState);
//        binding = ActivityUserDashboardBinding.inflate(getLayoutInflater());
//        setContentView(binding.getRoot());
//
//        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav, (v, insets) -> {
//            int bottomInset = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
//            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bottomInset);
//            return insets;
//        });
//
//        fusedClient = LocationServices.getFusedLocationProviderClient(this);
//        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
//        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);
//
//        isGuest = (authViewModel.getCurrentUser() == null);
//
//        if (!isGuest) {
//            currentUid = authViewModel.getCurrentUser().getUid();
//            sosManager = new SosManager(this, batteryPct -> runOnUiThread(() -> {
//                Intent sos = new Intent(this, SosActivity.class);
//                sos.putExtra(SosActivity.EXTRA_BATTERY_PCT, batteryPct);
//                startActivity(sos);
//            }));
//            setupBellBadge();
//            loadUserData();
//        } else {
//            binding.ivBell.setVisibility(View.GONE);
//            binding.tvBellBadge.setVisibility(View.GONE);
//            binding.tvWelcome.setText("Explore Equipment Providers");
//        }
//
//        setupToolbar();
//        setupDrawer();
//        setupBottomNav();
//        setupRecyclerView();
//        setupObservers();
//        requestLocationThenLoadProviders();
//        showHomeContent();
//
//        CartManager.getInstance().addChangeListener(this);
//        onCartChanged(CartManager.getInstance().getItemCount());
//    }
//
//    @Override
//    protected void onResume() {
//        super.onResume();
//        onCartChanged(CartManager.getInstance().getItemCount());
//        if (!isGuest && sosManager != null) {
//            sosManager.register();
//            checkPendingPowerCutAlert();
//        }
//
//        if (!isGuest) {
//            powerCutReceiver = new PowerCutReceiver();
//            IntentFilter filter = new IntentFilter();
//            filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
//            filter.addAction(Intent.ACTION_POWER_CONNECTED);
//            registerReceiver(powerCutReceiver, filter);
//        }
//    }
//
//    @Override
//    protected void onPause() {
//        super.onPause();
//        if (!isGuest && sosManager != null) sosManager.unregister();
//        if (!isGuest && powerCutReceiver != null) {
//            unregisterReceiver(powerCutReceiver);
//            powerCutReceiver = null;
//        }
//    }
//
//    @Override
//    protected void onDestroy() {
//        super.onDestroy();
//        CartManager.getInstance().removeChangeListener(this);
//        if (bellBadgeListener != null) bellBadgeListener.remove();
//    }
//
//
//    private void checkPendingPowerCutAlert() {
//        SharedPreferences prefs = getSharedPreferences(
//                PowerCutReceiver.PREFS_POWER, Context.MODE_PRIVATE);
//        if (!prefs.getBoolean(PowerCutReceiver.KEY_PENDING, false)) return;
//
//        int batteryPct = prefs.getInt(PowerCutReceiver.KEY_BATTERY, -1);
//        prefs.edit().putBoolean(PowerCutReceiver.KEY_PENDING, false).apply();
//
//        String batteryText = (batteryPct >= 0) ? " Battery at " + batteryPct + "%." : "";
//        String message = "Power disruption detected." + batteryText + "\n\nFind nearby equipment providers?";
//
//        new AlertDialog.Builder(this)
//                .setTitle("⚡ Power Alert")
//                .setMessage(message)
//                .setPositiveButton("Find Providers", (d, w) ->
//                        startActivity(new Intent(this, ProvidersMapActivity.class)))
//                .setNegativeButton("Dismiss", null)
//                .show();
//    }
//
//
//    private void setupBellBadge() {
//        binding.ivBell.setOnClickListener(v ->
//                startActivity(new Intent(this, NotificationsActivity.class)));
//
//        bellBadgeListener = FirebaseFirestore.getInstance()
//                .collection("users").document(currentUid)
//                .collection("notifications")
//                .whereEqualTo("read", false)
//                .addSnapshotListener((snapshot, e) -> {
//                    if (snapshot == null) return;
//                    int unread = snapshot.size();
//                    runOnUiThread(() -> {
//                        if (unread > 0) {
//                            binding.tvBellBadge.setVisibility(View.VISIBLE);
//                            binding.tvBellBadge.setText(unread > 99 ? "99+" : String.valueOf(unread));
//                        } else {
//                            binding.tvBellBadge.setVisibility(View.GONE);
//                        }
//                    });
//                });
//    }
//
//
//    private void requestLocationThenLoadProviders() {
//        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
//                == PackageManager.PERMISSION_GRANTED) {
//            fetchUserLocation();
//        } else {
//            locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
//        }
//        binding.progressBar.setVisibility(View.VISIBLE);
//        providerViewModel.loadApprovedProviders();
//    }
//
//    private void fetchUserLocation() {
//        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
//                != PackageManager.PERMISSION_GRANTED) return;
//        fusedClient.getLastLocation().addOnSuccessListener(location -> {
//            userLocation = location;
//            if (providerViewModel.approvedProviders.getValue() != null
//                    && providerViewModel.approvedProviders.getValue().data != null) {
//                filterAndShowProviders(providerViewModel.approvedProviders.getValue().data);
//            }
//        });
//    }
//
//    private void filterAndShowProviders(List<Provider> all) {
//        if (all == null) {
//            providerAdapter.submitList(null);
//            binding.tvNoProviders.setVisibility(View.VISIBLE);
//            return;
//        }
//        if (userLocation == null) {
//            providerAdapter.submitList(all);
//            binding.tvProvidersLabel.setText("All Providers (" + all.size() + ")");
//            binding.tvNoProviders.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
//            return;
//        }
//
//        List<Provider> sorted = new ArrayList<>(all);
//        sorted.sort((a, b) -> Float.compare(getDistanceKm(a), getDistanceKm(b)));
//
//        long nearbyCount = 0;
//        for (Provider p : sorted) {
//            if (getDistanceKm(p) <= NEARBY_RADIUS_KM) nearbyCount++;
//        }
//
//        providerAdapter.submitList(sorted);
//        if (nearbyCount > 0) {
//            binding.tvProvidersLabel.setText("All Providers (" + nearbyCount + " nearby)");
//        } else {
//            binding.tvProvidersLabel.setText("All Providers (" + sorted.size() + ")");
//        }
//        binding.tvNoProviders.setVisibility(sorted.isEmpty() ? View.VISIBLE : View.GONE);
//    }
//
//    private float getDistanceKm(Provider p) {
//        if (userLocation == null || (p.getLatitude() == 0.0 && p.getLongitude() == 0.0)) {
//            return Float.MAX_VALUE;
//        }
//        float[] result = new float[1];
//        Location.distanceBetween(
//                userLocation.getLatitude(), userLocation.getLongitude(),
//                p.getLatitude(), p.getLongitude(), result);
//        return result[0] / 1000f;
//    }
//
//
//    @Override
//    public void onCartChanged(int itemCount) {
//        updateBottomNavCartBadge(itemCount);
//        updateDrawerCartBadge(itemCount);
//    }
//
//
//    private void setupToolbar() {
//        setSupportActionBar(binding.toolbar);
//        if (getSupportActionBar() != null) {
//            getSupportActionBar().setTitle("PowerLink");
//        }
//    }
//
//    private void setupDrawer() {
//        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
//                this, binding.drawerLayout, binding.toolbar,
//                R.string.app_name, R.string.app_name);
//        binding.drawerLayout.addDrawerListener(toggle);
//        toggle.syncState();
//        binding.navView.setNavigationItemSelectedListener(this);
//
//        MenuItem cartItem = binding.navView.getMenu().findItem(R.id.drawer_cart);
//        if (cartItem != null && cartItem.getActionView() != null) {
//            tvDrawerCartBadge = cartItem.getActionView().findViewById(R.id.tv_cart_badge);
//        }
//
//        if (isGuest) {
//            configureDrawerForGuest();
//        }
//    }
//
//    private void configureDrawerForGuest() {
//        // Header text
//        View headerView = binding.navView.getHeaderView(0);
//        TextView tvName = headerView.findViewById(R.id.tv_drawer_name);
//        TextView tvEmail = headerView.findViewById(R.id.tv_drawer_email);
//        if (tvName != null) tvName.setText("Guest");
//        if (tvEmail != null) tvEmail.setText("Tap below to sign in");
//
//        // Swap menu items: hide Logout, show Login/Register
//        MenuItem logout = binding.navView.getMenu().findItem(R.id.drawer_logout);
//        MenuItem login = binding.navView.getMenu().findItem(R.id.drawer_login);
//        if (logout != null) logout.setVisible(false);
//        if (login != null) login.setVisible(true);
//    }
//
//
//    private void setupBottomNav() {
//        binding.bottomNav.setOnItemSelectedListener(item -> {
//            if (suppressBottomNav) return true;
//            int id = item.getItemId();
//            if (id == R.id.nav_home) {
//                showHomeContent();
//                return true;
//            }
//            if (id == R.id.nav_bookings) {
//                if (isGuest) {
//                    showLoginRequiredDialog("view bookings");
//                    return true;
//                }
//                showBookings();
//                return true;
//            }
//            if (id == R.id.nav_map) {
//                openProvidersMap();
//                return true;
//            }
//            if (id == R.id.nav_cart) {
//                openCart();
//                return true;
//            }
//            if (id == R.id.nav_profile) {
//                if (isGuest) {
//                    showLoginRequiredDialog("view your profile");
//                    return true;
//                }
//                showProfile();
//                return true;
//            }
//            return false;
//        });
//    }
//
//
//    private void setupRecyclerView() {
//        providerAdapter = new ProviderAdapter(provider -> {
//            Intent intent = new Intent(this, ProviderDetailActivity.class);
//            intent.putExtra("provider_id", provider.getUid());
//            startActivity(intent);
//        });
//        binding.rvProviders.setLayoutManager(new LinearLayoutManager(this));
//        binding.rvProviders.setAdapter(providerAdapter);
//    }
//
//    private void setupObservers() {
//        if (!isGuest) {
//            authViewModel.userData.observe(this, resource -> {
//                if (resource.isSuccess() && resource.data != null) {
//                    binding.tvWelcome.setText("Welcome, " + resource.data.getName() + "!");
//                    updateDrawerHeader(
//                            resource.data.getName(),
//                            resource.data.getEmail(),
//                            resource.data.getProfileImageUrl());
//                }
//            });
//        }
//        providerViewModel.approvedProviders.observe(this, resource -> {
//            binding.progressBar.setVisibility(View.GONE);
//            if (resource.isSuccess() && resource.data != null) {
//                filterAndShowProviders(resource.data);
//            }
//        });
//    }
//
//    private void loadUserData() {
//        authViewModel.fetchUserData(authViewModel.getCurrentUser().getUid());
//    }
//
//
//    private void updateDrawerHeader(String name, String email, String photoUrl) {
//        View headerView = binding.navView.getHeaderView(0);
//        ((TextView) headerView.findViewById(R.id.tv_drawer_name)).setText(name);
//        ((TextView) headerView.findViewById(R.id.tv_drawer_email)).setText(email);
//        CircleImageView ivProfile = headerView.findViewById(R.id.iv_drawer_profile);
//        if (photoUrl != null && !photoUrl.isEmpty()) {
//            Glide.with(this).load(photoUrl)
//                    .placeholder(R.drawable.ic_account_circle).into(ivProfile);
//        }
//    }
//
//    private void updateDrawerCartBadge(int count) {
//        if (tvDrawerCartBadge == null) return;
//        tvDrawerCartBadge.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
//        if (count > 0) tvDrawerCartBadge.setText(count > 99 ? "99+" : String.valueOf(count));
//    }
//
//    private void updateBottomNavCartBadge(int count) {
//        if (count > 0) {
//            BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.nav_cart);
//            badge.setVisible(true);
//            badge.setNumber(count);
//        } else {
//            binding.bottomNav.removeBadge(R.id.nav_cart);
//        }
//    }
//
//    private void deselectDrawerItems() {
//        for (int i = 0; i < binding.navView.getMenu().size(); i++) {
//            binding.navView.getMenu().getItem(i).setChecked(false);
//        }
//    }
//
//
//    public void showLoginRequiredDialog(String action) {
//        new AlertDialog.Builder(this)
//                .setTitle("Login Required")
//                .setMessage("Please log in or create an account to " + action + ".")
//                .setPositiveButton("Login", (d, w) ->
//                        startActivity(new Intent(this, LoginActivity.class)))
//                .setNegativeButton("Register", (d, w) ->
//                        startActivity(new Intent(this, RegisterActivity.class)))
//                .setNeutralButton("Cancel", null)
//                .show();
//    }
//
//
//    private void showHomeContent() {
//        if (getSupportActionBar() != null) getSupportActionBar().setTitle("PowerLink");
//        binding.cardWelcome.setVisibility(View.VISIBLE);
//        binding.tvProvidersLabel.setVisibility(View.VISIBLE);
//        binding.rvProviders.setVisibility(View.VISIBLE);
//        binding.fragmentContainer.setVisibility(View.GONE);
//    }
//
//    private void showBookings() {
//        if (getSupportActionBar() != null) getSupportActionBar().setTitle("My Bookings");
//        hideHomeViews();
//        if (bookingsFragment == null) bookingsFragment = new UserBookingsFragment();
//        showFragment(bookingsFragment, "bookings");
//    }
//
//    private void showProfile() {
//        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Profile");
//        hideHomeViews();
//        if (profileFragment == null) profileFragment = new UserProfileFragment();
//        showFragment(profileFragment, "profile");
//    }
//
//    private void openProvidersMap() {
//        startActivity(new Intent(this, ProvidersMapActivity.class));
//        suppressBottomNav = true;
//        binding.bottomNav.setSelectedItemId(R.id.nav_home);
//        suppressBottomNav = false;
//        showHomeContent();
//    }
//
//    private void openCart() {
//        startActivity(new Intent(this, CartActivity.class));
//        suppressBottomNav = true;
//        binding.bottomNav.setSelectedItemId(R.id.nav_home);
//        suppressBottomNav = false;
//        showHomeContent();
//    }
//
//    private void openSettings() {
//        if (isGuest) {
//            showLoginRequiredDialog("access settings");
//            return;
//        }
//        settingsLauncher.launch(new Intent(this, SettingsActivity.class));
//    }
//
//    private void hideHomeViews() {
//        binding.cardWelcome.setVisibility(View.GONE);
//        binding.tvProvidersLabel.setVisibility(View.GONE);
//        binding.rvProviders.setVisibility(View.GONE);
//        binding.fragmentContainer.setVisibility(View.VISIBLE);
//    }
//
//    private void showFragment(Fragment target, String tag) {
//        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
//        for (Fragment f : getSupportFragmentManager().getFragments()) ft.hide(f);
//        if (!target.isAdded()) ft.add(R.id.fragment_container, target, tag);
//        else ft.show(target);
//        ft.commit();
//    }
//
//
//    @Override
//    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
//        int id = item.getItemId();
//        suppressBottomNav = true;
//
//        if (id == R.id.drawer_home) {
//            showHomeContent();
//            binding.bottomNav.setSelectedItemId(R.id.nav_home);
//
//        } else if (id == R.id.drawer_bookings) {
//            if (isGuest) showLoginRequiredDialog("view bookings");
//            else {
//                showBookings();
//                binding.bottomNav.setSelectedItemId(R.id.nav_bookings);
//            }
//
//        } else if (id == R.id.drawer_cart) {
//            openCart();
//
//        } else if (id == R.id.drawer_map) {
//            openProvidersMap();
//
//        } else if (id == R.id.drawer_profile) {
//            if (isGuest) showLoginRequiredDialog("view your profile");
//            else {
//                showProfile();
//                binding.bottomNav.setSelectedItemId(R.id.nav_profile);
//            }
//
//        } else if (id == R.id.drawer_settings) {
//            openSettings();
//
//        } else if (id == R.id.drawer_logout) {
//            logout();
//
//        } else if (id == R.id.drawer_login) {
//            startActivity(new Intent(this, LoginActivity.class));
//
//        } else if (id == R.id.drawer_help) {
//            startActivity(new Intent(this, HelpActivity.class));
//        }
//
//        suppressBottomNav = false;
//        binding.drawerLayout.closeDrawer(GravityCompat.START);
//        return true;
//    }
//
//    private void logout() {
//        FirebaseAuth.getInstance().signOut();
//        startActivity(new Intent(this, LoginActivity.class));
//        finish();
//    }
//
//    @Override
//    public void onBackPressed() {
//        if (binding.drawerLayout.isDrawerOpen(GravityCompat.START))
//            binding.drawerLayout.closeDrawer(GravityCompat.START);
//        else
//            super.onBackPressed();
//    }
//}

package lk.ramla.powerlink.ui.user;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AlertDialog;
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
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.navigation.NavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

import de.hdodenhof.circleimageview.CircleImageView;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.ProviderAdapter;
import lk.ramla.powerlink.databinding.ActivityUserDashboardBinding;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.receiver.PowerCutReceiver;
import lk.ramla.powerlink.service.SosManager;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.ui.auth.RegisterActivity;
import lk.ramla.powerlink.ui.help.HelpActivity;
import lk.ramla.powerlink.ui.map.ProvidersMapActivity;
import lk.ramla.powerlink.ui.settings.SettingsActivity;
import lk.ramla.powerlink.ui.sos.SosActivity;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;


public class UserDashboardActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener,
        CartManager.CartChangeListener {

    private static final float NEARBY_RADIUS_KM = 50f;

    private ActivityUserDashboardBinding binding;
    private AuthViewModel authViewModel;
    private ProviderViewModel providerViewModel;
    private ProviderAdapter providerAdapter;

    private UserBookingsFragment bookingsFragment;
    private UserProfileFragment profileFragment;

    private boolean suppressBottomNav = false;
    private boolean isGuest = false;

    private TextView tvDrawerCartBadge;

    private Location userLocation = null;
    private FusedLocationProviderClient fusedClient;

    private SosManager sosManager;
    private PowerCutReceiver powerCutReceiver;
    private ListenerRegistration bellBadgeListener;
    private String currentUid;

    private final ActivityResultLauncher<String> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) fetchUserLocation();
            });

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
        binding = ActivityUserDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav, (v, insets) -> {
            int bottomInset = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bottomInset);
            return insets;
        });

        fusedClient = LocationServices.getFusedLocationProviderClient(this);
        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);

        isGuest = (authViewModel.getCurrentUser() == null);

        if (!isGuest) {
            currentUid = authViewModel.getCurrentUser().getUid();
            sosManager = new SosManager(this, batteryPct -> runOnUiThread(() -> {
                Intent sos = new Intent(this, SosActivity.class);
                sos.putExtra(SosActivity.EXTRA_BATTERY_PCT, batteryPct);
                startActivity(sos);
            }));
            setupBellBadge();
            loadUserData();
            CartManager.getInstance().loadFromFirestore(null);
        } else {
            binding.ivBell.setVisibility(View.GONE);
            binding.tvBellBadge.setVisibility(View.GONE);
            binding.tvWelcome.setText("Explore Equipment Providers");
        }

        setupToolbar();
        setupDrawer();
        setupBottomNav();
        setupRecyclerView();
        setupObservers();
        requestLocationThenLoadProviders();
        showHomeContent();

        CartManager.getInstance().addChangeListener(this);
        onCartChanged(CartManager.getInstance().getItemCount());
    }

    @Override
    protected void onResume() {
        super.onResume();
        onCartChanged(CartManager.getInstance().getItemCount());
        if (!isGuest && sosManager != null) {
            sosManager.register();
            checkPendingPowerCutAlert();
        }

        if (!isGuest) {
            powerCutReceiver = new PowerCutReceiver();
            IntentFilter filter = new IntentFilter();
            filter.addAction(Intent.ACTION_POWER_DISCONNECTED);
            filter.addAction(Intent.ACTION_POWER_CONNECTED);
            registerReceiver(powerCutReceiver, filter);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!isGuest && sosManager != null) sosManager.unregister();
        if (!isGuest && powerCutReceiver != null) {
            unregisterReceiver(powerCutReceiver);
            powerCutReceiver = null;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CartManager.getInstance().removeChangeListener(this);
        if (bellBadgeListener != null) bellBadgeListener.remove();
    }


    private void checkPendingPowerCutAlert() {
        SharedPreferences prefs = getSharedPreferences(
                PowerCutReceiver.PREFS_POWER, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(PowerCutReceiver.KEY_PENDING, false)) return;

        int batteryPct = prefs.getInt(PowerCutReceiver.KEY_BATTERY, -1);
        prefs.edit().putBoolean(PowerCutReceiver.KEY_PENDING, false).apply();

        String batteryText = (batteryPct >= 0) ? " Battery at " + batteryPct + "%." : "";
        String message = "Power disruption detected." + batteryText + "\n\nFind nearby equipment providers?";

        new AlertDialog.Builder(this)
                .setTitle("⚡ Power Alert")
                .setMessage(message)
                .setPositiveButton("Find Providers", (d, w) ->
                        startActivity(new Intent(this, ProvidersMapActivity.class)))
                .setNegativeButton("Dismiss", null)
                .show();
    }


    private void setupBellBadge() {
        binding.ivBell.setOnClickListener(v ->
                startActivity(new Intent(this, NotificationsActivity.class)));

        bellBadgeListener = FirebaseFirestore.getInstance()
                .collection("users").document(currentUid)
                .collection("notifications")
                .whereEqualTo("read", false)
                .addSnapshotListener((snapshot, e) -> {
                    if (snapshot == null) return;
                    int unread = snapshot.size();
                    runOnUiThread(() -> {
                        if (unread > 0) {
                            binding.tvBellBadge.setVisibility(View.VISIBLE);
                            binding.tvBellBadge.setText(unread > 99 ? "99+" : String.valueOf(unread));
                        } else {
                            binding.tvBellBadge.setVisibility(View.GONE);
                        }
                    });
                });
    }


    private void requestLocationThenLoadProviders() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fetchUserLocation();
        } else {
            locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        binding.progressBar.setVisibility(View.VISIBLE);
        providerViewModel.loadApprovedProviders();
    }

    private void fetchUserLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;
        fusedClient.getLastLocation().addOnSuccessListener(location -> {
            userLocation = location;
            if (providerViewModel.approvedProviders.getValue() != null
                    && providerViewModel.approvedProviders.getValue().data != null) {
                filterAndShowProviders(providerViewModel.approvedProviders.getValue().data);
            }
        });
    }

    private void filterAndShowProviders(List<Provider> all) {
        if (all == null) {
            providerAdapter.submitList(null);
            binding.tvNoProviders.setVisibility(View.VISIBLE);
            return;
        }
        if (userLocation == null) {
            providerAdapter.submitList(all);
            binding.tvProvidersLabel.setText("All Providers (" + all.size() + ")");
            binding.tvNoProviders.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
            return;
        }

        List<Provider> sorted = new ArrayList<>(all);
        sorted.sort((a, b) -> Float.compare(getDistanceKm(a), getDistanceKm(b)));

        long nearbyCount = 0;
        for (Provider p : sorted) {
            if (getDistanceKm(p) <= NEARBY_RADIUS_KM) nearbyCount++;
        }

        providerAdapter.submitList(sorted);
        if (nearbyCount > 0) {
            binding.tvProvidersLabel.setText("All Providers (" + nearbyCount + " nearby)");
        } else {
            binding.tvProvidersLabel.setText("All Providers (" + sorted.size() + ")");
        }
        binding.tvNoProviders.setVisibility(sorted.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private float getDistanceKm(Provider p) {
        if (userLocation == null || (p.getLatitude() == 0.0 && p.getLongitude() == 0.0)) {
            return Float.MAX_VALUE;
        }
        float[] result = new float[1];
        Location.distanceBetween(
                userLocation.getLatitude(), userLocation.getLongitude(),
                p.getLatitude(), p.getLongitude(), result);
        return result[0] / 1000f;
    }


    @Override
    public void onCartChanged(int itemCount) {
        updateBottomNavCartBadge(itemCount);
        updateDrawerCartBadge(itemCount);
    }


    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("PowerLink");
        }
    }

    private void setupDrawer() {
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, binding.drawerLayout, binding.toolbar,
                R.string.app_name, R.string.app_name);
        binding.drawerLayout.addDrawerListener(toggle);
        toggle.syncState();
        binding.navView.setNavigationItemSelectedListener(this);

        MenuItem cartItem = binding.navView.getMenu().findItem(R.id.drawer_cart);
        if (cartItem != null && cartItem.getActionView() != null) {
            tvDrawerCartBadge = cartItem.getActionView().findViewById(R.id.tv_cart_badge);
        }

        if (isGuest) {
            configureDrawerForGuest();
        }
    }

    private void configureDrawerForGuest() {
        View headerView = binding.navView.getHeaderView(0);
        TextView tvName = headerView.findViewById(R.id.tv_drawer_name);
        TextView tvEmail = headerView.findViewById(R.id.tv_drawer_email);
        if (tvName != null) tvName.setText("Guest");
        if (tvEmail != null) tvEmail.setText("Tap below to sign in");

        MenuItem logout = binding.navView.getMenu().findItem(R.id.drawer_logout);
        MenuItem login = binding.navView.getMenu().findItem(R.id.drawer_login);
        if (logout != null) logout.setVisible(false);
        if (login != null) login.setVisible(true);
    }


    private void setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener(item -> {
            if (suppressBottomNav) return true;
            int id = item.getItemId();
            if (id == R.id.nav_home) {
                showHomeContent();
                return true;
            }
            if (id == R.id.nav_bookings) {
                if (isGuest) {
                    showLoginRequiredDialog("view bookings");
                    return true;
                }
                showBookings();
                return true;
            }
            if (id == R.id.nav_map) {
                openProvidersMap();
                return true;
            }
            if (id == R.id.nav_cart) {
                openCart();
                return true;
            }
            if (id == R.id.nav_profile) {
                if (isGuest) {
                    showLoginRequiredDialog("view your profile");
                    return true;
                }
                showProfile();
                return true;
            }
            return false;
        });
    }


    private void setupRecyclerView() {
        providerAdapter = new ProviderAdapter(provider -> {
            Intent intent = new Intent(this, ProviderDetailActivity.class);
            intent.putExtra("provider_id", provider.getUid());
            startActivity(intent);
        });
        binding.rvProviders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvProviders.setAdapter(providerAdapter);
    }

    private void setupObservers() {
        if (!isGuest) {
            authViewModel.userData.observe(this, resource -> {
                if (resource.isSuccess() && resource.data != null) {
                    binding.tvWelcome.setText("Welcome, " + resource.data.getName() + "!");
                    updateDrawerHeader(
                            resource.data.getName(),
                            resource.data.getEmail(),
                            resource.data.getProfileImageUrl());
                }
            });
        }
        providerViewModel.approvedProviders.observe(this, resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess() && resource.data != null) {
                filterAndShowProviders(resource.data);
            }
        });
    }

    private void loadUserData() {
        authViewModel.fetchUserData(authViewModel.getCurrentUser().getUid());
    }


    private void updateDrawerHeader(String name, String email, String photoUrl) {
        View headerView = binding.navView.getHeaderView(0);
        ((TextView) headerView.findViewById(R.id.tv_drawer_name)).setText(name);
        ((TextView) headerView.findViewById(R.id.tv_drawer_email)).setText(email);
        CircleImageView ivProfile = headerView.findViewById(R.id.iv_drawer_profile);
        if (photoUrl != null && !photoUrl.isEmpty()) {
            Glide.with(this).load(photoUrl)
                    .placeholder(R.drawable.ic_account_circle).into(ivProfile);
        }
    }

    private void updateDrawerCartBadge(int count) {
        if (tvDrawerCartBadge == null) return;
        tvDrawerCartBadge.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        if (count > 0) tvDrawerCartBadge.setText(count > 99 ? "99+" : String.valueOf(count));
    }

    private void updateBottomNavCartBadge(int count) {
        if (count > 0) {
            BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.nav_cart);
            badge.setVisible(true);
            badge.setNumber(count);
        } else {
            binding.bottomNav.removeBadge(R.id.nav_cart);
        }
    }

    private void deselectDrawerItems() {
        for (int i = 0; i < binding.navView.getMenu().size(); i++) {
            binding.navView.getMenu().getItem(i).setChecked(false);
        }
    }


    public void showLoginRequiredDialog(String action) {
        new AlertDialog.Builder(this)
                .setTitle("Login Required")
                .setMessage("Please log in or create an account to " + action + ".")
                .setPositiveButton("Login", (d, w) ->
                        startActivity(new Intent(this, LoginActivity.class)))
                .setNegativeButton("Register", (d, w) ->
                        startActivity(new Intent(this, RegisterActivity.class)))
                .setNeutralButton("Cancel", null)
                .show();
    }


    private void showHomeContent() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("PowerLink");
        binding.cardWelcome.setVisibility(View.VISIBLE);
        binding.tvProvidersLabel.setVisibility(View.VISIBLE);
        binding.rvProviders.setVisibility(View.VISIBLE);
        binding.fragmentContainer.setVisibility(View.GONE);
    }

    private void showBookings() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("My Bookings");
        hideHomeViews();
        if (bookingsFragment == null) bookingsFragment = new UserBookingsFragment();
        showFragment(bookingsFragment, "bookings");
    }

    private void showProfile() {
        if (getSupportActionBar() != null) getSupportActionBar().setTitle("Profile");
        hideHomeViews();
        if (profileFragment == null) profileFragment = new UserProfileFragment();
        showFragment(profileFragment, "profile");
    }

    private void openProvidersMap() {
        startActivity(new Intent(this, ProvidersMapActivity.class));
        suppressBottomNav = true;
        binding.bottomNav.setSelectedItemId(R.id.nav_home);
        suppressBottomNav = false;
        showHomeContent();
    }

    private void openCart() {
        startActivity(new Intent(this, CartActivity.class));
        suppressBottomNav = true;
        binding.bottomNav.setSelectedItemId(R.id.nav_home);
        suppressBottomNav = false;
        showHomeContent();
    }

    private void openSettings() {
        if (isGuest) {
            showLoginRequiredDialog("access settings");
            return;
        }
        settingsLauncher.launch(new Intent(this, SettingsActivity.class));
    }

    private void hideHomeViews() {
        binding.cardWelcome.setVisibility(View.GONE);
        binding.tvProvidersLabel.setVisibility(View.GONE);
        binding.rvProviders.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.VISIBLE);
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
            showHomeContent();
            binding.bottomNav.setSelectedItemId(R.id.nav_home);

        } else if (id == R.id.drawer_bookings) {
            if (isGuest) showLoginRequiredDialog("view bookings");
            else {
                showBookings();
                binding.bottomNav.setSelectedItemId(R.id.nav_bookings);
            }

        } else if (id == R.id.drawer_cart) {
            openCart();

        } else if (id == R.id.drawer_all_equipment) {
            startActivity(new Intent(this, AllEquipmentActivity.class));

        } else if (id == R.id.drawer_map) {
            openProvidersMap();

        } else if (id == R.id.drawer_profile) {
            if (isGuest) showLoginRequiredDialog("view your profile");
            else {
                showProfile();
                binding.bottomNav.setSelectedItemId(R.id.nav_profile);
            }

        } else if (id == R.id.drawer_settings) {
            openSettings();

        } else if (id == R.id.drawer_logout) {
            logout();

        } else if (id == R.id.drawer_login) {
            startActivity(new Intent(this, LoginActivity.class));

        } else if (id == R.id.drawer_help) {
            startActivity(new Intent(this, HelpActivity.class));
        }

        suppressBottomNav = false;
        binding.drawerLayout.closeDrawer(GravityCompat.START);
        return true;
    }

    private void logout() {
        FirebaseAuth.getInstance().signOut();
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
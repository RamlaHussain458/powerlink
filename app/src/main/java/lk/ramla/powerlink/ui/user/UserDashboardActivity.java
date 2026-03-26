package lk.ramla.powerlink.ui.user;

import android.content.Intent;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.ActionBarDrawerToggle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.GravityCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.navigation.NavigationView;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.ProviderAdapter;
import lk.ramla.powerlink.databinding.ActivityUserDashboardBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.utils.CartManager;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

import de.hdodenhof.circleimageview.CircleImageView;

public class UserDashboardActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener,
        CartManager.CartChangeListener {

    private ActivityUserDashboardBinding binding;
    private AuthViewModel authViewModel;
    private ProviderViewModel providerViewModel;
    private ProviderAdapter providerAdapter;

    private UserBookingsFragment bookingsFragment;
    private UserProfileFragment  profileFragment;
    private boolean suppressBottomNav = false;

    // Drawer cart badge TextView (set in updateDrawerCartBadge)
    private TextView tvDrawerCartBadge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUserDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Handle edge-to-edge insets (required for targetSdk 35+)
        ViewCompat.setOnApplyWindowInsetsListener(binding.bottomNav, (v, insets) -> {
            int bottomInset = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), bottomInset);
            return insets;
        });

        authViewModel    = new ViewModelProvider(this).get(AuthViewModel.class);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);

        if (authViewModel.getCurrentUser() == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setupToolbar();
        setupDrawer();
        setupBottomNav();
        setupRecyclerView();
        setupObservers();
        loadUserData();
        loadProviders();
        showHomeContent();

        // Register as a CartManager listener so badge updates automatically
        CartManager.getInstance().addChangeListener(this);
        // Sync badge with current cart state (e.g. after returning from CartActivity)
        onCartChanged(CartManager.getInstance().getItemCount());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        CartManager.getInstance().removeChangeListener(this);
    }

    // =========================================================================
    // CartChangeListener
    // =========================================================================

    @Override
    public void onCartChanged(int itemCount) {
        updateBottomNavCartBadge(itemCount);
        updateDrawerCartBadge(itemCount);
    }

    // =========================================================================
    // Setup helpers
    // =========================================================================

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
    }

    private void setupDrawer() {
        ActionBarDrawerToggle toggle = new ActionBarDrawerToggle(
                this, binding.drawerLayout, binding.toolbar,
                R.string.app_name, R.string.app_name);
        binding.drawerLayout.addDrawerListener(toggle);
        toggle.syncState();
        binding.navView.setNavigationItemSelectedListener(this);

        // Grab the cart badge TextView from the drawer cart menu item's action view
        // (defined in drawer_menu.xml as app:actionLayout="@layout/menu_cart_badge")
        MenuItem cartItem = binding.navView.getMenu().findItem(R.id.drawer_cart);
        if (cartItem != null && cartItem.getActionView() != null) {
            tvDrawerCartBadge = cartItem.getActionView().findViewById(R.id.tv_cart_badge);
        }
    }

    private void setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener(item -> {
            if (suppressBottomNav) return true;
            int id = item.getItemId();
            if (id == R.id.nav_home)     { showHomeContent(); return true; }
            if (id == R.id.nav_bookings) { showBookings();    return true; }
            if (id == R.id.nav_cart)     { openCart();        return true; }
            if (id == R.id.nav_profile)  { showProfile();     return true; }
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
        authViewModel.userData.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.tvWelcome.setText("Welcome, " + resource.data.getName() + "!");
                updateDrawerHeader(resource.data.getName(), resource.data.getEmail(),
                        resource.data.getProfileImageUrl());
            }
        });

        providerViewModel.approvedProviders.observe(this, resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess() && resource.data != null) {
                providerAdapter.submitList(resource.data);
                binding.tvNoProviders.setVisibility(resource.data.isEmpty() ? View.VISIBLE : View.GONE);
            }
        });
    }

    // =========================================================================
    // Data loading
    // =========================================================================

    private void loadUserData() {
        authViewModel.fetchUserData(authViewModel.getCurrentUser().getUid());
    }

    private void loadProviders() {
        binding.progressBar.setVisibility(View.VISIBLE);
        providerViewModel.loadApprovedProviders();
    }

    // =========================================================================
    // Drawer helpers
    // =========================================================================

    private void updateDrawerHeader(String name, String email, String photoUrl) {
        View headerView = binding.navView.getHeaderView(0);
        ((TextView) headerView.findViewById(R.id.tv_drawer_name)).setText(name);
        ((TextView) headerView.findViewById(R.id.tv_drawer_email)).setText(email);
        CircleImageView ivProfile = headerView.findViewById(R.id.iv_drawer_profile);
        if (photoUrl != null && !photoUrl.isEmpty()) {
            Glide.with(this).load(photoUrl).placeholder(R.drawable.ic_account_circle).into(ivProfile);
        }
    }

    /**
     * Show / hide the badge on the drawer's Cart menu item.
     * The badge is a small TextView in an action-view layout.
     */
    private void updateDrawerCartBadge(int count) {
        if (tvDrawerCartBadge == null) return;
        if (count > 0) {
            tvDrawerCartBadge.setVisibility(View.VISIBLE);
            tvDrawerCartBadge.setText(count > 99 ? "99+" : String.valueOf(count));
        } else {
            tvDrawerCartBadge.setVisibility(View.GONE);
        }
    }

    // =========================================================================
    // Bottom-nav badge helpers
    // =========================================================================

    /**
     * Uses Material 3 BadgeDrawable on the bottom-nav Cart tab.
     */
    private void updateBottomNavCartBadge(int count) {
        if (count > 0) {
            BadgeDrawable badge = binding.bottomNav.getOrCreateBadge(R.id.nav_cart);
            badge.setVisible(true);
            badge.setNumber(count);
        } else {
            binding.bottomNav.removeBadge(R.id.nav_cart);
        }
    }

    // =========================================================================
    // Navigation helpers
    // =========================================================================

    private void showHomeContent() {
        binding.cardWelcome.setVisibility(View.VISIBLE);
        binding.tvProvidersLabel.setVisibility(View.VISIBLE);
        binding.rvProviders.setVisibility(View.VISIBLE);
        binding.fragmentContainer.setVisibility(View.GONE);
    }

    private void showBookings() {
        hideHomeViews();
        if (bookingsFragment == null) bookingsFragment = new UserBookingsFragment();
        showFragment(bookingsFragment, "bookings");
    }

    private void showProfile() {
        hideHomeViews();
        if (profileFragment == null) profileFragment = new UserProfileFragment();
        showFragment(profileFragment, "profile");
    }

    private void openCart() {
        // Open CartActivity — when user returns, onResume will re-sync the badge
        startActivity(new Intent(this, CartActivity.class));
        // Reset bottom-nav back to Home so the cart tab doesn't stay "selected"
        suppressBottomNav = true;
        binding.bottomNav.setSelectedItemId(R.id.nav_home);
        suppressBottomNav = false;
        showHomeContent();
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
        else                   ft.show(target);
        ft.commit();
    }

    // =========================================================================
    // onResume — re-sync badge after returning from CartActivity
    // =========================================================================

    @Override
    protected void onResume() {
        super.onResume();
        onCartChanged(CartManager.getInstance().getItemCount());
    }

    // =========================================================================
    // NavigationView.OnNavigationItemSelectedListener
    // =========================================================================

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        suppressBottomNav = true;
        if (id == R.id.drawer_home) {
            showHomeContent();
            binding.bottomNav.setSelectedItemId(R.id.nav_home);
        } else if (id == R.id.drawer_bookings) {
            showBookings();
            binding.bottomNav.setSelectedItemId(R.id.nav_bookings);
        } else if (id == R.id.drawer_cart) {
            openCart();
        } else if (id == R.id.drawer_profile) {
            showProfile();
            binding.bottomNav.setSelectedItemId(R.id.nav_profile);
        } else if (id == R.id.drawer_logout) {
            logout();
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
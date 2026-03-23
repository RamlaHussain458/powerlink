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
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.google.android.material.navigation.NavigationView;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.adapter.ProviderAdapter;
import lk.ramla.powerlink.databinding.ActivityUserDashboardBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

import de.hdodenhof.circleimageview.CircleImageView;

public class UserDashboardActivity extends AppCompatActivity
        implements NavigationView.OnNavigationItemSelectedListener {

    private ActivityUserDashboardBinding binding;
    private AuthViewModel authViewModel;
    private ProviderViewModel providerViewModel;
    private ProviderAdapter providerAdapter;

    // Fix #2: retain fragment instances — never replace, only show/hide
    private UserBookingsFragment bookingsFragment;
    private UserProfileFragment profileFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUserDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);

        // Fix #6: null-guard getCurrentUser() before using it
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
    }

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
    }

    private void setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_home) { showHomeContent(); return true; }
            else if (id == R.id.nav_bookings) { showBookings(); return true; }
            else if (id == R.id.nav_profile) { showProfile(); return true; }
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

    private void loadUserData() {
        String uid = authViewModel.getCurrentUser().getUid();
        authViewModel.fetchUserData(uid);
    }

    private void loadProviders() {
        binding.progressBar.setVisibility(View.VISIBLE);
        providerViewModel.loadApprovedProviders();
    }

    private void updateDrawerHeader(String name, String email, String photoUrl) {
        View headerView = binding.navView.getHeaderView(0);
        ((TextView) headerView.findViewById(R.id.tv_drawer_name)).setText(name);
        ((TextView) headerView.findViewById(R.id.tv_drawer_email)).setText(email);
        CircleImageView ivProfile = headerView.findViewById(R.id.iv_drawer_profile);
        if (photoUrl != null && !photoUrl.isEmpty()) {
            Glide.with(this).load(photoUrl).placeholder(R.drawable.ic_account_circle).into(ivProfile);
        }
    }

    private void showHomeContent() {
        binding.rvProviders.setVisibility(View.VISIBLE);
        binding.fragmentContainer.setVisibility(View.GONE);
    }

    // Fix #2: show/hide retained fragment instances instead of replacing on every tap
    private void showBookings() {
        binding.rvProviders.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.VISIBLE);
        if (bookingsFragment == null) bookingsFragment = new UserBookingsFragment();
        showFragment(bookingsFragment, "bookings");
    }

    private void showProfile() {
        binding.rvProviders.setVisibility(View.GONE);
        binding.fragmentContainer.setVisibility(View.VISIBLE);
        if (profileFragment == null) profileFragment = new UserProfileFragment();
        showFragment(profileFragment, "profile");
    }

    /** Show the target fragment, hiding all others. Adds if not yet attached. */
    private void showFragment(Fragment target, String tag) {
        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        for (Fragment f : getSupportFragmentManager().getFragments()) {
            ft.hide(f);
        }
        if (!target.isAdded()) {
            ft.add(R.id.fragment_container, target, tag);
        } else {
            ft.show(target);
        }
        ft.commit();
    }

    @Override
    public boolean onNavigationItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.drawer_home) showHomeContent();
        else if (id == R.id.drawer_bookings) showBookings();
        else if (id == R.id.drawer_profile) showProfile();
        else if (id == R.id.drawer_logout) logout();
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
        else super.onBackPressed();
    }
}


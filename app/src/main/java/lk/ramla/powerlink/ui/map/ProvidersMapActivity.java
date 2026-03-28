package lk.ramla.powerlink.ui.map;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.material.bottomsheet.BottomSheetBehavior;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ActivityProvidersMapBinding;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.ui.user.ProviderDetailActivity;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

/**
 * ProvidersMapActivity
 * ────────────────────
 * Interactive Google Map showing all approved providers as real-time markers.
 *
 * Features:
 *   • Markers for every approved provider that has set a location.
 *   • Tap a marker → bottom sheet slides up showing provider name,
 *     business name, address, rating and a "View & Book" button.
 *   • "View & Book" launches ProviderDetailActivity.
 *   • Camera centres on Sri Lanka by default; zooms to provider cluster.
 *   • Live data from ProviderViewModel (same data source as the list view).
 *
 * Launch from UserDashboardActivity's "Map" bottom-nav or toolbar icon.
 */
public class ProvidersMapActivity extends AppCompatActivity implements OnMapReadyCallback {

    // ── Sri Lanka default ──────────────────────────────────────────────────
    private static final LatLng SRI_LANKA = new LatLng(7.8731, 80.7718);
    private static final float  ZOOM_COUNTRY = 7.5f;
    private static final float  ZOOM_PROVIDER = 14f;

    private ActivityProvidersMapBinding binding;
    private GoogleMap map;
    private ProviderViewModel providerViewModel;
    private BottomSheetBehavior<View> bottomSheetBehavior;

    /** marker tag → Provider — lets us retrieve the provider when a marker is tapped */
    private final Map<String, Provider> markerProviderMap = new HashMap<>();
    private Provider selectedProvider;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityProvidersMapBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Nearby Providers");
        }

        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);

        // Bottom sheet
        bottomSheetBehavior = BottomSheetBehavior.from(binding.bottomSheet);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);

        // "View & Book" button
        binding.btnViewProvider.setOnClickListener(v -> {
            if (selectedProvider != null) {
                Intent intent = new Intent(this, ProviderDetailActivity.class);
                intent.putExtra("provider_id", selectedProvider.getUid());
                startActivity(intent);
            }
        });

        // Map
        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.map_fragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);
    }

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(true);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setCompassEnabled(true);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(SRI_LANKA, ZOOM_COUNTRY));

        // Push zoom controls and compass above the system navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            // Extra 16dp buffer so the − button never clips the nav bar
            int padding = navBottom + (int)(16 * getResources().getDisplayMetrics().density);
            map.setPadding(0, 0, 0, padding);
            return insets;
        });

        map.setOnMarkerClickListener(marker -> {
            String providerId = (String) marker.getTag();
            if (providerId != null) {
                Provider p = markerProviderMap.get(providerId);
                if (p != null) showProviderBottomSheet(p);
            }
            return true;
        });

        // Collapse bottom sheet when map is tapped
        map.setOnMapClickListener(latLng ->
                bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN));

        // Observe provider list
        providerViewModel.approvedProviders.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                plotProviders(resource.data);
            }
        });
        providerViewModel.loadApprovedProviders();
    }

    // ── Map plotting ──────────────────────────────────────────────────────

    private void plotProviders(List<Provider> providers) {
        map.clear();
        markerProviderMap.clear();

        for (Provider p : providers) {
            if (!p.hasLocation()) continue;

            LatLng pos = new LatLng(p.getLatitude(), p.getLongitude());
            Marker marker = map.addMarker(new MarkerOptions()
                    .position(pos)
                    .title(p.getBusinessName() != null ? p.getBusinessName() : p.getName())
                    .snippet(p.getAddress() != null ? p.getAddress() : "")
                    .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));

            if (marker != null) {
                marker.setTag(p.getUid());
                markerProviderMap.put(p.getUid(), p);
            }
        }

        // Update counter
        int mapCount = markerProviderMap.size();
        binding.tvProviderCount.setText(mapCount + " provider" + (mapCount == 1 ? "" : "s") + " on map");
        binding.tvProviderCount.setVisibility(View.VISIBLE);
    }

    // ── Bottom sheet ──────────────────────────────────────────────────────

    private void showProviderBottomSheet(Provider p) {
        selectedProvider = p;

        binding.tvSheetBusinessName.setText(
                p.getBusinessName() != null && !p.getBusinessName().isEmpty()
                        ? p.getBusinessName() : p.getName());
        binding.tvSheetName.setText(p.getName());
        binding.tvSheetAddress.setText(
                p.getAddress() != null && !p.getAddress().isEmpty()
                        ? p.getAddress() : "Location available");
        binding.tvSheetRating.setText(
                p.getTotalRatings() > 0
                        ? String.format("★ %.1f  (%d ratings)", p.getRating(), p.getTotalRatings())
                        : "No ratings yet");

        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);

        // Animate camera to the selected marker
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(
                new LatLng(p.getLatitude(), p.getLongitude()), ZOOM_PROVIDER));
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
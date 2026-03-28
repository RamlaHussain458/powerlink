package lk.ramla.powerlink.ui.map;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Location;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationSettingsRequest;
import com.google.android.gms.location.LocationSettingsResponse;
import com.google.android.gms.location.SettingsClient;
import com.google.android.gms.location.Priority;
import com.google.android.gms.common.api.ResolvableApiException;
import android.content.IntentSender;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.HashMap;
import java.util.List;
import java.util.Map;


import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ActivityProvidersMapBinding;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.ui.user.ProviderDetailActivity;
import lk.ramla.powerlink.utils.DirectionsHelper;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;
import lk.ramla.powerlink.BuildConfig;

/**
 * ProvidersMapActivity — enhanced with in-app Directions API.
 *
 * Features:
 *   • All approved providers shown as Azure markers.
 *   • Tap marker → bottom sheet with name, address, rating.
 *   • "Get Directions" button in bottom sheet:
 *       1. Gets the user's current GPS location.
 *       2. Calls DirectionsHelper (Google Directions REST API via HTTP).
 *       3. Draws the decoded polyline on the map in the app's primary colour.
 *       4. Shows duration + distance in the bottom sheet.
 *   • "View & Book" opens ProviderDetailActivity.
 *   • When launched from ProviderDetailActivity with focus extras, jumps
 *     straight to that provider's marker and opens the bottom sheet.
 */
public class ProvidersMapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final LatLng SRI_LANKA    = new LatLng(7.8731, 80.7718);
    private static final float  ZOOM_COUNTRY = 7.5f;
    private static final float  ZOOM_PROVIDER= 14f;
    private static final int    LOC_PERM_RC      = 201;
    private static final int    LOC_SETTINGS_RC  = 202;

    // Extras from ProviderDetailActivity
    public static final String EXTRA_FOCUS_PROVIDER_ID = "focus_provider_id";
    public static final String EXTRA_FOCUS_LAT         = "focus_lat";
    public static final String EXTRA_FOCUS_LNG         = "focus_lng";

    private ActivityProvidersMapBinding   binding;
    private GoogleMap                     map;
    private ProviderViewModel             providerViewModel;
    private BottomSheetBehavior<View>     bottomSheetBehavior;
    private FusedLocationProviderClient   fusedClient;
    private LinearProgressIndicator       directionsProgress;

    private final Map<String, Provider>   markerProviderMap = new HashMap<>();
    private Provider                      selectedProvider;
    private Polyline                      currentRoute;

    // Focus extras
    private String  focusProviderId = null;
    private double  focusLat        = 0.0;
    private double  focusLng        = 0.0;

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

        fusedClient       = LocationServices.getFusedLocationProviderClient(this);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);

        // Read focus extras
        focusProviderId = getIntent().getStringExtra(EXTRA_FOCUS_PROVIDER_ID);
        focusLat        = getIntent().getDoubleExtra(EXTRA_FOCUS_LAT, 0.0);
        focusLng        = getIntent().getDoubleExtra(EXTRA_FOCUS_LNG, 0.0);

        // Directions progress bar (horizontal, shown during API call)
        directionsProgress = binding.directionsProgress;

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

        // "Get Directions" button
        binding.btnGetDirections.setOnClickListener(v -> fetchDirections());

        // Map
        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.map_fragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);
    }

    // ── Map ready ─────────────────────────────────────────────────────────

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(true);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setCompassEnabled(true);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(SRI_LANKA, ZOOM_COUNTRY));

        // Push zoom controls above nav bar
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            int padding   = navBottom + (int)(16 * getResources().getDisplayMetrics().density);
            map.setPadding(0, 0, 0, padding);
            return insets;
        });

        // Tap marker → show bottom sheet
        map.setOnMarkerClickListener(marker -> {
            String pid = (String) marker.getTag();
            if (pid != null) {
                Provider p = markerProviderMap.get(pid);
                if (p != null) showProviderBottomSheet(p);
            }
            return true;
        });

        // Tap map → collapse sheet & clear route
        map.setOnMapClickListener(latLng -> {
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
            clearRoute();
        });

        // Enable My Location layer if permission granted
        enableMyLocation();

        // Observe providers
        providerViewModel.approvedProviders.observe(this, resource -> {
            if (resource.isSuccess() && resource.data != null) {
                plotProviders(resource.data);
                // Auto-focus on provider if launched from ProviderDetailActivity
                if (focusProviderId != null) {
                    Provider target = markerProviderMap.get(focusProviderId);
                    if (target != null) {
                        showProviderBottomSheet(target);
                    } else if (focusLat != 0.0 || focusLng != 0.0) {
                        map.animateCamera(CameraUpdateFactory
                                .newLatLngZoom(new LatLng(focusLat, focusLng), ZOOM_PROVIDER));
                    }
                    focusProviderId = null;
                }
            }
        });
        providerViewModel.loadApprovedProviders();
    }

    // ── Provider markers ──────────────────────────────────────────────────

    private void plotProviders(List<Provider> providers) {
        map.clear();
        markerProviderMap.clear();
        currentRoute = null;

        for (Provider p : providers) {
            if (!p.hasLocation()) continue;
            LatLng pos    = new LatLng(p.getLatitude(), p.getLongitude());
            Marker marker = map.addMarker(new MarkerOptions()
                    .position(pos)
                    .title(p.getBusinessName() != null ? p.getBusinessName() : p.getName())
                    .snippet(p.getAddress() != null ? p.getAddress() : "")
                    .icon(BitmapDescriptorFactory.defaultMarker(
                            BitmapDescriptorFactory.HUE_AZURE)));
            if (marker != null) {
                marker.setTag(p.getUid());
                markerProviderMap.put(p.getUid(), p);
            }
        }

        int count = markerProviderMap.size();
        binding.tvProviderCount.setText(count + " provider" + (count == 1 ? "" : "s") + " on map");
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

        // Reset directions info
        binding.tvDirectionsInfo.setVisibility(View.GONE);
        binding.tvDirectionsInfo.setText("");

        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        map.animateCamera(CameraUpdateFactory
                .newLatLngZoom(new LatLng(p.getLatitude(), p.getLongitude()), ZOOM_PROVIDER));
    }

    // ── Directions ────────────────────────────────────────────────────────

    private void fetchDirections() {
        if (selectedProvider == null) return;
        if (!selectedProvider.hasLocation()) {
            Toast.makeText(this, "Provider has no location set", Toast.LENGTH_SHORT).show();
            return;
        }

        // Step 1: check location permission
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOC_PERM_RC);
            return;
        }

        // Step 2: check location settings (prompts user to turn on GPS if off)
        LocationRequest checkReq = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 5000).build();
        LocationSettingsRequest settingsReq = new LocationSettingsRequest.Builder()
                .addLocationRequest(checkReq)
                .setAlwaysShow(true)   // forces the dialog even if "never ask again" was tapped
                .build();

        SettingsClient settingsClient = com.google.android.gms.location.LocationServices
                .getSettingsClient(this);
        settingsClient.checkLocationSettings(settingsReq)
                .addOnSuccessListener(response -> {
                    // GPS is on — proceed to get location
                    startLocationAndRoute();
                })
                .addOnFailureListener(e -> {
                    if (e instanceof ResolvableApiException) {
                        // Show the system dialog asking user to turn on location
                        try {
                            ((ResolvableApiException) e).startResolutionForResult(
                                    ProvidersMapActivity.this, LOC_SETTINGS_RC);
                        } catch (IntentSender.SendIntentException ex) {
                            binding.tvDirectionsInfo.setText("Could not open location settings.");
                            binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
                        }
                    } else {
                        binding.tvDirectionsInfo.setText("Location unavailable: " + e.getMessage());
                        binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void startLocationAndRoute() {
        directionsProgress.setVisibility(View.VISIBLE);
        binding.btnGetDirections.setEnabled(false);
        binding.tvDirectionsInfo.setText("Getting your location…");
        binding.tvDirectionsInfo.setVisibility(View.VISIBLE);

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED && ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            // TODO: Consider calling
            //    ActivityCompat#requestPermissions
            // here to request the missing permissions, and then overriding
            //   public void onRequestPermissionsResult(int requestCode, String[] permissions,
            //                                          int[] grantResults)
            // to handle the case where the user grants the permission. See the documentation
            // for ActivityCompat#requestPermissions for more details.
            return;
        }
        fusedClient.getLastLocation().addOnSuccessListener(location -> {
            if (location == null) {
                android.util.Log.d("ProvidersMap", "getLastLocation null, requesting fresh fix");
                requestFreshLocation();
                return;
            }
            drawRoute(location, selectedProvider);
        }).addOnFailureListener(e -> {
            directionsProgress.setVisibility(View.GONE);
            binding.btnGetDirections.setEnabled(true);
            binding.tvDirectionsInfo.setText("Location error: " + e.getMessage());
        });
    }

    private void drawRoute(Location userLocation, Provider provider) {
        String apiKey = BuildConfig.DIRECTIONS_API_KEY;
        DirectionsHelper.getRoute(
                userLocation.getLatitude(), userLocation.getLongitude(),
                provider.getLatitude(),     provider.getLongitude(),
                apiKey,
                new DirectionsHelper.DirectionsCallback() {

                    @Override
                    public void onSuccess(List<LatLng> points, String summary,
                                          String duration, String distance) {
                        directionsProgress.setVisibility(View.GONE);
                        binding.btnGetDirections.setEnabled(true);

                        // Clear previous route
                        clearRoute();

                        // Draw polyline
                        currentRoute = map.addPolyline(new PolylineOptions()
                                .addAll(points)
                                .width(12f)
                                .color(0xFF226487)   // md_theme_primary
                                .geodesic(true));

                        // Add user marker
                        map.addMarker(new MarkerOptions()
                                .position(new LatLng(userLocation.getLatitude(),
                                        userLocation.getLongitude()))
                                .title("You are here")
                                .icon(BitmapDescriptorFactory.defaultMarker(
                                        BitmapDescriptorFactory.HUE_GREEN)));

                        // Fit camera to show full route
                        com.google.android.gms.maps.model.LatLngBounds.Builder bounds =
                                new com.google.android.gms.maps.model.LatLngBounds.Builder();
                        for (LatLng pt : points) bounds.include(pt);
                        int pad = (int)(60 * getResources().getDisplayMetrics().density);
                        map.animateCamera(CameraUpdateFactory
                                .newLatLngBounds(bounds.build(), pad));

                        // Show summary
                        String info = "🚗  " + duration + "  •  " + distance;
                        if (!summary.isEmpty()) info += "  via " + summary;
                        binding.tvDirectionsInfo.setText(info);
                        binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
                    }

                    @Override
                    public void onFailure(String error) {
                        directionsProgress.setVisibility(View.GONE);
                        binding.btnGetDirections.setEnabled(true);
                        binding.tvDirectionsInfo.setText("Could not get directions: " + error);
                        binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
                        Toast.makeText(ProvidersMapActivity.this,
                                "Directions unavailable", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void requestFreshLocation() {
        LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                .setMaxUpdates(1)
                .setWaitForAccurateLocation(false)
                .build();
        fusedClient.requestLocationUpdates(req, new LocationCallback() {
            @Override
            public void onLocationResult(@androidx.annotation.NonNull LocationResult result) {
                fusedClient.removeLocationUpdates(this);
                Location loc = result.getLastLocation();
                if (loc != null) {
                    drawRoute(loc, selectedProvider);
                } else {
                    directionsProgress.setVisibility(View.GONE);
                    binding.btnGetDirections.setEnabled(true);
                    binding.tvDirectionsInfo.setText("Could not determine your location. Make sure GPS is on.");
                    binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
                }
            }
        }, android.os.Looper.getMainLooper());
    }

    private void clearRoute() {
        if (currentRoute != null) {
            currentRoute.remove();
            currentRoute = null;
        }
    }

    // ── Location permission ───────────────────────────────────────────────

    private void enableMyLocation() {
        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            map.setMyLocationEnabled(true);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOC_PERM_RC
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            enableMyLocation();
            fetchDirections(); // retry now that we have permission
        } else {
            Toast.makeText(this, "Location permission needed for directions",
                    Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == LOC_SETTINGS_RC) {
            if (resultCode == RESULT_OK) {
                // User turned location on — retry
                startLocationAndRoute();
            } else {
                directionsProgress.setVisibility(View.GONE);
                binding.btnGetDirections.setEnabled(true);
                binding.tvDirectionsInfo.setText("Location is required for directions.");
                binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
            }
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
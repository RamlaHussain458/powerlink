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
 * ProvidersMapActivity — dual-mode map.
 *
 * MODE 1 — USER BROWSING (default, no EXTRA_MODE):
 *   • Shows all approved provider pins on the map.
 *   • Tap pin → bottom sheet with name, address, rating.
 *   • "View & Book" opens ProviderDetailActivity.
 *   • The "Directions" button is HIDDEN in this mode — users browse
 *     providers visually but do not get turn-by-turn to them.
 *     (Delivery goes provider→user, not user→provider.)
 *
 * MODE 2 — PROVIDER DELIVERY (EXTRA_MODE = "delivery"):
 *   • Launched from ProviderBookingAdapter when provider taps
 *     "View Delivery Location" on a confirmed booking.
 *   • Receives EXTRA_DEST_ADDRESS (string) and EXTRA_DEST_LABEL.
 *   • Drops a single red pin at the customer's address (geocoded via
 *     Directions API).
 *   • Immediately starts fetching the route from the provider's GPS
 *     position to that address and draws it on the map.
 *   • Toolbar title: "Delivery Route".
 *   • "View & Book" button is hidden; "Directions" button is shown.
 */
public class ProvidersMapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private static final LatLng SRI_LANKA     = new LatLng(7.8731, 80.7718);
    private static final float  ZOOM_COUNTRY  = 7.5f;
    private static final float  ZOOM_PROVIDER = 14f;
    private static final int    LOC_PERM_RC      = 201;
    private static final int    LOC_SETTINGS_RC  = 202;

    // ── Extras ─────────────────────────────────────────────────────────────
    /** Passed from ProviderDetailActivity to focus the map on a specific provider. */
    public static final String EXTRA_FOCUS_PROVIDER_ID = "focus_provider_id";
    public static final String EXTRA_FOCUS_LAT         = "focus_lat";
    public static final String EXTRA_FOCUS_LNG         = "focus_lng";

    /**
     * Set to "delivery" when launched from the provider dashboard.
     * In delivery mode the map routes from provider's GPS to the customer address.
     */
    public static final String EXTRA_MODE         = "map_mode";
    public static final String MODE_DELIVERY      = "delivery";
    /** Customer's delivery address string (used in delivery mode). */
    public static final String EXTRA_DEST_ADDRESS = "dest_address";
    /** Label shown on the destination pin (e.g. customer name or equipment name). */
    public static final String EXTRA_DEST_LABEL   = "dest_label";

    private ActivityProvidersMapBinding  binding;
    private GoogleMap                    map;
    private ProviderViewModel            providerViewModel;
    private BottomSheetBehavior<View>    bottomSheetBehavior;
    private FusedLocationProviderClient  fusedClient;
    private LinearProgressIndicator      directionsProgress;

    private final Map<String, Provider>  markerProviderMap = new HashMap<>();
    private Provider                     selectedProvider;
    private Polyline                     currentRoute;

    // User-browse mode focus extras
    private String  focusProviderId = null;
    private double  focusLat        = 0.0;
    private double  focusLng        = 0.0;

    // Delivery mode state
    private boolean isDeliveryMode  = false;
    private String  destAddress     = null;
    private String  destLabel       = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityProvidersMapBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }

        fusedClient       = LocationServices.getFusedLocationProviderClient(this);
        providerViewModel = new ViewModelProvider(this).get(ProviderViewModel.class);

        // Read extras
        String mode     = getIntent().getStringExtra(EXTRA_MODE);
        isDeliveryMode  = MODE_DELIVERY.equals(mode);
        destAddress     = getIntent().getStringExtra(EXTRA_DEST_ADDRESS);
        destLabel       = getIntent().getStringExtra(EXTRA_DEST_LABEL);
        focusProviderId = getIntent().getStringExtra(EXTRA_FOCUS_PROVIDER_ID);
        focusLat        = getIntent().getDoubleExtra(EXTRA_FOCUS_LAT, 0.0);
        focusLng        = getIntent().getDoubleExtra(EXTRA_FOCUS_LNG, 0.0);

        directionsProgress = binding.directionsProgress;

        // Bottom sheet
        bottomSheetBehavior = BottomSheetBehavior.from(binding.bottomSheet);
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);

        if (isDeliveryMode) {
            // ── DELIVERY MODE setup ────────────────────────────────────────
            if (getSupportActionBar() != null)
                getSupportActionBar().setTitle("Delivery Route");

            // Hide provider-browsing UI elements
            binding.tvProviderCount.setVisibility(View.GONE);

            // Bottom sheet action row: show Directions, hide View & Book
            binding.btnGetDirections.setVisibility(View.VISIBLE);
            binding.btnViewProvider.setVisibility(View.GONE);

            // Pre-populate bottom sheet with destination info
            binding.tvSheetBusinessName.setText(
                    destLabel != null && !destLabel.isEmpty() ? destLabel : "Customer Location");
            binding.tvSheetName.setText("Tap 'Directions' to start navigation");
            binding.tvSheetAddress.setText(destAddress != null ? destAddress : "Address not available");
            binding.tvSheetRating.setVisibility(View.GONE);

            // Directions button → fetch route from provider GPS to customer address
            binding.btnGetDirections.setOnClickListener(v -> fetchDeliveryRoute());

        } else {
            // ── USER BROWSING MODE setup ───────────────────────────────────
            if (getSupportActionBar() != null)
                getSupportActionBar().setTitle("Nearby Providers");

            // Hide the Directions button entirely — users browse only, no routing
            binding.btnGetDirections.setVisibility(View.GONE);
            binding.btnViewProvider.setVisibility(View.VISIBLE);

            binding.btnViewProvider.setOnClickListener(v -> {
                if (selectedProvider != null) {
                    Intent intent = new Intent(this, ProviderDetailActivity.class);
                    intent.putExtra("provider_id", selectedProvider.getUid());
                    startActivity(intent);
                }
            });
        }

        // Map fragment
        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.map_fragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);
    }

    // ── Map ready ──────────────────────────────────────────────────────────

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(true);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setCompassEnabled(true);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(SRI_LANKA, ZOOM_COUNTRY));

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            int navBottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            int padding   = navBottom + (int)(16 * getResources().getDisplayMetrics().density);
            map.setPadding(0, 0, 0, padding);
            return insets;
        });

        map.setOnMapClickListener(latLng -> {
            if (!isDeliveryMode) {
                bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                clearRoute();
            }
        });

        enableMyLocation();

        if (isDeliveryMode) {
            // Delivery mode: no provider list needed. Show the bottom sheet immediately
            // and start auto-fetching the route.
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            fetchDeliveryRoute();
        } else {
            // User browsing: load all providers
            map.setOnMarkerClickListener(marker -> {
                String pid = (String) marker.getTag();
                if (pid != null) {
                    Provider p = markerProviderMap.get(pid);
                    if (p != null) showProviderBottomSheet(p);
                }
                return true;
            });

            providerViewModel.approvedProviders.observe(this, resource -> {
                if (resource.isSuccess() && resource.data != null) {
                    plotProviders(resource.data);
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
    }

    // ── Provider markers (user browsing mode) ──────────────────────────────

    private void plotProviders(List<Provider> providers) {
        map.clear();
        markerProviderMap.clear();
        currentRoute = null;

        for (Provider p : providers) {
            if (!p.hasLocation()) continue;
            LatLng pos = new LatLng(p.getLatitude(), p.getLongitude());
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

    // ── Bottom sheet (user browsing mode) ─────────────────────────────────

    private void showProviderBottomSheet(Provider p) {
        selectedProvider = p;
        binding.tvSheetBusinessName.setText(
                p.getBusinessName() != null && !p.getBusinessName().isEmpty()
                        ? p.getBusinessName() : p.getName());
        binding.tvSheetName.setText(p.getName());
        binding.tvSheetAddress.setText(
                p.getAddress() != null && !p.getAddress().isEmpty()
                        ? p.getAddress() : "Location available");
        binding.tvSheetRating.setVisibility(View.VISIBLE);
        binding.tvSheetRating.setText(
                p.getTotalRatings() > 0
                        ? String.format("★ %.1f  (%d ratings)", p.getRating(), p.getTotalRatings())
                        : "No ratings yet");
        binding.tvDirectionsInfo.setVisibility(View.GONE);
        binding.tvDirectionsInfo.setText("");
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_EXPANDED);
        map.animateCamera(CameraUpdateFactory
                .newLatLngZoom(new LatLng(p.getLatitude(), p.getLongitude()), ZOOM_PROVIDER));
    }

    // ── Delivery mode: route provider GPS → customer address ───────────────

    private void fetchDeliveryRoute() {
        if (destAddress == null || destAddress.isEmpty()) {
            Toast.makeText(this, "No delivery address available", Toast.LENGTH_SHORT).show();
            return;
        }

        if (ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, LOC_PERM_RC);
            return;
        }

        LocationRequest checkReq = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 5000).build();
        LocationSettingsRequest settingsReq = new LocationSettingsRequest.Builder()
                .addLocationRequest(checkReq)
                .setAlwaysShow(true)
                .build();

        SettingsClient settingsClient = LocationServices.getSettingsClient(this);
        settingsClient.checkLocationSettings(settingsReq)
                .addOnSuccessListener(r -> startDeliveryLocationAndRoute())
                .addOnFailureListener(e -> {
                    if (e instanceof ResolvableApiException) {
                        try {
                            ((ResolvableApiException) e).startResolutionForResult(this, LOC_SETTINGS_RC);
                        } catch (IntentSender.SendIntentException ex) {
                            binding.tvDirectionsInfo.setText("Could not open location settings.");
                            binding.tvDirectionsInfo.setVisibility(View.VISIBLE);
                        }
                    }
                });
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void startDeliveryLocationAndRoute() {
        directionsProgress.setVisibility(View.VISIBLE);
        binding.btnGetDirections.setEnabled(false);
        binding.tvDirectionsInfo.setText("Getting your location…");
        binding.tvDirectionsInfo.setVisibility(View.VISIBLE);

        fusedClient.getLastLocation().addOnSuccessListener(location -> {
            if (location == null) {
                requestFreshDeliveryLocation();
                return;
            }
            drawDeliveryRoute(location);
        }).addOnFailureListener(e -> {
            directionsProgress.setVisibility(View.GONE);
            binding.btnGetDirections.setEnabled(true);
            binding.tvDirectionsInfo.setText("Location error: " + e.getMessage());
        });
    }

    /**
     * Routes from the provider's current GPS to the customer's delivery address string.
     * Uses the Directions API with the address as the destination — no lat/lng needed
     * for the destination, the API geocodes it automatically.
     */
    private void drawDeliveryRoute(Location providerLocation) {
        String apiKey = BuildConfig.DIRECTIONS_API_KEY;

        // We route provider GPS → customer address.
        // DirectionsHelper.getRoute takes lat/lng for both points, so we use the
        // address-as-destination variant of the Directions API URL directly.
        // We extend DirectionsHelper's URL to accept a String destination.
        DirectionsHelper.getRouteToAddress(
                providerLocation.getLatitude(), providerLocation.getLongitude(),
                destAddress,
                apiKey,
                new DirectionsHelper.DirectionsCallback() {
                    @Override
                    public void onSuccess(List<LatLng> points, String summary,
                                         String duration, String distance) {
                        directionsProgress.setVisibility(View.GONE);
                        binding.btnGetDirections.setEnabled(true);
                        clearRoute();

                        // Draw polyline
                        currentRoute = map.addPolyline(new PolylineOptions()
                                .addAll(points)
                                .width(12f)
                                .color(0xFF226487)
                                .geodesic(true));

                        // Provider's current location marker (green = "you are here")
                        map.addMarker(new MarkerOptions()
                                .position(new LatLng(
                                        providerLocation.getLatitude(),
                                        providerLocation.getLongitude()))
                                .title("Your location")
                                .icon(BitmapDescriptorFactory.defaultMarker(
                                        BitmapDescriptorFactory.HUE_GREEN)));

                        // Customer destination marker (red)
                        if (!points.isEmpty()) {
                            LatLng dest = points.get(points.size() - 1);
                            map.addMarker(new MarkerOptions()
                                    .position(dest)
                                    .title(destLabel != null ? destLabel : "Customer")
                                    .snippet(destAddress)
                                    .icon(BitmapDescriptorFactory.defaultMarker(
                                            BitmapDescriptorFactory.HUE_RED)));
                        }

                        // Fit camera to full route
                        com.google.android.gms.maps.model.LatLngBounds.Builder bounds =
                                new com.google.android.gms.maps.model.LatLngBounds.Builder();
                        for (LatLng pt : points) bounds.include(pt);
                        int pad = (int)(60 * getResources().getDisplayMetrics().density);
                        map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds.build(), pad));

                        // Show route summary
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
                    }
                });
    }

    @android.annotation.SuppressLint("MissingPermission")
    private void requestFreshDeliveryLocation() {
        LocationRequest req = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                .setMaxUpdates(1)
                .setWaitForAccurateLocation(false)
                .build();
        fusedClient.requestLocationUpdates(req, new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult result) {
                fusedClient.removeLocationUpdates(this);
                Location loc = result.getLastLocation();
                if (loc != null) {
                    drawDeliveryRoute(loc);
                } else {
                    directionsProgress.setVisibility(View.GONE);
                    binding.btnGetDirections.setEnabled(true);
                    binding.tvDirectionsInfo.setText("Could not determine your location.");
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

    // ── Location permission ────────────────────────────────────────────────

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
            if (isDeliveryMode) fetchDeliveryRoute();
        } else {
            Toast.makeText(this, "Location permission needed", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == LOC_SETTINGS_RC && resultCode == RESULT_OK) {
            if (isDeliveryMode) startDeliveryLocationAndRoute();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

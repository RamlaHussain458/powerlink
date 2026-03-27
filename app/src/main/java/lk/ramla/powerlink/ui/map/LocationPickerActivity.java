package lk.ramla.powerlink.ui.map;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.ActivityLocationPickerBinding;

/**
 * LocationPickerActivity
 * ──────────────────────
 * Full-screen Google Map that lets a provider tap to pick their location,
 * or search by typing an address in the search bar.
 */
public class LocationPickerActivity extends AppCompatActivity implements OnMapReadyCallback {

    public static final String EXTRA_LATITUDE   = "extra_latitude";
    public static final String EXTRA_LONGITUDE  = "extra_longitude";
    public static final String EXTRA_ADDRESS    = "extra_address";
    public static final String EXTRA_INITIAL_LAT = "extra_initial_lat";
    public static final String EXTRA_INITIAL_LNG = "extra_initial_lng";

    public static final int REQUEST_LOCATION_PICKER = 1001;

    private static final LatLng DEFAULT_LATLNG = new LatLng(7.8731, 80.7718);
    private static final float  DEFAULT_ZOOM   = 7.5f;
    private static final float  SELECTED_ZOOM  = 15f;

    private ActivityLocationPickerBinding binding;
    private GoogleMap map;
    private Marker    selectedMarker;
    private LatLng    selectedLatLng;
    private String    selectedAddress = "";

    private FusedLocationProviderClient fusedClient;

    private final ActivityResultLauncher<String> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) moveToCurrentLocation();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLocationPickerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Pick Location");
        }

        fusedClient = LocationServices.getFusedLocationProviderClient(this);

        // Apply system bar insets so the bottom bar and FAB clear the navigation bar
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutBottomBar, (v, insets) -> {
            int navBar = insets.getInsets(WindowInsetsCompat.Type.systemBars()).bottom;
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                    navBar + (int)(16 * getResources().getDisplayMetrics().density));
            return insets;
        });

        SupportMapFragment mapFragment = (SupportMapFragment)
                getSupportFragmentManager().findFragmentById(R.id.map_fragment);
        if (mapFragment != null) mapFragment.getMapAsync(this);

        binding.fabMyLocation.setOnClickListener(v -> requestOrMoveToLocation());
        binding.btnConfirmLocation.setOnClickListener(v -> confirmSelection());
        binding.btnConfirmLocation.setEnabled(false);

        // ── Address search ────────────────────────────────────────────────
        binding.etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH ||
                    (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                            && event.getAction() == KeyEvent.ACTION_DOWN)) {
                String query = binding.etSearch.getText().toString().trim();
                if (!query.isEmpty()) searchAddress(query);
                return true;
            }
            return false;
        });
    }

    // ── Address search (forward geocode) ──────────────────────────────────

    private void searchAddress(String query) {
        hideKeyboard();
        new Thread(() -> {
            try {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                List<Address> results = geocoder.getFromLocationName(query, 5);
                if (results != null && !results.isEmpty()) {
                    Address first = results.get(0);
                    LatLng latLng = new LatLng(first.getLatitude(), first.getLongitude());

                    // Build readable address string
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i <= first.getMaxAddressLineIndex(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(first.getAddressLine(i));
                    }
                    String addr = sb.toString();

                    runOnUiThread(() -> {
                        placeMarker(latLng);
                        selectedAddress = addr;
                        binding.tvSelectedAddress.setText(addr);
                        map.animateCamera(CameraUpdateFactory.newLatLngZoom(latLng, SELECTED_ZOOM));
                    });
                } else {
                    runOnUiThread(() ->
                            Toast.makeText(this, "No results found. Try a different address.",
                                    Toast.LENGTH_SHORT).show());
                }
            } catch (IOException e) {
                runOnUiThread(() ->
                        Toast.makeText(this, "Search failed. Check your connection.",
                                Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(binding.etSearch.getWindowToken(), 0);
    }

    // ── GoogleMap ready ───────────────────────────────────────────────────

    @Override
    public void onMapReady(@NonNull GoogleMap googleMap) {
        map = googleMap;
        map.getUiSettings().setZoomControlsEnabled(true);
        map.getUiSettings().setMapToolbarEnabled(false);
        map.getUiSettings().setCompassEnabled(true);

        double initLat = getIntent().getDoubleExtra(EXTRA_INITIAL_LAT, 0.0);
        double initLng = getIntent().getDoubleExtra(EXTRA_INITIAL_LNG, 0.0);

        if (initLat != 0.0 || initLng != 0.0) {
            LatLng initLatLng = new LatLng(initLat, initLng);
            placeMarker(initLatLng);
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(initLatLng, SELECTED_ZOOM));
        } else {
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(DEFAULT_LATLNG, DEFAULT_ZOOM));
            requestOrMoveToLocation();
        }

        map.setOnMapClickListener(latLng -> {
            placeMarker(latLng);
            reverseGeocode(latLng);
        });
    }

    // ── Marker helpers ────────────────────────────────────────────────────

    private void placeMarker(LatLng latLng) {
        selectedLatLng = latLng;
        if (selectedMarker != null) selectedMarker.remove();
        selectedMarker = map.addMarker(new MarkerOptions()
                .position(latLng)
                .title("Selected location")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_AZURE)));
        binding.btnConfirmLocation.setEnabled(true);
        binding.tvSelectedAddress.setText("Fetching address…");
        binding.cardAddressPreview.setVisibility(View.VISIBLE);
    }

    private void reverseGeocode(LatLng latLng) {
        new Thread(() -> {
            try {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                List<Address> addresses = geocoder.getFromLocation(
                        latLng.latitude, latLng.longitude, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address addr = addresses.get(0);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i <= addr.getMaxAddressLineIndex(); i++) {
                        if (i > 0) sb.append(", ");
                        sb.append(addr.getAddressLine(i));
                    }
                    selectedAddress = sb.toString();
                } else {
                    selectedAddress = latLng.latitude + ", " + latLng.longitude;
                }
            } catch (IOException e) {
                selectedAddress = latLng.latitude + ", " + latLng.longitude;
            }
            String finalAddr = selectedAddress;
            runOnUiThread(() -> binding.tvSelectedAddress.setText(finalAddr));
        }).start();
    }

    // ── Location permission / current location ────────────────────────────

    private void requestOrMoveToLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            moveToCurrentLocation();
        } else {
            locationPermLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION);
        }
    }

    private void moveToCurrentLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return;
        try { map.setMyLocationEnabled(true); } catch (SecurityException ignored) {}
        fusedClient.getLastLocation().addOnSuccessListener(location -> {
            if (location != null) {
                LatLng here = new LatLng(location.getLatitude(), location.getLongitude());
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(here, SELECTED_ZOOM));
            }
        });
    }

    // ── Confirm ───────────────────────────────────────────────────────────

    private void confirmSelection() {
        if (selectedLatLng == null) {
            Toast.makeText(this, "Please tap a location on the map", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent result = new Intent();
        result.putExtra(EXTRA_LATITUDE,  selectedLatLng.latitude);
        result.putExtra(EXTRA_LONGITUDE, selectedLatLng.longitude);
        result.putExtra(EXTRA_ADDRESS,   selectedAddress);
        setResult(RESULT_OK, result);
        finish();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}

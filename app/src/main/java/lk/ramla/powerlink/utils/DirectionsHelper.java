package lk.ramla.powerlink.utils;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.android.gms.maps.model.LatLng;
import com.google.maps.android.PolyUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DirectionsHelper {

    private static final String TAG      = "DirectionsHelper";
    private static final String BASE_URL =
            "https://maps.googleapis.com/maps/api/directions/json";

    private static final ExecutorService executor =
            Executors.newSingleThreadExecutor();
    private static final Handler mainHandler =
            new Handler(Looper.getMainLooper());

    public interface DirectionsCallback {
        void onSuccess(List<LatLng> points, String summary,
                       String duration, String distance);
        void onFailure(String error);
    }

    public static void getRoute(double originLat, double originLng,
                                double destLat,   double destLng,
                                String apiKey,
                                DirectionsCallback callback) {
        executor.execute(() -> {
            try {
                String urlStr = BASE_URL
                        + "?origin="      + originLat + "," + originLng
                        + "&destination=" + destLat   + "," + destLng
                        + "&mode=driving"
                        + "&key="         + apiKey;
                fetchAndParse(urlStr, callback);
            } catch (Exception e) {
                Log.e(TAG, "Directions request failed", e);
                deliverFailure(callback, e.getMessage());
            }
        });
    }

    /**
     * Variant that accepts a free-text destination address instead of lat/lng.
     * The Directions API geocodes the address automatically.
     * Used by ProvidersMapActivity in delivery mode (provider → customer address).
     */
    public static void getRouteToAddress(double originLat, double originLng,
                                         String destAddress,
                                         String apiKey,
                                         DirectionsCallback callback) {
        executor.execute(() -> {
            try {
                String encodedDest = java.net.URLEncoder.encode(destAddress, "UTF-8");
                String urlStr = BASE_URL
                        + "?origin="      + originLat + "," + originLng
                        + "&destination=" + encodedDest
                        + "&mode=driving"
                        + "&key="         + apiKey;
                fetchAndParse(urlStr, callback);
            } catch (Exception e) {
                Log.e(TAG, "Directions (address) request failed", e);
                deliverFailure(callback, e.getMessage());
            }
        });
    }

    private static void fetchAndParse(String urlStr, DirectionsCallback callback) {
        try {
            Log.d(TAG, "Requesting URL: " + urlStr);
            URL url = new URL(urlStr);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(10_000);
            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                deliverFailure(callback, "HTTP error: " + code);
                return;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            reader.close();
            conn.disconnect();
            parseAndDeliver(sb.toString(), callback);
        } catch (Exception e) {
            Log.e(TAG, "fetchAndParse failed", e);
            deliverFailure(callback, e.getMessage());
        }
    }

    private static void parseAndDeliver(String json, DirectionsCallback callback) {
        try {
            JSONObject root   = new JSONObject(json);
            String status     = root.getString("status");

            Log.d(TAG, "Directions API status: " + status);

            if (!"OK".equals(status)) {
                // Also log the error_message field if present
                String errorMsg = root.optString("error_message", "no error_message field");
                Log.e(TAG, "Directions API error_message: " + errorMsg);
                deliverFailure(callback, "Directions API status: " + status + " — " + errorMsg);
                return;
            }

            JSONArray routes   = root.getJSONArray("routes");
            if (routes.length() == 0) {
                deliverFailure(callback, "No routes found");
                return;
            }

            JSONObject route   = routes.getJSONObject(0);
            String summary     = route.optString("summary", "");

            // Decode overview polyline
            String encodedPoly = route.getJSONObject("overview_polyline")
                    .getString("points");
            List<LatLng> points = PolyUtil.decode(encodedPoly);

            // Duration + distance from first leg
            JSONObject leg      = route.getJSONArray("legs").getJSONObject(0);
            String duration     = leg.getJSONObject("duration").getString("text");
            String distance     = leg.getJSONObject("distance").getString("text");

            Log.d(TAG, "Route found: " + duration + " / " + distance);

            mainHandler.post(() -> callback.onSuccess(points, summary, duration, distance));

        } catch (Exception e) {
            Log.e(TAG, "JSON parse failed", e);
            deliverFailure(callback, "Failed to parse directions: " + e.getMessage());
        }
    }

    private static void deliverFailure(DirectionsCallback callback, String msg) {
        Log.e(TAG, "Delivering failure: " + msg);
        mainHandler.post(() -> callback.onFailure(msg));
    }
}
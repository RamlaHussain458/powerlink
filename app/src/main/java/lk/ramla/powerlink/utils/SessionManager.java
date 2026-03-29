package lk.ramla.powerlink.utils;

import android.content.Context;
import android.content.SharedPreferences;


public class SessionManager {

    private static final String PREFS_SESSION = "powerlink_session";
    private static final String PREFS_SETTINGS = "powerlink_settings";
    private static final String PREFS_CACHE = "powerlink_cache";

    public static final String KEY_IS_LOGGED_IN = "is_logged_in";
    public static final String KEY_USER_ID = "user_id";
    public static final String KEY_USER_ROLE = "user_role";
    public static final String KEY_USER_NAME = "user_name";
    public static final String KEY_USER_EMAIL = "user_email";
    public static final String KEY_USER_PHOTO_URL = "user_photo_url";
    public static final String KEY_PROVIDER_STATUS = "provider_status";
    public static final String KEY_REMEMBER_ME = "remember_me";
    public static final String KEY_LAST_LOGIN_TS = "last_login_timestamp";

    public static final String KEY_NOTIFICATIONS_ENABLED = "notifications_enabled";
    public static final String KEY_DARK_MODE = "dark_mode";
    public static final String KEY_SEARCH_RADIUS_KM = "search_radius_km";
    public static final String KEY_PREFERRED_CURRENCY = "preferred_currency";


    public static final String KEY_CACHE_PROVIDERS_TS = "cache_providers_timestamp";
    public static final String KEY_CACHE_EQUIPMENT_TS = "cache_equipment_timestamp";
    public static final long CACHE_MAX_AGE_MS = 15 * 60 * 1000L; // 15 minutes

    private static volatile SessionManager sInstance;

    private final SharedPreferences sessionPrefs;
    private final SharedPreferences settingsPrefs;
    private final SharedPreferences cachePrefs;

    private SessionManager(Context context) {
        Context app = context.getApplicationContext();
        sessionPrefs = app.getSharedPreferences(PREFS_SESSION, Context.MODE_PRIVATE);
        settingsPrefs = app.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE);
        cachePrefs = app.getSharedPreferences(PREFS_CACHE, Context.MODE_PRIVATE);
    }

    public static SessionManager getInstance(Context context) {
        if (sInstance == null) {
            synchronized (SessionManager.class) {
                if (sInstance == null) sInstance = new SessionManager(context);
            }
        }
        return sInstance;
    }

    public void saveSession(String uid, String role, String name, String email, String photoUrl) {
        sessionPrefs.edit()
                .putBoolean(KEY_IS_LOGGED_IN, true)
                .putString(KEY_USER_ID, uid)
                .putString(KEY_USER_ROLE, role)
                .putString(KEY_USER_NAME, name)
                .putString(KEY_USER_EMAIL, email)
                .putString(KEY_USER_PHOTO_URL, photoUrl != null ? photoUrl : "")
                .putLong(KEY_LAST_LOGIN_TS, System.currentTimeMillis())
                .apply();
    }

    public void saveProviderStatus(String status) {
        sessionPrefs.edit()
                .putString(KEY_PROVIDER_STATUS, status)
                .apply();
    }

    public void updateUserName(String name) {
        sessionPrefs.edit().putString(KEY_USER_NAME, name).apply();
    }

    public void updatePhotoUrl(String url) {
        sessionPrefs.edit().putString(KEY_USER_PHOTO_URL, url).apply();
    }

    public void clearSession() {
        sessionPrefs.edit().clear().apply();
    }


    public boolean isLoggedIn() {
        return sessionPrefs.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public String getUserId() {
        return sessionPrefs.getString(KEY_USER_ID, "");
    }

    public String getUserRole() {
        return sessionPrefs.getString(KEY_USER_ROLE, "");
    }

    public String getUserName() {
        return sessionPrefs.getString(KEY_USER_NAME, "");
    }

    public String getUserEmail() {
        return sessionPrefs.getString(KEY_USER_EMAIL, "");
    }

    public String getUserPhotoUrl() {
        return sessionPrefs.getString(KEY_USER_PHOTO_URL, "");
    }

    public String getProviderStatus() {
        return sessionPrefs.getString(KEY_PROVIDER_STATUS, "");
    }

    public boolean isRememberMe() {
        return sessionPrefs.getBoolean(KEY_REMEMBER_ME, false);
    }

    public long getLastLoginTs() {
        return sessionPrefs.getLong(KEY_LAST_LOGIN_TS, 0L);
    }

    public void setRememberMe(boolean value) {
        sessionPrefs.edit().putBoolean(KEY_REMEMBER_ME, value).apply();
    }


    public boolean isNotificationsEnabled() {
        return settingsPrefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true);
    }

    public void setNotificationsEnabled(boolean enabled) {
        settingsPrefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, enabled).apply();
    }

    public boolean isDarkMode() {
        return settingsPrefs.getBoolean(KEY_DARK_MODE, false);
    }

    public void setDarkMode(boolean enabled) {
        settingsPrefs.edit().putBoolean(KEY_DARK_MODE, enabled).apply();
    }

    public int getSearchRadiusKm() {
        return settingsPrefs.getInt(KEY_SEARCH_RADIUS_KM, 25);
    }

    public void setSearchRadiusKm(int km) {
        settingsPrefs.edit().putInt(KEY_SEARCH_RADIUS_KM, km).apply();
    }

    public String getPreferredCurrency() {
        return settingsPrefs.getString(KEY_PREFERRED_CURRENCY, "LKR");
    }

    public void setPreferredCurrency(String currency) {
        settingsPrefs.edit().putString(KEY_PREFERRED_CURRENCY, currency).apply();
    }

    public void stampProviderCache() {
        cachePrefs.edit().putLong(KEY_CACHE_PROVIDERS_TS, System.currentTimeMillis()).apply();
    }

    public void stampEquipmentCache() {
        cachePrefs.edit().putLong(KEY_CACHE_EQUIPMENT_TS, System.currentTimeMillis()).apply();
    }

    public boolean isProviderCacheStale() {
        long ts = cachePrefs.getLong(KEY_CACHE_PROVIDERS_TS, 0L);
        return (System.currentTimeMillis() - ts) > CACHE_MAX_AGE_MS;
    }

    public boolean isEquipmentCacheStale() {
        long ts = cachePrefs.getLong(KEY_CACHE_EQUIPMENT_TS, 0L);
        return (System.currentTimeMillis() - ts) > CACHE_MAX_AGE_MS;
    }

    public void invalidateAllCaches() {
        cachePrefs.edit()
                .remove(KEY_CACHE_PROVIDERS_TS)
                .remove(KEY_CACHE_EQUIPMENT_TS)
                .apply();
    }

    public void clearAll() {
        sessionPrefs.edit().clear().apply();
        settingsPrefs.edit().clear().apply();
        cachePrefs.edit().clear().apply();
    }
}
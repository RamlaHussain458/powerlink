package lk.ramla.powerlink.utils;

import android.content.Context;
import android.util.Log;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.model.Equipment;
import lk.ramla.powerlink.model.Provider;


public class OfflineCacheManager {

    private static final String TAG = "OfflineCache";
    private static final String CACHE_DIR = "powerlink_cache";

    private static volatile OfflineCacheManager sInstance;

    private final File cacheDir;
    private final Gson gson;

    private OfflineCacheManager(Context context) {
        cacheDir = new File(context.getApplicationContext().getCacheDir(), CACHE_DIR);
        if (!cacheDir.exists()) cacheDir.mkdirs();
        gson = new GsonBuilder()
                .serializeNulls()
                .create();
    }

    public static OfflineCacheManager getInstance(Context context) {
        if (sInstance == null) {
            synchronized (OfflineCacheManager.class) {
                if (sInstance == null) sInstance = new OfflineCacheManager(context);
            }
        }
        return sInstance;
    }

    public void saveProviders(List<Provider> providers) {
        writeJson("providers.json", providers);
    }

    public List<Provider> loadProviders() {
        Type type = new TypeToken<List<Provider>>() {
        }.getType();
        List<Provider> list = readJson("providers.json", type);
        return list != null ? list : new ArrayList<>();
    }

    public void saveEquipment(String providerId, List<Equipment> equipment) {
        writeJson("equipment_" + providerId + ".json", equipment);
    }


    public List<Equipment> loadEquipment(String providerId) {
        Type type = new TypeToken<List<Equipment>>() {
        }.getType();
        List<Equipment> list = readJson("equipment_" + providerId + ".json", type);
        return list != null ? list : new ArrayList<>();
    }


    public void saveProviderDetail(Provider provider) {
        writeJson("provider_" + provider.getUid() + ".json", provider);
    }

    public Provider loadProviderDetail(String providerId) {
        return readJson("provider_" + providerId + ".json", Provider.class);
    }


    public void clearProviders() {
        delete("providers.json");
    }

    public void clearEquipment(String providerId) {
        delete("equipment_" + providerId + ".json");
    }

    public void clearAll() {
        File[] files = cacheDir.listFiles();
        if (files != null) for (File f : files) f.delete();
    }

    public long getCacheSizeBytes() {
        long size = 0;
        File[] files = cacheDir.listFiles();
        if (files != null) for (File f : files) size += f.length();
        return size;
    }


    private <T> void writeJson(String filename, T data) {
        File file = new File(cacheDir, filename);
        try (FileWriter writer = new FileWriter(file, false)) {
            gson.toJson(data, writer);
        } catch (IOException e) {
            Log.e(TAG, "writeJson failed for " + filename, e);
        }
    }

    private <T> T readJson(String filename, Type type) {
        File file = new File(cacheDir, filename);
        if (!file.exists()) return null;
        try (FileReader reader = new FileReader(file)) {
            return gson.fromJson(reader, type);
        } catch (IOException | com.google.gson.JsonParseException e) {
            Log.e(TAG, "readJson failed for " + filename, e);
            return null;
        }
    }

    private void delete(String filename) {
        new File(cacheDir, filename).delete();
    }
}
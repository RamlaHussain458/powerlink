package lk.ramla.powerlink.utils;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import com.google.firebase.Timestamp;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Uploads provider verification documents (images / PDFs) to Firebase Storage and
 * returns the metadata maps that get saved in Firestore.
 *
 * Storage path: provider_documents/{providerUid}/{docId}.{ext}
 */
public class DocumentUploader {

    public interface Callback {
        void onSuccess(List<Map<String, Object>> uploadedDocs);

        void onError(String message);
    }

    /** Simple holder for what we show in the UI before uploading. */
    public static class FileInfo {
        public final String name;
        public final long size;

        FileInfo(String name, long size) {
            this.name = name;
            this.size = size;
        }
    }

    public static FileInfo getFileInfo(Context context, Uri uri) {
        String name = "document";
        long size = -1;
        try (Cursor c = context.getContentResolver()
                .query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = c.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx);
                if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx);
            }
        } catch (Exception ignored) {
        }
        return new FileInfo(name, size);
    }

    /**
     * Uploads every Uri. All-or-nothing: if one file fails, the ones already
     * uploaded in this call are deleted again and onError is called once.
     */
    public static void uploadAll(Context context, String providerUid,
                                 List<Uri> uris, Callback callback) {
        if (uris == null || uris.isEmpty()) {
            callback.onSuccess(new ArrayList<>());
            return;
        }

        ContentResolver resolver = context.getContentResolver();
        StorageReference root = FirebaseStorage.getInstance().getReference()
                .child(Constants.STORAGE_PROVIDER_DOCS).child(providerUid);

        int total = uris.size();
        List<Map<String, Object>> results = new ArrayList<>();
        for (int i = 0; i < total; i++) results.add(null);
        List<StorageReference> uploadedRefs = new ArrayList<>();

        AtomicInteger done = new AtomicInteger(0);
        boolean[] failed = {false};

        for (int i = 0; i < total; i++) {
            final int index = i;
            Uri uri = uris.get(i);
            FileInfo info = getFileInfo(context, uri);

            String mime = resolver.getType(uri);
            if (mime == null) mime = "application/octet-stream";
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            if (ext == null) ext = "bin";

            String docId = UUID.randomUUID().toString();
            StorageReference ref = root.child(docId + "." + ext);
            final String finalMime = mime;

            StorageMetadata metadata = new StorageMetadata.Builder()
                    .setContentType(finalMime)
                    .build();

            ref.putFile(uri, metadata)
                    .addOnSuccessListener(snap -> {
                        synchronized (failed) {
                            uploadedRefs.add(ref);
                            if (failed[0]) {
                                ref.delete();
                                return;
                            }
                            Map<String, Object> doc = new HashMap<>();
                            doc.put("id", docId);
                            doc.put("name", info.name);
                            doc.put("contentType", finalMime);
                            doc.put("size", info.size);
                            doc.put("storagePath", ref.getPath().replaceFirst("^/", ""));
                            doc.put("uploadedAt", Timestamp.now());
                            results.set(index, doc);
                            if (done.incrementAndGet() == total) {
                                callback.onSuccess(results);
                            }
                        }
                    })
                    .addOnFailureListener(e -> {
                        synchronized (failed) {
                            if (failed[0]) return;
                            failed[0] = true;
                            for (StorageReference r : uploadedRefs) r.delete();
                            callback.onError("Document upload failed: " + e.getMessage());
                        }
                    });
        }
    }
}

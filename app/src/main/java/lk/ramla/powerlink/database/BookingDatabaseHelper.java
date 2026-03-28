package lk.ramla.powerlink.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.model.Booking;

/**
 * BookingDatabaseHelper — SQLite local cache for bookings.
 *
 * Purpose:
 *   Firestore is the source of truth. This SQLite layer:
 *     1. Caches bookings locally so the user sees their history
 *        instantly even with no internet (offline-first).
 *     2. Satisfies the SQLite requirement for the project.
 *
 * Table: bookings
 *   Columns mirror the Booking model fields.
 *   Synced from Firestore snapshots via syncBookings().
 *
 * Usage:
 *   BookingDatabaseHelper db = BookingDatabaseHelper.getInstance(context);
 *   db.syncBookings(firestoreList);   // called after Firestore snapshot
 *   List<Booking> cached = db.getUserBookings(uid);
 */
public class BookingDatabaseHelper extends SQLiteOpenHelper {

    private static final String TAG      = "BookingDB";
    private static final String DB_NAME  = "powerlink_bookings.db";
    private static final int    DB_VER   = 2;

    // ── Table & columns ───────────────────────────────────────────────────
    public static final String TABLE_BOOKINGS    = "bookings";
    public static final String COL_ID            = "booking_id";
    public static final String COL_USER_ID       = "user_id";
    public static final String COL_PROVIDER_ID   = "provider_id";
    public static final String COL_EQUIP_ID      = "equipment_id";
    public static final String COL_EQUIP_NAME    = "equipment_name";
    public static final String COL_PROVIDER_NAME = "provider_name";
    public static final String COL_USER_EMAIL    = "user_email";
    public static final String COL_PRICE_DAY     = "price_per_day";
    public static final String COL_START_DATE    = "booking_date";
    public static final String COL_END_DATE      = "end_date";
    public static final String COL_NUM_DAYS      = "num_days";
    public static final String COL_TOTAL         = "total_amount";
    public static final String COL_STATUS        = "status";
    public static final String COL_CREATED_AT    = "created_at_ms";
    public static final String COL_DELIVERY_ADDR = "delivery_address";

    private static final String CREATE_TABLE =
        "CREATE TABLE " + TABLE_BOOKINGS + " (" +
        COL_ID            + " TEXT PRIMARY KEY, " +
        COL_USER_ID       + " TEXT NOT NULL, " +
        COL_PROVIDER_ID   + " TEXT, " +
        COL_EQUIP_ID      + " TEXT, " +
        COL_EQUIP_NAME    + " TEXT, " +
        COL_PROVIDER_NAME + " TEXT, " +
        COL_USER_EMAIL    + " TEXT, " +
        COL_PRICE_DAY     + " REAL DEFAULT 0, " +
        COL_START_DATE    + " TEXT, " +
        COL_END_DATE      + " TEXT, " +
        COL_NUM_DAYS      + " INTEGER DEFAULT 1, " +
        COL_TOTAL         + " REAL DEFAULT 0, " +
        COL_STATUS        + " TEXT DEFAULT 'pending', " +
        COL_CREATED_AT    + " INTEGER DEFAULT 0, " +
        COL_DELIVERY_ADDR + " TEXT DEFAULT ''" +
        ")";

    // ── Singleton ─────────────────────────────────────────────────────────
    private static BookingDatabaseHelper sInstance;

    public static synchronized BookingDatabaseHelper getInstance(Context context) {
        if (sInstance == null) {
            sInstance = new BookingDatabaseHelper(context.getApplicationContext());
        }
        return sInstance;
    }

    private BookingDatabaseHelper(Context context) {
        super(context, DB_NAME, null, DB_VER);
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL(CREATE_TABLE);
        Log.d(TAG, "Database created");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_BOOKINGS);
        onCreate(db);
    }

    // ── Write ─────────────────────────────────────────────────────────────

    /**
     * Insert or replace a single booking.
     * Called every time Firestore pushes a new/updated document.
     */
    public void upsertBooking(Booking b) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv  = toContentValues(b);
        db.insertWithOnConflict(TABLE_BOOKINGS, null, cv,
                SQLiteDatabase.CONFLICT_REPLACE);
    }

    /**
     * Full sync from Firestore snapshot.
     * Replaces every row for this user so the local DB mirrors Firestore exactly.
     */
    public void syncBookings(String userId, List<Booking> bookings) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            // Delete stale rows for this user
            db.delete(TABLE_BOOKINGS, COL_USER_ID + "=?", new String[]{userId});
            // Re-insert all current bookings
            for (Booking b : bookings) {
                db.insertWithOnConflict(TABLE_BOOKINGS, null, toContentValues(b),
                        SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
            Log.d(TAG, "Synced " + bookings.size() + " bookings for user " + userId);
        } finally {
            db.endTransaction();
        }
    }

    /** Update just the status field of a booking (e.g. confirmed, delivered). */
    public void updateStatus(String bookingId, String status) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv  = new ContentValues();
        cv.put(COL_STATUS, status);
        db.update(TABLE_BOOKINGS, cv, COL_ID + "=?", new String[]{bookingId});
    }

    /** Delete a single booking row (e.g. when cancelled). */
    public void deleteBooking(String bookingId) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE_BOOKINGS, COL_ID + "=?", new String[]{bookingId});
    }

    // ── Read ──────────────────────────────────────────────────────────────

    /** All bookings for a given user, newest first. */
    public List<Booking> getUserBookings(String userId) {
        return query(COL_USER_ID + "=?", new String[]{userId},
                COL_CREATED_AT + " DESC");
    }

    /** All bookings for a given provider, newest first. */
    public List<Booking> getProviderBookings(String providerId) {
        return query(COL_PROVIDER_ID + "=?", new String[]{providerId},
                COL_CREATED_AT + " DESC");
    }

    /** Active (confirmed) bookings for a provider. */
    public List<Booking> getActiveProviderBookings(String providerId) {
        return query(COL_PROVIDER_ID + "=? AND " + COL_STATUS + "=?",
                new String[]{providerId, "confirmed"},
                COL_CREATED_AT + " DESC");
    }

    /** Bookings with a specific status for a user. */
    public List<Booking> getUserBookingsByStatus(String userId, String status) {
        return query(COL_USER_ID + "=? AND " + COL_STATUS + "=?",
                new String[]{userId, status},
                COL_CREATED_AT + " DESC");
    }

    /** Count of bookings with a given status for a user. */
    public int countUserBookingsByStatus(String userId, String status) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM " + TABLE_BOOKINGS +
                " WHERE " + COL_USER_ID + "=? AND " + COL_STATUS + "=?",
                new String[]{userId, status});
        int count = 0;
        if (c.moveToFirst()) count = c.getInt(0);
        c.close();
        return count;
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private List<Booking> query(String selection, String[] args, String orderBy) {
        List<Booking> list = new ArrayList<>();
        SQLiteDatabase db  = getReadableDatabase();
        Cursor c = db.query(TABLE_BOOKINGS, null, selection, args,
                null, null, orderBy);
        while (c.moveToNext()) list.add(fromCursor(c));
        c.close();
        return list;
    }

    private ContentValues toContentValues(Booking b) {
        ContentValues cv = new ContentValues();
        cv.put(COL_ID,            b.getBookingId());
        cv.put(COL_USER_ID,       b.getUserId()       != null ? b.getUserId()       : "");
        cv.put(COL_PROVIDER_ID,   b.getProviderId()   != null ? b.getProviderId()   : "");
        cv.put(COL_EQUIP_ID,      b.getEquipmentId()  != null ? b.getEquipmentId()  : "");
        cv.put(COL_EQUIP_NAME,    b.getEquipmentName()!= null ? b.getEquipmentName(): "");
        cv.put(COL_PROVIDER_NAME, b.getProviderName() != null ? b.getProviderName() : "");
        cv.put(COL_USER_EMAIL,    b.getUserEmail()     != null ? b.getUserEmail()    : "");
        cv.put(COL_PRICE_DAY,     b.getPricePerDay());
        cv.put(COL_START_DATE,    b.getBookingDate()  != null ? b.getBookingDate()  : "");
        cv.put(COL_END_DATE,      b.getEndDate()       != null ? b.getEndDate()      : "");
        cv.put(COL_NUM_DAYS,      b.getNumberOfDays());
        cv.put(COL_TOTAL,         b.getTotalAmount());
        cv.put(COL_STATUS,        b.getStatus()        != null ? b.getStatus()       : "pending");
        long ts = (b.getCreatedAt() != null) ? b.getCreatedAt().toDate().getTime() : 0L;
        cv.put(COL_CREATED_AT,    ts);
        cv.put(COL_DELIVERY_ADDR, b.getDeliveryAddress() != null ? b.getDeliveryAddress() : "");
        return cv;
    }

    private Booking fromCursor(Cursor c) {
        Booking b = new Booking();
        b.setBookingId   (c.getString(c.getColumnIndexOrThrow(COL_ID)));
        b.setUserId      (c.getString(c.getColumnIndexOrThrow(COL_USER_ID)));
        b.setProviderId  (c.getString(c.getColumnIndexOrThrow(COL_PROVIDER_ID)));
        b.setEquipmentId (c.getString(c.getColumnIndexOrThrow(COL_EQUIP_ID)));
        b.setEquipmentName(c.getString(c.getColumnIndexOrThrow(COL_EQUIP_NAME)));
        b.setProviderName(c.getString(c.getColumnIndexOrThrow(COL_PROVIDER_NAME)));
        b.setUserEmail   (c.getString(c.getColumnIndexOrThrow(COL_USER_EMAIL)));
        b.setPricePerDay (c.getDouble(c.getColumnIndexOrThrow(COL_PRICE_DAY)));
        b.setBookingDate (c.getString(c.getColumnIndexOrThrow(COL_START_DATE)));
        b.setEndDate     (c.getString(c.getColumnIndexOrThrow(COL_END_DATE)));
        b.setNumberOfDays(c.getInt   (c.getColumnIndexOrThrow(COL_NUM_DAYS)));
        b.setTotalAmount (c.getDouble(c.getColumnIndexOrThrow(COL_TOTAL)));
        b.setStatus      (c.getString(c.getColumnIndexOrThrow(COL_STATUS)));
        int daIdx = c.getColumnIndex(COL_DELIVERY_ADDR);
        if (daIdx != -1) b.setDeliveryAddress(c.getString(daIdx));
        return b;
    }
}

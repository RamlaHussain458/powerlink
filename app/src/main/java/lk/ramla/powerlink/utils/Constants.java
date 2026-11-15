package lk.ramla.powerlink.utils;

public class Constants {
    public static final String COLLECTION_USERS = "users";
    public static final String COLLECTION_PROVIDERS = "providers";
    public static final String COLLECTION_BOOKINGS = "bookings";
    public static final String COLLECTION_EQUIPMENT = "equipment";

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_APPROVED = "approved";
    public static final String STATUS_SUSPENDED = "suspended";

    public static final String ROLE_USER = "user";
    public static final String ROLE_PROVIDER = "provider";

    public static final double DELIVERY_FEE_THRESHOLD = 2000.0;
    public static final double DELIVERY_FEE = 350.0;

    public static final String BOOKING_PENDING = "pending";
    public static final String BOOKING_CONFIRMED = "confirmed";
    public static final String BOOKING_CANCELLED = "cancelled";
    public static final String BOOKING_COMPLETED = "completed";
    public static final String BOOKING_DELIVERED = "delivered";

    public static final String EXTRA_PROVIDER_ID = "extra_provider_id";
    public static final String EXTRA_EQUIPMENT_ID = "extra_equipment_id";
    public static final String EXTRA_BOOKING_ID = "extra_booking_id";

    public static final String EXTRA_EDIT_MODE = "extra_edit_mode";

    public static final String FIELD_FCM_TOKEN = "fcmToken";

    // Provider verification documents
    public static final String COLLECTION_VERIFICATION_DOCS = "documents";
    public static final String STORAGE_PROVIDER_DOCS = "provider_documents";
    public static final int MAX_VERIFICATION_DOCS = 5;
    public static final long MAX_VERIFICATION_DOC_BYTES = 5L * 1024 * 1024; // 5 MB each
}

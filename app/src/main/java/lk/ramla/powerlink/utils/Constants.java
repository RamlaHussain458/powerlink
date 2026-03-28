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

    /** Minimum order subtotal (LKR) below which a delivery fee is added. */
    public static final double DELIVERY_FEE_THRESHOLD = 2000.0;
    /** Flat delivery fee applied when order total is below the threshold. */
    public static final double DELIVERY_FEE           = 350.0;

    public static final String BOOKING_PENDING   = "pending";
    public static final String BOOKING_CONFIRMED = "confirmed";
    public static final String BOOKING_CANCELLED = "cancelled";
    public static final String BOOKING_COMPLETED = "completed";
    /** Provider tapped "Mark Delivered" — equipment is on its way to the user. */
    public static final String BOOKING_DELIVERED = "delivered";

    public static final String EXTRA_PROVIDER_ID  = "extra_provider_id";
    public static final String EXTRA_EQUIPMENT_ID = "extra_equipment_id";
    public static final String EXTRA_BOOKING_ID   = "extra_booking_id";

    /** Passed to AddEquipmentActivity to pre-fill fields for editing. */
    public static final String EXTRA_EDIT_MODE    = "extra_edit_mode";

    /** Firestore field name where the FCM device token is stored. */
    public static final String FIELD_FCM_TOKEN = "fcmToken";
}

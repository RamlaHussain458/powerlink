package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

/**
 * Provider model — updated to include map coordinates.
 *
 * NEW FIELDS (v2):
 *   latitude  – WGS-84 latitude of the provider's primary location
 *   longitude – WGS-84 longitude
 *   address   – Human-readable address string (reverse-geocoded or typed)
 *
 * The legacy `location` String field is kept for backward-compat
 * (existing Firestore docs without lat/lng still deserialise cleanly).
 * Over time `location` will be retired in favour of `address`.
 */
public class Provider {

    private String uid;
    private String name;
    private String email;
    private String phone;
    private String businessName;

    /** @deprecated Prefer {@link #address}. Kept for Firestore backward compat. */
    @Deprecated
    private String location;

    // ── Map coordinates ───────────────────────────────────────────────────
    private double latitude;   // 0.0 = not set
    private double longitude;  // 0.0 = not set
    private String address;    // reverse-geocoded or user-typed address

    private String    profileImageUrl;
    private String    status; // pending | approved | suspended
    private float     rating;
    private int       totalRatings;
    private Timestamp createdAt;

    // Required by Firestore deserialisation
    public Provider() {}

    /** Full constructor used when registering a new provider. */
    public Provider(String uid, String name, String email, String phone,
                    String businessName, String location, String profileImageUrl, String status) {
        this.uid              = uid;
        this.name             = name;
        this.email            = email;
        this.phone            = phone;
        this.businessName     = businessName;
        this.location         = location;
        this.address          = location; // mirror for backward compat
        this.profileImageUrl  = profileImageUrl;
        this.status           = status;
        this.rating           = 0f;
        this.totalRatings     = 0;
    }

    // ── Basic fields ──────────────────────────────────────────────────────

    public String getUid()            { return uid; }
    public void   setUid(String uid)  { this.uid = uid; }

    public String getName()              { return name; }
    public void   setName(String name)   { this.name = name; }

    public String getEmail()             { return email; }
    public void   setEmail(String email) { this.email = email; }

    public String getPhone()             { return phone; }
    public void   setPhone(String phone) { this.phone = phone; }

    public String getBusinessName()                   { return businessName; }
    public void   setBusinessName(String businessName){ this.businessName = businessName; }

    /** @deprecated Use {@link #getAddress()} */
    @Deprecated
    public String getLocation()              { return location; }
    @Deprecated
    public void   setLocation(String location) { this.location = location; }

    public String getProfileImageUrl()                      { return profileImageUrl; }
    public void   setProfileImageUrl(String profileImageUrl){ this.profileImageUrl = profileImageUrl; }

    public String getStatus()               { return status; }
    public void   setStatus(String status)  { this.status = status; }

    public float getRating()              { return rating; }
    public void  setRating(float rating)  { this.rating = rating; }

    public int  getTotalRatings()               { return totalRatings; }
    public void setTotalRatings(int totalRatings){ this.totalRatings = totalRatings; }

    public Timestamp getCreatedAt()               { return createdAt; }
    public void      setCreatedAt(Timestamp ts)   { this.createdAt = ts; }

    // ── Map coordinate getters / setters ──────────────────────────────────

    public double getLatitude()             { return latitude; }
    public void   setLatitude(double lat)   { this.latitude = lat; }

    public double getLongitude()            { return longitude; }
    public void   setLongitude(double lng)  { this.longitude = lng; }

    public String getAddress()                { return address; }
    public void   setAddress(String address)  {
        this.address  = address;
        this.location = address; // keep legacy field in sync
    }

    /** @return true if valid GPS coordinates are stored. */
    public boolean hasLocation() {
        return latitude != 0.0 || longitude != 0.0;
    }
}
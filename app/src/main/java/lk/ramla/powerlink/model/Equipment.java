package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

/**
 * Equipment model — updated to include per-item location coordinates.
 *
 * NEW FIELDS (v2):
 *   latitude   – WGS-84 latitude where this equipment is stored/available
 *   longitude  – WGS-84 longitude
 *   address    – Human-readable address for this equipment
 *
 * If latitude/longitude are both 0.0 the equipment inherits the provider's
 * location (handled in the UI layer).
 */
public class Equipment {

    private String    equipmentId;
    private String    providerId;
    private String    name;
    private String    type;
    private double    pricePerDay;
    private String    description;
    private String    imageUrl;
    private boolean   available;
    private Timestamp createdAt;

    // ── Per-equipment location (optional — falls back to provider location) ──
    private double latitude;   // 0.0 = inherit from provider
    private double longitude;  // 0.0 = inherit from provider
    private String address;    // human-readable address for this equipment

    public Equipment() {}

    public Equipment(String equipmentId, String providerId, String name, String type,
                     double pricePerDay, String description, String imageUrl, boolean available) {
        this.equipmentId = equipmentId;
        this.providerId  = providerId;
        this.name        = name;
        this.type        = type;
        this.pricePerDay = pricePerDay;
        this.description = description;
        this.imageUrl    = imageUrl;
        this.available   = available;
    }

    // ── Standard getters / setters ────────────────────────────────────────

    public String getEquipmentId()                 { return equipmentId; }
    public void   setEquipmentId(String id)        { this.equipmentId = id; }

    public String getProviderId()                  { return providerId; }
    public void   setProviderId(String id)         { this.providerId = id; }

    public String getName()                        { return name; }
    public void   setName(String name)             { this.name = name; }

    public String getType()                        { return type; }
    public void   setType(String type)             { this.type = type; }

    public double getPricePerDay()                 { return pricePerDay; }
    public void   setPricePerDay(double price)     { this.pricePerDay = price; }

    public String getDescription()                 { return description; }
    public void   setDescription(String desc)      { this.description = desc; }

    public String getImageUrl()                    { return imageUrl; }
    public void   setImageUrl(String url)          { this.imageUrl = url; }

    public boolean isAvailable()                   { return available; }
    public void    setAvailable(boolean available) { this.available = available; }

    public Timestamp getCreatedAt()                { return createdAt; }
    public void      setCreatedAt(Timestamp ts)    { this.createdAt = ts; }

    // ── Location getters / setters ────────────────────────────────────────

    public double getLatitude()             { return latitude; }
    public void   setLatitude(double lat)   { this.latitude = lat; }

    public double getLongitude()            { return longitude; }
    public void   setLongitude(double lng)  { this.longitude = lng; }

    public String getAddress()                { return address; }
    public void   setAddress(String address)  { this.address = address; }

    /** @return true if valid GPS coordinates are stored for this specific item. */
    public boolean hasOwnLocation() {
        return latitude != 0.0 || longitude != 0.0;
    }
}
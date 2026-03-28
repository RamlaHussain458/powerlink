package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

public class Booking {
    private String bookingId;
    private String userId;
    private String providerId;
    private String equipmentId;
    private String equipmentName;
    private String providerName;
    private String userEmail;
    private double pricePerDay;
    private String bookingDate;   // start date YYYY-MM-DD
    private String endDate;       // end date   YYYY-MM-DD (may be null on old records)
    private int    numberOfDays;  // 1..N  (may be 0 on old records — treat as 1)
    private double totalAmount;   // pricePerDay * numberOfDays + delivery
    private String status;        // pending, confirmed, cancelled, completed, delivered
    private Timestamp createdAt;

    // Denormalised delivery address — copied from BookingDetails.shippingAddress at checkout.
    // Stored as a single formatted string so ProviderBookingAdapter can open Google Maps
    // navigation without a second Firestore fetch.
    private String deliveryAddress; // e.g. "123 Main St, Colombo, 00100"

    public Booking() {}

    public Booking(String bookingId, String userId, String providerId, String equipmentId,
                   String equipmentName, String providerName, String userEmail,
                   double pricePerDay, String bookingDate, String status) {
        this.bookingId     = bookingId;
        this.userId        = userId;
        this.providerId    = providerId;
        this.equipmentId   = equipmentId;
        this.equipmentName = equipmentName;
        this.providerName  = providerName;
        this.userEmail     = userEmail;
        this.pricePerDay   = pricePerDay;
        this.bookingDate   = bookingDate;
        this.status        = status;
    }

    public String getBookingId()              { return bookingId; }
    public void   setBookingId(String v)      { this.bookingId = v; }

    public String getUserId()                 { return userId; }
    public void   setUserId(String v)         { this.userId = v; }

    public String getProviderId()             { return providerId; }
    public void   setProviderId(String v)     { this.providerId = v; }

    public String getEquipmentId()            { return equipmentId; }
    public void   setEquipmentId(String v)    { this.equipmentId = v; }

    public String getEquipmentName()          { return equipmentName; }
    public void   setEquipmentName(String v)  { this.equipmentName = v; }

    public String getProviderName()           { return providerName; }
    public void   setProviderName(String v)   { this.providerName = v; }

    public String getUserEmail()              { return userEmail; }
    public void   setUserEmail(String v)      { this.userEmail = v; }

    public double getPricePerDay()            { return pricePerDay; }
    public void   setPricePerDay(double v)    { this.pricePerDay = v; }

    public String getBookingDate()            { return bookingDate; }
    public void   setBookingDate(String v)    { this.bookingDate = v; }

    public String getEndDate()                { return endDate; }
    public void   setEndDate(String v)        { this.endDate = v; }

    public int    getNumberOfDays()           { return numberOfDays; }
    public void   setNumberOfDays(int v)      { this.numberOfDays = v; }

    public double getTotalAmount()            { return totalAmount; }
    public void   setTotalAmount(double v)    { this.totalAmount = v; }

    public String getStatus()                 { return status; }
    public void   setStatus(String v)         { this.status = v; }

    public Timestamp getCreatedAt()           { return createdAt; }
    public void      setCreatedAt(Timestamp v){ this.createdAt = v; }

    public String getDeliveryAddress()                  { return deliveryAddress; }
    public void   setDeliveryAddress(String v)          { this.deliveryAddress = v; }
}

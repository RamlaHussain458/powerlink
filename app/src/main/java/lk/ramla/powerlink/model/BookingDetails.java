package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

/**
 * Extended booking that carries payment + shipping/billing details.
 * Stored in Firestore under the "bookings" collection alongside Booking fields.
 */
public class BookingDetails {

    // ---- Core booking fields (mirrors Booking) ----
    private String bookingId;
    private String userId;
    private String providerId;
    private String equipmentId;
    private String equipmentName;
    private String providerName;
    private String userEmail;
    private double pricePerDay;
    private String bookingDate;   // start date (YYYY-MM-DD)
    private String endDate;       // inclusive end date (YYYY-MM-DD), equals bookingDate for 1 day
    private int    numberOfDays;  // 1..N
    private String status; // pending, confirmed, cancelled, completed
    private Timestamp createdAt;

    // ---- Payment fields ----
    private String paymentStatus;   // PAID | PENDING | FAILED
    private String paymentOrderId;  // PayHere order ID
    private double subtotal;        // pricePerDay * numberOfDays
    private double deliveryCharge;  // 0 when subtotal >= threshold, otherwise flat fee
    private double totalAmount;     // subtotal + deliveryCharge

    // ---- Address ----
    private Address shippingAddress;
    private Address billingAddress;  // null when same as shipping

    // Single-line formatted delivery address — denormalised for provider navigation.
    // Mirrors Booking.deliveryAddress so both collections stay in sync.
    private String deliveryAddress;

    public BookingDetails() {}

    // ---------- nested Address ----------
    public static class Address {
        private String name;
        private String email;
        private String contact;
        private String address1;
        private String address2;
        private String city;
        private String postcode;

        public Address() {}

        public Address(String name, String email, String contact,
                       String address1, String address2, String city, String postcode) {
            this.name = name;
            this.email = email;
            this.contact = contact;
            this.address1 = address1;
            this.address2 = address2;
            this.city = city;
            this.postcode = postcode;
        }

        public String getName()      { return name; }
        public String getEmail()     { return email; }
        public String getContact()   { return contact; }
        public String getAddress1()  { return address1; }
        public String getAddress2()  { return address2; }
        public String getCity()      { return city; }
        public String getPostcode()  { return postcode; }

        public void setName(String name)           { this.name = name; }
        public void setEmail(String email)         { this.email = email; }
        public void setContact(String contact)     { this.contact = contact; }
        public void setAddress1(String address1)   { this.address1 = address1; }
        public void setAddress2(String address2)   { this.address2 = address2; }
        public void setCity(String city)           { this.city = city; }
        public void setPostcode(String postcode)   { this.postcode = postcode; }
    }

    // ---------- getters / setters ----------
    public String getBookingId()            { return bookingId; }
    public void setBookingId(String v)      { this.bookingId = v; }

    public String getUserId()               { return userId; }
    public void setUserId(String v)         { this.userId = v; }

    public String getProviderId()           { return providerId; }
    public void setProviderId(String v)     { this.providerId = v; }

    public String getEquipmentId()          { return equipmentId; }
    public void setEquipmentId(String v)    { this.equipmentId = v; }

    public String getEquipmentName()        { return equipmentName; }
    public void setEquipmentName(String v)  { this.equipmentName = v; }

    public String getProviderName()         { return providerName; }
    public void setProviderName(String v)   { this.providerName = v; }

    public String getUserEmail()            { return userEmail; }
    public void setUserEmail(String v)      { this.userEmail = v; }

    public double getPricePerDay()          { return pricePerDay; }
    public void setPricePerDay(double v)    { this.pricePerDay = v; }

    public String getBookingDate()          { return bookingDate; }
    public void setBookingDate(String v)    { this.bookingDate = v; }

    public String getEndDate()              { return endDate; }
    public void setEndDate(String v)        { this.endDate = v; }

    public int getNumberOfDays()            { return numberOfDays; }
    public void setNumberOfDays(int v)      { this.numberOfDays = v; }

    public String getStatus()               { return status; }
    public void setStatus(String v)         { this.status = v; }

    public Timestamp getCreatedAt()         { return createdAt; }
    public void setCreatedAt(Timestamp v)   { this.createdAt = v; }

    public String getPaymentStatus()        { return paymentStatus; }
    public void setPaymentStatus(String v)  { this.paymentStatus = v; }

    public String getPaymentOrderId()       { return paymentOrderId; }
    public void setPaymentOrderId(String v) { this.paymentOrderId = v; }

    public double getSubtotal()             { return subtotal; }
    public void setSubtotal(double v)       { this.subtotal = v; }

    public double getDeliveryCharge()       { return deliveryCharge; }
    public void setDeliveryCharge(double v) { this.deliveryCharge = v; }

    public double getTotalAmount()          { return totalAmount; }
    public void setTotalAmount(double v)    { this.totalAmount = v; }

    public Address getShippingAddress()     { return shippingAddress; }
    public void setShippingAddress(Address v) { this.shippingAddress = v; }

    public Address getBillingAddress()      { return billingAddress; }
    public void setBillingAddress(Address v) { this.billingAddress = v; }

    public String getDeliveryAddress()         { return deliveryAddress; }
    public void   setDeliveryAddress(String v) { this.deliveryAddress = v; }
}

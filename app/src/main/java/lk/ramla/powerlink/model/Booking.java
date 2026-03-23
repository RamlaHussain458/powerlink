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
    private String bookingDate;
    private String status; // pending, confirmed, cancelled, completed
    private Timestamp createdAt;

    public Booking() {}

    public Booking(String bookingId, String userId, String providerId, String equipmentId,
                   String equipmentName, String providerName, String userEmail,
                   double pricePerDay, String bookingDate, String status) {
        this.bookingId = bookingId;
        this.userId = userId;
        this.providerId = providerId;
        this.equipmentId = equipmentId;
        this.equipmentName = equipmentName;
        this.providerName = providerName;
        this.userEmail = userEmail;
        this.pricePerDay = pricePerDay;
        this.bookingDate = bookingDate;
        this.status = status;
    }

    public String getBookingId() { return bookingId; }
    public void setBookingId(String bookingId) { this.bookingId = bookingId; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getProviderId() { return providerId; }
    public void setProviderId(String providerId) { this.providerId = providerId; }
    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }
    public String getEquipmentName() { return equipmentName; }
    public void setEquipmentName(String equipmentName) { this.equipmentName = equipmentName; }
    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }
    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }
    public double getPricePerDay() { return pricePerDay; }
    public void setPricePerDay(double pricePerDay) { this.pricePerDay = pricePerDay; }
    public String getBookingDate() { return bookingDate; }
    public void setBookingDate(String bookingDate) { this.bookingDate = bookingDate; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }
}

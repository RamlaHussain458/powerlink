package lk.ramla.powerlink.model;

import java.io.Serializable;

public class CartItem implements Serializable {

    private final Equipment equipment;
    private final String providerId;
    private final String providerName;
    private String bookingDate;
    private String endDate;
    private int numberOfDays;

    public CartItem(Equipment equipment, String providerId, String providerName) {
        this.equipment = equipment;
        this.providerId = providerId;
        this.providerName = providerName;
        this.bookingDate = "";
        this.endDate = "";
        this.numberOfDays = 1;
    }

    public double subtotal() {
        return equipment.getPricePerDay() * numberOfDays;
    }


    public void setDateRange(long startMs, long endMs) {
        java.text.SimpleDateFormat sdf =
                new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        this.bookingDate = sdf.format(new java.util.Date(startMs));
        this.endDate = sdf.format(new java.util.Date(endMs));
        long diffMs = endMs - startMs;
        this.numberOfDays = Math.max(1, (int) (diffMs / (1000L * 60 * 60 * 24)) + 1);
    }


    public Equipment getEquipment() {
        return equipment;
    }

    public String getProviderId() {
        return providerId;
    }

    public String getProviderName() {
        return providerName;
    }

    public String getBookingDate() {
        return bookingDate;
    }

    public String getEndDate() {
        return endDate;
    }

    public int getNumberOfDays() {
        return numberOfDays;
    }

    public void setBookingDate(String bookingDate) {
        this.bookingDate = bookingDate;
    }

    public void setEndDate(String endDate) {
        this.endDate = endDate;
    }

    public void setNumberOfDays(int days) {
        this.numberOfDays = Math.max(1, days);
    }
}

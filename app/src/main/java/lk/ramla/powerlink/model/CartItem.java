package lk.ramla.powerlink.model;

import java.io.Serializable;

/**
 * Represents a single item the user has added to their cart.
 * Serializable so it can be passed between activities via Intent.
 */
public class CartItem implements Serializable {

    private final Equipment equipment;
    private final String    providerId;
    private final String    providerName;
    private       String    bookingDate;   // "YYYY-MM-DD", set by user in cart
    private       int       quantity;      // 1 by default

    public CartItem(Equipment equipment, String providerId, String providerName) {
        this.equipment    = equipment;
        this.providerId   = providerId;
        this.providerName = providerName;
        this.bookingDate  = "";
        this.quantity     = 1;
    }

    // -------------------------------------------------------------------------
    // Derived helpers
    // -------------------------------------------------------------------------

    /** Total cost = pricePerDay × quantity */
    public double totalPrice() {
        return equipment.getPricePerDay() * quantity;
    }

    // -------------------------------------------------------------------------
    // Getters / setters
    // -------------------------------------------------------------------------

    public Equipment getEquipment()    { return equipment; }
    public String    getProviderId()   { return providerId; }
    public String    getProviderName() { return providerName; }
    public String    getBookingDate()  { return bookingDate; }
    public int       getQuantity()     { return quantity; }

    public void setBookingDate(String bookingDate) { this.bookingDate = bookingDate; }
    public void setQuantity(int quantity)          { this.quantity    = Math.max(1, quantity); }
}
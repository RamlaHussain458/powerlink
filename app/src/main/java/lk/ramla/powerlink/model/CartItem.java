package lk.ramla.powerlink.model;

import java.io.Serializable;

/**
 * Represents a single item the user has added to their cart.
 *
 * bookingDate  = start date "YYYY-MM-DD" (set by MaterialDatePicker range picker)
 * endDate      = end date   "YYYY-MM-DD" (set by MaterialDatePicker range picker)
 * numberOfDays = derived from the two dates; always >= 1
 */
public class CartItem implements Serializable {

    private final Equipment equipment;
    private final String    providerId;
    private final String    providerName;
    private       String    bookingDate;   // start date "YYYY-MM-DD"
    private       String    endDate;       // end date   "YYYY-MM-DD"
    private       int       numberOfDays;  // inclusive day count, min 1

    public CartItem(Equipment equipment, String providerId, String providerName) {
        this.equipment    = equipment;
        this.providerId   = providerId;
        this.providerName = providerName;
        this.bookingDate  = "";
        this.endDate      = "";
        this.numberOfDays = 1;
    }

    // ── Derived helpers ───────────────────────────────────────────────────

    /** Subtotal = pricePerDay × numberOfDays (delivery charge computed at cart level). */
    public double subtotal() {
        return equipment.getPricePerDay() * numberOfDays;
    }

    /**
     * Sets both dates and recomputes numberOfDays from the difference.
     * Call this from the MaterialDatePicker result instead of setting
     * bookingDate and numberOfDays separately.
     *
     * @param startMs  selection.first  — epoch millis (UTC midnight)
     * @param endMs    selection.second — epoch millis (UTC midnight)
     */
    public void setDateRange(long startMs, long endMs) {
        java.text.SimpleDateFormat sdf =
                new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        sdf.setTimeZone(java.util.TimeZone.getTimeZone("UTC")); // MaterialDatePicker uses UTC
        this.bookingDate  = sdf.format(new java.util.Date(startMs));
        this.endDate      = sdf.format(new java.util.Date(endMs));
        // inclusive day count: same day = 1, next day = 2, etc.
        long diffMs = endMs - startMs;
        this.numberOfDays = Math.max(1, (int)(diffMs / (1000L * 60 * 60 * 24)) + 1);
    }

    // ── Getters / setters ─────────────────────────────────────────────────

    public Equipment getEquipment()    { return equipment; }
    public String    getProviderId()   { return providerId; }
    public String    getProviderName() { return providerName; }
    public String    getBookingDate()  { return bookingDate; }
    public String    getEndDate()      { return endDate; }
    public int       getNumberOfDays() { return numberOfDays; }

    // Keep individual setters for back-compat with any other callers
    public void setBookingDate(String bookingDate)  { this.bookingDate  = bookingDate; }
    public void setEndDate(String endDate)          { this.endDate      = endDate; }
    public void setNumberOfDays(int days)           { this.numberOfDays = Math.max(1, days); }
}

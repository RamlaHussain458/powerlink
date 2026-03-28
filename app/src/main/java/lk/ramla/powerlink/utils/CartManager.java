package lk.ramla.powerlink.utils;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.model.CartItem;

/**
 * CartManager — singleton in-memory cart store.
 *
 * Grand total = sum of each item's (pricePerDay × numberOfDays) + one flat
 * delivery charge if that subtotal is below the threshold.
 * Delivery is charged once per order, not per item.
 */
public class CartManager {

    private static CartManager instance;

    private final List<CartItem> items = new ArrayList<>();

    public interface CartChangeListener {
        void onCartChanged(int itemCount);
    }

    private final List<CartChangeListener> listeners = new ArrayList<>();

    private CartManager() {}

    public static synchronized CartManager getInstance() {
        if (instance == null) instance = new CartManager();
        return instance;
    }

    // ── Listener management ───────────────────────────────────────────────

    public void addChangeListener(CartChangeListener listener) {
        if (!listeners.contains(listener)) listeners.add(listener);
    }

    public void removeChangeListener(CartChangeListener listener) {
        listeners.remove(listener);
    }

    private void notifyChanged() {
        int count = items.size();
        for (CartChangeListener l : listeners) l.onCartChanged(count);
    }

    // ── Cart operations ───────────────────────────────────────────────────

    /** Add an item. Returns false if the same equipment already exists. */
    public boolean addItem(CartItem item) {
        for (CartItem existing : items) {
            if (existing.getEquipment().getEquipmentId()
                    .equals(item.getEquipment().getEquipmentId())) {
                return false;
            }
        }
        items.add(item);
        notifyChanged();
        return true;
    }

    public void removeItem(int position) {
        if (position >= 0 && position < items.size()) {
            items.remove(position);
            notifyChanged();
        }
    }

    public void clear() {
        items.clear();
        notifyChanged();
    }

    // ── Queries ───────────────────────────────────────────────────────────

    public List<CartItem> getItems()  { return items; }
    public int  getItemCount()        { return items.size(); }
    public boolean isEmpty()          { return items.isEmpty(); }

    /**
     * Sum of all items' subtotals (pricePerDay × numberOfDays).
     * Does NOT include delivery charge — use grandTotal() for the payable amount.
     */
    public double itemsSubtotal() {
        double total = 0;
        for (CartItem item : items) total += item.subtotal();
        return total;
    }

    /**
     * Flat delivery charge: LKR 350 when itemsSubtotal < LKR 2000, else free.
     * Charged once per order regardless of number of items.
     */
    public double deliveryCharge() {
        return (itemsSubtotal() < Constants.DELIVERY_FEE_THRESHOLD)
                ? Constants.DELIVERY_FEE : 0.0;
    }

    /** Total amount the user will pay = itemsSubtotal + deliveryCharge. */
    public double grandTotal() {
        return itemsSubtotal() + deliveryCharge();
    }

    public boolean containsEquipment(String equipmentId) {
        for (CartItem item : items) {
            if (item.getEquipment().getEquipmentId().equals(equipmentId)) return true;
        }
        return false;
    }
}

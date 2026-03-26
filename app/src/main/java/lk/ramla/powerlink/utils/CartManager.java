package lk.ramla.powerlink.utils;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.model.CartItem;

/**
 * CartManager — singleton in-memory cart store.
 *
 * Keeps the list of CartItems across Activities for the lifetime of the
 * app process. Call CartManager.getInstance() from any context.
 *
 * Usage:
 *   CartManager.getInstance().addItem(cartItem);
 *   int count = CartManager.getInstance().getItemCount();
 *   CartManager.getInstance().clear();
 */
public class CartManager {

    private static CartManager instance;

    private final List<CartItem> items = new ArrayList<>();

    /** Listeners that are notified whenever the cart changes (add / remove / clear). */
    public interface CartChangeListener {
        void onCartChanged(int itemCount);
    }

    private final List<CartChangeListener> listeners = new ArrayList<>();

    private CartManager() {}

    public static synchronized CartManager getInstance() {
        if (instance == null) instance = new CartManager();
        return instance;
    }

    // -------------------------------------------------------------------------
    // Listener management
    // -------------------------------------------------------------------------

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

    // -------------------------------------------------------------------------
    // Cart operations
    // -------------------------------------------------------------------------

    /** Add an item. Returns false if the same equipment already exists in the cart. */
    public boolean addItem(CartItem item) {
        for (CartItem existing : items) {
            if (existing.getEquipment().getEquipmentId()
                    .equals(item.getEquipment().getEquipmentId())) {
                return false;   // already in cart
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

    // -------------------------------------------------------------------------
    // Queries
    // -------------------------------------------------------------------------

    public List<CartItem> getItems()    { return items; }
    public int  getItemCount()          { return items.size(); }
    public boolean isEmpty()            { return items.isEmpty(); }

    public double grandTotal() {
        double total = 0;
        for (CartItem item : items) total += item.totalPrice();
        return total;
    }

    public boolean containsEquipment(String equipmentId) {
        for (CartItem item : items) {
            if (item.getEquipment().getEquipmentId().equals(equipmentId)) return true;
        }
        return false;
    }
}
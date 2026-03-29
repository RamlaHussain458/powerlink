package lk.ramla.powerlink.utils;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.model.CartItem;


public class CartManager {

    private static CartManager instance;

    private final List<CartItem> items = new ArrayList<>();

    public interface CartChangeListener {
        void onCartChanged(int itemCount);
    }

    private final List<CartChangeListener> listeners = new ArrayList<>();

    private CartManager() {
    }

    public static synchronized CartManager getInstance() {
        if (instance == null) instance = new CartManager();
        return instance;
    }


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


    public List<CartItem> getItems() {
        return items;
    }

    public int getItemCount() {
        return items.size();
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }


    public double itemsSubtotal() {
        double total = 0;
        for (CartItem item : items) total += item.subtotal();
        return total;
    }

    public double deliveryCharge() {
        return (itemsSubtotal() < Constants.DELIVERY_FEE_THRESHOLD)
                ? Constants.DELIVERY_FEE : 0.0;
    }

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

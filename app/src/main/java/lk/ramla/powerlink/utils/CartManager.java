//package lk.ramla.powerlink.utils;
//
//import java.util.ArrayList;
//import java.util.List;
//
//import lk.ramla.powerlink.model.CartItem;
//
//
//public class CartManager {
//
//    private static CartManager instance;
//
//    private final List<CartItem> items = new ArrayList<>();
//
//    public interface CartChangeListener {
//        void onCartChanged(int itemCount);
//    }
//
//    private final List<CartChangeListener> listeners = new ArrayList<>();
//
//    private CartManager() {
//    }
//
//    public static synchronized CartManager getInstance() {
//        if (instance == null) instance = new CartManager();
//        return instance;
//    }
//
//
//    public void addChangeListener(CartChangeListener listener) {
//        if (!listeners.contains(listener)) listeners.add(listener);
//    }
//
//    public void removeChangeListener(CartChangeListener listener) {
//        listeners.remove(listener);
//    }
//
//    private void notifyChanged() {
//        int count = items.size();
//        for (CartChangeListener l : listeners) l.onCartChanged(count);
//    }
//
//
//    public boolean addItem(CartItem item) {
//        for (CartItem existing : items) {
//            if (existing.getEquipment().getEquipmentId()
//                    .equals(item.getEquipment().getEquipmentId())) {
//                return false;
//            }
//        }
//        items.add(item);
//        notifyChanged();
//        return true;
//    }
//
//    public void removeItem(int position) {
//        if (position >= 0 && position < items.size()) {
//            items.remove(position);
//            notifyChanged();
//        }
//    }
//
//    public void clear() {
//        items.clear();
//        notifyChanged();
//    }
//
//
//    public List<CartItem> getItems() {
//        return items;
//    }
//
//    public int getItemCount() {
//        return items.size();
//    }
//
//    public boolean isEmpty() {
//        return items.isEmpty();
//    }
//
//
//    public double itemsSubtotal() {
//        double total = 0;
//        for (CartItem item : items) total += item.subtotal();
//        return total;
//    }
//
//    public double deliveryCharge() {
//        return (itemsSubtotal() < Constants.DELIVERY_FEE_THRESHOLD)
//                ? Constants.DELIVERY_FEE : 0.0;
//    }
//
//    public double grandTotal() {
//        return itemsSubtotal() + deliveryCharge();
//    }
//
//    public boolean containsEquipment(String equipmentId) {
//        for (CartItem item : items) {
//            if (item.getEquipment().getEquipmentId().equals(equipmentId)) return true;
//        }
//        return false;
//    }
//}

package lk.ramla.powerlink.utils;

import android.util.Log;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import lk.ramla.powerlink.model.CartItem;
import lk.ramla.powerlink.model.Equipment;


public class CartManager {

    private static final String TAG = "CartManager";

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
        saveToFirestore();
        return true;
    }

    public void removeItem(int position) {
        if (position >= 0 && position < items.size()) {
            items.remove(position);
            notifyChanged();
            saveToFirestore();
        }
    }

    public void clear() {
        items.clear();
        notifyChanged();
        saveToFirestore();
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

    public void saveToFirestore() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        String uid = user.getUid();

        db.collection("users").document(uid).collection("cart")
                .get()
                .addOnSuccessListener(snapshot -> {
                    for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                        doc.getReference().delete();
                    }
                    for (CartItem item : new ArrayList<>(items)) {
                        Equipment eq = item.getEquipment();

                        Map<String, Object> eqMap = new HashMap<>();
                        eqMap.put("equipmentId", eq.getEquipmentId());
                        eqMap.put("providerId", eq.getProviderId());
                        eqMap.put("name", eq.getName());
                        eqMap.put("type", eq.getType());
                        eqMap.put("pricePerDay", eq.getPricePerDay());
                        eqMap.put("description", eq.getDescription() != null ? eq.getDescription() : "");
                        eqMap.put("imageUrl", eq.getImageUrl() != null ? eq.getImageUrl() : "");
                        eqMap.put("available", eq.isAvailable());

                        Map<String, Object> data = new HashMap<>();
                        data.put("equipment", eqMap);
                        data.put("providerId", item.getProviderId());
                        data.put("providerName", item.getProviderName());
                        data.put("bookingDate", item.getBookingDate());
                        data.put("endDate", item.getEndDate());
                        data.put("numberOfDays", item.getNumberOfDays());

                        db.collection("users").document(uid)
                                .collection("cart").document(eq.getEquipmentId())
                                .set(data)
                                .addOnFailureListener(e ->
                                        Log.e(TAG, "Failed to save cart item: " + eq.getName(), e));
                    }
                })
                .addOnFailureListener(e -> Log.e(TAG, "Failed to fetch cart for save", e));
    }

    public void loadFromFirestore(Runnable onDone) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (onDone != null) onDone.run();
            return;
        }

        FirebaseFirestore.getInstance()
                .collection("users").document(user.getUid()).collection("cart")
                .get()
                .addOnSuccessListener(snapshot -> {
                    items.clear();
                    for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot.getDocuments()) {
                        try {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> eqMap =
                                    (Map<String, Object>) doc.get("equipment");
                            if (eqMap == null) continue;

                            Equipment eq = new Equipment(
                                    (String) eqMap.get("equipmentId"),
                                    (String) eqMap.get("providerId"),
                                    (String) eqMap.get("name"),
                                    (String) eqMap.get("type"),
                                    eqMap.get("pricePerDay") != null
                                            ? ((Number) eqMap.get("pricePerDay")).doubleValue() : 0.0,
                                    (String) eqMap.get("description"),
                                    (String) eqMap.get("imageUrl"),
                                    Boolean.TRUE.equals(eqMap.get("available"))
                            );

                            CartItem item = new CartItem(
                                    eq,
                                    doc.getString("providerId") != null ? doc.getString("providerId") : "",
                                    doc.getString("providerName") != null ? doc.getString("providerName") : ""
                            );

                            String bookingDate = doc.getString("bookingDate");
                            String endDate = doc.getString("endDate");
                            Long numberOfDays = doc.getLong("numberOfDays");

                            item.setBookingDate(bookingDate != null ? bookingDate : "");
                            item.setEndDate(endDate != null ? endDate : "");
                            if (numberOfDays != null) item.setNumberOfDays(numberOfDays.intValue());

                            items.add(item);

                        } catch (Exception e) {
                            Log.e(TAG, "Failed to deserialize cart item: " + doc.getId(), e);
                        }
                    }
                    notifyChanged();
                    if (onDone != null) onDone.run();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to load cart from Firestore", e);
                    if (onDone != null) onDone.run();
                });
    }
}
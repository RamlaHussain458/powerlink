package lk.ramla.powerlink.repository;

import androidx.lifecycle.MutableLiveData;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.utils.Resource;

import java.util.ArrayList;
import java.util.List;

public class ProviderRepository {

    private static ProviderRepository instance;
    private final FirebaseFirestore db;

    private ProviderRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public static synchronized ProviderRepository getInstance() {
        if (instance == null) instance = new ProviderRepository();
        return instance;
    }

    public void getApprovedProviders(MutableLiveData<Resource<List<Provider>>> result) {
        db.collection("providers")
                .whereEqualTo("status", "approved")
                .get()
                .addOnSuccessListener(query -> {
                    List<Provider> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        Provider p = doc.toObject(Provider.class);
                        list.add(p);
                    }
                    result.setValue(Resource.success(list));
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void getProviderById(String uid, MutableLiveData<Resource<Provider>> result) {
        db.collection("providers").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Provider p = doc.toObject(Provider.class);
                        result.setValue(Resource.success(p));
                    } else {
                        result.setValue(Resource.error("Provider not found", null));
                    }
                })
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }

    public void updateProviderProfile(String uid, String name, String businessName, String location,
                                      MutableLiveData<Resource<Boolean>> result) {
        db.collection("providers").document(uid)
                .update("name", name, "businessName", businessName, "location", location)
                .addOnSuccessListener(unused -> result.setValue(Resource.success(true)))
                .addOnFailureListener(e -> result.setValue(Resource.error(e.getMessage(), null)));
    }
}

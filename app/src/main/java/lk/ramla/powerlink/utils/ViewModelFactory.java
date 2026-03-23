package lk.ramla.powerlink.utils;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;

/**
 * Fix #11: ViewModelFactory was defined but never used — all activities were calling
 * new ViewModelProvider(this).get(...) which uses the default factory. Since all ViewModels
 * extend AndroidViewModel, the default factory actually works fine. However, having an
 * explicit factory is the correct pattern for future-proofing (e.g. injecting repositories).
 *
 * This factory is now used via ViewModelFactory.forActivity(activity) or
 * ViewModelFactory.forFragment(fragment) helper methods.
 *
 * Note: the previous singleton pattern on the factory itself was wrong — the factory
 * is stateless per-creation and should not be cached as a singleton.
 */
public class ViewModelFactory implements ViewModelProvider.Factory {

    private final Application application;

    public ViewModelFactory(Application application) {
        this.application = application;
    }

    @NonNull
    @Override
    @SuppressWarnings("unchecked")
    public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(AuthViewModel.class))
            return (T) new AuthViewModel(application);
        if (modelClass.isAssignableFrom(EquipmentViewModel.class))
            return (T) new EquipmentViewModel(application);
        if (modelClass.isAssignableFrom(BookingViewModel.class))
            return (T) new BookingViewModel(application);
        if (modelClass.isAssignableFrom(ProviderViewModel.class))
            return (T) new ProviderViewModel(application);
        throw new IllegalArgumentException("Unknown ViewModel class: " + modelClass.getName());
    }

    /** Convenience: obtain factory from any Activity. */
    public static ViewModelFactory from(@NonNull android.app.Activity activity) {
        return new ViewModelFactory((Application) activity.getApplicationContext());
    }

    /** Convenience: obtain factory from any Fragment. */
    public static ViewModelFactory from(@NonNull androidx.fragment.app.Fragment fragment) {
        return new ViewModelFactory((Application) fragment.requireActivity().getApplicationContext());
    }
}


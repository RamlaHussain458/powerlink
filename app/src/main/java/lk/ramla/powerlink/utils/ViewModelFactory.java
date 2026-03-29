package lk.ramla.powerlink.utils;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;
import lk.ramla.powerlink.viewmodel.EquipmentViewModel;
import lk.ramla.powerlink.viewmodel.ProviderViewModel;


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

    public static ViewModelFactory from(@NonNull android.app.Activity activity) {
        return new ViewModelFactory((Application) activity.getApplicationContext());
    }

    public static ViewModelFactory from(@NonNull androidx.fragment.app.Fragment fragment) {
        return new ViewModelFactory((Application) fragment.requireActivity().getApplicationContext());
    }
}


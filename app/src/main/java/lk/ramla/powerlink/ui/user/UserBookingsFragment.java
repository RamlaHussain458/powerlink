package lk.ramla.powerlink.ui.user;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import lk.ramla.powerlink.adapter.BookingAdapter;
import lk.ramla.powerlink.databinding.FragmentUserBookingsBinding;
import lk.ramla.powerlink.viewmodel.AuthViewModel;
import lk.ramla.powerlink.viewmodel.BookingViewModel;


public class UserBookingsFragment extends Fragment {

    private FragmentUserBookingsBinding binding;
    private BookingViewModel bookingViewModel;
    private AuthViewModel authViewModel;
    private BookingAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentUserBookingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        bookingViewModel = new ViewModelProvider(requireActivity()).get(BookingViewModel.class);
        authViewModel = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        adapter = new BookingAdapter();
        binding.rvBookings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookings.setAdapter(adapter);

        String uid = authViewModel.getCurrentUser().getUid();

        bookingViewModel.loadUserBookings(uid);

        bookingViewModel.userBookings.observe(getViewLifecycleOwner(), resource -> {
            if (resource == null) return;

            if (resource.isLoading()) {
                binding.progressBar.setVisibility(View.VISIBLE);
                return;
            }
            binding.progressBar.setVisibility(View.GONE);

            if (resource.isSuccess()) {
                boolean empty = resource.data == null || resource.data.isEmpty();
                if (resource.data != null) {
                    adapter.submitBookings(resource.data);
                }
                // show the whole "No bookings yet" block, not just its text
                binding.layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            } else if (resource.isError()) {
                android.widget.Toast.makeText(requireContext(),
                        "Could not load bookings: " + resource.message,
                        android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
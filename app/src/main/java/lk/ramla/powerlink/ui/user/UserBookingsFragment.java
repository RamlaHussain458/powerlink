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

/**
 * UserBookingsFragment — NO structural changes required.
 *
 * Why bookings now appear instantly:
 *   BookingViewModel.loadUserBookings() calls BookingRepository.listenUserBookings()
 *   which uses addSnapshotListener() instead of .get(). Firestore pushes any new
 *   booking document to this fragment in real-time, so the RecyclerView updates the
 *   moment BookingCheckoutActivity writes to Firestore — no re-login needed.
 *
 * The only change vs the original: ViewModel scope is now the Activity, not the
 * Fragment, so the same real-time listener survives tab switches without restarting.
 */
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

        // Scope ViewModel to the Activity so the listener isn't destroyed on tab switches
        bookingViewModel = new ViewModelProvider(requireActivity()).get(BookingViewModel.class);
        authViewModel    = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        adapter = new BookingAdapter();
        binding.rvBookings.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvBookings.setAdapter(adapter);

        String uid = authViewModel.getCurrentUser().getUid();

        // This now registers a real-time Firestore listener — updates arrive automatically
        bookingViewModel.loadUserBookings(uid);

        bookingViewModel.userBookings.observe(getViewLifecycleOwner(), resource -> {
            binding.progressBar.setVisibility(View.GONE);
            if (resource.isSuccess()) {
                adapter.submitList(resource.data);
                binding.tvEmpty.setVisibility(
                        resource.data.isEmpty() ? View.VISIBLE : View.GONE);
            }
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

package lk.ramla.powerlink.ui.user;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.bumptech.glide.Glide;
import lk.ramla.powerlink.R;
import lk.ramla.powerlink.databinding.FragmentUserProfileBinding;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

public class UserProfileFragment extends Fragment {

    private FragmentUserProfileBinding binding;
    private AuthViewModel authViewModel;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentUserProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        authViewModel = new ViewModelProvider(requireActivity()).get(AuthViewModel.class);

        String uid = authViewModel.getCurrentUser().getUid();
        authViewModel.fetchUserData(uid);

        authViewModel.userData.observe(getViewLifecycleOwner(), resource -> {
            if (resource.isSuccess() && resource.data != null) {
                binding.tvName.setText(resource.data.getName());
                binding.tvEmail.setText(resource.data.getEmail());
                binding.tvPhone.setText(resource.data.getPhone());
                if (resource.data.getProfileImageUrl() != null && !resource.data.getProfileImageUrl().isEmpty()) {
                    Glide.with(this).load(resource.data.getProfileImageUrl())
                            .placeholder(R.drawable.ic_account_circle).into(binding.ivProfile);
                }
            }
        });

        binding.btnLogout.setOnClickListener(v -> {
            authViewModel.logout();
            Intent intent = new Intent(requireActivity(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}

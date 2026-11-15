package lk.ramla.powerlink.ui.common;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModelProvider;

import com.google.firebase.auth.FirebaseUser;

import java.util.ArrayList;
import java.util.List;

import lk.ramla.powerlink.databinding.ActivityPendingApprovalBinding;
import lk.ramla.powerlink.model.Provider;
import lk.ramla.powerlink.repository.ProviderRepository;
import lk.ramla.powerlink.ui.auth.LoginActivity;
import lk.ramla.powerlink.utils.Constants;
import lk.ramla.powerlink.utils.DocumentUploader;
import lk.ramla.powerlink.utils.PLToast;
import lk.ramla.powerlink.utils.Resource;
import lk.ramla.powerlink.viewmodel.AuthViewModel;

public class PendingApprovalActivity extends AppCompatActivity {

    private ActivityPendingApprovalBinding binding;
    private AuthViewModel authViewModel;

    private int existingDocCount = 0;
    private final MutableLiveData<Resource<Boolean>> uploadResult = new MutableLiveData<>();

    private final ActivityResultLauncher<String[]> docPicker =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                uploadDocuments(uris);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityPendingApprovalBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        authViewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        binding.btnLogout.setOnClickListener(v -> {
            authViewModel.logout();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        binding.btnUploadDocs.setOnClickListener(v -> {
            if (existingDocCount >= Constants.MAX_VERIFICATION_DOCS) {
                PLToast.show(this, "You have already submitted the maximum number of documents.",
                        PLToast.SHORT);
                return;
            }
            docPicker.launch(new String[]{"image/*", "application/pdf"});
        });

        uploadResult.observe(this, resource -> {
            if (resource == null || resource.isLoading()) return;
            binding.progressDocs.setVisibility(View.GONE);
            binding.btnUploadDocs.setEnabled(true);
            if (resource.isSuccess()) {
                PLToast.show(this, "Documents submitted for review.", PLToast.LONG);
                loadDocumentStatus();
            } else if (resource.isError()) {
                PLToast.show(this, resource.message, PLToast.LONG);
            }
        });

        authViewModel.providerData.observe(this, resource -> {
            if (resource == null || !resource.isSuccess() || resource.data == null) return;
            Provider p = resource.data;
            existingDocCount = p.getDocumentCount();
            binding.tvDocsStatus.setVisibility(View.VISIBLE);
            binding.btnUploadDocs.setVisibility(View.VISIBLE);
            if (p.isDocumentsSubmitted() && existingDocCount > 0) {
                binding.tvDocsStatus.setText(existingDocCount + " verification document"
                        + (existingDocCount == 1 ? "" : "s") + " submitted. An admin will review them.");
                binding.btnUploadDocs.setText("Add more documents");
            } else {
                binding.tvDocsStatus.setText(
                        "No verification documents yet. Upload proof of your business so an admin can approve you.");
                binding.btnUploadDocs.setText("Upload verification documents");
            }
        });

        loadDocumentStatus();
    }

    private void loadDocumentStatus() {
        FirebaseUser user = authViewModel.getCurrentUser();
        if (user != null) authViewModel.fetchProviderData(user.getUid());
    }

    private void uploadDocuments(List<Uri> uris) {
        FirebaseUser user = authViewModel.getCurrentUser();
        if (user == null) return;

        List<Uri> valid = new ArrayList<>();
        int room = Constants.MAX_VERIFICATION_DOCS - existingDocCount;
        for (Uri uri : uris) {
            if (valid.size() >= room) {
                PLToast.show(this, "Only " + Constants.MAX_VERIFICATION_DOCS
                        + " documents allowed in total.", PLToast.SHORT);
                break;
            }
            DocumentUploader.FileInfo info = DocumentUploader.getFileInfo(this, uri);
            if (info.size > Constants.MAX_VERIFICATION_DOC_BYTES) {
                PLToast.show(this, "\"" + info.name + "\" is larger than 5 MB and was skipped.",
                        PLToast.SHORT);
                continue;
            }
            valid.add(uri);
        }
        if (valid.isEmpty()) return;

        binding.progressDocs.setVisibility(View.VISIBLE);
        binding.btnUploadDocs.setEnabled(false);
        ProviderRepository.getInstance(this)
                .addVerificationDocuments(this, user.getUid(), valid, uploadResult);
    }
}

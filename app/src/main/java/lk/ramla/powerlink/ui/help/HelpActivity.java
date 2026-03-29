package lk.ramla.powerlink.ui.help;

import android.annotation.SuppressLint;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.WindowCompat;

import lk.ramla.powerlink.databinding.ActivityHelpBinding;

/**
 * HelpActivity — Help & Support Center
 *
 * Opens the hosted PowerLink help page in a WebView.
 * Replace HELP_URL with your actual hosted help page URL
 * (Firebase Hosting, Notion, GitHub Pages, etc.)
 *
 * Entry points:
 *   • Settings screen → "Help & Support" row
 *   • Both drawer menus (user + provider) → "Help & Support" item
 */
public class HelpActivity extends AppCompatActivity {

    /** Replace this with your real hosted help page URL */
    private static final String HELP_URL = "https://powerlink-faq.vercel.app/";

    private ActivityHelpBinding binding;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        binding = ActivityHelpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Help & Support");
        }

        setupWebView();
        binding.webView.loadUrl(HELP_URL);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings settings = binding.webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setSupportZoom(false);

        // Show progress bar while loading
        binding.webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                binding.progressBar.setProgress(newProgress);
                if (newProgress == 100) {
                    binding.progressBar.setVisibility(View.GONE);
                    binding.errorLayout.setVisibility(View.GONE);
                } else {
                    binding.progressBar.setVisibility(View.VISIBLE);
                }
            }
        });

        binding.webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                binding.progressBar.setVisibility(View.GONE);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request,
                                        WebResourceError error) {
                // Only show error for the main page, not sub-resources
                if (request.isForMainFrame()) {
                    binding.webView.setVisibility(View.GONE);
                    binding.errorLayout.setVisibility(View.VISIBLE);
                    binding.progressBar.setVisibility(View.GONE);
                }
            }
        });

        // Retry button
        binding.btnRetry.setOnClickListener(v -> {
            binding.webView.setVisibility(View.VISIBLE);
            binding.errorLayout.setVisibility(View.GONE);
            binding.webView.reload();
        });
    }

    @Override
    public void onBackPressed() {
        // Navigate back within WebView history before closing the activity
        if (binding.webView.canGoBack()) {
            binding.webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }
}

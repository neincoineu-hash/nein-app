package eu.neincoin.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Message;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

public final class WebActivity extends BaseActivity {
    static final String EXTRA_URL = "web-url";
    private WebView webView;
    private ProgressBar progress;
    private TextView error;
    private String url;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        url = savedInstanceState == null ? getIntent().getStringExtra(EXTRA_URL)
                : savedInstanceState.getString("url");
        if (!BrowserPolicy.isSafeHttpUrl(url)) {
            finish();
            return;
        }
        ThemeStore.applyWindow(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ThemeStore.background(this));
        LinearLayout content = AppUi.vertical(this);
        content.setFitsSystemWindows(true);
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout top = AppUi.horizontal(this);
        ImageButton back = AppUi.iconButton(this, R.drawable.ic_back, getString(R.string.back));
        back.setOnClickListener(view -> onBackPressed());
        top.addView(back);
        TextView title = AppUi.heading(this, getString(R.string.app_name));
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(top, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 56)));
        webView = new WebView(this);
        configureWebView(title);
        content.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        content.addView(progress, new LinearLayout.LayoutParams(-1, AppUi.dp(this, 3)));
        error = AppUi.text(this, LanguageStore.text(this, LanguageStore.ERROR), 16, ThemeStore.muted(this));
        error.setGravity(Gravity.CENTER);
        error.setVisibility(View.GONE);
        root.addView(error, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) webView.loadUrl(url);
    }

    private void configureWebView(TextView title) {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setSafeBrowsingEnabled(true);
        settings.setGeolocationEnabled(false);
        settings.setSupportMultipleWindows(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView view, String pageTitle) {
                String host = BrowserPolicy.host(view.getUrl());
                title.setText(host.isEmpty() ? getString(R.string.app_name) : host);
            }

            @Override public void onProgressChanged(WebView view, int newProgress) {
                progress.setProgress(newProgress);
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override public boolean onCreateWindow(WebView view, boolean isDialog,
                                                     boolean isUserGesture, Message resultMsg) {
                WebView popup = new WebView(WebActivity.this);
                popup.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(WebView popupView,
                                                                       WebResourceRequest request) {
                        return openPopup(popupView, request.getUrl().toString());
                    }

                    @Override public boolean shouldOverrideUrlLoading(WebView popupView, String popupUrl) {
                        return openPopup(popupView, popupUrl);
                    }
                });
                ((WebView.WebViewTransport) resultMsg.obj).setWebView(popup);
                resultMsg.sendToTarget();
                return true;
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openInternal(request.getUrl().toString());
            }

            @Override public boolean shouldOverrideUrlLoading(WebView view, String target) {
                return openInternal(target);
            }

            @Override public void onPageStarted(WebView view, String target, Bitmap favicon) {
                url = target;
                String host = BrowserPolicy.host(target);
                title.setText(host.isEmpty() ? getString(R.string.app_name) : host);
                error.setVisibility(View.GONE);
                webView.setVisibility(View.VISIBLE);
            }

            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError failure) {
                if (request.isForMainFrame()) {
                    webView.setVisibility(View.GONE);
                    progress.setVisibility(View.GONE);
                    error.setVisibility(View.VISIBLE);
                }
            }
        });
        webView.setDownloadListener((target, agent, disposition, mime, length) -> openInternal(target));
    }

    private boolean openPopup(WebView popup, String target) {
        popup.destroy();
        if ("about:blank".equals(target)) return true;
        if (!openInternal(target)) webView.loadUrl(target);
        return true;
    }

    private boolean openInternal(String target) {
        if (LinkOpener.opensDedicatedActivity(target)) {
            LinkOpener.open(this, target);
            return true;
        }
        if (BrowserPolicy.isSafeHttpUrl(target)) return false;
        if (BrowserPolicy.isAllowedExternalScheme(target)) showExternalDialog(target);
        else showHttpBlocked();
        return true;
    }

    private void showHttpBlocked() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.app_name))
                .setMessage(LanguageStore.text(this, LanguageStore.BROWSER_HTTP_BLOCKED))
                .setPositiveButton(LanguageStore.text(this, LanguageStore.CANCEL), null)
                .show();
    }

    private void showExternalDialog(String target) {
        String scheme = android.net.Uri.parse(target).getScheme();
        String message = String.format(java.util.Locale.ROOT,
                LanguageStore.text(this, LanguageStore.BROWSER_EXTERNAL_MESSAGE), scheme);
        new AlertDialog.Builder(this)
                .setTitle(LanguageStore.text(this, LanguageStore.BROWSER_EXTERNAL_TITLE))
                .setMessage(message)
                .setNegativeButton(LanguageStore.text(this, LanguageStore.CANCEL), null)
                .setPositiveButton(LanguageStore.text(this, LanguageStore.BROWSER_OPEN_EXTERNAL),
                        (dialog, which) -> openExternal(target))
                .show();
    }

    private void openExternal(String target) {
        try {
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse(target)));
        } catch (Exception error) {
            this.error.setText(LanguageStore.text(this, LanguageStore.ERROR));
            this.error.setVisibility(View.VISIBLE);
        }
    }

    @Override public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putString("url", url);
        webView.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override protected void onDestroy() {
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}

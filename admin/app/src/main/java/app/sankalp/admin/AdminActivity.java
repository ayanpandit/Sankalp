package app.sankalp.admin;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.IOException;
import java.util.Collections;

public final class AdminActivity extends Activity {
    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private FrameLayout root;
    private WebView page;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        page = new WebView(this);
        page.setImportantForAutofill(WebView.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings settings = page.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        page.setWebChromeClient(new WebChromeClient());
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if ("https".equals(url.getScheme()) && url.getAuthority().matches("api[.][a-z0-9.-]+[.]neon[.]tech")
                        && "/sql".equals(url.getPath())) return null;
                String path = url.getPath();
                if (url.toString().equals(ORIGIN + path) && path.matches("/(admin|landscape[.]jpg|assets/[a-zA-Z0-9_-]+[.](css|js))")) {
                    String asset = path.equals("/admin") ? "index.html" : path.substring(1);
                    String type = asset.endsWith(".js") ? "text/javascript" : asset.endsWith(".css")
                            ? "text/css" : asset.endsWith(".jpg") ? "image/jpeg" : "text/html";
                    try {
                        return new WebResourceResponse(type, "UTF-8", 200, "OK",
                            Collections.singletonMap("Content-Security-Policy",
                                "default-src 'self'; connect-src https://*.neon.tech; base-uri 'none'; form-action 'none'; frame-src 'none'"),
                            getAssets().open(asset));
                    } catch (IOException ignored) { }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", null, null);
            }
        });
        root.addView(page);
        page.loadUrl(ORIGIN + "/admin");
    }

    @Override protected void onStop() {
        root.removeView(page);
        page.destroy();
        page = null;
        super.onStop();
    }
}

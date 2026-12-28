package app.sankalp.admin;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.FrameLayout;
import java.io.IOException;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class AdminActivity extends Activity {
    private static final String ORIGIN = "https://appassets.androidplatform.net";
    private FrameLayout root;
    private WebView page;
    private WebMessagePort channel;
    private ExecutorService worker;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        worker = Executors.newSingleThreadExecutor();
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

            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                if (view == page) closeChannel();
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (view == page && channel == null && url.equals(ORIGIN + "/admin")) openChannel();
            }

            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                String path = url.getPath();
                if (url.toString().equals(ORIGIN + path) && path.matches("/(admin|landscape[.]jpg|assets/[a-zA-Z0-9_-]+[.](css|js))")) {
                    String asset = path.equals("/admin") ? "index.html" : path.substring(1);
                    String type = asset.endsWith(".js") ? "text/javascript" : asset.endsWith(".css")
                            ? "text/css" : asset.endsWith(".jpg") ? "image/jpeg" : "text/html";
                    try {
                        return new WebResourceResponse(type, "UTF-8", 200, "OK",
                            Collections.singletonMap("Content-Security-Policy",
                                "default-src 'self'; connect-src 'none'; object-src 'none'; worker-src 'none'; base-uri 'none'; form-action 'none'; frame-src 'none'"),
                            getAssets().open(asset));
                    } catch (IOException ignored) { }
                }
                return new WebResourceResponse("text/plain", "UTF-8", 403, "Forbidden", null, null);
            }
        });
        root.addView(page);
        page.loadUrl(ORIGIN + "/admin");
    }

    private void openChannel() {
        AdminClient client = new AdminClient(getAssets());
        WebMessagePort[] ports = page.createWebMessageChannel();
        WebMessagePort current = ports[0];
        channel = current;
        current.setWebMessageCallback(new WebMessagePort.WebMessageCallback() {
            @Override public void onMessage(WebMessagePort port, WebMessage message) {
                if (current != channel) return;
                worker.execute(() -> {
                    String reply = client.reply(message.getData());
                    runOnUiThread(() -> {
                        if (current == channel) current.postMessage(new WebMessage(reply));
                    });
                });
            }
        });
        page.postWebMessage(new WebMessage("sankalp-admin", new WebMessagePort[]{ports[1]}), Uri.parse(ORIGIN));
    }

    private void closeChannel() {
        if (channel != null) channel.close();
        channel = null;
    }

    @Override protected void onStop() {
        closeChannel();
        worker.shutdownNow();
        root.removeView(page);
        page.destroy();
        page = null;
        super.onStop();
    }
}

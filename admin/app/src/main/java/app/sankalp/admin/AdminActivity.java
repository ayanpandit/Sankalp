package app.sankalp.admin;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.*;

public final class AdminActivity extends Activity {
    private static final String USB = "http://127.0.0.1:4180";
    private LinearLayout layout;
    private EditText host;
    private TextView hint;
    private Button connect;
    private WebView console;
    private final Runnable timeout = () -> fail("Connection timed out.");

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setFitsSystemWindows(true);
        setContentView(layout);
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int gap = (int)(24 * getResources().getDisplayMetrics().density);
        form.setPadding(gap, gap * 2, gap, gap);
        layout.addView(form);
        TextView heading = new TextView(this);
        heading.setText("Sankalp Admin");
        heading.setTextSize(28);
        form.addView(heading);
        host = new EditText(this);
        host.setHint("HTTPS server address");
        host.setSingleLine();
        host.setText(getPreferences(0).getString("server", BuildConfig.ORIGIN));
        form.addView(host);
        hint = new TextView(this);
        hint.setText("Connect to the same Wi-Fi as your Mac. Use the Admin address printed by npm start.");
        form.addView(hint);
        connect = new Button(this);
        connect.setText("Open secure console");
        form.addView(connect);
        connect.setOnClickListener(v -> open());
    }

    private void open() {
        String origin = host.getText().toString().trim().replaceFirst("/+$","");
        if (!origin.equals(USB) && !origin.matches("https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?")) {
            host.setError("Enter the HTTPS address from your server");
            return;
        }
        connect.setEnabled(false);
        host.setEnabled(false);
        hint.setText("Connecting to " + origin + "…");
        WebView page = new WebView(this);
        console = page;
        page.setVisibility(View.INVISIBLE);
        layout.addView(page, -1, -1);
        page.getSettings().setJavaScriptEnabled(true);
        page.getSettings().setAllowFileAccess(false);
        page.getSettings().setAllowContentAccess(false);
        page.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
        page.setWebChromeClient(new WebChromeClient());
        page.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (view == console && request.isForMainFrame()) fail(error.getDescription().toString());
            }
            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                if (view == console && request.isForMainFrame()) fail("Server returned " + response.getStatusCode());
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !request.getUrl().toString().equals(origin + "/admin");
            }
            @Override public void onPageFinished(WebView view, String url) {
                if (view != console || !url.equals(origin + "/admin")) return;
                view.evaluateJavascript("!!document.querySelector('input[name=secret]')", ready -> {
                    if (view != console || layout.getChildAt(0).getVisibility() == View.GONE) return;
                    if (!"true".equals(ready)) {
                        fail("Console did not load. Update Android System WebView.");
                        return;
                    }
                    layout.removeCallbacks(timeout);
                    getPreferences(0).edit().putString("server", origin).apply();
                    layout.getChildAt(0).setVisibility(View.GONE);
                    view.setVisibility(View.VISIBLE);
                });
            }
        });
        layout.postDelayed(timeout, 15000);
        page.loadUrl(origin + "/admin");
    }

    private void fail(String reason) {
        closePage();
        layout.getChildAt(0).setVisibility(View.VISIBLE);
        host.setEnabled(true);
        connect.setEnabled(true);
        connect.setText("Try again");
        hint.setText(reason + "\nStart the server with npm start in web on the Mac. Check Wi-Fi, the printed address and firewall access.");
    }

    private void closePage() {
        layout.removeCallbacks(timeout);
        if (console == null) return;
        WebView page = console;
        console = null;
        layout.removeView(page);
        page.destroy();
    }

    @Override protected void onDestroy() {
        closePage();
        super.onDestroy();
    }
}

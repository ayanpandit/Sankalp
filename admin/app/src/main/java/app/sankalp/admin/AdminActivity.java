package app.sankalp.admin;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.view.WindowManager;
import android.webkit.*;
import android.widget.*;

public final class AdminActivity extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setFitsSystemWindows(true);
        layout.setPadding(48,96,48,24);
        TextView heading = new TextView(this);
        heading.setText("Sankalp Admin");
        heading.setTextSize(28);
        layout.addView(heading);
        EditText host = new EditText(this);
        host.setHint("HTTPS server address");
        host.setSingleLine();
        host.setText(getPreferences(0).getString("origin","http://127.0.0.1:4180"));
        layout.addView(host);
        TextView hint = new TextView(this);
        hint.setText("Use your trusted server, or connect to a running local server over USB.");
        layout.addView(hint);
        Button connect = new Button(this);
        connect.setText("Open secure console");
        layout.addView(connect);
        setContentView(layout);
        connect.setOnClickListener(v -> {
            String origin = host.getText().toString().trim().replaceFirst("/+$","");
            Uri uri = Uri.parse(origin);
            if (!origin.equals("http://127.0.0.1:4180") &&
                (!origin.matches("https://[a-zA-Z0-9.-]+(:[0-9]+)?") || uri.getHost()==null)) {
                host.setError("Enter your trusted HTTPS origin");
                return;
            }
            getPreferences(0).edit().putString("origin",origin).apply();
            WebView console = new WebView(this);
            console.getSettings().setJavaScriptEnabled(true);
            console.getSettings().setAllowFileAccess(false);
            console.getSettings().setAllowContentAccess(false);
            console.getSettings().setCacheMode(WebSettings.LOAD_NO_CACHE);
            console.setWebChromeClient(new WebChromeClient());
            console.setWebViewClient(new WebViewClient(){
                @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    if (!request.isForMainFrame()) return;
                    layout.removeAllViews();
                    layout.setPadding(48,96,48,24);
                    layout.addView(heading);
                    layout.addView(host);
                    hint.setText("Server unavailable. Check the address, connection and server, then try again.");
                    layout.addView(hint);
                    layout.addView(connect);
                    view.destroy();
                }
                @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){
                    return !request.getUrl().toString().equals(origin+"/admin");
                }
            });
            layout.removeAllViews();
            layout.setPadding(0,0,0,0);
            layout.addView(console);
            console.loadUrl(origin+"/admin");
        });
    }
}

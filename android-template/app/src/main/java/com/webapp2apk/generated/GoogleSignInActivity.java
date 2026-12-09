package com.webapp2apk.generated;

import android.annotation.SuppressLint;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

/**
 * "YouTube sign-in" (opened from Settings). Shows Google's OWN sign-in page, with the person's email
 * already filled in. The password and any 2-step check are typed on Google's page - this app never sees
 * or stores them. The resulting Google login is kept in the app's cookie jar, which is the same one the
 * site uses, so YouTube players embedded in the site see a signed-in person and stop asking
 * "Sign in to confirm you're not a bot".
 *
 * This is a separate, plain WebView on purpose: none of the app's JavaScript bridges (credentials,
 * share, QR, ...) are attached to it, so Google's pages cannot reach them.
 */
public class GoogleSignInActivity extends AppCompatActivity {
    static final String EXTRA_EMAIL = "google_signin_email";

    private WebView web;

    @SuppressLint({"SetJavaScriptEnabled"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String email = getIntent() != null ? getIntent().getStringExtra(EXTRA_EMAIL) : null;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        Button done = new Button(this);
        done.setText("Done / close");
        done.setOnClickListener(v -> finishWithFlush(false));
        root.addView(done, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        web = new WebView(this);
        root.addView(web, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSupportMultipleWindows(false);
        try {
            String ua = s.getUserAgentString();
            if (ua != null) s.setUserAgentString(ua.replace("; wv)", ")").replace(" Version/4.0", ""));
        } catch (Throwable ignored) { }
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(s, java.util.Collections.<String>emptySet());
            }
        } catch (Throwable ignored) { }

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                // Google sends the person to YouTube once the sign-in is complete.
                try {
                    Uri u = Uri.parse(url);
                    String h = u.getHost() == null ? "" : u.getHost().toLowerCase();
                    boolean onYoutube = h.equals("youtube.com") || h.endsWith(".youtube.com");
                    if (onYoutube && cm.getCookie("https://www.youtube.com") != null
                            && cm.getCookie("https://www.youtube.com").contains("SID")) {
                        finishWithFlush(true);
                    }
                } catch (Throwable ignored) { }
            }
        });

        String hint = email == null ? "" : Uri.encode(email.trim());
        String url = "https://accounts.google.com/ServiceLogin?service=youtube&hl=en"
                + "&continue=" + Uri.encode("https://www.youtube.com/")
                + (hint.isEmpty() ? "" : "&Email=" + hint + "&login_hint=" + hint);
        web.loadUrl(url);
    }

    private void finishWithFlush(boolean signedIn) {
        try { CookieManager.getInstance().flush(); } catch (Throwable ignored) { }
        if (signedIn) {
            Toast.makeText(this, "Signed in. Videos should play now.", Toast.LENGTH_LONG).show();
        }
        finish();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            try { ((ViewGroup) web.getParent()).removeView(web); web.destroy(); } catch (Throwable ignored) { }
        }
        super.onDestroy();
    }
}

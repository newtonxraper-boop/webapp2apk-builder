package com.webapp2apk.generated;

import android.net.Uri;
import android.os.Bundle;
import android.content.Intent;

import androidx.appcompat.app.AppCompatActivity;
import androidx.browser.trusted.TwaLauncher;

/**
 * "Chrome mode": shows the site full screen inside this app, but rendered by the real Chrome
 * (a Trusted Web Activity) instead of Android WebView, so YouTube and Google treat it like Chrome.
 * If the site has not published its assetlinks.json for this app yet, Chrome falls back to a
 * Chrome Custom Tab (same Chrome engine and sign-in, with a small address bar on top).
 */
public class ChromeHostActivity extends AppCompatActivity {
    static final String EXTRA_URL = "chrome_mode_url";

    private TwaLauncher launcher;
    private boolean launched = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String url = getIntent() != null ? getIntent().getStringExtra(EXTRA_URL) : null;
        if (url == null || url.isEmpty()) { finish(); return; }
        Uri uri = Uri.parse(url);
        try {
            launcher = new TwaLauncher(this);
            launcher.launch(uri);
            launched = true;
        } catch (Throwable t) {
            if (!CustomTabsHelper.open(this, uri, CustomTabsHelper.resolveToolbarColor(this))) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (Exception ignored) { }
                finish();
                return;
            }
            launched = true;
        }
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        // Back from the Chrome screen (the person closed the app's page): leave the app.
        if (launched) finish();
    }

    @Override
    protected void onDestroy() {
        if (launcher != null) {
            try { launcher.destroy(); } catch (Throwable ignored) { }
        }
        super.onDestroy();
    }
}

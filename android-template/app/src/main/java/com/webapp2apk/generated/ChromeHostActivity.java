package com.webapp2apk.generated;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/**
 * "Chrome mode": shows the site full screen inside this app, rendered by the real Chrome
 * (a Trusted Web Activity) instead of Android WebView, so YouTube and Google treat it like Chrome.
 * If the site has not published its assetlinks.json for this app yet, Chrome shows it as a
 * Chrome Custom Tab (same Chrome engine and sign-in, with a small address bar on top).
 * The androidbrowserhelper TwaLauncher is called by reflection so the build never depends on its exact signature.
 */
public class ChromeHostActivity extends Activity {
    static final String EXTRA_URL = "chrome_mode_url";

    private Object launcher;
    private boolean launched = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String url = getIntent() != null ? getIntent().getStringExtra(EXTRA_URL) : null;
        if (url == null || url.isEmpty()) { finish(); return; }
        Uri uri = Uri.parse(url);
        try {
            Class<?> c = Class.forName("com.google.androidbrowserhelper.trusted.TwaLauncher");
            launcher = c.getConstructor(android.content.Context.class).newInstance(this);
            c.getMethod("launch", Uri.class).invoke(launcher, uri);
            launched = true;
        } catch (Throwable t) {
            launcher = null;
            if (CustomTabsHelper.open(this, uri, CustomTabsHelper.resolveToolbarColor(this))) {
                launched = true;
            } else {
                try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (Exception ignored) { }
                finish();
            }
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
            try { launcher.getClass().getMethod("destroy").invoke(launcher); } catch (Throwable ignored) { }
        }
        super.onDestroy();
    }
}

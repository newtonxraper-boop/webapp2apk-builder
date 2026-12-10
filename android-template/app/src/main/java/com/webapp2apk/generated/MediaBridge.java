package com.webapp2apk.generated;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import org.json.JSONObject;

import java.lang.ref.WeakReference;

/**
 * Exposed to the page as window.AndroidMedia. This is what lets a web music
 * player keep playing after the person leaves the app or locks the screen.
 *
 *   AndroidMedia.setMeta("Song title", "Artist", "https://.../cover.jpg", 215)  // duration in seconds, 0 if unknown
 *   AndroidMedia.setPlaying(true)      // a song is playing now
 *   AndroidMedia.setPlaying(false)     // paused / stopped
 *   AndroidMedia.setPosition(215, 42)  // duration, position in seconds (lock-screen seek bar)
 *   AndroidMedia.clear()               // remove the notification and end the session
 *
 * Buttons on the notification / lock screen / headset call back into the page:
 *   window.__tbNative('play' | 'pause' | 'next' | 'prev' | 'seek', seconds)
 *
 * While a session exists, MainActivity does NOT pause the WebView when the
 * app goes to the background, which is what normally silences the page.
 */
final class MediaBridge {

    private static volatile boolean sessionActive = false;
    private static WeakReference<WebView> webViewRef = new WeakReference<>(null);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final Context appContext;

    MediaBridge(Context context, WebView webView) {
        this.appContext = context.getApplicationContext();
        webViewRef = new WeakReference<>(webView);
    }

    /* ------------ used by MainActivity / the service ------------ */

    /** True while a song session is alive: MainActivity keeps the WebView running. */
    static boolean isSessionActive() { return sessionActive; }

    /** The app came to the front. If the song is paused there is no reason to keep a notification. */
    static void onAppVisible(Context c) {
        if (sessionActive && !MediaPlaybackService.isPlaying()) {
            sessionActive = false;
            MediaPlaybackService.send(c, MediaPlaybackService.ACTION_CLEAR, null);
        }
    }

    /** Called from MainActivity.onDestroy: the page is gone, so the music is gone too. */
    static void shutdown(Context c) {
        sessionActive = false;
        MediaPlaybackService.send(c, MediaPlaybackService.ACTION_CLEAR, null);
    }

    /** Called by the service when the notification was swiped away or closed. */
    static void markInactive() { sessionActive = false; }

    /** Called by the service when a notification / lock-screen / headset button is pressed. */
    static void dispatch(final String action, final double value) {
        MAIN.post(() -> {
            WebView w = webViewRef.get();
            if (w == null) return;
            try {
                w.evaluateJavascript("window.__tbNative&&window.__tbNative('" + action + "'," + value + ")", null);
            } catch (Exception ignored) { }
        });
    }

    /* ------------ called from the page ------------ */

    @JavascriptInterface
    public void setMeta(String title, String artist, String artUrl, double durationSec) {
        try {
            JSONObject o = new JSONObject();
            o.put("title", title == null ? "" : title);
            o.put("artist", artist == null ? "" : artist);
            o.put("art", artUrl == null ? "" : artUrl);
            o.put("dur", (long) (Math.max(0, durationSec) * 1000));
            MediaPlaybackService.send(appContext, MediaPlaybackService.ACTION_META, o.toString());
        } catch (Exception ignored) { }
    }

    @JavascriptInterface
    public void setPlaying(boolean playing) {
        if (playing) {
            sessionActive = true;
            MediaPlaybackService.send(appContext, MediaPlaybackService.ACTION_PLAY_STATE, "1");
        } else if (sessionActive) {
            if (MainActivity.getActiveInstance() != null) {
                // Paused with the app on screen: no notification needed.
                sessionActive = false;
                MediaPlaybackService.send(appContext, MediaPlaybackService.ACTION_CLEAR, null);
            } else {
                // Paused from the notification / lock screen: keep it so Play still works.
                MediaPlaybackService.send(appContext, MediaPlaybackService.ACTION_PLAY_STATE, "0");
            }
        }
    }

    @JavascriptInterface
    public void setPosition(double durationSec, double positionSec) {
        MediaPlaybackService.updatePosition((long) (durationSec * 1000), (long) (positionSec * 1000));
    }

    @JavascriptInterface
    public void clear() {
        sessionActive = false;
        MediaPlaybackService.send(appContext, MediaPlaybackService.ACTION_CLEAR, null);
    }

    @JavascriptInterface
    public boolean isAvailable() { return true; }

    /** True while a song session is alive (used by the visibility script that runs inside YouTube frames). */
    @JavascriptInterface
    public boolean isActive() { return sessionActive; }

    /**
     * Fallback for sites whose player refuses to run inside a WebView: opens this app's own site in Chrome mode (Trusted Web
     * Activity). Only an https address on the app's own host is accepted.
     */
    @JavascriptInterface
    public void openInChrome(String url) {
        try {
            android.net.Uri t = android.net.Uri.parse(url);
            android.net.Uri home = android.net.Uri.parse(App.appConfig.optString("app_url", ""));
            if (t.getScheme() == null || !"https".equalsIgnoreCase(t.getScheme())) return;
            if (home.getHost() == null || !home.getHost().equalsIgnoreCase(t.getHost())) return;
            android.content.Intent i = new android.content.Intent(appContext, ChromeHostActivity.class);
            i.putExtra(ChromeHostActivity.EXTRA_URL, t.toString());
            i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
            appContext.startActivity(i);
        } catch (Exception ignored) { }
    }
}

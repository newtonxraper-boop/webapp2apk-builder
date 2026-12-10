package com.webapp2apk.generated;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.webkit.WebView;

/**
 * A WebView that keeps believing it is on screen while music is playing, also when you leave the app or the screen turns off.
 * Without this the page is marked "hidden" and the embedded YouTube player (and Chromium itself) pauses the song.
 * Outside a music session it behaves exactly like a normal WebView.
 */
public class KeepAliveWebView extends WebView {
    public KeepAliveWebView(Context c) { super(c); }
    public KeepAliveWebView(Context c, AttributeSet a) { super(c, a); }
    public KeepAliveWebView(Context c, AttributeSet a, int d) { super(c, a, d); }

    private static boolean music() { return MediaBridge.isSessionActive(); }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        // When the app leaves the screen Android reports the window as GONE (not just INVISIBLE). While music plays, every one of
        // those reports is turned into VISIBLE, otherwise Chromium hides the page and the YouTube player pauses itself.
        if (music()) visibility = View.VISIBLE;
        super.onWindowVisibilityChanged(visibility);
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        if (music()) visibility = View.VISIBLE;
        super.onVisibilityChanged(changedView, visibility);
    }

    @Override
    public void onScreenStateChanged(int screenState) {
        if (music()) screenState = View.SCREEN_STATE_ON;   // screen off: still behave as if it were on
        super.onScreenStateChanged(screenState);
    }

    /**
     * Runs at the start of every YouTube frame (the player is a cross-origin iframe, so the page itself cannot reach it):
     * while a song session is active the player is told "document.hidden = false / visible" and never hears "visibilitychange".
     */
    private static final String FRAME_JS =
        "(function(){try{"
        + "var on=function(){try{return !!(window.AndroidMedia&&window.AndroidMedia.isActive&&window.AndroidMedia.isActive());}catch(e){return false;}};"
        + "var P=Document.prototype,dh=Object.getOwnPropertyDescriptor(P,'hidden'),dv=Object.getOwnPropertyDescriptor(P,'visibilityState');"
        + "if(!dh||!dv)return;"
        + "Object.defineProperty(document,'hidden',{configurable:true,get:function(){return on()?false:dh.get.call(document);}});"
        + "Object.defineProperty(document,'visibilityState',{configurable:true,get:function(){return on()?'visible':dv.get.call(document);}});"
        + "document.addEventListener('visibilitychange',function(e){if(on())e.stopImmediatePropagation();},true);"
        + "}catch(e){}})();";

    static void installFrameScript(WebView w) {
        try {
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                java.util.Set<String> origins = new java.util.HashSet<>();
                origins.add("https://www.youtube.com");
                origins.add("https://www.youtube-nocookie.com");
                androidx.webkit.WebViewCompat.addDocumentStartJavaScript(w, FRAME_JS, origins);
            }
        } catch (Throwable ignored) { }
    }
}

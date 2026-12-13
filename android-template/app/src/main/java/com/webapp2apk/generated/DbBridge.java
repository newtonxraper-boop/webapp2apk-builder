package com.webapp2apk.generated;

import android.app.Activity;
import android.content.Context;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Iterator;

/**
 * window.AndroidDB - the pages stored in the app talk to the site's database through this.
 *
 * The pages cannot run PHP, so their data comes from the site's app_db.php (which includes db.php). kn_db.js (loaded by the
 * pages) does the reading and writing; this bridge gives it the parts only the app can do:
 *
 *   AndroidDB.queueWrite(name, fieldsJson, id)  save a write that could not reach the server; the app's background queue
 *                                               sends it as soon as internet returns, with the person's login, once only (id)
 *   AndroidDB.syncNow("callbackName")           refresh page code + datasets now, then call window.callbackName()
 *   AndroidDB.cached("set")                     the stored copy of a dataset as JSON text ("" if none)
 *   AndroidDB.status()                          JSON: pages stored, datasets stored, last sync times, writes waiting
 *
 * Stored datasets live in appdata/data/&lt;set&gt;.json, so a page can also read them with AndroidStorage.readText().
 */
final class DbBridge {

    private final Activity activity;
    private final WebView webView;
    private final String homeUrl;

    DbBridge(Activity activity, WebView webView, String homeUrl) {
        this.activity = activity;
        this.webView = webView;
        this.homeUrl = homeUrl == null ? "" : homeUrl.replace("#chrome", "");
    }

    @android.webkit.JavascriptInterface
    public boolean queueWrite(String name, String fieldsJson, String id) {
        try {
            if (name == null || !name.matches("[A-Za-z0-9_.-]{1,60}")) return false;
            JSONObject in = new JSONObject(fieldsJson == null || fieldsJson.isEmpty() ? "{}" : fieldsJson);
            JSONArray fields = new JSONArray();
            fields.put(field("name", name));
            Iterator<String> it = in.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (!k.matches("[A-Za-z0-9_]{1,40}") || k.equals("name")) continue;
                Object v = in.get(k);
                if (v == JSONObject.NULL || v instanceof JSONObject || v instanceof JSONArray) continue;
                String s = String.valueOf(v);
                if (s.length() > 4000) s = s.substring(0, 4000);
                fields.put(field(k, s));
            }
            JSONObject headers = new JSONObject();
            headers.put("X-App-DB", "bg");                       // a background send never extends the session timeout
            if (id != null && id.matches("[A-Za-z0-9._-]{1,64}")) headers.put("X-KN-Id", id);   // the server applies one id once

            JSONObject q = new JSONObject();
            q.put("url", AppDbSync.endpoint(homeUrl));
            q.put("method", "POST");
            q.put("enctype", "application/x-www-form-urlencoded");
            q.put("fields", fields);
            q.put("headers", headers);
            q.put("ts", System.currentTimeMillis());
            OfflineQueueSync.queueSubmission(activity, q.toString());
            OfflineQueueWorker.scheduleIfNeeded(activity.getApplicationContext());
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @android.webkit.JavascriptInterface
    public void syncNow(final String callbackName) {
        final Context app = activity.getApplicationContext();
        final String ua = webView.getSettings().getUserAgentString();
        new Thread(() -> {
            AppDbSync.runAll(app, homeUrl, ua, null, true);
            if (callbackName != null && callbackName.matches("[A-Za-z_$][A-Za-z0-9_$.]*")) {
                final String js = "try{window." + callbackName + "&&window." + callbackName + "()}catch(e){}";
                activity.runOnUiThread(() -> webView.evaluateJavascript(js, null));
            }
        }).start();
    }

    @android.webkit.JavascriptInterface
    public String cached(String set) {
        try {
            if (set == null || !set.matches("[A-Za-z0-9_.-]{1,80}")) return "";
            File f = new File(new File(StorageBridge.rootDir(activity), "data"), set + ".json");
            if (!f.isFile()) return "";
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    @android.webkit.JavascriptInterface
    public String status() {
        return AppDbSync.status(activity);
    }

    private static JSONObject field(String key, String value) throws Exception {
        JSONObject f = new JSONObject();
        f.put("type", "text");
        f.put("key", key);
        f.put("value", value);
        return f;
    }
}

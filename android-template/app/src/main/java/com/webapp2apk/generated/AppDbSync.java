package com.webapp2apk.generated;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.CookieManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Iterator;

/**
 * Keeps the site's page CODE and its database DATA on the phone, as if both had been built into the app.
 *
 *  1. Page code - asks the site's app_db.php?action=pages for every page and a short VERSION of its code. A page is
 *     downloaded again only when its version changed (or its saved copy is missing), and is written into
 *     appdata/pages/ exactly like PageKeeper does, so MainActivity serves it from the phone. Pages the site no longer
 *     lists are deleted. appdata/pages/_versions.json remembers what is stored.
 *
 *  2. Data - asks app_db.php?action=bundle (app_db.php includes the site's db.php) for the datasets the signed-in person
 *     may read, and writes each one to appdata/data/&lt;set&gt;.json. The stored pages read these files (kn_db.js) so they fill
 *     instantly and work offline. Only datasets whose content changed are downloaded again.
 *
 * Every request is a background request (header X-App-DB: bg): it never extends the person's session timeout.
 * Works for any site that has app_db.php; a site without it is simply skipped.
 */
final class AppDbSync {

    private static final String PREFS = "appdb";
    private static final long MIN_GAP_MS = 60_000;
    private static final int MAX_JSON = 6 * 1024 * 1024;

    private static volatile boolean running = false;
    private static volatile long lastRun = 0;

    private AppDbSync() {}

    // ---------------------------------------------------------------- addresses

    private static String dirOf(String homeUrl) {
        Uri home = Uri.parse(homeUrl.replace("#chrome", ""));
        String p = home.getPath() == null ? "/" : home.getPath();
        return p.substring(0, p.lastIndexOf('/') + 1);
    }

    private static String originOf(String homeUrl) {
        Uri home = Uri.parse(homeUrl.replace("#chrome", ""));
        return home.getScheme() + "://" + home.getAuthority();
    }

    /** https://site/dir/app_db.php */
    static String endpoint(String homeUrl) {
        return originOf(homeUrl) + dirOf(homeUrl) + "app_db.php";
    }

    // ---------------------------------------------------------------- tiny helpers

    private static File root(Context c) { return StorageBridge.rootDir(c); }

    private static JSONObject getJson(String url, String ua) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(25000);
            c.setRequestProperty("X-App-DB", "bg");
            c.setRequestProperty("Accept", "application/json");
            if (ua != null) c.setRequestProperty("User-Agent", ua);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
            int code = c.getResponseCode();
            InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in == null) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream i = in) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = i.read(buf)) > 0) {
                    bo.write(buf, 0, n);
                    if (bo.size() > MAX_JSON) return null;
                }
            }
            return new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        } catch (Throwable t) {
            return null;                      // offline, not JSON (e.g. a login page), or the site has no app_db.php
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static JSONObject readJson(File f) {
        try {
            if (!f.isFile()) return null;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            return new JSONObject(new String(bo.toByteArray(), "UTF-8"));
        } catch (Throwable t) {
            return null;
        }
    }

    /** Whole file in one go (temp file + rename) so a half-written file can never be read by a page. */
    private static void writeAtomic(File target, byte[] bytes) throws Exception {
        File dir = target.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(dir, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(bytes);
            out.getFD().sync();
        }
        if (target.exists()) target.delete();
        tmp.renameTo(target);
    }

    private static boolean safeName(String n) {
        return n != null && n.matches("[A-Za-z0-9_.-]{1,80}") && !n.contains("..");
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- 1. page code

    interface Progress { void onProgress(int done, int total); }

    /**
     * Version-aware page sync. Returns false when the site has no usable app_db.php (the caller then falls back to the
     * older files.php method); true when the manifest was read, even if a few pages could not be downloaded.
     */
    static boolean syncPages(Context ctx, String homeUrl, String ua, AssetCache assets, boolean force,
                             Progress progress, int[] savedOut) {
        final Context app = ctx.getApplicationContext();
        JSONObject m = getJson(endpoint(homeUrl) + "?action=pages", ua);
        if (m == null || !m.optBoolean("ok")) return false;
        JSONArray pages = m.optJSONArray("pages");
        if (pages == null) return false;

        String shared = m.optString("shared", "");
        File vf = new File(root(app), "pages/_versions.json");
        JSONObject old = readJson(vf);
        if (old == null) old = new JSONObject();
        boolean sharedChanged = !shared.equals(old.optString("shared", ""));
        JSONObject oldPages = old.optJSONObject("pages");
        if (oldPages == null) oldPages = new JSONObject();
        JSONObject newPages = new JSONObject();

        String dir = dirOf(homeUrl), origin = originOf(homeUrl);
        int total = Math.min(pages.length(), 300), saved = 0;
        java.util.HashSet<String> listed = new java.util.HashSet<>();
        try {
            for (int i = 0; i < total; i++) {
                JSONObject p = pages.optJSONObject(i);
                String name = p == null ? "" : p.optString("name", "");
                String v = p == null ? "" : p.optString("v", "");
                if (name.isEmpty() || name.contains("/") || name.contains("..") || name.contains("?")) { if (progress != null) progress.onProgress(i + 1, total); continue; }
                listed.add(name);
                File snap = new File(root(app), PageKeeper.keyFor(dir + name).replace(".html", ".snap.html"));
                boolean need = force || sharedChanged || !v.equals(oldPages.optString(name, "")) || !snap.isFile();
                if (need) {
                    boolean ok = false;
                    try { ok = PageKeeper.save(app, origin + dir + name, dir + name, ua, assets); } catch (Throwable ignored) { }
                    if (ok) { newPages.put(name, v); saved++; }
                    try { Thread.sleep(100); } catch (InterruptedException e) { break; }
                } else {
                    newPages.put(name, v);                                   // code unchanged: nothing to download
                }
                if (progress != null) progress.onProgress(i + 1, total);
            }
            // pages the site no longer has: remove their stored copies
            Iterator<String> it = oldPages.keys();
            while (it.hasNext()) {
                String gone = it.next();
                if (listed.contains(gone) || !safeName(gone)) continue;
                File html = new File(root(app), PageKeeper.keyFor(dir + gone));
                html.delete();
                new File(html.getPath().replace(".html", ".snap.html")).delete();
            }
            JSONObject out = new JSONObject();
            out.put("shared", shared);
            out.put("pages", newPages);
            out.put("at", System.currentTimeMillis());
            writeAtomic(vf, out.toString().getBytes("UTF-8"));
            prefs(app).edit().putLong("last_pages", System.currentTimeMillis()).putInt("pages_count", newPages.length()).apply();
        } catch (Throwable ignored) { }
        if (savedOut != null && savedOut.length > 0) savedOut[0] = saved;
        return true;
    }

    private static volatile JSONObject lastManifest;
    private static volatile long lastManifestAt = 0;

    /**
     * Update check for ONE page, run when the person leaves it: compares the site's current code version of that page with
     * the stored one and downloads it again only if it changed (or is missing). A site without app_db.php (or a page the
     * site does not list) falls back to the older PageKeeper refresh.
     */
    static boolean checkPage(Context ctx, String homeUrl, String ua, AssetCache assets, String pageUrl) {
        final Context app = ctx.getApplicationContext();
        try {
            Uri u = Uri.parse(pageUrl);
            String path = u.getPath() == null || u.getPath().isEmpty() ? "/" : u.getPath();
            String name = path.substring(path.lastIndexOf('/') + 1);
            JSONObject m;
            long now = System.currentTimeMillis();
            if (lastManifest != null && now - lastManifestAt < 20_000) m = lastManifest;
            else {
                m = getJson(endpoint(homeUrl) + "?action=pages", ua);
                if (m != null && m.optBoolean("ok")) { lastManifest = m; lastManifestAt = now; }
            }
            JSONObject entry = null;
            if (m != null && m.optBoolean("ok") && !name.isEmpty()) {
                JSONArray pages = m.optJSONArray("pages");
                for (int i = 0; pages != null && i < pages.length(); i++) {
                    JSONObject p = pages.optJSONObject(i);
                    if (p != null && name.equals(p.optString("name"))) { entry = p; break; }
                }
            }
            if (entry == null) { PageKeeper.keep(app, pageUrl, homeUrl, ua, assets); return false; }   // not in the manifest: older method

            String v = entry.optString("v", "");
            File vf = new File(root(app), "pages/_versions.json");
            File snap = PageKeeper.snapshotFor(app, u);
            synchronized (AppDbSync.class) {
                JSONObject old = readJson(vf);
                JSONObject pagesNow = old == null ? null : old.optJSONObject("pages");
                boolean sharedSame = old != null && m.optString("shared", "").equals(old.optString("shared", ""));
                if (snap != null && pagesNow != null && v.equals(pagesNow.optString(name, "")) && sharedSame) return false;   // already the newest
            }
            boolean ok = PageKeeper.save(app, pageUrl, path, ua, assets);
            if (ok) {
                synchronized (AppDbSync.class) {
                    JSONObject old = readJson(vf);
                    if (old == null) old = new JSONObject();
                    JSONObject pagesNow = old.optJSONObject("pages");
                    if (pagesNow == null) pagesNow = new JSONObject();
                    pagesNow.put(name, v);
                    old.put("pages", pagesNow);
                    if (!old.has("shared")) old.put("shared", m.optString("shared", ""));
                    writeAtomic(vf, old.toString().getBytes("UTF-8"));
                }
            }
            return ok;
        } catch (Throwable ignored) { }
        return false;
    }

    // ---------------------------------------------------------------- 2. data

    /** Downloads the datasets this person may read and stores the ones that changed. Returns true when the site answered. */
    static boolean syncData(Context ctx, String homeUrl, String ua) {
        final Context app = ctx.getApplicationContext();
        File dd = new File(root(app), "data");
        StringBuilder have = new StringBuilder();
        File[] existing = dd.listFiles();
        if (existing != null) {
            for (File f : existing) {
                String fn = f.getName();
                if (!fn.endsWith(".json") || fn.startsWith("_") || fn.contains("__")) continue;   // only the plain per-set files
                JSONObject j = readJson(f);
                String h = j == null ? "" : j.optString("hash", "");
                String set = fn.substring(0, fn.length() - 5);
                if (!h.isEmpty() && safeName(set) && !h.equals("local")) {
                    if (have.length() > 0) have.append(',');
                    have.append(set).append(':').append(h);
                }
            }
        }
        String url = endpoint(homeUrl) + "?action=bundle" + (have.length() > 0 ? "&have=" + Uri.encode(have.toString()) : "");
        JSONObject b = getJson(url, ua);
        if (b == null) return false;
        if (!b.optBoolean("ok")) return true;                 // answered, but nobody is signed in: keep what is stored

        try {
            String who = b.optString("who", "");
            File wf = new File(dd, "_who.txt");
            String prevWho = "";
            if (wf.isFile()) { try (InputStream in = new FileInputStream(wf)) { prevWho = new String(readAll(in), "UTF-8"); } }
            if (!prevWho.isEmpty() && !prevWho.equals(who)) wipe(dd);          // a different person signed in: drop the earlier person's data
            writeAtomic(wf, who.getBytes("UTF-8"));

            JSONObject sets = b.optJSONObject("sets");
            if (sets != null) {
                Iterator<String> it = sets.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    JSONObject e = sets.optJSONObject(key);
                    if (e == null || !safeName(key) || e.optString("error", "").length() > 0) continue;
                    if (e.optBoolean("unchanged")) continue;
                    JSONArray rows = e.optJSONArray("rows");
                    if (rows == null) continue;
                    JSONObject out = new JSONObject();
                    out.put("ok", true);
                    out.put("set", key);
                    out.put("rows", rows);
                    out.put("hash", e.optString("hash", ""));
                    out.put("who", who);
                    out.put("at", System.currentTimeMillis() / 1000);
                    writeAtomic(new File(dd, key + ".json"), out.toString().getBytes("UTF-8"));
                }
                // sets this person can no longer read (role changed): remove them
                File[] now = dd.listFiles();
                if (now != null) for (File f : now) {
                    String fn = f.getName();
                    if (!fn.endsWith(".json") || fn.startsWith("_") || fn.contains("__")) continue;
                    if (!sets.has(fn.substring(0, fn.length() - 5))) f.delete();
                }
            }
            prefs(app).edit().putLong("last_data", System.currentTimeMillis()).putString("who", who).apply();
        } catch (Throwable ignored) { }
        return true;
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    private static void wipe(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) { if (f.isDirectory()) wipe(f); f.delete(); }
    }

    /** Forget every stored dataset (sign-out, "Clear offline cache"). */
    static void clearData(Context ctx) {
        try {
            wipe(new File(root(ctx), "data"));
            prefs(ctx).edit().remove("last_data").remove("who").apply();
        } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- entry points

    /** Pages + data, on the calling (background) thread. Skips when another run is in progress or ran under a minute ago. */
    static void runAll(Context ctx, String homeUrl, String ua, AssetCache assets, boolean force) {
        if (homeUrl == null) return;
        long now = System.currentTimeMillis();
        if (running || (!force && now - lastRun < MIN_GAP_MS)) return;
        running = true;
        try {
            syncPages(ctx, homeUrl, ua, assets, false, null, null);
            syncData(ctx, homeUrl, ua);
            lastRun = System.currentTimeMillis();
        } catch (Throwable ignored) {
        } finally {
            running = false;
        }
    }

    /** For workers (no activity): uses the address and browser identity the app saved when it last opened. */
    static void runFromPrefs(Context ctx, boolean force) {
        SharedPreferences sp = ctx.getApplicationContext().getSharedPreferences("pagekeeper", Context.MODE_PRIVATE);
        String home = sp.getString("home", null);
        if (home == null) return;
        runAll(ctx, home, sp.getString("ua", System.getProperty("http.agent")), null, force);
    }

    /** Small JSON for the page (AndroidDB.status()) and the status screen. */
    static String status(Context ctx) {
        JSONObject o = new JSONObject();
        try {
            SharedPreferences p = prefs(ctx);
            o.put("pages", p.getInt("pages_count", 0));
            o.put("pagesAt", p.getLong("last_pages", 0));
            o.put("dataAt", p.getLong("last_data", 0));
            o.put("who", p.getString("who", ""));
            File[] fs = new File(root(ctx), "data").listFiles();
            int n = 0;
            if (fs != null) for (File f : fs) if (f.getName().endsWith(".json") && !f.getName().startsWith("_")) n++;
            o.put("datasets", n);
            o.put("waitingWrites", OfflineQueueSync.getQueueSize(ctx));
            o.put("running", running);
        } catch (Throwable ignored) { }
        return o.toString();
    }
}

package com.webapp2apk.generated;

import android.content.Context;
import android.net.Uri;
import android.webkit.CookieManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Keeps the full code of every page the person opens - even if they leave after 2 seconds.
 *
 * The save runs on its own background thread (not inside the page), so it carries on after the person has already
 * moved to another page. It downloads the real page (with the person's login cookies), writes the whole HTML into the
 * app's writable folder (appdata/pages/&lt;name&gt;.html, the same place and name the page's JS reads), and asks the
 * asset cache to save the stylesheets, scripts, images and fonts the page uses.
 *
 * Works for any website. The page's JS can read it back with AndroidStorage.readText("pages/_path_php.html").
 */
final class PageKeeper {

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Map<String, Long> LAST = new ConcurrentHashMap<>();
    private static final long THROTTLE_MS = 20_000;
    private static final int MAX_BYTES = 6 * 1024 * 1024;
    private static final Pattern TAG = Pattern.compile("(?is)<(link|script|img|source)\\b([^>]*)>");
    private static final Pattern ATTR_HREF = Pattern.compile("(?is)\\bhref\\s*=\\s*[\"']([^\"'>]+)[\"']");
    private static final Pattern ATTR_SRC = Pattern.compile("(?is)\\bsrc\\s*=\\s*[\"']([^\"'>]+)[\"']");
    private static final Pattern ATTR_REL = Pattern.compile("(?is)\\brel\\s*=\\s*[\"']([^\"'>]+)[\"']");

    private PageKeeper() {}

    /** Same name the page's JS uses: 'pages/' + path with every non-alphanumeric run turned into '_' + '.html'. */
    static String keyFor(String path) {
        String k = path == null ? "" : path.replaceAll("[^A-Za-z0-9]+", "_");
        if (k.isEmpty()) k = "home";
        return "pages/" + k + ".html";
    }

    static void keep(final Context ctx, final String url, final String homeUrl, final String userAgent,
                     final AssetCache assets) {
        try {
            final Uri uri = Uri.parse(url);
            final Uri home = Uri.parse(homeUrl);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) return;
            if (uri.getHost() == null || !uri.getHost().equalsIgnoreCase(home.getHost())) return;
            if (uri.getQuery() != null) return;                       // only plain page addresses
            final String path = uri.getPath() == null || uri.getPath().isEmpty() ? "/" : uri.getPath();
            final String clean = uri.buildUpon().fragment(null).build().toString();
            Long prev = LAST.get(clean);
            long now = System.currentTimeMillis();
            if (prev != null && now - prev < THROTTLE_MS) return;
            LAST.put(clean, now);
            final Context app = ctx.getApplicationContext();
            EXEC.execute(new Runnable() {
                @Override public void run() {
                    try { save(app, clean, path, userAgent, assets); } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    /**
     * The moment the app opens: read the site's files.php (a JSON list of page names) and write every listed page into
     * the app folder, one after another, on a background thread. Pages already saved in the last few minutes are skipped.
     */
    static void keepAll(final Context ctx, final String homeUrl, final String userAgent, final AssetCache assets) {
        try {
            final Context app = ctx.getApplicationContext();
            EXEC.execute(new Runnable() {
                @Override public void run() {
                    try {
                        // Site has app_db.php: version-aware page code sync + stored database data (AppDbSync)
                        if (AppDbSync.syncPages(app, homeUrl, userAgent, assets, false, null, null)) {
                            AppDbSync.syncData(app, homeUrl, userAgent);
                            return;
                        }
                        Uri home = Uri.parse(homeUrl);
                        String p = home.getPath() == null ? "/" : home.getPath();
                        int slash = p.lastIndexOf('/');
                        String dir = p.substring(0, slash + 1);
                        String origin = home.getScheme() + "://" + home.getAuthority();
                        String listUrl = origin + dir + "files.php";
                        HttpURLConnection c = (HttpURLConnection) new URL(listUrl).openConnection();
                        c.setConnectTimeout(10000);
                        c.setReadTimeout(20000);
                        if (userAgent != null) c.setRequestProperty("User-Agent", userAgent);
                        String cookies = CookieManager.getInstance().getCookie(listUrl);
                        if (cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
                        String body;
                        try {
                            if (c.getResponseCode() != 200) return;      // site has no files.php: nothing to do
                            try (InputStream in = c.getInputStream()) {
                                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                                byte[] buf = new byte[8192];
                                int n;
                                while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); if (bo.size() > 512 * 1024) return; }
                                body = new String(bo.toByteArray(), "UTF-8");
                            }
                        } finally { c.disconnect(); }
                        org.json.JSONArray arr = new org.json.JSONArray(body);
                        for (int i = 0; i < arr.length() && i < 300; i++) {
                            String name = arr.optString(i, "");
                            if (name.isEmpty() || name.contains("/") || name.contains("..") || name.contains("?")) continue;
                            String pageUrl = origin + dir + name;
                            Long prev = LAST.get(pageUrl);
                            long now = System.currentTimeMillis();
                            if (prev != null && now - prev < 5 * 60_000L) continue;
                            LAST.put(pageUrl, now);
                            try { save(app, pageUrl, dir + name, userAgent, assets); } catch (Throwable ignored) { }
                            try { Thread.sleep(150); } catch (InterruptedException e) { return; }
                        }
                    } catch (Throwable ignored) { }
                }
            });
        } catch (Throwable ignored) { }
    }

    // ---------------------------------------------------------------- manual "Fetch pages" (Settings button)

    interface Listener {
        void onProgress(int done, int total);
        void onFinished(int saved, int total);
    }

    private static volatile boolean manualRunning = false;
    private static volatile int mDone = 0, mTotal = 0, mSaved = 0;

    static boolean isManualRunning() { return manualRunning; }
    static int manualDone() { return mDone; }
    static int manualTotal() { return mTotal; }

    /**
     * Manual page fetcher: downloads EVERY page listed in the site's files.php right now (ignores the 20 s / 5 min
     * throttles) and writes each one into the app folder, reporting progress. Used by the Settings button.
     */
    static void fetchAllNow(final Context ctx, final String homeUrl, final String userAgent,
                            final AssetCache assets, final Listener listener) {
        if (manualRunning) return;
        manualRunning = true; mDone = 0; mTotal = 0; mSaved = 0;
        final Context app = ctx.getApplicationContext();
        EXEC.execute(new Runnable() {
            @Override public void run() {
                try {
                    // Site has app_db.php: re-download every page's code and refresh the stored data
                    final int[] sv = new int[1];
                    if (AppDbSync.syncPages(app, homeUrl, userAgent, assets, true, new AppDbSync.Progress() {
                        @Override public void onProgress(int d, int t) { mDone = d; mTotal = t; if (listener != null) listener.onProgress(d, t); }
                    }, sv)) {
                        mSaved = sv[0];
                        AppDbSync.syncData(app, homeUrl, userAgent);
                        return;
                    }
                    Uri home = Uri.parse(homeUrl.replace("#chrome", ""));
                    String p = home.getPath() == null ? "/" : home.getPath();
                    String dir = p.substring(0, p.lastIndexOf('/') + 1);
                    String origin = home.getScheme() + "://" + home.getAuthority();
                    String listUrl = origin + dir + "files.php";
                    HttpURLConnection c = (HttpURLConnection) new URL(listUrl).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(20000);
                    if (userAgent != null) c.setRequestProperty("User-Agent", userAgent);
                    String cookies = CookieManager.getInstance().getCookie(listUrl);
                    if (cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
                    String body = "[]";
                    try {
                        if (c.getResponseCode() == 200) {
                            try (InputStream in = c.getInputStream()) {
                                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                                byte[] buf = new byte[8192];
                                int n;
                                while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); if (bo.size() > 512 * 1024) break; }
                                body = new String(bo.toByteArray(), "UTF-8");
                            }
                        }
                    } finally { c.disconnect(); }
                    org.json.JSONArray arr = new org.json.JSONArray(body);
                    mTotal = Math.min(arr.length(), 300);
                    if (listener != null) listener.onProgress(0, mTotal);
                    for (int i = 0; i < mTotal; i++) {
                        String name = arr.optString(i, "");
                        if (!name.isEmpty() && !name.contains("/") && !name.contains("..") && !name.contains("?")) {
                            String pageUrl = origin + dir + name;
                            LAST.put(pageUrl, System.currentTimeMillis());
                            try { if (save(app, pageUrl, dir + name, userAgent, assets)) mSaved++; } catch (Throwable ignored) { }
                        }
                        mDone = i + 1;
                        if (listener != null) listener.onProgress(mDone, mTotal);
                    }
                } catch (Throwable ignored) {
                } finally {
                    manualRunning = false;
                    if (listener != null) listener.onFinished(mSaved, mTotal);
                }
            }
        });
    }

    /** Deletes every page kept in the app folder (used by Settings > Clear offline cache). */
    static void clearAll(Context ctx) {
        try {
            File dir = new File(StorageBridge.rootDir(ctx), "pages");
            File[] files = dir.listFiles();
            if (files != null) for (File f : files) f.delete();
            LAST.clear();
            HotPages.clear();
            AppDbSync.clearData(ctx);
        } catch (Throwable ignored) { }
    }

    private static volatile Context appCtx;

    /** Call once at startup so pages written by other parts of the app (page cache, crawler) can be mirrored here. */
    static void init(Context ctx) { if (ctx != null) appCtx = ctx.getApplicationContext(); }

    /**
     * Writes one downloaded page into the app folder: pages/<name>.snap.html (the whole file the server sent) and
     * pages/<name>.html (the real page, decoded from the shell's embedded copy when there is one).
     * Returns the real page's HTML, or null if the data is not a usable page (empty or just an empty shell).
     */
    static String store(Context app, String path, byte[] data, String charset) {
        try {
            String full = new String(data, charset == null ? "UTF-8" : charset);
            if (full.length() < 200) return null;
            String lp = path == null ? "" : path.toLowerCase();
            for (String bad : new String[]{"login", "logout", "signin", "signup", "register", "forgot", "password", "checkout", "payment", "cart"}) {
                if (lp.contains(bad)) return null;                      // sign-in style pages are never kept
            }
            String html = full;
            int tagAt = full.indexOf("id=\"kn-embedded\"");
            if (tagAt >= 0) {
                int from = full.indexOf('>', tagAt) + 1;
                int to = full.indexOf("</script>", from);
                String b64 = full.substring(from, to).replaceAll("\\s+", "");
                html = new String(android.util.Base64.decode(b64, android.util.Base64.DEFAULT), "UTF-8");
            } else if (full.contains("id=\"kn-shell\"")) {
                return null;                                            // an empty shell: no page code in it
            }
            if (html.toLowerCase().contains("type=\"password\"") || html.toLowerCase().contains("type='password'")) {
                return null;                                            // a page with a password box is a sign-in form
            }
            String key = keyFor(path);                                  // pages/<name>.html  (what the page's JS reads)
            writeAtomic(new File(StorageBridge.rootDir(app), key), html.getBytes("UTF-8"));
            writeAtomic(new File(StorageBridge.rootDir(app), key.replace(".html", ".snap.html")), data);
            return html;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * A page the person opens even once is written here the moment its response arrives (called from the app's page
     * cache and from the crawler), with no extra download and no dependence on the page staying open.
     */
    static void saveFromResponse(String url, byte[] data, String charset) {
        try {
            Context app = appCtx;
            if (app == null || data == null) return;
            Uri uri = Uri.parse(url);
            String sch = uri.getScheme();
            if (sch == null || !(sch.equals("http") || sch.equals("https"))) return;
            if (uri.getQuery() != null) return;
            String path = uri.getPath() == null || uri.getPath().isEmpty() ? "/" : uri.getPath();
            if (store(app, path, data, charset) != null) HotPages.put(url, data);
        } catch (Throwable ignored) { }
    }

    /** Write a whole file in one go (temp file + rename) so a half-written page can never be read. */
    private static void writeAtomic(File target, byte[] bytes) throws Exception {
        File dir = target.getParentFile();
        if (dir != null && !dir.exists()) dir.mkdirs();
        File tmp = new File(dir, target.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(bytes); out.getFD().sync(); }
        if (target.exists()) target.delete();
        tmp.renameTo(target);
    }

    /** Offline: the saved snapshot (shell + page code) for this address, or null. */
    static File snapshotFor(Context ctx, Uri uri) {
        String path = uri.getPath() == null || uri.getPath().isEmpty() ? "/" : uri.getPath();
        File f = new File(StorageBridge.rootDir(ctx), keyFor(path).replace(".html", ".snap.html"));
        return f.isFile() && f.length() > 200 ? f : null;
    }

    static boolean save(Context app, String pageUrl, String path, String ua, AssetCache assets) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(pageUrl).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestMethod("GET");
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
        if (ua != null) c.setRequestProperty("User-Agent", ua);
        String cookies = CookieManager.getInstance().getCookie(pageUrl);
        if (cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
        try {
            if (c.getResponseCode() != 200) return false;
            Uri fin = Uri.parse(c.getURL().toString());
            if (fin.getPath() == null || !fin.getPath().equals(path)) return false;   // redirected (e.g. to a login page)
            String ct = c.getContentType();
            if (ct == null || !ct.toLowerCase().contains("text/html")) return false;
            String charset = "UTF-8";
            Matcher mc = Pattern.compile("(?i)charset=([\\w-]+)").matcher(ct);
            if (mc.find()) charset = mc.group(1);
            byte[] data;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bo.write(buf, 0, n);
                    if (bo.size() > MAX_BYTES) return false;
                }
                data = bo.toByteArray();
            }
            String html = store(app, path, data, charset);
            if (html == null) return false;
            HotPages.put(pageUrl, data);

            // Everything the page uses (CSS, JS, images, fonts) goes to the asset cache.
            if (assets != null) {
                Map<String, String> found = new LinkedHashMap<>();
                Matcher m = TAG.matcher(html);
                Uri base = Uri.parse(pageUrl);
                while (m.find() && found.size() < 80) {
                    String tag = m.group(1).toLowerCase(), attrs = m.group(2), ref = null;
                    if (tag.equals("link")) {
                        Matcher r = ATTR_REL.matcher(attrs);
                        String rel = r.find() ? r.group(1).toLowerCase() : "";
                        if (!(rel.contains("stylesheet") || rel.contains("icon") || rel.contains("preload"))) continue;
                        Matcher h = ATTR_HREF.matcher(attrs);
                        if (h.find()) ref = h.group(1);
                    } else {
                        Matcher s = ATTR_SRC.matcher(attrs);
                        if (s.find()) ref = s.group(1);
                    }
                    if (ref == null || ref.startsWith("data:") || ref.startsWith("blob:") || ref.startsWith("javascript:")) continue;
                    try {
                        String abs = ref.startsWith("http") ? ref
                                : (ref.startsWith("//") ? base.getScheme() + ":" + ref
                                : new URL(new URL(pageUrl), ref).toString());
                        found.put(abs, pageUrl);
                    } catch (Exception ignored) { }
                }
                if (!found.isEmpty()) assets.fetchAll(found, new AssetCache.Budget(80, 12L * 1024 * 1024));
            }
        } finally {
            c.disconnect();
        }
        return true;
    }
}

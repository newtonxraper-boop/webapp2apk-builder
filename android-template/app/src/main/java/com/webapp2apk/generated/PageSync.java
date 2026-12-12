package com.webapp2apk.generated;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Uri;
import android.webkit.CookieManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Saves the whole site on the phone so every tap opens instantly.
 *
 * Starting from the home page (and every page the person has already visited),
 * it follows the same-site links, stores each page's HTML in the same cache the
 * app already reads from (files/webcache), and stores each page's CSS, scripts,
 * images and fonts in AssetCache (files/webassets). Changing data is NOT stored:
 * the page's own JavaScript fetches that live, exactly as before.
 *
 * "Update pages" in Settings calls start(..., force=true): every page is
 * re-checked and every asset re-downloaded if the server has a newer one.
 */
final class PageSync {

    interface Listener {
        void onProgress(int done, int total);
        void onFinished(int pagesSaved);
    }

    private static final String PREFS = "webapp2apk_prefs";
    static final String K_LAST_SYNC = "pages_last_sync";
    static final String K_PAGE_COUNT = "pages_saved_count";
    static final String K_INSTANT = "instant_pages";
    private static final String INDEX_FILE = "pages_index.txt";

    private static final int MAX_PAGES = 400;
    private static final int MAX_DEPTH = 5;
    private static final int MAX_INDEX_LINES = 600;
    private static final long MAX_PAGE_BYTES = 3L * 1024 * 1024;

    private static final String[] SENSITIVE = {"login", "logout", "signin", "signup", "checkout", "payment", "cart"};
    private static final String[] NOT_A_PAGE = {
            "css", "js", "mjs", "png", "jpg", "jpeg", "gif", "webp", "avif", "svg", "ico", "bmp",
            "woff", "woff2", "ttf", "otf", "eot", "pdf", "zip", "apk", "rar", "7z", "mp3", "mp4",
            "m4a", "wav", "ogg", "webm", "mkv", "avi", "mov", "doc", "docx", "xls", "xlsx", "ppt",
            "pptx", "json", "xml", "txt", "csv"
    };

    private static final Pattern HREF = Pattern.compile("(?i)\\bhref\\s*=\\s*[\"']([^\"'>]+)[\"']");
    private static final Pattern SRC = Pattern.compile("(?i)\\b(?:src|data-src|poster)\\s*=\\s*[\"']([^\"'>]+)[\"']");

    private static volatile boolean running = false;
    private static volatile int done = 0;
    private static volatile int total = 0;
    private static final Object INDEX_LOCK = new Object();
    private static final Set<String> noted = ConcurrentHashMap.newKeySet();

    private PageSync() {}

    // ------------------------------------------------------------------
    // status for the Settings screen
    // ------------------------------------------------------------------

    static boolean isRunning() { return running; }
    static int progressDone() { return done; }
    static int progressTotal() { return total; }

    static long lastSync(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(K_LAST_SYNC, 0L);
    }

    static int savedCount(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(K_PAGE_COUNT, 0);
    }

    static boolean instantEnabled(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(K_INSTANT, true);
    }

    // ------------------------------------------------------------------
    // remembering pages the person actually opened (links found by JS too)
    // ------------------------------------------------------------------

    /** Records same-site links seen on a page so the next sync saves them too. */
    static void noteLinks(Context ctx, String homeUrl, List<String> links) {
        try {
            String host = Uri.parse(homeUrl).getHost();
            if (host == null || links == null) return;
            List<String> fresh = new ArrayList<>();
            for (String l : links) {
                String n = normalize(l, host);
                if (n != null && noted.add(n)) fresh.add(n);
            }
            if (fresh.isEmpty()) return;
            synchronized (INDEX_LOCK) {
                File f = new File(ctx.getFilesDir(), INDEX_FILE);
                List<String> all = readIndex(f);
                for (String n : fresh) if (!all.contains(n)) all.add(n);
                while (all.size() > MAX_INDEX_LINES) all.remove(0);
                StringBuilder sb = new StringBuilder();
                for (String s : all) sb.append(s).append('\n');
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(sb.toString().getBytes("UTF-8"));
                }
            }
        } catch (Exception ignored) {}
    }

    private static List<String> readIndex(File f) {
        List<String> out = new ArrayList<>();
        try {
            if (!f.isFile()) return out;
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = new FileInputStream(f)) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            for (String line : new String(bo.toByteArray(), "UTF-8").split("\n")) {
                if (!line.trim().isEmpty()) out.add(line.trim());
            }
        } catch (Exception ignored) {}
        return out;
    }

    // ------------------------------------------------------------------
    // the sync itself
    // ------------------------------------------------------------------

    /**
     * Saves every reachable page. Safe to call from any thread; returns at
     * once. Does nothing if a sync is already running.
     */
    static void start(final Context appCtx, final String homeUrl, final boolean force, final Listener listener) {
        PageKeeper.init(appCtx);
        if (running) return;
        running = true;
        done = 0;
        total = 0;
        new Thread(() -> {
            int saved = 0;
            try {
                saved = run(appCtx, homeUrl, force, listener);
            } catch (Exception ignored) {
            } finally {
                running = false;
                if (saved > 0) {
                    appCtx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putLong(K_LAST_SYNC, System.currentTimeMillis())
                            .putInt(K_PAGE_COUNT, saved)
                            .apply();
                }
                if (listener != null) listener.onFinished(saved);
            }
        }, "page-sync").start();
    }

    private static int run(Context ctx, String homeUrl, boolean force, Listener listener) throws Exception {
        Uri home = Uri.parse(homeUrl);
        final String host = home.getHost();
        if (host == null) return 0;

        ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        boolean metered = cm != null && androidx.core.net.ConnectivityManagerCompat.isActiveNetworkMetered(cm);
        AssetCache.Budget budget = metered
                ? new AssetCache.Budget(150, 15L * 1024 * 1024)
                : new AssetCache.Budget(600, 80L * 1024 * 1024);

        File pageDir = new File(ctx.getFilesDir(), "webcache");
        if (!pageDir.exists()) pageDir.mkdirs();
        AssetCache assets = new AssetCache(new File(ctx.getFilesDir(), "webassets"),
                200L * 1024 * 1024, host, url -> CookieManager.getInstance().getCookie(url));
        assets.setForceRefresh(force);

        LinkedHashSet<String> seen = new LinkedHashSet<>();
        List<String> level = new ArrayList<>();
        String start = normalize(homeUrl, host);
        if (start != null) { level.add(start); seen.add(start); }
        for (String s : readIndex(new File(ctx.getFilesDir(), INDEX_FILE))) {
            if (seen.add(s)) level.add(s);
        }
        total = Math.min(MAX_PAGES, level.size());

        ExecutorService pool = Executors.newFixedThreadPool(3);
        int saved = 0;
        try {
            for (int depth = 0; depth <= MAX_DEPTH && !level.isEmpty(); depth++) {
                List<Callable<PageResult>> jobs = new ArrayList<>();
                for (final String u : level) {
                    if (saved + jobs.size() >= MAX_PAGES) break;
                    jobs.add(() -> fetchPage(pageDir, u, host));
                }
                Map<String, String> assetUrls = new LinkedHashMap<>();
                List<String> next = new ArrayList<>();
                for (java.util.concurrent.Future<PageResult> fut : pool.invokeAll(jobs)) {
                    PageResult r;
                    try { r = fut.get(); } catch (Exception e) { r = null; }
                    done++;
                    if (r == null) continue;
                    saved++;
                    for (String l : r.links) {
                        if (seen.size() >= MAX_PAGES * 2) break;
                        if (seen.add(l)) next.add(l);
                    }
                    for (String a : r.assets) assetUrls.put(a, r.url);
                    if (listener != null) listener.onProgress(done, Math.max(total, done));
                }
                if (!assetUrls.isEmpty() && (budget.filesLeft > 0 && budget.bytesLeft > 0)) {
                    assets.fetchAll(assetUrls, budget);
                }
                total = Math.min(MAX_PAGES, done + next.size());
                level = next;
                if (saved >= MAX_PAGES) break;
            }
        } finally {
            pool.shutdown();
        }
        return saved;
    }

    private static final class PageResult {
        String url;
        List<String> links = new ArrayList<>();
        List<String> assets = new ArrayList<>();
    }

    /** Downloads one page into the page cache (same file format MainActivity reads). */
    private static PageResult fetchPage(File dir, String url, String host) {
        try {
            String key = sha256(url);
            File body = new File(dir, key + ".body.gz");
            File meta = new File(dir, key + ".meta");

            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            try {
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; WebApp2Apk offline cache)");
                conn.setRequestProperty("Accept-Encoding", "gzip");
                String cookie = CookieManager.getInstance().getCookie(url);
                if (cookie != null && !cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);

                boolean have = body.isFile() && meta.isFile();
                if (have) {
                    String[] old = readMeta(meta);
                    if (!old[2].isEmpty()) conn.setRequestProperty("If-None-Match", old[2]);
                    if (!old[3].isEmpty()) conn.setRequestProperty("If-Modified-Since", old[3]);
                }

                int status = conn.getResponseCode();

                // A carrier "buy a bundle" page, or a bounce to the login screen,
                // must never be saved as if it were this page.
                URL fin = conn.getURL();
                if (fin == null || !sameSite(host, fin.getHost())) return null;
                if (isSensitivePath(fin.getPath()) && !isSensitivePath(Uri.parse(url).getPath())) return null;

                byte[] data;
                if (status == 304 && have) {
                    body.setLastModified(System.currentTimeMillis());
                    data = gunzip(body);
                } else if (status >= 200 && status < 300) {
                    String ct = conn.getContentType();
                    String mime = "text/html";
                    String charset = "UTF-8";
                    if (ct != null) {
                        String[] parts = ct.split(";");
                        mime = parts[0].trim();
                        for (String p : parts) {
                            p = p.trim();
                            if (p.toLowerCase(Locale.ROOT).startsWith("charset=")) charset = p.substring(8).trim();
                        }
                    }
                    if (!mime.toLowerCase(Locale.ROOT).contains("html")) return null;

                    boolean gz = "gzip".equalsIgnoreCase(conn.getContentEncoding());
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    try (InputStream raw = conn.getInputStream();
                         InputStream in = gz ? new GZIPInputStream(raw) : raw) {
                        byte[] buf = new byte[16 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            bo.write(buf, 0, n);
                            if (bo.size() > MAX_PAGE_BYTES) return null;
                        }
                    }
                    data = bo.toByteArray();
                    if (data.length == 0) return null;

                    try (FileOutputStream fos = new FileOutputStream(body);
                         GZIPOutputStream gzos = new GZIPOutputStream(fos)) {
                        gzos.write(data);
                    }
                    try {
                        String fp = conn.getURL() != null ? conn.getURL().getPath() : null;
                        if (mime.toLowerCase(Locale.ROOT).contains("html") && new URL(url).getPath().equals(fp)) {
                            PageKeeper.saveFromResponse(url, data, charset);       // not a redirect (e.g. to a login page)
                        }
                    } catch (Exception ignored) { }
                    String etag = conn.getHeaderField("ETag");
                    String lm = conn.getHeaderField("Last-Modified");
                    String metaStr = mime + "|" + charset + "|" + (etag == null ? "" : etag.replace("|", ""))
                            + "|" + (lm == null ? "" : lm.replace("|", ""));
                    try (FileOutputStream out = new FileOutputStream(meta)) {
                        out.write(metaStr.getBytes("UTF-8"));
                    }
                } else {
                    return null;
                }

                String html = new String(data, "UTF-8");
                PageResult r = new PageResult();
                r.url = url;
                URI base = new URI(url);

                Set<String> links = new LinkedHashSet<>();
                Matcher mh = HREF.matcher(html);
                while (mh.find()) {
                    String abs = resolve(base, mh.group(1));
                    if (abs == null) continue;
                    if (AssetCache.looksStatic(abs, null)) {
                        r.assets.add(abs);
                    } else {
                        String n = normalize(abs, host);
                        if (n != null) links.add(n);
                    }
                }
                Matcher ms = SRC.matcher(html);
                while (ms.find()) {
                    String abs = resolve(base, ms.group(1));
                    if (abs != null && AssetCache.looksStatic(abs, null)) r.assets.add(abs);
                }
                r.links.addAll(links);
                return r;
            } finally {
                conn.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private static String resolve(URI base, String ref) {
        try {
            String r = ref.trim();
            if (r.isEmpty() || r.startsWith("#") || r.startsWith("javascript:") || r.startsWith("mailto:")
                    || r.startsWith("tel:") || r.startsWith("data:") || r.startsWith("blob:")) return null;
            String abs = base.resolve(r).toString();
            if (!(abs.startsWith("http://") || abs.startsWith("https://"))) return null;
            return abs;
        } catch (Exception e) {
            return null;
        }
    }

    /** Same-site, non-sensitive page URL without #fragment, or null if it isn't a page worth saving. */
    private static String normalize(String url, String host) {
        try {
            if (url == null) return null;
            int hash = url.indexOf('#');
            if (hash >= 0) url = url.substring(0, hash);
            Uri u = Uri.parse(url);
            String scheme = u.getScheme();
            if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) return null;
            if (u.getHost() == null || !u.getHost().equalsIgnoreCase(host)) return null;
            String path = u.getPath();
            if (isSensitivePath(path)) return null;
            if (path != null) {
                int dot = path.lastIndexOf('.');
                int slash = path.lastIndexOf('/');
                if (dot > slash && dot < path.length() - 1) {
                    String ext = path.substring(dot + 1).toLowerCase(Locale.ROOT);
                    for (String e : NOT_A_PAGE) if (e.equals(ext)) return null;
                }
            }
            return url;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isSensitivePath(String path) {
        if (path == null) return false;
        String l = path.toLowerCase(Locale.ROOT);
        for (String k : SENSITIVE) if (l.contains(k)) return true;
        return false;
    }

    private static boolean sameSite(String requested, String actual) {
        if (requested == null || actual == null) return false;
        String a = requested.toLowerCase(Locale.ROOT);
        String b = actual.toLowerCase(Locale.ROOT);
        return a.equals(b) || b.endsWith("." + a) || a.endsWith("." + b);
    }

    private static byte[] gunzip(File f) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try (InputStream in = new GZIPInputStream(new FileInputStream(f))) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        }
        return bo.toByteArray();
    }

    private static String[] readMeta(File m) {
        String[] out = {"", "", "", ""};
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            try (InputStream in = new FileInputStream(m)) {
                byte[] buf = new byte[1024];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            }
            String[] p = new String(bo.toByteArray(), "UTF-8").split("\\|", -1);
            for (int i = 0; i < 4 && i < p.length; i++) out[i] = p[i];
        } catch (Exception ignored) {}
        return out;
    }

    private static String sha256(String input) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(h.length * 2);
            for (byte b : h) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }
}

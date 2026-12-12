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

    private static void save(Context app, String pageUrl, String path, String ua, AssetCache assets) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(pageUrl).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestMethod("GET");
        c.setRequestProperty("X-Page-Data", "1");                      // ask for the real page, not a shell
        c.setRequestProperty("Accept", "text/html,application/xhtml+xml");
        if (ua != null) c.setRequestProperty("User-Agent", ua);
        String cookies = CookieManager.getInstance().getCookie(pageUrl);
        if (cookies != null && !cookies.isEmpty()) c.setRequestProperty("Cookie", cookies);
        try {
            if (c.getResponseCode() != 200) return;
            Uri fin = Uri.parse(c.getURL().toString());
            if (fin.getPath() == null || !fin.getPath().equals(path)) return;   // redirected (e.g. to a login page)
            String ct = c.getContentType();
            if (ct == null || !ct.toLowerCase().contains("text/html")) return;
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
                    if (bo.size() > MAX_BYTES) return;
                }
                data = bo.toByteArray();
            }
            String html = new String(data, charset);
            if (html.length() < 200 || html.contains("id=\"kn-shell\"")) return;   // empty or just a shell

            // Write the whole file in one go: temp file, then rename, so a half-written page can never be read.
            File target = new File(StorageBridge.rootDir(app), keyFor(path));
            File dir = target.getParentFile();
            if (dir != null && !dir.exists()) dir.mkdirs();
            File tmp = new File(dir, target.getName() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) { out.write(data); out.getFD().sync(); }
            if (target.exists()) target.delete();
            tmp.renameTo(target);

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
    }
}

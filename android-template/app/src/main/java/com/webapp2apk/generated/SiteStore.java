package com.webapp2apk.generated;

import android.content.Context;
import android.net.Uri;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/**
 * Keeps the site's page files in the app's own files folder (Android never clears it to free space).
 * A saved file is used at once and refreshed quietly for next time. Each saved page or script is also
 * read for the other files it names (including a service worker's list), and those are saved too.
 */
final class SiteStore {
    private static final String EXT = "html|htm|js|mjs|css|svg|png|jpg|jpeg|gif|webp|ico|ttf|woff|woff2";
    private static final Pattern REF = Pattern.compile("[\"'(]([^\"'()\\s<>{}$]+\\.(?:" + EXT + ")(?:\\?[^\"'()\\s<>]*)?)[\"')]");
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);
    private static final Set<String> CHECKED = Collections.synchronizedSet(new HashSet<String>());
    private static final int MAX_FILES = 400;
    private static final int MAX_BYTES = 6 * 1024 * 1024;

    static WebResourceResponse serve(Context c, String home, WebResourceRequest r) {
        try {
            if (!"GET".equalsIgnoreCase(r.getMethod())) return null;
            String url = r.getUrl().toString().split("#")[0];
            if (!wanted(home, url)) return null;
            File f = file(c, url);
            if (f.exists()) {
                later(c, home, url);
            } else if (!download(c, home, url)) {
                return null;   // offline and never saved: let the app's normal handling try
            }
            Map<String, String> h = new HashMap<>();
            h.put("Cache-Control", "no-cache");
            return new WebResourceResponse(mime(url), "UTF-8", 200, "OK", h, new FileInputStream(f));
        } catch (Exception e) {
            return null;
        }
    }

    /** Call when the app starts: saves the start page and whatever the service worker lists. */
    static void warm(Context c, String home) {
        for (String u : new String[]{home, Uri.parse(home).buildUpon().clearQuery().build().toString(),
                resolve(home, "sw.js")}) {
            if (u != null && wanted(home, u)) later(c, home, u);
        }
    }

    private static boolean wanted(String home, String url) {
        Uri h = Uri.parse(home), u = Uri.parse(url);
        if (h.getHost() == null || !h.getHost().equalsIgnoreCase(u.getHost())) return false;
        String p = u.getPath() == null ? "" : u.getPath().toLowerCase(Locale.ROOT);
        if (p.contains("logout")) return false;
        if (p.isEmpty() || p.endsWith("/") || p.endsWith("manifest.json")) return true;
        return p.substring(p.lastIndexOf('.') + 1).matches(EXT);
    }

    private static void later(final Context c, final String home, final String url) {
        if (CHECKED.size() >= MAX_FILES || !CHECKED.add(url)) return;   // once per app run
        final Context app = c.getApplicationContext();
        POOL.execute(() -> {
            if (!download(app, home, url)) CHECKED.remove(url);
        });
    }

    private static boolean download(Context c, String home, String url) {
        HttpURLConnection n = null;
        File tmp = null;
        try {
            n = (HttpURLConnection) new URL(url).openConnection();
            n.setInstanceFollowRedirects(false);
            n.setConnectTimeout(6000);
            n.setReadTimeout(10000);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) n.setRequestProperty("Cookie", cookie);
            if (n.getResponseCode() != 200) return false;
            String type = String.valueOf(n.getContentType()).toLowerCase(Locale.ROOT);
            String cc = String.valueOf(n.getHeaderField("Cache-Control")).toLowerCase(Locale.ROOT);
            boolean html = type.contains("text/html");
            // server-made personal pages say no-store/private: never keep those
            if (html && (cc.contains("no-store") || cc.contains("private"))) return false;
            // a web page answering for a script or picture is an error or captive Wi-Fi page
            if (html && !mime(url).equals("text/html")) return false;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = n.getInputStream()) {
                byte[] b = new byte[16384];
                for (int k; (k = in.read(b)) > 0; ) {
                    out.write(b, 0, k);
                    if (out.size() > MAX_BYTES) return false;
                }
            }
            File f = file(c, url);
            tmp = File.createTempFile("part", null, f.getParentFile());
            try (OutputStream o = new FileOutputStream(tmp)) {
                out.writeTo(o);
            }
            if (!tmp.renameTo(f)) return false;
            CHECKED.add(url);
            String m = mime(url);
            if (m.equals("text/html") || m.equals("application/javascript") || m.equals("text/css")) {
                Matcher x = REF.matcher(out.toString("UTF-8"));
                while (x.find()) {
                    String next = resolve(url, x.group(1));
                    if (next != null && wanted(home, next)) later(c, home, next);
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            if (tmp != null && tmp.exists()) tmp.delete();
            if (n != null) n.disconnect();
        }
    }

    private static String resolve(String from, String ref) {
        try {
            return new URL(new URL(from), ref).toString().split("#")[0];
        } catch (Exception e) {
            return null;
        }
    }

    private static String mime(String url) {
        String p = String.valueOf(Uri.parse(url).getPath()).toLowerCase(Locale.ROOT);
        if (p.endsWith("/") || p.isEmpty() || p.endsWith(".html") || p.endsWith(".htm")) return "text/html";
        String e = p.substring(p.lastIndexOf('.') + 1);
        if (e.equals("js") || e.equals("mjs")) return "application/javascript";
        if (e.equals("json")) return "application/json";
        if (e.equals("svg")) return "image/svg+xml";
        if (e.startsWith("woff") || e.equals("ttf")) return "font/" + e;
        String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e);
        return m == null ? "application/octet-stream" : m;
    }

    private static File file(Context c, String url) throws Exception {
        File dir = new File(c.getFilesDir(), "sitestore");
        dir.mkdirs();
        StringBuilder s = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(url.getBytes("UTF-8"))) s.append(String.format("%02x", b));
        return new File(dir, s.toString());
    }
}

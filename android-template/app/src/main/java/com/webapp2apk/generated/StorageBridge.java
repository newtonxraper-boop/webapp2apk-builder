package com.webapp2apk.generated;

import android.app.Activity;
import android.net.Uri;
import android.util.Base64;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

/**
 * Exposed to the WebView as window.AndroidStorage.
 *
 * Gives the website an (initially EMPTY) private folder inside the app -
 * filesDir/appdata - where it can keep its own pictures, videos, audio,
 * documents and any other files. Files survive app restarts and work offline,
 * and are removed only when the site deletes them or the user clears the
 * app's storage. Nothing here needs a storage permission.
 *
 * Saved files can be shown on the page through a normal URL:
 *     AndroidStorage.url("photos/me.jpg")  ->  https://<site>/__appdata__/photos/me.jpg
 * which works in <img>, <video>, <audio>, <a href> (video seeking supported).
 *
 * See APP_STORAGE.md for the full JS API.
 */
class StorageBridge {

    /** URL path prefix served from the folder (see MainActivity.shouldInterceptRequest). */
    static final String URL_PREFIX = "/__appdata__/";
    static final String DIR_NAME = "appdata";

    private final Activity activity;
    private final WebView webView;
    private final String siteOrigin;
    private final File root;

    StorageBridge(Activity activity, WebView webView, String homeUrl) {
        this.activity = activity;
        this.webView = webView;
        Uri home = Uri.parse(homeUrl);
        this.siteOrigin = (home.getScheme() == null ? "https" : home.getScheme())
                + "://" + home.getAuthority();
        this.root = rootDir(activity);
        // Create the empty folder up front so it exists from first launch.
        if (!root.exists()) root.mkdirs();
    }

    static File rootDir(android.content.Context ctx) {
        return new File(ctx.getFilesDir(), DIR_NAME);
    }

    // ---------------------------------------------------------------- JS API

    /** AndroidStorage.url("photos/me.jpg") - address to use in <img src>, <video src>, etc. */
    @android.webkit.JavascriptInterface
    public String url(String path) {
        File f = resolve(path);
        if (f == null) return "";
        String rel = relative(f);
        StringBuilder sb = new StringBuilder(siteOrigin).append(URL_PREFIX);
        String[] parts = rel.split("/");
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(Uri.encode(parts[i]));
        }
        return sb.toString();
    }

    /** AndroidStorage.saveBase64("photos/me.jpg", base64) -> true/false. Overwrites. */
    @android.webkit.JavascriptInterface
    public boolean saveBase64(String path, String base64Data) {
        return write(path, base64Data, false);
    }

    /**
     * For big files (videos): send the file in chunks.
     * appendBase64("v/clip.mp4", chunk1); appendBase64("v/clip.mp4", chunk2); ...
     * Call remove() first if a file with that name may already exist.
     */
    @android.webkit.JavascriptInterface
    public boolean appendBase64(String path, String base64Chunk) {
        return write(path, base64Chunk, true);
    }

    /** AndroidStorage.saveText("notes/a.txt", "hello") -> true/false. Overwrites. */
    @android.webkit.JavascriptInterface
    public boolean saveText(String path, String text) {
        File f = resolve(path);
        if (f == null || text == null) return false;
        try {
            ensureParent(f);
            try (FileOutputStream out = new FileOutputStream(f, false)) {
                out.write(text.getBytes("UTF-8"));
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** AndroidStorage.readText("notes/a.txt") -> string, or "" if missing. */
    @android.webkit.JavascriptInterface
    public String readText(String path) {
        File f = resolve(path);
        if (f == null || !f.isFile() || f.length() > 8L * 1024 * 1024) return "";
        try (InputStream in = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Downloads a URL straight into the folder (uses the site's login cookies).
     * AndroidStorage.saveFromUrl(url, "videos/a.mp4", "onSaved")
     * then the page's window.onSaved(ok, path) is called when finished.
     */
    @android.webkit.JavascriptInterface
    public void saveFromUrl(String remoteUrl, String path, String callbackName) {
        final File f = resolve(path);
        if (f == null || remoteUrl == null) {
            callback(callbackName, false, path);
            return;
        }
        new Thread(() -> {
            boolean ok = false;
            File tmp = new File(f.getPath() + ".part");
            HttpURLConnection conn = null;
            try {
                URL u = new URL(remoteUrl);
                String proto = u.getProtocol();
                if (!"https".equals(proto) && !"http".equals(proto)) throw new Exception("scheme");
                conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                String cookie = CookieManager.getInstance().getCookie(remoteUrl);
                if (cookie != null) conn.setRequestProperty("Cookie", cookie);
                if (conn.getResponseCode() / 100 != 2) throw new Exception("http");
                ensureParent(f);
                try (InputStream in = conn.getInputStream();
                     OutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                if (f.exists()) f.delete();
                ok = tmp.renameTo(f);
            } catch (Exception ignored) {
            } finally {
                if (conn != null) conn.disconnect();
                if (!ok && tmp.exists()) tmp.delete();
            }
            callback(callbackName, ok, path);
        }).start();
    }

    /** AndroidStorage.exists("photos/me.jpg") */
    @android.webkit.JavascriptInterface
    public boolean exists(String path) {
        File f = resolve(path);
        return f != null && f.isFile();
    }

    /**
     * AndroidStorage.list("")  or  list("photos")
     * -> JSON array: [{"name":"me.jpg","path":"photos/me.jpg","size":12345,
     *                  "modified":1700000000000,"dir":false,"url":"https://..."}]
     * Empty folder -> [].
     */
    @android.webkit.JavascriptInterface
    public String list(String path) {
        JSONArray arr = new JSONArray();
        File dir = (path == null || path.isEmpty() || path.equals("/")) ? root : resolve(path);
        if (dir == null || !dir.isDirectory()) return arr.toString();
        File[] files = dir.listFiles();
        if (files == null) return arr.toString();
        java.util.Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        try {
            for (File f : files) {
                if (f.getName().endsWith(".part")) continue;
                JSONObject o = new JSONObject();
                o.put("name", f.getName());
                o.put("path", relative(f));
                o.put("dir", f.isDirectory());
                o.put("size", f.isDirectory() ? 0 : f.length());
                o.put("modified", f.lastModified());
                o.put("url", f.isDirectory() ? "" : url(relative(f)));
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        return arr.toString();
    }

    /** AndroidStorage.size() - total bytes used by the folder. */
    @android.webkit.JavascriptInterface
    public String size() {
        return String.valueOf(folderSize(root));
    }

    /** AndroidStorage.remove("photos/me.jpg") - works for a file or a whole sub-folder. */
    @android.webkit.JavascriptInterface
    public boolean remove(String path) {
        File f = resolve(path);
        if (f == null || f.equals(root) || !f.exists()) return false;
        return deleteRecursive(f);
    }

    /** AndroidStorage.makeDir("photos/2026") - nested sub-folders are created in one call. */
    @android.webkit.JavascriptInterface
    public boolean makeDir(String path) {
        File f = resolve(path);
        return f != null && (f.isDirectory() || f.mkdirs());
    }

    /** AndroidStorage.isDir("photos") - true if that path is a sub-folder. */
    @android.webkit.JavascriptInterface
    public boolean isDir(String path) {
        File f = resolve(path);
        return f != null && f.isDirectory();
    }

    /**
     * AndroidStorage.listAll("") - everything below a folder, including all
     * nested sub-folders, as one flat JSON array (same fields as list()).
     */
    @android.webkit.JavascriptInterface
    public String listAll(String path) {
        JSONArray arr = new JSONArray();
        File dir = (path == null || path.isEmpty() || path.equals("/")) ? root : resolve(path);
        if (dir != null && dir.isDirectory()) collect(dir, arr, 0);
        return arr.toString();
    }

    /**
     * AndroidStorage.move("photos/a.jpg", "archive/2026/a.jpg") - renames or
     * moves a file or whole sub-folder (missing target folders are created).
     * Fails if the target already exists.
     */
    @android.webkit.JavascriptInterface
    public boolean move(String fromPath, String toPath) {
        File from = resolve(fromPath);
        File to = resolve(toPath);
        if (from == null || to == null || !from.exists() || to.exists()) return false;
        if (from.equals(root)) return false;
        if (from.isDirectory() && to.getPath().startsWith(from.getPath() + File.separator)) return false;
        ensureParent(to);
        return from.renameTo(to);
    }

    private void collect(File dir, JSONArray arr, int depth) {
        File[] files = dir.listFiles();
        if (files == null || depth > 20) return;
        java.util.Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        try {
            for (File f : files) {
                if (f.getName().endsWith(".part")) continue;
                JSONObject o = new JSONObject();
                o.put("name", f.getName());
                o.put("path", relative(f));
                o.put("dir", f.isDirectory());
                o.put("size", f.isDirectory() ? 0 : f.length());
                o.put("modified", f.lastModified());
                o.put("url", f.isDirectory() ? "" : url(relative(f)));
                arr.put(o);
                if (f.isDirectory()) collect(f, arr, depth + 1);
            }
        } catch (Exception ignored) {
        }
    }

    /** AndroidStorage.clear() - empties the folder (the folder itself stays). */
    @android.webkit.JavascriptInterface
    public boolean clear() {
        File[] files = root.listFiles();
        if (files != null) for (File f : files) deleteRecursive(f);
        return true;
    }

    // ----------------------------------------------------- serving to the page

    /**
     * Called from MainActivity.shouldInterceptRequest. Returns a response for
     * https://<site>/__appdata__/<path> (with Range support so videos can
     * seek), or null if the request is not for this folder.
     */
    static WebResourceResponse serve(android.content.Context ctx, String homeHost,
                                     Uri uri, Map<String, String> reqHeaders) {
        try {
            String p = uri.getPath();
            if (p == null || !p.startsWith(URL_PREFIX)) return null;
            if (homeHost == null || !homeHost.equalsIgnoreCase(uri.getHost())) return null;

            File root = rootDir(ctx);
            String rel = Uri.decode(p.substring(URL_PREFIX.length()));
            File f = new File(root, rel).getCanonicalFile();
            if (!f.getPath().startsWith(root.getCanonicalPath() + File.separator) || !f.isFile()) {
                return notFound();
            }

            String ext = MimeTypeMap.getFileExtensionFromUrl(Uri.encode(f.getName()));
            String mime = ext == null ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase());
            if (mime == null) mime = "application/octet-stream";

            long total = f.length();
            Map<String, String> headers = new HashMap<>();
            headers.put("Accept-Ranges", "bytes");
            headers.put("Cache-Control", "no-cache");
            headers.put("Access-Control-Allow-Origin", "*");

            long start = 0, end = total - 1;
            int status = 200;
            String range = reqHeaders == null ? null : reqHeaders.get("Range");
            if (range == null && reqHeaders != null) range = reqHeaders.get("range");
            if (range != null && range.startsWith("bytes=") && total > 0) {
                String[] r = range.substring(6).split("-", 2);
                try {
                    if (!r[0].isEmpty()) {
                        start = Long.parseLong(r[0].trim());
                        if (r.length > 1 && !r[1].trim().isEmpty()) end = Long.parseLong(r[1].trim());
                    } else if (r.length > 1 && !r[1].trim().isEmpty()) {
                        long suffix = Long.parseLong(r[1].trim());
                        start = Math.max(0, total - suffix);
                    }
                    if (end >= total) end = total - 1;
                    if (start <= end && start < total) {
                        status = 206;
                        headers.put("Content-Range", "bytes " + start + "-" + end + "/" + total);
                    } else {
                        start = 0;
                        end = total - 1;
                    }
                } catch (NumberFormatException e) {
                    start = 0;
                    end = total - 1;
                }
            }
            headers.put("Content-Length", String.valueOf(Math.max(0, end - start + 1)));

            FileInputStream in = new FileInputStream(f);
            if (start > 0) {
                long skipped = 0;
                while (skipped < start) {
                    long s = in.skip(start - skipped);
                    if (s <= 0) break;
                    skipped += s;
                }
            }
            InputStream body = status == 206 ? new LimitedStream(in, end - start + 1) : in;
            WebResourceResponse resp = new WebResourceResponse(mime, null, body);
            resp.setStatusCodeAndReasonPhrase(status, status == 206 ? "Partial Content" : "OK");
            resp.setResponseHeaders(headers);
            return resp;
        } catch (Exception e) {
            return null;
        }
    }

    private static WebResourceResponse notFound() {
        WebResourceResponse r = new WebResourceResponse("text/plain", "UTF-8",
                new java.io.ByteArrayInputStream("Not found".getBytes()));
        r.setStatusCodeAndReasonPhrase(404, "Not Found");
        return r;
    }

    /** InputStream that stops after a fixed number of bytes (for Range replies). */
    private static class LimitedStream extends InputStream {
        private final InputStream in;
        private long left;
        LimitedStream(InputStream in, long limit) { this.in = in; this.left = limit; }
        @Override public int read() throws java.io.IOException {
            if (left <= 0) return -1;
            int b = in.read();
            if (b >= 0) left--;
            return b;
        }
        @Override public int read(byte[] b, int off, int len) throws java.io.IOException {
            if (left <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, left));
            if (n > 0) left -= n;
            return n;
        }
        @Override public void close() throws java.io.IOException { in.close(); }
    }

    // --------------------------------------------------------------- helpers

    private boolean write(String path, String base64, boolean append) {
        File f = resolve(path);
        if (f == null || base64 == null) return false;
        try {
            // Accept a data: URL too ("data:image/png;base64,....").
            int comma = base64.indexOf(',');
            if (base64.startsWith("data:") && comma > 0) base64 = base64.substring(comma + 1);
            byte[] bytes = Base64.decode(base64, Base64.DEFAULT);
            ensureParent(f);
            try (FileOutputStream out = new FileOutputStream(f, append)) {
                out.write(bytes);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Maps a page-supplied path to a file inside the folder, or null if it would escape it. */
    private File resolve(String path) {
        if (path == null) return null;
        String clean = path.replace('\\', '/');
        while (clean.startsWith("/")) clean = clean.substring(1);
        if (clean.isEmpty()) return null;
        try {
            File f = new File(root, clean).getCanonicalFile();
            String rootPath = root.getCanonicalPath();
            if (!f.getPath().startsWith(rootPath + File.separator)) return null;
            return f;
        } catch (Exception e) {
            return null;
        }
    }

    private String relative(File f) {
        try {
            return f.getCanonicalPath().substring(root.getCanonicalPath().length() + 1);
        } catch (Exception e) {
            return f.getName();
        }
    }

    private static void ensureParent(File f) {
        File p = f.getParentFile();
        if (p != null && !p.exists()) p.mkdirs();
    }

    private static boolean deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        return f.delete();
    }

    private static long folderSize(File f) {
        if (f.isFile()) return f.length();
        long sum = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) sum += folderSize(k);
        return sum;
    }

    private void callback(String name, boolean ok, String path) {
        if (name == null || !name.matches("[A-Za-z_$][A-Za-z0-9_$.]*")) return;
        final String js = "try{window." + name + "&&window." + name + "(" + ok + ","
                + JSONObject.quote(path == null ? "" : path) + ")}catch(e){}";
        activity.runOnUiThread(() -> webView.evaluateJavascript(js, null));
    }
}

package com.webapp2apk.generated;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Keeps the pages the person uses in MEMORY so a tap is answered with no disk read, no gunzip and no waiting - as if the
 * page was already waiting. Filled (a) at app start from the saved pages, (b) every time a page is saved or refreshed.
 * Least-recently-used pages are dropped when the memory budget is reached.
 */
final class HotPages {

    private static final long MAX_BYTES = 24L * 1024 * 1024;       // total memory budget
    private static final int MAX_ONE = 3 * 1024 * 1024;            // biggest single page kept
    private static final LinkedHashMap<String, byte[]> MAP = new LinkedHashMap<>(32, 0.75f, true);
    private static long bytes = 0;

    private HotPages() {}

    static synchronized byte[] get(String url) { return MAP.get(url); }

    /** Forget one page held in memory (its saved copy was just updated), so the next open reads the new version. */
    static synchronized void remove(String url) { MAP.remove(url); }

    static synchronized void put(String url, byte[] data) {
        if (url == null || data == null || data.length == 0 || data.length > MAX_ONE) return;
        byte[] old = MAP.put(url, data);
        if (old != null) bytes -= old.length;
        bytes += data.length;
        java.util.Iterator<Map.Entry<String, byte[]>> it = MAP.entrySet().iterator();
        while (bytes > MAX_BYTES && it.hasNext()) {
            Map.Entry<String, byte[]> e = it.next();
            if (e.getKey().equals(url)) continue;
            bytes -= e.getValue().length;
            it.remove();
        }
    }

    static synchronized int count() { return MAP.size(); }

    static synchronized void remove(String url) {
        byte[] old = MAP.remove(url);
        if (old != null) bytes -= old.length;
    }

    static synchronized void clear() { MAP.clear(); bytes = 0; }

    /** At app start: load every saved page (from the page index) into memory on a background thread. */
    static void preload(final Context ctx, final File cacheDir) {
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    File index = new File(ctx.getFilesDir(), "pages_index.txt");
                    if (!index.isFile()) return;
                    List<String> urls = new ArrayList<>();
                    try (java.io.BufferedReader r = new java.io.BufferedReader(new java.io.InputStreamReader(new FileInputStream(index), "UTF-8"))) {
                        String line;
                        while ((line = r.readLine()) != null) if (!line.trim().isEmpty()) urls.add(line.trim());
                    }
                    int n = 0;
                    for (String u : urls) {
                        if (n >= 80) break;
                        File body = new File(cacheDir, sha256(u) + ".body.gz");
                        if (!body.isFile()) continue;
                        try (InputStream in = new GZIPInputStream(new FileInputStream(body))) {
                            ByteArrayOutputStream bo = new ByteArrayOutputStream();
                            byte[] buf = new byte[16384];
                            int k;
                            while ((k = in.read(buf)) > 0) { bo.write(buf, 0, k); if (bo.size() > MAX_ONE) break; }
                            if (bo.size() <= MAX_ONE) { put(u, bo.toByteArray()); n++; }
                        } catch (Throwable ignored) { }
                    }
                } catch (Throwable ignored) { }
            }
        }, "hot-pages-preload").start();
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

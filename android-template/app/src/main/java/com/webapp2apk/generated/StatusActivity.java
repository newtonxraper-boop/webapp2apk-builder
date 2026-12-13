package com.webapp2apk.generated;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.File;

/**
 * "Saved data status": shows, in one screen, what the app has kept on the phone and what is still waiting to be sent -
 * pages kept, forms/ballots waiting to send, items that failed, storage used, connection and update state - with buttons
 * to fetch pages now, send waiting items now, and retry or clear failed ones. Refreshes by itself while open.
 */
public class StatusActivity extends AppCompatActivity {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            render();
            handler.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Saved data status");
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#F5F7F6"));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(14);
        body.setPadding(pad, pad, pad, dp(40));
        scroll.addView(body);
        setContentView(scroll);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Saved data status");
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
    }

    @Override public boolean onSupportNavigateUp() { finish(); return true; }

    @Override protected void onResume() { super.onResume(); handler.post(ticker); }

    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(ticker); }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    // ---------------------------------------------------------------- numbers

    private static int countFiles(File dir, String suffix) {
        File[] f = dir.listFiles();
        if (f == null) return 0;
        int n = 0;
        for (File x : f) if (x.isFile() && (suffix == null || x.getName().endsWith(suffix))) n++;
        return n;
    }

    private static long sizeOf(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long t = 0;
        File[] list = f.listFiles();
        if (list != null) for (File x : list) t += sizeOf(x);
        return t;
    }

    private boolean online() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            Network n = cm.getActiveNetwork();
            NetworkCapabilities c = n == null ? null : cm.getNetworkCapabilities(n);
            return c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
        } catch (Exception e) {
            return false;
        }
    }

    // ---------------------------------------------------------------- drawing

    private TextView title(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(15);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setTextColor(Color.parseColor("#0B3D1E"));
        v.setPadding(0, dp(14), 0, dp(4));
        return v;
    }

    private void row(String label, String value, int color) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setPadding(dp(12), dp(9), dp(12), dp(9));
        r.setBackgroundColor(Color.WHITE);
        TextView a = new TextView(this);
        a.setText(label);
        a.setTextSize(14);
        a.setTextColor(Color.parseColor("#333333"));
        a.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView b = new TextView(this);
        b.setText(value);
        b.setTextSize(14);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(color);
        b.setGravity(Gravity.END);
        r.addView(a);
        r.addView(b);
        body.addView(r);
        View line = new View(this);
        line.setBackgroundColor(Color.parseColor("#E6E9E7"));
        body.addView(line, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 1));
    }

    private void button(String text, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(13.5f);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(Color.parseColor("#0E7A3A"));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(16), dp(11), dp(16), dp(11));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        b.setOnClickListener(l);
        body.addView(b, lp);
    }

    private void note(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(12);
        v.setTextColor(Color.parseColor("#666666"));
        v.setPadding(dp(2), dp(6), dp(2), 0);
        body.addView(v);
    }

    private static final int OK = Color.parseColor("#0E7A3A");
    private static final int WARN = Color.parseColor("#B36B00");
    private static final int BAD = Color.parseColor("#C0392B");
    private static final int PLAIN = Color.parseColor("#111111");

    private void render() {
        final Context ctx = getApplicationContext();
        final File root = StorageBridge.rootDir(ctx);
        body.removeAllViews();

        // ---- connection
        boolean on = online();
        body.addView(title("Connection"));
        row("Internet", on ? "Online" : "Offline", on ? OK : WARN);

        // ---- pages
        body.addView(title("Saved pages"));
        int kept = countFiles(new File(root, "pages"), ".snap.html");
        row("Full page code kept in the app folder", String.valueOf(kept), kept > 0 ? OK : WARN);
        row("Pages in the app's page cache", String.valueOf(PageSync.savedCount(ctx)), PLAIN);
        row("Pages ready in memory (instant taps)", String.valueOf(HotPages.count()), PLAIN);
        long last = PageSync.lastSync(ctx);
        row("Last updated", last <= 0 ? "never"
                : DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString(),
                last <= 0 ? WARN : PLAIN);
        if (PageKeeper.isManualRunning()) {
            row("Fetching now", PageKeeper.manualDone() + " of " + PageKeeper.manualTotal(), WARN);
        } else if (PageSync.isRunning()) {
            row("Updating now", PageSync.progressDone() + " of " + Math.max(PageSync.progressTotal(), PageSync.progressDone()), WARN);
        }

        // ---- waiting to send
        body.addView(title("Waiting to send"));
        int appQueue = OfflineQueueSync.getQueueSize(ctx);
        int outbox = countFiles(new File(root, "outbox"), ".json");
        int ballots = countFiles(new File(root, "queue"), ".json");
        int failed = countFiles(new File(root, "outbox_failed"), ".json") + countFiles(new File(root, "queue_failed"), ".json");
        row("Forms saved offline (sent in the background)", String.valueOf(appQueue), appQueue > 0 ? WARN : OK);
        row("Items saved by pages", String.valueOf(outbox), outbox > 0 ? WARN : OK);
        row("Ballots waiting", String.valueOf(ballots), ballots > 0 ? WARN : OK);
        row("Failed (rejected by the server)", String.valueOf(failed), failed > 0 ? BAD : OK);
        String err = OfflineQueueSync.getLastError(ctx);
        if (err != null && !err.isEmpty()) row("Last send problem", err.length() > 60 ? err.substring(0, 60) + "..." : err, BAD);

        // ---- storage
        body.addView(title("Storage used"));
        long pagesB = sizeOf(new File(root, "pages"));
        long appdata = sizeOf(root);
        long webcache = sizeOf(new File(ctx.getFilesDir(), "webcache"));
        long webassets = sizeOf(new File(ctx.getFilesDir(), "webassets"));
        row("Kept pages", Formatter.formatShortFileSize(ctx, pagesB), PLAIN);
        row("App folder (everything the pages saved)", Formatter.formatShortFileSize(ctx, appdata), PLAIN);
        row("Page cache", Formatter.formatShortFileSize(ctx, webcache), PLAIN);
        row("Styles, scripts, images, fonts", Formatter.formatShortFileSize(ctx, webassets), PLAIN);
        row("Total", Formatter.formatShortFileSize(ctx, appdata + webcache + webassets), PLAIN);

        // ---- app
        body.addView(title("App"));
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            row("Version", pi.versionName + " (" + pi.versionCode + ")", PLAIN);
        } catch (Exception ignored) { }
        boolean auto = UpdateManager.isAutoUpdateEnabled(ctx);
        row("Automatic updates", auto ? "On" : "Off", auto ? OK : WARN);
        if (UpdateManager.getReadyFile(ctx) != null) {
            row("Update", "downloaded - " + UpdateManager.getReadyVersionName(ctx), WARN);
        } else if (UpdateManager.getAvailable(ctx) != null) {
            row("Update", "available", WARN);
        } else {
            row("Update", "up to date", OK);
        }

        // ---- actions
        body.addView(title("Actions"));
        button("Fetch pages now", v -> {
            if (PageKeeper.isManualRunning() || PageSync.isRunning()) {
                Toast.makeText(this, "Already fetching pages", Toast.LENGTH_SHORT).show();
                return;
            }
            final String home = App.appConfig.optString("app_url", getString(R.string.app_url)).replace("#chrome", "");
            String ua = getSharedPreferences("pagekeeper", MODE_PRIVATE).getString("ua", System.getProperty("http.agent"));
            PageKeeper.fetchAllNow(ctx, home, ua, null, new PageKeeper.Listener() {
                @Override public void onProgress(int d, int t) { }
                @Override public void onFinished(int saved, int total) {
                    PageSync.start(ctx, home, true, new PageSync.Listener() {
                        @Override public void onProgress(int d, int t) { }
                        @Override public void onFinished(int pagesSaved) { }
                    });
                }
            });
        });
        button("Send waiting items now", v -> {
            if (!online()) {
                Toast.makeText(this, "You are offline - they will send when internet returns", Toast.LENGTH_LONG).show();
                return;
            }
            new Thread(() -> {
                OfflineQueueSync.FlushResult r = OfflineQueueSync.flush(ctx);
                runOnUiThread(() -> Toast.makeText(this,
                        r == null ? "Nothing to send" : r.succeeded + " sent, " + r.remaining + " still waiting",
                        Toast.LENGTH_LONG).show());
            }).start();
        });
        button("Retry failed items", v -> {
            int moved = moveAll(new File(root, "outbox_failed"), new File(root, "outbox"))
                    + moveAll(new File(root, "queue_failed"), new File(root, "queue"));
            Toast.makeText(this, moved + " item(s) put back to send again", Toast.LENGTH_SHORT).show();
        });
        button("Clear failed items", v -> {
            int gone = deleteAll(new File(root, "outbox_failed")) + deleteAll(new File(root, "queue_failed"));
            Toast.makeText(this, gone + " failed item(s) removed", Toast.LENGTH_SHORT).show();
        });
        note("Items saved by pages are sent when a page of the app is open and you are online. Waiting counts update by themselves.");
    }

    private static int moveAll(File from, File to) {
        File[] f = from.listFiles();
        if (f == null) return 0;
        to.mkdirs();
        int n = 0;
        for (File x : f) {
            if (x.isFile() && x.renameTo(new File(to, x.getName()))) n++;
        }
        return n;
    }

    private static int deleteAll(File dir) {
        File[] f = dir.listFiles();
        if (f == null) return 0;
        int n = 0;
        for (File x : f) if (x.isFile() && x.delete()) n++;
        return n;
    }
}

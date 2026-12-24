package com.webapp2apk.generated;

import android.Manifest;
import android.app.PendingIntent;
import android.os.Parcelable;
import android.annotation.SuppressLint;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.widget.ImageView;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.webkit.URLUtil;
import androidx.core.content.pm.PackageInfoCompat;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import com.google.android.material.snackbar.Snackbar;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.android.gms.location.CurrentLocationRequest;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanIntentResult;
import com.journeyapps.barcodescanner.ScanOptions;

import android.nfc.NdefMessage;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.nfc.tech.Ndef;
import android.nfc.tech.NdefFormatable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends AppCompatActivity {

    // Set in onResume, cleared in onPause - lets GeofenceBroadcastReceiver
    // forward a geofence event live to this Activity's WebView when it
    // happens to be open, without holding a permanent reference anywhere
    // that could leak the Activity.
    private static volatile MainActivity activeInstance;

    static MainActivity getActiveInstance() {
        return activeInstance;
    }

    private WebView webView;
    private ProgressBar progressBar;
    private View progressBarIcon;
    private LinearLayout bottomTabBar;
    private View bottomTabBarContainer;
    private View tabIndicator;
    private View tabNotch;
    private TextView offlineBanner;
    private TextView updateBanner;
    private View topAppBar;
    private android.widget.ImageButton moreButton;

    // Offline copy of the CSS/JS/images/fonts the pages load (see AssetCache).
    private AssetCache assetCache;
    private final java.util.Map<String, String> pendingAssets = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile String currentPageUrl = "";
    private volatile boolean currentPageSensitive = false;
    private java.util.concurrent.ExecutorService assetExecutor;
    private static final int MAX_PENDING_ASSETS = 300;
    private View syncPendingBanner;
    private TextView syncPendingText;
    private View syncPendingSendNowButton;

    private String homeUrl;
    private boolean chromeModeExit = false;
    private boolean filecameraEnabled;

    // NFC tap bridge state (see NfcBridge.java / nfc lifecycle methods below).
    private NfcAdapter nfcAdapter;
    private volatile String pendingNfcWriteText;

    // Location & geofencing bridge state (see LocationBridge.java).
    private FusedLocationProviderClient fusedLocationClient;
    private GeofencingClient geofencingClient;
    private ActivityResultLauncher<String[]> locationPermissionLauncher;
    private ActivityResultLauncher<ScanOptions> qrScanLauncher;
    private Runnable pendingLocationAction;

    private ValueCallback<Uri[]> filePathCallback;
    private ActivityResultLauncher<Intent> fileChooserLauncher;
    private ActivityResultLauncher<String[]> cameraMicPermissionLauncher;
    private ActivityResultLauncher<String> storagePermissionLauncher;
    private ActivityResultLauncher<Intent> lockLauncher;
    private boolean lockScreenShowing = false;
    private PermissionRequest pendingWebPermissionRequest;
    private DownloadManager.Request pendingDownloadRequest;
    private String pendingDownloadFileName;

    private long backPressedAt = 0;
    private float edgeDownX = -1f, edgeDownY = 0f;
    private boolean goingBack = false;

    private ConnectivityManager.NetworkCallback networkCallback;
    private final android.os.Handler bannerDebounceHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingBannerUpdate;

    private String lastConfirmedCacheMissUrl;

    private final android.os.Handler watchdogHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable watchdogTick;
    private int watchdogMissedBeats = 0;
    private long watchdogSnackbarShownAt = 0;

    private final List<LinearLayout> tabContainers = new ArrayList<>();
    private final List<String> tabUrls = new ArrayList<>();
    private final List<GradientDrawable> tabBadgeGlow = new ArrayList<>();
    private String currentActiveUrl;

    private static final long MAX_CACHE_BYTES_CAP = 100L * 1024 * 1024;
    private static final long MAX_CACHE_BYTES_FLOOR = 10L * 1024 * 1024;
    private long maxCacheBytes = 25L * 1024 * 1024;
    private android.animation.ObjectAnimator progressPulseAnimator;
    private File offlineCacheDir;

    private android.content.SharedPreferences prefs;
    private JSONArray cachedNavItems;
    private volatile boolean isCurrentlyOnline = true;
    private int cacheWriteCountSinceLastScan = 0;
    private boolean connectivityCallbackRegistered = false;
    private boolean shortcutsRegistered = false;
    private boolean homePrefetchTriggered = false;

    private final android.os.Handler queueRetryHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingQueueRetry;
    private int flushRetryAttempt = 0;
    private static final long[] FLUSH_RETRY_DELAYS_MS = {5_000L, 15_000L, 30_000L, 60_000L};

    private long lastCookieFlushTime = 0;
    private String lastPageUrl;
    private String[] pendingCredentials;                // {username, password, loginPageKey}
    private volatile String activeLoginKey;               // login page whose saved details were last used/saved
    private final java.util.Map<String, Long> lastAutoLoginAtByKey = new java.util.concurrent.ConcurrentHashMap<>();
    private volatile boolean skipAutoLoginOnce = false;
    private volatile long lastAutoLoginAt = 0;
    private static final long COOKIE_FLUSH_MIN_INTERVAL_MS = 2000;

    private String lastDownloadUrl;
    private long lastDownloadTime = 0;
    private static final long DOWNLOAD_DEBOUNCE_MS = 2000;

    private static final long UPDATE_CHECK_MIN_INTERVAL_MS = 60 * 60 * 1000;

    private float cachedDensity = 0f;
    private static final int MAX_CACHE_FILE_COUNT = 1600; // ~800 saved pages (body + meta each)
    private java.util.concurrent.ExecutorService prefetchExecutor;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applyImmersiveTheming();

        webView = findViewById(R.id.webview);
        progressBar = findViewById(R.id.progressBar);
        progressBarIcon = findViewById(R.id.progressBarIcon);
        bottomTabBar = findViewById(R.id.bottomTabBar);
        bottomTabBarContainer = findViewById(R.id.bottomTabBarContainer);
        tabIndicator = findViewById(R.id.tabIndicator);
        tabNotch = findViewById(R.id.tabNotch);
        offlineBanner = findViewById(R.id.offlineBanner);
        offlineBanner.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            attemptRealRefresh();
        });
        updateBanner = findViewById(R.id.updateBanner);
        syncPendingBanner = findViewById(R.id.syncPendingBanner);
        syncPendingText = findViewById(R.id.syncPendingText);
        syncPendingSendNowButton = findViewById(R.id.syncPendingSendNowButton);
        if (syncPendingSendNowButton != null) {
            syncPendingSendNowButton.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                forceSendQueueNow();
            });
        }

        JSONObject config = App.appConfig;
        homeUrl = config.optString("app_url", getString(R.string.app_url));
        filecameraEnabled = config.optBoolean("filecamera_enabled", true);

        // "Chrome mode": for sites that need the real Chrome browser (YouTube refuses to play inside an
        // app's built-in browser). Switched on by the chrome_mode build option, or by ending the app
        // address with #chrome. The site then runs full screen inside this app but rendered by Chrome
        // itself (a Trusted Web Activity - see ChromeHostActivity), and this screen closes.
        boolean chromeMode = config.optBoolean("chrome_mode", false);
        try {
            Uri hu0 = Uri.parse(homeUrl);
            if ("chrome".equalsIgnoreCase(hu0.getFragment())) {
                chromeMode = true;
                homeUrl = hu0.buildUpon().fragment(null).build().toString();
            }
        } catch (Exception ignored) { }
        if (chromeMode && !isPlayHandoff(getIntent())) {   // a <package>://play link (from the Chrome screen) must open the WebView
            String target = homeUrl;
            String dl = resolveDeepLinkUrl(getIntent());
            if (dl != null) target = dl;
            Intent ci = new Intent(this, ChromeHostActivity.class);
            ci.putExtra(ChromeHostActivity.EXTRA_URL, target);
            startActivity(ci);
            chromeModeExit = true;
            finish();
            return;
        }

        // a site's service worker loads files itself: give it the saved copies too
        if (android.os.Build.VERSION.SDK_INT >= 24) {
            final android.content.Context app = getApplicationContext();
            final String home = homeUrl;
            android.webkit.ServiceWorkerController.getInstance().setServiceWorkerClient(new android.webkit.ServiceWorkerClient() {
                @Override
                public WebResourceResponse shouldInterceptRequest(WebResourceRequest request) {
                    return SiteStore.serve(app, home, request);
                }
            });
        }
        SiteStore.warm(this, homeUrl);

        nfcAdapter = NfcAdapter.getDefaultAdapter(this);
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        geofencingClient = LocationServices.getGeofencingClient(this);

        String shortcutUrl = getIntent() != null ? getIntent().getStringExtra("shortcut_url") : null;
        String deepLinkUrl = resolveDeepLinkUrl(getIntent());
        String startUrl = homeUrl;
        if (deepLinkUrl != null) {
            startUrl = deepLinkUrl;
        } else if (shortcutUrl != null && !shortcutUrl.isEmpty()) {
            startUrl = shortcutUrl;
        }
        currentActiveUrl = startUrl;

        offlineCacheDir = new File(getFilesDir(), "webcache");
        if (!offlineCacheDir.exists()) offlineCacheDir.mkdirs();
        maxCacheBytes = computeCacheSizeLimit();
        prefs = getSharedPreferences("webapp2apk_prefs", MODE_PRIVATE);
        assetCache = new AssetCache(new File(getFilesDir(), "webassets"),
                Math.max(20L * 1024 * 1024, maxCacheBytes),
                Uri.parse(homeUrl).getHost(),
                url -> CookieManager.getInstance().getCookie(url));

        setupActivityResultLaunchers();
        setupBackHandling();
        setupWebView();
        updateSyncBanner(getQueueSize());
        setupDownloadListener();
        setupTopBar();
        setupConnectivityBanner();
        setupBottomTabs();
        int savedBg = getSharedPreferences("chrome", MODE_PRIVATE).getInt("bg", 0);
        if (savedBg != 0) applyChromeColor(savedBg);
        checkForAppUpdate();
        maybeShowLockScreen();
        PeriodicRefreshWorker.scheduleIfNeeded(getApplicationContext());
        UpdateWorker.scheduleIfNeeded(getApplicationContext());
        KeepAliveService.start(this);

        PageKeeper.init(this);
        UpdateRelaunch.clearNotification(getApplicationContext());
        HotPages.preload(getApplicationContext(), offlineCacheDir);
        try { getSharedPreferences("pagekeeper", MODE_PRIVATE).edit().putString("ua", webView.getSettings().getUserAgentString()).putString("home", homeUrl.replace("#chrome", "")).apply(); } catch (Exception ignored) { }
        webView.loadUrl(startUrl);

        // The moment the app opens: write every page listed in the site's files.php into the app folder.
        try {
            if (isCurrentlyOnline) PageKeeper.keepAll(this, homeUrl, webView.getSettings().getUserAgentString(), assetCache);
        } catch (Exception ignored) { }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String deepLinkUrl = resolveDeepLinkUrl(intent);
        if (deepLinkUrl != null && webView != null) {
            currentActiveUrl = deepLinkUrl;
            webView.loadUrl(deepLinkUrl);
        }
        handleNfcIntentIfAny(intent);
    }

    /**
     * A VIEW Intent whose data Uri's host matches the web app's own domain
     * (see the AndroidManifest App Links intent-filter) is a deep link -
     * someone tapped a link to this app's site from outside the app
     * (WhatsApp, SMS, a search result) and Android routed it straight here
     * instead of a browser. Anything else (a plain launcher tap, the
     * dynamic-shortcut extra, a notification tap) has no data Uri and
     * this simply returns null so the normal home/shortcut URL logic
     * applies unchanged.
     */
    /**
     * <package-name>://play?url=https://<our site>/... : the site (running in Chrome mode) hands a song over to the app's own
     * WebView, because only the WebView can keep music playing when the app is left (see MediaBridge / BACKGROUND_AUDIO.md).
     */
    private boolean isPlayHandoff(Intent intent) {
        try {
            Uri d = intent != null ? intent.getData() : null;
            return d != null && getPackageName().equalsIgnoreCase(d.getScheme()) && "play".equalsIgnoreCase(d.getHost());
        } catch (Exception e) { return false; }
    }

    private String resolveDeepLinkUrl(Intent intent) {
        if (intent == null || intent.getData() == null) return null;
        Uri data = intent.getData();
        try {
            Uri homeUri = Uri.parse(homeUrl);
            // "Sign in with Google" hand-back: <package-name>://auth?url=https://<our site>/...
            // Only an address on this app's own site is ever opened (never an address from another site).
            if (getPackageName().equalsIgnoreCase(data.getScheme())
                    && ("auth".equalsIgnoreCase(data.getHost()) || "play".equalsIgnoreCase(data.getHost()))) {
                String target = data.getQueryParameter("url");
                if (target == null) return null;
                Uri t = Uri.parse(target);
                if ("https".equalsIgnoreCase(t.getScheme()) && homeUri.getHost() != null
                        && homeUri.getHost().equalsIgnoreCase(t.getHost())) {
                    return t.toString();
                }
                return null;
            }
            if (homeUri.getHost() != null && homeUri.getHost().equalsIgnoreCase(data.getHost())) {
                return data.toString();
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @Override
    protected void onPause() {
        super.onPause();
        activeInstance = null;
        disableNfcForegroundDispatch();
        refreshLeftPage(currentPageUrl);                 // leaving the app = leaving the page: update its saved copy
        // (no 'leave' flag needed: refreshLeftPage ignores pages that are unsaved, sensitive, off-site or checked recently)
        // While a song session is alive the WebView must keep running, or the
        // music stops the moment the app leaves the screen (see MediaBridge).
        boolean musicActive = MediaBridge.isSessionActive();
        if (!musicActive) {
            webView.onPause();
        }
        // With background mode on, the page's own scripts (message polling,
        // timers, notifications) keep running while the app is not on screen.
        if (!musicActive && !KeepAliveService.isEnabled(this)) {
            webView.pauseTimers();
        }
        CookieManager.getInstance().flush();
        OfflineQueueWorker.scheduleIfNeeded(getApplicationContext());
        stopWebViewWatchdog();
    }

    @Override
    protected void onResume() {
        super.onResume();
        activeInstance = this;
        enableNfcForegroundDispatch();
        maybeEnterKioskMode();
        maybeShowLockScreen();
        webView.onResume();
        webView.resumeTimers();
        MediaBridge.onAppVisible(this);
        KeepAliveService.start(this);
        refreshUpdateBanner();
        // Android 13+ needs the person's OK before ANY notification (push,
        // reminders, update-ready, background mode) can show. Ask once, a
        // moment after the app is on screen.
        webView.postDelayed(this::maybeAskNotificationPermission, 1500);
        watchdogMissedBeats = 0;
        startWebViewWatchdog();
        if (prefs != null) prefs.edit().putInt("unread_notification_count", 0).apply();
        ConnectivityManager resumeCm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (resumeCm != null) {
            boolean nowOnline = isOnline(resumeCm);
            if (nowOnline != isCurrentlyOnline) {
                isCurrentlyOnline = nowOnline;
                updateOfflineBanner(isCurrentlyOnline);
            }
            if (isCurrentlyOnline && getQueueSize() > 0) {
                flushOfflineQueue();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (chromeModeExit) return;   // Chrome mode: this screen only handed the site over to Chrome
        if (activeInstance == this) activeInstance = null;
        MediaBridge.shutdown(this);
        stopWebViewWatchdog();
        cancelQueueRetry();
        if (networkCallback != null && connectivityCallbackRegistered) {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null) {
                try {
                    cm.unregisterNetworkCallback(networkCallback);
                } catch (Exception ignored) {
                }
            }
            connectivityCallbackRegistered = false;
        }

        if (progressPulseAnimator != null) {
            progressPulseAnimator.cancel();
            progressPulseAnimator = null;
        }
        if (pendingBannerUpdate != null) {
            bannerDebounceHandler.removeCallbacksAndMessages(null);
            pendingBannerUpdate = null;
        }
        if (webView != null) {
            webView.animate().cancel();
        }
        if (assetExecutor != null) {
            assetExecutor.shutdownNow();
            assetExecutor = null;
        }
        if (prefetchExecutor != null) {
            prefetchExecutor.shutdownNow();
            prefetchExecutor = null;
        }
    }

    private void applyImmersiveTheming() {
        int chromeColor = ContextCompat.getColor(this, R.color.primary_dark_color);
        Window window = getWindow();
        window.setStatusBarColor(chromeColor);
        // Blend the system nav strip into the bottom tab bar so they read as one slim bar.
        int navColor = ContextCompat.getColor(this, R.color.primary_color);
        window.setNavigationBarColor(navColor);

        boolean lightBackground = isColorLight(chromeColor);
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(lightBackground);
        controller.setAppearanceLightNavigationBars(isColorLight(navColor));
    }


    // Pick a vector icon from the tab label / emoji so icons look identical on every phone.
    private int tabIconFor(String label, String icon) {
        String t = (label + " " + icon).toLowerCase();
        if (t.contains("home") || t.contains("\uD83C\uDFE0")) return R.drawable.ic_tab_home;
        if (t.contains("chat") || t.contains("message") || t.contains("\uD83D\uDCAC")) return R.drawable.ic_tab_chat;
        if (t.contains("group") || t.contains("room") || t.contains("team")) return R.drawable.ic_tab_groups;
        if (t.contains("call") || t.contains("phone")) return R.drawable.ic_tab_call;
        if (t.contains("inbox") || t.contains("mail") || t.contains("\u23F3")) return R.drawable.ic_tab_inbox;
        if (t.contains("setting") || t.contains("\u2699")) return R.drawable.ic_tab_settings;
        if (t.contains("profile") || t.contains("user") || t.contains("account") || t.startsWith("me ") || t.contains("\uD83E\uDDD1")) return R.drawable.ic_tab_person;
        if (t.contains("school") || t.contains("class") || t.contains("learn")) return R.drawable.ic_tab_school;
        if (t.contains("notif") || t.contains("alert") || t.contains("bell")) return R.drawable.ic_tab_bell;
        if (t.contains("vote") || t.contains("poll") || t.contains("result")) return R.drawable.ic_tab_vote;
        if (t.contains("search") || t.contains("find")) return R.drawable.ic_tab_search;
        if (t.contains("star") || t.contains("fav")) return R.drawable.ic_tab_star;
        return R.drawable.ic_tab_apps;
    }

    // Colour status bar, top bar, tab bar and nav strip from the page's own background.
    private void applyChromeColor(int bg) {
        Window window = getWindow();
        window.setStatusBarColor(bg);
        window.setNavigationBarColor(bg);
        boolean light = isColorLight(bg);
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(window, window.getDecorView());
        c.setAppearanceLightStatusBars(light);
        c.setAppearanceLightNavigationBars(light);

        if (topAppBar != null) topAppBar.setBackgroundColor(bg);
        int fg = light ? Color.parseColor("#1B1B1F") : Color.WHITE;
        TextView title = findViewById(R.id.topBarTitle);
        if (title != null) title.setTextColor(fg);

        if (bottomTabBarContainer != null) {
            GradientDrawable g = new GradientDrawable();
            g.setColor(bg);
            g.setCornerRadii(new float[]{dpToPx(12), dpToPx(12), dpToPx(12), dpToPx(12), 0, 0, 0, 0});
            bottomTabBarContainer.setBackground(g);
            bottomTabBarContainer.setAlpha(1f);
        }
    }

    private void readPageColor(WebView view) {
        final String js = "(function(){var m=document.querySelector('meta[name=theme-color]');"
                + "if(m&&m.content)return m.content;"
                + "var c=getComputedStyle(document.body).backgroundColor;"
                + "if(!c||c==='rgba(0, 0, 0, 0)'||c==='transparent')c=getComputedStyle(document.documentElement).backgroundColor;"
                + "return c;})()";
        view.evaluateJavascript(js, value -> {
            try {
                if (value == null || value.equals("null")) return;
                String v = value.replace("\"", "").trim();
                int color;
                if (v.startsWith("#")) {
                    color = Color.parseColor(v);
                } else {
                    java.util.regex.Matcher m = java.util.regex.Pattern
                            .compile("rgba?\\(\\s*(\\d+)[,\\s]+(\\d+)[,\\s]+(\\d+)(?:[,\\s/]+([\\d.]+))?").matcher(v);
                    if (!m.find()) return;
                    if (m.group(4) != null && Float.parseFloat(m.group(4)) < 0.5f) return;
                    color = Color.rgb(Integer.parseInt(m.group(1)),
                            Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
                }
                applyChromeColor(color);
                getSharedPreferences("chrome", MODE_PRIVATE).edit().putInt("bg", color).apply();
            } catch (Exception ignored) { }
        });
    }

    private static boolean isColorLight(int color) {
        double luminance = (0.299 * Color.red(color)
                + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color)) / 255.0;
        return luminance > 0.6;
    }

    private void setupActivityResultLaunchers() {
        fileChooserLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (filePathCallback == null) return;
                    Uri[] results = null;
                    if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                        Uri single = result.getData().getData();
                        if (single != null) results = new Uri[]{single};
                    }
                    filePathCallback.onReceiveValue(results);
                    filePathCallback = null;
                });

        cameraMicPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                grants -> {
                    PermissionRequest req = pendingWebPermissionRequest;
                    pendingWebPermissionRequest = null;
                    if (req == null) return;
                    // Grant exactly the things the page asked for AND the person allowed.
                    // (Before, one "no" - for example to the camera - also refused the microphone.)
                    List<String> granted = new ArrayList<>();
                    for (String res : req.getResources()) {
                        String perm = androidPermissionFor(res);
                        if (perm == null) continue;
                        if (res.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE) && !filecameraEnabled) continue;
                        if (ContextCompat.checkSelfPermission(MainActivity.this, perm) == PackageManager.PERMISSION_GRANTED) granted.add(res);
                    }
                    if (granted.isEmpty()) {
                        req.deny();
                        // "Don't ask again" was chosen: Android will not show the prompt any more, so send the person to Settings.
                        if (grants.containsKey(Manifest.permission.RECORD_AUDIO)
                                && !Boolean.TRUE.equals(grants.get(Manifest.permission.RECORD_AUDIO))
                                && !ActivityCompat.shouldShowRequestPermissionRationale(MainActivity.this, Manifest.permission.RECORD_AUDIO)) {
                            showMicBlockedSnackbar();
                        }
                    } else {
                        req.grant(granted.toArray(new String[0]));
                    }
                });

        storagePermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> {
                    if (granted && pendingDownloadRequest != null) {
                        enqueueDownload(pendingDownloadRequest, pendingDownloadFileName);
                    } else if (!granted) {
                        showSnackbar("Download needs storage permission");
                    }
                    pendingDownloadRequest = null;
                    pendingDownloadFileName = null;
                });

        lockLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    // No explicit handling needed either way: App.sessionUnlocked is
                    // what LockActivity actually sets on success, and the next
                    // onResume() re-checks AppLockManager.needsUnlock() and will show
                    // the lock screen again on its own if the person backed out of it
                    // without unlocking.
                    lockScreenShowing = false;
                });

        qrScanLauncher = registerForActivityResult(new ScanContract(), result -> {
            ScanIntentResult scanResult = result;
            if (scanResult.getContents() != null) {
                deliverQrResult(scanResult.getContents(), null);
            } else {
                deliverQrResult(null, "cancelled");
            }
        });

        locationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestMultiplePermissions(),
                grants -> {
                    boolean granted = Boolean.TRUE.equals(grants.get(Manifest.permission.ACCESS_FINE_LOCATION))
                            || Boolean.TRUE.equals(grants.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                    if (granted) {
                        runPendingLocationAction();
                    } else {
                        deliverLocationError("permission_denied");
                        pendingLocationAction = null;
                    }
                });
    }

    /**
     * Shows the App Lock gate on top of the WebView content when App Lock is
     * turned on and this session hasn't been unlocked yet. Safe to call from
     * both onCreate() and onResume() - lockScreenShowing prevents the two
     * from launching it twice for the same lock event, and AppLockManager
     * itself only asks for a real unlock once per "session" (see
     * App.sessionUnlocked).
     */
    private void maybeShowLockScreen() {
        if (lockScreenShowing) return;
        if (AppLockManager.needsUnlock(this)) {
            lockScreenShowing = true;
            lockLauncher.launch(new Intent(this, LockActivity.class));
        }
    }

    /** Reports "Google Chrome" in the Sec-CH-UA client hints. Reflection keeps the build safe on any androidx.webkit version. */
    private void applyChromeClientHints(WebSettings settings) {
        try {
            if (!WebViewFeature.isFeatureSupported("USER_AGENT_METADATA")) return;
            String full = "124.0.0.0";
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("Chrome/(\\d+(?:\\.\\d+){3})").matcher(String.valueOf(settings.getUserAgentString()));
            if (m.find()) full = m.group(1);
            String major = full.substring(0, full.indexOf('.'));
            Class<?> uamC = Class.forName("androidx.webkit.UserAgentMetadata");
            Class<?> uamB = Class.forName("androidx.webkit.UserAgentMetadata$Builder");
            Class<?> bvB = Class.forName("androidx.webkit.UserAgentMetadata$BrandVersion$Builder");
            Object current = WebSettingsCompat.class.getMethod("getUserAgentMetadata", WebSettings.class).invoke(null, settings);
            java.util.List<Object> brands = new java.util.ArrayList<>();
            String[][] defs = { {"Chromium", major, full}, {"Google Chrome", major, full}, {"Not-A.Brand", "99", "99.0.0.0"} };
            for (String[] d : defs) {
                Object b = bvB.getConstructor().newInstance();
                bvB.getMethod("setBrand", String.class).invoke(b, d[0]);
                bvB.getMethod("setMajorVersion", String.class).invoke(b, d[1]);
                bvB.getMethod("setFullVersion", String.class).invoke(b, d[2]);
                brands.add(bvB.getMethod("build").invoke(b));
            }
            Object builder = uamB.getConstructor(uamC).newInstance(current);
            uamB.getMethod("setBrandVersionList", java.util.List.class).invoke(builder, brands);
            uamB.getMethod("setFullVersion", String.class).invoke(builder, full);
            Object meta = uamB.getMethod("build").invoke(builder);
            WebSettingsCompat.class.getMethod("setUserAgentMetadata", WebSettings.class, uamC).invoke(null, settings, meta);
        } catch (Throwable ignored) { /* older WebView: keep default hints */ }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        applySystemThemeBackground();

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setAllowFileAccess(true);

        // The default WebView user agent contains "; wv" and "Version/4.0", which tells YouTube (and Google
        // sign-in) this is an app's embedded browser. YouTube then answers its embedded player with
        // "Sign in to confirm you're not a bot" and the song never plays. Present the same user agent as
        // Chrome on Android instead.
        try {
            String ua = settings.getUserAgentString();
            if (ua != null) {
                ua = ua.replace("; wv)", ")").replace(" Version/4.0", "");
                settings.setUserAgentString(ua);
            }
        } catch (Throwable ignored) { /* keep the default user agent */ }

        // Modern WebView also sends "Sec-CH-UA" client hints that name the browser "Android WebView".
        // Changing the user agent text does not change those, and YouTube reads them. Report Chrome instead.
        applyChromeClientHints(settings);

        // Android WebView adds "X-Requested-With: <package name>" to EVERY request, including the
        // YouTube player a site embeds. Send it only to the app's own site (like the desktop app does),
        // so third parties such as YouTube see an ordinary page request instead of an app client.
        try {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                Uri hu = Uri.parse(homeUrl);
                if (hu.getScheme() != null && hu.getHost() != null) {
                    java.util.Set<String> allow = new java.util.HashSet<>();
                    allow.add(hu.getScheme() + "://" + hu.getHost() + (hu.getPort() > 0 ? ":" + hu.getPort() : ""));
                    WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, allow);
                }
            }
        } catch (Throwable ignored) { /* older WebView: header behaves as before */ }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true);
        }

        settings.setOffscreenPreRaster(true);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        webView.addJavascriptInterface(new OfflineQueueBridge(), "AndroidOfflineQueue");
        webView.addJavascriptInterface(new RetryBridge(), "AndroidRetry");
        webView.addJavascriptInterface(new CredentialBridge(), "AndroidCredentials");
        // Lets the web app itself trigger Android's native share sheet with
        // real content (an invoice line, a receipt PDF) - not just the
        // "share this page's URL" the floating share button already does.
        // Call from the page as: AndroidShare.shareText("...") or
        // AndroidShare.shareFileBase64(base64Data, "receipt.pdf", "application/pdf").
        webView.addJavascriptInterface(new ShareBridge(this), "AndroidShare");
        // Print bridge - window.print() on the site gets overridden (see
        // onPageFinished below) to call this instead.
        webView.addJavascriptInterface(new PrintBridge(this, webView), "AndroidPrint");
        // QR/barcode scanner - AndroidScanQR.scan() from the page's JS.
        webView.addJavascriptInterface(new QrScanBridge(this), "AndroidScanQR");
        // NFC tap bridge - AndroidNfc.isAvailable() / writeTextOnNextTap(...).
        webView.addJavascriptInterface(new NfcBridge(this), "AndroidNfc");
        // Device-only scheduled reminders, no server/push needed.
        webView.addJavascriptInterface(new LocalNotifyBridge(this), "AndroidNotify");
        // One-shot location + geofencing.
        webView.addJavascriptInterface(new LocationBridge(this), "AndroidLocation");
        // Background music: lets a web player keep playing with the app in the
        // background / screen locked, with a notification + lock-screen controls.
        webView.addJavascriptInterface(new MediaBridge(this, webView), "AndroidMedia");
        // Empty app-data folder the website can fill with its own pics, videos,
        // files (see StorageBridge / APP_STORAGE.md). window.AndroidStorage.
        webView.addJavascriptInterface(new StorageBridge(this, webView, homeUrl), "AndroidStorage");
        webView.addJavascriptInterface(new DbBridge(this, webView, homeUrl), "AndroidDB");
        KeepAliveWebView.installFrameScript(webView);   // YouTube frames: stay "visible" while a song plays

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(webView, true);


        webView.setWebViewClient(new WebViewClient() {
            private boolean cacheRetryInProgress = false;

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                WebResourceResponse kept = SiteStore.serve(MainActivity.this, homeUrl, request);
                if (kept != null) return kept;
                // Files the site saved in its app-data folder: https://<site>/__appdata__/...
                WebResourceResponse stored = StorageBridge.serve(MainActivity.this,
                        Uri.parse(homeUrl).getHost(), request.getUrl(), request.getRequestHeaders());
                if (stored != null) return stored;
                if (!request.isForMainFrame()) return handleSubresource(request);
                return maybeServeFromOfflineCache(request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme();
                if (scheme == null) return false;

                if (!scheme.equals("http") && !scheme.equals("https")) {
                    return openExternally(uri);
                }

                String path = uri.getPath();
                if (path != null && path.toLowerCase().contains("logout")) {
                    CredentialVault.clear(getApplicationContext(), activeLoginKey);   // only the sign-in that was in use
                    pendingCredentials = null;
                    skipAutoLoginOnce = true;
                    HotPages.clear();            // forget in-memory pages of the person who just signed out
                    AppDbSync.clearData(getApplicationContext());   // and their stored database data
                }

                Uri homeUri = Uri.parse(homeUrl);
                if (homeUri.getHost() != null && homeUri.getHost().equalsIgnoreCase(uri.getHost())) {
                    return false;
                }

                return openExternally(uri);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                super.onPageStarted(view, url, favicon);
                final String leavingUrl = currentPageUrl;
                currentPageUrl = url == null ? "" : url;
                if (leavingUrl != null && !leavingUrl.isEmpty() && !stripFrag(leavingUrl).equals(stripFrag(currentPageUrl))) {
                    refreshLeftPage(leavingUrl);          // the person just left that page: check it for a newer version now
                }
                try {
                    currentPageSensitive = url == null || isSensitiveUrl(Uri.parse(url));
                } catch (Exception e) {
                    currentPageSensitive = true;
                }
                // No dimming and no spinner while a page opens: pages are saved on the phone and show instantly.
                view.animate().cancel();
                view.setAlpha(1f);

                // Keep this page's full code in the app folder from a background thread: it carries on even if the
                // person leaves the page after 2 seconds.
                try {
                    if (url != null && !currentPageSensitive && isCurrentlyOnline && PageKeeper.snapshotFor(MainActivity.this, Uri.parse(url)) == null) {
                        PageKeeper.keep(MainActivity.this, url, homeUrl, view.getSettings().getUserAgentString(), assetCache);
                    }
                } catch (Exception ignored) { }

                if (!shortcutsRegistered) {
                    shortcutsRegistered = true;
                    setupHomeScreenShortcuts();
                }
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                super.doUpdateVisitedHistory(view, url, isReload);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (!request.isForMainFrame()) return;

                ConnectivityManager cmCheck = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                boolean actuallyOffline = cmCheck == null || !isOnline(cmCheck);

                if (!actuallyOffline) {
                    return;
                }

                if (isCurrentlyOnline) {
                    isCurrentlyOnline = false;
                    updateOfflineBanner(false);
                }

                // Read the cached copy directly and render it immediately,
                // rather than retrying the navigation through the network
                // stack again and hoping shouldInterceptRequest catches the
                // second attempt in time. That retry-based approach depended
                // on a second real network round trip landing before another
                // timeout/failure, which only won the race intermittently -
                // observed succeeding roughly 1 in 7 attempts - and otherwise
                // left Chromium's own "ERR_NAME_NOT_RESOLVED" page on screen.
                // Loading the bytes we already have on disk here removes
                // that race entirely: either the page is cached and appears
                // instantly, or it isn't and we go straight to offline.html.
                String failedUrl = request.getUrl().toString();
                String[] cachedPage = loadCachedPageDirect(Uri.parse(failedUrl));
                if (cachedPage != null) {
                    view.loadDataWithBaseURL(failedUrl, cachedPage[0], cachedPage[1], cachedPage[2], failedUrl);
                } else {
                    view.loadUrl("file:///android_asset/offline.html");
                }
            }

            /**
             * Synchronous, no-network read of whatever this app already has
             * cached for the given URL. Returns {html, mimeType, encoding},
             * or null if nothing is cached for it. Deliberately separate from
             * serveFromCacheFile (which returns a WebResourceResponse stream
             * for shouldInterceptRequest) since onReceivedError needs the
             * content as a String to hand to loadDataWithBaseURL instead.
             */
            private String[] loadCachedPageDirect(Uri uri) {
                String cacheKey = sha256(uri.toString());
                File bodyFile = new File(offlineCacheDir, cacheKey + ".body.gz");
                File metaFile = new File(offlineCacheDir, cacheKey + ".meta");
                if (!bodyFile.exists() || !metaFile.exists()) return null;

                try {
                    String[] meta = readMetaParts(metaFile);
                    String mimeType = meta != null && !meta[0].isEmpty() ? meta[0] : "text/html";
                    String encoding = meta != null && !meta[1].isEmpty() ? meta[1] : "UTF-8";
                    byte[] data = readAllBytes(new java.util.zip.GZIPInputStream(new FileInputStream(bodyFile)));
                    String html = new String(data, encoding);
                    return new String[]{html, mimeType, encoding};
                } catch (Exception e) {
                    return null;
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                recreate();   // Android killed the page engine: rebuild instead of staying blank
                return true;
            }

            @Override
            public void onPageCommitVisible(WebView view, String url) {
                // Quick slide + fade so switching pages feels like an app (forward slides in from the right, back from the left).
                try {
                    float d = getResources().getDisplayMetrics().density;
                    view.animate().cancel();
                    view.setTranslationX((goingBack ? -1 : 1) * 28 * d);
                    view.setAlpha(0.6f);
                    view.animate().translationX(0f).alpha(1f).setDuration(160).start();
                } catch (Exception ignored) { }
                goingBack = false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);

                Uri currentUri = url != null ? Uri.parse(url) : null;
                boolean cameFromLogin = lastPageUrl != null && isSensitiveUrl(Uri.parse(lastPageUrl));
                boolean nowOnNonLoginPage = currentUri == null || !isSensitiveUrl(currentUri);
                if (cameFromLogin && nowOnNonLoginPage) {
                    CookieManager.getInstance().flush();
                    lastCookieFlushTime = System.currentTimeMillis();
                    if (pendingCredentials != null) {
                        CredentialVault.save(getApplicationContext(), pendingCredentials[2], pendingCredentials[0], pendingCredentials[1]);
                        activeLoginKey = pendingCredentials[2];
                        pendingCredentials = null;
                    }
                } else {
                    maybeFlushCookies();
                }
                lastPageUrl = url;
                readPageColor(view);

                injectOfflineQueueScript(view, url);
                injectPrintOverrideScript(view);
                registerPushToken(view, url);   // tell the site which phone to send this person's notifications to

                final long visualStateRequestId = System.currentTimeMillis();
                final boolean[] revealed = {false};
                Runnable reveal = () -> {
                    if (revealed[0]) return;
                    revealed[0] = true;
                    progressBar.setVisibility(View.GONE);
                    progressBarIcon.setVisibility(View.GONE);
                    stopProgressPulse();
                    view.setAlpha(1f);
                };
                view.postVisualStateCallback(visualStateRequestId, new WebView.VisualStateCallback() {
                    @Override
                    public void onComplete(long requestId) {
                        reveal.run();
                    }
                });
                view.postDelayed(reveal, 1200);

                if (!homePrefetchTriggered && homeUrl.equals(url)) {
                    homePrefetchTriggered = true;
                    prefetchNavTabs();
                    // Save the whole site on the phone (first launch, then about twice a day on Wi-Fi).
                    if (isCurrentlyOnline && PageSync.instantEnabled(MainActivity.this)
                            && System.currentTimeMillis() - PageSync.lastSync(MainActivity.this) > 12L * 60 * 60 * 1000
                            && shouldDoBackgroundWork()) {
                        PageSync.start(getApplicationContext(), homeUrl, false, null);
                    }
                }

                // Remember every link on this page (including ones the site's JS built)
                // so the next sync saves those pages too.
                if (isCurrentlyOnline && url != null && !isSensitiveUrl(Uri.parse(url))) {
                    view.evaluateJavascript(
                            "(function(){try{return JSON.stringify(Array.prototype.map.call(document.querySelectorAll('a[href]'),function(a){return a.href}).slice(0,300))}catch(e){return '[]'}})()",
                            value -> {
                                try {
                                    Object v = new org.json.JSONTokener(value).nextValue();
                                    if (!(v instanceof String)) return;
                                    org.json.JSONArray arr = new org.json.JSONArray((String) v);
                                    final List<String> links = new ArrayList<>();
                                    for (int i = 0; i < arr.length(); i++) links.add(arr.getString(i));
                                    links.add(url);
                                    new Thread(() -> PageSync.noteLinks(getApplicationContext(), homeUrl, links)).start();
                                } catch (Exception ignored) {}
                            });
                }

                if (isCurrentlyOnline && url != null) {
                    cachePageInBackground(url);
                    // Save the page's CSS/JS/images shortly after it settles, so
                    // late-loading files are included too.
                    view.postDelayed(MainActivity.this::flushAssetsInBackground, 2500);
                }

                cacheRetryInProgress = false;
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                // Pull-to-refresh removed - nothing to update here anymore.
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (!filecameraEnabled) return false;
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                fileChooserLauncher.launch(Intent.createChooser(intent, "Choose file"));
                return true;
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                // The page (getUserMedia) asks for the microphone and/or the camera.
                // Microphone: always allowed (voice notes, calls). Camera: only when the app has file/camera access on.
                runOnUiThread(() -> {
                    List<String> toRequest = new ArrayList<>();
                    boolean anyKnown = false;
                    for (String res : request.getResources()) {
                        String perm = androidPermissionFor(res);
                        if (perm == null) continue;                                   // unknown kind: never granted
                        if (res.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE) && !filecameraEnabled) continue;
                        anyKnown = true;
                        if (ContextCompat.checkSelfPermission(MainActivity.this, perm) != PackageManager.PERMISSION_GRANTED && !toRequest.contains(perm)) toRequest.add(perm);
                    }
                    if (!anyKnown) { request.deny(); return; }
                    if (toRequest.isEmpty()) {
                        grantAllowedResources(request);
                        return;
                    }
                    // a newer request replaces an unanswered older one
                    if (pendingWebPermissionRequest != null) { try { pendingWebPermissionRequest.deny(); } catch (Exception ignored) {} }
                    pendingWebPermissionRequest = request;
                    cameraMicPermissionLauncher.launch(toRequest.toArray(new String[0]));
                });
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest request) {
                if (pendingWebPermissionRequest == request) pendingWebPermissionRequest = null;
            }
        });
    }

    /** Which Android permission a WebView resource needs (null = something we never grant). */
    private String androidPermissionFor(String webResource) {
        if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(webResource)) return Manifest.permission.RECORD_AUDIO;
        if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(webResource)) return Manifest.permission.CAMERA;
        return null;
    }

    private void grantAllowedResources(PermissionRequest request) {
        List<String> ok = new ArrayList<>();
        for (String res : request.getResources()) {
            String perm = androidPermissionFor(res);
            if (perm == null) continue;
            if (res.equals(PermissionRequest.RESOURCE_VIDEO_CAPTURE) && !filecameraEnabled) continue;
            if (ContextCompat.checkSelfPermission(this, perm) == PackageManager.PERMISSION_GRANTED) ok.add(res);
        }
        if (ok.isEmpty()) request.deny(); else request.grant(ok.toArray(new String[0]));
    }

    /** Microphone was refused with "don't ask again": offer a one-tap way to the app's Settings page. */
    private void showMicBlockedSnackbar() {
        View root = findViewById(android.R.id.content);
        Snackbar snackbar = Snackbar.make(root, "Microphone is blocked for this app.", Snackbar.LENGTH_LONG);
        snackbar.setBackgroundTint(ContextCompat.getColor(this, R.color.primary_dark_color));
        snackbar.setTextColor(ContextCompat.getColor(this, android.R.color.white));
        snackbar.setActionTextColor(ContextCompat.getColor(this, android.R.color.white));
        snackbar.setAction("Open settings", v -> {
            try {
                Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception ignored) {}
        });
        snackbar.show();
    }

    /**
     * Files a page loads besides its own HTML (CSS, scripts, images, fonts).
     * Offline: serve the saved copy if there is one. Online: let WebView load
     * the file as usual, and just note it so it can be saved afterwards.
     * Runs on a WebView background thread - touches no views.
     */
    private WebResourceResponse handleSubresource(WebResourceRequest request) {
        try {
            if (!"GET".equalsIgnoreCase(request.getMethod())) return null;
            Uri uri = request.getUrl();
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) return null;
            String url = uri.toString();

            if (!isCurrentlyOnline) {
                return assetCache != null ? assetCache.serve(url) : null;
            }

            if (currentPageSensitive || assetCache == null) return null;
            boolean isStatic = AssetCache.looksStatic(url, request.getRequestHeaders());
            if (isStatic && PageSync.instantEnabled(this)) {
                // saved on the phone already -> no network wait at all
                WebResourceResponse local = assetCache.serve(url);
                if (local != null) {
                    if (pendingAssets.size() < MAX_PENDING_ASSETS) pendingAssets.put(url, currentPageUrl); // refresh later
                    return local;
                }
            }
            if (pendingAssets.size() >= MAX_PENDING_ASSETS) return null;
            if (isStatic) {
                pendingAssets.put(url, currentPageUrl);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** Downloads (once, then refreshed daily) the static files noted while the page loaded. */
    private void flushAssetsInBackground() {
        if (assetCache == null || pendingAssets.isEmpty() || !isCurrentlyOnline) return;
        final java.util.Map<String, String> batch = new java.util.LinkedHashMap<>(pendingAssets);
        pendingAssets.clear();

        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean metered = cm != null && androidx.core.net.ConnectivityManagerCompat.isActiveNetworkMetered(cm);
        // keep mobile-data use small; Wi-Fi gets a bigger allowance
        final AssetCache.Budget budget = metered
                ? new AssetCache.Budget(80, 3L * 1024 * 1024)
                : new AssetCache.Budget(150, 12L * 1024 * 1024);

        if (assetExecutor == null || assetExecutor.isShutdown()) {
            assetExecutor = java.util.concurrent.Executors.newSingleThreadExecutor();
        }
        try {
            assetExecutor.submit(() -> {
                try {
                    assetCache.fetchAll(batch, budget);
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------
    // Top app bar + three-dot menu
    // ------------------------------------------------------------------
    // The menu is a popup anchored to the dots. Tapping anywhere outside it
    // dismisses it (and that tap is swallowed, so nothing underneath fires).
    // "Back" is deliberately not in the menu: the phone's back button/gesture
    // already walks back through the page history (see setupBackHandling).

    private void setupTopBar() {
        topAppBar = findViewById(R.id.topAppBar);
        moreButton = findViewById(R.id.moreButton);
        TextView title = findViewById(R.id.topBarTitle);

        // Readable title/icon colour on whatever bar colour the app uses.
        int barColor = ContextCompat.getColor(this, R.color.primary_dark_color);
        int fg = isColorLight(barColor) ? Color.parseColor("#1B1B1F") : Color.WHITE;
        title.setTextColor(fg);

        moreButton.setOnClickListener(v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            showOverflowMenu(v);
        });

        // Tiny floating menu button: drag it anywhere, it snaps to the nearest side.
        final float[] down = new float[4];
        final boolean[] moved = {false};
        moreButton.setOnTouchListener((v, e) -> {
            View parent = (View) v.getParent();
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down[0] = e.getRawX(); down[1] = e.getRawY();
                    down[2] = v.getTranslationX(); down[3] = v.getTranslationY();
                    moved[0] = false;
                    v.setAlpha(0.95f);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - down[0], dy = e.getRawY() - down[1];
                    if (Math.abs(dx) > dpToPx(6) || Math.abs(dy) > dpToPx(6)) moved[0] = true;
                    if (moved[0]) {
                        float maxX = 0f, minX = -(parent.getWidth() - v.getWidth() - dpToPx(4));
                        float minY = -v.getTop() + dpToPx(8);
                        float maxY = parent.getHeight() - v.getTop() - v.getHeight() - dpToPx(8);
                        v.setTranslationX(Math.max(minX, Math.min(maxX, down[2] + dx)));
                        v.setTranslationY(Math.max(minY, Math.min(maxY, down[3] + dy)));
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    v.setAlpha(0.55f);
                    if (!moved[0]) {
                        v.performClick();
                    } else {
                        float minX = -(parent.getWidth() - v.getWidth() - dpToPx(4));
                        boolean left = v.getTranslationX() < minX / 2f;
                        v.animate().translationX(left ? minX : 0f).setDuration(160).start();
                    }
                    return true;
            }
            return false;
        });
    }

    private void showOverflowMenu(View anchor) {
        androidx.appcompat.widget.PopupMenu menu =
                new androidx.appcompat.widget.PopupMenu(this, anchor, Gravity.END);
        menu.getMenuInflater().inflate(R.menu.main_overflow, menu.getMenu());

        // Forward is only usable when there is a page to go forward to.
        menu.getMenu().findItem(R.id.action_forward)
                .setEnabled(webView != null && webView.canGoForward());

        menu.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_refresh) {
                attemptRealRefresh();
                return true;
            } else if (id == R.id.action_forward) {
                if (webView != null && webView.canGoForward()) webView.goForward();
                return true;
            } else if (id == R.id.action_settings) {
                startActivity(new Intent(this, SettingsActivity.class));
                return true;
            }
            return false;
        });
        menu.show();
    }

    private WebResourceResponse maybeServeFromOfflineCache(WebResourceRequest request) {
        if (!"GET".equalsIgnoreCase(request.getMethod())) return null;

        Uri uri = request.getUrl();
        String scheme = uri.getScheme();
        if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) return null;

        Uri homeUri = Uri.parse(homeUrl);
        if (homeUri.getHost() == null || !homeUri.getHost().equalsIgnoreCase(uri.getHost())) {
            return null;
        }

        if (isSensitiveUrl(uri)) {
            return null;
        }

        String cacheKey = sha256(uri.toString());
        File bodyFile = new File(offlineCacheDir, cacheKey + ".body.gz");
        File metaFile = new File(offlineCacheDir, cacheKey + ".meta");

        // FASTEST PATH: the page is already in memory - answer the tap at once (no disk read, no gunzip, no network wait).
        if (request.isForMainFrame() && uri.getQuery() == null) {
            byte[] hot = HotPages.get(uri.toString());
            if (hot != null) {
                // (saved pages are refreshed when the person LEAVES them - see refreshLeftPage - never while opening/viewing)
                try {
                    java.util.Map<String, String> hh = new java.util.HashMap<>();
                    hh.put("Cache-Control", "no-store");
                    return new WebResourceResponse("text/html", "UTF-8", 200, "OK", hh, new java.io.ByteArrayInputStream(hot));
                } catch (Exception ignored) { }
            }
        }

        // SAVED PAGES ONLY: a page that is saved on the phone always opens from the saved copy, online or offline.
        // A page that is not saved yet is downloaded and saved first (fetchAndCache below), then shown from that copy.
        boolean plainPage = request.isForMainFrame() && uri.getQuery() == null;
        boolean haveSaved = plainPage && (PageKeeper.snapshotFor(this, uri) != null || (bodyFile.exists() && metaFile.exists()));
        if (!isCurrentlyOnline || haveSaved) {
            // Prefer the snapshot written by PageKeeper (shell + the page's full code) when it is newer than the
            // app's own cached copy, or when the app has no cached copy of this page at all.
            if (request.isForMainFrame() && uri.getQuery() == null) {
                File snap = PageKeeper.snapshotFor(this, uri);
                if (snap != null && (!bodyFile.exists() || snap.lastModified() > bodyFile.lastModified())) {
                    WebResourceResponse r = serveSnapshot(snap);
                    if (r != null) return r;
                }
            }
            WebResourceResponse cached = serveFromCacheFile(bodyFile, metaFile, uri);
            if (cached == null && request.isForMainFrame() && uri.getQuery() == null) {
                File snap = PageKeeper.snapshotFor(this, uri);
                if (snap != null) return serveSnapshot(snap);
            }
            if (cached != null || !isCurrentlyOnline) return cached;
            // saved copy unreadable: fall through and download it again
        }

        // The OS can report a validated network even when a carrier is
        // transparently redirecting every request to its own page (e.g.
        // MTN's "no data bundle" walled garden) - that looks like a normal
        // successful page load to WebView's own network stack, since it's a
        // real 200 response, just from the wrong host. For the main page
        // navigation, route through our own connection (which follows
        // redirects itself) so we can check where it actually landed,
        // instead of trusting WebView's built-in fetch blindly.
        if (request.isForMainFrame()) {
            // INSTANT PAGES: if this page is already saved on the phone, show it
            // right now and quietly refresh the saved copy in the background, so
            // the next tap has the newest version. Only the page's own JS then
            // fetches the changing data.
            return fetchAndCache(uri, bodyFile, metaFile);
        }

        return null;
    }

    /** Serves a snapshot file written by PageKeeper as the page. */
    private WebResourceResponse serveSnapshot(File snap) {
        try {
            java.util.Map<String, String> headers = new java.util.HashMap<>();
            headers.put("Cache-Control", "no-store");
            return new WebResourceResponse("text/html", "UTF-8", 200, "OK", headers, new java.io.FileInputStream(snap));
        } catch (Exception e) {
            return null;
        }
    }

    private final java.util.Map<String, Long> lastRevalidate = new java.util.concurrent.ConcurrentHashMap<>();

    /** Re-downloads a saved page (conditional request) without making the person wait. */
    private static String stripFrag(String u) {
        if (u == null) return "";
        int i = u.indexOf('#');
        return i < 0 ? u : u.substring(0, i);
    }

    private final java.util.Map<String, Long> lastLeaveCheck = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Called when the person leaves a page (opens another one, or leaves the app): checks whether the site has a newer
     * version of that page's code and, only if so, downloads it into the saved copy. The page on screen is never touched,
     * so the next time it is opened it is already the newest saved version.
     */
    private void refreshLeftPage(final String leftUrl) {
        try {
            if (leftUrl == null || leftUrl.isEmpty() || !isCurrentlyOnline) return;
            final String clean = stripFrag(leftUrl);
            final Uri u = Uri.parse(clean);
            String scheme = u.getScheme();
            if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) return;
            Uri home = Uri.parse(homeUrl.replace("#chrome", ""));
            if (u.getHost() == null || !u.getHost().equalsIgnoreCase(home.getHost())) return;
            if (u.getQuery() != null || isSensitiveUrl(u)) return;
            long now = System.currentTimeMillis();
            Long last = lastLeaveCheck.get(clean);
            if (last != null && now - last < 30_000L) return;
            lastLeaveCheck.put(clean, now);
            final String ua = webView.getSettings().getUserAgentString();
            final Context app = getApplicationContext();
            if (prefetchExecutor == null || prefetchExecutor.isShutdown()) {
                prefetchExecutor = java.util.concurrent.Executors.newFixedThreadPool(2);
            }
            prefetchExecutor.submit(() -> {
                try {
                    if (AppDbSync.checkPage(app, homeUrl.replace("#chrome", ""), ua, assetCache, clean)) HotPages.remove(clean);
                } catch (Throwable ignored) { }
            });
        } catch (Throwable ignored) { }
    }

    private void revalidatePageInBackground(final Uri uri, final File bodyFile, final File metaFile) {
        try {
            final String key = uri.toString();
            long now = System.currentTimeMillis();
            Long last = lastRevalidate.get(key);
            if (last != null && now - last < 60_000L) return;
            lastRevalidate.put(key, now);
            if (prefetchExecutor == null || prefetchExecutor.isShutdown()) {
                prefetchExecutor = java.util.concurrent.Executors.newFixedThreadPool(2);
            }
            prefetchExecutor.submit(() -> {
                try { fetchAndCache(uri, bodyFile, metaFile); } catch (Exception ignored) {}
            });
        } catch (Exception ignored) {}
    }

    /**
     * True if actualHost is the same site as requestedHost, or a subdomain
     * of it (or vice versa) - e.g. "cdn.example.com" counts as the same
     * site as "example.com". Anything else (like a carrier's own domain) is
     * treated as an off-site redirect.
     */
    private boolean isSameSiteHost(String requestedHost, String actualHost) {
        if (requestedHost == null || actualHost == null) return false;
        if (requestedHost.equalsIgnoreCase(actualHost)) return true;
        String reqLower = requestedHost.toLowerCase();
        String actLower = actualHost.toLowerCase();
        return actLower.endsWith("." + reqLower) || reqLower.endsWith("." + actLower);
    }

    private static final String[] SENSITIVE_URL_KEYWORDS = {
            "login", "logout", "signin", "signup", "checkout", "payment", "cart"
    };

    private boolean isSensitiveUrl(Uri uri) {
        String path = uri.getPath();
        if (path == null) return false;
        String lower = path.toLowerCase();
        for (String keyword : SENSITIVE_URL_KEYWORDS) {
            if (lower.contains(keyword)) return true;
        }
        return false;
    }

    private WebResourceResponse fetchAndCache(Uri uri, File bodyFile, File metaFile) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL(uri.toString()).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; WebApp2Apk offline cache)");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            conn.setRequestProperty("Connection", "keep-alive");

            CookieManager cookieManager = CookieManager.getInstance();
            String cookie = cookieManager.getCookie(uri.toString());
            if (cookie != null) conn.setRequestProperty("Cookie", cookie);

            String[] existingMeta = readMetaParts(metaFile);
            if (existingMeta != null) {
                if (!existingMeta[2].isEmpty()) conn.setRequestProperty("If-None-Match", existingMeta[2]);
                if (!existingMeta[3].isEmpty()) conn.setRequestProperty("If-Modified-Since", existingMeta[3]);
            }

            int status = conn.getResponseCode();

            // conn.getURL() reflects the final URL after HttpURLConnection
            // followed any redirects. If that landed on a completely
            // different site than what was requested, this almost
            // certainly isn't a real page from the app's own server - it's
            // a carrier/proxy walled-garden page (e.g. "buy a data bundle")
            // masquerading as a normal 200 response. Refuse it and serve
            // the cached copy instead of ever showing it.
            String finalHost = conn.getURL() != null ? conn.getURL().getHost() : null;
            final String finalPath = conn.getURL() != null ? conn.getURL().getPath() : null;
            if (!isSameSiteHost(uri.getHost(), finalHost)) {
                conn.disconnect();
                return serveFromCacheFile(bodyFile, metaFile, uri);
            }

            if (status == 304 && bodyFile.exists()) {
                conn.disconnect();
                bodyFile.setLastModified(System.currentTimeMillis());
                return serveFromCacheFile(bodyFile, metaFile, uri);
            }

            if (status >= 200 && status < 300) {
                Map<String, List<String>> headers = conn.getHeaderFields();
                List<String> setCookies = headers.get("Set-Cookie");
                if (setCookies != null) {
                    for (String sc : setCookies) cookieManager.setCookie(uri.toString(), sc);
                    maybeFlushCookies();
                }

                String contentType = conn.getContentType();
                String mimeType = "text/html";
                String encoding = "UTF-8";
                if (contentType != null) {
                    String[] parts = contentType.split(";");
                    mimeType = parts[0].trim();
                    for (String p : parts) {
                        p = p.trim();
                        if (p.toLowerCase().startsWith("charset=")) {
                            encoding = p.substring(8).trim();
                        }
                    }
                }

                String etag = conn.getHeaderField("ETag");
                String lastModified = conn.getHeaderField("Last-Modified");

                boolean serverGzipped = "gzip".equalsIgnoreCase(conn.getContentEncoding());
                InputStream responseStream = conn.getInputStream();
                if (serverGzipped) responseStream = new java.util.zip.GZIPInputStream(responseStream);

                byte[] data = readAllBytes(responseStream);
                conn.disconnect();

                writeGzipFileQuietly(bodyFile, data);
                if (mimeType != null && mimeType.toLowerCase().contains("html")
                        && uri.getPath() != null && uri.getPath().equals(finalPath)     // not a redirect (e.g. to a login page)
                        && !isSensitiveUrl(uri)) {
                    PageKeeper.saveFromResponse(uri.toString(), data, encoding);
                    if (uri.getQuery() == null) HotPages.put(uri.toString(), data);   // a page opened even once is kept in the app folder
                }
                writeFileQuietly(metaFile, buildMetaString(mimeType, encoding, etag, lastModified).getBytes("UTF-8"));
                maybeEnforceCacheSizeLimit();

                Map<String, String> responseHeaders = new HashMap<>();
                responseHeaders.put("Cache-Control", "no-store");
                return new WebResourceResponse(mimeType, encoding, 200, "OK",
                        responseHeaders, new ByteArrayInputStream(data));
            } else {
                conn.disconnect();
            }
        } catch (Exception networkFailed) {
        }

        return serveFromCacheFile(bodyFile, metaFile, uri);
    }

    private String[] readMetaParts(File metaFile) {
        if (!metaFile.exists()) return null;
        try {
            String meta = new String(readAllBytes(new FileInputStream(metaFile)), "UTF-8");
            String[] parts = meta.split("\\|", -1);
            String[] result = new String[4];
            for (int i = 0; i < 4; i++) result[i] = i < parts.length ? parts[i] : "";
            return result;
        } catch (Exception e) {
            return null;
        }
    }

    private String buildMetaString(String mimeType, String encoding, String etag, String lastModified) {
        return mimeType + "|" + encoding + "|" + (etag != null ? etag : "") + "|" + (lastModified != null ? lastModified : "");
    }

    private WebResourceResponse serveFromCacheFile(File bodyFile, File metaFile, Uri uri) {
        if (bodyFile.exists() && metaFile.exists()) {
            try {
                String[] meta = readMetaParts(metaFile);
                String mimeType = meta != null && !meta[0].isEmpty() ? meta[0] : "text/html";
                String encoding = meta != null && !meta[1].isEmpty() ? meta[1] : "UTF-8";
                InputStream stream = new java.util.zip.GZIPInputStream(new FileInputStream(bodyFile));
                Map<String, String> headers = new HashMap<>();
                headers.put("Cache-Control", "no-store");
                return new WebResourceResponse(mimeType, encoding, 200, "OK", headers, stream);
            } catch (Exception ignored) {
                lastConfirmedCacheMissUrl = uri.toString();
                return null;
            }
        }

        lastConfirmedCacheMissUrl = uri.toString();
        return null;
    }

    private static byte[] readAllBytes(InputStream in) throws java.io.IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int n;
        while ((n = in.read(chunk)) != -1) buffer.write(chunk, 0, n);
        in.close();
        return buffer.toByteArray();
    }

    private static void writeFileQuietly(File file, byte[] data) {
        try (FileOutputStream fos = new FileOutputStream(file)) {
            fos.write(data);
        } catch (Exception ignored) {
        }
    }

    private static void writeGzipFileQuietly(File file, byte[] data) {
        try (FileOutputStream fos = new FileOutputStream(file);
             java.util.zip.GZIPOutputStream gzos = new java.util.zip.GZIPOutputStream(fos)) {
            gzos.write(data);
        } catch (Exception ignored) {
        }
    }

    private static String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(input.hashCode());
        }
    }

    private void maybeEnforceCacheSizeLimit() {
        cacheWriteCountSinceLastScan++;
        if (cacheWriteCountSinceLastScan < 5) return;
        cacheWriteCountSinceLastScan = 0;
        enforceCacheSizeLimit();
    }

    private void enforceCacheSizeLimit() {
        File[] files = offlineCacheDir.listFiles();
        if (files == null) return;
        long total = 0;
        for (File f : files) total += f.length();

        boolean overSize = total > maxCacheBytes;
        boolean overCount = files.length > MAX_CACHE_FILE_COUNT;
        if (!overSize && !overCount) return;

        Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        int remaining = files.length;
        for (File f : files) {
            boolean stillOverSize = total > maxCacheBytes;
            boolean stillOverCount = remaining > MAX_CACHE_FILE_COUNT;
            if (!stillOverSize && !stillOverCount) break;
            total -= f.length();
            remaining--;
            f.delete();
        }
    }

    private long computeCacheSizeLimit() {
        try {
            android.os.StatFs stat = new android.os.StatFs(getFilesDir().getPath());
            long freeBytes = stat.getAvailableBytes();
            long budget = freeBytes / 20;
            return Math.max(MAX_CACHE_BYTES_FLOOR, Math.min(MAX_CACHE_BYTES_CAP, budget));
        } catch (Exception e) {
            return MAX_CACHE_BYTES_FLOOR;
        }
    }


    private static final long MAX_QUEUEABLE_FILE_BYTES = 4L * 1024 * 1024;

    private void injectOfflineQueueScript(WebView view, String url) {
        if (url == null) return;
        try {
            Uri uri = Uri.parse(url);
            Uri homeUri = Uri.parse(homeUrl);
            if (homeUri.getHost() == null || !homeUri.getHost().equalsIgnoreCase(uri.getHost())) return;
        } catch (Exception e) {
            return;
        }

        String script =
                "(function(){" +
                "if(window.__w2aQueueInstalled)return;" +
                "window.__w2aQueueInstalled=true;" +
                "var MAX_FILE_BYTES=" + MAX_QUEUEABLE_FILE_BYTES + ";" +
                "var ONLINE_COMPRESS_THRESHOLD_BYTES=600*1024;" +
                "var ONLINE_TARGET_BYTES=900*1024;" +
                "function fileToBase64(blob){" +
                "  return new Promise(function(resolve,reject){" +
                "    var reader=new FileReader();" +
                "    reader.onload=function(){resolve(reader.result.split(',')[1]);};" +
                "    reader.onerror=reject;" +
                "    reader.readAsDataURL(blob);" +
                "  });" +
                "}" +
                "function compressImageOnce(file,maxDim,quality){" +
                "  return new Promise(function(resolve){" +
                "    var url;" +
                "    try{url=URL.createObjectURL(file);}catch(e){resolve(file);return;}" +
                "    var img=new Image();" +
                "    img.onload=function(){" +
                "      try{" +
                "        var w=img.naturalWidth||img.width,h=img.naturalHeight||img.height;" +
                "        var scale=Math.min(1,maxDim/Math.max(w,h));" +
                "        var cw=Math.max(1,Math.round(w*scale)),ch=Math.max(1,Math.round(h*scale));" +
                "        var canvas=document.createElement('canvas');" +
                "        canvas.width=cw;canvas.height=ch;" +
                "        var ctx=canvas.getContext('2d');" +
                "        ctx.drawImage(img,0,0,cw,ch);" +
                "        URL.revokeObjectURL(url);" +
                "        canvas.toBlob(function(blob){resolve(blob||file);},'image/jpeg',quality);" +
                "      }catch(e){URL.revokeObjectURL(url);resolve(file);}" +
                "    };" +
                "    img.onerror=function(){URL.revokeObjectURL(url);resolve(file);};" +
                "    img.src=url;" +
                "  });" +
                "}" +
                "function compressImageUntilFits(file,maxBytes){" +
                "  var attempts=[[1600,0.82],[1280,0.72],[1024,0.62],[800,0.55]];" +
                "  var i=0,best=file;" +
                "  function step(){" +
                "    if(best.size<=maxBytes||i>=attempts.length)return Promise.resolve(best);" +
                "    var opt=attempts[i++];" +
                "    return compressImageOnce(file,opt[0],opt[1]).then(function(blob){" +
                "      if(blob&&blob.size<best.size)best=blob;" +
                "      return step();" +
                "    });" +
                "  }" +
                "  return step();" +
                "}" +
                "function serializeFormData(formData){" +
                "  var entries=[];" +
                "  formData.forEach(function(value,key){entries.push([key,value]);});" +
                "  return Promise.all(entries.map(function(pair){" +
                "    var key=pair[0],value=pair[1];" +
                "    if(value instanceof File){" +
                "      if(value.size===0)return null;" +
                "      var isImage=value.type&&value.type.indexOf('image/')===0;" +
                "      var prep=(isImage&&value.size>MAX_FILE_BYTES)" +
                "        ?compressImageUntilFits(value,MAX_FILE_BYTES)" +
                "        :Promise.resolve(value);" +
                "      return prep.then(function(finalBlob){" +
                "        if(!finalBlob||finalBlob.size>MAX_FILE_BYTES){" +
                "          return {key:key,type:'file_too_large',name:value.name};" +
                "        }" +
                "        return fileToBase64(finalBlob).then(function(b64){" +
                "          return {key:key,type:'file',name:value.name,mime:(finalBlob.type||value.type),data:b64};" +
                "        });" +
                "      });" +
                "    }" +
                "    return {key:key,type:'text',value:String(value)};" +
                "  })).then(function(list){return list.filter(function(x){return x;});});" +
                "}" +
                "function w2aPickHeaders(h){" +
                "  var out={};" +
                "  if(!h)return out;" +
                "  var okKeys={'content-type':1,'accept':1,'x-requested-with':1,'x-csrf-token':1,'x-xsrf-token':1,'csrf-token':1};" +
                "  function put(k,v){" +
                "    k=String(k).toLowerCase();" +
                "    if(okKeys[k]&&typeof v==='string'&&v.length<512&&!/[\\r\\n]/.test(v))out[k]=v;" +
                "  }" +
                "  try{" +
                "    if(typeof Headers!=='undefined'&&h instanceof Headers){h.forEach(function(v,k){put(k,v);});}" +
                "    else if(Array.isArray(h)){h.forEach(function(p){if(p&&p.length>=2)put(p[0],p[1]);});}" +
                "    else if(typeof h==='object'){Object.keys(h).forEach(function(k){put(k,h[k]);});}" +
                "  }catch(e){}" +
                "  return out;" +
                "}" +
                "function queueSubmission(url,method,fields,enctype,headers){" +
                // Guards against exactly the kind of bug that produces a
                // permanently-stuck sync item: some page code accidentally
                // passing a stringified object ("{}", "[object Object]")
                // instead of a real URL. A garbage string like "{}" is
                // NOT caught by just try/catching new URL() - resolved
                // against the current page it's a perfectly legal relative
                // path ("https://site/%7B%7D") and would silently queue an
                // item that can never actually be delivered. Checking the
                // raw value is a string that doesn't start with '{' or '['
                // catches that case before it ever reaches the queue.
                "  if(typeof url!=='string'||!url||url.charAt(0)==='{'||url.charAt(0)==='['){" +
                "    console.warn('w2a offline queue: refusing to queue invalid url',url);" +
                "    return false;" +
                "  }" +
                "  var resolved;" +
                "  try{resolved=new URL(url,location.href).href;}catch(e){resolved=null;}" +
                "  if(!resolved){" +
                "    console.warn('w2a offline queue: refusing to queue invalid url',url);" +
                "    return false;" +
                "  }" +
                "  var payload=JSON.stringify({url:resolved,method:method,enctype:enctype,fields:fields,headers:w2aPickHeaders(headers),ts:Date.now()});" +
                "  if(window.AndroidOfflineQueue&&window.AndroidOfflineQueue.enqueue){" +
                "    window.AndroidOfflineQueue.enqueue(payload);" +
                "    return true;" +
                "  }" +
                "  return false;" +
                "}" +
                "function w2aIsOffline(){" +
                "  if(window.AndroidOfflineQueue&&window.AndroidOfflineQueue.isOnline){" +
                "    try{return !window.AndroidOfflineQueue.isOnline();}catch(e){}" +
                "  }" +
                "  return !navigator.onLine;" +
                "}" +
                "document.addEventListener('submit',function(e){" +
                "  var form=e.target;" +
                "  if(!(form instanceof HTMLFormElement))return;" +
                "  if(w2aIsOffline()){" +
                "    e.preventDefault();" +
                "    var formData=new FormData(form);" +
                "    var method=(form.method||'POST').toUpperCase();" +
                "    var url=form.action||window.location.href;" +
                "    var enctype=form.enctype||'application/x-www-form-urlencoded';" +
                "    serializeFormData(formData).then(function(fields){" +
                "      var queued=queueSubmission(url,method,fields,enctype);" +
                "      if(queued&&window.AndroidOfflineQueue&&window.AndroidOfflineQueue.onQueued){" +
                "        window.AndroidOfflineQueue.onQueued();" +
                "      }else if(!queued&&window.AndroidOfflineQueue&&window.AndroidOfflineQueue.onQueueFailed){" +
                "        window.AndroidOfflineQueue.onQueueFailed();" +
                "      }" +
                "    });" +
                "    return;" +
                "  }" +
                "  var fileInputs=form.querySelectorAll('input[type=file]');" +
                "  var toCompress=[];" +
                "  fileInputs.forEach(function(input){" +
                "    if(!input.files||!input.files.length)return;" +
                "    for(var i=0;i<input.files.length;i++){" +
                "      var f=input.files[i];" +
                "      if(f.type&&f.type.indexOf('image/')===0&&f.size>ONLINE_COMPRESS_THRESHOLD_BYTES){" +
                "        toCompress.push({input:input,index:i,file:f});" +
                "      }" +
                "    }" +
                "  });" +
                "  if(toCompress.length===0||typeof DataTransfer==='undefined')return;" +
                "  e.preventDefault();" +
                "  Promise.all(toCompress.map(function(item){" +
                "    return compressImageUntilFits(item.file,ONLINE_TARGET_BYTES).then(function(blob){" +
                "      item.newFile=new File([blob],item.file.name,{type:(blob.type||item.file.type)});" +
                "    });" +
                "  })).then(function(){" +
                "    var byInput=new Map();" +
                "    toCompress.forEach(function(item){" +
                "      if(!byInput.has(item.input))byInput.set(item.input,[]);" +
                "      byInput.get(item.input).push(item);" +
                "    });" +
                "    byInput.forEach(function(items,input){" +
                "      var repl={};" +
                "      items.forEach(function(it){repl[it.index]=it.newFile;});" +
                "      var dt=new DataTransfer();" +
                "      for(var i=0;i<input.files.length;i++){" +
                "        dt.items.add(repl[i]||input.files[i]);" +
                "      }" +
                "      input.files=dt.files;" +
                "    });" +
                "    form.submit();" +
                "  }).catch(function(){form.submit();});" +
                "},true);" +
                "function w2aQueueBody(url,method,body,fallbackEnctype,headers){" +
                "  var p;" +
                "  if(typeof FormData!=='undefined'&&body instanceof FormData){" +
                "    p=serializeFormData(body).then(function(fields){" +
                "      return queueSubmission(url,method,fields,'multipart/form-data',headers);" +
                "    });" +
                "  }else if(typeof URLSearchParams!=='undefined'&&body instanceof URLSearchParams){" +
                "    var fields=[];" +
                "    body.forEach(function(value,key){fields.push({key:key,type:'text',value:String(value)});});" +
                "    p=Promise.resolve(queueSubmission(url,method,fields,'application/x-www-form-urlencoded',headers));" +
                "  }else if(typeof body==='string'&&body.length>0){" +
                "    p=Promise.resolve(queueSubmission(url,method,[{key:'body',type:'text',value:body}],'raw',headers));" +
                "  }else{" +
                "    p=Promise.resolve(true);" +
                "  }" +
                "  return p.then(function(queued){" +
                "    if(queued&&window.AndroidOfflineQueue&&window.AndroidOfflineQueue.onQueued){" +
                "      window.AndroidOfflineQueue.onQueued();" +
                "    }else if(!queued&&window.AndroidOfflineQueue&&window.AndroidOfflineQueue.onQueueFailed){" +
                "      window.AndroidOfflineQueue.onQueueFailed();" +
                "    }" +
                "    return queued;" +
                "  });" +
                "}" +
                "var originalFetch=window.fetch;" +
                "if(originalFetch){" +
                "  window.fetch=function(input,init){" +
                "    init=init||{};" +
                "    var method=(init.method||'GET').toUpperCase();" +
                "    if(method==='GET'||!w2aIsOffline()){return originalFetch(input,init);}" +
                "    var url;" +
                // This only ever runs on the offline path (see the branch
                // above) - fetch(input) accepts a plain string, a Request
                // object (which has .url), or a URL object (which has
                // .href, NOT .url - that gap is exactly what caused a
                // legitimate fetch(someUrlObject, ...) call to get silently
                // rejected as "invalid" only while offline, even though
                // the exact same call works fine online since the browser's
                // real fetch() handles all three natively). Falling back to
                // String(input) as a last resort covers anything else
                // (e.g. a custom object with a toString()) rather than
                // giving up outright.
                "    if(typeof input==='string'){url=input;}" +
                "    else if(input&&typeof input.url==='string'){url=input.url;}" +
                "    else if(input&&typeof input.href==='string'){url=input.href;}" +
                "    else if(input){url=String(input);}" +
                "    else{url='';}" +
                "    var hdrs=init.headers||((input&&typeof input==='object'&&input.headers)?input.headers:null);" +
                "    return w2aQueueBody(url,method,init.body,'raw',hdrs).then(function(){" +
                // Resolve as if the request succeeded, rather than rejecting the
                // promise. The change is safely queued on-device and will really be
                // sent the moment the connection comes back - from the page's point
                // of view it should look and behave exactly like being online, with
                // the offline banner (not a broken save/submit flow) as the only cue
                // that anything is different.
                "      return new Response(JSON.stringify({queued:true,offline:true})," +
                "        {status:200,statusText:'OK (queued offline)'," +
                "         headers:{'Content-Type':'application/json'}});" +
                "    });" +
                "  };" +
                "}" +
                "var OrigXHR=window.XMLHttpRequest;" +
                "if(OrigXHR){" +
                "  var origOpen=OrigXHR.prototype.open;" +
                "  var origSend=OrigXHR.prototype.send;" +
                "  var origSetHeader=OrigXHR.prototype.setRequestHeader;" +
                "  OrigXHR.prototype.open=function(method,url){" +
                "    this.__w2aMethod=(method||'GET').toUpperCase();" +
                "    if(typeof url==='string'){this.__w2aUrl=url;}" +
                "    else if(url&&typeof url.href==='string'){this.__w2aUrl=url.href;}" +
                "    else if(url){this.__w2aUrl=String(url);}" +
                "    else{this.__w2aUrl='';}" +
                "    return origOpen.apply(this,arguments);" +
                "  };" +
                "  OrigXHR.prototype.setRequestHeader=function(name,value){" +
                "    try{(this.__w2aHeaders=this.__w2aHeaders||{})[String(name)]=String(value);}catch(e){}" +
                "    return origSetHeader.apply(this,arguments);" +
                "  };" +
                "  OrigXHR.prototype.send=function(body){" +
                "    var self=this;" +
                "    var method=this.__w2aMethod||'GET';" +
                "    if(method==='GET'||!w2aIsOffline()){return origSend.apply(this,arguments);}" +
                "    var url=this.__w2aUrl||'';" +
                "    w2aQueueBody(url,method,body,'raw',self.__w2aHeaders).then(function(){" +
                "      setTimeout(function(){" +
                // Report the queued request as a normal 200 OK, not a failure - the
                // page's existing success handling (redirects, toasts, UI updates)
                // then runs exactly as it would online, while the real network call
                // happens silently later once connectivity is back.
                "        var fakeBody='{\"queued\":true,\"offline\":true}';" +
                "        try{Object.defineProperty(self,'readyState',{value:4,configurable:true});}catch(e){}" +
                "        try{Object.defineProperty(self,'status',{value:200,configurable:true});}catch(e){}" +
                "        try{Object.defineProperty(self,'statusText',{value:'OK (queued offline)',configurable:true});}catch(e){}" +
                "        try{Object.defineProperty(self,'response',{value:fakeBody,configurable:true});}catch(e){}" +
                "        try{Object.defineProperty(self,'responseText',{value:fakeBody,configurable:true});}catch(e){}" +
                "        if(typeof self.onreadystatechange==='function')self.onreadystatechange();" +
                "        if(typeof self.onload==='function')self.onload(new ProgressEvent('load'));" +
                "        try{self.dispatchEvent(new ProgressEvent('load'));}catch(e){}" +
                "      },0);" +
                "    });" +
                "  };" +
                "}" +
                "(function(){" +
                "  var pwField=document.querySelector('input[type=password]');" +
                "  if(!pwField)return;" +
                "  var form=pwField.form;" +
                "  if(!form)return;" +
                "  function pickUserField(){" +
                "    return form.querySelector('input[type=email]')||" +
                "      form.querySelector('input[type=text]')||" +
                "      form.querySelector('input:not([type=password]):not([type=hidden]):not([type=submit]):not([type=checkbox])');" +
                "  }" +
                "  if(!window.__w2aAutoLoginTried&&window.AndroidCredentials){" +
                "    window.__w2aAutoLoginTried=true;" +
                "    try{" +
                "      var savedRaw=window.AndroidCredentials.getSavedFor(location.href);" +
                "      if(savedRaw){" +
                "        var saved=JSON.parse(savedRaw);" +
                "        var userField=pickUserField();" +
                "        if(userField&&!userField.value&&!pwField.value){" +
                "          var __root=document.documentElement;" +
                "          __root.style.visibility='hidden';" +
                "          setTimeout(function(){__root.style.visibility='';},5000);" +
                "          userField.value=saved.u;" +
                "          pwField.value=saved.p;" +
                "          var remember=form.querySelector('input[type=checkbox]');" +
                "          if(remember&&!remember.checked)remember.checked=true;" +
                "          setTimeout(function(){" +
                "            if(form.requestSubmit)form.requestSubmit();else form.submit();" +
                "          },50);" +
                "        }" +
                "      }" +
                "    }catch(e){}" +
                "  }" +
                "  if(!form.__w2aCaptureBound){" +
                "    form.__w2aCaptureBound=true;" +
                "    form.addEventListener('submit',function(){" +
                "      try{" +
                "        var userField=pickUserField();" +
                "        if(userField&&pwField.value&&window.AndroidCredentials){" +
                "          window.AndroidCredentials.captureFor(userField.value,pwField.value,location.href);" +
                "        }" +
                "      }catch(e){}" +
                "    },true);" +
                "  }" +
                "})();" +
                "})();";

        view.evaluateJavascript(script, null);
    }

    /**
     * Redirects window.print() to AndroidPrint.printPage() so a site's
     * existing "Print" button (using the standard, ubiquitous window.print()
     * API) works with zero changes on the site's side. Installed once per
     * page load, guarded the same way injectOfflineQueueScript is.
     */
    private void injectPrintOverrideScript(WebView view) {
        String script =
                "(function(){" +
                "if(window.__w2aPrintInstalled)return;" +
                "window.__w2aPrintInstalled=true;" +
                "if(window.AndroidPrint){" +
                "  window.print=function(){ AndroidPrint.printPage(); };" +
                "}" +
                "})();";
        view.evaluateJavascript(script, null);
    }

    // ---------------------------------------------------------------
    // QR / barcode scanner (window.AndroidScanQR - see QrScanBridge.java)
    // ---------------------------------------------------------------

    /**
     * A branded, friendly explainer shown right before Android's own
     * permission dialog - people grant permissions far more often when they
     * understand why first, rather than being ambushed by the bare system
     * prompt. Shown every time the permission isn't granted yet (not just
     * on a "denied once already" rationale), which is a deliberate,
     * simpler choice than shouldShowRequestPermissionRationale()'s
     * asymmetric first-time-vs-denied-once behavior.
     */
    private void showPermissionRationale(String title, String message, Runnable onProceed) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Continue", (dialog, which) -> onProceed.run())
                .setNegativeButton("Not now", null)
                .setCancelable(true)
                .show();
    }

    void launchQrScanner() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            showPermissionRationale(
                    "Camera access",
                    "This app uses your camera to scan the code.",
                    () -> requestPermissions(new String[]{Manifest.permission.CAMERA}, 9001));
            return;
        }
        ScanOptions options = new ScanOptions();
        options.setBeepEnabled(true);
        options.setOrientationLocked(false);
        options.setCaptureActivity(com.journeyapps.barcodescanner.CaptureActivity.class);
        qrScanLauncher.launch(options);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 9001) {
            boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                launchQrScanner();
            } else {
                deliverQrResult(null, "permission_denied");
            }
        }
    }

    private void deliverQrResult(String text, String error) {
        if (webView == null) return;
        String script;
        if (text != null) {
            script = "window.onQRScanResult && window.onQRScanResult(" + jsQuote(text) + ");";
        } else {
            script = "window.onQRScanError && window.onQRScanError(" + jsQuote(error) + ");";
        }
        webView.evaluateJavascript(script, null);
    }

    private static String jsQuote(String value) {
        if (value == null) value = "";
        try {
            return org.json.JSONObject.quote(value);
        } catch (Exception e) {
            return "\"\"";
        }
    }

    // ---------------------------------------------------------------
    // NFC tap bridge (window.AndroidNfc - see NfcBridge.java)
    // ---------------------------------------------------------------

    boolean isNfcAvailable() {
        return nfcAdapter != null && nfcAdapter.isEnabled();
    }

    void armPendingNfcWrite(String text) {
        pendingNfcWriteText = text;
        showSnackbar("Tap a tag now to write to it");
    }

    private void enableNfcForegroundDispatch() {
        if (nfcAdapter == null) return;
        Intent intent = new Intent(this, getClass()).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_MUTABLE);
        try {
            nfcAdapter.enableForegroundDispatch(this, pendingIntent, null, null);
        } catch (Exception ignored) {
            // Some OEM NFC stacks throw if NFC was just toggled off in
            // Settings - never worth crashing over.
        }
    }

    private void disableNfcForegroundDispatch() {
        if (nfcAdapter == null) return;
        try {
            nfcAdapter.disableForegroundDispatch(this);
        } catch (Exception ignored) {
        }
    }

    private void handleNfcIntentIfAny(Intent intent) {
        if (intent == null || nfcAdapter == null) return;
        Tag tag = intent.getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (tag == null) return;

        if (pendingNfcWriteText != null) {
            String toWrite = pendingNfcWriteText;
            pendingNfcWriteText = null;
            boolean wrote = writeTextToTag(tag, toWrite);
            showSnackbar(wrote ? "Tag written" : "Could not write to this tag");
            deliverNfcTag(toWrite, tag);
            return;
        }

        NdefMessage[] messages = null;
        Parcelable[] raw = intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES);
        if (raw != null) {
            messages = new NdefMessage[raw.length];
            for (int i = 0; i < raw.length; i++) messages[i] = (NdefMessage) raw[i];
        }
        String text = (messages != null && messages.length > 0) ? NfcBridge.readTextFrom(messages[0]) : "";
        deliverNfcTag(text, tag);
    }

    private boolean writeTextToTag(Tag tag, String text) {
        NdefMessage message = NfcBridge.buildTextMessage(text);
        try {
            Ndef ndef = Ndef.get(tag);
            if (ndef != null) {
                ndef.connect();
                ndef.writeNdefMessage(message);
                ndef.close();
                return true;
            }
            NdefFormatable formatable = NdefFormatable.get(tag);
            if (formatable != null) {
                formatable.connect();
                formatable.format(message);
                formatable.close();
                return true;
            }
        } catch (Exception ignored) {
            // Tag pulled away mid-write, read-only tag, unsupported tech -
            // all treated the same: the write just didn't happen.
        }
        return false;
    }

    private void deliverNfcTag(String text, Tag tag) {
        if (webView == null) return;
        String tagId = NfcBridge.tagIdToHex(tag);
        String script = "window.onNfcTag && window.onNfcTag(" + jsQuote(text) + "," + jsQuote(tagId) + ");";
        webView.evaluateJavascript(script, null);
    }

    // ---------------------------------------------------------------
    // Kiosk mode (screen pinning) - build-time toggle, kiosk_enabled
    // ---------------------------------------------------------------

    /**
     * Screen pinning (Activity.startLockTask()) needs no special permission
     * or device-owner setup - any app can call it. The person can always
     * exit it via Android's own back+recents-button hold gesture, which is
     * a system-level escape hatch this code has no control over and isn't
     * trying to remove.
     */
    private void maybeEnterKioskMode() {
        if (!KioskModeManager.isEnabled(this)) {
            try {
                stopLockTask();
            } catch (Exception ignored) {
                // Wasn't pinned to begin with - nothing to undo.
            }
            return;
        }
        try {
            startLockTask();
        } catch (Exception ignored) {
            // Already pinned, or this OEM's launcher blocks it - either way,
            // not worth crashing over.
        }
    }

    // ---------------------------------------------------------------
    // Location & geofencing (window.AndroidLocation - see LocationBridge.java)
    // ---------------------------------------------------------------

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void runPendingLocationAction() {
        if (pendingLocationAction != null) {
            Runnable action = pendingLocationAction;
            pendingLocationAction = null;
            action.run();
        }
    }

    void requestCurrentLocation() {
        if (!hasLocationPermission()) {
            pendingLocationAction = this::requestCurrentLocation;
            showPermissionRationale(
                    "Location access",
                    "This app uses your location to show you relevant content nearby.",
                    () -> locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}));
            return;
        }
        try {
            CancellationTokenSource cancelSource = new CancellationTokenSource();
            CurrentLocationRequest request = new CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .build();
            fusedLocationClient.getCurrentLocation(request, cancelSource.getToken())
                    .addOnSuccessListener(location -> {
                        if (location != null) {
                            deliverLocationResult(location.getLatitude(), location.getLongitude(), location.getAccuracy());
                        } else {
                            deliverLocationError("unavailable");
                        }
                    })
                    .addOnFailureListener(e -> deliverLocationError("failed"));
        } catch (SecurityException e) {
            deliverLocationError("permission_denied");
        }
    }

    private void deliverLocationResult(double lat, double lng, float accuracy) {
        if (webView == null) return;
        String script = "window.onLocationResult && window.onLocationResult(" + lat + "," + lng + "," + accuracy + ");";
        webView.evaluateJavascript(script, null);
    }

    private void deliverLocationError(String reason) {
        if (webView == null) return;
        webView.evaluateJavascript("window.onLocationError && window.onLocationError(" + jsQuote(reason) + ");", null);
    }

    private PendingIntent geofencePendingIntent() {
        Intent intent = new Intent(this, GeofenceBroadcastReceiver.class);
        // Play Services writes the triggering geofence data into this
        // Intent's extras at fire time, so it must be mutable (required
        // explicitly since Android 12).
        return PendingIntent.getBroadcast(this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
    }

    void registerGeofence(String id, double lat, double lng, float radiusMeters) {
        if (id == null || id.isEmpty()) return;
        if (!hasLocationPermission()) {
            pendingLocationAction = () -> registerGeofence(id, lat, lng, radiusMeters);
            showPermissionRationale(
                    "Location access",
                    "This app uses your location to notify you about nearby places.",
                    () -> locationPermissionLauncher.launch(new String[]{
                            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}));
            return;
        }
        Geofence geofence = new Geofence.Builder()
                .setRequestId(id)
                .setCircularRegion(lat, lng, Math.max(radiusMeters, 20f))
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT)
                .build();
        GeofencingRequest request = new GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofence(geofence)
                .build();
        try {
            geofencingClient.addGeofences(request, geofencePendingIntent());
        } catch (SecurityException ignored) {
            deliverLocationError("permission_denied");
        }
    }

    void unregisterGeofence(String id) {
        if (id == null || id.isEmpty() || geofencingClient == null) return;
        geofencingClient.removeGeofences(Collections.singletonList(id));
    }

    /** Called by GeofenceBroadcastReceiver when this Activity is the live foreground instance. */
    void deliverGeofenceEvent(String id, boolean entered) {
        runOnUiThread(() -> {
            if (webView == null) return;
            String script = "window.onGeofenceEvent && window.onGeofenceEvent(" + jsQuote(id) + "," + entered + ");";
            webView.evaluateJavascript(script, null);
        });
    }

    private class RetryBridge {
        @android.webkit.JavascriptInterface
        public void retry() {
            runOnUiThread(MainActivity.this::attemptRealRefresh);
        }
    }

    private void attemptRealRefresh() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean nowOnline = cm != null && isOnline(cm);
        isCurrentlyOnline = nowOnline;
        updateOfflineBanner(nowOnline);

        String currentUrl = webView.getUrl();
        boolean showingOfflinePlaceholder = currentUrl != null
                && currentUrl.startsWith("file:///android_asset/offline.html");

        if (showingOfflinePlaceholder && lastConfirmedCacheMissUrl != null) {
            webView.loadUrl(lastConfirmedCacheMissUrl);
        } else {
            webView.reload();
        }

        if (nowOnline && getQueueSize() > 0) {
            flushOfflineQueue();
        }
    }

    private class CredentialBridge {
        /** Called when a sign-in form is submitted; the details are saved once the sign-in works (page left). */
        @android.webkit.JavascriptInterface
        public void captureFor(String username, String password, String pageUrl) {
            String key = CredentialVault.keyFor(pageUrl);
            if (key != null) pendingCredentials = new String[]{username, password, key};
        }

        /** Saved details for THIS login page (JSON {u,p}) or null. One automatic attempt per page. */
        @android.webkit.JavascriptInterface
        public String getSavedFor(String pageUrl) {
            if (skipAutoLoginOnce) {
                skipAutoLoginOnce = false;
                return null;
            }
            String key = CredentialVault.keyFor(pageUrl);
            if (key == null) return null;
            // If this same login page asks again within 45 s the last attempt did not work (details changed or wrong):
            // forget that page's saved details so they are not re-sent over and over (that trips a site's lock-out),
            // and let the person type new ones.
            long now = System.currentTimeMillis();
            Long last = lastAutoLoginAtByKey.get(key);
            if (last != null && now - last < 45_000L) {
                CredentialVault.clear(getApplicationContext(), key);
                lastAutoLoginAtByKey.remove(key);
                return null;
            }
            String[] creds = CredentialVault.get(getApplicationContext(), key);
            if (creds == null) return null;
            lastAutoLoginAtByKey.put(key, now);
            activeLoginKey = key;
            try {
                JSONObject o = new JSONObject();
                o.put("u", creds[0]);
                o.put("p", creds[1]);
                return o.toString();
            } catch (Exception e) {
                return null;
            }
        }
    }

    private class OfflineQueueBridge {
        @android.webkit.JavascriptInterface
        public void enqueue(String json) {
            queueSubmission(json);
        }

        @android.webkit.JavascriptInterface
        public boolean isOnline() {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            return cm != null && MainActivity.this.isOnline(cm);
        }

        @android.webkit.JavascriptInterface
        public void onQueued() {
            runOnUiThread(() -> {
                updateSyncBanner(getQueueSize());
                showSnackbar("Saved - will send once you're back online");
            });
            OfflineQueueWorker.scheduleIfNeeded(getApplicationContext());
        }

        @android.webkit.JavascriptInterface
        public void onQueueFailed() {
            // The page tried to save something offline, but queueSubmission()
            // rejected it (an invalid/garbage URL, almost always a bug in the
            // page's own AJAX call rather than a real network problem) -
            // this is the one case where offline queuing genuinely can't
            // help, so it's better to say so plainly than to look like the
            // save silently succeeded.
            runOnUiThread(() -> showSnackbar("Could not save this - please try again"));
        }
    }

    private void queueSubmission(String json) {
        OfflineQueueSync.queueSubmission(this, json);
    }

    private int getQueueSize() {
        return OfflineQueueSync.getQueueSize(this);
    }

    private void updateSyncBanner(int pendingCount) {
        if (syncPendingBanner == null) return;
        if (pendingCount <= 0) {
            syncPendingBanner.setVisibility(View.GONE);
            return;
        }
        String label = pendingCount == 1
                ? "1 item waiting to sync"
                : pendingCount + " items waiting to sync";
        if (syncPendingText != null) syncPendingText.setText(label);
        syncPendingBanner.setVisibility(View.VISIBLE);
    }

    private void forceSendQueueNow() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        boolean nowOnline = cm != null && isOnline(cm);
        isCurrentlyOnline = nowOnline;
        updateOfflineBanner(nowOnline);

        if (!nowOnline) {
            showSnackbar("Still no connection - will send automatically once you're back online");
            return;
        }
        showSnackbar("Sending now\u2026");
        flushOfflineQueue();
    }

    private void flushOfflineQueue() {
        new Thread(() -> {
            OfflineQueueSync.FlushResult result = OfflineQueueSync.flush(this);
            final int finalSucceeded = result.succeeded;
            final int finalRemaining = result.remaining;
            final int finalDropped = result.dropped;
            final String lastError = result.lastErrorMessage;
            runOnUiThread(() -> {
                updateSyncBanner(finalRemaining);
                if (finalSucceeded > 0) {
                    showSnackbar(finalSucceeded == 1 ? "1 saved item sent" : finalSucceeded + " saved items sent");
                } else if (finalDropped > 0) {
                    // Distinct from a normal send failure: this item could
                    // never have succeeded no matter how many times it was
                    // retried (a broken URL, corrupt queued data), so it's
                    // been discarded rather than left to fail forever on
                    // every future Retry tap. Logged with the original
                    // error so it's still traceable if this keeps
                    // happening for the same page action.
                    showSnackbar(finalDropped == 1
                            ? "1 item couldn't be sent and was discarded"
                            : finalDropped + " items couldn't be sent and were discarded");
                    android.util.Log.w("OfflineQueue", "Dropped unrecoverable item(s): " + lastError);
                } else if (finalRemaining > 0 && lastError != null) {
                    // Previously silent on failure - now shows exactly why so
                    // it doesn't look like nothing happened when it actually
                    // tried and failed (e.g. expired session, wrong URL,
                    // server error).
                    showSnackbar("Send failed: " + lastError);
                    android.util.Log.w("OfflineQueue", "Flush failed: " + lastError);
                }
                if (finalRemaining > 0) {
                    OfflineQueueWorker.scheduleIfNeeded(getApplicationContext());
                    if (isCurrentlyOnline) scheduleQueueRetry();
                } else {
                    cancelQueueRetry();
                }
            });
        }).start();
    }

    private void scheduleQueueRetry() {
        cancelQueueRetryCallbackOnly();
        int idx = Math.min(flushRetryAttempt, FLUSH_RETRY_DELAYS_MS.length - 1);
        long delay = FLUSH_RETRY_DELAYS_MS[idx];
        flushRetryAttempt++;
        pendingQueueRetry = () -> {
            if (isCurrentlyOnline) flushOfflineQueue();
        };
        queueRetryHandler.postDelayed(pendingQueueRetry, delay);
    }

    private void cancelQueueRetry() {
        cancelQueueRetryCallbackOnly();
        flushRetryAttempt = 0;
    }

    private void cancelQueueRetryCallbackOnly() {
        if (pendingQueueRetry != null) {
            queueRetryHandler.removeCallbacks(pendingQueueRetry);
            pendingQueueRetry = null;
        }
    }

    private void maybeFlushCookies() {
        long now = System.currentTimeMillis();
        if (now - lastCookieFlushTime < COOKIE_FLUSH_MIN_INTERVAL_MS) return;
        lastCookieFlushTime = now;
        CookieManager.getInstance().flush();
    }

    private void cachePageInBackground(String urlString) {
        try {
            Uri uri = Uri.parse(urlString);
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equals("http") || scheme.equals("https"))) return;

            Uri homeUri = Uri.parse(homeUrl);
            if (homeUri.getHost() == null || !homeUri.getHost().equalsIgnoreCase(uri.getHost())) return;
            if (isSensitiveUrl(uri)) return;

            new Thread(() -> {
                String cacheKey = sha256(uri.toString());
                File bodyFile = new File(offlineCacheDir, cacheKey + ".body.gz");
                File metaFile = new File(offlineCacheDir, cacheKey + ".meta");
                fetchAndCache(uri, bodyFile, metaFile);
            }).start();
        } catch (Exception ignored) {
        }
    }

    private boolean shouldDoBackgroundWork() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        Network network = cm.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        boolean unmetered = caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED);
        if (!unmetered) return false;

        android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
        boolean batterySaver = pm != null && pm.isPowerSaveMode();
        return !batterySaver;
    }

    private void prefetchNavTabs() {
        if (tabUrls.isEmpty() || !shouldDoBackgroundWork()) return;
        final List<String> urlsToPrefetch = new ArrayList<>(tabUrls);

        if (prefetchExecutor == null || prefetchExecutor.isShutdown()) {
            prefetchExecutor = java.util.concurrent.Executors.newFixedThreadPool(2);
        }

        for (String tabUrl : urlsToPrefetch) {
            if (tabUrl.equals(homeUrl)) continue;
            prefetchExecutor.submit(() -> {
                try {
                    Uri uri = Uri.parse(tabUrl);
                    if (isSensitiveUrl(uri)) return;
                    String cacheKey = sha256(uri.toString());
                    File bodyFile = new File(offlineCacheDir, cacheKey + ".body.gz");
                    File metaFile = new File(offlineCacheDir, cacheKey + ".meta");
                    fetchAndCache(uri, bodyFile, metaFile);
                } catch (Exception ignored) {
                }
            });
        }
    }

    private void startProgressPulse() {
        if (progressPulseAnimator != null) progressPulseAnimator.cancel();
        progressPulseAnimator = android.animation.ObjectAnimator.ofFloat(progressBar, "alpha", 1f, 0.35f, 1f);
        progressPulseAnimator.setDuration(900);
        progressPulseAnimator.setRepeatCount(android.animation.ObjectAnimator.INFINITE);
        progressPulseAnimator.start();
    }

    private void stopProgressPulse() {
        if (progressPulseAnimator != null) {
            progressPulseAnimator.cancel();
            progressPulseAnimator = null;
        }
        progressBar.setAlpha(1f);
    }

    private void setupDownloadListener() {
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            long now = System.currentTimeMillis();
            if (url.equals(lastDownloadUrl) && (now - lastDownloadTime) < DOWNLOAD_DEBOUNCE_MS) {
                return;
            }
            lastDownloadUrl = url;
            lastDownloadTime = now;

            try {
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                String cookie = CookieManager.getInstance().getCookie(url);
                if (cookie != null) request.addRequestHeader("Cookie", cookie);
                request.addRequestHeader("User-Agent", userAgent);

                String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
                request.setMimeType(mimeType);
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
                request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setTitle(fileName);

                boolean needsPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                        && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        != PackageManager.PERMISSION_GRANTED;

                if (needsPermission) {
                    pendingDownloadRequest = request;
                    pendingDownloadFileName = fileName;
                    storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE);
                } else {
                    enqueueDownload(request, fileName);
                }
            } catch (Exception e) {
                showSnackbar("Could not start download");
            }
        });
    }

    private void enqueueDownload(DownloadManager.Request request, String fileName) {
        try {
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                showSnackbar("Downloading " + fileName);
            }
        } catch (Exception e) {
            showSnackbar("Could not start download");
        }
    }

    private boolean openExternally(Uri uri) {
        String scheme = uri.getScheme();
        boolean isWebScheme = "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
        // Non-http(s) links (tel:, mailto:, intent:, upi:, whatsapp:// deep
        // links, mobile money app schemes, etc.) have to go through a plain
        // Intent - a Custom Tab can only ever open a web URL.
        if (isWebScheme && CustomTabsHelper.open(this, uri, CustomTabsHelper.resolveToolbarColor(this))) {
            return true;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void applySystemThemeBackground() {
        int uiMode = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean isDarkMode = uiMode == Configuration.UI_MODE_NIGHT_YES;
        webView.setBackgroundColor(isDarkMode ? Color.parseColor("#171A21") : Color.WHITE);
    }

    private void setupHomeScreenShortcuts() {
        try {
            JSONArray navItems = loadNavItems();
            if (navItems == null || navItems.length() == 0) return;

            List<ShortcutInfoCompat> shortcuts = new ArrayList<>();
            int max = Math.min(navItems.length(), 4);
            for (int i = 0; i < max; i++) {
                JSONObject item = navItems.optJSONObject(i);
                if (item == null) continue;
                String label = item.optString("label", "Tab" + i);
                String url = item.optString("url", homeUrl);

                Intent shortcutIntent = new Intent(this, MainActivity.class);
                shortcutIntent.setAction(Intent.ACTION_VIEW);
                shortcutIntent.putExtra("shortcut_url", url);
                shortcutIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

                String letter = label.isEmpty() ? "?" : label.substring(0, 1).toUpperCase();
                IconCompat icon = createShortcutIcon(letter, getShortcutColor(i));

                ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(this, "tab_" + i)
                        .setShortLabel(label)
                        .setIcon(icon)
                        .setIntent(shortcutIntent)
                        .build();
                shortcuts.add(shortcut);
            }

            if (!shortcuts.isEmpty()) {
                ShortcutManagerCompat.setDynamicShortcuts(this, shortcuts);
            }
        } catch (Exception ignored) {
        }
    }

    private int getShortcutColor(int index) {
        int baseColor = ContextCompat.getColor(this, R.color.accent_color);
        float[] hsv = new float[3];
        Color.colorToHSV(baseColor, hsv);
        hsv[0] = (hsv[0] + index * 55f) % 360f;
        return Color.HSVToColor(hsv);
    }

    private IconCompat createShortcutIcon(String letter, int color) {
        int size = 108;
        android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(
                size, size, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(bitmap);
        canvas.drawColor(color);

        android.graphics.Paint textPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(size * 0.5f);
        textPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
        textPaint.setFakeBoldText(true);

        android.graphics.Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = size / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(letter, size / 2f, textY, textPaint);

        return IconCompat.createWithAdaptiveBitmap(bitmap);
    }

    // ------------------------------------------------------------------
    // Self-update (see UpdateManager / UpdateWorker). The banner reflects the
    // current state: downloading -> ready to install, or "available" when the
    // download is waiting for Wi-Fi.
    // ------------------------------------------------------------------

    private volatile boolean updateDownloading = false;

    private static final int REQ_POST_NOTIFICATIONS = 9002;

    /**
     * Push notifications (WhatsApp style): hands this phone's Firebase token to the site, so the server can send a
     * message to Google's push service while the app is closed or offline - Google delivers it the moment the phone
     * gets online. Runs on every page of our own site; does nothing until the person is logged in (the site answers
     * 401) and skips pages already registered with the same token.
     */
    private void registerPushToken(final WebView view, String url) {
        try {
            if (App.appConfig == null || !App.appConfig.optBoolean("push_enabled", false) || url == null) return;
            Uri u = Uri.parse(url);
            Uri home = Uri.parse(homeUrl);
            if (u.getHost() == null || home.getHost() == null || !u.getHost().equalsIgnoreCase(home.getHost())) return;
            com.google.firebase.FirebaseApp fb;
            try {
                fb = com.google.firebase.FirebaseApp.getInstance(App.FIREBASE_INSTANCE);
            } catch (IllegalStateException notConfigured) {
                return;   // Firebase was not set up for this build
            }
            final String endpoint = new java.net.URL(new java.net.URL(homeUrl), "push-register.php").toString();
            fb.get(com.google.firebase.messaging.FirebaseMessaging.class).getToken().addOnSuccessListener(token -> {
                if (token == null || token.isEmpty()) return;
                final String js = "(function(){try{var t=" + org.json.JSONObject.quote(token) + ",E=" + org.json.JSONObject.quote(endpoint) + ";"
                        + "if(sessionStorage.getItem('sc_push_tok')===t)return;"
                        + "fetch(E,{credentials:'same-origin',cache:'no-store'}).then(function(r){return r.ok?r.json():null}).then(function(d){"
                        + "if(!d||!d.csrf)return;"
                        + "return fetch(E,{method:'POST',credentials:'same-origin',headers:{'Content-Type':'application/x-www-form-urlencoded'},"
                        + "body:'do=register&csrf='+encodeURIComponent(d.csrf)+'&token='+encodeURIComponent(t)})"
                        + ".then(function(r){if(r.ok)sessionStorage.setItem('sc_push_tok',t)})}).catch(function(){})}catch(e){}})();";
                runOnUiThread(() -> {
                    try { view.evaluateJavascript(js, null); } catch (Exception ignored) { }
                });
            });
        } catch (Exception ignored) {
        }
    }

    private void maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33 || isFinishing() || isDestroyed()) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        if (prefs.getBoolean("notif_permission_asked", false)) return; // never nag
        prefs.edit().putBoolean("notif_permission_asked", true).apply();
        try {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_POST_NOTIFICATIONS);
        } catch (Exception ignored) {
        }
    }

    private void checkForAppUpdate() {
        refreshUpdateBanner();
        long lastCheck = prefs.getLong("last_update_check", 0);
        if (System.currentTimeMillis() - lastCheck < UPDATE_CHECK_MIN_INTERVAL_MS) return;

        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            try {
                UpdateManager.Info info = UpdateManager.check(app);
                runOnUiThread(this::refreshUpdateBanner);
                if (info == null) return;
                if (UpdateManager.getReadyFile(app) != null) return;
                if (UpdateManager.isAutoUpdateEnabled(app) && UpdateManager.canAutoDownloadNow(app)) {
                    startUpdateDownload(info);
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    /** Shows the right banner for whatever state the update is in right now. */
    private void refreshUpdateBanner() {
        if (updateBanner == null) return;
        if (updateDownloading) return; // the progress text is showing
        if (UpdateManager.getReadyFile(this) != null) {
            String readyName = UpdateManager.getReadyVersionName(this);
            updateBanner.setText(readyName.isEmpty()
                    ? "Update ready - tap to install"
                    : "Update " + readyName + " ready - tap to install");
            updateBanner.setVisibility(View.VISIBLE);
            updateBanner.setOnClickListener(v -> installReadyUpdate());
        } else if (UpdateManager.getAvailable(this) != null) {
            UpdateManager.Info availInfo = UpdateManager.getAvailable(this);
            updateBanner.setText(availInfo != null && !availInfo.versionName.isEmpty()
                    ? "Version " + availInfo.versionName + " is available - tap to download"
                    : "A new version is available - tap to download");
            updateBanner.setVisibility(View.VISIBLE);
            updateBanner.setOnClickListener(v -> {
                UpdateManager.Info info = UpdateManager.getAvailable(this);
                if (info != null) startUpdateDownload(info);
            });
        } else {
            updateBanner.setVisibility(View.GONE);
        }
    }

    private void startUpdateDownload(UpdateManager.Info info) {
        if (updateDownloading) return;
        updateDownloading = true;
        final android.content.Context app = getApplicationContext();
        runOnUiThread(() -> {
            updateBanner.setText("Downloading update... 0%");
            updateBanner.setVisibility(View.VISIBLE);
            updateBanner.setOnClickListener(null);
        });
        new Thread(() -> {
            boolean ok = false;
            try {
                UpdateManager.download(app, info, pct -> runOnUiThread(() ->
                        updateBanner.setText("Downloading update... " + pct + "%")));
                ok = true;
            } catch (Exception e) {
                // fall through - the banner goes back to "tap to download"
            } finally {
                updateDownloading = false;
                final boolean finished = ok;
                runOnUiThread(() -> {
                    refreshUpdateBanner();
                    if (!finished) showSnackbar("Update download failed - tap the banner to try again");
                    else if (UpdateManager.isAutoUpdateEnabled(app)) autoInstallWhenSafe();
                });
            }
        }).start();
    }

    /**
     * Update downloaded: install it right away and let the app restart itself on the new version - unless the person is in
     * the middle of something (a vote, a payment, a sign-in, or typing); then the banner / idle installer handles it later.
     */
    private void autoInstallWhenSafe() {
        try {
            String u = webView != null ? webView.getUrl() : null;
            String lu = u == null ? "" : u.toLowerCase();
            if (lu.contains("vote") || lu.contains("checkout") || lu.contains("payment") || lu.contains("login")) return;
            webView.evaluateJavascript(
                    "(function(){var a=document.activeElement;return !!(a&&/^(INPUT|TEXTAREA|SELECT)$/.test(a.tagName));})()",
                    value -> {
                        if ("true".equals(value)) return;          // typing: do not interrupt
                        showSnackbar("Installing the update - the app will restart by itself");
                        installReadyUpdate();
                    });
        } catch (Exception ignored) { }
    }

    private void installReadyUpdate() {
        File apk = UpdateManager.getReadyFile(this);
        if (apk == null) {
            refreshUpdateBanner();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                && !getPackageManager().canRequestPackageInstalls()) {
            // Android requires the person to deliberately allow "install
            // unknown apps" for this app once - it can't be granted silently.
            Intent settingsIntent = new Intent(
                    android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName()));
            try {
                startActivity(settingsIntent);
                showSnackbar("Allow installs from this app, then tap the update banner again");
            } catch (Exception e) {
                showSnackbar("Could not open install-permission settings");
            }
            return;
        }
        try {
            UpdateManager.install(this, apk);
        } catch (Exception e) {
            showSnackbar("Could not start the update");
        }
    }

    private void setupConnectivityBanner() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
        if (cm == null) return;

        isCurrentlyOnline = isOnline(cm);
        updateOfflineBanner(isCurrentlyOnline);
        if (isCurrentlyOnline && getQueueSize() > 0) {
            flushOfflineQueue();
        } else if (getQueueSize() > 0) {
            OfflineQueueWorker.scheduleIfNeeded(getApplicationContext());
        }

        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();

        networkCallback = new ConnectivityManager.NetworkCallback() {
            private boolean isActiveNetwork(Network network) {
                Network active = cm.getActiveNetwork();
                return active != null && active.equals(network);
            }

            @Override
            public void onAvailable(Network network) {
                // Only trust this if it's actually the network the device
                // is using right now - a phone can have a second network
                // (e.g. a weak/idle Wi-Fi alongside cellular) whose events
                // have nothing to do with what's actually being used, and
                // reacting to those was flipping the banner backwards.
                if (!isActiveNetwork(network)) return;

                // Don't just assume "available" means truly online - a
                // network can appear (radio connected) before Android has
                // finished validating it actually reaches the internet.
                boolean nowOnline = isOnline(cm);
                boolean wasOffline = !isCurrentlyOnline;
                isCurrentlyOnline = nowOnline;
                runOnUiThread(() -> {
                    updateOfflineBanner(nowOnline);
                    if (nowOnline && wasOffline) showSnackbar("Back online");
                });
                if (nowOnline) flushOfflineQueue();
            }

            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                // Same reasoning as onAvailable: ignore capability changes
                // on any network other than the one actually in use.
                if (!isActiveNetwork(network)) return;

                // The radio connection can stay up the entire time while
                // NET_CAPABILITY_VALIDATED silently flips - e.g. a data
                // bundle running out mid-session, or a carrier walled
                // garden appearing. Neither onAvailable nor onLost fires in
                // that case since the network itself never actually
                // connects or disconnects - this is the only callback that
                // catches it, so the offline banner and queue reflect
                // reality within moments instead of staying wrong until the
                // next full network change.
                boolean nowOnline = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                boolean changed = nowOnline != isCurrentlyOnline;
                boolean wasOffline = !isCurrentlyOnline;
                isCurrentlyOnline = nowOnline;
                if (!changed) return;
                runOnUiThread(() -> {
                    updateOfflineBanner(nowOnline);
                    if (nowOnline) {
                        if (wasOffline) showSnackbar("Back online");
                        flushOfflineQueue();
                    } else {
                        cancelQueueRetry();
                    }
                });
            }

            @Override
            public void onLosing(Network network, int maxMsToLive) {
                // Same reasoning: a secondary network fading out shouldn't
                // flip the banner if the device's actual default network is
                // fine.
                if (!isActiveNetwork(network)) return;

                // Android's own early warning that this network is about to
                // go away, fired before the actual disconnect - switch to
                // offline mode proactively instead of waiting for onLost.
                isCurrentlyOnline = false;
                runOnUiThread(() -> {
                    updateOfflineBanner(false);
                    cancelQueueRetry();
                });
            }

            @Override
            public void onLost(Network network) {
                isCurrentlyOnline = isOnline(cm);
                runOnUiThread(() -> {
                    updateOfflineBanner(isCurrentlyOnline);
                    if (!isCurrentlyOnline) cancelQueueRetry();
                });
            }
        };

        if (!connectivityCallbackRegistered) {
            try {
                cm.registerNetworkCallback(request, networkCallback);
                connectivityCallbackRegistered = true;
            } catch (Exception ignored) {
                networkCallback = null;
            }
        }
    }

    private boolean isOnline(ConnectivityManager cm) {
        Network network = cm.getActiveNetwork();
        if (network == null) return false;
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        if (caps == null || !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
            return false;
        }
        // NET_CAPABILITY_INTERNET only means the network SHOULD provide
        // internet based on its transport type - it stays true even when a
        // carrier's walled-garden/captive-portal page (e.g. a "no data
        // bundle" landing page) is intercepting every request instead of
        // real internet actually being reachable. NET_CAPABILITY_VALIDATED
        // is Android's own background check that a real connection to the
        // internet succeeded, and correctly goes false in exactly that
        // situation.
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void updateOfflineBanner(boolean online) {
        if (pendingBannerUpdate != null) bannerDebounceHandler.removeCallbacks(pendingBannerUpdate);
        pendingBannerUpdate = () -> offlineBanner.setVisibility(View.GONE);   // no bar: the site shows its own status
        bannerDebounceHandler.postDelayed(pendingBannerUpdate, online ? 600 : 0);

        // Keep the widget's status line in sync with whatever the in-app
        // banner is showing, without the widget needing the app process
        // alive to know this.
        WebAppWidgetProvider.setLastOnline(getApplicationContext(), online);

        if (!online) {
            scheduleReachabilityRecheck();
        }
    }

    private volatile boolean reachabilityProbeInFlight = false;

    /**
     * NET_CAPABILITY_VALIDATED (isOnline()'s primary signal) is right the
     * overwhelming majority of the time, but two real gaps are worth
     * covering rather than just trusting it blindly: some OEM network
     * stacks are slow to flip VALIDATED right after a network change, and a
     * carrier walled-garden/expired-data-bundle page can occasionally still
     * leave VALIDATED true briefly (or leave it false longer than the radio
     * is actually usable). A few seconds after the banner goes to
     * "offline", this fires one real HTTP probe against the app's own
     * domain - the only actual ground truth for "will this app work right
     * now" - and if it succeeds where the OS signal said it wouldn't, it
     * corrects the banner and flushes the queue immediately instead of
     * waiting for the next network callback (which, in a walled-garden
     * case, might never come, since the radio never actually changes
     * state).
     */
    private void scheduleReachabilityRecheck() {
        if (reachabilityProbeInFlight) return;
        reachabilityProbeInFlight = true;
        bannerDebounceHandler.postDelayed(() -> {
            new Thread(() -> {
                boolean reachable = NetworkReachability.probe(getApplicationContext());
                reachabilityProbeInFlight = false;
                if (!reachable || isCurrentlyOnline) return;
                runOnUiThread(() -> {
                    boolean wasOffline = !isCurrentlyOnline;
                    isCurrentlyOnline = true;
                    updateOfflineBanner(true);
                    if (wasOffline) showSnackbar("Back online");
                    flushOfflineQueue();
                });
            }).start();
        }, 3000);
    }

    private static final long WATCHDOG_INTERVAL_MS = 12_000;
    private static final long WATCHDOG_ANSWER_TIMEOUT_MS = 7_000;
    private static final int WATCHDOG_MISSED_BEATS_BEFORE_WARNING = 2;
    private static final long WATCHDOG_SNACKBAR_COOLDOWN_MS = 60_000;

    /**
     * A hung WebView renderer (a runaway page script, a rare WebView-process
     * hiccup that doesn't always surface as onRenderProcessGone on every
     * Android version) otherwise just looks like a frozen white/blank
     * screen with no feedback and no way out except force-closing the whole
     * app. Every WATCHDOG_INTERVAL_MS this asks the page a trivial question
     * (its own title) - a healthy renderer answers within milliseconds. If
     * two heartbeats in a row never get an answer within the timeout, the
     * renderer is genuinely stuck, not just doing something slow once, and
     * a "Reload" Snackbar gives the person a way out that doesn't require
     * killing the app.
     */
    private void startWebViewWatchdog() {
        watchdogTick = () -> {
            if (webView == null) return;
            final boolean[] answered = {false};
            try {
                webView.evaluateJavascript("document.title||''", value -> answered[0] = true);
            } catch (Exception e) {
                answered[0] = true; // evaluateJavascript itself failing isn't a hang.
            }
            watchdogHandler.postDelayed(() -> {
                if (answered[0]) {
                    watchdogMissedBeats = 0;
                } else {
                    watchdogMissedBeats++;
                    if (watchdogMissedBeats >= WATCHDOG_MISSED_BEATS_BEFORE_WARNING) {
                        maybeShowHungPageWarning();
                    }
                }
                watchdogHandler.postDelayed(watchdogTick, WATCHDOG_INTERVAL_MS);
            }, WATCHDOG_ANSWER_TIMEOUT_MS);
        };
        watchdogHandler.postDelayed(watchdogTick, WATCHDOG_INTERVAL_MS);
    }

    private void stopWebViewWatchdog() {
        if (watchdogTick != null) {
            watchdogHandler.removeCallbacks(watchdogTick);
        }
    }

    private void maybeShowHungPageWarning() {
        long now = System.currentTimeMillis();
        if (now - watchdogSnackbarShownAt < WATCHDOG_SNACKBAR_COOLDOWN_MS) return;
        watchdogSnackbarShownAt = now;
        watchdogMissedBeats = 0;

        View root = findViewById(android.R.id.content);
        Snackbar snackbar = Snackbar.make(root, "This page isn't responding", Snackbar.LENGTH_INDEFINITE);
        snackbar.setBackgroundTint(ContextCompat.getColor(this, R.color.primary_dark_color));
        snackbar.setTextColor(ContextCompat.getColor(this, android.R.color.white));
        snackbar.setAction("Reload", v -> {
            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            attemptRealRefresh();
        });
        snackbar.setActionTextColor(ContextCompat.getColor(this, R.color.accent_color));
        snackbar.show();
    }

    private void showSnackbar(String message) {
        View root = findViewById(android.R.id.content);
        Snackbar snackbar = Snackbar.make(root, message, Snackbar.LENGTH_SHORT);
        snackbar.setBackgroundTint(ContextCompat.getColor(this, R.color.primary_dark_color));
        snackbar.setTextColor(ContextCompat.getColor(this, android.R.color.white));
        snackbar.show();
    }

    private int dpToPx(int dp) {
        if (cachedDensity == 0f) cachedDensity = getResources().getDisplayMetrics().density;
        return Math.round(dp * cachedDensity);
    }

    private void applyRippleForeground(View view) {
        try {
            view.setForeground(ContextCompat.getDrawable(this, R.drawable.nav_ripple));
        } catch (Exception e) {
            TypedValue outValue = new TypedValue();
            getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true);
            if (outValue.resourceId != 0) {
                view.setForeground(ContextCompat.getDrawable(this, outValue.resourceId));
            }
        }
    }

    private void setupBottomTabs() {
        JSONArray navItems = loadNavItems();
        if (navItems == null || navItems.length() == 0) {
            bottomTabBarContainer.setVisibility(View.GONE);
            return;
        }

        bottomTabBarContainer.setVisibility(View.VISIBLE);
        bottomTabBar.removeAllViews();
        tabContainers.clear();
        tabUrls.clear();
        tabBadgeGlow.clear();

        for (int i = 0; i < navItems.length(); i++) {
            JSONObject item = navItems.optJSONObject(i);
            if (item == null) continue;
            String label = item.optString("label", "Tab");
            String icon = item.optString("icon", "").trim();
            String url = item.optString("url", homeUrl);

            LinearLayout tabContainer = new LinearLayout(this);
            tabContainer.setOrientation(LinearLayout.VERTICAL);
            tabContainer.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams containerParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            tabContainer.setLayoutParams(containerParams);
            tabContainer.setClickable(true);
            tabContainer.setFocusable(true);
            tabContainer.setContentDescription(label);
            applyRippleForeground(tabContainer);

            ImageView iconView = new ImageView(this);
            iconView.setImageResource(tabIconFor(label, icon));
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconView.setLayoutParams(new LinearLayout.LayoutParams(dpToPx(20), dpToPx(20)));
            tabBadgeGlow.add(null);

            TextView labelView = new TextView(this);
            labelView.setText(label);
            labelView.setGravity(Gravity.CENTER);
            labelView.setTextSize(9.5f);
            labelView.setPadding(0, dpToPx(0), 0, 0);
            labelView.setMaxLines(1);

            tabContainer.addView(iconView);
            tabContainer.addView(labelView);
            tabContainer.setOnClickListener(v -> {
                v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                iconView.animate().cancel();
                iconView.setScaleX(0.7f);
                iconView.setScaleY(0.7f);
                iconView.animate().scaleX(1f).scaleY(1f)
                        .setInterpolator(new android.view.animation.OvershootInterpolator())
                        .setDuration(280).start();
                currentActiveUrl = url;
                webView.loadUrl(url);
                refreshTabHighlighting();
                moveIndicatorToActiveTab();
            });

            bottomTabBar.addView(tabContainer);
            tabContainers.add(tabContainer);
            tabUrls.add(url);
        }

        refreshTabHighlighting();
        moveIndicatorToActiveTab();
    }

    private void moveIndicatorToActiveTab() {
        if (tabIndicator == null || tabUrls.isEmpty()) return;
        int activeIndex = tabUrls.indexOf(currentActiveUrl);
        if (activeIndex < 0) activeIndex = 0;
        final int idx = activeIndex;

        bottomTabBar.post(() -> {
            int tabWidth = bottomTabBar.getWidth() / Math.max(1, tabUrls.size());
            if (tabWidth <= 0) return;
            android.view.ViewGroup.LayoutParams params = tabIndicator.getLayoutParams();
            params.width = tabWidth;
            tabIndicator.setLayoutParams(params);
            tabIndicator.animate().x(tabWidth * idx).setDuration(200).start();

            if (tabNotch != null) {
                float notchX = tabWidth * idx + (tabWidth - tabNotch.getWidth()) / 2f;
                tabNotch.animate().x(notchX).alpha(0.18f).setDuration(200).start();
            }
        });
    }

    private void refreshTabHighlighting() {
        int activeColor = ContextCompat.getColor(this, R.color.accent_color);
        int inactiveColor = ContextCompat.getColor(this, R.color.tab_inactive);

        for (int i = 0; i < tabContainers.size(); i++) {
            LinearLayout container = tabContainers.get(i);
            boolean active = tabUrls.get(i).equals(currentActiveUrl);
            int color = active ? activeColor : inactiveColor;
            for (int j = 0; j < container.getChildCount(); j++) {
                View child = container.getChildAt(j);
                if (child instanceof TextView) {
                    ((TextView) child).setTextColor(color);
                } else if (child instanceof ImageView) {
                    ((ImageView) child).setColorFilter(color);
                }
            }

            if (i < tabBadgeGlow.size() && tabBadgeGlow.get(i) != null) {
                GradientDrawable glow = tabBadgeGlow.get(i);
                if (active) {
                    glow.setStroke(dpToPx(1), activeColor);
                } else {
                    glow.setStroke(0, Color.TRANSPARENT);
                }
            }
        }
    }

    private JSONArray loadNavItems() {
        if (cachedNavItems != null) return cachedNavItems;

        try (InputStream is = getAssets().open("nav_items.json")) {
            BufferedReader reader = new BufferedReader(new InputStreamReader(is));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            cachedNavItems = new JSONArray(sb.toString());
        } catch (Exception e) {
            cachedNavItems = new JSONArray();
        }
        return cachedNavItems;
    }

    /** Swipe in from the left edge = go back (like a native app). */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        try {
            float d = getResources().getDisplayMetrics().density;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    edgeDownX = ev.getX() <= 24 * d ? ev.getX() : -1f;
                    edgeDownY = ev.getY();
                    break;
                case MotionEvent.ACTION_UP:
                    if (edgeDownX >= 0) {
                        float dx = ev.getX() - edgeDownX, dy = Math.abs(ev.getY() - edgeDownY);
                        edgeDownX = -1f;
                        if (dx > 90 * d && dy < 70 * d && webView != null && webView.canGoBack()) {
                            goingBack = true;
                            webView.goBack();
                            return true;
                        }
                    }
                    break;
                case MotionEvent.ACTION_CANCEL:
                    edgeDownX = -1f;
                    break;
                default:
                    break;
            }
        } catch (Exception ignored) { }
        return super.dispatchTouchEvent(ev);
    }

    /**
     * Registered via OnBackPressedDispatcher instead of overriding
     * onBackPressed() directly - on Android 13+ (with the manifest's
     * enableOnBackInvokedCallback flag) this is what lets the system show
     * its real predictive-back swipe preview animation instead of the old
     * abrupt "just close" behavior, while still working identically on
     * older versions.
     */
    private void setupBackHandling() {
        OnBackPressedCallback callback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (webView.canGoBack()) {
                    goingBack = true;
                    webView.goBack();
                    return;
                }
                if (backPressedAt + 2000 > System.currentTimeMillis()) {
                    // Let this one fall through to the platform's actual
                    // default back behavior (finish the Activity) instead
                    // of re-triggering this same callback.
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    return;
                }
                backPressedAt = System.currentTimeMillis();
                showSnackbar("Press back again to exit");
            }
        };
        getOnBackPressedDispatcher().addCallback(this, callback);
    }
}

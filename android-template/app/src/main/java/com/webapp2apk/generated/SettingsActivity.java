package com.webapp2apk.generated;

import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.appcompat.widget.Toolbar;
import androidx.core.content.pm.PackageInfoCompat;
import androidx.core.os.LocaleListCompat;
import com.google.firebase.messaging.FirebaseMessaging;

import java.io.File;

/**
 * Native settings screen (not part of the web app) for the handful of
 * things that only make sense at the device/app level: App Lock, push
 * notification opt-out, offline sync status, and clearing the local page
 * cache. Its header uses the same primary color the rest of the generated
 * app is themed with, so it doesn't look like a bolted-on system screen.
 */
public class SettingsActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "webapp2apk_prefs";
    private static final String KEY_NOTIFICATIONS_ENABLED = "notifications_enabled";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        Toolbar toolbar = findViewById(R.id.settingsToolbar);
        toolbar.setTitle("Settings");
        toolbar.setNavigationOnClickListener(v -> finish());

        setupAppLockRow();
        setupKioskModeRow();
        setupNotificationsRow();
        setupSyncRow();
        setupPagesRow();
        setupClearCacheRow();
        setupUpdateRows();
        setupGoogleSignInRow();
        setupBatteryOptimizationRow();
        setupLanguageRow();
        setupVersionText();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Reflect a queue that may have drained (or grown) while this screen
        // was in the background, without needing a manual refresh.
        refreshSyncStatus();
        refreshPagesStatus();
        // Also reflect a battery-exemption grant made while the person was
        // over in system Settings, in case they backed out to here after.
        refreshBatteryOptimizationStatus();
    }

    private void setupUpdateRows() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        Switch autoUpdate = findViewById(R.id.autoUpdateSwitch);
        autoUpdate.setChecked(UpdateManager.isAutoUpdateEnabled(this));
        autoUpdate.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(UpdateManager.K_AUTO_UPDATE, checked).apply());

        Switch mobileData = findViewById(R.id.updateMobileDataSwitch);
        mobileData.setChecked(UpdateManager.isMeteredAllowed(this));
        mobileData.setOnCheckedChangeListener((button, checked) ->
                prefs.edit().putBoolean(UpdateManager.K_ALLOW_METERED, checked).apply());

        Switch background = findViewById(R.id.backgroundModeSwitch);
        background.setChecked(KeepAliveService.isEnabled(this));
        background.setOnCheckedChangeListener((button, checked) ->
                KeepAliveService.setEnabled(this, checked));
    }

    private void setupKioskModeRow() {
        Switch kioskSwitch = findViewById(R.id.kioskModeSwitch);
        kioskSwitch.setChecked(KioskModeManager.isEnabled(this));

        kioskSwitch.setOnCheckedChangeListener((button, checked) -> {
            KioskModeManager.setEnabled(this, checked);
            try {
                if (checked) {
                    startLockTask();
                } else {
                    stopLockTask();
                }
            } catch (Exception ignored) {
                // Not pinned yet, or this OEM blocks it - the preference is
                // still saved either way, and MainActivity re-applies it
                // correctly on its own next resume regardless.
            }
        });
    }

    /** "YouTube sign-in": keep the person's email and open Google's own sign-in page with it filled in. */
    private void setupGoogleSignInRow() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        TextView subtext = findViewById(R.id.googleSignInSubtext);
        TextView button = findViewById(R.id.googleSignInButton);
        String saved = prefs.getString("google_signin_email", "");
        if (!saved.isEmpty()) {
            subtext.setText("Email: " + saved + ". Tap to sign in again or change it.");
            button.setText("Sign in / change email");
        }
        button.setOnClickListener(v -> {
            final android.widget.EditText input = new android.widget.EditText(this);
            input.setHint("you@gmail.com");
            input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
            input.setText(prefs.getString("google_signin_email", ""));
            int pad = (int) (20 * getResources().getDisplayMetrics().density);
            android.widget.FrameLayout box = new android.widget.FrameLayout(this);
            box.setPadding(pad, pad / 2, pad, 0);
            box.addView(input);
            new AlertDialog.Builder(this)
                    .setTitle("Google account email")
                    .setMessage("Google's own page opens next. Type your password there; this app never sees it.")
                    .setView(box)
                    .setPositiveButton("Continue", (d, w) -> {
                        String email = input.getText().toString().trim();
                        prefs.edit().putString("google_signin_email", email).apply();
                        Intent i = new Intent(this, GoogleSignInActivity.class);
                        i.putExtra(GoogleSignInActivity.EXTRA_EMAIL, email);
                        startActivity(i);
                        setupGoogleSignInRow();
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });
    }

    private void setupBatteryOptimizationRow() {
        refreshBatteryOptimizationStatus();

        TextView button = findViewById(R.id.batteryOptimizationButton);
        button.setOnClickListener(v -> {
            try {
                Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Exception e) {
                // Some OEM skins (MIUI, ColorOS, etc.) don't implement this
                // action - fall back to the general battery settings screen,
                // where the person can usually find an equivalent option
                // under a differently-named menu.
                try {
                    startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void refreshBatteryOptimizationStatus() {
        TextView subtext = findViewById(R.id.batteryOptimizationSubtext);
        TextView button = findViewById(R.id.batteryOptimizationButton);
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        boolean exempted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
                || (powerManager != null && powerManager.isIgnoringBatteryOptimizations(getPackageName()));
        if (exempted) {
            subtext.setText("Enabled - this app can run reliably in the background");
            button.setVisibility(View.GONE);
        } else {
            subtext.setText("Some phones aggressively stop background apps, which can delay notifications and offline sync");
            button.setVisibility(View.VISIBLE);
        }
    }

    private void setupAppLockRow() {
        Switch appLockSwitch = findViewById(R.id.appLockSwitch);
        appLockSwitch.setChecked(AppLockManager.isEnabled(this));

        appLockSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (!checked) {
                AppLockManager.setEnabled(this, false);
                return;
            }
            if (!AppLockManager.isAvailableOnDevice(this)) {
                Toast.makeText(this,
                        "Set up a fingerprint, face unlock, or screen lock in your phone's settings first",
                        Toast.LENGTH_LONG).show();
                button.setChecked(false);
                return;
            }
            AppLockManager.setEnabled(this, true);
            // The person just proved who they are by turning this on -
            // don't immediately challenge them again on their way out of
            // this screen.
            App.sessionUnlocked = true;
        });
    }

    private void setupNotificationsRow() {
        boolean pushEnabled = App.appConfig.optBoolean("push_enabled", false);
        Switch notificationsSwitch = findViewById(R.id.notificationsSwitch);

        if (!pushEnabled) {
            notificationsSwitch.setEnabled(false);
            notificationsSwitch.setChecked(false);
            TextView subtext = findViewById(R.id.notificationsSubtext);
            subtext.setText("Not available for this app");
            return;
        }

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        boolean subscribed = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true);
        notificationsSwitch.setChecked(subscribed);

        notificationsSwitch.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, checked).apply();
            String requestId = App.appConfig.optString("request_id", "");
            String topic = requestId.isEmpty() ? "broadcast_all" : "app_" + requestId;
            try {
                FirebaseMessaging messaging = FirebaseMessaging.getInstance();
                if (checked) {
                    messaging.subscribeToTopic(topic);
                    messaging.subscribeToTopic("broadcast_all");
                } else {
                    messaging.unsubscribeFromTopic(topic);
                    messaging.unsubscribeFromTopic("broadcast_all");
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void setupSyncRow() {
        TextView syncNowButton = findViewById(R.id.settingsSyncNowButton);
        refreshSyncStatus();

        syncNowButton.setOnClickListener(v -> new Thread(() -> {
            OfflineQueueSync.FlushResult result = OfflineQueueSync.flush(this);
            runOnUiThread(() -> {
                refreshSyncStatus();
                String message;
                if (result.succeeded > 0) {
                    message = result.succeeded + " change(s) sent";
                } else if (result.dropped > 0) {
                    message = result.dropped + " item(s) couldn't be sent and were discarded";
                } else if (result.remaining > 0) {
                    message = "Could not send yet: " + (result.lastErrorMessage != null ? result.lastErrorMessage : "no connection");
                } else {
                    message = "Nothing to send right now";
                }
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            });
        }).start());
    }

    private void refreshSyncStatus() {
        TextView statusText = findViewById(R.id.settingsSyncStatusText);
        int pending = OfflineQueueSync.getQueueSize(this);
        if (pending <= 0) {
            statusText.setText("Up to date");
        } else if (pending == 1) {
            statusText.setText("1 change waiting to sync");
        } else {
            statusText.setText(pending + " changes waiting to sync");
        }
        String why = OfflineQueueSync.getLastError(this);
        if (pending > 0 && why != null) statusText.setText(statusText.getText() + "\nLast problem: " + why);
    }

    // ---- Saved pages ("Update pages") ----

    private final android.os.Handler pagesHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable pagesTicker = new Runnable() {
        @Override public void run() {
            refreshPagesStatus();
            if (PageSync.isRunning() || PageKeeper.isManualRunning()) pagesHandler.postDelayed(this, 500);
        }
    };

    private void setupPagesRow() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        Switch instant = findViewById(R.id.instantPagesSwitch);
        instant.setChecked(prefs.getBoolean(PageSync.K_INSTANT, true));
        instant.setOnCheckedChangeListener((b, checked) ->
                prefs.edit().putBoolean(PageSync.K_INSTANT, checked).apply());

        TextView button = findViewById(R.id.updatePagesButton);
        button.setOnClickListener(v -> {
            if (PageSync.isRunning() || PageKeeper.isManualRunning()) {
                Toast.makeText(this, "Already fetching pages", Toast.LENGTH_SHORT).show();
                return;
            }
            final String home = App.appConfig.optString("app_url", getString(R.string.app_url)).replace("#chrome", "");
            // 1) fetch every page listed in the site's files.php and write it into the app folder
            PageKeeper.fetchAllNow(getApplicationContext(), home, getSharedPreferences("pagekeeper", MODE_PRIVATE).getString("ua", System.getProperty("http.agent")), null, new PageKeeper.Listener() {
                @Override public void onProgress(int done, int total) {
                    runOnUiThread(() -> refreshPagesStatus());
                }
                @Override public void onFinished(int saved, int total) {
                    runOnUiThread(() -> {
                        Toast.makeText(SettingsActivity.this,
                                total > 0 ? "Fetched " + saved + " of " + total + " pages" : "No pages listed (files.php) - checking links",
                                Toast.LENGTH_LONG).show();
                        // 2) then the normal crawl saves their stylesheets, scripts, images and any other linked pages
                        PageSync.start(getApplicationContext(), home, true, new PageSync.Listener() {
                            @Override public void onProgress(int d, int t) {}
                            @Override public void onFinished(int pagesSaved) {
                                runOnUiThread(() -> refreshPagesStatus());
                            }
                        });
                        pagesHandler.post(pagesTicker);
                        refreshPagesStatus();
                    });
                }
            });
            pagesHandler.post(pagesTicker);
        });
        refreshPagesStatus();
        if (PageSync.isRunning() || PageKeeper.isManualRunning()) pagesHandler.post(pagesTicker);
    }

    private void refreshPagesStatus() {
        TextView status = findViewById(R.id.pagesStatusText);
        TextView button = findViewById(R.id.updatePagesButton);
        if (status == null) return;
        if (PageKeeper.isManualRunning()) {
            status.setText("Fetching pages... " + PageKeeper.manualDone() + " of " + PageKeeper.manualTotal());
            button.setAlpha(0.5f);
            return;
        }
        if (PageSync.isRunning()) {
            status.setText("Updating... " + PageSync.progressDone() + " of " + Math.max(PageSync.progressTotal(), PageSync.progressDone()) + " pages");
            button.setAlpha(0.5f);
            return;
        }
        button.setAlpha(1f);
        long last = PageSync.lastSync(this);
        int count = PageSync.savedCount(this);
        if (last <= 0) {
            status.setText("No pages saved yet - tap Fetch pages now while online");
        } else {
            CharSequence ago = android.text.format.DateUtils.getRelativeTimeSpanString(
                    last, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS);
            status.setText(count + " pages saved - updated " + ago);
        }
    }

    @Override
    protected void onDestroy() {
        pagesHandler.removeCallbacks(pagesTicker);
        super.onDestroy();
    }

    private void setupClearCacheRow() {
        TextView statusButton = findViewById(R.id.settingsStatusButton);
        statusButton.setOnClickListener(v -> startActivity(new Intent(this, StatusActivity.class)));
        TextView reopenButton = findViewById(R.id.settingsReopenButton);
        reopenButton.setOnClickListener(v -> {
            if (UpdateRelaunch.canOpenFromBackground(getApplicationContext())) {
                Toast.makeText(this, "Already allowed: the app reopens itself after an update", Toast.LENGTH_LONG).show();
            } else {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:" + getPackageName())));
                    Toast.makeText(this, "Turn on \"Allow display over other apps\" so the app can reopen itself", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(this, "Could not open that setting", Toast.LENGTH_SHORT).show();
                }
            }
        });
        TextView savedLoginsButton = findViewById(R.id.settingsSavedLoginsButton);
        savedLoginsButton.setOnClickListener(v -> showSavedLogins());
        TextView clearCacheButton = findViewById(R.id.settingsClearCacheButton);
        clearCacheButton.setOnClickListener(v -> {
            File cacheDir = new File(getFilesDir(), "webcache");
            File[] files = cacheDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    f.delete();
                }
            }
            File[] assetFiles = new File(getFilesDir(), "webassets").listFiles();
            if (assetFiles != null) {
                for (File f : assetFiles) {
                    f.delete();
                }
            }
            new File(getFilesDir(), "pages_index.txt").delete();
            PageKeeper.clearAll(getApplicationContext());
            getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
                    .remove(PageSync.K_LAST_SYNC).remove(PageSync.K_PAGE_COUNT).apply();
            refreshPagesStatus();
            Toast.makeText(this, "Offline cache cleared", Toast.LENGTH_SHORT).show();
        });
    }

    // Must match locales_config.xml (minus "System default", which isn't a
    // real locale - it's LocaleListCompat.getEmptyLocaleList(), meaning
    // "defer to whatever the phone's system language is").
    private static final String[] LANGUAGE_LABELS = {"System default", "English", "Kiswahili", "Français", "Luganda"};
    private static final String[] LANGUAGE_TAGS = {null, "en", "sw", "fr", "lg"};

    private void setupLanguageRow() {
        View languageRow = findViewById(R.id.languageRow);
        reflectCurrentLanguage();

        languageRow.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("App language")
                .setItems(LANGUAGE_LABELS, (dialog, which) -> {
                    LocaleListCompat locales = LANGUAGE_TAGS[which] == null
                            ? LocaleListCompat.getEmptyLocaleList()
                            : LocaleListCompat.forLanguageTags(LANGUAGE_TAGS[which]);
                    // This recreates every activity in the task to apply
                    // immediately (AppCompatDelegate's documented behavior)
                    // - including this Settings screen itself, so there's
                    // no separate "restart to apply" step for the person.
                    AppCompatDelegate.setApplicationLocales(locales);
                })
                .show());
    }

    private int currentLanguageIndex() {
        String currentTag = AppCompatDelegate.getApplicationLocales().toLanguageTags();
        for (int i = 1; i < LANGUAGE_TAGS.length; i++) {
            if (LANGUAGE_TAGS[i].equals(currentTag)) return i;
        }
        return 0;
    }

    private void reflectCurrentLanguage() {
        TextView valueText = findViewById(R.id.languageValueText);
        valueText.setText(LANGUAGE_LABELS[currentLanguageIndex()]);
    }

    private void setupVersionText() {
        TextView versionText = findViewById(R.id.settingsVersionText);
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            long versionCode = PackageInfoCompat.getLongVersionCode(info);
            versionText.setText("Version " + info.versionName + " (" + versionCode + ")");
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ saved logins (one per login page)

    private void showSavedLogins() {
        final java.util.List<String[]> list = CredentialVault.list(getApplicationContext());
        if (list.isEmpty()) {
            Toast.makeText(this, "No saved logins yet. Sign in once and the app remembers it for that login page.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[list.size()];
        for (int i = 0; i < list.size(); i++) labels[i] = list.get(i)[1] + "\n" + list.get(i)[0];
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Saved logins")
                .setItems(labels, (d, which) -> editSavedLogin(list.get(which)[0], list.get(which)[1]))
                .setNegativeButton("Close", null)
                .show();
    }

    private void editSavedLogin(final String key, String username) {
        final float dp = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding((int) (20 * dp), (int) (8 * dp), (int) (20 * dp), 0);
        final android.widget.EditText user = new android.widget.EditText(this);
        user.setHint("Username");
        user.setText(username);
        user.setSingleLine(true);
        final android.widget.EditText pass = new android.widget.EditText(this);
        pass.setHint("New password (leave empty to keep the current one)");
        pass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pass.setSingleLine(true);
        box.addView(user);
        box.addView(pass);
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(key)
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    CredentialVault.update(getApplicationContext(), key, user.getText().toString().trim(), pass.getText().toString());
                    Toast.makeText(this, "Login updated", Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Delete", (d, w) -> {
                    CredentialVault.clear(getApplicationContext(), key);
                    Toast.makeText(this, "Login deleted", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}

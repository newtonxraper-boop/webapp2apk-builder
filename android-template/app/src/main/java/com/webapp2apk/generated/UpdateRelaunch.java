package com.webapp2apk.generated;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/**
 * Opens the NEW version by itself after the app has updated itself.
 *
 * Installing an update makes Android stop the old app. Just before the install is committed {@link #arm} leaves a note;
 * when the new version starts (MY_PACKAGE_REPLACED) {@link #relaunchIfArmed} opens the app again.
 *
 * Android 10+ limits apps from opening a screen from the background, so there are two layers:
 *  1. it tries to open the app directly (works when "Display over other apps" is allowed for the app, and on older Android);
 *  2. otherwise it shows an "Updated - tap to open" notification that is also a full-screen notification, which opens
 *     the app by itself on phones that allow it, and is one tap away on the others.
 */
final class UpdateRelaunch {

    private static final String PREFS = "update_relaunch";
    private static final String K_ARMED_AT = "armed_at";
    private static final String CHANNEL = "app_update_reopen";
    private static final int NOTIF_ID = 7414;
    private static final long MAX_AGE_MS = 15 * 60_000L;

    private UpdateRelaunch() {}

    private static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static void arm(Context c) { p(c).edit().putLong(K_ARMED_AT, System.currentTimeMillis()).apply(); }

    static void disarm(Context c) { p(c).edit().remove(K_ARMED_AT).apply(); }

    /** True if "Display over other apps" is allowed - that is what lets the app reopen itself from the background. */
    static boolean canOpenFromBackground(Context c) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(c);
    }

    static void relaunchIfArmed(Context ctx) {
        Context c = ctx.getApplicationContext();
        long at = p(c).getLong(K_ARMED_AT, 0);
        if (at == 0 || System.currentTimeMillis() - at > MAX_AGE_MS) { disarm(c); return; }
        disarm(c);

        Intent open = new Intent(c, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        // Layer 1: open it directly.
        try { c.startActivity(open); } catch (Throwable ignored) { }

        // Layer 2: notification (+ full-screen) so the new version opens, or is one tap away.
        try {
            PendingIntent pi = PendingIntent.getActivity(c, 7414, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) {
                    NotificationChannel ch = new NotificationChannel(CHANNEL, "App updated - open",
                            NotificationManager.IMPORTANCE_HIGH);
                    nm.createNotificationChannel(ch);
                }
            }
            if (!NotificationManagerCompat.from(c).areNotificationsEnabled()) return;
            NotificationCompat.Builder b = new NotificationCompat.Builder(c, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_notify)
                    .setContentTitle(c.getString(R.string.app_name) + " updated")
                    .setContentText("Tap to open the new version")
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_STATUS)
                    .setContentIntent(pi)
                    .setFullScreenIntent(pi, true)
                    .setAutoCancel(true)
                    .setTimeoutAfter(120_000L);
            NotificationManagerCompat.from(c).notify(NOTIF_ID, b.build());
        } catch (SecurityException ignored) {
        } catch (Throwable ignored) {
        }
    }

    /** Called when the app is open again: remove the reopen notification. */
    static void clearNotification(Context c) {
        try { NotificationManagerCompat.from(c).cancel(NOTIF_ID); } catch (Throwable ignored) { }
    }
}

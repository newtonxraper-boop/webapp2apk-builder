package com.webapp2apk.generated;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Foreground service of type "mediaPlayback". It does three things that keep
 * a web music player alive in the background:
 *
 *  1. Android treats the app as "playing music", so it is not frozen or killed
 *     when the person leaves the app or locks the screen.
 *  2. It shows the standard music notification (title, artist, cover, previous /
 *     play-pause / next / close) and lock-screen controls, through a MediaSession.
 *  3. It holds audio focus, so a phone call pauses the song.
 *
 * The page itself (the WebView) is what actually makes the sound. Button presses
 * are sent back to the page through MediaBridge.dispatch().
 */
public class MediaPlaybackService extends Service {

    static final String ACTION_META = "tb.META";
    static final String ACTION_PLAY_STATE = "tb.PLAY_STATE";
    static final String ACTION_CLEAR = "tb.CLEAR";
    static final String ACTION_PLAY = "tb.PLAY";
    static final String ACTION_PAUSE = "tb.PAUSE";
    static final String ACTION_NEXT = "tb.NEXT";
    static final String ACTION_PREV = "tb.PREV";
    static final String ACTION_STOP = "tb.STOP";
    private static final String EXTRA = "data";

    private static final String CHANNEL_ID = "media_playback";
    private static final int NOTIF_ID = 7412;
    private static final long PAUSED_TIMEOUT_MS = 10 * 60 * 1000L;   // paused this long in the background -> end the session

    private static volatile MediaPlaybackService instance;
    private static volatile boolean playing = false;

    private final Handler main = new Handler(Looper.getMainLooper());
    private MediaSession session;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean inForeground = false;
    private boolean hasFocus = false;

    private String title = "", artist = "", artUrl = "";
    private long durationMs = 0, positionMs = 0, positionAt = 0;
    private Bitmap art;
    private android.os.PowerManager.WakeLock wakeLock;
    private android.net.wifi.WifiManager.WifiLock wifiLock;

    private final Runnable pausedTimeout = () -> endSession(true);

    // The WebView (Chromium) already requests/handles audio focus for the song it plays, and pauses it itself on a phone call.
    // Requesting focus here too made the two fight: the page's own audio took focus from this service, the service saw a "loss"
    // and told the page to pause, so the song stopped by itself. So this service no longer takes part in audio focus.
    private final AudioManager.OnAudioFocusChangeListener focusListener = change -> { };

    /* ------------------------------------------------------------ static API */

    static boolean isPlaying() { return playing; }

    /** Sends a command to the service, starting it (as a foreground service) when a song begins. */
    static void send(Context c, String action, String data) {
        Context app = c.getApplicationContext();
        Intent i = new Intent(app, MediaPlaybackService.class).setAction(action);
        if (data != null) i.putExtra(EXTRA, data);
        try {
            if (instance != null) {
                app.startService(i);
            } else if (ACTION_CLEAR.equals(action) || (ACTION_PLAY_STATE.equals(action) && "0".equals(data))) {
                // nothing is running, nothing to clear
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) app.startForegroundService(i);
                else app.startService(i);
            }
        } catch (Exception ignored) {
            // Android refused to start it from the background. The next play started from the screen will work.
        }
    }

    static void updatePosition(long dur, long pos) {
        MediaPlaybackService s = instance;
        if (s != null) s.onPosition(dur, pos);
    }

    /* ------------------------------------------------------------ lifecycle */

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        session = new MediaSession(this, "TuneboxMedia");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { MediaBridge.dispatch("play", 0); }
            @Override public void onPause() { MediaBridge.dispatch("pause", 0); }
            @Override public void onSkipToNext() { MediaBridge.dispatch("next", 0); }
            @Override public void onSkipToPrevious() { MediaBridge.dispatch("prev", 0); }
            @Override public void onSeekTo(long pos) { MediaBridge.dispatch("seek", pos / 1000.0); }
            @Override public void onStop() { endSession(true); }
        });
        session.setActive(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Music playback", NotificationManager.IMPORTANCE_LOW);
                ch.setShowBadge(false);
                ch.setSound(null, null);
                nm.createNotificationChannel(ch);
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent != null ? intent.getAction() : null;
        String data = intent != null ? intent.getStringExtra(EXTRA) : null;

        // A service started with startForegroundService() MUST call startForeground() quickly, whatever the command is.
        if (!inForeground && !ACTION_CLEAR.equals(action)) {
            if (!goForeground()) { stopSelf(); return START_NOT_STICKY; }
        }

        if (action == null) return START_NOT_STICKY;
        switch (action) {
            case ACTION_META:
                applyMeta(data);
                break;
            case ACTION_PLAY_STATE:
                setPlaying("1".equals(data));
                break;
            case ACTION_PLAY:  MediaBridge.dispatch("play", 0); break;
            case ACTION_PAUSE: MediaBridge.dispatch("pause", 0); break;
            case ACTION_NEXT:  MediaBridge.dispatch("next", 0); break;
            case ACTION_PREV:  MediaBridge.dispatch("prev", 0); break;
            case ACTION_STOP:
                MediaBridge.dispatch("pause", 0);
                endSession(true);
                break;
            case ACTION_CLEAR:
                endSession(false);
                break;
            default:
                break;
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        endSession(false);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(pausedTimeout);
        holdLocks(false);
        abandonFocus();
        try { session.setActive(false); session.release(); } catch (Exception ignored) { }
        playing = false;
        instance = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    /* ------------------------------------------------------------ state */

    /** Keeps the CPU and Wi-Fi awake while a song plays, so streaming continues with the screen off. */
    private void holdLocks(boolean on) {
        try {
            if (on) {
                if (wakeLock == null) {
                    android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                    if (pm != null) { wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "tunebox:music"); wakeLock.setReferenceCounted(false); }
                }
                if (wakeLock != null && !wakeLock.isHeld()) wakeLock.acquire(6 * 60 * 60 * 1000L);
                if (wifiLock == null) {
                    android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                    if (wm != null) {
                        int mode = Build.VERSION.SDK_INT >= 29 ? android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY : android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF;
                        wifiLock = wm.createWifiLock(mode, "tunebox:music"); wifiLock.setReferenceCounted(false);
                    }
                }
                if (wifiLock != null && !wifiLock.isHeld()) wifiLock.acquire();
            } else {
                if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
                if (wifiLock != null && wifiLock.isHeld()) wifiLock.release();
            }
        } catch (Exception ignored) { }
    }

    private void setPlaying(boolean on) {
        playing = on;
        holdLocks(on);
        main.removeCallbacks(pausedTimeout);
        if (on) {
            requestFocus();
            positionAt = System.currentTimeMillis();
        } else {
            positionMs = estimatedPosition();
            main.postDelayed(pausedTimeout, PAUSED_TIMEOUT_MS);
        }
        updateSessionState();
        refreshNotification();
    }

    private long estimatedPosition() {
        return playing ? positionMs + (System.currentTimeMillis() - positionAt) : positionMs;
    }

    private void onPosition(long dur, long pos) {
        boolean durChanged = dur > 0 && dur != durationMs;
        long drift = Math.abs(estimatedPosition() - pos);
        if (dur > 0) durationMs = dur;
        positionMs = pos;
        positionAt = System.currentTimeMillis();
        if (durChanged) updateMetadata();
        if (durChanged || drift > 2500) updateSessionState();
    }

    private void applyMeta(String json) {
        try {
            JSONObject o = new JSONObject(json);
            String newArt = o.optString("art", "");
            boolean newSong = !o.optString("title", "").equals(title) || !newArt.equals(artUrl);
            title = o.optString("title", "");
            artist = o.optString("artist", "");
            durationMs = o.optLong("dur", 0);
            if (newSong) { positionMs = 0; positionAt = System.currentTimeMillis(); }
            if (!newArt.equals(artUrl)) {
                artUrl = newArt;
                art = null;
                loadArt(newArt);
            }
        } catch (Exception ignored) { }
        updateMetadata();
        updateSessionState();
        refreshNotification();
    }

    private void endSession(boolean notifyPage) {
        MediaBridge.markInactive();
        playing = false;
        holdLocks(false);
        main.removeCallbacks(pausedTimeout);
        if (notifyPage) MediaBridge.dispatch("pause", 0);
        abandonFocus();
        try { stopForeground(true); } catch (Exception ignored) { }
        inForeground = false;
        stopSelf();
    }

    /* ------------------------------------------------------------ audio focus */

    private void requestFocus() {
        if (true) return;   // see focusListener: the WebView handles audio focus
        if (hasFocus || audioManager == null) return;
        try {
            int r;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(focusListener, main)
                        .build();
                r = audioManager.requestAudioFocus(focusRequest);
            } else {
                r = audioManager.requestAudioFocus(focusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            }
            hasFocus = r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch (Exception ignored) { }
    }

    private void abandonFocus() {
        if (audioManager == null) return;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (focusRequest != null) audioManager.abandonAudioFocusRequest(focusRequest);
            } else {
                audioManager.abandonAudioFocus(focusListener);
            }
        } catch (Exception ignored) { }
        hasFocus = false;
    }

    /* ------------------------------------------------------------ session + notification */

    private void updateMetadata() {
        try {
            MediaMetadata.Builder b = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs > 0 ? durationMs : -1);
            if (art != null) b.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
            session.setMetadata(b.build());
        } catch (Exception ignored) { }
    }

    private void updateSessionState() {
        try {
            long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                    | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS
                    | PlaybackState.ACTION_SEEK_TO | PlaybackState.ACTION_STOP;
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(actions)
                    .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
                            Math.max(0, estimatedPosition()), playing ? 1f : 0f)
                    .build());
        } catch (Exception ignored) { }
    }

    private PendingIntent cmd(String action, int req) {
        Intent i = new Intent(this, MediaPlaybackService.class).setAction(action);
        return PendingIntent.getService(this, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification.Action action(int iconRes, String label, String action, int req) {
        return new Notification.Action.Builder(Icon.createWithResource("android", iconRes), label, cmd(action, req)).build();
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent tap = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_notify)
                .setContentTitle(title.isEmpty() ? getString(R.string.app_name) : title)
                .setContentText(artist)
                .setContentIntent(tap)
                .setDeleteIntent(cmd(ACTION_STOP, 5))
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setVisibility(Notification.VISIBILITY_PUBLIC);
        if (art != null) b.setLargeIcon(art);
        b.addAction(action(android.R.drawable.ic_media_previous, "Previous", ACTION_PREV, 1));
        if (playing) b.addAction(action(android.R.drawable.ic_media_pause, "Pause", ACTION_PAUSE, 2));
        else b.addAction(action(android.R.drawable.ic_media_play, "Play", ACTION_PLAY, 2));
        b.addAction(action(android.R.drawable.ic_media_next, "Next", ACTION_NEXT, 3));
        b.addAction(action(android.R.drawable.ic_menu_close_clear_cancel, "Close", ACTION_STOP, 4));
        b.setStyle(new Notification.MediaStyle()
                .setMediaSession(session.getSessionToken())
                .setShowActionsInCompactView(0, 1, 2));
        return b.build();
    }

    private boolean goForeground() {
        try {
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIF_ID, n);
            }
            inForeground = true;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void refreshNotification() {
        if (!inForeground) return;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification());
        } catch (Exception ignored) { }
    }

    /** Downloads the cover picture in the background and shows it when it arrives. */
    private void loadArt(final String url) {
        if (url == null || !url.startsWith("http")) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                InputStream in = c.getInputStream();
                try {
                    Bitmap raw = BitmapFactory.decodeStream(in);
                    if (raw != null) {
                        int max = 512, w = raw.getWidth(), h = raw.getHeight();
                        bmp = (w > max || h > max)
                                ? Bitmap.createScaledBitmap(raw, w >= h ? max : w * max / h, h > w ? max : h * max / w, true)
                                : raw;
                    }
                } finally { in.close(); }
            } catch (Exception ignored) { }
            final Bitmap result = bmp;
            main.post(() -> {
                if (instance != this || result == null || !url.equals(artUrl)) return;
                art = result;
                updateMetadata();
                refreshNotification();
            });
        }, "tb-cover").start();
    }

}

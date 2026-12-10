# Background audio (music keeps playing when the app is left)

## Why it stopped before
When you left the app, `MainActivity.onPause()` called `webView.onPause()` (and `pauseTimers()`).
That freezes the page, so the music stopped. The old "Stay active" service (`KeepAliveService`) only keeps the
process alive; it does not tell Android that music is playing.

## What was added
| File | What it does |
|---|---|
| `MediaBridge.java` | `window.AndroidMedia` for the page: `setMeta`, `setPlaying`, `setPosition`, `clear` |
| `MediaPlaybackService.java` | Foreground service (`mediaPlayback`) + music notification + lock-screen controls + audio focus |
| `MainActivity.java` | Registers the bridge; does NOT pause the WebView while a song session is active; cleans up on destroy |
| `AndroidManifest.xml` | `FOREGROUND_SERVICE_MEDIA_PLAYBACK` permission + the service |

Notification buttons call back into the page as `window.__tbNative('play'|'pause'|'next'|'prev'|'seek', seconds)`
(implemented in Tunebox `bg.js`). In a normal browser nothing changes.

## Use it from any web player
```js
AndroidMedia.setMeta(title, artist, coverUrl, durationSeconds);
AndroidMedia.setPlaying(true);            // song started
AndroidMedia.setPosition(duration, pos);  // optional, every few seconds
AndroidMedia.setPlaying(false);           // paused
window.__tbNative = (action, value) => { /* play, pause, next, prev, seek */ };
```

## Test checklist (not yet run on a device)
1. Build the APK, install, open Tunebox, play a song.
2. Press Home: the song should keep playing and a music notification should appear.
3. Lock the screen: still playing; lock-screen controls work.
4. Pause from the notification, then Play again.
5. Swipe the app away from recents: music and notification stop.
6. Android 13+: allow notifications when asked.
7. Tecno / Infinix / itel / Xiaomi phones: set the app to "No restrictions" / "Autostart" in battery settings,
   otherwise the phone may still kill it.

## Update 2: keep the song playing with the screen off ("still open")
- `KeepAliveWebView.java` (used in `activity_main.xml`): while a song session is active the WebView is never told it is hidden
  (window/view visibility and screen state), so the page and the player behave as if the app were still open.
- `KeepAliveWebView.installFrameScript()` (called from `MainActivity`): inside YouTube frames `document.hidden` stays false and
  `visibilitychange` is not delivered while a song plays (uses `AndroidMedia.isActive()`).
- `MediaPlaybackService`: no audio-focus requests any more (the WebView handles focus; the two used to fight and pause the song);
  holds a partial wake lock + Wi-Fi lock while playing so streaming continues with the screen off.
- Manifest: `WAKE_LOCK`, `ACCESS_WIFI_STATE`.
- Website: `appvisible.js` does the same for the Tunebox pages (only inside the app); `tbHidden()` gives the true state.
- Trade-off: while a song plays with the screen off the page keeps running, so battery use is a bit higher.

## Update 3: Chrome mode -> WebView hand-off when a song plays
Chrome mode (app address ends with `#chrome`) runs the site inside Chrome, where none of the app code (and so no background
music) exists. The website now moves the song into the app's own WebView as soon as it starts playing:
0. Only people in Audio mode (listening) are moved; Video mode (watching) stays in Chrome view. Tapping "Audio" while a video plays moves them then.
1. Put the app's package name in the app address once:  `https://yoursite/index.php?app=com.your.package#chrome`
   (the package name is shown in My Apps / the builder).
2. When YouTube reports "playing" in the Chrome screen, `appswitch.js` pauses it there and opens
   `<package>://play?url=<same page>#tbhand=<song + position>` (Chrome only allows this right after a tap, otherwise a small
   "Open in app view" bar appears).
3. `MainActivity` treats `<package>://play` like the Google sign-in hand-back but ignores Chrome mode, so the page opens in the
   WebView (only addresses on the app's own site are accepted). `handoff.js` picks up the song and continues at the same second.
4. If YouTube does not start in the WebView within 15 s, a bar offers "Open in Chrome view" (`AndroidMedia.openInChrome`), and
   the Chrome page stops auto-switching for 12 hours.
Build the APK again (Remake) for the app part; upload the website files for the page part.

## Update 4: fix - the WebView was still being hidden when the app was left
`KeepAliveWebView` let the "GONE" window-visibility report through (Android sends GONE, not INVISIBLE, when the app leaves the
screen). So Chromium still hid the page and YouTube paused itself (the Background check showed "left the page" and YouTube
state 2). While a song session is active every visibility report is now turned into VISIBLE.

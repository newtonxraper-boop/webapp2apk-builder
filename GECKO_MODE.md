# Gecko mode (site shown inside the app by Firefox's engine, GeckoView)

Why: YouTube refuses its player inside Android WebView. GeckoView is Firefox's engine, so YouTube does not treat it
as a WebView, and the page is a real view inside your app (unlike Chrome mode, which opens Chrome on top).

## It is ON by default for every APK
Every build now uses Gecko unless you opt out:
- `gecko_mode` blank or `true` -> Gecko (default).
- `gecko_mode=false` -> the normal built-in browser (keeps offline cache, app lock, push, bottom nav tabs, QR/NFC/share bridges).
- `chrome_mode=true` or an app address ending in `#chrome` -> Chrome mode instead of Gecko.
- an app address ending in `#gecko` -> forces Gecko.

## Notes
- Adds about 50-80 MB to the APK (only arm64-v8a and armeabi-v7a are included). Normal builds are unchanged.
- Gecko builds use compileSdk 35 and Java 17 (set automatically by scripts/generate_resources.py).
- GeckoView version is set in `GECKO_VERSION` in scripts/generate_resources.py (from maven.mozilla.org). Bump it to update Firefox's engine.
- If Gecko is not in the build or cannot start, the app falls back to Chrome mode (if on) or the normal built-in browser.
- Sign-in cookies are kept inside the app, so signing in to Google once should stick.
- Like Chrome mode, the app's native bridges (offline cache, app lock, share/print/QR/NFC, push, widgets) do not run inside the Gecko screen.
- Not compiled/tested here (no network in my sandbox): check the first GitHub Actions run.

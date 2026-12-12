# Instant pages (whole site saved on the phone)

Every generated Android app now saves the site's pages on the phone, so each tap opens instantly like a native app.
Only the *changing data* (what the page's own JavaScript fetches) goes over the internet.

| File | What it does |
|---|---|
| `PageSync.java` (new) | Crawls the site from the home page (+ every page already visited), saves each page's HTML and its CSS/JS/images/fonts |
| `MainActivity.java` | Opens saved pages/files first (no network wait), refreshes them quietly in the background; starts an automatic sync on first launch and about every 12 h on Wi-Fi |
| `AssetCache.java` | Files are re-checked every 30 min; `setForceRefresh` re-checks everything |
| `SettingsActivity.java` + `activity_settings.xml` | **Instant pages** switch, saved-pages status, **Update pages** button (progress shown live) |

## How it behaves
- Tap a page: saved copy shows at once, the saved copy is refreshed in the background (next tap = newest version).
- **Settings > Update pages**: re-downloads every page and file that changed on the server.
- Never saved: login/logout/signin/signup/checkout/payment/cart pages, other websites, anything that isn't HTML.
- Limits: 400 pages, 5 links deep, 80 MB of files on Wi-Fi (15 MB on mobile data).
- Turn **Instant pages** off in Settings to go back to "always ask the server first".

## Tips for the website
- Keep pages as shells; load live data with `fetch()` after the page opens (that is never cached by the app).
- Don't put one-time tokens (CSRF, user-specific numbers) in the page HTML, because the page HTML is reused. Load those with `fetch()` too.
- Not compiled or run on a device yet: build the APK, open the app online once, wait for "pages saved" in Settings, then tap around (also in airplane mode).

## Page code is kept, only data updates (works for any website)
- A page's code is saved the first time it is opened (the sync also saves every page found by following links). Nothing is
  site-specific in the app.
- A tap shows the saved code at once; the page's own JS then fetches the current data. A site can do this itself with
  `fetch()`, or use the optional shell pattern (a small server-side file that returns an empty shell and keeps the last
  real page in `AndroidStorage` under `pages/`, then patches only changed data into the page on screen).
- The dim and spinner while a page opens were removed from `MainActivity.onPageStarted`.

## Keeping a page's code even if you leave after 2 seconds (`PageKeeper.java`)
When any page starts opening, `PageKeeper` downloads the real page on its own background thread and writes the whole HTML
to `appdata/pages/<path>.html` (temp file + rename, so it is never half-written). Its CSS/JS/images/fonts go to the asset
cache. Leaving the page does not stop it. The page's JS can read the code back with
`AndroidStorage.readText('pages/_path_php.html')`. Skipped: other sites, login/logout pages, addresses with `?query`,
redirects (e.g. to a login page), and pages saved in the last 20 seconds.

## `files.php`: write all the site's pages the moment the app opens
Put a `files.php` on the site that returns a JSON array of page file names (see the election system's `files.php`, which
builds it automatically from a marker in each page). On every app start `PageKeeper.keepAll` reads it and writes each listed
page, in full, into `appdata/pages/` on a background thread. A site without `files.php` is simply skipped.

## Settings button: "Fetch pages now" (manual page fetcher)
The Settings button now runs `PageKeeper.fetchAllNow`: it downloads every page listed in the site's `files.php` right away
(no waiting, no throttle), shows "Fetching pages... n of total", writes each page into `appdata/pages/`, then runs the normal
`PageSync` crawl to save stylesheets, scripts, images and any other linked pages.

## One saved file = shell + the page's complete code (fixes "no saved copy yet" offline)
With `page_shell.php` on the server, a plain GET returns the loader shell with the REAL page embedded in it
(`<script type="text/plain" id="kn-embedded">base64</script>`). So whatever the app saves for that address (its own page cache,
the PageSync crawl, or `PageKeeper`) already holds the page's full code. `PageKeeper` also writes
`appdata/pages/<name>.snap.html` (the whole file) and `<name>.html` (the decoded page); when the phone is offline,
`MainActivity` serves the newest of the app cache or the snapshot, so a page opens offline even if the app never cached it.

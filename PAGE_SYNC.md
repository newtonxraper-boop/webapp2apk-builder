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

## A page opened even once is kept (no second visit needed)
The moment a page's response arrives - when you open it (`MainActivity.fetchAndCache`) or when the crawler downloads it
(`PageSync.fetchPage`) - `PageKeeper.saveFromResponse` writes it into the app folder (`pages/<name>.snap.html` + `<name>.html`)
from that same response, with no extra download and no need for the page to stay open. Offline, `MainActivity` serves it from there.

## App feel (v14)
- Swipe in from the left edge = back; pages slide/fade in (forward from the right, back from the left); double-back to exit.
- Sign-in pages, pages with a password box, sensitive URLs and redirected responses are never kept in the app folder.
- Settings > Clear offline cache also clears the pages kept in the app folder.

## Sign-in safety (v15)
The app's saved-credentials auto sign-in now tries ONCE. If the sign-in page asks for the saved details again within 45 s
(the attempt failed), the saved details are forgotten and the person types them. This stops a stale password being re-sent
over and over, which trips a site's lock-out (e.g. an exponential lock-out that disables the sign-in boxes).

## Taps answered from memory (v16)
`HotPages` keeps the pages you use in RAM (24 MB budget, least-recently-used dropped). They are loaded when the app starts and
refreshed whenever a page is downloaded, so a tap is answered with no disk read, no gunzip and no network wait; the page's own
updater then patches in the current data. Logging out and "Clear offline cache" empty it.
With `page_shell.php` the server no longer wraps the page in a loader: the page is sent as is with a small updater script
appended, so the phone parses it ONCE (before, it parsed a loader and then re-wrote the whole page).

## Saved logins (v17)
`CredentialVault` now keeps one encrypted sign-in per login page (key = host/path). When a login page shows a password box the
app fills that page's own saved details and signs in while the page is hidden (shown again after 5 s or if the attempt fails).
A failed attempt forgets that page's details so they are not re-sent (avoids lock-outs). Settings > Saved logins lists them
(passwords are never shown) and lets you edit the username, set a new password, or delete one. Logging out forgets only the
sign-in that was in use. Older single saved logins are not carried over: sign in once per login page.

## Self-update that reopens the new version (v18)
- Update found and downloaded (Settings > Automatic updates on): the app installs it straight away and shows "Installing the
  update - the app will restart by itself". It waits instead (banner + idle installer as before) while the person is on a vote /
  payment / sign-in page or typing in a box.
- Android stops the old app during the install; `UpdateRelaunch` (armed just before the install, only when the app was in use)
  opens the new version on `MY_PACKAGE_REPLACED`: directly if "Display over other apps" is allowed (Settings > Reopen app after
  updates), otherwise with a high-priority "updated - tap to open" full-screen notification.
- The very first update, and phones that do not treat this app as the installer, still show Android's own Install confirmation.

## Saved data status screen (v19)
Settings > "Saved data status" (`StatusActivity`) shows, refreshing by itself: internet state; pages kept (full code in the app
folder / app page cache / in memory), last update; forms waiting to send (app queue, page outbox, ballots) and failed items with
the last send problem; storage used; app version, automatic-update state and any update downloaded. Buttons: Fetch pages now,
Send waiting items now, Retry failed items, Clear failed items.

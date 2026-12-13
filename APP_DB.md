# Page code stored in the app + a link to the site's db.php (v20)

| File | What it does |
|---|---|
| `AppDbSync.java` (new) | Asks the site's `app_db.php?action=pages` for every page + a code version; downloads only pages whose version changed (or are missing) into `appdata/pages/`; removes pages the site dropped. Also downloads the database datasets the signed-in person may read into `appdata/data/<set>.json`. |
| `DbBridge.java` (new) | `window.AndroidDB`: `queueWrite`, `syncNow`, `cached`, `status` |
| `PageKeeper.java` | App start and Settings > Fetch pages now use `AppDbSync` when the site has `app_db.php` (else the old `files.php` way) |
| `MainActivity.java` | Registers `AndroidDB`, remembers the home address for background work, clears stored data on logout |
| `PeriodicRefreshWorker` / `OfflineQueueWorker` | Refresh stored data every ~30 min online and after queued writes are sent |
| `OfflineQueueSync.java` | Replays the `X-App-DB` and `X-KN-Id` headers |

Server side (election system): `app_db.php`, `app_db_registry.php`, `kn_db.js` (see its README_APP_DB.md).
Data is wiped on logout, "Clear offline cache", or when a different person signs in. Not compiled on a device: build, open once online, sign in, then check Settings > Saved data status and try airplane mode.

## Desktop apps (.exe / .dmg) - same page keeping
`electron-template/src/lib/app-db.js` is the desktop twin of `AppDbSync` + `DbBridge`:
- version-aware page keeping through the normal PageCache (only changed pages re-downloaded, dropped pages removed);
- stored datasets in `<userData>/appdb/data/<set>.json`, wiped on logout / "Clear cache" / a different person signing in;
- `window.AndroidDB` (queueWrite, cached, status, syncNow) in `guest-preload.js`, so `kn_db.js` runs unchanged;
- offline writes ride the existing OfflineQueue (headers `X-App-DB`, `X-KN-Id` now replayed);
- runs ~4 s after start, when the connection returns, and every 30 min (skipped on Data saver). Desktop only runs while the app is open (no background service).
Tests: `npm test` (129 pass, incl. new `test/app-db.test.js`).

## Saved pages only (v22)
- A page that is saved on the phone ALWAYS opens from the saved copy (memory, then saved snapshot/cache) - online or offline. No network wait, no re-download while opening or viewing.
- A page that is not saved yet is downloaded and saved first, then shown from that saved copy (pages with `?query` addresses, login/payment-type pages are not saved and load normally).
- Updates happen when the person LEAVES a page (opens another page, or leaves the app): `AppDbSync.checkPage` asks `app_db.php?action=pages` for that page's code version and re-downloads it only if it changed. The page on screen is never touched; the next open is already the newest saved version. Sites without `app_db.php` fall back to the older `PageKeeper.keep` refresh.
- Saved pages get data only by filling themselves (`kn_db.js` -> `app_db.php`, stored datasets), with no page change. Forms/buttons marked `data-kn-do` write in the background and update the list in place. A plain `<form action=... method=post>` that the site's own PHP answers with a new page still navigates - convert such forms to `data-kn-do`.

## Desktop apps: saved pages only + update on leave (v23)
Same rules as the APK, in `electron-template`:
- `main.js` `savedOnlyIntercept` (session `webRequest.onBeforeRequest`): a plain page of the app's own site (no `?query`, no file download, not login/payment) is never loaded from the network. If saved, its saved copy is shown; if not saved, it is downloaded and saved first, then shown. If it cannot be saved (too large, redirected) it loads normally.
- Leaving a page (opening another, or the window losing focus) runs `AppDb.checkPage`: compares the page's code version from `app_db.php?action=pages` with the stored one and re-downloads only if changed. The page on screen is never touched. Sites without `app_db.php` fall back to a plain re-download.
- Refresh button = update the saved copy now, then show it.
- `PageCache` no longer stores a page that redirected to a different path (a protected page sending a signed-out person to login can't be "saved" as that page).
- Tests: 133 pass (`npm test`), incl. `test/saved-only.test.js`. The window/navigation behaviour needs a real `.exe`/`.dmg` run to confirm (it uses Electron's request hook, which the tests mock).

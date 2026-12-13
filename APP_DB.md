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

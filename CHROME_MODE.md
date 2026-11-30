# Chrome mode (site shown full screen inside the app, rendered by real Chrome)

Why: YouTube refuses its player inside Android WebView ("Sign in to confirm you're not a bot").
Chrome mode shows the site through Chrome itself (a Trusted Web Activity), so YouTube treats it as Chrome.

## Turn it on
- End the app address with `#chrome` (e.g. `https://yoursite.com/tunebox/#chrome`), or build with `chrome_mode=true`.

## Remove the Chrome address bar (optional, 2 minutes)
Without this step the app works, but Chrome shows a small address bar at the top. To make it fully full screen the site
must prove it belongs to the app. Put this file at the ROOT of your domain:

`https://yoursite.com/.well-known/assetlinks.json`

```json
[{
  "relation": ["delegate_permission/common.handle_all_urls"],
  "target": {
    "namespace": "android_app",
    "package_name": "YOUR.PACKAGE.NAME",
    "sha256_cert_fingerprints": ["YOUR:APK:SHA-256:FINGERPRINT"]
  }
}]
```

- `package_name`: the app's package name from the builder.
- fingerprint: after each build, the GitHub Actions run summary shows "Certificate SHA-256". Copy that value.
- It must be served as plain JSON over https with no redirect.

## What does not work in Chrome mode
Anything done by the app itself: offline cache, app lock, native share/print/QR/NFC bridges, push, widgets.

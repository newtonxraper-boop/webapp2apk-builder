"""
Fills in the {{PLACEHOLDER}} tokens scattered across android-template/
(strings.xml, app_config.json, colors.xml, themes.xml, build.gradle, etc.)
using environment variables set by the GitHub Actions workflow - which in
turn come directly from trigger.php's workflow_dispatch payload.

Also handles the parts that aren't simple text substitution:
  - downloading the user's uploaded icon and generating all launcher
    mipmap densities (square + round)
  - decoding nav_items_b64 into assets/nav_items.json
"""

import base64
import io
import json
import os
import re
import shutil
import time
import urllib.request
from urllib.parse import urlparse

TEMPLATE_ROOT = "android-template"

# Only touch text-based files; skip binary assets (png, keystore, etc.)
# GeckoView (Firefox engine) release used by gecko_mode builds - published on maven.mozilla.org.
GECKO_VERSION = "143.0.20251003115653"
TEXT_EXTENSIONS = {".xml", ".gradle", ".json", ".java", ".properties", ".pro", ".txt", ".md", ".html"}

MIPMAP_SIZES = {
    "mipmap-mdpi": 48,
    "mipmap-hdpi": 72,
    "mipmap-xhdpi": 96,
    "mipmap-xxhdpi": 144,
    "mipmap-xxxhdpi": 192,
}

# Adaptive icon foreground canvases are conventionally a 108dp square per
# density, of which only the inner ~66% ("safe zone") is guaranteed visible
# once a launcher masks it into a circle/squircle/rounded-square - anything
# outside that gets clipped. That's what was making the icon look like a
# plain "big box": there was no adaptive-icon foreground/background at all,
# so modern launchers fell back to showing the flat square legacy icon
# un-masked instead of shaping it like every other app.
ADAPTIVE_FOREGROUND_SIZES = {
    "mipmap-mdpi": 108,
    "mipmap-hdpi": 162,
    "mipmap-xhdpi": 216,
    "mipmap-xxhdpi": 324,
    "mipmap-xxxhdpi": 432,
}

# Android explicitly requires notification/status-bar icons to be a flat white
# silhouette on transparent background - a full-color launcher icon there
# renders as a blurry/wrong-looking blob on many phones (or triggers a lint
# warning of its own). These are much smaller than launcher icons.
NOTIFICATION_ICON_SIZES = {
    "drawable-mdpi": 24,
    "drawable-hdpi": 36,
    "drawable-xhdpi": 48,
    "drawable-xxhdpi": 72,
    "drawable-xxxhdpi": 96,
}


def sanitize_segment(text: str) -> str:
    """Make a single package-name segment a valid Java identifier."""
    seg = re.sub(r"[^a-zA-Z0-9_]", "", text).lower()
    if not seg or not (seg[0].isalpha() or seg[0] == "_"):
        seg = "a" + seg
    return seg


def derive_package_name(app_name: str) -> str:
    return f"com.webapp2apk.{sanitize_segment(app_name)}"


def validate_package_name(package_name: str) -> str:
    segments = [sanitize_segment(seg) for seg in package_name.split(".") if seg]
    if len(segments) < 2:
        segments = ["com", "webapp2apk"] + segments
    return ".".join(segments)


def sanitize_hex_color(value: str, default: str = "#3DDC84") -> str:
    value = (value or "").strip()
    if re.match(r"^#[0-9A-Fa-f]{6}$", value):
        return value.upper()
    return default


def darken_hex_color(hex_color: str, factor: float = 0.7) -> str:
    hex_color = hex_color.lstrip("#")
    try:
        r = int(hex_color[0:2], 16)
        g = int(hex_color[2:4], 16)
        b = int(hex_color[4:6], 16)
    except (ValueError, IndexError):
        return "#2BB673"
    r = max(0, min(255, int(r * factor)))
    g = max(0, min(255, int(g * factor)))
    b = max(0, min(255, int(b * factor)))
    return f"#{r:02X}{g:02X}{b:02X}"


def bool_literal(env_name: str, default: bool) -> str:
    """Read an env var meant to become a raw (unquoted) JSON boolean literal."""
    val = os.environ.get(env_name, "").strip().lower()
    if val in ("true", "1"):
        return "true"
    if val in ("false", "0"):
        return "false"
    return "true" if default else "false"


def write_nav_items(nav_items_b64: str) -> int:
    """Decode trigger.php's base64-encoded nav_items JSON and write it into
    assets/nav_items.json. Returns the number of tabs written."""
    path = os.path.join(TEMPLATE_ROOT, "app", "src", "main", "assets", "nav_items.json")
    items = []
    if nav_items_b64:
        try:
            decoded = base64.b64decode(nav_items_b64).decode("utf-8")
            parsed = json.loads(decoded)
            if isinstance(parsed, list):
                items = parsed[:5]
        except Exception as e:
            print(f"WARNING: could not decode NAV_ITEMS_B64, defaulting to no tabs: {e}")

    with open(path, "w", encoding="utf-8") as f:
        json.dump(items, f)

    print(f"nav_items.json written with {len(items)} tab(s).")
    return len(items)


def process_icon(icon_url: str) -> bool:
    """Download the uploaded icon and generate square + round launcher icons
    at every mipmap density. Returns True if a custom icon was applied."""
    if not icon_url:
        print("No icon_url provided - keeping default launcher icon.")
        return False

    try:
        req = urllib.request.Request(icon_url, headers={"User-Agent": "webapp2apk-builder"})
        with urllib.request.urlopen(req, timeout=20) as resp:
            raw = resp.read()
    except Exception as e:
        print(f"WARNING: could not download icon from {icon_url}: {e}")
        return False

    try:
        from PIL import Image, ImageDraw
    except ImportError:
        print("WARNING: Pillow is not installed - skipping icon processing. "
              "Add a 'pip install Pillow' step before this one in the workflow.")
        return False

    try:
        src = Image.open(io.BytesIO(raw)).convert("RGBA")
    except Exception as e:
        print(f"WARNING: downloaded icon is not a valid image: {e}")
        return False

    # Crop to square (centered) before resizing, in case the upload wasn't square.
    w, h = src.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    src = src.crop((left, top, left + side, top + side))

    for folder, size in MIPMAP_SIZES.items():
        dest_dir = os.path.join(TEMPLATE_ROOT, "app", "src", "main", "res", folder)
        os.makedirs(dest_dir, exist_ok=True)

        resized = src.resize((size, size), Image.LANCZOS)
        resized.save(os.path.join(dest_dir, "ic_launcher.png"), optimize=True)

        # Circular-masked variant for ic_launcher_round (legacy/pre-API26 devices)
        mask = Image.new("L", (size, size), 0)
        ImageDraw.Draw(mask).ellipse((0, 0, size, size), fill=255)
        round_icon = Image.new("RGBA", (size, size))
        round_icon.paste(resized, (0, 0), mask=mask)
        round_icon.save(os.path.join(dest_dir, "ic_launcher_round.png"), optimize=True)

    for folder, canvas_size in ADAPTIVE_FOREGROUND_SIZES.items():
        dest_dir = os.path.join(TEMPLATE_ROOT, "app", "src", "main", "res", folder)
        os.makedirs(dest_dir, exist_ok=True)

        icon_size = int(canvas_size * 0.66)
        fg_resized = src.resize((icon_size, icon_size), Image.LANCZOS)
        canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
        offset = (canvas_size - icon_size) // 2
        canvas.paste(fg_resized, (offset, offset), fg_resized)
        canvas.save(os.path.join(dest_dir, "ic_launcher_foreground.png"), optimize=True)

    for folder, size in NOTIFICATION_ICON_SIZES.items():
        dest_dir = os.path.join(TEMPLATE_ROOT, "app", "src", "main", "res", folder)
        os.makedirs(dest_dir, exist_ok=True)

        resized = src.resize((size, size), Image.LANCZOS)
        alpha = resized.split()[-1]
        white_layer = Image.new("RGBA", (size, size), (255, 255, 255, 255))
        silhouette = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        silhouette.paste(white_layer, (0, 0), mask=alpha)
        silhouette.save(os.path.join(dest_dir, "ic_stat_notify.png"), optimize=True)

    print("Custom app icon applied (legacy + adaptive foreground + notification silhouette, all densities).")
    return True


def main():
    app_name = os.environ.get("APP_NAME", "WebApp").strip() or "WebApp"
    app_url = os.environ.get("APP_URL", "https://example.com").strip() or "https://example.com"
    request_id = os.environ.get("REQUEST_ID", "").strip()
    icon_url = os.environ.get("ICON_URL", "").strip()

    raw_package = os.environ.get("PACKAGE_NAME", "").strip()
    package_name = validate_package_name(raw_package) if raw_package else derive_package_name(app_name)

    # Deep links (App Links / Custom Tabs origin matching) need a bare host,
    # not the full URL - manifest <data android:host="..."> can't take a
    # scheme or path. Falls back to "example.com" so a malformed APP_URL
    # never breaks the manifest merge; that placeholder host just never
    # matches anything real, so deep linking silently does nothing instead
    # of failing the build.
    app_host = urlparse(app_url).hostname or "example.com"

    primary_color = sanitize_hex_color(os.environ.get("PRIMARY_COLOR", ""), default="#3DDC84")
    accent_color = sanitize_hex_color(os.environ.get("ACCENT_COLOR", ""), default="#3DDC84")
    primary_dark_color = darken_hex_color(primary_color)

    splash_enabled = bool_literal("SPLASH_ENABLED", True)
    push_enabled = bool_literal("PUSH_ENABLED", False)
    filecamera_enabled = bool_literal("FILECAMERA_ENABLED", True)
    kiosk_enabled = bool_literal("KIOSK_ENABLED", False)
    chrome_mode = bool_literal("CHROME_MODE", False)
    # Gecko (Firefox engine, so YouTube plays) has two levels:
    #   video-only (DEFAULT, gecko_mode blank or "video"): the app stays the normal built-in browser with all its
    #     native features, and only when a YouTube video is tapped does a Gecko screen open to play it.
    #   full ("true", or an app address ending in #gecko): the whole site runs inside Gecko.
    #   off ("false"), or Chrome mode asked for (chrome_mode=true / #chrome): no Gecko.
    _frag = urlparse(app_url).fragment.lower()
    _gecko_raw = os.environ.get("GECKO_MODE", "").strip().lower()
    gecko_full = "false"
    gecko_video = "false"
    if _frag == "gecko" or _gecko_raw in ("true", "1", "full"):
        gecko_full = "true"
    elif _gecko_raw in ("false", "0", "off"):
        pass
    elif not (chrome_mode == "true" or _frag == "chrome"):
        gecko_video = "true"
    # "include" = the GeckoView engine is packed into the APK (adds ~50-80 MB)
    gecko_mode = "true" if (gecko_full == "true" or gecko_video == "true") else "false"
    # "Stay active in background" default for this build (the person can still
    # switch it off in the app's Settings screen).
    background_enabled = bool_literal("BACKGROUND_ENABLED", True)
    # Same build-site endpoint the desktop app uses for update checks
    # (called with platform=android). Blank = fall back to <site>/version.json.
    update_check_url = os.environ.get("UPDATE_CHECK_URL", "").strip().replace('"', "")
    if not update_check_url.lower().startswith(("http://", "https://")):
        update_check_url = ""

    # A Unix timestamp is always higher than the previous build's, which is
    # exactly what versionCode needs to be for Android's own update-comparison
    # rules, and for the app's own in-app "a newer version exists" check.
    version_code = str(int(time.time()))
    # User-visible version (1.0.N). The website numbers each rebuild of the same
    # app, so it carries on from the app made before. Blank/invalid -> "1.0".
    version_name = os.environ.get("APP_VERSION", "").strip()
    if not re.fullmatch(r"\d{1,4}(\.\d{1,4}){1,3}", version_name):
        version_name = "1.0"

    # Firebase config is optional. If not supplied, we deliberately LEAVE the
    # {{FIREBASE_*}} placeholders in strings.xml untouched - App.java checks
    # `apiKey.startsWith("{{")` and silently skips Firebase init in that case.
    firebase_env = {
        "{{FIREBASE_API_KEY}}": os.environ.get("FIREBASE_API_KEY", "").strip(),
        "{{FIREBASE_APP_ID}}": os.environ.get("FIREBASE_APP_ID", "").strip(),
        "{{FIREBASE_PROJECT_ID}}": os.environ.get("FIREBASE_PROJECT_ID", "").strip(),
        "{{FIREBASE_SENDER_ID}}": os.environ.get("FIREBASE_SENDER_ID", "").strip(),
    }

    replacements = {
        "{{APP_NAME}}": app_name,
        "{{APP_URL}}": app_url,
        "{{APP_HOST}}": app_host,
        "{{PACKAGE_NAME}}": package_name,
        "{{REQUEST_ID}}": request_id,
        "{{PRIMARY_COLOR}}": primary_color,
        "{{PRIMARY_DARK_COLOR}}": primary_dark_color,
        "{{ACCENT_COLOR}}": accent_color,
        "{{SPLASH_ENABLED}}": splash_enabled,
        "{{PUSH_ENABLED}}": push_enabled,
        "{{FILECAMERA_ENABLED}}": filecamera_enabled,
        "{{KIOSK_ENABLED}}": kiosk_enabled,
        "{{CHROME_MODE}}": chrome_mode,
        "{{GECKO_MODE}}": gecko_full,
        "{{GECKO_VIDEO}}": gecko_video,
        # Gecko mode adds ~50-80 MB to the APK, so everything it needs is only filled in when asked for.
        "{{COMPILE_SDK}}": "35" if gecko_mode == "true" else "34",
        # GeckoView pulls androidx.core 1.16, which needs Android Gradle plugin 8.6+ (Gradle 8.7 is enough for 8.6.1).
        "{{AGP_VERSION}}": "8.6.1" if gecko_mode == "true" else "8.4.0",
        "{{JAVA_VERSION}}": "VERSION_17" if gecko_mode == "true" else "VERSION_1_8",
        "{{GECKO_REPO}}": (
            "maven { url 'https://maven.mozilla.org/maven2/' }" if gecko_mode == "true" else ""),
        "{{GECKO_DEPENDENCY}}": (
            "implementation 'org.mozilla.geckoview:geckoview-omni:" + GECKO_VERSION + "'"
            if gecko_mode == "true" else ""),
        "{{GECKO_ABI}}": (
            "ndk { abiFilters 'arm64-v8a', 'armeabi-v7a' }" if gecko_mode == "true" else ""),
        "{{GECKO_ACTIVITY}}": (
            '<activity android:name="com.webapp2apk.generated.GeckoHostActivity" '
            'android:exported="false" '
            'android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|screenLayout|uiMode" '
            'android:theme="@style/Theme.WebApp2Apk" />' if gecko_mode == "true" else ""),
        "{{BACKGROUND_ENABLED}}": background_enabled,
        "{{UPDATE_CHECK_URL}}": update_check_url,
        "{{VERSION_CODE}}": version_code,
        "{{VERSION_NAME}}": version_name,
        # Both optional and empty by default - most target web apps won't
        # have a crash_report.php endpoint or a dedicated privacy policy
        # page, so leaving these blank must be a safe, silent no-op on the
        # app side rather than something that needs explicit disabling.
        "{{CRASH_REPORT_URL}}": os.environ.get("CRASH_REPORT_URL", "").strip().replace('"', ""),
        "{{PRIVACY_POLICY_URL}}": os.environ.get("PRIVACY_POLICY_URL", "").strip().replace('"', ""),
    }
    for placeholder, value in firebase_env.items():
        if value:
            replacements[placeholder] = value
        # else: intentionally leave placeholder in place

    if gecko_mode == "true":
        src = os.path.join(TEMPLATE_ROOT, "optional", "GeckoHostActivity.java.txt")
        dst = os.path.join(TEMPLATE_ROOT, "app", "src", "main", "java", "com", "webapp2apk",
                           "generated", "GeckoHostActivity.java")
        shutil.copyfile(src, dst)
        print("Gecko mode ON: GeckoHostActivity.java added")

    updated_files = []
    for dirpath, _dirnames, filenames in os.walk(TEMPLATE_ROOT):
        for filename in filenames:
            if os.path.splitext(filename)[1] not in TEXT_EXTENSIONS:
                continue
            path = os.path.join(dirpath, filename)
            try:
                with open(path, "r", encoding="utf-8") as f:
                    content = f.read()
            except UnicodeDecodeError:
                continue

            if "{{" not in content:
                continue

            original = content
            for placeholder, value in replacements.items():
                content = content.replace(placeholder, value)

            if content != original:
                with open(path, "w", encoding="utf-8") as f:
                    f.write(content)
                updated_files.append(path)

    nav_tab_count = write_nav_items(os.environ.get("NAV_ITEMS_B64", "").strip())
    icon_applied = process_icon(icon_url)

    print("Resources generated successfully under android-template/")
    print(f"App name: {app_name}")
    print(f"App URL: {app_url}")
    print(f"Package name (applicationId): {package_name}")
    print(f"Version: {version_name} (versionCode {version_code})")
    print(f"Primary color: {primary_color}  Primary dark: {primary_dark_color}  Accent: {accent_color}")
    print(f"splash_enabled={splash_enabled} push_enabled={push_enabled} filecamera_enabled={filecamera_enabled} kiosk_enabled={kiosk_enabled} chrome_mode={chrome_mode} gecko_full={gecko_full} gecko_video={gecko_video}")
    print(f"Nav tabs: {nav_tab_count}")
    print(f"Custom icon applied: {icon_applied}")
    print(f"Text files updated: {len(updated_files)}")
    for f in updated_files:
        print(f"  - {f}")


if __name__ == "__main__":
    main()

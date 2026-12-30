#!/usr/bin/env bash
#
# RegPulse update publishing (GitHub Releases + Firebase Hosting)
#
# APK downloads are distributed through the public GitHub repository
# https://github.com/himanshuparate8-wq/regpulse-releases
# Firebase Hosting on the Spark plan cannot host APK files; keep only version.json
# under /app/ and preserve the existing verification pages.
#
# For each future release:
#   1. Build the signed release APK using the existing release keystore.
#   2. On GitHub, create a release with tag vX.Y.Z (for example v3.3.0) and attach
#      the signed APK as RegPulse-X.Y.Z.apk. Publish only the APK: no source code,
#      keystore, or google-services.json. If release assets cannot be uploaded,
#      the APK can be committed to releases/ in that repository and served raw.
#   3. Copy the uploaded asset's download URL, normally:
#      https://github.com/himanshuparate8-wq/regpulse-releases/releases/download/vX.Y.Z/RegPulse-X.Y.Z.apk
#   4. Download it anonymously and confirm HTTP 200 (following redirects) and that
#      its size matches the local APK:
#      curl -sSL -o /tmp/RegPulse-check.apk -w '%{http_code} %{size_download}\n' "<apkUrl>"
#   5. Run this script with the verified URL as the 5th argument:
#      /workspace/fda-news-app/scripts/publish_release.sh \
#        VERSION_CODE VERSION_NAME "Release notes" MIN_SUPPORTED_VERSION_CODE APK_URL
#
#      Example:
#      /workspace/fda-news-app/scripts/publish_release.sh 11 3.3.0 "Release notes" 9 \
#        https://github.com/himanshuparate8-wq/regpulse-releases/releases/download/v3.3.0/RegPulse-3.3.0.apk
#   6. Confirm https://regpulse-app.web.app/app/version.json shows the new version
#      and apkUrl.
#
set -euo pipefail

APP_DIR="/workspace/fda-news-app"
FB_DIR="/workspace/regpulse-firebase"
HOSTING_APP_DIR="$FB_DIR/public/app"

VERSION_CODE="${1:-$(grep -oE 'versionCode [0-9]+' "$APP_DIR/app/build.gradle" | awk '{print $2}')}"
VERSION_NAME="${2:-$(grep -oE "versionName '[^']+'" "$APP_DIR/app/build.gradle" | sed "s/versionName '//;s/'//")}"
NOTES="${3:-Market requirement library, 15-min critical safety alerts, admin sign-up alerts & usage insights, offline saved articles, in-app update check, and restructured More & Preferences.}"
MIN_SUPPORTED="${4:-9}"
APK_URL_OVERRIDE="${5:-}"
APK_SRC="${6:-$APP_DIR/RegPulse-${VERSION_NAME%.0}-release.apk}"

mkdir -p "$HOSTING_APP_DIR"
APK_FILENAME="RegPulse-${VERSION_NAME}-release.apk"
if [ -n "$APK_URL_OVERRIDE" ]; then
  APK_URL="$APK_URL_OVERRIDE"
  rm -f "$HOSTING_APP_DIR"/*.apk
else
  APK_URL="https://regpulse-app.web.app/app/$APK_FILENAME"
  if [ ! -f "$APK_SRC" ]; then APK_SRC="$APP_DIR/app/build/outputs/apk/release/app-release.apk"; fi
  if [ -f "$APK_SRC" ]; then cp "$APK_SRC" "$HOSTING_APP_DIR/$APK_FILENAME"; fi
fi

python3 - "$HOSTING_APP_DIR/version.json" "$VERSION_CODE" "$VERSION_NAME" "$APK_URL" "$NOTES" "$MIN_SUPPORTED" << 'PY'
import json, sys
out, vc, vn, url, notes, ms = sys.argv[1:]
with open(out, "w") as f:
    json.dump({
        "versionCode": int(vc),
        "versionName": vn,
        "apkUrl": url,
        "notes": notes,
        "minSupported": int(ms),
    }, f, indent=2)
    f.write(chr(10))
PY

echo "Deploying Firebase Hosting from $FB_DIR..."
cd "$FB_DIR"
if ! npx -y firebase-tools@latest deploy --only hosting --project regpulse-app --non-interactive; then
  echo "Note: Firebase Hosting Spark plan blocks .apk executables. Removing .apk from public/app and deploying version.json only..." >&2
  rm -f "$HOSTING_APP_DIR"/*.apk
  npx -y firebase-tools@latest deploy --only hosting --project regpulse-app --non-interactive
fi

echo "Verifying version.json..."
curl -sSI "https://regpulse-app.web.app/app/version.json" | head -1

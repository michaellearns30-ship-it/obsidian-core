#!/usr/bin/env bash
set -euo pipefail

AAPT="$ANDROID_HOME/build-tools/36.0.0/aapt2"
APKSIGNER="$ANDROID_HOME/build-tools/36.0.0/apksigner"
APK="app/build/outputs/apk/release/app-release.apk"
EXPECTED_SHA="361125561b56b8a0dfe9601135ad8fbf54e3aa24fbb40a48416b455fd2d413df"

fail() {
  echo "ERROR: $1"
  exit 1
}

echo "== APK permissions =="
"$AAPT" dump permissions "$APK" | tee permissions.txt
echo "== APK badging =="
BADGING=$("$AAPT" dump badging "$APK")
echo "$BADGING" | grep -E "package:|launchable-activity|sdkVersion|targetSdkVersion" | tee -a permissions.txt

echo "$BADGING" | grep -q "package: name='com.michaellearns.obsidiancore'" || fail "wrong package name in APK"
echo "$BADGING" | grep -q "targetSdkVersion:'36'" || fail "targetSdk is not 36"
if echo "$BADGING" | grep -q "application-debuggable"; then
  fail "release APK is debuggable"
fi

for P in INTERNET SYSTEM_ALERT_WINDOW FOREGROUND_SERVICE FOREGROUND_SERVICE_DATA_SYNC POST_NOTIFICATIONS RECEIVE_BOOT_COMPLETED; do
  grep -q "android.permission.$P" permissions.txt || fail "$P permission missing from APK"
done
COUNT=$(grep -c "android.permission" permissions.txt || true)
if [ "$COUNT" -ne 6 ]; then
  fail "expected 6 permissions, found $COUNT"
fi

MANIFEST=$("$AAPT" dump xmltree "$APK" --file AndroidManifest.xml)
echo "$MANIFEST" | grep -q "android.intent.category.HOME" || fail "HOME category missing from manifest"
echo "$MANIFEST" | grep -q "BuffyHandsService" || fail "BuffyHandsService missing from manifest"
echo "$MANIFEST" | grep -q "android.permission.BIND_ACCESSIBILITY_SERVICE" || fail "BIND_ACCESSIBILITY_SERVICE missing from BuffyHandsService"

echo "== APK signature =="
CERTS=$("$APKSIGNER" verify --verbose --print-certs "$APK" 2>&1)
echo "$CERTS" | tee signature.txt
echo "$CERTS" | grep -q "Verified using v2 scheme (APK Signature Scheme v2): true" || fail "v2 signature missing"
echo "$CERTS" | grep -q "Verified using v3 scheme (APK Signature Scheme v3): true" || fail "v3 signature missing"
if echo "$CERTS" | grep -q "CN=Android Debug"; then
  fail "APK is signed with the Android Debug cert"
fi
CERT_SHA=$(echo "$CERTS" | grep -i "certificate SHA-256 digest:" | head -1 | sed 's/.*digest: //' | tr -d '[:space:]' | tr 'A-F' 'a-f')
if [ "$CERT_SHA" != "$EXPECTED_SHA" ]; then
  fail "unexpected signing certificate SHA-256: $CERT_SHA"
fi

VERSION=$(grep -oE 'versionName = "[^"]+"' app/build.gradle.kts | head -1 | cut -d'"' -f2)
echo "VERSION=$VERSION" >> "$GITHUB_ENV"
echo "version=$VERSION" >> "$GITHUB_OUTPUT"
mkdir -p out
cp "$APK" "out/obsidian-core-v${VERSION}-release.apk"
cd out
sha256sum "obsidian-core-v${VERSION}-release.apk" > "obsidian-core-v${VERSION}-release.apk.sha256"
cat "obsidian-core-v${VERSION}-release.apk.sha256"
ls -l
{
  echo "== Permissions =="
  cat ../permissions.txt
  echo
  echo "== Signature =="
  cat ../signature.txt
} >> "$GITHUB_STEP_SUMMARY" || true

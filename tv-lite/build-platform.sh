#!/usr/bin/env bash
# Build a platform-player preview without Maven/Gradle.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
: "${SDK:?Android SDK is required}"
TOOLS="$SDK/build-tools/35.0.0"
ANDROID="$SDK/platforms/android-35/android.jar"
for f in "$TOOLS/aapt2" "$TOOLS/d8" "$TOOLS/zipalign" "$TOOLS/apksigner" "$ANDROID"; do
  test -e "$f" || { echo "Missing SDK file: $f" >&2; exit 1; }
done
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/dex" dist
sed -e 's/<manifest xmlns:android=/<manifest package="com.maxxiewang.hometheater.lite" xmlns:android=/' -e 's/android:name="\.MainActivity"/android:name="com.maxxiewang.hometheater.lite.MainActivity"/' -e 's/android:name="\.DetailActivity"/android:name="com.maxxiewang.hometheater.lite.DetailActivity"/' -e 's/android:name="\.PlayerActivity"/android:name="com.maxxiewang.hometheater.lite.PlayerActivity"/' app/src/main/AndroidManifest.xml > "$OUT/AndroidManifest.xml"
"$TOOLS/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
ASSET_ARGS=()
if [[ -d app/src/main/assets ]]; then ASSET_ARGS=(-A app/src/main/assets); fi
"$TOOLS/aapt2" link "${ASSET_ARGS[@]}" -I "$ANDROID" --manifest "$OUT/AndroidManifest.xml" --java "$OUT/gen"   --rename-manifest-package com.maxxiewang.hometheater.lite.platform --custom-package com.maxxiewang.hometheater.lite   --min-sdk-version 24 --target-sdk-version 34 --version-code 10 --version-name 0.9.1   -o "$OUT/unsigned.apk" "$OUT/res.zip"
PACKAGE=app/src/main/java/com/maxxiewang/hometheater/lite
# The same Activity and catalog implementation; only playback engine differs.
javac -encoding UTF-8 --release 8 -classpath "$ANDROID" -d "$OUT/classes"   "$OUT/gen/com/maxxiewang/hometheater/lite/R.java" "$PACKAGE/CatalogClient.java"   "$PACKAGE/MainActivity.java" "$PACKAGE/DetailActivity.java" "$PACKAGE/Works.java" "$PACKAGE/HistoryStore.java" "$PACKAGE/PlaybackPrefs.java" "$PACKAGE/Favorites.java" "$PACKAGE/PairServer.java" "$PACKAGE/TmdbClient.java" "$PACKAGE/TvShelves.java" "$PACKAGE/SearchAssist.java" platform-player/QrCode.java platform-player/PlayerActivity.java
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --lib "$ANDROID" --min-api 24 --output "$OUT/dex" "$OUT/classes.jar"
(cd "$OUT/dex" && zip -q "$OUT/unsigned.apk" classes*.dex)
"$TOOLS/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
keytool -genkeypair -keystore "$OUT/debug.jks" -storepass android -keypass android -alias androiddebugkey   -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Home Theater Platform Preview,O=Android,C=US'
"$TOOLS/apksigner" sign --ks "$OUT/debug.jks" --ks-key-alias androiddebugkey   --ks-pass pass:android --key-pass pass:android --out dist/home-theater-platform-preview.apk "$OUT/aligned.apk"
"$TOOLS/apksigner" verify --verbose dist/home-theater-platform-preview.apk
"$TOOLS/aapt2" dump badging dist/home-theater-platform-preview.apk > "$OUT/badging.txt"
head -20 "$OUT/badging.txt"
(cd dist && sha256sum home-theater-platform-preview.apk > SHA256SUMS)

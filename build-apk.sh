#!/usr/bin/env bash
# Builds dist/Zyro-Compress-v<version>.apk with SDK build tools directly
# (aapt2 -> javac -> d8 -> zipalign -> apksigner). No Gradle: the Gradle
# daemon needs loopback TCP which this environment blocks, same reason
# the other Zyro apps build this way. Media3 AARs live in deps/
# (see tools/fetch_deps.py).
set -e
cd "$(dirname "$0")"

if [ -x "$HOME/workspace/tools/jdk/bin/javac" ]; then
  JAVA_HOME="$HOME/workspace/tools/jdk"
elif [ -n "$JAVA_HOME" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  :
else
  echo "Java not found." >&2; exit 1
fi
export JAVA_HOME PATH="$JAVA_HOME/bin:$PATH"

SDK=""
for cand in "$ANDROID_HOME" "$ANDROID_SDK_ROOT" "$HOME/workspace/tools/android-sdk"; do
  if [ -n "$cand" ] && [ -d "$cand/build-tools" ]; then SDK="$cand"; break; fi
done
[ -n "$SDK" ] || { echo "Android SDK not found." >&2; exit 1; }
COMPILE_SDK_VERSION="${COMPILE_SDK_VERSION:-36}"
BUILD_TOOLS_VERSION="${BUILD_TOOLS_VERSION:-36.0.0}"
BT="$SDK/build-tools/$BUILD_TOOLS_VERSION"
PLATFORM="$SDK/platforms/android-$COMPILE_SDK_VERSION"
ANDROID_JAR="$PLATFORM/android.jar"
[ -x "$BT/aapt2" ] && [ -f "$ANDROID_JAR" ] || {
  echo "Required Android SDK platform/build-tools missing: API $COMPILE_SDK_VERSION / $BUILD_TOOLS_VERSION" >&2
  exit 1
}
echo "build-tools: $BT  platform: $ANDROID_JAR"

SRC=app/src/main
OUT=build
VERSION="$(grep -o 'android:versionName="[^"]*"' "$SRC/AndroidManifest.xml" | head -1 | cut -d'"' -f2)"
VERSION_CODE="$(grep -o 'android:versionCode="[^"]*"' "$SRC/AndroidManifest.xml" | head -1 | cut -d'"' -f2)"
APK="dist/Zyro-Compress-v${VERSION}.apk"
GRADLE_VERSION="$(grep -o 'versionName "[^"]*"' app/build.gradle | head -1 | cut -d'"' -f2)"
GRADLE_CODE="$(grep -o 'versionCode [0-9]*' app/build.gradle | head -1 | cut -d' ' -f2)"
[ "$GRADLE_VERSION" = "$VERSION" ] && [ "$GRADLE_CODE" = "$VERSION_CODE" ] || {
  echo "Manifest/Gradle version split: manifest $VERSION/$VERSION_CODE, gradle $GRADLE_VERSION/$GRADLE_CODE" >&2
  exit 1
}
echo "version: $VERSION -> $APK"
rm -rf "$OUT/apk" && mkdir -p "$OUT/apk/gen" "$OUT/apk/classes" \
  "$OUT/apk/dex" "$OUT/apk/deps" dist

echo "== verify dependency checksums =="
if [ -f deps.sha256 ]; then
  (cd deps && sha256sum -c ../deps.sha256 > /dev/null) || {
    echo "Dependency checksum mismatch" >&2; exit 1; }
fi
echo "== extract AARs =="
EXTRA_PACKAGES=""
RES_ZIPS=""
CLASSPATH="$ANDROID_JAR"
for aar in deps/*.aar; do
  name="$(basename "$aar" .aar)"
  dir="$OUT/apk/deps/$name"
  mkdir -p "$dir"
  (cd "$dir" && unzip -qo "$OLDPWD/$aar")
  pkg="$(grep -o 'package="[^"]*"' "$dir/AndroidManifest.xml" | head -1 | cut -d'"' -f2 || true)"
  if [ -n "$pkg" ] && [ "$pkg" != "com.zyro.compress" ]; then
    case ":$EXTRA_PACKAGES:" in
      *":$pkg:"*) ;;
      *) EXTRA_PACKAGES="${EXTRA_PACKAGES:+$EXTRA_PACKAGES:}$pkg" ;;
    esac
  fi
  if [ -d "$dir/res" ] && [ -n "$(find "$dir/res" -type f -print -quit)" ]; then
    "$BT/aapt2" compile --dir "$dir/res" -o "$OUT/apk/deps/$name-res.zip"
    RES_ZIPS="$RES_ZIPS $OUT/apk/deps/$name-res.zip"
  fi
  [ -f "$dir/classes.jar" ] && CLASSPATH="$CLASSPATH:$dir/classes.jar"
  for jar in "$dir"/libs/*.jar; do
    [ -f "$jar" ] && CLASSPATH="$CLASSPATH:$jar"
  done
done
for jar in deps/*.jar; do
  CLASSPATH="$CLASSPATH:$jar"
done
echo "extra packages: $EXTRA_PACKAGES"

echo "== aapt2 compile app res =="
"$BT/aapt2" compile --dir "$SRC/res" -o "$OUT/apk/res.zip"
echo "== aapt2 link =="
"$BT/aapt2" link -o "$OUT/apk/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest "$SRC/AndroidManifest.xml" \
  --java "$OUT/apk/gen" \
  --extra-packages "$EXTRA_PACKAGES" \
  --min-sdk-version 24 --target-sdk-version 36 \
  "$OUT/apk/res.zip" $RES_ZIPS

echo "== javac =="
find "$SRC/java" "$OUT/apk/gen" -name '*.java' > "$OUT/apk/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 --release 11 -nowarn \
  -classpath "$CLASSPATH" -d "$OUT/apk/classes" @"$OUT/apk/sources.txt"

echo "== d8 =="
(cd "$OUT/apk/classes" && "$JAVA_HOME/bin/jar" cf ../app-classes.jar .)
DEX_INPUTS="$OUT/apk/app-classes.jar"
for aar in deps/*.aar; do
  name="$(basename "$aar" .aar)"
  [ -f "$OUT/apk/deps/$name/classes.jar" ] && \
    DEX_INPUTS="$DEX_INPUTS $OUT/apk/deps/$name/classes.jar"
  for jar in "$OUT/apk/deps/$name"/libs/*.jar; do
    [ -f "$jar" ] && DEX_INPUTS="$DEX_INPUTS $jar"
  done
done
for jar in deps/*.jar; do
  DEX_INPUTS="$DEX_INPUTS $jar"
done
"$BT/d8" --min-api 24 --lib "$ANDROID_JAR" \
  --output "$OUT/apk/dex" $DEX_INPUTS
ls "$OUT/apk/dex"

echo "== package =="
cp "$OUT/apk/unsigned.apk" "$OUT/apk/with-dex.apk"
(cd "$OUT/apk/dex" && zip -q ../with-dex.apk classes*.dex)
# Step 11: native MP3 encoder (LAME) stored uncompressed so
# zipalign can 16 KB page-align it for 16 KB page devices.
if [ -d "$SRC/jniLibs" ]; then
  mkdir -p "$OUT/apk/nativelibs/lib"
  cp -r "$SRC/jniLibs/." "$OUT/apk/nativelibs/lib/"
  (cd "$OUT/apk/nativelibs" && zip -q -0 -r ../with-dex.apk lib)
fi
"$BT/zipalign" -f -P 16 4 "$OUT/apk/with-dex.apk" "$OUT/apk/aligned.apk"

echo "== sign =="
# Release key lives OUTSIDE the project so it can never be committed:
# ~/workspace/signing-keys/zyro-compress-release.keystore with credentials
# in the same folder. Env vars KEYSTORE_PATH/KEYSTORE_PASSWORD/KEY_ALIAS/
# KEY_PASSWORD always win.
KEY_DIR="$HOME/workspace/signing-keys"
KEYSTORE="${KEYSTORE_PATH:-$KEY_DIR/zyro-compress-release.keystore}"
CRED_FILE="$KEY_DIR/zyro-compress-credentials.txt"
if [ -f "$CRED_FILE" ]; then
  while IFS='=' read -r k v; do
    case "$k" in
      KEYSTORE_PASSWORD) [ -n "$KEYSTORE_PASSWORD" ] || KEYSTORE_PASSWORD="$v" ;;
      KEY_PASSWORD) [ -n "$KEY_PASSWORD" ] || KEY_PASSWORD="$v" ;;
      KEY_ALIAS) [ -n "$KEY_ALIAS" ] || KEY_ALIAS="$v" ;;
      EXPECTED_CERT_SHA256) [ -n "$EXPECTED_CERT_SHA256" ] || EXPECTED_CERT_SHA256="$v" ;;
    esac
  done < "$CRED_FILE"
fi
KEY_ALIAS="${KEY_ALIAS:-zyrocompress}"
if [ ! -f "$KEYSTORE" ]; then
  echo "Release signing key missing: $KEYSTORE" >&2
  echo "Fail-closed: refusing to create a replacement key." >&2
  echo "Restore the original keystore and credentials, then rebuild." >&2
  exit 1
fi
if [ -z "$KEYSTORE_PASSWORD" ] || [ -z "$KEY_PASSWORD" ]; then
  echo "Release signing credentials missing." >&2
  echo "Fail-closed: restore credentials outside the project." >&2
  exit 1
fi
if [ -z "$EXPECTED_CERT_SHA256" ]; then
  echo "Expected original signing certificate SHA-256 is missing." >&2
  echo "Fail-closed: set EXPECTED_CERT_SHA256 in the environment or credentials file." >&2
  exit 1
fi
export KEYSTORE_PASSWORD KEY_PASSWORD
echo "signing with: $KEYSTORE (alias $KEY_ALIAS)"
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass "env:KEYSTORE_PASSWORD" \
  --ks-key-alias "$KEY_ALIAS" --key-pass "env:KEY_PASSWORD" \
  --out "$APK" "$OUT/apk/aligned.apk"

echo "== verify =="
"$BT/apksigner" verify --verbose --print-certs "$APK" > "$OUT/apk/signature.txt" 2>&1
cat "$OUT/apk/signature.txt" | head -8
ACTUAL_CERT="$(sed -n 's/.*Signer #1 certificate SHA-256 digest: //p' \
  "$OUT/apk/signature.txt" | head -1 | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')"
EXPECTED_CERT="$(printf '%s' "$EXPECTED_CERT_SHA256" | tr -d ':[:space:]' | tr '[:upper:]' '[:lower:]')"
[ -n "$ACTUAL_CERT" ] && [ "$ACTUAL_CERT" = "$EXPECTED_CERT" ] || {
  echo "Signing certificate does not match the original app certificate." >&2
  rm -f "$APK"
  exit 1
}
"$BT/zipalign" -c -P 16 4 "$APK" && echo "zipalign OK (16 KB pages)"
BADGING="$("$BT/aapt2" dump badging "$APK")"
echo "$BADGING" | head -8
echo "$BADGING" | grep -q "package: name='com.zyro.compress' versionCode='$VERSION_CODE' versionName='$VERSION'"
echo "$BADGING" | grep -q "targetSdkVersion:'36'"
echo "-- permissions --"
"$BT/aapt2" dump permissions "$APK" || true
ls -lh "$APK"
sha256sum "$APK"

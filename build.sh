#!/usr/bin/env bash
# Builds PB Battery with the plain Android SDK tools. No Gradle, no downloads.
#
#   ./build.sh test             run the unit tests on this computer
#   ./build.sh build            build and sign build/pb-battery.apk
#   ./build.sh install SERIAL   build, then install and open it on that device (see: adb devices)
#
# The signing key is made on the first build and stays outside this folder, in ~/.config/pb-battery.
# Keep a copy of that folder: Android only installs an update that is signed with the same key.
# Set PB_BATTERY_KEYS to use another folder.
set -euo pipefail
cd "$(dirname "$0")"

NAME=pb-battery
PACKAGE=io.github.aryan_techie.pbbattery
SOURCES=src/io/github/aryan_techie/pbbattery
API=36                                  # must match targetSdkVersion in AndroidManifest.xml
KEYS=${PB_BATTERY_KEYS:-$HOME/.config/$NAME}

die() { echo "build.sh: $*" >&2; exit 1; }

find_sdk() {
  local dir
  for dir in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" "$HOME/Library/Android/sdk" "$HOME/Android/Sdk"; do
    if [ -n "$dir" ] && [ -d "$dir/build-tools" ]; then SDK=$dir; break; fi
  done
  [ -n "${SDK:-}" ] || die "Android SDK not found. Set ANDROID_HOME."
  # newest stable build tools: folders that are only numbers, so no release candidates
  TOOLS=$SDK/build-tools/$(ls "$SDK/build-tools" | grep -E '^[0-9]+(\.[0-9]+)*$' | sort -t. -k1,1n -k2,2n -k3,3n | tail -1)
  [ -x "$TOOLS/aapt2" ] || die "no build tools in $SDK. Run: sdkmanager 'build-tools;36.0.0'"
  PLATFORM=$SDK/platforms/android-$API/android.jar
  [ -f "$PLATFORM" ] || die "Android $API platform missing. Run: sdkmanager 'platforms;android-$API'"
}

# Makes the key and a random password once. The password only ever travels in a file, never on a command line.
signing_key() {
  KEY=$KEYS/key.jks
  PASSWORD=$KEYS/password
  if [ -f "$KEY" ] && [ -f "$PASSWORD" ]; then return; fi
  if [ -e "$KEY" ] || [ -e "$PASSWORD" ]; then die "only one of key.jks and password is in $KEYS. Restore the other one."; fi
  echo "making a signing key in $KEYS"
  (
    umask 077
    mkdir -p "$KEYS"
    head -c 24 /dev/urandom | od -An -v -tx1 | tr -d ' \n' > "$PASSWORD"
    keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -storepass:file "$PASSWORD" -alias pb-battery \
      -keyalg RSA -keysize 3072 -validity 20000 -dname "CN=PB Battery" 2>/dev/null
  ) || { rm -f "$KEY" "$PASSWORD"; die "could not make the signing key"; }
}

run_tests() {
  rm -rf build/test
  mkdir -p build/test
  javac -encoding UTF-8 -Xlint:all -Werror -d build/test "$SOURCES/Rules.java" "$SOURCES/Pace.java" test/Tests.java
  java -cp build/test "$PACKAGE.Tests"
}

build_apk() {
  local out=build/apk
  find_sdk
  signing_key
  rm -rf "$out" "build/$NAME.apk"
  mkdir -p "$out/classes" "$out/dex"
  "$TOOLS/aapt2" compile --dir res -o "$out/res.zip"
  "$TOOLS/aapt2" link "$out/res.zip" -I "$PLATFORM" --manifest AndroidManifest.xml --java "$out/gen" -o "$out/base.apk"
  # Java 8 with Android's own classes as the only library, so a call Android does not have cannot compile.
  javac -encoding UTF-8 -Xlint:all,-options,-deprecation -Werror -source 8 -target 8 \
    -bootclasspath "$PLATFORM:$TOOLS/core-lambda-stubs.jar" -d "$out/classes" "$SOURCES"/*.java $(find "$out/gen" -name R.java)
  "$TOOLS/d8" --release --min-api 26 --lib "$PLATFORM" --output "$out/dex" $(find "$out/classes" -name '*.class')
  touch -t 200001010000 "$out/dex/classes.dex"          # the same source gives the same package
  (cd "$out/dex" && zip -q -X ../base.apk classes.dex)
  "$TOOLS/zipalign" -f 4 "$out/base.apk" "$out/aligned.apk"
  "$TOOLS/apksigner" sign --ks "$KEY" --ks-pass "file:$PASSWORD" --v4-signing-enabled false --out "build/$NAME.apk" "$out/aligned.apk"
  "$TOOLS/apksigner" verify "build/$NAME.apk"
  echo "build/$NAME.apk, $(($(wc -c < "build/$NAME.apk") / 1024)) KB"
}

install_apk() {
  local adb
  adb=$(command -v adb || echo "$SDK/platform-tools/adb")
  "$adb" -s "$1" install -r "build/$NAME.apk"
  "$adb" -s "$1" shell am start -n "$PACKAGE/.Main"
}

case "${1:-}" in
  test) run_tests ;;
  build) build_apk ;;
  install)
    [ -n "${2:-}" ] || die "which device? Run: adb devices, then ./build.sh install SERIAL"
    build_apk
    install_apk "$2" ;;
  *) sed -n '2,/^set /{/^#/s/^# \{0,1\}//p;}' "$0"; exit 2 ;;
esac

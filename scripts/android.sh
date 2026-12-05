#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { printf 'MusicHub: %s\n' "$*" >&2; exit 1; }
need() { command -v "$1" >/dev/null || fail "Install $1 first."; }
fetch() { curl --fail --location --silent --show-error --retry 2 --connect-timeout 15 --max-time 900 "$1" -o "$2"; }
verify() {
    local actual
    if command -v sha256sum >/dev/null; then actual=$(sha256sum "$1"); else actual=$(shasum -a 256 "$1"); fi
    [[ "${actual%% *}" == "$2" ]] || fail "SHA-256 mismatch: $1"
}

case "$(uname -s)" in
    Darwin) os=mac; default_sdk="$HOME/Library/Android/sdk" ;;
    Linux) os=linux; default_sdk="$HOME/Android/Sdk" ;;
    *) fail 'Use macOS or Linux.' ;;
esac
case "$(uname -m)" in
    x86_64|amd64) arch=x64 ;;
    arm64|aarch64) arch=aarch64 ;;
    *) fail 'Unsupported CPU architecture.' ;;
esac
cache="${XDG_CACHE_HOME:-$HOME/.cache}/musichub"
jdk="$cache/jdk17-$os-$arch"
work=''
trap 'if [[ -n "$work" ]]; then rm -rf -- "$work"; fi' EXIT

is_jdk17() {
    [[ -n "$1" && -x "$1/bin/java" && -x "$1/bin/javac" && -f "$1/release" ]] && grep -q '^JAVA_VERSION="17[."]' "$1/release"
}
prepare_java() {
    local candidate="${JAVA_HOME:-}" url checksum
    if ! is_jdk17 "$candidate" && [[ "$os" == mac ]]; then
        candidate=$(/usr/libexec/java_home -v 17 2>/dev/null || true)
    fi
    if ! is_jdk17 "$candidate" && command -v java >/dev/null; then
        candidate=$(java -XshowSettings:properties -version 2>&1 | awk -F ' = ' '/^[[:space:]]*java.home = / {print $2; exit}' || true)
    fi
    if ! is_jdk17 "$candidate"; then
        candidate="$jdk"
        [[ "$os" != mac ]] || candidate="$jdk/Contents/Home"
    fi
    if ! is_jdk17 "$candidate"; then
        need curl; need python3; need tar
        mkdir -p "$cache"
        work=$(mktemp -d "$cache/jdk.XXXXXX")
        fetch "https://api.adoptium.net/v3/assets/latest/17/hotspot?architecture=$arch&image_type=jdk&os=$os&vendor=eclipse" "$work/assets.json"
        read -r url checksum <<< "$(python3 -c 'import json,sys; p=json.load(open(sys.argv[1]))[0]["binary"]["package"]; print(p["link"], p["checksum"])' "$work/assets.json")"
        [[ "$url" == https://* && "$checksum" =~ ^[0-9a-fA-F]{64}$ ]] || fail 'Invalid JDK metadata.'
        fetch "$url" "$work/jdk.tar.gz"
        verify "$work/jdk.tar.gz" "$checksum"
        mkdir "$work/jdk"
        tar -xzf "$work/jdk.tar.gz" -C "$work/jdk" --strip-components=1
        [[ ! -e "$jdk" ]] || fail "Incomplete cached JDK; remove $jdk and retry."
        mv "$work/jdk" "$jdk"
        rm -rf -- "$work"; work=''
    fi
    is_jdk17 "$candidate" || fail 'JDK 17 is unavailable.'
    export JAVA_HOME="$candidate"
    export PATH="$JAVA_HOME/bin:$PATH"
}

prepare_sdk() {
    local existing='' sdkmanager archive checksum
    if [[ -f local.properties ]]; then
        existing=$(sed -n 's/^sdk\.dir=//p' local.properties | head -n 1)
    fi
    export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-${existing:-$default_sdk}}}"
    if [[ -n "$existing" && "$existing" != "$ANDROID_HOME" ]]; then
        fail 'local.properties sdk.dir conflicts with ANDROID_HOME.'
    fi
    mkdir -p "$ANDROID_HOME"
    export ANDROID_SDK_ROOT="$ANDROID_HOME"
    if [[ ! -x "$ANDROID_HOME/platform-tools/adb" || ! -f "$ANDROID_HOME/platforms/android-36.1/android.jar" || ! -x "$ANDROID_HOME/build-tools/35.0.0/aapt2" ]]; then
        sdkmanager="$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager"
        if [[ ! -x "$sdkmanager" ]]; then
            need curl; need unzip
            case "$os/$arch" in
                mac/x64) archive=commandlinetools-mac_x86_64-15859902_latest.zip; checksum=c5a6378ab5cf7e0d5701921405115befff13e9ff7417fb588389338f8bd050f3 ;;
                mac/aarch64) archive=commandlinetools-mac_arm64-15859902_latest.zip; checksum=835b62a26162b229b441d1f6d4680383815a270809eb33522c0d480fa5002c4e ;;
                linux/x64) archive=commandlinetools-linux-15859902_latest.zip; checksum=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583 ;;
                *) fail 'Install Android SDK manually on this host.' ;;
            esac
            work=$(mktemp -d "$ANDROID_HOME/tools.XXXXXX")
            fetch "https://dl.google.com/android/repository/$archive" "$work/tools.zip"
            verify "$work/tools.zip" "$checksum"
            unzip -q "$work/tools.zip" -d "$work"
            mkdir -p "$ANDROID_HOME/cmdline-tools"
            [[ ! -e "$ANDROID_HOME/cmdline-tools/latest" ]] || fail 'Incomplete command-line tools; repair cmdline-tools/latest.'
            mv "$work/cmdline-tools" "$ANDROID_HOME/cmdline-tools/latest"
            rm -rf -- "$work"; work=''
        fi
        if [[ "${ACCEPT_ANDROID_LICENSES:-0}" == 1 ]]; then
            (set +o pipefail; yes | "$sdkmanager" --sdk_root="$ANDROID_HOME" --licenses)
        fi
        "$sdkmanager" --sdk_root="$ANDROID_HOME" --install 'platform-tools' 'platforms;android-36.1' 'build-tools;35.0.0'
    fi
    [[ -x "$ANDROID_HOME/platform-tools/adb" && -f "$ANDROID_HOME/platforms/android-36.1/android.jar" && -x "$ANDROID_HOME/build-tools/35.0.0/aapt2" ]] || fail 'SDK packages are missing; accept SDK licenses and retry.'
    adb="$ANDROID_HOME/platform-tools/adb"
}

select_device() {
    local devices
    if [[ -z "${ANDROID_SERIAL:-}" ]]; then
        devices=$("$adb" devices)
        ANDROID_SERIAL=$(printf '%s\n' "$devices" | awk '$2 == "device" {print $1}')
        if [[ -z "$ANDROID_SERIAL" || "$ANDROID_SERIAL" == *$'\n'* ]]; then
            printf '%s\n' "$devices" >&2
            fail 'Connect and authorize exactly one USB debugging device, or set ANDROID_SERIAL.'
        fi
    fi
    [[ "$("$adb" -s "$ANDROID_SERIAL" get-state)" == device ]] || fail 'Selected device is unavailable or unauthorized.'
    export ANDROID_SERIAL
}

prepare_java
prepare_sdk
case "${1:-run}" in
    setup) ./gradlew --version ;;
    build) ./gradlew :app:assembleDebug ;;
    test) ./gradlew :core:test :extractor:test :app:testDebugUnitTest ;;
    check) ./gradlew :core:test :extractor:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug ;;
    run)
        select_device
        ./gradlew :core:test :extractor:test :app:testDebugUnitTest :app:assembleDebug
        "$adb" -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
        result=$("$adb" -s "$ANDROID_SERIAL" shell am start -W -n com.musichub/.MainActivity)
        printf '%s\n' "$result"
        grep -q '^Status: ok' <<< "$result" || fail 'Activity did not start.'
        ;;
    device-test) select_device; ./gradlew :app:connectedDebugAndroidTest ;;
    live-test)
        [[ -n "${MUSICHUB_LIVE_QUERY:-}" ]] || fail 'Set MUSICHUB_LIVE_QUERY to a test query.'
        ./gradlew :extractor:test --tests com.musichub.extractor.LiveExtractionTest --rerun-tasks
        ;;
    *) fail 'Unknown target.' ;;
esac

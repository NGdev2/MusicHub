#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

fail() { printf 'MusicHub: %s\n' "$*" >&2; exit 1; }
need() { command -v "$1" >/dev/null || fail "Install $1 first."; }
fetch() {
    [[ "$offline" != 1 ]] || fail 'Offline mode forbids downloads.'
    curl --fail --location --silent --show-error --retry 2 --connect-timeout 15 --max-time 900 "$1" -o "$2"
}
verify() {
    local actual
    if command -v sha256sum >/dev/null; then actual=$(sha256sum "$1"); else actual=$(shasum -a 256 "$1"); fi
    [[ "${actual%% *}" == "$2" ]] || fail "SHA-256 mismatch: $1"
}

target="${1:-run}"
offline="${OFFLINE:-0}"
case "$offline" in 0|1) ;; *) fail 'OFFLINE must be 0 or 1.' ;; esac
case "$(uname -s)" in
    Darwin) os=mac; default_sdk="$HOME/Library/Android/sdk"; unity_root=/Applications/Unity/Hub/Editor; studio='/Applications/Android Studio.app/Contents' ;;
    Linux) os=linux; default_sdk="$HOME/Android/Sdk"; unity_root="$HOME/Unity/Hub/Editor"; studio=/opt/android-studio ;;
    *) fail 'Use macOS or Linux.' ;;
esac
case "$(uname -m)" in
    x86_64|amd64) arch=x64 ;;
    arm64|aarch64) arch=aarch64 ;;
    *) fail 'Unsupported CPU architecture.' ;;
esac
cache="${XDG_CACHE_HOME:-$HOME/.cache}/musichub"
jdk="$cache/jdk17-$os-$arch"
cached_java="$jdk"
[[ "$os" != mac ]] || cached_java="$jdk/Contents/Home"
studio="${ANDROID_STUDIO_HOME:-$studio}"
unity_root="${UNITY_EDITOR_ROOT:-$unity_root}"
players=("${UNITY_ANDROID_PLAYER:-}" "$unity_root"/*/Unity.app/Contents/PlaybackEngines/AndroidPlayer "$unity_root"/*/Editor/Data/PlaybackEngines/AndroidPlayer)
if [[ "$os" == mac && -z "${UNITY_EDITOR_ROOT:-}" ]]; then
    players+=("$HOME/Applications/Unity/Hub/Editor"/*/Unity.app/Contents/PlaybackEngines/AndroidPlayer)
fi
work=''
trap 'if [[ -n "$work" ]]; then rm -rf -- "$work"; fi' EXIT

is_jdk17() {
    [[ -n "$1" && -x "$1/bin/java" && -x "$1/bin/javac" && -f "$1/release" ]] && grep -q '^JAVA_VERSION="17[."]' "$1/release"
}
find_java() {
    local candidate player
    for candidate in "${JAVA_HOME:-}" "$cached_java"; do
        if is_jdk17 "$candidate"; then printf '%s\n' "$candidate"; return; fi
    done
    if [[ "$os" == mac && -x /usr/libexec/java_home ]]; then
        candidate=$(/usr/libexec/java_home -F -v 17 2>/dev/null || true)
        if is_jdk17 "$candidate"; then printf '%s\n' "$candidate"; return; fi
    fi
    for candidate in "$studio/jbr/Contents/Home" "$studio/jbr" "$studio/Contents/jbr/Contents/Home"; do
        if is_jdk17 "$candidate"; then printf '%s\n' "$candidate"; return; fi
    done
    if [[ "$os" == mac ]]; then
        for candidate in /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home \
            /usr/local/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home; do
            if is_jdk17 "$candidate"; then printf '%s\n' "$candidate"; return; fi
        done
    fi
    for player in "${players[@]}"; do
        [[ -d "$player" ]] || continue
        for candidate in "$player/OpenJDK" "$player/OpenJDK/Contents/Home"; do
            if is_jdk17 "$candidate"; then printf '%s\n' "$candidate"; return; fi
        done
    done
    candidate=$(command -v java || true)
    if [[ -n "$candidate" && ( "$os" != mac || "$candidate" != /usr/bin/java ) ]]; then
        candidate=$("$candidate" -XshowSettings:properties -version 2>&1 | awk -F ' = ' '/^[[:space:]]*java.home = / {print $2; exit}' || true)
        if is_jdk17 "$candidate"; then printf '%s\n' "$candidate"; fi
    fi
    return 0
}
prepare_java() {
    local candidate url checksum
    candidate=$(find_java)
    if [[ -z "$candidate" ]]; then
        [[ "$offline" != 1 ]] || fail 'JDK 17 is missing. Run make plan or set JAVA_HOME.'
        candidate="$cached_java"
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

packages=('platform-tools' 'platforms;android-36.1' 'build-tools;35.0.0')
package_dir() { printf '%s\n' "${1/;/\/}"; }
package_present() {
    case "$2" in
        platform-tools) [[ -x "$1/platform-tools/adb" ]] ;;
        'platforms;android-36.1') [[ -f "$1/platforms/android-36.1/android.jar" ]] ;;
        'build-tools;35.0.0') [[ -x "$1/build-tools/35.0.0/aapt2" ]] ;;
    esac
}
sdk_complete() {
    local pkg
    for pkg in "${packages[@]}"; do package_present "$1" "$pkg" || return 1; done
}
discover_sdk() {
    local existing='' candidate player explicit
    if [[ -f local.properties ]]; then
        existing=$(sed -n 's/^sdk\.dir=//p' local.properties | head -n 1)
    fi
    explicit="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$existing}}"
    if [[ "$target" != install && -n "$existing" && "$existing" != "$explicit" ]]; then
        fail 'local.properties sdk.dir conflicts with ANDROID_HOME.'
    fi
    sdk="${explicit:-$default_sdk}"
    sdk_candidates=("$sdk" "$default_sdk")
    for player in "${players[@]}"; do
        if [[ -d "$player/SDK" && -n "$player" ]]; then sdk_candidates+=("$player/SDK"); fi
    done
    if [[ -z "$explicit" ]] && ! sdk_complete "$sdk"; then
        for candidate in "${sdk_candidates[@]}"; do
            if sdk_complete "$candidate"; then sdk="$candidate"; break; fi
        done
    fi
}
package_donor() {
    local candidate dir
    dir=$(package_dir "$1")
    [[ ! -e "$sdk/$dir" ]] || return 0
    for candidate in "${sdk_candidates[@]}"; do
        if [[ "$candidate" != "$sdk" ]] && package_present "$candidate" "$1"; then
            printf '%s\n' "$candidate"; return
        fi
    done
}
find_sdkmanager() {
    local candidate manager
    for candidate in "$sdk" "${sdk_candidates[@]}"; do
        for manager in "$candidate/cmdline-tools/latest/bin/sdkmanager" "$candidate"/cmdline-tools/*/bin/sdkmanager; do
            if [[ -x "$manager" ]]; then printf '%s\n' "$manager"; return; fi
        done
    done
    command -v sdkmanager || true
}
install_sdkmanager() {
    local archive checksum
    need curl; need unzip
    case "$os/$arch" in
        mac/x64) archive=commandlinetools-mac_x86_64-15859902_latest.zip; checksum=c5a6378ab5cf7e0d5701921405115befff13e9ff7417fb588389338f8bd050f3 ;;
        mac/aarch64) archive=commandlinetools-mac_arm64-15859902_latest.zip; checksum=835b62a26162b229b441d1f6d4680383815a270809eb33522c0d480fa5002c4e ;;
        linux/x64) archive=commandlinetools-linux-15859902_latest.zip; checksum=4e4c464f145a7512b57d088ac6c278c03c9eea610886b35a5e0804e74eedf583 ;;
        *) fail 'Install Android SDK manually on this host.' ;;
    esac
    work=$(mktemp -d "$sdk/tools.XXXXXX")
    fetch "https://dl.google.com/android/repository/$archive" "$work/tools.zip"
    verify "$work/tools.zip" "$checksum"
    unzip -q "$work/tools.zip" -d "$work"
    mkdir -p "$sdk/cmdline-tools"
    [[ ! -e "$sdk/cmdline-tools/latest" ]] || fail 'Incomplete command-line tools; repair cmdline-tools/latest.'
    mv "$work/cmdline-tools" "$sdk/cmdline-tools/latest"
    rm -rf -- "$work"; work=''
    sdkmanager="$sdk/cmdline-tools/latest/bin/sdkmanager"
}
prepare_sdk() {
    local pkg donor dir sdkmanager
    export ANDROID_HOME="$sdk" ANDROID_SDK_ROOT="$sdk"
    set --
    for pkg in "${packages[@]}"; do
        package_present "$sdk" "$pkg" && continue
        donor=$(package_donor "$pkg")
        if [[ -n "$donor" ]]; then
            dir=$(package_dir "$pkg")
            mkdir -p "$sdk/$(dirname "$dir")"
            printf 'Copying %s from %s (local)\n' "$pkg" "$donor"
            work=$(mktemp -d "$sdk/.copy.XXXXXX")
            mkdir "$work/package"
            cp -R "$donor/$dir/." "$work/package/"
            mv "$work/package" "$sdk/$dir"
            rm -rf -- "$work"; work=''
        else
            set -- "$@" "$pkg"
        fi
    done
    if [[ $# -gt 0 ]]; then
        [[ "$offline" != 1 ]] || fail "Missing SDK packages (offline): $*"
        mkdir -p "$sdk"
        sdkmanager=$(find_sdkmanager)
        if [[ -z "$sdkmanager" ]]; then install_sdkmanager; fi
        if [[ "${ACCEPT_ANDROID_LICENSES:-0}" == 1 ]]; then
            (set +o pipefail; yes | "$sdkmanager" --sdk_root="$sdk" --licenses)
        fi
        "$sdkmanager" --sdk_root="$sdk" --install "$@"
    fi
    sdk_complete "$sdk" || fail 'SDK packages are missing; accept SDK licenses and retry.'
}

gradle_home="${GRADLE_USER_HOME:-$HOME/.gradle}"
find_gradle() {
    local url name version hash root player candidate executable alternate
    url=$(sed -n 's/^distributionUrl=//p' gradle/wrapper/gradle-wrapper.properties | sed 's/\\:/:/g')
    name=${url##*/}; name=${name%.zip}
    version=${name#gradle-}; version=${version%-bin}; version=${version%-all}
    [[ "$name" == "gradle-$version-bin" || "$name" == "gradle-$version-all" ]] || fail 'Unsupported Gradle distribution.'
    if command -v python3 >/dev/null; then
        alternate="${url%-bin.zip}"; alternate="${alternate%-all.zip}"
        for url in "$url" "$alternate-all.zip" "$alternate-bin.zip"; do
            name=${url##*/}; name=${name%.zip}
            hash=$(python3 -c 'import hashlib,sys; n=int(hashlib.md5(sys.argv[1].encode()).hexdigest(),16); s=""; a="0123456789abcdefghijklmnopqrstuvwxyz"; exec("while n:\n n,r=divmod(n,36)\n s=a[r]+s"); print(s)' "$url")
            root="$gradle_home/wrapper/dists/$name/$hash"
            if [[ -f "$root/$name.zip.ok" && -x "$root/gradle-$version/bin/gradle" && -f "$root/gradle-$version/lib/gradle-launcher-$version.jar" ]]; then
                printf '%s\n' "$root/gradle-$version/bin/gradle"; return
            fi
        done
        executable=$(command -v gradle || true)
        if [[ -n "$executable" ]]; then
            candidate=$(python3 -c 'import os,sys; print(os.path.dirname(os.path.dirname(os.path.realpath(sys.argv[1]))))' "$executable")
            if [[ -x "$candidate/bin/gradle" && -f "$candidate/lib/gradle-launcher-$version.jar" ]]; then
                printf '%s\n' "$candidate/bin/gradle"; return
            fi
        fi
    fi
    candidate="${GRADLE_HOME:-}"
    if [[ -n "$candidate" && -x "$candidate/bin/gradle" && -f "$candidate/lib/gradle-launcher-$version.jar" ]]; then
        printf '%s\n' "$candidate/bin/gradle"; return
    fi
    if [[ "$os" == mac ]]; then
        for candidate in /opt/homebrew/opt/gradle/libexec /usr/local/opt/gradle/libexec; do
            if [[ -x "$candidate/bin/gradle" && -f "$candidate/lib/gradle-launcher-$version.jar" ]]; then
                printf '%s\n' "$candidate/bin/gradle"; return
            fi
        done
    fi
    for player in "${players[@]}"; do
        candidate="$player/Tools/gradle"
        if [[ -n "$player" && -x "$candidate/bin/gradle" && -f "$candidate/lib/gradle-launcher-$version.jar" ]]; then
            printf '%s\n' "$candidate/bin/gradle"; return
        fi
    done
    return 0
}
run_gradle() {
    local launcher="$gradle"
    if [[ "$offline" == 1 ]]; then
        [[ -n "$launcher" ]] || fail 'Gradle distribution not cached. Run make plan or set GRADLE_HOME to the pinned version.'
        unset MUSICHUB_LIVE_QUERY MUSICHUB_LIVE_VIDEO_ID
        "$launcher" --offline -Pandroid.builder.sdkDownload=false -Porg.gradle.java.installations.auto-download=false "$@"
    else
        "${launcher:-./gradlew}" "$@"
    fi
}

show_plan() {
    local java pkg donor manager downloads=0
    java=$(find_java)
    printf 'JDK 17: %s\n' "${java:-MISSING (download required)}"
    printf 'Android SDK: %s\n' "$sdk"
    for pkg in "${packages[@]}"; do
        if package_present "$sdk" "$pkg"; then
            printf '  %s: installed\n' "$pkg"
        else
            donor=$(package_donor "$pkg")
            if [[ -n "$donor" ]]; then
                printf '  %s: copy locally from %s\n' "$pkg" "$donor"
            else
                printf '  %s: MISSING (download required)\n' "$pkg"
                downloads=$((downloads + 1))
            fi
        fi
    done
    if [[ "$downloads" -gt 0 ]]; then
        manager=$(find_sdkmanager)
        printf 'SDK manager: %s\n' "${manager:-MISSING (download required)}"
    else
        printf 'SDK manager: not needed\n'
    fi
    printf 'Gradle: %s\n' "${gradle:-MISSING (wrapper download required)}"
    if [[ -d "$gradle_home/caches/modules-2/files-2.1" ]]; then
        printf 'Gradle dependency cache: present; completeness unknown\n'
    else
        printf 'Gradle dependency cache: not found\n'
    fi
    printf 'Exact missing dependency sizes require online resolution. No downloads performed.\n'
    printf 'Try make run OFFLINE=1 to build using only local dependencies.\n'
}

find_adb() {
    local candidate
    if [[ -n "${ADB:-}" ]]; then command -v "$ADB" || return 1; return; fi
    for candidate in "$sdk" "${sdk_candidates[@]}"; do
        if [[ -x "$candidate/platform-tools/adb" ]]; then printf '%s\n' "$candidate/platform-tools/adb"; return; fi
    done
    command -v adb || return 1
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
install_apk() {
    local apk="$1" result
    [[ -s "$apk" ]] || fail "APK not found: $apk"
    "$adb" -s "$ANDROID_SERIAL" install -r "$apk"
    result=$("$adb" -s "$ANDROID_SERIAL" shell am start -W -n com.musichub/.MainActivity)
    printf '%s\n' "$result"
    grep -q '^Status: ok' <<< "$result" || fail 'Activity did not start.'
}

discover_sdk
if [[ "$target" == install ]]; then
    apk="${APK:-app/build/outputs/apk/debug/app-debug.apk}"
    [[ -s "$apk" ]] || fail "APK not found: $apk"
    adb=$(find_adb) || fail 'ADB not found. Set ADB or install platform-tools.'
    select_device
    install_apk "$apk"
    exit 0
fi
if [[ "$target" == live-test ]]; then
    [[ "$offline" != 1 ]] || fail 'Live test requires network access.'
    [[ -n "${MUSICHUB_LIVE_QUERY:-}" ]] || fail 'Set MUSICHUB_LIVE_QUERY to a test query.'
fi
gradle=$(find_gradle)
if [[ "$target" == plan ]]; then show_plan; exit 0; fi
if [[ "$offline" == 1 && -z "$gradle" ]]; then fail 'Gradle distribution not cached. Run make plan or set GRADLE_HOME to the pinned version.'; fi
prepare_java
prepare_sdk
case "$target" in
    setup) run_gradle --version ;;
    build) run_gradle :app:assembleDebug ;;
    release)
        source scripts/release.sh
        build_release
        ;;
    test) run_gradle :core:test :extractor:test :app:testDebugUnitTest ;;
    check) run_gradle :core:test :extractor:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug ;;
    run)
        adb=$(find_adb) || fail 'ADB not found.'
        select_device
        run_gradle :core:test :extractor:test :app:testDebugUnitTest :app:assembleDebug
        install_apk app/build/outputs/apk/debug/app-debug.apk
        ;;
    device-test) adb=$(find_adb) || fail 'ADB not found.'; select_device; run_gradle :app:connectedDebugAndroidTest ;;
    live-test) run_gradle :extractor:test --tests com.musichub.extractor.LiveExtractionTest --rerun-tasks ;;
    *) fail 'Unknown target.' ;;
esac

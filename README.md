# MusicHub

Android audio player — Kotlin, Compose, Media3, NewPipeExtractor, Room, WorkManager and DataStore.
Original scope: [REQUIREMENTS.md](REQUIREMENTS.md).

## Run on a phone (macOS/Linux)

Enable developer options and USB debugging, connect the phone by USB and accept the authorization prompt.

```sh
git clone https://github.com/Trelamid/MusicHub.git
cd MusicHub
make run
```

On macOS (Intel/Apple silicon) and Linux x86-64, the script detects or downloads JDK 17 and Android command-line tools, verifies the SHA-256 checksums, installs SDK 36.1, build-tools 35.0.0 and ADB, then uses the pinned Gradle Wrapper to resolve dependencies, run JVM tests, build the debug APK, install it without deleting app data, and launch MusicHub. Requires Make, Bash, curl, unzip, tar and Python 3 for bootstrap. A working internet connection is required for initial dependency downloads. Accept Android SDK license prompts when asked.

If you have already reviewed and accepted the Android SDK licenses, you may run `make run ACCEPT_ANDROID_LICENSES=1`. Select a particular authorized phone with `make run ANDROID_SERIAL=SERIAL`.

| Command | Purpose |
| --- | --- |
| `make` / `make run` | Bootstrap, test, assemble, install and launch on the device |
| `make setup` | Install toolchain and initialize Gradle |
| `make build` | Build debug APK |
| `make test` | JVM tests |
| `make check` | JVM tests, Android lint, debug APK |
| `make tools-test` | Bootstrap and deployment tests with fake tools |
| `make device-test` | Android instrumented tests on an authorized connected device |
| `make live-test MUSICHUB_LIVE_QUERY="your query"` | Opt-in live YouTube search and audio metadata check |

Use `ANDROID_HOME` to select an existing SDK; a conflicting `local.properties` SDK path is rejected. Linux ARM requires a compatible preinstalled Android SDK. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Device tests use generated silent WAV fixtures, not downloaded songs. They temporarily replace the playback queue, restore the previous queue in paused state and remove their own temporary saved tracks. Run on a development/test phone. For actual memory/energy analysis after playback, use Android Studio Profiler and Battery Historian or `adb shell dumpsys meminfo com.musichub` and `adb shell dumpsys batterystats --charged com.musichub`.

## Modules

- `core`: pure Kotlin track models, source validation, transfer and formatting.
- `extractor`: NewPipeExtractor and direct HTTPS audio selection.
- `app`: Compose UI, playback service, local library and background downloads.

Use content you are authorized to download. Review NewPipeExtractor's GPL-3.0 license and YouTube's applicable terms before distribution.

No GitHub Actions workflows are configured. See [RELEASE_READINESS.md](RELEASE_READINESS.md) for verified and pending checks.

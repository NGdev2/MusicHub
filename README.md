# MusicHub

Android audio player. Kotlin / Compose / Media3. The original scope is in [REQUIREMENTS.md](REQUIREMENTS.md).

## Build locally

Requires JDK 17, Android SDK 36 and Gradle 8.13 (or a compatible Android Studio). Dependency versions are pinned in the Gradle scripts. The wrapper binary has not yet been generated; with Gradle installed:

```sh
gradle wrapper --gradle-version 8.13
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

No GitHub Actions workflows are configured.

## Modules

- `core`: pure Kotlin track model, file-size calculation, playback-state normalization.
- `extractor`: NewPipeExtractor integration, direct audio selection and short-lived URL cache.
- `app`: Compose navigation, MediaSessionService, Room, DataStore, WorkManager.

Use content you are authorized to download. Review NewPipeExtractor's GPL-3.0 license and YouTube's applicable terms before distribution.

## Status

First implementation. Android build, device integration and live YouTube playback have not yet been verified; see [RELEASE_READINESS.md](RELEASE_READINESS.md).

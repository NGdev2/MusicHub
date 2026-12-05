# MusicHub

Android audio player. Kotlin / Compose / Media3. The original scope is in [REQUIREMENTS.md](REQUIREMENTS.md).

## Build locally

Requires JDK 17, Android SDK 36.1 and internet access for the initial Gradle dependency resolution. Gradle 8.13 is pinned with the official wrapper and the distribution SHA-256 checksum.

```sh
./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

No GitHub Actions workflows are configured.

## Modules

- `core`: pure Kotlin track model, file-size calculation, playback-state normalization.
- `extractor`: NewPipeExtractor integration, direct audio selection and short-lived URL cache.
- `app`: Compose navigation, MediaSessionService, Room, DataStore, WorkManager.

Use content you are authorized to download. Review NewPipeExtractor's GPL-3.0 license and YouTube's applicable terms before distribution.

## Status

Version 0.1.1. Android build, device integration and live YouTube playback have not yet been verified; see [RELEASE_READINESS.md](RELEASE_READINESS.md).

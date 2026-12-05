# Release readiness — 0.1.0

Status: IMPLEMENTED FIRST PASS / ANDROID BUILD NOT VERIFIED.

| Requirement area | Source implementation | Verification |
| --- | --- | --- |
| Navigation, mini-player, search | Compose + extractor | Android device pending |
| Playback, seek, queue, repeat, shuffle | Media3 | Android device pending |
| Offline library and local-source priority | Room + resolving data source | Integration pending |
| Background audio and system controls | MediaSessionService, audio focus, noisy handling | Call, headset and lock-screen tests pending |
| Background save, progress, delete, retry | WorkManager + private files + Room | Device/network tests pending |
| Size formatting and estimates | Kotlin core | Local JVM: passed |
| State persistence, no autoplay | DataStore + paused restore | JVM bounds passed; Android process death pending |

Local Kotlin/JVM verification: 18 assertions passed (ID validation, estimated size and overflow, MB/GB formatting, time formatting, state normalization). Gradle and Android SDK unavailable in the execution environment; dependency downloads blocked by DNS/network. No APK has been built, no device or live extraction tests run. No GitHub Actions.

Implementation decisions: minimum Android API 26; compile/target API 36; direct progressive HTTPS audio only, no video fallback; live/unknown-duration results excluded. Android system audio focus handles transient interruptions; call recovery requires device verification. Force-stop is subject to Android's execution restrictions; WorkManager cannot keep executing during a force-stop.

Acceptance checklist: install debug APK; search real YouTube query; play, seek, finish queue with repeat off; exercise repeat and shuffle; background/lock-screen/headset/call controls; download and verify bytes; delete and verify totals; airplane-mode playback from search and saved; terminate process and restore position/queue paused; simulate interrupted download, retry; verify no video stream requested.

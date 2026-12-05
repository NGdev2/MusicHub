# Release readiness — 0.1.1

Status: IMPLEMENTED FIRST PASS / ANDROID BUILD NOT VERIFIED.

| Requirement area | Source implementation | Verification |
| --- | --- | --- |
| Navigation, mini-player, search | Compose + extractor | Android device pending |
| Playback, seek, queue, repeat, shuffle | Media3 | Android device pending |
| Offline library and local-source priority | Room + resolving data source | Integration pending |
| Background audio and system controls | MediaSessionService, audio focus, noisy handling | Call, headset and lock-screen tests pending |
| Background save, progress, delete, retry | WorkManager + verified atomic file transfer + Room | JVM copy, progress, cancellation and length checks passed; device/network tests pending |
| Size formatting and estimates | Kotlin core | Local JVM: passed |
| State persistence, no autoplay | DataStore + paused restore | JVM bounds passed; Android process death pending |

Local Kotlin/JVM verification: 32 assertions passed (ID validation, estimated size and overflow, individual MB/aggregate GB formatting, time formatting, state normalization, byte-for-byte transfer, progress, incomplete/oversized/empty transfer rejection, cancellation). Core source was compiled in the local JDK/Kotlin environment; equivalent Gradle tests are in the repository. Gradle and Android SDK unavailable in the execution environment; dependency downloads blocked by DNS/network. No APK has been built, no device or live extraction tests run. No GitHub Actions.

Implementation decisions: minimum Android API 26; compile SDK 36.1, target API 36; stable AGP 8.13.2/Gradle 8.13; NewPipeExtractor v0.27.1 with NIO desugaring; Media3 1.9.4; direct progressive HTTPS audio only, no video fallback; live/unknown-duration results excluded. Android system audio focus handles transient interruptions; call recovery requires device verification. Force-stop is subject to Android's execution restrictions; WorkManager cannot keep executing during a force-stop.

Acceptance checklist: install debug APK; search real YouTube query; play, seek, finish queue with repeat off; exercise repeat and shuffle; background/lock-screen/headset/call controls; download and verify bytes; delete and verify totals; airplane-mode playback from search and saved; terminate process and restore position/queue paused; simulate interrupted download, retry; verify no video stream requested.

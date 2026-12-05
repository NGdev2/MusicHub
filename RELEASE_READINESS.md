# Release readiness — 0.1.3

Status: FIRST IMPLEMENTATION / LOCAL JVM AND TOOLING VERIFIED / ANDROID BUILD AND DEVICE TESTS PENDING.

## Verified in the local execution environment

- 13/13 core Kotlin test methods passed, comprising 43 assertions: track IDs, duration and byte formatting, size estimates and overflow, playback-state normalization, byte-for-byte transfer, progress, invalid lengths, cancellation, direct HTTPS source validation and size metadata priority. Executed with the available Kotlin 1.9.0 compiler targeting JVM 17 on JDK 21, invoking the checked-in test methods with a small local runner because Gradle/JUnit dependencies could not be fetched.
- 32/32 Python unittest cases passed against the actual Makefile and shell script using isolated fake SDK, JDK, Gradle and ADB commands. The 14 new cases cover read-only planning, Unity SDK and JDK discovery, Android Studio JBR discovery, local copying of missing SDK packages, reuse of cached Gradle bin/all or explicitly installed Gradle, offline fail-fast without downloads, and installing an existing APK with only ADB. The original SDK-install test now verifies only the missing package is requested. Covers existing and missing toolchains, verified JDK installation/reuse, SHA-256 rejection, license/package failure, device selection, unauthorized devices, build/install/start failures and explicit live test invocation.
- Shell syntax checked with `bash -n`. Gradle 8.13 wrapper distribution checksum matches the published checksum.
- Read NewPipeExtractor v0.27.1 source and Media3 1.9.4 source to verify relevant API signatures. Fixed the search initialization defect: call `fetchPage()` before `initialPage.items`. Extract audio size from ItagItem metadata first, then URL, then bitrate/duration; reject inconsistent transfer lengths.
- Reviewed dependency compatibility against official Android/Kotlin/KSP release documentation. KGP 2.2.21 is outside the fully supported AGP 8.13.2 range; replaced with Kotlin 2.3.21 and KSP 2.3.15. Upgraded WorkManager to 2.11.2 and Compose Foundation to 1.10.6 (patch releases). Kept AGP 8.13.2, Gradle 8.13, compile SDK 36.1, target SDK 36, JDK 17, minSdk 26 and NewPipeExtractor 0.27.1. Other stable pins retained to avoid unrelated major SDK migration.
- Static lifecycle review: bounded audio URL cache, conflated state writes, bounded 64 KiB download buffer, listener removal, controller/session/player release and service-scope cancellation. Restrict external trusted media controllers to transport controls; queue changes remain app-owned. No measured Android memory, energy or device concurrency results.

The 13 core Kotlin test methods were rerun successfully (existing local compiled harness; no Kotlin source changes in this iteration). Bash syntax and Python compilation checked. Android SDK and actual macOS/phone integration remain unavailable here. The discovery script targets macOS/Linux; test fixtures simulate macOS Unity directory layout under Linux. No Android build or APK generated in this iteration.

## Pending

| Area | Test |
| --- | --- |
| Gradle dependency resolution, Android compilation, lint | `make check` |
| NewPipe audio selection with actual dependency | Extractor fixture tests via `make test` |
| Live YouTube search and audio metadata | `make live-test MUSICHUB_LIVE_QUERY="your query"` |
| Room publish, exact file size, duplicate handling, delete, reconciliation | `make device-test` (isolated in-memory database) |
| Real Media3 local audio, paused prepare, seek, next/previous, repeat one/all, shuffle, end of queue | `make device-test` (generated WAV fixtures) |
| Background/lockscreen/notification/headset/call recovery, WorkManager real download/network loss, process death restore, UI/manual acceptance | Physical device; original acceptance checklist |
| Memory leaks, CPU, battery, prolonged background playback | Device profiling; no measurements available here |

A real `make setup` invocation failed at the initial JDK download: curl error 6, DNS could not resolve api.adoptium.net. Google Maven, Gradle distribution, JitPack and YouTube hosts also could not be resolved; Android SDK, ADB and a physical device are absent. No APK build, Android instrumentation run, or actual live extraction has been completed. No GitHub Actions were run. The checked-in Android tests are authored but uncompiled in this environment.

Scope decisions: direct progressive HTTPS audio only, no video fallback; live/unknown-duration videos excluded; Android audio focus handles interruptions subject to device verification; Android force-stop can suspend WorkManager. The initial bootstrap supports macOS Intel/ARM and Linux x86-64; Android SDK license acceptance remains a user decision.

Official references:
- https://developer.android.com/build/releases/agp-8-13-0-release-notes
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://github.com/google/ksp/releases/tag/2.3.15
- https://developer.android.com/jetpack/androidx/releases/work
- https://developer.android.com/jetpack/androidx/releases/compose-foundation
- https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.1
- https://gradle.org/release-checksums/

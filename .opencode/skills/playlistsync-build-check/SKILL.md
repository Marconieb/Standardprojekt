---
name: PlaylistSync Build Check
description: Use when changing Gradle files, dependency versions, Kotlin/AGP/Compose/Chaquopy/FFmpegKit setup, or diagnosing a Gradle sync failure in PlaylistSync.
---

# PlaylistSync Build Check

Run `python tools/check_deps.py` from the workspace root (`Standardprojekt`) first. It parses `PlaylistSync/build.gradle.kts` and `PlaylistSync/app/build.gradle.kts`, checks every Maven coordinate (Maven Central / Google Maven / Gradle Plugin Portal) in parallel and prints AAR `minCompileSdk` + `minAndroidGradlePluginVersion`.

## Verified baseline (Dec 2026)
- Root plugins: AGP `8.13.2`, Kotlin `2.3.21`, compose compiler `2.3.21`, Chaquopy `17.2.0`.
- Wrapper: Gradle `8.13` (`gradlew`, `gradlew.bat`, `gradle/wrapper/`); JDK 17; compileSdk/targetSdk 36.
- `plugins {}` must be the first block in `.gradle.kts` (before any `val`).
- Chaquopy 17 uses top-level `chaquopy { defaultConfig { version = "3.14"; pip { install("yt-dlp") } } }`; old `android.defaultConfig.python {}` is Groovy-only/deprecated. `buildPython` must match app Python major.minor; local `py -3.14` exists.
- Kotlin DSL JVM target: `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }`.
- Compose BOM `2026.06.01` (UI 1.11.4, material3 1.4.0) fits compileSdk 36/AGP 8.13.2. Compose 1.12+ requires compileSdk 37 + AGP 9.1+.
- FFmpeg `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9`: contains `libmp3lame`, `flac`, `pcm_s16le`, `com.arthenica.ffmpegkit.*`, 16-KB page alignment. `ffmpeg-kit-free` has NO MP3 encoder.

See `docs/decisions.md` for reasons and `tools/verify_ffmpeg.py` for codec inspection.

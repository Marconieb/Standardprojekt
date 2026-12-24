---
name: playlistsync-build-check
description: Use when changing PlaylistSync Gradle files, dependency versions or Android build settings, or diagnosing build failures.
---

# PlaylistSync build check

1. Read affected Gradle files, the version catalog if present, wrapper properties
   and relevant decisions in docs/decisions.md.
2. Identify the exact compatibility question. Verify uncertain or changed
   versions against current official documentation.
3. Inspect tools/check_deps.py and tools/verify_ffmpeg.py before running them.
   Run only checks relevant to the change; report network or tool failures.
4. Check for the installed JDK and Android SDK. If available, use the project
   wrapper and the narrowest appropriate Gradle task. Follow gradle-run when
   applicable and check that its referenced wrapper actually exists.
5. If the toolchain is unavailable, perform useful static checks and explicitly
   report that compilation and Android tests remain unverified.
6. Record the command, outcome and any unresolved compatibility question.
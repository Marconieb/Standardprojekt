---
name: playlistsync-build-check
description: Use when changing PlaylistSync Gradle files, dependency versions or Android build settings, or diagnosing build failures.
---

# PlaylistSync build check

1. Betroffene Gradle-Dateien, Wrapper und relevante Entscheidungen lesen.
2. JDK und Android SDK prüfen. Bei vorhandener Toolchain
   `python tools/quality_check.py --mode android` aus dem Projektstamm ausführen.
3. Der Lauf umfasst `assembleDebug`, `testDebugUnitTest` und `lintDebug` offline.
   Exit-Code und Berichte auswerten. Eigene Fehler beheben und erneut prüfen.
4. Bei fehlender Toolchain oder bestehenden Fehlern `BLOCKIERT` mit konkretem
   Grund melden. Statische Prüfungen können zusätzlich durchgeführt werden.
5. Nach drei erfolglosen Versuchen Befehle und Fehler dokumentieren.

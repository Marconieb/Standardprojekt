## Ziel

- OnSpot v1.7.0: Nutzerpunkte 2-5 umsetzen, testen und auf GitHub veroeffentlichen

## Erledigt

- Download-Warteschlange persistent, abbrechbar, Retry/Fortsetzen/Leeren, Mehrfachauswahl Suche, Tag-Duplikatpruefung
- Bibliothek sortieren/filtern/durchsuchen, verwaiste Dateien, Playlist-Suche/Mehrfachauswahl/Undo, JSON-Sicherung per SAF
- Wiedergabeposition fortsetzen, Tempo 0.5-2x, Sleep-Timer, Cover-Wisch, MediaSession-Warteschlange, EQ-Presets, Loudness-Normalisierung
- Doku, Version 1.7.0 (versionCode 12), Debug-/Release-APK gebaut, Release-APK auf Emulator gestartet, v1.7.0 veroeffentlicht

## Prüfungen

- quality_check --mode quick: gruen
- quality_check --mode android: gruen (92 Unit-Tests, lintDebug ohne Fehler, 32 Warnungen)
- quality_check --mode ui: gruen (22 Compose-Tests)
- assembleRelease (R8): erfolgreich; app-release.apk auf AVD dev36_default_x86_64_Pixel_2 installiert, gestartet, Suche geoeffnet, keine App-Fehler im Logcat

## Nächster Schritt

- Keine offenen Arbeitsschritte; Freigabe/Feedback zum Release v1.7.0 abwarten

## Offen

- yt-dlp-Direktextraktion ins Zielformat technisch nicht umsetzbar (keine ffmpeg-Binary in Chaquopy/FFmpegKit); Pipeline bleibt yt-dlp + FFmpegKit
- Nicht auf physischer Hardware verifiziert: Bluetooth-Autostart, realer WLAN-/Mobilfunkwechsel, MediaSession in Android Auto/Bluetooth, hoerbare Lautstaerke/Loudness


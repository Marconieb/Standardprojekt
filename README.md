# PlaylistSync (Android) – v1.6.0

Native Android-App (Kotlin + Jetpack Compose): **Offline-Musikplayer** mit
lokaler Bibliothek, editierbaren Playlists und Spotify-ähnlicher Warteschlange.
Spotify und Deezer dienen nur als Metadaten- und Playlist-Link-Quellen;
Musik wird ausschließlich aus dem lokalen Musikordner abgespielt.

![Version](https://img.shields.io/badge/version-1.6.0-2ea44f?style=flat-square)
![Android](https://img.shields.io/badge/Android-10%2B%20(API%2029)-3DDC84?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3-7F52FF?style=flat-square)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material3-4285F4?style=flat-square)

**[APK herunterladen (`app-release.apk`, neueste Version)](https://github.com/Marconieb/Standardprojekt/releases/latest/download/app-release.apk)** · [Alle Releases](https://github.com/Marconieb/Standardprojekt/releases)

<p align="center">
  <img src="docs/assets/home-screen.png" width="300" alt="PlaylistSync – Startbildschirm des Offline-Players">
</p>

## Funktionen

- **Home & Start:** Beim Start öffnet Home, der Musikordner wird automatisch
  gescannt und der zuletzt gespielte Titel automatisch gestartet. Die
  Warteschlange wird dabei aus dem zuletzt gespielten Playlist-Kontext neu
  aufgebaut.
- **Warteschlange:** Aktueller Titel + nächste bis zu 10 Titel, automatisches
  Nachfüllen in 10er-Blöcken. Drag & Drop sortiert, X entfernt, „+“ fügt lokale
  Titel/Downloads an wählbarer Position ein. Änderungen gelten nur für die
  Sitzung und verändern keine Playlist; beim Neustart wird die Warteschlange neu
  erzeugt.
- **Playlists:** Erstellen, umbenennen, löschen, filtern; Songs aus dem lokalen
  Musikordner (inkl. Downloads) hinzufügen, entfernen und per Drag & Drop
  sortieren. Importierte Playlists lassen sich manuell mit ihrer Quelle
  abgleichen. Kein automatischer Abgleich beim App-Start.
- **Suche & Download:** Einzel-Song-Suche über yt-dlp. Ein Suchtreffer kann in
  eine bestehende/neue Playlist oder ohne Playlist in den Musikordner
  heruntergeladen werden. Keine Playlist-/Band-Suche, keine Online-Vorschläge,
  kein Radio, kein Webplayer.
- **Playlist-Link-Import:** Öffentliche Spotify-/Deezer-Playlist-Links einfügen
  oder teilen; die App legt eine editierbare Playlist an und lädt alle Titel
  automatisch herunter.
- **Player:** Media3-Hintergrundwiedergabe mit Benachrichtigung, Seek,
  Shuffle, Wiederholung, 10-Band-Equalizer, Bass und Überblendung. Mini-Player
  ist überall außer im Vollbild-Player sichtbar.
- **Fehlende Dateien:** Kurze Meldung und automatischer Sprung zum nächsten
  Titel – beim Laden und bei Wiedergabefehlern.
- **Musikordner:** Standard `/storage/emulated/0/Music/PlaylistSync` (kein
  Start-Dialog). Ein bestehender SAF-Ordner bleibt aktiv; Wechsel nur in den
  Einstellungen, mit sofortigem Rescan und Erhalt der Playlists. Scan inklusive
  Unterordner und MP3, WAV, FLAC, M4A, AAC, OGG, Opus, WebM.

## Architektur (Kurzfassung)

- **UI:** Kotlin + Jetpack Compose/Material 3, zentrale Zustandsverwaltung in
  `ui/home/HomeViewModel.kt`; Navigation/Shell in `ui/AppRoot.kt`.
- **Player & Warteschlange:** `player/PlaybackController.kt` (Media3
  `MediaController`), `player/PlaybackService.kt`, reine testbare
  Warteschlangenlogik in `player/QueueLogic.kt`, Queue-UI in
  `ui/player/QueueScreen.kt`.
- **Suche/Import/Sync:** `sync/PlaylistSyncManager.kt` (Einzeldownload,
  Playlist-Import, manueller Abgleich), `spotify/SpotifyRepository.kt`
  (öffentliches Embed + anonymer Token + `spclient`, ohne Login/Client-ID/
  Premium), `deezer/DeezerRepository.kt` (öffentliche API ohne Schlüssel),
  `download/YtDlpBridge.kt` + `app/src/main/python/ytdlp_bridge.py`,
  `download/AudioConverter.kt` (FFmpegKit).
- **Speicherung:** `storage/StorageManager.kt` (Standardordner per MediaStore +
  Dateisystem-Fallback, eigener SAF-Ordner rekursiv),
  `storage/AppPlaylistStore.kt` + `storage/AppStoreCodec.kt`
  (`filesDir/playlist_sync_v2.json`, atomar), `storage/LocalLibrary.kt`
  (Dateiscan/Schlüssel). Audiodateien liegen gemeinsam im Musikordner; die
  Playlist-Zuordnung lebt nur in der App.
- **Datenmodelle:** `model/Models.kt` (`Playlist`, `Track`, `TrackMeta`,
  `LastPlayed`, `AppData`, `LibraryTrack`), `model/PlaylistSource.kt`,
  `model/OnlineModels.kt` (inkl. `PlaylistLinkParser`).

## Build und Setup

1. **Voraussetzungen:** Android Studio/Android SDK Platform 36, Build Tools
   35.0.0, JDK 17+, Python 3.14 (Major.Minor muss zum `chaquopy`-Block in
   `PlaylistSync/app/build.gradle.kts` passen; ggf. `version` und
   `buildPython(...)` anpassen).
2. `local.properties` enthält `sdk.dir` und die lokale Release-Signatur
   (Keystore außerhalb des Repos). **Keine Spotify-Zugangsdaten und keine
   Secrets im Quellcode.**
3. Projekt `PlaylistSync/` öffnen oder im Terminal bauen:
   `.\gradlew.bat :app:assembleDebug --offline` (bzw. `:app:assembleRelease`).
4. Prüfungen:
   - `python tools/quality_check.py --mode android` – Debug-Build,
     Unit-Tests und Lint offline.
   - `python tools/quality_check.py --mode quick` – Wiki-, Skill-, Routing-
     und Werkzeugprüfungen.
   - `python tools/quality_check.py --mode ui` – Compose-Gerätetests, falls die
     passende Systemabbildung installiert ist (bleibt gesondert).

## Geprüfte technische Punkte

1. **FFmpeg:** `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9`
   (Maven Central) enthält `libmp3lame`, `flac` und `pcm_s16le`; die
   AudioConverter-Aufrufe nutzen diese Encoder explizit. Lizenz laut POM:
   LGPLv3 (Community-Fork, da das Original ffmpeg-kit eingestellt wurde).
2. **Chaquopy:** 17.2.0 mit Top-Level-`chaquopy {}`-DSL, Python 3.14 und
   gepinntem `yt-dlp==2026.12.12`.
3. **Gradle/AGP/Kotlin/Compose:** AGP 8.13.2, Gradle 8.13, Kotlin 2.3.21,
   Compose BOM 2026.06.01, `compileSdk`/`targetSdk` 36, `minSdk` 29.
4. **Spotify-Playlist-Auslesen ohne API-Login:** Embed-`__NEXT_DATA__` liefert
   Name und die ersten ≤100 Tracks; der anonyme Token öffnet
   `spclient.wg.spotify.com/playlist/v2/playlist/<id>` für die vollständige
   Liste; Metadaten jenseits der ersten 100 kommen lazy über
   `/embed/track/<id>`.
5. **Musikordner:** Standard `Music/PlaylistSync` wird per MediaStore gelesen
   und beschrieben (ergänzt durch Dateisystem-Fallback für Unterordner). Dafür
   fragt die App bei Bedarf `READ_MEDIA_AUDIO` (Android 13+) bzw.
   `READ_EXTERNAL_STORAGE` (Android 10–12) ab. Ein eigener SAF-Ordner wird
   rekursiv über `DocumentFile` gelesen/geschrieben.

## Tests und Verifikation (Stand 25.12.2026)

- `python tools/quality_check.py --mode android`: `:app:assembleDebug`,
  `:app:testDebugUnitTest`, `:app:lintDebug` offline erfolgreich.
- Unit-Tests u. a. für Warteschlangenlogik (`QueueLogicTest`),
  Datencodec (`AppStoreCodecTest`), lokale Bibliothek (`LocalLibraryTest`),
  Playlist-Link-Parser, Metadaten und Equalizer.
- Emulator-Prüfung (API 37): Erststart/Home, Audio-Berechtigung, rekursiver
  Scan, Playlists erstellen/befüllen, Wiedergabe, Warteschlange inkl.
  Nachfüllen/Einfügen/Entfernen/Umsortieren, fehlende Datei mit automatischem
  Sprung (auch bei Fehler während der Wiedergabe), Neustart mit automatischem
  Start des zuletzt gespielten Titels, Mini-Player, SAF-Ordnerwechsel/Reset,
  Einzel-Song-Suche, Download-Ziel-Dialog und Playlist-Link-Import.

## Bekannte Einschränkungen

- **YouTube-Bot-Prüfung:** yt-dlp 2026.12.12 kann Downloads mit „Sign in to
  confirm you're not a bot“ ablehnen (auf dem Emulator beobachtet). Suche und
  Import-Metadaten funktionieren; Downloads können dadurch fehlschlagen, ohne
  dass die App abstürzt. Es werden bewusst keine Cookies/Logins aus der App
  genutzt.
- **Kein Datenmigrationspfad:** Der neue Datenbestand
  (`playlist_sync_v2.json`) übernimmt alte Test-Playlists nicht. Eine bereits
  konfigurierte SAF-Ordner-Einstellung (`root_tree_uri`) bleibt erhalten.
- **Nur lokale Wiedergabe:** Online-Streams, Radio, Empfehlungen und
  automatischer Start-Abgleich sind bewusst entfernt.
- **Undokumentierte Spotify-Webstruktur:** Änderungen an Embed/spclient können
  Anpassungen in `SpotifyRepository.kt` nötig machen; die App zeigt dann eine
  verständliche Fehlermeldung.
- **Formatwechsel:** Bereits heruntergeladene Titel werden bei einem späteren
  Formatwechsel nicht neu konvertiert; das neue Format gilt für neue Downloads.
- **Gerätetests:** Der verwaltete Compose-Gerätetest (`--mode ui`) benötigt das
  passende Systemabbild und bleibt eine gesonderte Prüfung.

## Sicherheit und Datenschutz

Details: `docs/security-review.md`.

- Kein Login/Konto/Server, keine Secrets oder API-Keys in der App.
- Nur HTTPS (`usesCleartextTraffic=false`), kein Backup
  (`allowBackup=false`, `fullBackupContent=false`), R8 im Release-Build.
- Keine exportierten Komponenten außer der Launcher-Activity; der
  Sync-Service ist `exported=false`.
- Release-Signatur über lokalen Keystore in nicht eingecheckter
  `local.properties`.

## Release

- Version `1.6.0` (`versionCode 8`).
- GitHub-Release `v1.6.0`, Titel „PlaylistSync v1.6.0“, Assets
  `app-debug.apk` und `app-release.apk`.

## Nutzungshinweis

Das Herunterladen von Audio über YouTube berührt YouTubes Nutzungsbedingungen
und ggf. Urheberrecht der jeweiligen Inhalte. Die App ist für den privaten,
nicht-kommerziellen Gebrauch der Testgruppe gedacht.

# PlaylistSync (Android) – v1.7.0

Native Android-App (Kotlin + Jetpack Compose): **Offline-Musikplayer** mit
lokaler Bibliothek, editierbaren Playlists und Spotify-ähnlicher Warteschlange.
Spotify und Deezer dienen nur als Metadaten- und Playlist-Link-Quellen;
Musik wird ausschließlich aus dem lokalen Musikordner abgespielt.

![Version](https://img.shields.io/badge/version-1.7.0-2ea44f?style=flat-square)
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
  Nachfüllen in 10er-Blöcken. Kurze Playlists (≤5 Titel, auch ein einzelner
  Titel) laufen endlos, dort sind auch doppelte Einträge erlaubt; sonst wird
  ein bereits enthaltener Titel nicht erneut eingefügt. Drag & Drop sortiert,
  X entfernt, „+“ fügt lokale Titel/Downloads an wählbarer Position ein.
  Änderungen gelten nur für die Sitzung und verändern keine Playlist; beim
  Neustart wird die Warteschlange neu erzeugt. Entfernen bietet eine
  Rückgängig-Snackbar.
- **Playlists & Bibliothek:** Erstellen, umbenennen, löschen, filtern; Songs aus
  dem lokalen Musikordner (inkl. Downloads) hinzufügen, entfernen und per
  Drag & Drop sortieren. Songsuche innerhalb der Playlist, Mehrfachauswahl zum
  Entfernen/Verschieben und Rückgängig-Snackbar beim Entfernen. „Alle Songs“
  lässt sich nach Titel, Interpret, Album, Dauer, Format und Hinzugefügt
  sortieren, durchsuchen und nach Format filtern; verwaiste Dateien werden
  angezeigt und können aufgeräumt werden. In „Alle Songs“ löscht X endgültig
  ohne zusätzliche App-Rückfrage (app-eigene Dateien direkt, fremde über genau
  einen Android-Systemdialog). Importierte Playlists lassen sich manuell mit
  ihrer Quelle abgleichen. Kein automatischer Abgleich beim App-Start.
- **Suche & Download:** Einzel-Song-Suche über yt-dlp mit Mehrfachauswahl. Jeder
  Treffer oder die Auswahl landet in einer bestehenden/neuen Playlist oder ohne
  Playlist im Musikordner. Die Download-Warteschlange übersteht einen
  App-Neustart, zeigt Fortschritt je Titel, ist abbrechbar und bietet
  „Fehlgeschlagene erneut versuchen“, „Fortsetzen“, „Leeren“ und Entfernen.
  Duplikate werden über Dateinamen und die Tags (Titel/Interpret) im
  Musikordner erkannt, auch bei vom PC kopierten Dateien. Importe laden bis zu
  4 Titel parallel mit yt-dlp-Retries und parallelen Fragmenten. Keine
  Playlist-/Band-Suche, keine Online-Vorschläge, kein Radio, kein Webplayer.
- **Sicherung:** Lokale JSON-Sicherung (Playlists, Metadaten, zuletzt
  gespielter Titel inkl. Position) per Android-Dateidialog exportieren und
  importieren; keine Cloud.
- **Download nur über WLAN:** In den Einstellungen aktivierbar; blockiert
  Import, Abgleich und Einzeldownload ohne echte WLAN-Verbindung mit Hinweis
  (Suche bleibt möglich).
- **Playlist-Link-Import:** Öffentliche Spotify-/Deezer-Playlist-Links einfügen
  oder teilen; die App legt eine editierbare Playlist an und lädt alle Titel
  automatisch herunter (parallel, einmaliger Retry, Reihenfolge bleibt erhalten).
- **Player:** Media3-Hintergrundwiedergabe mit Benachrichtigung, Seek, direktem
  Vor/Zurück, Shuffle, Wiederholung, 10-Band-Equalizer (logarithmisch 20 Hz bis
  10 kHz) mit eigenen speicherbaren Presets, Loudness-Normalisierung und
  Bassverstärkung (bis +18 dB auf Low-Shelf 70 Hz + Peak 160 Hz, unabhängig vom
  EQ) sowie echter Zweiphasen-Überblendung mit Fade-in beim Wiederabspielen.
  Wiedergabeposition wird gemerkt und nach App-Neustart fortgesetzt; Tempo
  0,5–2×, Sleep-Timer, Cover-Wisch nach rechts (nächster Titel) und
  MediaSession-Warteschlange für Android Auto/Bluetooth. Play aus
  Benachrichtigung/Sperrbildschirm startet hörbar. Mini-Player ist überall außer
  im Vollbild-Player sichtbar.
- **Bluetooth-Autostart:** In den Einstellungen aktivierbar; nach
  Berechtigungsabfrage (Android 12+) lassen sich gekoppelte Geräte wählen. Die
  App startet automatisch, wenn eines der gewählten Geräte verbindet.
- **Fehlende Dateien:** Kurze Meldung und automatischer Sprung zum nächsten
  Titel – beim Laden und bei Wiedergabefehlern.
- **Musikordner:** Standard `/storage/emulated/0/Music/PlaylistSync` (kein
  Start-Dialog). Ein bestehender SAF-Ordner bleibt aktiv; Wechsel nur in den
  Einstellungen, mit sofortigem Rescan und Erhalt der Playlists. Scan inklusive
  Unterordner und MP3, WAV, FLAC, M4A, AAC, OGG, Opus, WebM. Album-Cover werden
  aus dem Musikordner gelesen (Begleitbild, eingebettetes Cover oder
  MediaStore-Albumart) und beim Download zusätzlich lokal abgelegt/eingebettet.

## Architektur (Kurzfassung)

- **UI:** Kotlin + Jetpack Compose/Material 3, zentrale Zustandsverwaltung in
  `ui/home/HomeViewModel.kt`; Navigation/Shell in `ui/AppRoot.kt`.
- **Player & Warteschlange:** `player/PlaybackController.kt` (Media3
  `MediaController`), `player/PlaybackService.kt`, `player/QueueSessionPlayer.kt`
  (MediaSession-Timeline), reine testbare Warteschlangenlogik in
  `player/QueueLogic.kt`, Queue-UI in `ui/player/QueueScreen.kt`, Equalizer in
  `player/TenBandEqualizer.kt` + `player/EqPresetCodec.kt`.
- **Suche/Import/Sync:** `sync/PlaylistSyncManager.kt` (Einzeldownload,
  Playlist-Import, manueller Abgleich), `sync/DownloadCancelToken.kt`,
  `storage/DownloadQueueStore.kt` + `model/DownloadQueueModels.kt` (persistente
  Warteschlange), `spotify/SpotifyRepository.kt` (öffentliches Embed + anonymer
  Token + `spclient`, ohne Login/Client-ID/Premium), `deezer/DeezerRepository.kt`
  (öffentliche API ohne Schlüssel), `download/YtDlpBridge.kt` +
  `app/src/main/python/ytdlp_bridge.py`, `download/AudioConverter.kt`
  (FFmpegKit).
- **Speicherung:** `storage/StorageManager.kt` (Standardordner per MediaStore +
  Dateisystem-Fallback, eigener SAF-Ordner rekursiv, Cover-Extraktion),
  `storage/AppPlaylistStore.kt` + `storage/AppStoreCodec.kt`
  (`filesDir/playlist_sync_v2.json`, atomar), `storage/LocalLibrary.kt`
  (Dateiscan/Schlüssel), `storage/LibraryLogic.kt` (Filter/Sortierung,
  Duplikate, verwaiste Dateien, Playlist-Mehrfachauswahl),
  `storage/CoverStorage.kt` (lokale Cover/Cache). Audiodateien liegen gemeinsam
  im Musikordner; die Playlist-Zuordnung lebt nur in der App.
- **Regeln/Automatik:** `sync/DownloadPolicy.kt` (reine WLAN-Regel),
  `system/BluetoothAutoStartPolicy.kt` + `BluetoothAutoStart.kt` +
  `BluetoothAutoStartReceiver.kt` (Persistenz, Geräteauswahl, ACL_CONNECTED).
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

## Tests und Verifikation (Stand 28.12.2026)

- `python tools/quality_check.py --mode quick` grün.
- `python tools/quality_check.py --mode android`: `:app:assembleDebug`,
  `:app:testDebugUnitTest` (92 Tests), `:app:lintDebug` offline erfolgreich
  (keine Lint-Fehler; 32 Warnungen, keine Baseline-Datei nötig).
- Unit-Tests u. a. für Warteschlangenlogik inkl. 1-Titel-Loop, kurzer Playlist
  und Duplikatregel (`QueueLogicTest`), Equalizer/Bass/Loudness/eigene Presets
  (`TenBandEqualizerTest`, `TenBandEqSpecTest`, `AudioFxTest`,
  `EqPresetCodecTest`), lokale Bibliothek inkl. Cover-Vorrang, Tag-Duplikaten,
  Filter/Sortierung und verwaisten Dateien (`LocalLibraryTest`,
  `LibraryLogicTest`, `DownloadQueueCodecTest`), Playlist-Mehrfachauswahl
  (`PlaylistEditLogicTest`), WLAN-Regel (`DownloadPolicyTest`),
  Bluetooth-Allowlist (`BluetoothAutoStartPolicyTest`), Datencodec,
  Playlist-Link-Parser und Metadaten.
- `python tools/quality_check.py --mode ui`: 22 Compose-Gerätetests auf dem
  verwalteten Emulator erfolgreich (Smoke-Test je Screen, Löschen,
  Warteschlange, Settings-Schalter, Suche/Mehrfachauswahl,
  Verwaiste-Dateien-Löschen).
- Emulator-Prüfung (API 37, Runden 3–5): Erststart/Home, Audio-Berechtigung,
  rekursiver Scan, Playlists erstellen/befüllen, Wiedergabe, Warteschlange inkl.
  Nachfüllen/Einfügen/Entfernen/Umsortieren, fehlende Datei mit automatischem
  Sprung (auch bei Fehler während der Wiedergabe), Neustart mit automatischem
  Start des zuletzt gespielten Titels, Mini-Player, SAF-Ordnerwechsel/Reset,
  Einzel-Song-Suche, Download-Ziel-Dialog, Playlist-Link-Import,
  Überblendungs-Log und Offline-Suche. Release-R8-APK (v1.7.0) auf dem Emulator
  gebaut, installiert und gestartet.
- **Nicht auf physischer Hardware verifiziert (v1.7.0):** Bluetooth-Autostart
  mit gekoppeltem Gerät, realer WLAN-/Mobilfunkwechsel, MediaSession-
  Warteschlange in Android Auto/Bluetooth sowie hörbare Lautstärke
  (Überblendung/Fade-in/Benachrichtigungs-Play/Loudness-Normalisierung) über
  echte Lautsprecher.

## Bekannte Einschränkungen

- **YouTube-Bot-Prüfung:** yt-dlp 2026.12.12 kann Downloads mit „Sign in to
  confirm you're not a bot“ ablehnen (auf dem Emulator beobachtet). Suche und
  Import-Metadaten funktionieren; Downloads können dadurch fehlschlagen, ohne
  dass die App abstürzt. Es werden bewusst keine Cookies/Logins aus der App
  genutzt.
- **Keine direkte Zielformat-Extraktion durch yt-dlp:** Chaquopy bringt keine
  ausführbare ffmpeg-Binary mit und FFmpegKit liefert nur native Bibliotheken/
  Java-API. Daher lädt yt-dlp den Audio-Stream und FFmpegKit konvertiert ins
  Zielformat (MP3/WAV/FLAC).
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
- Exportiert sind nur die Launcher-Activity, der Playback-Service (für
  Media3/System-Steuerung) und der `BluetoothAutoStartReceiver`
  (`ACTION_ACL_CONNECTED`; prüft Aktivierung, `BLUETOOTH_CONNECT` und
  Geräteauswahl); der Sync-Service ist `exported=false`.
- Bluetooth-Berechtigungen nur für den Autostart: `BLUETOOTH` (bis Android 11)
  und `BLUETOOTH_CONNECT` (ab Android 12).
- Release-Signatur über lokalen Keystore in nicht eingecheckter
  `local.properties`.

## Release

- Version `1.7.0` (`versionCode 12`).
- GitHub-Release `v1.7.0`, Titel „PlaylistSync v1.7.0“, Assets
  `app-debug.apk` und `app-release.apk`.

## Nutzungshinweis

Das Herunterladen von Audio über YouTube berührt YouTubes Nutzungsbedingungen
und ggf. Urheberrecht der jeweiligen Inhalte. Die App ist für den privaten,
nicht-kommerziellen Gebrauch der Testgruppe gedacht.

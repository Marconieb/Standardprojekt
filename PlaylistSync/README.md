# Playlist Sync (Android) – v1.4.0

Native Android-App (Kotlin + Jetpack Compose) mit Spotify-artiger Oberfläche:
**Online hören** (Webplayer mit wechselnden Song-Vorschlägen), **Einzelsongs und
Playlists suchen**, und **für unterwegs speichern** – als MP3/WAV/FLAC oder im
Originalformat in **einem einzigen Musikordner**.

- **Kein Login, kein Server, keine Spotify-Client-ID, kein Premium** (Testversion für Freunde).
- **Online zuerst**: Suche, Vorschläge und Wiedergabe laufen über das Netz;
  gespeicherte Songs funktionieren offline.
- **Duplikatschutz**: Ein bereits vorhandener Song wird nicht erneut heruntergeladen.
- **Playlists in der App**: Alle Songs liegen in einem Ordner; die Playlist-Zuordnung
  wird app-intern gespeichert und als Kartenliste dargestellt.

## Oberfläche

| Bereich | Funktion |
|---|---|
| **Home** | Wechselnde Online-Vorschläge (Hören/Download), deine Playlists als Karten, ausklappbarer Import-Bereich (Spotify-/Deezer-Link, SoundCloud, Format), ausklappbares Protokoll |
| **Suche** | Online-Suche mit Suchverlauf und Filterleiste (Alle / Songs / Playlists / Bands); je Treffer „Hören“ und „Download“ |
| **Bibliothek** | Playlist-Karten mit Update; Löschen erst beim Öffnen der Playlist |
| **Profil (oben links)** | Von links aufploppendes Menü: Einstellungen, Lizenz, Account |
| **Player** | Cover, Seek, Shuffle, Repeat, **Download-Button für den laufenden Song**, 10-Band-EQ + Bass, ein-/ausschaltbare Überblendung (0–10 s) |

**Speicherort:** Beim ersten Start wird automatisch ein eigener App-Musikordner
verwendet – nichts einzurichten. In den Einstellungen kann ein anderer Ordner
gewählt werden.

## Architektur

- **UI:** `ui/AppRoot.kt` (Hülle, Side-Menü, Mini-Player, Bottom-Nav),
  `ui/home/HomeFeedScreen.kt`, `ui/search/SearchScreen.kt`,
  `ui/library/LibraryScreen.kt`, `ui/detail/PlaylistDetailScreen.kt`,
  `ui/player/PlayerScreen.kt`, `ui/profile/ProfileScreen.kt`, `ui/menu/SideMenu.kt`
- **Storage:** `storage/StorageManager.kt` (ein Musikordner),
  `storage/AppPlaylistStore.kt` (Playlists app-intern, `containsSong()` für Duplikate)
- **Sync:** `sync/PlaylistSyncManager.kt` (Spotify/Deezer/SoundCloud/Einzelsong,
  Index nach jedem Song, automatische Wiederholung, Duplikatschutz)
- **Online-Player:** `download/YtDlpBridge.kt` + `python/ytdlp_bridge.py`
  (`get_stream_url`), `player/PlaybackController.kt` (`playOnlineStream`),
  `player/RadioRecommender.kt` (wechselnde Vorschläge mit „gehört“-Historie)
- **Audio:** `player/PlaybackService.kt` (MediaSessionService, Hintergrund),
  `player/AudioFx.kt` (Equalizer + BassBoost an der Audio-Session),
  `download/AudioConverter.kt` (FFmpegKit, ID3-Tags + Cover)

## Setup (Build-Rechner)

1. Android Studio mit Android SDK 36 + JDK 17.
2. Python **3.14** (passend zum `chaquopy`-Block in `app/build.gradle.kts`;
   yt-dlp benötigt ≥ 3.11). Bei abweichender Version `version = "..."` anpassen.
3. `local.properties` enthält `sdk.dir` (Vorlage: `local.properties.example`).
   **Keine Spotify-Zugangsdaten nötig.**
4. `gradlew.bat assembleDebug` oder `assembleRelease` (Signatur optional über
   `release.*` in `local.properties`).

## Prüf-Skripte (ohne Android SDK)

- `python tools/check_deps.py` – Gradle-Koordinaten + AAR-Metadaten
- `python tools/test_playlist.py` – Spotify-Embed/spclient/lazy Metadaten
- `python tools/verify_ffmpeg.py` – FFmpeg-Codecs + 16-KB-Alignment
- `python tools/test_ytdlp.py [playlist_id] [count] [download]` – yt-dlp-Suche/Matcher

## Sicherheit & Datenschutz

- Nur `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`,
  `POST_NOTIFICATIONS`; `usesCleartextTraffic="false"`, `allowBackup="false"`.
- Keine Geheimnisse in der APK; R8-Minifizierung im Release.
- Lokales Profil optional (SHA-256 + Salt), kein Server.

## Nutzungshinweis

Das Herunterladen von Audio über YouTube berührt YouTubes Nutzungsbedingungen
und ggf. Urheberrecht. Die App ist für den privaten, nicht-kommerziellen
Gebrauch der Testgruppe gedacht.

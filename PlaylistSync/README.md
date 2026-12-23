# Playlist Sync (Android)

Native Android-App (Kotlin + Jetpack Compose): Spotify-Playlist-Link einfügen,
Songs werden über YouTube gesucht/heruntergeladen und als MP3/WAV/FLAC (oder
Original ohne Transcoding) in einem frei wählbaren Ordner gespeichert.
Unterstützte Quellen: **Spotify-Playlists**, **Deezer-Playlists**,
**SoundCloud-Links** und **Einzelsong-Suche** ohne Link.
"Aktualisieren" gleicht eine bereits heruntergeladene Playlist erneut mit der
Quelle ab (entfernte Songs löschen, neue laden). Die App ist ein vollwertiger
Musikplayer (Hintergrund-Wiedergabe, Equalizer, Überblendung, Shuffle,
Dauerschleife) mit Bibliothek, Detail-Ansicht und Profil.

**Build-Status:** Debug- und Release-APK werden auf diesem Rechner erfolgreich gebaut
(JDK 17, Android SDK 36) und die App wurde im Android-Emulator (API 37, x86_64)
end-to-end getestet: Speicherort per SAF wählen, 5-Track-Playlist synchronisieren
(2 Songs geladen → MP3 + Index im Ordner), Detail-Ansicht, Einzel-Retry, Update
und Löschen funktionieren. Offen für echte Geräte: Foreground-Service-Notification
und Performance des yt-dlp-Downloads (Emulator-CPU ist kein Maßstab).

## Architektur (Kurzfassung)

- **UI:** Kotlin + Jetpack Compose, App-Huelle `ui/AppRoot.kt` mit Logo-Header,
  Bottom-Navigation (Start/Bibliothek/Profil), Mini-Player und Vollbild-Player
- **Player:** Media3 `PlaybackService` (MediaSessionService, Hintergrund-
  Wiedergabe mit Media-Controls in der Benachrichtigung) + `PlaybackController`
  als UI-Seite (Queue, Seek, Repeat/Dauerschleife, Shuffle, Vor/Zurück)
- **Account:** Profil-Tab mit Sign in with Google (Credential Manager) oder
  lokalem Profil; Google-Anmeldung braucht die Web-Client-ID aus der Google
  Cloud Console (`google.webClientId` in `local.properties`)
- **Spotify:** rein lesender Zugriff auf öffentliche Spotify-Webdaten ohne
  Client-ID/Secret, ohne Login und ohne Premium – Embed-HTML für Name, Cover,
  die ersten ≤100 Tracks und einen anonymen Token, danach `spclient` für die
  **vollständige** Track-Liste beliebiger Länge und lazy `/embed/track/{id}`
  für Metadaten jenseits der ersten 100 (`spotify/SpotifyRepository.kt`)
- **YouTube-Suche & Download:** eingebettetes Python via **Chaquopy**
  (kostenlos/Open Source seit Version 12.0.1) + **yt-dlp** als pip-Paket
  (`app/src/main/python/ytdlp_bridge.py`, aufgerufen von `download/YtDlpBridge.kt`)
- **Format-Konvertierung (MP3/WAV/FLAC):** FFmpegKit-Java-API inkl. ID3-Tags
  (Titel/Album/Band/Album-Artist) und eingebettetem Album-Cover
  (`download/AudioConverter.kt`)
- **Speicherung:** Storage Access Framework, ein Ordner pro Playlist
  (`storage/StorageManager.kt`), Metadaten in `playlist_index.json`
  (`storage/PlaylistIndexStore.kt`)
- **Update-Logik:** `sync/PlaylistSyncManager.kt` vergleicht Spotify-Tracks mit
  dem lokalen Index, löscht entfernte Dateien, lädt neue, speichert den Index
  nach jedem Song (crash-sicher) und wiederholt Fehlschläge automatisch

## Setup

1. **Voraussetzungen auf dem Build-Rechner:**
   - Android Studio mit Android SDK Platform 36 und Build Tools 35.0.0
     (bringt JDK 17+ mit; AGP 8.13.2 benötigt JDK 17).
   - **Python 3.14** (genau die Major.Minor-Version aus dem `chaquopy`-Block in
     `app/build.gradle.kts`). Auf diesem Rechner ist Python 3.14.0 installiert
     (`py -3.14`). Falls auf deinem Rechner eine andere 3.1x-Version installiert
     ist (mind. 3.11, weil yt-dlp das verlangt), passe `version = "3.14"` im
     `chaquopy`-Block an und setze bei Bedarf
     `buildPython("C:/pfad/zu/python.exe")` in denselben Block.
2. `local.properties` wird von Android Studio beim Öffnen mit `sdk.dir`
   befüllt (Vorlage liegt als `local.properties.example`). **Es sind keine
   Spotify-Zugangsdaten einzutragen.**
3. Projektordner in Android Studio öffnen ("Open" → Ordner `PlaylistSync`
   auswählen), Gradle-Sync abwarten. Der **Gradle-Wrapper ist enthalten**
   (Gradle 8.13); Android Studio lädt die Distribution automatisch herunter.
   Alternativ im Terminal `gradlew.bat assembleDebug` (dann muss `JAVA_HOME` auf
   ein JDK 17+ zeigen).
4. App auf einem echten Gerät starten (Emulator hat i. d. R. kein Internet-/
   Speicher-Setup, das SAF realistisch testet) und beim ersten Start einen
   Speicherort auswählen.

## Was geprüft wurde (Stand: Dezember 2026)

Die ursprünglich in der README als "Unsicherheiten" markierten Punkte wurden
technisch geprüft und die Build-Dateien entsprechend korrigiert:

1. **FFmpeg-Bibliothek:** Die ursprüngliche Koordinate
   `dev.ffmpegkit-maintained:ffmpeg-kit-free:6.1.2` existiert so nicht (die
   `ffmpeg-kit-free`-Reihe endet bei 6.0.4) und enthält **keinen MP3-Encoder**
   (kein `libmp3lame` in `libavcodec.so`), womit MP3-Ausgabe fehlgeschlagen
   wäre. Eingetragen ist jetzt `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9`
   (Maven Central). Geprüft im AAR: gleiche Java-API
   (`com.arthenica.ffmpegkit.FFmpegKit`, `ReturnCode`), `libmp3lame`, `flac`
   und `pcm_s16le` enthalten, ABIs `arm64-v8a` + `x86_64`, `minSdk 24`,
   16-KB-Page-Alignment, Abhängigkeit `com.arthenica:smart-exception-java:0.2.1`
   (Maven Central). Lizenz laut POM: LGPLv3. Es ist ein Community-Fork eines
   Drittanbieters (Jokobee) – das Original `ffmpeg-kit` wurde im April 2025
   eingestellt. Die Encoder werden in `AudioConverter.kt` explizit angegeben
   (`libmp3lame`, `pcm_s16le`, `flac`).
2. **Chaquopy:** Version 16.0.0 unterstützte nur AGP 7.0–8.8 und wäre mit dem
   Projekt (AGP 8.9) gescheitert. Aktualisiert auf **17.2.0** (unterstützt
   AGP 7.3–9.5, Python 3.10–3.15). Der alte Block `android.defaultConfig.python {}`
   ist deprecated und in Kotlin-DSL nicht mehr gültig; verwendet wird der
   aktuelle Top-Level-Block `chaquopy { defaultConfig { version = ...; pip { ... } } }`.
   Python ist auf **3.14** gesetzt (passend zum lokal installierten Python und
   ausreichend für das aktuelle yt-dlp, das Python ≥ 3.11 verlangt). Chaquopy 17
   installiert per `pip --only-binary`; `yt-dlp` liegt als reines
   Python-Wheel (`py3-none-any`) vor. Falls der Sync trotzdem am pip-Schritt
   scheitert, kann man im `pip`-Block `options("--no-deps")` vor
   `install("yt-dlp")` setzen.
3. **Gradle/AGP/Kotlin/Compose:** Die Versionen wurden auf eine geprüfte,
   zueinander passende Kombination gestellt:
   - Android Gradle Plugin **8.13.2** (max. API 36.1, benötigt Gradle 8.13 und
     JDK 17, unterstützt Kotlin 2.3),
   - Kotlin + Compose-Compiler-Plugin **2.3.21**,
   - Gradle **8.13** (Wrapper erstmals hinzugefügt: `gradlew`, `gradlew.bat`,
     `gradle/wrapper/`),
   - Compose BOM **2026.06.01** (Compose 1.11.4, Material3 1.4.0),
     `activity-compose` 1.12.4, `lifecycle-*` 2.10.0, `compileSdk`/`targetSdk` 36.

   Die AAR-Metadaten der AndroidX-Bibliotheken wurden geprüft: Compose 1.11.4
   braucht `minCompileSdk 35`/AGP 8.6.0, `activity` 1.12.4 braucht
   `compileSdk 36`/AGP 8.9.1. Neuere Compose-Versionen (1.12.x) verlangen
   `compileSdk 37` + AGP 9.1 – deshalb bewusst die ältere, dazu passende BOM.
   Die `plugins {}`-Blöcke stehen ganz oben in beiden `.gradle.kts`-Dateien,
   und das veraltete `android.kotlinOptions` wurde durch
   `kotlin { compilerOptions { jvmTarget = 17 } }` ersetzt.
4. **Spotify-Playlist-Auslesen (ohne API, ohne Premium, kein 100er-Limit):**
   Die offizielle Web API wurde bewusst **nicht** verwendet: Im Personal-Tier
   verlangt sie ein Premium-Abo des App-Besitzers (live getestet: Token `200`,
   Playlist-Endpunkte `403 Active premium subscription required for the owner
   of the app`). `spotify/SpotifyRepository.kt` liest stattdessen:
   - `open.spotify.com/embed/playlist/<id>` → `__NEXT_DATA__` mit Playlistname,
     den ersten ≤100 Tracks (`uri`, `title`, `subtitle`, `duration`) und einem
     anonymen Access-Token,
   - `spclient.wg.spotify.com/playlist/v2/playlist/<id>` mit diesem Token →
     `contents.items[].uri` für **alle** Tracks (live geprüft mit Playlists zu
     150, 1001 und 1039 Tracks),
   - `open.spotify.com/embed/track/<id>` → Titel, Interpreten und Dauer für
     Tracks jenseits der ersten 100, **lazy** erst beim Verarbeiten neuer Songs
     (bereits gespeicherte Tracks kosten keine Anfrage).

   Fällt die erweiterte Liste aus, wird auf die ersten 100 Embed-Tracks
   zurückgefallen und das im Status-Log gemeldet. Erkannt werden normale Links,
   `intl-de`-URLs, `embed`-URLs, `spotify:playlist:`-URIs und nackte IDs;
   `spotify.link`-Kurzlinks werden nicht aufgelöst.
5. **yt-dlp zur Laufzeit:** Der Build-Schritt (pip install) ist rein Python.
   Achtung Laufzeit: Aktuelles yt-dlp (2026.12.12) empfiehlt für **vollständige**
   YouTube-Unterstützung das Paket `yt-dlp-ejs` plus eine JavaScript-Laufzeit
   (Deno, Node.js, Bun oder QuickJS). Beides ist hier nicht enthalten; viele
   Videos funktionieren trotzdem, bei manchen kann die Formatliste eingeschränkt
   sein oder der Download scheitern. Ein `ffmpeg`-Binary braucht yt-dlp hier
   nicht (es lädt nur eine Audiospur herunter; konvertiert wird per FFmpegKit).
   Bei Problemen zuerst `adb logcat` prüfen (yt-dlp/Chaquopy schreiben dorthin).

## Weitere bekannte Einschränkungen (Laufzeit)

- **Undocumented Struktur:** Spotifys HTML-/JSON-Struktur (Embed `__NEXT_DATA__`
  und `spclient`) kann sich ändern. Dann müssen die Pfade in
  `spotify/SpotifyRepository.kt` angepasst werden (die App zeigt eine
  verständliche Fehlermeldung; `python tools/test_playlist.py` prüft die
  Schnittstellen live).
- Ein späterer **Formatwechsel** (z. B. MP3 → FLAC) konvertiert bereits
  heruntergeladene Titel nicht neu; das neue Format greift nur für neue
  Downloads.
- Wird eine Playlist auf Spotify **umbenannt**, wird beim Aktualisieren ein
  neuer Ordner angelegt und die bestehende Zuordnung geht verloren.
- Der **prozentuale Download-Fortschritt** innerhalb eines Songs wird noch
  nicht angezeigt; der Balken zeigt die Anzahl abgeschlossener Songs, das Log
  die Phase je Song (wird gesucht / geladen / konvertiert / fertig /
  fehlgeschlagen).
- Bei Fehlern im Konvertierungs-/Schreibpfad können temporäre Dateien in
  `cacheDir/download_tmp` liegen bleiben.
- Android 15+ begrenzt `dataSync`-Foreground-Services auf 6 Stunden je 24
  Stunden – extrem große Playlists (> mehrere hundert Songs) können den Sync
  daher über mehrere Läufe (Update-Button versucht Fehlendes erneut) verteilen.
- Der Release-Build (R8) und der Foreground-Service wurden ohne echte
  Build-/Geräteumgebung erstellt – erster echter Nachweis ist der Build in
  Android Studio.

## Bewusste Vereinfachungen (für diese erste Testversion)

- Kein automatischer Suchtreffer-Vorschau-Dialog: Der wahrscheinlich beste
  YouTube-Treffer wird automatisch gewählt (Titel-/Dauer-Abgleich, siehe
  `download/MatchScorer.kt`). Der Matcher wurde live gegen echte YouTube-Suchen
  getestet (8/8 Tracks korrekt zugeordnet, `tools/test_ytdlp.py`).
- `applicationId`/`namespace` ist aktuell `com.example.playlistsync` –
  vor einer Play-Store-Veröffentlichung ändern.
- Kein separater Einstellungs-Screen: Standardformat (Chips) und Speicherort
  werden direkt auf dem Hauptscreen gesetzt und gemerkt.

## Sicherheit & Datenschutz

Details und Abdeckung: `docs/security-review.md` (Security-Review mit `app-security-review`).

- **Minimale Berechtigungen:** nur `INTERNET`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC` und `POST_NOTIFICATIONS` (optional, nur für die
  Fortschritts-Benachrichtigung).
- **Keine Geheimnisse in der App:** kein Spotify-Login, keine Client-ID/Secret,
  kein API-Key. Das anonyme Spotify-Token lebt nur im Speicher.
- **Nur HTTPS:** `android:usesCleartextTraffic="false"`.
- **Kein Backup:** `android:allowBackup="false"` + `fullBackupContent="false"` –
  heruntergeladene Inhalte und Einstellungen wandern nicht in Cloud-Backups.
- **Keine Logs mit Nutzerdaten**, keine exportierten Komponenten außer der
  Launcher-Activity (Service `exported=false`).
- **Release gehärtet:** R8 mit Shrinking/Obfuskation (`isMinifyEnabled = true`,
  Keep-Regeln für Gson-Modelle in `app/proguard-rules.pro`).

## Prüf-Skripte (ohne Android SDK)

- `python tools/check_deps.py` – alle Gradle-Koordinaten + AAR-Metadaten
- `python tools/test_playlist.py` – Spotify-Embed/spclient/lazy Track-Metadaten
- `python tools/verify_ffmpeg.py` – FFmpeg-Codecs + 16-KB-Alignment im AAR
- `python tools/test_ytdlp.py [playlist_id] [count] [download]` – echte
  yt-dlp-Suche, Matcher-Bewertung und optional Audio-Download gegen YouTube

## Nutzungshinweis

Das Herunterladen von Audio über YouTube berührt YouTubes Nutzungsbedingungen
und ggf. Urheberrecht der jeweiligen Inhalte. Die App ist für den privaten,
nicht-kommerziellen Gebrauch der Testgruppe gedacht.

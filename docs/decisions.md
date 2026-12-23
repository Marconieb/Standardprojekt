# Entscheidungen & verifizierte Fakten (Stand: Dezember 2026)

## Build-Konfiguration
- AGP `8.13.2` (max. API 36.1, Gradle 8.13, JDK 17, R8 8.13.19 → Kotlin 2.3) +
  Kotlin `2.3.21` + Compose-Compiler `2.3.21` + Gradle-Wrapper `8.13`.
- Compose BOM `2026.06.01` (UI 1.11.4, material3 1.4.0): `minCompileSdk 35`, `minAGP 8.6.0`.
  Compose 1.12.x verlangt `compileSdk 37` + AGP 9.1+ → bewusst nicht gewählt.
- `activity-compose 1.12.4`: `minCompileSdk 36`, `minAGP 8.9.1`;
  `lifecycle-* 2.10.0`: `minCompileSdk 35`, `minAGP 8.6.0`.
- Chaquopy `17.2.0` (AGP 7.3–9.5, Python 3.10–3.15, Top-Level-`chaquopy {}`-DSL).
  Python `3.14` (lokal `py -3.14`, `buildPython` muss Major.Minor matchen); yt-dlp `>=3.11`, reines Python-Wheel.
- FFmpeg `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9` (Maven Central):
  `libmp3lame`, `flac`, `pcm_s16le`, `com.arthenica.ffmpegkit.*`, 16-KB-Alignment, `minSdk 24`, LGPLv3.
  `ffmpeg-kit-free:6.0.4` hat **keinen** MP3-Encoder; `6.1.2` existiert nicht.
- Kein JDK / kein Android SDK / kein Gradle auf diesem Rechner → kein echter Build/Sync hier.

## Spotify-Quelle (Entscheidung des Nutzers)
- **Keine** offizielle Web API, **keine** Client-ID/Secret, **kein** Premium, **kein** Login.
- Grund: Personal-Tier verlangt Premium für den *App-Besitzer* (live: Token 200, Endpunkte 403
  „Active premium subscription required for the owner of the app“); der Nutzer will das nicht.
- Umsetzung: öffentliches Embed-HTML + anonymer, serverseitig ausgelieferter Token +
  `spclient.wg.spotify.com/playlist/v2/playlist/{id}` für die **vollständige** Track-Liste
  (kein 100er-Limit mehr), Metadaten für Tracks >100 lazy über `/embed/track/{id}`.
- Nicht verwendet: `open.spotify.com/get_access_token` (403/Policy-Fehler),
  `api-partner.spotify.com` mit TOTP/Client-Token-Impersonation (Policy-Umgehung, nicht wartbar).
- Automatischer Abgleich beim App-Start ist **nicht** umzusetzen (Fehler in der ursprünglichen .docx-Spezifikation).

## Weitere Beschlüsse
- `local.properties` enthält nur `sdk.dir` (Android Studio ergänzt es); keine Secrets in der APK.
- Status/Fortschritt (Screen 2 der Spezifikation) wird umgesetzt: Gesamtfortschrittsbalken,
  aktueller Song, scrollbares Log je Song-Phase.
- Vorläufig offen: `youtube_id` in `playlist_index.json`, Buttons „Öffnen“/„Löschen“,
  Einbindung von `yt-dlp-ejs` + JS-Runtime für vollständige YouTube-Unterstützung.

## Agent-Setup (Dezember 2026)
- 8 Skills aus dem Internet (android/skills, chrisbanes/skills) + 4 Projekt-Skills
  (`fast-workflow`, `playlistsync-build-check`, `playlistsync-spotify-embed`, `jarvis-voice`).
- `.opencode/opencode.json`: Commands `/deps`, `/playlist`, `/verify`, `/talk`.
- Automatischer Modell-Fallback: `mino29/opencode-model-fallback` (OpenCode V2,
  global unter `~/.config/opencode/plugins/`), Chain aller 10 kostenlosen
  `opencode/*`-Modelle in `~/.config/opencode/model-fallback.json`. Deckt auch
  den nicht-retrybaren Free-Tier-Quota-Fehler `provider.quota` über das
  Event-Stream-Format ab (Switch + Resume derselben Turn).
- Jarvis-Sprachmodus: Skill `jarvis-voice` (adaptiert von `globalcaos/jarvis-voice`
  für Windows SAPI de-DE; TTS „Microsoft Hedda Desktop“, STT
  „MS-1031-80-DESK“). Skripte `jarvis.ps1`, `jarvis-listen.ps1` live getestet.
- STT-Upgrade (Option 3): `faster-whisper 1.2.1` + Modell `base` int8 CPU,
  `tools/jarvis_stt.py` (NumPy-Array statt `av.decode_audio` wegen API-Konflikt),
  `tools/jarvis_record.py` (WinMM/waveIn). Erkannte „Kannst du mich hören?“
  exakt, wo SAPI nur „Mir“ hörte. `JARVIS_STT_MODEL=small` für mehr Genauigkeit.
- **Modell-Routing nach Aufwand:** Schnellstes freies Modell
  `opencode/nemotron-3.5-lightning-free` für Antworten, `/talk`, einfache
  Aufgaben und Skript-Commands (`build`, `jarvis`, `runner`, `steps: 3–6`);
  stärkere/langsamer Modelle für rechenintensive Arbeit (`heavy`:
  `subq-savant-1.4-free`, `general`: `muse-ember-1.1-free`, `reviewer`:
  `deepseek-v4.1-flash-free`, `/deep`). Rollen-Skills `delegation`,
  `orchestrate`, `lead-task`, `implement-with-subagents`, `to-plan`, `sharpen`
  aus `chrisbanes/skills` installiert. Fallback-Plugin mit
  `restoreChainHeadOnNewPrompt: false`, damit Agent-/Command-Modelle nicht
  überschrieben werden.

## Quellen
- https://chaquo.com/chaquopy/doc/current/android.html · versions.html · changelog.html
- https://developer.android.com/build/releases/agp-8-13-0-release-notes · https://kotlinlang.org/docs/gradle-configure-project.html
- https://developer.android.com/build/kotlin-support
- https://developer.spotify.com/personal/documentation/web-api/concepts/access-tiers.md
- https://opencode.ai/docs/skills/ · https://opencode.ai/docs/config/
- https://developer.android.com/tools/agents/android-skills · https://github.com/android/skills · https://github.com/chrisbanes/skills

## Statischer Code-Review PlaylistSync (Dezember 2026)
- `packaging.resources.excludes` darf **nicht** `META-INF/*` pauschal ausschließen: damit verschwindet auch `META-INF/services/kotlinx.coroutines.internal.MainDispatcherFactory` und `Dispatchers.Main` stürzt zur Laufzeit ab. Nur Lizenz-/Metadaten-Dateien ausschließen.
- `abiFilters` = `arm64-v8a` + `x86_64` (Emulator); ffmpeg-kit-audio 8.1.9 enthält beide ABIs (im AAR verifiziert), Chaquopy unterstützt beide.
- SAF-Dateizugriffe (`listPlaylistFolders`, `PlaylistIndexStore.load`, `persistTreeUri`) laufen im `HomeViewModel` auf `Dispatchers.IO`, nie auf dem Main-Thread.
- `newIds.distinct()` vor dem Download: Embed-Fallback kann Duplikate liefern.
- Dateinamen werden auf 120 Zeichen begrenzt; bei Kollision wird die Track-ID angehängt, damit ein Song einen anderen nicht überschreibt.
- `ytdlp_bridge.py` castet `duration` auf `int` (Gson erwartet `Int?`, yt-dlp liefert teils Float).

## Vollendung PlaylistSync (Dezember 2026)
- Detail-Screen (Spec Screen 3): lokale Songs, Abgleich mit Spotify (ok/fehlend/veraltet), Einzel-Retry via `PlaylistSyncManager.syncSingleTrack`, L?schen mit Best?tigungsdialog.
- **Sicherheitsregel gegen Datenverlust:** Bei `limitedToEmbed` (spclient ausgefallen, nur <=100 Tracks lesbar) wird die L?schphase ?bersprungen und im Detail kein Vergleich angezeigt - sonst w?rde ein tempor?rer Spotify-Ausfall alle Songs jenseits der ersten 100 l?schen.
- Foreground-Service (`SyncForegroundService`, `dataSync`) h?lt lange Syncs am Leben; POST_NOTIFICATIONS optional.
- `youtube_id` wird im Playlist-Index gespeichert (Spec-Datenmodell).
- Matcher: Kern-Titel-Variante bei Suffix-Zus?tzen (Remastered/Soundtrack) mitbewerten - live 8/8 zugeordnet.
- Sicherheit: min. Permissions (ACCESS_NETWORK_STATE entfernt), `allowBackup=false`, `usesCleartextTraffic=false`, R8 im Release mit Gson-Keep-Regeln.
- Design: `safeDrawingPadding` (edge-to-edge), Dynamic Color ab Android 12, Adaptive Icon, Material-Icons, Compose-Animationen (Statuspanel/Progress/Listen).
- Live-Tests: `tools/test_ytdlp.py` f?hrt die echte Python-Bridge gegen YouTube aus (Suche, Int-Cast, Matching, Download).

## Echter Build + Emulator-Test (Dezember 2026)
- Build-Umgebung vorhanden: JDK 17 (Eclipse Adoptium) + Android SDK 36 + Android Studio. `gradlew assembleDebug` und `assembleRelease` (R8, Lint-Vital) laufen gruen; Release-APK 88,5 MB, Gson-Klassen per Keep-Regeln erhalten.
- Emulator (API 37, x86_64, WHPX) komplett getestet: SAF-Speicherort (persistiert), Spotify-Reader (mit Retry bei 504), YouTube-Suche/Download/MP3-Konvertierung/SAF-Schreiben/Index, Detail-Ansicht (2 lokal/3 fehlen), Einzel-Retry, inkrementelles Update (nur fehlende Tracks), Loeschen (Ordner endgueltig entfernt).
- Spotify-Gateway liefert im Emulator sporadisch HTTP 504 -> `httpGet` wiederholt 5xx bis zu 3x mit Backoff.
- yt-dlp-Suche: `extract_flat: in_playlist` liefert id/title/duration von der Suchseite (live geprueft) -> ~5x schneller als volle Extraktion aller Kandidaten, Matching unveraendert 3/3.
- versionName auf 1.0.0 gesetzt.
- Offen (nur auf echtem Geraet pruefbar): Notification des Foreground-Service, Download-Geschwindigkeit ohne Emulator-Bremse.

## Design- und Security-Skills (Dezember 2026)
- `apple-design` (npx skills add dickwu/apple-design-skill, installiert unter `.agents/skills`) und `app-security-review` (vom Desktop nach `.opencode/skills/app-security-review` verschoben) sind aktiv.
- UI nach Apple-HIG-Fundamentals auf Material 3 uebertragen: klare Hierarchie (Titel + Untertitel, Sektionen), korrekte deutsche Umlaute, destruktive Aktion (Loeschen) in Fehlerfarbe mit Bestaetigungsdialog, einladender Empty State, Zurueck als IconButton mit contentDescription, einheitliche Abstaende.
- Sicherheit: yt-dlp versionsgepinnt, HTTPS im HTTP-Client erzwungen, `docs/security-review.md` mit Pruefbereichen/Befunden angelegt.

## Release-Signatur (Dezember 2026)
- Eigener Release-Keystore: `C:\Users\marco\.android\keystores\playlistsync-release.jks` (Alias `playlistsync`, RSA 4096, 10000 Tage). Passwort in `keystore-info.txt` daneben - NICHT im Repo.
- Signing-Werte kommen aus `local.properties` (gitignored); ohne sie bleibt die Release-APK unsigniert.
- `app-release.apk` (88,5 MB, R8, v2-Signatur verifiziert) und `app-debug.apk` liegen im GitHub-Release v1.0.0.
- WICHTIG: Keystore + Passwort sichern - ohne sie sind keine App-Updates moeglich.

## Komplettes Redesign im Apple-Website-Stil (Dezember 2026)
- Palette von apple.com: Light Weiss/#F5F5F7-Flaechen/#1D1D1F-Text/#0071E3-Akzent, Dark echtes Schwarz/#1D1D1F/#F5F5F7/#2997FF (kein Dynamic Color mehr).
- Grosse zentrierte Titel (displaySmall 40sp), zentrierte Sektions-Ueberschriften mit Subline und Divider nach jeder Ueberschrift und zwischen den Funktionen.
- Eigene Komponenten (`ui/theme/Components.kt`): `AppleButton` (Pill, Press-Scale via `collectIsPressedAsState` + Spring zusaetzlich zum Ripple), `AppleSectionHeader`.
- Scroll-Effekt: Hero-Titel kollabiert beim Scrollen (alpha/translation/scale via `graphicsLayer` + `derivedStateOf` auf `LazyListState`).
- Kleine Animationen: `animateContentSize` am Status-Panel, `animateItem` in Listen, animierter Fortschritt.
- Hell- und Dunkelmodus im Emulator verifiziert (API 37).

## Cover, Metadaten und UI-Feinschliff (Dezember 2026)
- Audio-Dateien bekommen beim Konvertieren ID3-Tags (Titel/Interpret) und ein eingebettetes Cover (MP3/FLAC). Cover-Quelle: YouTube-Thumbnail `https://i.ytimg.com/vi/<videoId>/hqdefault.jpg` (Spotify liefert pro Track kein Cover im Embed). WAV bleibt ohne Tags/Cover (uneinheitlich unterstuetzt).
- `IndexedTrack.coverUrl` speichert die Cover-URL; Detail-Liste zeigt Thumbnails mit In-Memory-LruCache (`CoverThumb`), Platzhalter fuer Alt-Eintraege.
- Datum wird menschenlesbar angezeigt ("23.12.2026, 19:16 Uhr"), Playlist-Karten haben die Buttons wieder rechts neben dem Namen, Hero-Titel fetter (42sp Bold), Format-Chip in Apple-Blau mit kontrastreicher Schrift.
- **Bugfix:** Die Playlist-Link-Regex akzeptiert nur noch exakt 22 Base62-Zeichen mit Lookahead - bei doppelt eingefuegtem Link wurde vorher eine ungueltige ID ("...H4nhttps") extrahiert. Zusaetzlich ein Clear-Button im Link-Feld.
- Emulator-verifiziert: MP3 mit ID3-Header, TIT2/TPE1 und APIC-JPEG (Offset 116), Detail-Ansicht mit Cover und lesbarem Datum.

## In-App-Wiedergabe, Abbrechen, crash-sicherer Index und volle Tags (Dezember 2026)
- Detail-Ansicht spielt lokale Songs ab (Media3 ExoPlayer 1.11.2, Play/Stopp pro Zeile, Player wird beim Verlassen freigegeben).
- Sync-Abbruch: Cancel-Button im Status-Panel (`cancelSync`), Foreground-Service wird gestoppt.
- **Crash-sicherer Index:** Der Index wird nach JEDEM erfolgreichen Song gespeichert; beim App-Schlie?en gehen fertige Songs nicht mehr verloren (vorher wurden sie erneut geladen). Zusaetzlich wird im finally immer gespeichert.
- Kollisions-Check nutzt jetzt das Dateinamen-Set des Index: verwaiste Dateien (abgebrochener Lauf) werden ueberschrieben statt dupliziert; nur echte Kollisionen mit anderen Index-Eintraegen bekommen ein ID-Suffix.
- ID3-Tags vollstaendig und kompatibel: Titel (TIT2), Album = Playlistname (TALB), Band (TPE1), Album-Artist (TPE2), Cover (APIC) - ID3v2.3 fuer MP3, Vorbis-Comments fuer FLAC. Cover ist das echte Spotify-Album-Cover via oEmbed (`thumbnail_url`), Fallback YouTube-Thumbnail.
- Emulator-verifiziert an einer echten Datei: ID3v2.3, alle fuenf Frames, 300x300-Cover.

## Share-Intent, Filter und Feinschliff (Dezember 2026)
- Spotify-Link kann aus anderen Apps geteilt werden (ACTION_SEND text/plain, launchMode singleTop, onNewIntent) - der Link landet automatisch im Eingabefeld.
- Filterfeld ueber der Playlist-Liste; Prozentanzeige im Fortschritt; letzter Sync-Zeitpunkt je Playlist-Karte.
- In-App-Playback (Media3) und Mehrfach-Verbesserungen siehe vorheriger Abschnitt.

## Umbau zum Musikplayer mit Tabs und Account-Schicht (Dezember 2026)
- Neue App-Struktur: Logo-Header statt Ueberschrift, Bottom-Navigation (Start/Bibliothek/Profil), Mini-Player ueber der Navigation, Vollbild-Player als Overlay.
- Player: `PlaybackController` (Media3 ExoPlayer) als Application-Singleton in `PlaylistSyncApp`; Queue, Prev/Next (mit 3s-Regel), Seek, Repeat (aus/alle/einer = Dauerschleife), Shuffle, Position-Ticker.
- Bibliothek: alle heruntergeladenen Playlists mit Cover, Filter und Aktionen; Start-Tab nur noch Formular + Status.
- Playlist-Cover: `PlaylistIndex.coverUrl` (Spotify-CDN beim Download) mit Fallback auf das erste Track-Cover.
- Account: Credential Manager (androidx.credentials 1.6.0 + googleid 1.2.1) fuer Sign in with Google - braucht die Web-Client-ID im Google-Cloud-Projekt des Nutzers (`google.webClientId` in local.properties); ohne sie lokales Profil als Fallback.
- material-icons-extended fuer Player-Icons (R8 entfernt Ungenutztes).
- Emulator-verifiziert: Tabs, Bibliothek mit Cover, Profil-Screen, Player (spielt, Seekbar laeuft, RepeatOne).

## Hintergrund-Wiedergabe (Dezember 2026)
- `PlaybackService : MediaSessionService` (media3-session 1.11.2) im eigenen Prozess der App; `PlaybackController` verbindet sich als `MediaController` (SessionToken, buildAsync, ContextCompat.getMainExecutor statt guava).
- Media-Controls in Benachrichtigung/Sperrbildschirm kommen automatisch von Media3; `FOREGROUND_SERVICE_MEDIA_PLAYBACK` + `foregroundServiceType="mediaPlayback"`, Service `exported=true` mit MediaSessionService-Intent-Filter.
- Emulator-verifiziert: nach HOME-Taste `state=PLAYING`, Notification mit Cover/Titel/Prev/Pause/Next/Seek.
- Wichtig: repeatMode nur ONE an den Player geben (er hat genau ein MediaItem; REPEAT_MODE_ALL wuerde denselben Song wiederholen) - die Listen-Wiederholung macht der Controller selbst.

## Audio-Qualitaet, Equalizer, Ueberblendung, Uebergangs-Design (Dezember 2026)
- Audio-Qualitaet: YouTube liefert max. Opus ~160 kbps (itag 251) bzw. AAC 128k - bessere Quellen (Spotify/Deezer/Apple Music) sind DRM-geschuetzt und werden bewusst NICHT unterstuetzt. Format-Selektion jetzt `bestaudio[acodec=opus]/bestaudio/best`; neue Option "Original" speichert die Quelle unveraendert (`-c:a copy`, nur Tags) statt Lossy-nach-Lossy zu transkodieren.
- Equalizer + BassBoost: `AudioFx` (android.media.audiofx) haengt an ExoPlayers Audio-Session (`onAudioSessionIdChanged` im PlaybackService); UI steuert Presets/Bass, Persistenz in Prefs.
- Ueberblendung zwischen Songs: einstellbar 0-10 s (`fade_seconds`), Fade-out am Ende/Fade-in am Anfang ueber 100-ms-Volume-Ticker im PlaybackController.
- Download: `concurrent_fragment_downloads` 4 -> 8.
- Design-Uebergaenge: Tab-Wechsel per AnimatedContent (Fade), Detail-Ansicht als Vollbild-Overlay mit Slide von rechts, Player-Overlay bleibt Slide von unten.
- Emulator-verifiziert: Einstellungen (Fade-Slider, Equalizer-Switch, System-Presets, Bass).

## Weitere Musikquellen und Einzelsong-Suche (Dezember 2026)
- Quellen-Abstraktion: `PlaylistSource`-Interface + gemeinsames `PlaylistRef`-Modell; `SpotifyRepository` und neues `DeezerRepository` (offene api.deezer.com, ohne Auth, Pagination ueber tracks.next) implementieren es. `PlaylistIndex.source` merkt sich die Quelle (nullable wegen Gson/Altdateien).
- **SoundCloud** ueber yt-dlp-Direktlinks: `probe_url` in der Bridge liefert Titel/Interpret/Dauer/Thumbnail, Download ohne YouTube-Matching in die Playlist "SoundCloud".
- **Einzelsong-Suche** ohne Link: Titel/Interpret eingeben, 8 YouTube-Treffer mit Cover/Dauer, "Laden" speichert in "Einzelne Songs".
- Optik naeher an Spotify: gruener Akzent (#1DB954, onPrimary schwarz), Spotify-Schwarz im Dark Mode, Playlist-Cover gross im Detail-Header mit rundem Play-Button.
- Emulator-verifiziert: Einzelsong-Suche + Download, Deezer-Playlist (2 Songs), SoundCloud-Track (m4a).
- Gson-Falle (wichtig): Gson ruft Kotlin-Konstruktoren nicht auf; fehlende Felder alter JSONs sind null, nicht der Kotlin-Default -> nullable Felder + `?: default`.

## Konto mit E-Mail-Kontrolle und Playlist-Auswahl (Dezember 2026)
- Lokales Konto: E-Mail-Format wird per Regex geprueft, Passwort (min. 6 Zeichen) nur als SHA-256-Hash mit zufaelligem 16-Byte-Salt in Prefs gespeichert; "Anmelden"/"Konto erstellen" im Profil-Tab, Google-Login bleibt zusaetzlich. Kein Server.
- Playlist-Auswahlfeld auf der Startseite (Spotify-Stil): Dialog mit Cover, Name und Songzahl; Auswahl oeffnet die Detail-Ansicht.
- Emulator-verifiziert: ungueltige E-Mail zeigt Fehlermeldung, Konto "test@example.com" wird angelegt und angemeldet, Auswahl oeffnet die Playlist.

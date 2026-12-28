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
- Code-Graph (`tools/code_graph.py`, Skill `code-graph`, Command `/graph`):
  Stdlib-Index aller Kotlin-/Python-Symbole mit Import-/Referenzkanten;
  Abfrage liefert Definition, referenzierende Dateien, Tests und Impact in
  einem Befehl (~0,1 s statt mehrerer grep-/Lese-Runden). Generierte
  Artefakte `tools/code-graph.json` + `docs/code-graph.md` mitfuehren,
  `--check` prueft die Frische. Laeuft automatisch mit: Plugin
  `.opencode/plugins/code-graph-autorebuild.js` baut nach jeder
  `.kt`/`.py`-Aenderung (edit/write, debounced) neu; AGENTS.md macht den
  Graphen zum Pflichtstart jeder PlaylistSync-/tools-Aufgabe. Bewusst kein
  vollwertiger Call-Graph:
  Referenzen nur fuer distinktive Namen, Reflection/Gson bleibt grep-Sache.
- Selbstverbesserung der Skills (`skill-improver`, `/skill-retro`):
  Nach größeren Aufgaben verifizierte Lektionen/Fehlleitungen evidenzbasiert
  in Skills + Routing-Fälle uebernehmen, geaenderte Skills per
  `tools/check_skills.py` im Quality-Gate pruefen, jede Aenderung in
  `tools/skill-improvements.md` loggen. Hoecch. eine Skill- und eine
  Modellanpassung pro Durchlauf.
- Modell-Tiers (Diversifizierung gegen Free-Quote): Qualitaet
  (`build`/`heavy`/`plan`, Default) = `muse-ember-1.1-free`; Tempo/Breite
  (`runner`/`research`/`skill-probe`/`summarizer`/`general`/`explore`) =
  `deepseek-v4.1-flash-free`; Sofortantwort (`reviewer`/`jarvis`) =
  `nemotron-3.5-lightning-free`. Grund (Fallback-Log 25.12.2026): Alle
  Agenten auf einem Modell = ein Quote-Pool; toter Kettendeintrag
  `subq-savant-1.4-free` (nicht angeboten) aus globaler Kette entfernt.
  Benchmark bei Bedarf per `/models` (`tools/benchmark-models.ps1`).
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

## UI-Animationen (Dezember 2026)
- Modus-Umschaltung 'Playlist-Link' ↔ 'Song suchen' mit AnimatedVisibility und fadeIn/fadeOut
- Song-Suchergebnisse appear nacheinander mit verzögerter fade-in-Animation

## Download-Einstellungen (Dezember 2026)
- `KEY_WLAN_DOWNLOAD` in `HomeViewModel.kt` vorbereitet (noch nicht im
  Download-Pfad ausgewertet – offene Einschränkung).

## v1.4.0 Redesign und dokumentierte Zielkonflikte (Dezember 2026)
Ausdrücklicher Benutzerauftrag (Priorität 1 in AGENTS.md) vs. verbindliche
Produktgrenzen (Priorität 2). Die Abweichungen werden hier transparent festgehalten:

1. **Ein gemeinsamer Musikordner statt Ordner pro Playlist:** Der Nutzer verlangt
   ausdrücklich einen einzigen Ordner für alle Songs und Playlist-Zuordnung
   nur in der App. Umgesetzt über `StorageManager.getMusicFolder()` und
   `AppPlaylistStore` (app-intern `filesDir/app_playlists.json`). Standard ist
   ein automatisch angelegter App-Ordner (`getExternalFilesDir(null)/PlaylistSync Musik`);
   in den Einstellungen ist jederzeit ein SAF-Ordner wählbar. Bestehende
   Unterordner bleiben als Lesefallback im Player erhalten.
2. **Duplikatschutz:** `AppPlaylistStore.containsSong()` und der Check in
   `PlaylistSyncManager.finishTrack()` verhindern erneuten Download bereits
   vorhandener Titel (Titel + Interpret).
3. **Online-Suche, Online-Vorschläge und Webplayer:** Vom Nutzer ausdrücklich
   gefordert. `YtDlpBridge.getStreamUrl()` / `get_stream_url()` liefert eine
   direkte Audio-Stream-URL; `PlaybackController.playOnlineStream()` spielt sie
   über Media3. `RadioRecommender` hält eine „gehört“-Historie, damit
   Vorschläge wechseln. **Hinweis zur Produktgrenze „Nutzungsrechte und
   Bedingungen externer Dienste berücksichtigen / keine Umgehung von
   Zugriffsbeschränkungen“:** Das Streaming externer YouTube-Audio-URLs ist
   rechtlich und technisch (YouTube-Format-/Token-Änderungen) nicht
   abgesichert; diese Funktion ist als experimentelle Testfunktion zu
   verstehen und für den privaten, nicht-kommerziellen Kreis gedacht.
   Keine Zugriffsbeschränkungen werden umgangen; bei Fehlern wird die
   Wiedergabe gestoppt.
4. **Kein Login-Zwang:** Trotz des Benutzerwunsches nach einer separaten
   „offiziellen“ Variante mit Anmeldepflicht wurde diese **nicht** umgesetzt,
   da sie den verbindlichen Produktgrenzen („Kein Nutzer-Login“, „Kein
   eigener Server“) widerspricht. Die Testversion bleibt ohne Login-Pflicht;
   das lokale Profil und die optionale Google-Anmeldung sind unverändert.
5. **Kein automatischer Playlist-Abgleich beim Start:** `loadHomeSuggestions()`
   lädt ausschließlich Online-Vorschläge für den Home-Feed, **keinen**
   Playlist-Abgleich. Manueller Abgleich bleibt erhalten.
6. **Entfernt:** ungenutztes `HomeScreen.kt` (ersetzt durch `HomeFeedScreen.kt`)
   und `PlaylistIndexStore.kt` (ersetzt durch `AppPlaylistStore.kt`).
7. **Notification mit „Nächster Song“:** `PlaybackService` ergänzt eine
   benutzerdefinierte Media3-Notification-Aktion (`ACTION_NEXT`), die per
   Broadcast an `PlaybackController.next()` weitergeleitet wird – damit ist der
   Button auch bei Online-Streams mit nur einem `MediaItem` vorhanden.
8. **Kontinuierliche Radio-Vorschläge:** `PlaybackController` meldet das Ende
   einer Online-Queue über `onOnlineQueueEnd`; `HomeViewModel.loadNextRadioWave()`
   lädt eine neue Welle noch nicht gehörter Songs. `onOnlineStreamFailed` bzw.
   fehlendes Internet (`ConnectivityManager`) schaltet automatisch auf die erste
   lokale Playlist um („Webplayer standard, offline nur wenn keine Daten“).
9. **Grenze Spotify-Suche (live geprüft 24.12.2026):** `open.spotify.com/search/<q>`
   enthält keine Suchergebnisse im `initialState`; der anonyme Embed-Token liefert
   auf `spclient.wg.spotify.com/search/v2/search` HTTP 404. Ohne Client-ID/API
   (verbindliche Produktgrenze) ist eine echte Spotify-Suche nach Bands/Playlists
   nicht verfügbar. Die Suchfilter „Playlists“ und „Bands“ zeigen daher lokale
   Playlists bzw. aus Online-Treffern extrahierte Interpreten; Einzelsongs
   kommen aus der YouTube-Suche via yt-dlp.

## Runde 2: Profil/Einstellungen, Equalizer, Online-Qualität, Konten entfernt (24.12.2026)

1. **Profil und Einstellungen getrennt:** Das Seitenmenü hat eigene Einträge
   „Profil“, „Einstellungen“ und „Lizenz“. „Profil“ enthält nur noch einen
   lokalen Anzeigenamen (SharedPreferences `profile_name`) – kein Konto, keine
   E-Mail, kein Passwort, keine Google-Anmeldung. „Einstellungen“ bündelt
   Speicherort, Standardformat, Überblendung und Equalizer.
2. **Konten/Login vollständig entfernt:** Die App ist rein privat für den
   Freundeskreis gedacht (keine Veröffentlichung). Konto- und
   Login-Bibliotheken (Google Credentials), BuildConfig-Felder und UI-Pfade
   wurden entfernt; alte Schlüssel (`profile_email`, `profile_picture`,
   `account_email`, `account_salt`, `account_hash`, `last_link`) werden beim
   Start bereinigt. Es bleibt bei den Produktgrenzen: kein Nutzer-Login, keine
   Spotify-Client-ID/Secrets, kein eigener Server.
3. **10-Band-Equalizer (Spotify-Stil):** Anforderung war ein vertikaler
   Equalizer mit genau 10 Bändern. Android-Geräte liefern über
   `android.media.audiofx.Equalizer` meist nur 5 Bänder, daher läuft ein fester
   10-Band-DSP (ISO-Frequenzen 31 Hz bis 16 kHz) als Media3-`AudioProcessor`
   (`TenBandEqProcessor` in `player/TenBandEqualizer.kt`), eingehängt über
   `DefaultAudioSink.Builder.setAudioProcessors` in `PlaybackService`.
   Einstellungen (ein/aus, Presets, Bandpegel ±12 dB, Bassverstärkung) werden
   in `playlist_sync_settings` gespeichert und wirken auch auf laufende
   Wiedergabe. Die DSP-Logik ist ohne Android-Laufzeit testbar
   (`TenBandEqSpecTest`, `TenBandEqualizerTest`).
4. **Online-Suche, Playlist-Import über die Suche:** „Playlist hinzufügen“ auf
   dem Home-Screen wurde entfernt. Stattdessen erkennt das Suchfeld
   Spotify-/Deezer-Playlist-Links, lädt die Playlist herunter und öffnet sie
   automatisch. Die Suche liefert Songs (yt-dlp), Playlists (öffentliche
   Deezer-API ohne Schlüssel) und Bands/Interpreten (Deezer + aus Treffern
   extrahierte Interpreten). Rauschtreffer (Tutorials, Covers, Remixe, Edits,
   Full Album/Concert, Schleifen) werden ausgeblendet, solange der Nutzer
   nicht ausdrücklich danach sucht (`RecommendationFilter.isNoisySearchResult`).
5. **Bessere Vorschläge und Autoplay:** „Vorschläge für dich“ nutzt den lokalen
   Hörverlauf (`ListeningHistory`, SharedPreferences `playlist_sync_history`)
   und die häufigsten Interpreten der Bibliothek als Seeds. Pro Seed werden
   Deezer-Artist-Radio und YouTube-Auto-Mix (yt-dlp) gemischt, Dedupes und
   Filter (live/remix/karaoke/reaction/full album …) angewendet sowie bereits
   Gehörtes ausgeschlossen; Deezer-Charts dienen als Fallback. Wird ein Song
   aus Suche/Empfehlung online abgespielt, besteht die Queue aus Seed +
   passenden Empfehlungen; nach dem Ende lädt `loadNextRadioWave()` eine neue
   Welle. Online-Wiedergabe bleibt eine experimentelle Funktion für den
   privaten, nicht-kommerziellen Gebrauch (öffentlich zugängliche Quellen,
   keine Umgehung von Zugriffsbeschränkungen).
6. **Wiedergabe-/Import-Stabilität:** Media3-Receiver werden mit
   `RECEIVER_NOT_EXPORTED` registriert; der Broadcast für „Nächster Song“ ist
   mit `setPackage` explizit an die eigene App gebunden. Altbestände in
   `app_playlists.json` werden tolerant geparst (nullable Felder, fehlende
   IDs). Fehlt eine lokale Audiodatei, erscheint eine klare Meldung in
   Detail-, Home- und Suchansicht statt stillem Abbruch oder Absturz.
   Fehlgeschlagene Playlist-Importe zeigen die letzte Fehlermeldung
   („Fehlgeschlagen: …“) in der Suche. Die Detailliste nutzt stabile Keys.
7. **Live-Prüfung auf Emulator (API 37, 24.12.2026):** Deezer-Playlist
   „Daft Punk“ (4 Tracks) per Link importiert, automatisch geöffnet, lokal
   abgespielt inklusive Auto-Next; fehlende Datei erzeugt die Fehlermeldung
   ohne Absturz; Online-Suche „Daft Punk“ liefert Playlists, Bands und
   gefilterte Songs; Online-Wiedergabe mit Empfehlungs-Autonext („Get Lucky“ →
   „Give Life Back to Music“) und Hörverlauf-Persistenz geprüft.
8. **GitHub-Veröffentlichung für den Handy-Test (24.12.2026):** Der Nutzer
   lädt die App als APK aus der GitHub-Release, nicht aus dem Quellcode. Die
   rollierende Release (Tag `v1.0.0`, Titel jetzt „PlaylistSync v1.5.0“)
   enthält die Assets `app-release.apk` (signiert, R8-optimiert, empfohlen)
   und `app-debug.apk`. Nach jeder App-Verbesserung werden beide APKs neu
   gebaut, die Release-APK kurz auf dem Emulator geprüft und die Assets mit
   `gh release upload --clobber` ersetzt; Titel und Notizen werden mit
   `gh release edit` aktualisiert. Die Version in
   `PlaylistSync/app/build.gradle.kts` wird dabei erhöht (`versionName 1.5.0`,
   `versionCode 6`). Release-Signatur kommt aus der lokalen, nicht
   eingecheckten `local.properties` (Keystore außerhalb des Repos).

## Runde 3: v1.6.0 Offline-Player, Warteschlange, editierbare Playlists (25.12.2026)

1. **Offline-only Neuaufbau:** Die App ist jetzt ein lokaler Musikplayer und
   Begleiter für Spotify/Deezer. Entfernt wurden Online-Wiedergabe,
   Webplayer, Online-Vorschläge/Empfehlungen, Radio/Autoplay, Hörverlauf-
   Empfehlungen und der automatische Playlist-Abgleich beim App-Start.
   Erhalten bleiben die Einzel-Song-Suche über yt-dlp, der manuelle
   Einzel-Song-Download mit Playlist-Ziel und der Playlist-Link-Import
   (Spotify/Deezer) mit automatischem Download aller Titel. Importierte
   Playlists lassen sich weiterhin nur manuell mit ihrer Quelle abgleichen;
   lokal hinzugefügte Titel bleiben dabei unangetastet.
2. **Datenschicht neu:** Persistenz liegt in `filesDir/playlist_sync_v2.json`
   (atomar über Temp-Datei + Umbenennen, threadsicher, reiner Kotlin-Codec
   `AppStoreCodec`/`AppDataOps`). Modell: `Playlist` mit stabiler ID und
   geordneten `Track`-Einträgen, `Track` referenziert die Audiodatei relativ
   im Musikordner (`filename`), `TrackMeta`-Cache und `LastPlayed`
   (Kontext-ID, Titel, Interpret, Cover, Zeitpunkt). Eine Datei kann in
   beliebig vielen Playlists vorkommen. Alte Test-Playlists aus dem früheren
   Format werden nicht migriert; die frühere SAF-Ordner-Einstellung
   `root_tree_uri` in `playlist_sync_prefs` bleibt dagegen erhalten.
3. **Musikordner:** Standard ist fest `/storage/emulated/0/Music/PlaylistSync`
   ohne Start-Dialog. Gelesen wird per MediaStore plus Dateisystem-Fallback
   für Unterordner; geschrieben wird über MediaStore. Dafür fragt die App
   `READ_MEDIA_AUDIO` (Android 13+) bzw. `READ_EXTERNAL_STORAGE` (Android
   10–12) nur bei Bedarf ab. Ein alter oder in den Einstellungen per SAF
   gewählter Ordner bleibt aktiv; Wechsel/Reset scannen sofort neu, erhalten
   Playlists und überspringen fehlende Dateien. Scan umfasst Unterordner und
   MP3, WAV, FLAC, M4A, AAC, OGG, Opus, WebM.
4. **Warteschlange & Startverhalten:** Reine, testbare Logik in
   `player/QueueLogic.kt` (`QueueSetup`, `QueueEdit`, `initialQueue`,
   `queueFromIndex`, `refill`, `shouldRefill`, `insert`/`move`/`remove`).
   Start mit aktuellem/zuletzt gespieltem Titel + bis zu 10 folgenden Titeln
   des Wiedergabekontexts; Nachfüllen in 10er-Blöcken, sobald höchstens 3
   Titel bevorstehen. Drag & Drop am gemeinsamen `ReorderHandle`, X entfernt,
   „+“ fügt lokale Titel/Downloads an gewählter Position ein. Änderungen
   leben nur im Speicher der Sitzung, verändern keine Playlists und werden
   beim Neustart verworfen. Beim App-Start wird die Warteschlange aus dem
   zuletzt gespielten Playlist-Kontext neu aufgebaut und der letzte Titel
   automatisch gestartet.
5. **Player und UI:** `PlaybackController` spielt nur lokale Dateien über
   Media3; die Warteschlangen-Ansicht liegt als Inhaltsseite in `AppRoot`
   (Kopfzeile, Mini-Player, Bottom-Navigation bleiben sichtbar). Der
   Mini-Player ist überall außer im Vollbild-Player sichtbar und öffnet von
   der Warteschlange aus den Player. Fehlende Dateien werden sowohl beim
   Laden als auch über `Player.Listener.onPlayerError` während der Wiedergabe
   erkannt: kurze Meldung und automatischer Sprung zum nächsten Titel. Geteilte
   Playlist-Links öffnen die Suche/Import-Ansicht und schließen Player,
   Warteschlange und Detailansicht.
6. **Verifikation:** `python tools/quality_check.py --mode android` bestand
   mit `:app:assembleDebug`, `:app:testDebugUnitTest` und `:app:lintDebug`
   (offline); `--mode quick` bestand ebenfalls. Neue/angepasste Tests:
   `QueueLogicTest`, `AppStoreCodecTest`, `LocalLibraryTest`,
   `HomeFeedScreenTest` sowie bestehende Parser-/Metadaten-/Equalizer-Tests.
   Manuell auf Emulator (API 37) geprüft: Erststart/Home, Audio-Berechtigung,
   rekursiver Scan, Playlist-Erstellung/-Befüllung, Wiedergabe, Warteschlange
   (Nachfüllen, Einfügen, Entfernen, Umsortieren), fehlende Datei mit
   automatischem Sprung (inkl. Fehler während der Wiedergabe), Neustart mit
   automatischem Start des zuletzt gespielten Titels, Mini-Player-Sichtbarkeit,
   SAF-Ordnerwechsel/Reset, Einzel-Song-Suche, Download-Ziel-Dialog und
   Playlist-Link-Import.
7. **Bekannte externe Einschränkung:** yt-dlp 2026.12.12 wird von YouTube auf
   dem Emulator teilweise mit „Sign in to confirm you're not a bot“ blockiert.
   Einzeldownloads können deshalb fehlschlagen; Suche, Import-Metadaten und
   Oberfläche funktionieren, die App stürzt nicht ab. Bewusst keine
   Cookie-/Login-Umgehung in der App.
8. **Release:** Version `1.6.0` (`versionCode 8`). GitHub-Release `v1.6.0`
   mit Titel „PlaylistSync v1.6.0“ und Assets `app-debug.apk` sowie
   `app-release.apk`; die Release-APK wird vor Upload auf dem Emulator
   geprüft.
9. **Erststart-Berechtigungen nacheinander (25.12.2026):** Beim
   Release-Frischtest fiel auf, dass ein gleichzeitig in `MainActivity.onCreate`
   angefragtes `POST_NOTIFICATIONS` den Audio-Dialog (`READ_MEDIA_AUDIO`)
   verdrängte; der Standardordner wurde dadurch ohne Rechte gescannt (0 Songs).
   Die Benachrichtigungsabfrage wurde aus `MainActivity` entfernt und in
   `AppRoot` sequenziell nach dem Audio-Dialog ausgelöst. Verifiziert mit
   frischer Release-Installation: Audio-Dialog → Allow → Benachrichtigungs-
   Dialog → Allow → Scan findet 4 Songs; Playlist, Wiedergabe, Warteschlange,
   Mini-Player und yt-dlp-Suche (15 Treffer) im R8-Release funktionieren.

## Runde 4: v1.6.1 – Formate, Audio-Feinschliff, Cover, weniger Text (26.12.2026)

1. **Nur MP3/WAV/FLAC:** Das Format „Original“ wurde aus Auswahl, Konverter
   und Speicherlogik entfernt. Gespeicherte alte Werte („ORIGINAL“) fallen
   auf MP3 zurück. Die Auswahl heißt jetzt kurz „MP3“ statt „MP3 (320 kbps)“.
2. **Standardformat:** In den Einstellungen (vor dem EQ) steht jetzt
   „Standardformat“ mit Keines / MP3 / WAV / FLAC; vorausgewählt ist MP3.
   Nur bei „Keines“ erscheint ein Dialog mit den drei Formaten – einmal pro
   Playlist-Import bzw. einmal pro Einzelsong; die Wahl wird neues
   Standardformat, danach wird nicht mehr gefragt.
3. **Überblendung repariert:** Der vorhandene Balken (0–10 s) wirkte nicht,
   weil die Einblendung bei noch unbekannter Dauer sofort auf volle
   Lautstärke sprang. Jetzt bleibt sie bis zur bekannten Dauer auf 0,
   kurze Titel nutzen eine auf die halbe Dauer begrenzte Fade-Zeit, der
   nächste Titel wird voraufgelöst (kleinere Lücke) und Wiederholung
   blendet ebenfalls ein.
4. **Bassverstärkung unabhängig und stärker:** Der Bassregler wirkt jetzt
   auch bei ausgeschaltetem EQ (vorher komplett wirkungslos) und geht bis
   +18 dB statt +12 dB (mit Clipping-Schutz im DSP wie bisher).
5. **Ducking:** Pause blendet in 450 ms aus und pausiert dann; Play
   blendet in 450 ms wieder ein (max. 1 s wie gewünscht), abgebrochen bei
   schnellem Gegentippen.
6. **Cover:** Playlists ohne eigenes Cover zeigen das Cover des ersten
   Songs (`Playlist.displayCoverUrl`, Unit-getestet); importierte Playlists
   behalten ihr eigenes Cover. Beim Laden jedes Titels werden Titel,
   Interpret und Cover als Media-Metadaten gesetzt, damit Benachrichtigung
   und Sperrbildschirm das Lied-Cover anzeigen können.
7. **Weniger Text, Protokolle versteckt:** Home-Untertitel, „Songs (x)“-
   Kopf samt Satz darunter, Format-/Datumszeile in der Playlist und lange
   Erklärtexte (Musikordner, Scan, Suche, Download-Ziel, EQ, Queue) sind
   entfernt. Das Download-Protokoll erscheint nur noch als Zeile mit
   Pfeil-nach-unten-Icon und öffnet ein Popup.
8. **Player:** Farbiger Verlauf (Orange-Akzent aus dem Theme), orange
   Play/Pause und Slider; Wischen auf dem Cover nach links öffnet die
   Bearbeitung der aktuellen Playlist. Die Hinweistexte unten im Player
   sind entfernt.
9. **Verifikation:** `quality_check --mode quick` und `--mode android`
   grün. Neue/geänderte Unit-Tests: Bass auch ohne EQ, Playlist-Cover.
   Emulator-Durchlauf (API 37, frische Installation): Berechtigungen
   nacheinander, Home ohne Untertitel, Standardformat-Karte ohne
   „Original“, Format-Dialog bei „Keines“ (Playlist & Standardwechsel),
   kein Dialog bei gesetztem Standard, Playlist anlegen/füllen, Cover des
   ersten Songs in Liste, Player-Wisch zur Playlist-Bearbeitung,
   Ducking Pause/Play, Protokoll-Popup, MediaSession-Metadaten und
   Benachrichtigung vorhanden; Screenshots von Liste und Player geprüft.
   Externe Grenze bleibt: YouTube-Bot-Check („Sign in to confirm you're
   not a bot“) kann yt-dlp-Downloads blockieren – Fehlermeldung sichtbar,
   keine Umgehung.
10. **Release:** Version `1.6.1` (`versionCode 9`), GitHub-Release
    `v1.6.1` mit Debug- und Release-APK.

## Runde 5: v1.6.2 – Echte Überblendung, Alle Songs mit Löschen, Offline-Suche (26.12.2026)

1. **Echte Überblendung wie bei Spotify:** Zwei-Player-Modell im
   `PlaybackService`: Der `PlaybackController` meldet den nächsten Titel
   (Session-Befehl `PREPARE_NEXT`, Daten im extras-Bundle) an einen
   Reserve-Player. Kurz vor dem Ende (Überblenddauer + 200 ms Puffer)
   startet der Reserve-Player mit Lautstärke 0, beide Player werden
   gegenläufig gefahren, danach tauscht der Service den Session-Player
   und meldet per Broadcast an den Controller. Wichtig dabei: Eigene
   Session-Befehle müssen in `onConnect` als verfügbar angemeldet sein
   (`ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()`), der
   Reserve-Player darf **keinen** Audio-Fokus anfordern (sonst pausiert
   Android den Haupt-Player – beim Rollentausch wird das umgestellt),
   und jeder Player braucht einen eigenen `TenBandEqProcessor`.
   Fallback ohne Vorbereitung bleibt das bisherige Weiterlaufen.
   Verifiziert: Log „crossfade start remainingMs=6139“ →
   „crossfade complete, nextPosMs=5810“ bei 6 s Einstellung, Beta-Position
   beim Wechsel ~6–8 s statt 0.
2. **Alle Songs (Bibliothek):** Virtuelle Playlist `__all_songs__` mit allen
   lokalen Songs; in der Detailansicht ist das X jetzt „Song endgültig
   löschen“ mit Bestätigungsdialog. Löschen entfernt die Datei aus dem
   Musikordner (MediaStore/SAF), den Song aus allen Playlists und dem
   Metadaten-Cache (`AppDataOps.removeTrackByFilename`, Unit-getestet) und
   überspringt einen laufenden Song. Gehört die Datei nicht der App
   (z. B. vom PC kopiert), öffnet die App den Android-Löschdialog
   (`MediaStore.createDeleteRequest`); SAF-Ordner löschen direkt über
   `DocumentFile`. Auf dem Emulator (per ADB gepushte Shell-Datei,
   für die App in MediaStore nicht sichtbar) ist das Löschen fremder
   Dateien Android-seitig blockiert – für App-Downloads funktioniert der
   direkte Weg, für kopierte Dateien der Systemdialog, sobald die
   MediaStore-URI sichtbar ist.
3. **Offline-Suche:** `ConnectivityManager`-Callback setzt `isOffline`.
   In der Suche erscheinen dann nur heruntergeladene Songs (gefiltert
   über die Eingabe); antippen spielt, das Plus-Icon legt den Song per
   Zielauswahl in eine Playlist. Online-Suche und Importe sind offline
   gesperrt. Verifiziert mit Flugmodus (`cmd connectivity
   airplane-mode`): Kopf „Heruntergeladen“, Filter und Rückkehr online.
4. **Verifikation:** `quality_check --mode quick` und `--mode android`
   grün; Emulator (API 37) mit 20-s-/15-s-Testliedern: Überblendung mit
   Lognachweis, Alle-Songs-Liste und Löschdialog, Offline-Liste und
   -Filter, Rückkehr in den Online-Modus.
5. **Release:** Version `1.6.2` (`versionCode 10`), GitHub-Release
   `v1.6.2` mit Debug- und Release-APK.

## Runde 6: v1.6.3 – Warteschlange, WLAN-Regel, Bluetooth, Cover, Downloads (27.12.2026)

1. **Vor/Zurück springen direkt:** `PlaybackController.previous()` springt
   sofort zum vorherigen Titel (kein Neustart des aktuellen Titels per
   Zurückspulen); im Shuffle wird der Verlauf genutzt, sonst schließt die
   Warteschlange bei kurzen Playlists/Repeat. `next()` und `previous()` brechen
   laufende Überblendungen ab.
2. **Kurze Playlists & Duplikate:** Als kurz gilt eine Playlist mit
   `QueueLogic.SHORT_PLAYLIST_MAX = 5` Titeln oder weniger (auch 1 Titel).
   `QueueLogic.refill`/`shouldRefill` hängen bei kurzen Playlists endlos an;
   `nextIndex`/`previous` laufen dort immer in Schleife. `QueueLogic.insert`
   hat `allowDuplicate: Boolean = true`; `PlaybackController.insertQueueTrack`
   erlaubt Duplikate nur bei kurzen Playlists/Queues und meldet sonst „bereits
   in der Warteschlange“.
3. **Überblendung, Fade-in und Benachrichtigungs-Play:** Der Reserve-Player
   bleibt bis zum Crossfade-Start stumm und pausiert (`playWhenReady = false`),
   damit der nächste Titel an seinem Anfang beginnt. Der Service meldet
   Crossfade-Start/-Abbruch per Broadcast; der Controller überlässt dem Service
   währenddessen die Lautstärke und blendet nach Abbruch/Pause sauber neu ein.
   Spulen und Vor/Zurück verwerfen die Vorbereitung und bereiten neu vor.
   Repeat One und kurze Playlists setzen `fadingIn` beim Wiederabspielen, sodass
   von 0 auf volle Lautstärke eingeblendet wird. `onIsPlayingChanged(true)`
   blendet nach einem Play aus Benachrichtigung/Sperrbildschirm aus dem
   Ducking-Zustand hörbar auf 1 (behebt „Play ohne Ton“).
4. **Bass und Equalizer:** Zwei Bassfilter wirken gemeinsam (Low-Shelf 70 Hz mit
   72 % und Peaking 160 Hz Q 1.1 mit 42 % des Reglerwerts, weiterhin bis
   +18 dB mit Clipping-Schutz). Die 10 EQ-Bänder sind logarithmisch verteilt
   (20, 40, 80, 160, 320, 600, 1200, 2400, 4800, 10000 Hz); alte 5-Band-Werte
   werden interpoliert.
5. **Nur ein Löschdialog:** In „Alle Songs“ entfernt X den Song ohne
   zusätzliche App-Bestätigung; `PlaylistDetailScreen` zeigt keinen zweiten
   `AlertDialog` mehr. App-eigene Dateien werden direkt gelöscht, fremde über
   genau den einen Android-Systemdialog (`PendingSystemDelete`/AppRoot).
   Neuer Compose-Gerätetest `PlaylistDetailScreenTest` prüft den direkten
   Aufruf ohne Dialog.
6. **Download nur über WLAN:** Reine Regel `DownloadPolicy`
   (`isBlockedByWlanRule`, `canStartDownload`, `blockReason`) plus echte
   WLAN-Erkennung (`NetworkCapabilities.TRANSPORT_WIFI` + Internet). Gilt für
   Import, manuellen Abgleich und Einzel-Song-Download; die Suche bleibt
   erlaubt. Schalter „Download nur über WLAN“ in den Einstellungen
   (`download_wlan_only`).
7. **Bluetooth-Autostart:** Reine `BluetoothAutoStartPolicy.shouldLaunch` prüft
   Aktivierung und Geräteauswahl (MAC normalisiert). `BluetoothAutoStart`
   persistiert `bluetooth_autostart_enabled`/`_devices`, listet gekoppelte
   Geräte (ab Android 12 erst nach `BLUETOOTH_CONNECT`) und startet die App per
   `MainActivity`-Intent. `BluetoothAutoStartReceiver` reagiert auf
   `ACTION_ACL_CONNECTED`; Manifest enthält `BLUETOOTH` (≤ API 30) und
   `BLUETOOTH_CONNECT`. In den Einstellungen sind Schalter, Berechtigungs-
   abfrage, Fehlermeldung und Geräte-Checkboxen sichtbar. Einschränkung:
   Android kann Hintergrund-Activity-Starts je nach Gerät/Version blockieren
   (per `runCatching` abgesichert, nicht auf echter Hardware verifiziert).
8. **Schnellere Downloads:** `PlaylistSyncManager` verarbeitet bis zu 4 Titel
   parallel (`Semaphore`), serialisiert nur die `SyncEvent`-Ausgaben (`Mutex`)
   und committet Ergebnisse in Playlist-Reihenfolge; Retry-Läufe sind ebenfalls
   parallel. Dateinamen werden unter `synchronized(ownedFilenames)` gewählt und
   sofort reserviert; Arbeitsordner tragen eine atomare Job-ID. yt-dlp nutzt
   `concurrent_fragment_downloads = 8`, 3 Retries und Socket-Timeout.
9. **Cover aus dem Musikordner:** `StorageManager` liest beim Scan Cover aus
   Begleitbildern (`<Songname>.<ext>`, `cover`, `folder`, `front`, `album`),
   eingebetteten Bildern via `MediaMetadataRetriever` (Cache in
   `cacheDir/cover_cache` mit `.none`-Marker) und MediaStore-Albumart als
   Fallback. `LocalLibrary.buildTrack` bevorzugt dieses Scan-Cover vor
   zwischengespeicherten Online-Covern. Beim Download wird das YouTube-Thumbnail
   geladen, via `AudioConverter.convert(..., coverPath)` in MP3/FLAC eingebettet
   und mit `CoverStorage.persistCover` dauerhaft lokal abgelegt; `CoverThumb`
   lädt `file://`- und `content://`-Cover offline. Der Dateinamen-Check vor dem
   Download nutzt `StorageManager.listAudioFilenames` ohne Cover-Dekodierung.
10. **Werkzeug:** `tools/run_ui_tests.py` entfernt vor der Installation alte
    App-/Test-Pakete im verwalteten AVD (sonst
    `INSTALL_FAILED_UPDATE_INCOMPATIBLE` bei abweichendem Debug-Schlüssel).
11. **Verifikation:** `python tools/quality_check.py --mode quick` und
    `--mode android` grün (Build, 67 Unit-Tests, Lint).
    `--mode ui` grün auf dem Gradle-Emulator (3 Compose-Tests, inkl. neuem
    Löschtest). Unit-Tests decken Queue-Loop/Duplikate, Bass-Mehrfrequenzen,
    Cover-Vorrang, DownloadPolicy und BluetoothAutoStartPolicy ab.
    Nicht auf physischer Hardware geprüft: Bluetooth-Kopplung/Autostart,
    realer WLAN-/Mobilfunkwechsel und hörbare Lautstärke über echte Lautsprecher.
12. **Release:** Version `1.6.3` (`versionCode 11`), GitHub-Release `v1.6.3`
    mit Debug- und Release-APK.

## Runde 7: v1.7.0 – Download-Warteschlange, Bibliothek, Player, Tests (28.12.2026)

1. **Persistente Download-Warteschlange:** `DownloadQueueItem`/`DownloadState`
   (`model/DownloadQueueModels.kt`) und `DownloadQueueStore` speichern die
   Warteschlange atomar in `filesDir/download_queue.json`; beim Dekodieren
   werden `RUNNING`-Einträge wieder `QUEUED` (Neustart-sicher).
   `HomeViewModel.enqueueDownloads`/`processDownloadQueue` arbeiten Einträge
   nacheinander ab; die Suche zeigt Status (`Wartet · Format`, `Lädt · x %`,
   `Fehlgeschlagen: …`) sowie „Fehlgeschlagene erneut versuchen (n)“,
   „Fortsetzen“ (nur wartend und nicht beschäftigt), „Leeren“ und Entfernen
   (bei laufendem Eintrag deaktiviert).
2. **Abbruch und Fortschritt:** `sync/DownloadCancelToken` (AtomicBoolean +
   FFmpegKit-Session-IDs) und `DownloadCancelledException` reichen den Abbruch
   über `ProgressListener.isCancelled()` bis `ytdlp_bridge.py` (`DownloadCancelled`)
   und über `FFmpegKit.cancel(sessionId)`; Batch-Importe laufen in
   `supervisorScope` und behalten bereits fertige Titel. Jeder Titel meldet
   Fortschritt (Bytes bzw. Konvertierung).
3. **Mehrfachauswahl in der Suche:** Checkbox/Tippen toggelt
   `selectedSearchIds`; „Ausgewählte herunterladen (n)“ öffnet den
   `MultiDownloadTargetDialog` (Titel „1 Song herunterladen“/„n Songs
   herunterladen“; Ziele bestehende Playlist, neue Playlist oder keine
   Playlist). Ohne Standardformat wird die Auswahl über `pendingMultiDownload`
   durch denselben Format-Dialog geführt.
4. **Duplikatprüfung über Musikordner-Tags:** `LocalLibrary` liest beim Scan
   Titel/Interpret/Album aus den Tags (auch für vom PC kopierte Dateien);
   `LibraryLogic.findDuplicate` vergleicht normalisiertes Titel+Interpret-Paar
   mit Dateinamen-Fallback, wenn Tags fehlen. Der Download-Check nutzt diese
   Prüfung zusätzlich zur Dateinamenprüfung.
5. **Direkte Zielformat-Extraktion mit yt-dlp:** technisch nicht umsetzbar, da
   Chaquopy keine ausführbare ffmpeg-Binary mitbringt und FFmpegKit nur native
   Bibliotheken/Java-API liefert. Die Pipeline bleibt „yt-dlp lädt Audio-Stream
   → FFmpegKit konvertiert“; parallele Fragmente (`concurrent_fragment_downloads
   = 8`), 3 Retries und Wiederholung nach Fehlschlag bleiben erhalten.
6. **Bibliothek sortieren/filtern/durchsuchen:** `LibrarySort` (Titel,
   Interpret, Album, Dauer, Format, Hinzugefügt), `LibraryLogic.filterAndSort`
   mit Suche über Titel/Interpret/Album/Dateiname und Formatfilter (MP3, WAV,
   FLAC, Andere) in „Alle Songs“; die Anzeige bildet Originalindizes auf
   `localTracks`/Playlist-Einträge ab. `LibraryLogic.orphanTracks` speist die
   Karte „Verwaiste Dateien“ in `LibraryScreen` (Anzeigen/Ausblenden, Löschen
   über `deleteLocalTrack`).
7. **Playlist-Komfort:** Suchfeld filtert innerhalb der Playlist;
   Playlist-Mehrfachauswahl (`PlaylistEditLogic.shiftSelection`/
   `shiftedIndices`, blockiert konsistent am Rand) entfernt oder verschiebt
   ausgewählte Titel nur in echten Playlists (nicht „Alle Songs“), Drag & Drop
   ist während Suche/Auswahl deaktiviert. Entfernen aus Playlist und
   Warteschlange bietet eine Snackbar „Rückgängig“ (`AppRoot`,
   `restoreTracks`/`restoreQueueItem`, `insertTrackAt`/`removeTracksAt`).
8. **Lokale JSON-Sicherung per SAF:** Karte „Sicherung“ in den Einstellungen
   exportiert (`CreateDocument`, `application/json`, Vorschlag
   `onspot-sicherung.json`) und importiert (`OpenDocument`) den App-Datenbestand
   über `AppStoreCodec` (inkl. Album, `dateAddedMs`, `positionMs`) und
   `AppDataOps.mergeImported`; keine Cloud, keine Secrets.
9. **Wiedergabeposition fortsetzen:** `LastPlayed.positionMs` wird alle 5 s aus
   dem Player-Zustand gespeichert; `PlaybackController.restoreAndPlay(...,
   startPositionMs)` setzt nach `prepare()` die Startposition, `playFromPlaylist`
   setzt sie zurück.
10. **Player-Funktionen:** `PlaybackState` um `playbackSpeed` (0,5×–2,0×,
    geklemmt) und `sleepTimerRemainingMs`; `setPlaybackSpeed`,
    `setSleepTimer`/`cancelSleepTimer` pausieren bei Ablauf im 100-ms-Tick.
    UI: Tempo-Dialog (Slider 0,5–2,0, Schritte 0,25, „Normal (1×)“) und
    Sleep-Timer-Dialog (15/30/45/60/90 min, Restzeit „Timer m:ss“); Wischen
    über das Cover nach rechts wechselt zum nächsten Titel, nach links öffnet
    weiterhin die Playlist-Bearbeitung.
11. **MediaSession-Warteschlange:** `QueueSessionPlayer` (ForwardingPlayer) und
    `QueueTimeline` präsentieren die App-Warteschlange als Session-Timeline über
    dem einen ExoPlayer; der Service erhält Titel/Künstler/Cover/IDs/Dauern und
    Index über den Custom-Befehl `PlaybackActions.ACTION_SET_QUEUE`, tauscht den
    Wrapper bei Queue-/Index-/Crossfade-Änderungen und ergänzt
    `seekToNext/Previous`/`seekTo(index, pos)` über Broadcasts
    (`ACTION_NEXT_BROADCAST`, `ACTION_PREVIOUS_BROADCAST`,
    `ACTION_JUMP_BROADCAST`).
12. **Eigene EQ-Presets und Loudness-Normalisierung:** `EqPresetCodec` speichert
    Presets zeilenweise als `Name|level,...` in `eq_custom_presets`;
    `AudioFx.deleteCustomPreset` rückt die Auswahl korrekt nach. Schalter
    „Lautstärke normalisieren“ (`loudness_normalization`, aus) aktiviert im
    `TenBandEqualizer` eine RMS-Normalisierung (Ziel 0,12 ≈ −18,4 dBFS, Gain
    0,25×–2,5×, Glättung 0,2, Stille < 0,004 unverändert); Passthrough nur bei
    inaktivem EQ und ausgeschalteter Normalisierung. `TenBandEqProcessor`
    reicht den Zustand durch.
13. **Einstellungen/Barrierefreiheit:** Schalter tragen ContentDescriptions
    („Überblendung“, „Download nur über WLAN“, „Equalizer“, „Lautstärke
    normalisieren“, „Bluetooth-Autostart“).
14. **Tests und Verifikation:** 92 Unit-Tests grün (neu/erweitert u. a.
    `AudioFxTest`, `EqPresetCodecTest`, `DownloadQueueCodecTest`,
    `LibraryLogicTest`, `PlaylistEditLogicTest`, `TenBandEqualizerTest` für
    Loudness); 22 Compose-Gerätetests grün (`HomeFeedScreenTest`,
    `SearchScreenTest`, `LibraryScreenTest`, `PlaylistDetailScreenTest`,
    `PlayerScreenTest`, `QueueScreenTest`, `SettingsScreenTest`,
    `ProfileScreenTest`) inkl. Smoke-Test je Screen, Löschen, Warteschlange,
    Settings-Schalter, Suche/Mehrfachauswahl. `quality_check.py --mode quick`,
    `--mode android`, `--mode ui` grün; `lintDebug` ohne Fehler (32 Warnungen,
    keine Baseline-Datei); Release-R8-Build (`assembleRelease`) und Start der
    Release-APK auf dem Emulator erfolgreich. Nicht auf physischer Hardware
    verifiziert: Bluetooth-Autostart, realer WLAN-/Mobilfunkwechsel,
    MediaSession in Android Auto/Bluetooth, hörbare Lautstärke/Loudness.
15. **Release:** Version `1.7.0` (`versionCode 12`), GitHub-Release `v1.7.0`
    mit Debug- und Release-APK.
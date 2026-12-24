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

## UI-Animationen (Dezember 2026)
- Modus-Umschaltung 'Playlist-Link' ↔ 'Song suchen' mit AnimatedVisibility und fadeIn/fadeOut
- Song-Suchergebnisse appear nacheinander mit verzögerter fade-in-Animation

## Download-Einstellungen (Dezember 2026)
- App speichert Einstellung `wlan_download` in SharedPreferences (Boolean)
- Benutzer kann per Schalter festlegen: "Songs nur im WLAN herunterladen"
- Wird in Profil-Tab unter Einstellungen angezeigt (ProfileScreen.kt)
- Wird in zukünftigen Screens (HomeScreen) berücksichtigt
- Wird beim Download processiert: Wenn true, wird nur heruntergeladen,
  wenn das Gerät mit WLAN verbunden ist
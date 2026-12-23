# AGENTS.md – Workspace-Regeln

## Projekt
- `PlaylistSync/` ist eine native Android-App (Kotlin + Jetpack Compose, Min SDK 29).
- Ziel: öffentliche Spotify-Playlist-Link einfügen → Tracks automatisch per YouTube (yt-dlp via Chaquopy) suchen/laden → MP3/WAV/FLAC über FFmpegKit in einem SAF-Ordner speichern → manueller „Aktualisieren“-Abgleich.
- **Kein** Nutzer-Login, **keine** Spotify-Client-ID/Secret, **kein** Spotify-Premium, **kein** Server, **kein** automatischer Abgleich beim App-Start (das ist ein Fehler in der ursprünglichen Spezifikation).
- Quelltext der Spezifikation: `docs/app-spec.md`. Entscheidungen: `docs/decisions.md`.

## Geschwindigkeit (wichtig)
1. Unabhängige Werkzeugaufrufe **immer in einem Block parallel** ausführen oder in Code Mode mit `Promise.allSettled` bündeln.
2. Für HTTP-/Metadata-Checks **ein Python-Script** statt vieler einzelner Web-Requests verwenden (`tools/check_deps.py`, `tools/test_playlist.py`, `tools/verify_ffmpeg.py`); `ThreadPoolExecutor` nutzen.
3. Bekannte Fakten nicht neu recherchieren: zuerst `docs/decisions.md` und `README.md` lesen.
4. Keine Build-/Sync-Versuche ohne JDK/Android SDK: auf diesem Rechner fehlen beide. Stattdessen statische Prüfung + Live-HTTP-Tests der externen Schnittstellen.
5. Lange Downloads/O queries in Hintergrund laufen lassen, nicht pollen.

## Verifizierte Versionen (Dezember 2026)
- AGP 8.13.2 · Gradle 8.13 (Wrapper vorhanden) · JDK 17 · Kotlin 2.3.21 · Compose BOM 2026.06.01 (Compose 1.11.4, material3 1.4.0) · compileSdk/targetSdk 36
- Chaquopy 17.2.0 (Python 3.14, lokal `py -3.14`, pip `--only-binary`) · yt-dlp (pure-Python Wheel, ≥3.11)
- FFmpeg: `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9` (enthält libmp3lame, flac, pcm_s16le; 16-KB Pages)

## Spotify-Reader (ohne API, ohne Premium, unbegrenzt)
1. `GET https://open.spotify.com/embed/playlist/{id}` → `__NEXT_DATA__`:
   `props.pageProps.state.data.entity` (Name + erste ≤100 Tracks) und
   `props.pageProps.state.settings.session.accessToken` (anonym, zeitlich begrenzt).
2. `GET https://spclient.wg.spotify.com/playlist/v2/playlist/{id}` mit `Authorization: Bearer <token>`, `Accept: application/json` → `contents.items[].uri` für **alle** Tracks (`length` = Gesamtzahl).
3. Metadaten für Tracks jenseits der ersten 100 **lazy** über `GET https://open.spotify.com/embed/track/{id}` → `__NEXT_DATA__` → `title`, `artists[].name`, `duration`.
4. Bei Ausfall von Schritt 2 auf die ersten 100 Embed-Tracks zurückfallen und im Status/Log darauf hinweisen.

## Rollen-/Modell-Routing (ab sofort verbindlich)
- **Schnellstes Modell für Antworten & einfache Aufgaben:**
  `opencode/nemotron-3.5-lightning-free` (Default, `build`, `runner`,
  `/deps`, `/playlist`, `/verify`).
- **Langsamere, stärkere Modelle für rechenintensive Arbeit:**
  `heavy` → `opencode/subq-savant-1.4-free`, `general` (Recherche/Subagents) →
  `opencode/muse-ember-1.1-free`, `reviewer` → `opencode/deepseek-v4.1-flash-free`;
  bei Bedarf `/deep <Aufgabe>` oder `subagent`-Tool nutzen.
- Fallback-Plugin (`model-fallback.json`) rotiert bei Quota/Rate-Limit, erzwingt
  aber **kein** Zurücksetzen auf den Chain-Head (`restoreChainHeadOnNewPrompt: false`),
  damit die Agent-/Command-Modellwahl erhalten bleibt.
- Rollen-Skills aus dem Internet: `delegation`, `orchestrate`, `lead-task`,
  `implement-with-subagents`, `to-plan`, `sharpen`.

## Modell-Fallback (global + Projekt)
- **Automatischer Wechsel durch alle kostenlosen OpenCode-Modelle** bei
  Token-/Quota- oder Rate-Limit-Fehlern: Plugin
  `C:\Users\marco\.config\opencode\plugins\opencode-model-fallback\index.js`
  (mino29/opencode-model-fallback, V2) + Chain in
  `C:\Users\marco\.config\opencode\model-fallback.json` (alle 10 `opencode/*`-Free-Modelle,
  Beginn `hy4-flash-free`). Log: `~/.local/share/opencode/log/model-fallback.log`.
  Bei Änderungen an der Chain: `/reload`; falls das Plugin nicht aktiv wird,
  OpenCode-Desktop neu starten.

## Skills
- `.opencode/skills/` wird automatisch geladen; nach Änderungen `/reload` (kein Neustart nötig).
- Projekt-Skills: `fast-workflow`, `playlistsync-build-check`, `playlistsync-spotify-embed`, `delegation`, `orchestrate`, `lead-task`, `implement-with-subagents`, `to-plan`, `sharpen`.
- Internet-Skills (offizielles Android-Team + Chris Banes): `jetpack-compose-performance`, `edge-to-edge`, `anr-audit-and-fix`, `compose-state-and-effects`, `kotlin-concurrency-and-flow`, `compose-component-design`, `kotlin-api-design`, `gradle-run`.
- Agenten (`.opencode/agents/`): `runner` (schnell, 6 Steps), `heavy` (stark, 30 Steps), `general`, `reviewer` (read-only).

## Ordnerstruktur
```
.opencode/     Agent-Konfiguration + Skills
docs/          Extrahierte Spezifikation, Entscheidungen, Quellen
tools/         Schnellprüf-Skripte (Python, ohne Android SDK)
PlaylistSync/  Android-Projekt
```

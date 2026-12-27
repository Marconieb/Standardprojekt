---
name: Android Dev Lessons
description: Use for any Android work in this workspace (PlaylistSync and future apps). Hard-won, verified lessons about building, emulator testing, adb automation, encoding pitfalls and Compose/Material details - read before starting an Android task. Environment/toolchain lessons only; locating code goes through code-graph first.
---

# Android Dev Lessons (PlaylistSync, December 2026)

Alle Punkte hier wurden in echter Arbeit verifiziert - nicht aus dem Internet abgeschrieben.

## Build environment (Windows)

- Android Studio bringt sein eigenes JDK mit (`C:\Program Files\Android\Android Studio\jbr`) - aber das ist zu neu fuer Gradle 8.13/Kotlin (Java 25 => `IllegalArgumentException: 25.0.4.1`). **Immer ein JDK 17 verwenden** (`Eclipse Adoptium\jdk-17...`) als `JAVA_HOME`.
- `npx.ps1` ist durch die ExecutionPolicy blockiert - `npx.cmd` per `cmd /c` aufrufen.
- `gradlew.bat assembleDebug` im Hintergrund starten (laeuft gern 1-3 Minuten); die Abschluss-Benachrichtigung setzt die Arbeit automatisch fort.
- Nach Code-Aenderungen waehrend eines laufenden Builds warten, bis der Build fertig ist.

## Emulator automation (headless)

- AVD ohne `avdmanager` manuell anlegen: `%USERPROFILE%\.android\avd\<name>.ini` + `<name>.avd\config.ini` mit `image.sysdir.1=system-images\android-37.0\google_apis_playstore\x86_64\`, `abi.type=x86_64`, `tag.id=google_apis_playstore`. Emulator: `-no-window -no-audio -no-boot-anim -gpu swiftshader_indirect -no-snapshot`.
- Boot dauert mehrere Minuten: `adb wait-for-device` reicht nicht, auf `sys.boot_completed` warten.
- Erst-Boot-System-UI-ANRs ignorieren: `adb shell settings put global hide_error_dialogs 1`.
- Bildschirm einschlafen: `input keyevent KEYCODE_WAKEUP` + `wm dismiss-keyguard`; Timeout erhoehen: `settings put system screen_off_timeout 1800000`.
- `adb shell input text` verschluckt Zeichen auf langsamem Emulator: zeichenweise mit 80-120 ms Pause tippen. Umlaute/Sonderzeichen kommen ueber die PowerShell-Pipe oft verstuemmelt an.
- Exakte Tap-Koordinaten nie schaetzen: `adb exec-out uiautomator dump /dev/tty` und `bounds="[x1,y1][x2,y2]"` parsen (Mittelpunkt tippen).
- `modifier.safeDrawingPadding()` ist nach `enableEdgeToEdge()` Pflicht, sonst liegt Inhalt unter Status-/Navigationsleiste.

## Encoding pitfalls (Windows/PowerShell)

- `cmd > file` schreibt UTF-16 mit BOM: Python muss `encoding="utf-16"` lesen. Besser: binärdaten per `cmd /c "adb exec-out screencap -p > x.png"` (PowerShell `>` zerstoert PNGs), JSON nicht in Dateien umleiten, sondern per `subprocess.run([...], capture_output=True, text=True, encoding="utf-8")` in Python holen.
- Heredoc `@'...'@ | python -` uebertraegt Umlaute unzuverlaessig: in Vergleichsstrings ASCII verwenden (`t.endswith("ffnen")`) oder Skripte in UTF-8-Dateien schreiben.

## Tooling gotchas

- Code-Graph zuerst: `python tools/code_graph.py <Symbol>` liefert Definition, referenzierende Dateien, Tests und Impact in ~0,1 s (Skill `code-graph`). Vor Aenderungen an `StorageManager`/`PlaybackController`/Model-Typen `--impact` laufen lassen. Nach neuen/umbenannten `.kt`-Dateien neu bauen (`--check` prueft Frische). Blind: Reflection/Gson/Dynamic-Lookup - da greppen.

- `gh release upload ... --clobber` fails in some versions; reliable path: read release JSON via `gh api repos/<o>/<r>/releases/tags/<tag>`, DELETE each asset by id, then `gh release upload <tag> <file>` (one file per call).
- Compose-Geraetetest (`quality_check.py --mode ui`) kann mit `INSTALL_FAILED_UPDATE_INCOMPATIBLE` scheitern, wenn im verwalteten AVD eine alte App mit anderem Debug-Schluessel liegt: vor der Installation `adb -s <serial> uninstall com.example.playlistsync` und `... .test` ausfuehren (`tools/run_ui_tests.py` macht das inzwischen).
- `winget` package IDs verified live: `EclipseAdoptium.Temurin.17.JDK`, `Google.AndroidStudio`, `GitHub.cli`.
- `git push` prints progress on stderr - PowerShell shows exit code 1 although the push succeeded. Check `git status -sb` / `git log` before assuming failure.
- Spotify/YouTube music downloads: `yt-dlp` with `extract_flat: in_playlist` still returns id/title/duration from the search page => ~5x faster search.
- `yt-dlp` durations can be floats; cast to int in Python before Gson parses them into Kotlin `Int?`.
- Safari/Chrome UA + anonymous token: `open.spotify.com/embed/playlist/<id>` `__NEXT_DATA__` + `spclient.wg.spotify.com/playlist/v2/playlist/<id>` gives all track URIs (tested with 1001/1039).
- Spotify gateway returns sporadic HTTP 504 - retry 5xx up to 3x with backoff.
- Spotify playlist IDs are exactly 22 base62 chars - regex `([A-Za-z0-9]{22})(?![A-Za-z0-9])` prevents concatenated links from producing garbage IDs.

## Kotlin / Compose / Gradle

- KDoc: `raw_*/converted_*` inside a `/** */` comment **terminates the comment at `*/`** - syntax errors far away. Never write `*/` in KDoc.
- `packaging.resources.excludes += "META-INF/*"` silently removes `META-INF/services/...MainDispatcherFactory` => `Dispatchers.Main` crashes at runtime. Only exclude license/metadata files.
- Gson + R8: keep model classes and `@SerializedName` fields in `proguard-rules.pro`; verify the class names survive inside the release `.dex`.
- Gson bypasses Kotlin constructors: missing fields in older JSON files become `null`, **never** the Kotlin default value. Fields that can be absent in old files must be nullable (`String? = null`) and read with `?: default`, otherwise you get `NullPointerException: Parameter specified as non-null is null` at runtime.
- `signingConfigs` must be declared **before** `buildTypes` in the `android {}` block, otherwise `signingConfigs.findByName("release")` is null.
- Release keystore and passwords live outside the repo; `local.properties` (gitignored) holds the signing values.
- A failed `git pull --rebase` mid-way leaves a detached HEAD - `git rebase --abort` then retry with `user.name`/`user.email` set.
- Runtime-Permission-Requests nie gleichzeitig starten: `POST_NOTIFICATIONS` in `Activity.onCreate` plus `READ_MEDIA_AUDIO` in Compose-`LaunchedEffect` fuehrt dazu, dass Android den zweiten Dialog verwirft und der Scan ohne Rechte 0 Songs findet. Erst Audio-Berechtigung anfragen, danach sequenziell Benachrichtigungen; mit frischer Installation (`adb uninstall` + `install`, nicht nur `pm clear`) pruefen.
- Unteransichten wie die Warteschlange als Content-Seite in der App-Shell rendern statt als Vollbild-Overlay, damit Mini-Player und Bottom-Navigation sichtbar bleiben.
- Fehlende lokale Audiodateien nicht nur vor dem Laden pruefen: `Player.Listener.onPlayerError` muss ebenfalls Meldung + automatischen Sprung zum naechsten Titel ausloesen, sonst bleibt ExoPlayer im Fehlerzustand stehen.

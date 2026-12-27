# Skill-Verbesserungen (Log)

Jede Skill-/Modell-Aenderung mit Datum, Ausloeser, Aenderung und Evidenz.
Neuste Eintraege oben. Pflege ueber Skill `skill-improver` / `/skill-retro`.

## Ideen-Backlog (autonome Umsetzung)

Pro Durchlauf hoechstens eine Idee: klein, reversibel, evidenzbasiert,
verifiziert + geloggt. Rueckfrage nur bei Produkt/Scope, destruktiv,
Ausgaben/Quote oder Commit/Release. Erledigtes abhaken/datieren.

- [ ] Live-Baseline (Routing `--live` + Benchmark `/models`) wiederholen,
  sobald Free-Quote frei ist (Retry war fuer 25.12. ~18:45 faellig).
- [ ] Fallback-Kettenreihenfolge mit Benchmark-Daten pruefen (aktuell
  Lightning zuerst - fuer `build` faellt die Kette auf das schwächste Modell).
- [ ] Code-Graph: `--stale-files` (welche Quellen sind neuer als der Graph)
  und AndroidManifest-Einstiegspunkte als Knoten.
- [ ] Prozess-Playbooks (delegation/orchestrate/pstack-*/sharpen u. a.) erst
  mit Live-Nutzungsdaten streichen oder behalten - Entscheidung evidieren.
- [ ] `docs/decisions.md` (lang gewachsen) in Wiki-Seiten ueberfuehren
  (Skill `llm-wiki`), `docs/wiki/index.md` pflegen.
- [ ] Gradle-Beschleunigung pruefen: `gradle.properties` (parallel, caching,
  Daemon) gegen `android-dev-lessons`/Build-Zeiten abgleichen.

## 2026-12-25 - v1.6.0: Permission-Race, Queue-Layout, Fehler-Skip

- Ausloeser: v1.6.0-Neuaufbau als Offline-Player; Lessons aus Emulator- und
  Release-Frischtest.
- Aenderung: `android-dev-lessons` um drei verifizierte Punkte ergaenzt:
  (1) Runtime-Permissions sequenziell anfragen (Audio zuerst, dann
  Benachrichtigungen), weil zwei gleichzeitige Requests den zweiten Dialog
  verwerfen; (2) Warteschlange als Content-Seite statt Overlay, damit
  Mini-Player und Bottom-Navigation sichtbar bleiben; (3) fehlende Datei auch
  ueber `Player.Listener.onPlayerError` melden und automatisch ueberspringen.
- Evidenz: Release-Frischinstallation auf API 37: zuerst Audio-Dialog, nach
  Allow Benachrichtigungs-Dialog, danach Scan mit 4 Songs; Warteschlange
  zeigte 4 Titel mit sichtbarem Mini-Player; Fehler-Skip (Datei geloescht)
  zeigte Meldung und spielte naechsten Titel; R8-Release-Suche lieferte 15
  yt-dlp-Treffer. Externe Grenze: yt-dlp 2026.12.12 kann auf dem Emulator mit
  „Sign in to confirm you're not a bot“ blockiert werden; Fehlermeldung ist
  sichtbar, keine Cookie-/Login-Umgehung in der App.

## 2026-12-25 - Fertig heisst veroeffentlicht (Auto-Commit/Push/Release)

- Ausloeser: Nutzerwunsch "mache dass immer wenn du meinst dass du fertig
  bist die App automatisch auf meinem GitHub landet" + "mache das".
- Aenderung: AGENTS.md (Abschnitt Dokumentation und Ergebnis) um Bullet
  "Fertig heisst veroeffentlicht" ergaenzt: gruenes Gate -> nur die im
  Lauf geaenderten eigenen Dateien committen + pushen; bei App-Code,
  Ressourcen oder Gradle zusaetzlich APK-Release (Version erhoehen,
  Debug/Release bauen, Release-APK im Emulator pruefen, per
  `gh release upload --clobber` ersetzen, Release-Titel/Notizen pflegen),
  bei reinen Doku-/Werkzeug-Aenderungen nur Commit+Push. Schutz:
  `git status` vor Start und vor Commit, fremde uncommittete Aenderungen
  nie mitnehmen, keine Secrets/Logs/Testartefakte, bei Blockade nur
  berichten statt zu pushen.
- Automation: Tages-Prompt vom Verbot "keine Commits/Pushes/Releases"
  befreit und um Publish-Ablauf + Schutzregeln ersetzt; Wochen-Retro um
  dieselbe Regel ohne APK-Release ergaenzt. Da `automation.update` nur
  aus der Besitz-Session erlaubt ist (Fehler "Update this automation
  from its owning session..."), erfolgte die Umstellung per
  `session.prompt` an die Besitz-Session (delivered=true). Verifiziert
  per `automation.list`: beide Automationen active, nextDueAt
  unveraendert (taeglich 26.12. 09:30, woeechentlich 28.12. 10:00),
  runCount 0, Publish-Regel enthalten, altes Verbot entfernt.
- Evidenz: gate `python tools/quality_check.py --mode quick` Exit 0
  (Wiki, 21 Routing-Faelle, 38 Skills, git diff --check, 5 Node-Tests,
  11 Python-Tests OK). Working Tree hat aktuell 45 fremde dirty Dateien
  (u. a. v1.6.0-Stand) - daher kein Sweep-Commit/Push in dieser Session;
  die Automation meldet unter der neuen Regel statt blind zu pushen, bis
  der Stand sauber uebernommen ist.

## 2026-12-25 - Eigeninitiative verankert (Autonomie)

- Ausloeser: Nutzerwunsch "verbessere, dass du selbststaendiger eigene
  Ideen ueberlegst und umsetzt" (bisher musste jede Runde angestossen werden).
- Aenderung: AGENTS.md Schritt 7 (Eigeninitiative nach jeder Aufgabe:
  kleine reversible Verbesserung umsetzen + verifizieren + loggen statt
  nur vorzuschlagen; Rueckfrage nur bei Wesentlichem). Skill
  `skill-improver` um Sektion "Autonomie & Ideen" erweitert. Ideen-Backlog
  oben in dieser Datei (6 konkrete Punkte). Command `/idee` fuer manuellen
  autonomen Durchlauf. Automation "Taegliche autonome Verbesserung"
  (taeglich 09:30 Europe/Berlin, Subagent `heavy`, erster Lauf 26.12.2026)
  mit Leitplanken: eine Idee pro Lauf, keine Produkt-/Scope-Entscheidungen,
  keine Commits/Releases, max. ein Diagnose-Lauf auf Quote, fremde
  uncommittete Aenderungen nicht anfassen, immer loggen.

## 2026-12-25 - Weitere Verbesserungen (Routing-Abdeckung, Tests, Parallel-Regel)

- Ausloeser: Nutzerwunsch "weiteres bitte" nach der Verbesserungsrunde.
- Baseline-Retry: Live-Routing erneut fehlgeschlagen; Einzelprobe zeigt die
  Ursache exakt: `provider.free-limit` (Retry erst nach ~66 min). Schritt 1
  bleibt bis zur neune Quote blockiert; Montags-Retro versucht es erneut.
- Routing-Abdeckung: 9 neue Faelle fuer bisher ungetestete Skills
  (`anr-audit-and-fix`, `app-security-review`, `agent-browser-workflow`,
  `agent-desktop-workflow`, `compose-animations`, `kotlin-concurrency-and-flow`,
  `kotlin-api-design`, `android-dev-lessons`, `fast-workflow`); gesamt 21.
  Prozess-Playbooks (delegation/orchestrate/pstack-*/sharpen u. a.) bleiben
  ohne Fall, bis Live-Daten vorliegen.
- Tests: `tools/tests/test_check_skills.py` (4 Tests: gueltig, fehlende/kurze
  Beschreibung, Duplikat) - `check_skills.py` ist jetzt selbst abgesichert.
- AGENTS.md: Parallel-Sessions-Regel (ein Checkout = eine Session, sonst
  Worktrees; Stand/Frische vor Abfragen pruefen). Evidenz: heutige
  Zeitstempel-Verwirrung durch parallele App-Session im selben Checkout.

## 2026-12-25 - Verbesserungsrunde (Schritte 1-6)

- Ausloeser: Nutzerwunsch "mache das alles schritt fuer schritt" zu den
  fuenf Vorschlaegen.
- Schritt 2 (Tests): `tools/tests/test_code_graph.py` (5 Tests: Deklarationen,
  Composables, keine Member-Pollution, Referenzen/Impact, Rauschfilter,
  Call-Kanten) und `tools/tests/code-graph-autorebuild.test.mjs` (2 Tests);
  Node-Test laeuft jetzt mit beiden Plugin-Tests im Quality-Gate.
- Schritt 3 (Skill-Audit): 38 Beschreibungen geprueft; Grenzen geschaerft bei
  `fast-workflow`, `autonomous-developer`, `android-dev-lessons` (Anti-Trigger).
  Keine Loeschung der Prozess-Skills ohne Nutzungsdaten - erst Live-Baseline.
- Schritt 6 (Git-Hygiene): `tools/code-graph.json` + `docs/code-graph.md`
  in `.gitignore` (generiert; Plugin/Abfrage baut bei Bedarf neu).
- Schritt 5 (Call-Kanten): `callEdges` im Graphen, heuristisch nur fuer
  Funktionen (Token im Deklarationsblock, max. 25 je Symbol), in Abfrage
  als "Ruft vermutlich auf" ausgegeben; per Test abgesichert.
- Schritt 4 (Automatismus): Automation "Woecchentlicher Skill-Retro"
  (Mo 10:00 Europe/Berlin, Subagent `heavy`, naechster Lauf 28.12.2026).
- Schritt 1 (Baseline): BLOCKIERT. `test_skill_routing.py --live` am
  25.12. 17:37 technisch fehlgeschlagen (Fall 1/12 Exit 1, keine Auswahl,
  Artefakt `skill-routing-20261225-173718.json`) - gleiches Muster wie am
  24.12. (Free-Limit laut Fallback-Log). Benchmark (`/models`) daher nicht
  gefahren. Retry durch woecchentlichen Retro, sobald Quote frei ist.

## 2026-12-25 - Code-Graph-Skill + Auto-Rebuild (Initial)

- Ausloeser: Nutzerwunsch "Code-Graph holen, Skills schneller machen".
- Aenderung: Neuer Skill `code-graph`, Graph-Tool `tools/code_graph.py`,
  Plugin `.opencode/plugins/code-graph-autorebuild.js`, `/graph`-Command,
  Routing-Fall ergaenzt.
- Evidenz: `test_skill_routing.py` 11 Faelle gueltig; Plugin-Livetest per
  Hook-Log + `generatedAt` in `tools/code-graph.json` (Rebuild nach Edit).
  Lektion: Plugin-`console.log` landet nicht im Server-Log - Status ueber
  generierte Dateien pruefen, nicht ueber Konsolenausgabe.

## 2026-12-25 - Selbstverbesserung + Modell-Tiers

- Ausloeser: Nutzerwunsch "selbststaendige Verbesserung der Skills,
  bessere Modellauswahl".
- Aenderung: Skill `skill-improver`, Pruefskript `tools/check_skills.py`
  im Quality-Gate (quick), dieses Log, `/skill-retro`-Command.
  Modell-Tiers in `.opencode/opencode.json`: `general` und neu `explore`
  auf `deepseek-v4.1-flash-free` (Tempo/Breite + Quota-Diversifizierung);
  Qualitaet bleibt `build`/`heavy`/`plan` auf `muse-ember-1.1-free`,
  Sofortantwort `reviewer`/`jarvis` auf `nemotron-3.5-lightning-free`.
  Toter Eintrag `subq-savant-1.4-free` aus globaler Fallback-Kette entfernt.
- Evidenz: Modelle-Liste (9 aktive Chat-Modelle, alle free; subq-savant
  nicht angeboten); Fallback-Log 2026-12-25: alle Modelle gleichzeitig
  `provider.free-limit`, Kette markiert subq-savant als unavailable -
  Diversifizierung auf mehrere Quote-Pools ist der Hebel. Live-Routing-
  Artefakte vom 24.12. zeigen Quote-Ausfaelle (0 Treffer wegen Limit),
  daher Live-Messung nur sparsam.

## 2026-12-26 - v1.6.1: Format-Dialog, Ducking/Bass, GUI-Test-Skripte

- Ausloeser: Nutzer-Feedback zu Original-Format, wirkungslosem Ueberblend-Balken, schwachem Bass, hartem Pause, fehlendem Playlist-Cover, Textmenge.
- Aenderung: (1) Standardformat nullable (null=Keines) mit Pending-Dialog einmal pro Vorgang, Auswahl wird neuer Standard; altes ORIGINAL faellt auf MP3 zurueck. (2) Fade-Fix: bei unbekannter Dauer Einblendung nicht abbrechen,_effFade=min(fade,dur/2), naechste URI voraufloesen. (3) Ducking-Job 450ms multipliziert mit Fade-Faktor in applyFade. (4) Bass-Shelf wirkt unabhaengig vom EQ-Schalter, MAX_BASS_DB 12->18 (Unit-Test angepasst/neu). (5) Playlist.displayCoverUrl computed (eigenes Cover vor erstem Track). (6) MediaItem-Metadaten mit artworkUri fuer Lockscreen.
- Evidenz: Gates quick+android gruen; Emulator API37 Frischinstall: Berechtigungen sequenziell, Format-Dialog bei Keines (Playlist) + Persistenz MP3 in Prefs, kein Dialog danach, Screenshots Liste (Cover=erster Track) und Player (orange Verlauf), Wisch auf Cover oeffnet Playlist, Ducking Pause/Play Iconwechsel, Protokoll-Popup, media_session Metadaten size inkl. Cover. GUI-Walk-Skripte im Temp-Ordner (adb+uiautomator, Tap per Exakt-Text statt contains - sonst trifft man Ueberschriften).
- Grenze: Langer WAV-Testton noetig fuer Lock-Screen-Screenshot; 1-2s-Testdateien enden zu schnell, artworkUri steht aber in den MediaItem-Metadaten (media_session size=9).

## 2026-12-26 - v1.6.2: Echte Ueberblendung (2 Player), Loeschen, Offline

- Ausloeser: Nutzer: Ueberblendung ohne Funktion, soll wie Spotify sein; Alle-Songs-Playlist mit komplett loeschen; Offline-Suche nur Heruntergeladenes.
- Aenderung/Lektionen: (1) Media3 Custom Commands: Daten gehoeren ins extras-Bundle (2. Parameter von sendCustomCommand), nicht ins SessionCommand-Bundle. (2) Eigene SessionCommands muessen in onConnect als verfuegbar angemeldet werden (ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()), sonst verwirft Media3 sie still. Medien-Version hier 1.11.2 mit ConnectionResult-API (javap gegen AAR pruefen). (3) Zweiter ExoPlayer fuer Crossfade darf KEINEN Audio-Fokus anfordern (setAudioAttributes(...,false)), sonst pausiert Android den Haupt-Player; bei Rollentausch Fokus-Einstellung mittauschen; je Player eigener TenBandEqProcessor. (4) MediaStore-Loeschen: app-eigene Dateien direkt loeschbar, fremde (Shell/USB) nur per createDeleteRequest-Systemdialog; per ADB gepushte Dateien sind fuer die App in MediaStore-Abfragen unsichtbar (rows=0 trotz READ_MEDIA_AUDIO) - Emulator-Loeschtest dafuer irrefuehrend. (5) Flugmodus im Emulator per cmd connectivity airplane-mode enable/disable schalten (settings put global airplane_mode_on greift nicht zuverlaessig).
- Evidenz: Crossfade-Log start remainingMs=6139 -> complete nextPosMs=5810 (6s), Beta-Positionen [8,10,13,15]; Offline-Filter verifiziert; Alle-Songs-Liste + Bestaetigungsdialog verifiziert, Datei-Loeschung Shell-Datei auf Emulator Android-seitig blockiert (s.o.).

## 2026-12-27 - v1.6.3: Queue-Loop, Crossfade/Ducking, Cover, Bluetooth/WLAN, parallele Downloads

- Ausloeser: Nutzer: alle v1.6.3-Verbesserungen echt umsetzen (Vor/Zurueck, kurze Playlists loopen, Duplikate, Fade-in, Bass/EQ, ein Loeschdialog, Bluetooth-Autostart, WLAN-Regel, schnelle Downloads, Benachrichtigungs-Play, Cover aus Musikordner).
- Aenderung/Lektionen: (1) Reserve-Player erst bei Crossfade-Start starten (playWhenReady=false), Service meldet Start/Abbruch per Broadcast und besitzt waehrend der Rampe die Haupt-Lautstaerke; Play aus Benachrichtigung blendet Ducking per onIsPlayingChanged(true) hörbar auf. (2) Kurze Playlists (<=5, auch 1 Titel) loopen endlos und erlauben Queue-Duplikate; sonst lehnt insert ab. (3) Parallele Downloads: Dateinamen unter synchronized(ownedFilenames) reservieren, atomare Workdir-Job-ID, Emits per Mutex serialisieren, Store-Commits in Reihenfolge. (4) UI-Gate-Lektion: alter AVD-Paketstand mit fremdem Debug-Schluessel verursacht INSTALL_FAILED_UPDATE_INCOMPATIBLE -> tools/run_ui_tests.py deinstalliert App/Test-Paket vor Installation. (5) Cover-Scan: Sidecar -> eingebettet (Cache+Marker) -> MediaStore-Art; Download-Thumbnail einbetten + lokal persistieren.
- Evidenz: quality_check quick/android (67 Unit-Tests) und --mode ui (3 Compose-Tests inkl. neuem PlaylistDetailScreenTest) gruen; Release-APK v1.6.3 (versionCode 11) per aapt verifiziert. Nicht auf Hardware pruefbar: Bluetooth-Autostart, realer WLAN-Wechsel, hoerbare Lautstaerke.

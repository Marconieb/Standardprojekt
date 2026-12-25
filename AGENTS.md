# PlaylistSync – Arbeitsregeln

## Projekt und Quellen

- `PlaylistSync/` ist eine native Android-App mit Kotlin und Jetpack Compose.
- Anforderungen stehen in `docs/app-spec.md`, Entscheidungen in
  `docs/decisions.md`, Arbeitsabläufe in `README.md` und `docs/wiki/index.md`.
- Produktgrenzen beachten. Kein Nutzer-Login, keine Spotify-Client-ID oder
  Secrets, kein erforderliches Premium, kein eigener Server und kein
  automatischer Playlist-Abgleich beim App-Start. Abgleich nur manuell.
- Lokale Nutzerdaten erhalten und nur rechtmäßig nutzbare Inhalte verarbeiten.
  Widersprüche zur Spezifikation dokumentieren und wesentliche offene
  Produktentscheidungen mit dem Nutzer klären.

## Arbeitsablauf

1. Ziel und betroffene Dateien bestimmen. Relevante Quellen, Code und Tests
   lesen. Bestehende Änderungen anderer erhalten.
2. Angebotene Skill-Beschreibungen mit der Aufgabe abgleichen und passende
   Skills laden. Bei einem Phasenwechsel erneut auswählen. Nach größeren
   Aufgaben mit neuer verifizierter Lektion oder Fehlleitung den Skill
   `skill-improver` (Command `/skill-retro`) laufen lassen und den Eintrag
   in `tools/skill-improvements.md` pflegen.
3. Code-Graph ist Pflichtstart bei jeder Aufgabe in `PlaylistSync/` oder
   `tools/`: zuerst Skill `code-graph` laden und betroffene Symbole per
   `python tools/code_graph.py <Symbol>` klären (baut sich bei veralteten
   Quellen automatisch neu); erst dann gezielt die genannten
   Dateien/Abschnitte lesen oder greppen, wo der Graph blind ist
   (Reflection, Gson, Dynamic-Lookup). Das Plugin
   `.opencode/plugins/code-graph-autorebuild.js` baut den Graphen nach
   jeder `.kt`/`.py`-Änderung automatisch neu - nicht von Hand hinterherlaufen.
4. Kleine Aufgaben direkt umsetzen. Größere Aufgaben in überprüfbare Schritte
   teilen. Für abgegrenzte Recherche `research` einsetzen, bei komplexer
   Umsetzung gegebenenfalls `heavy`. Ergebnisse in die Hauptarbeit integrieren.
5. Bei Rückfragen zuerst unabhängige beauftragte Schritte bearbeiten. Kleine
   reversible Entscheidungen selbst treffen und Annahmen bei Bedarf notieren.
   Wesentliche Entscheidungen knapp erfragen. Keine sachfremden Aufgaben starten.
6. Bei längeren Unterbrechungen `/brain-handoff` verwenden. Bei Fortsetzung
   `/resume-work` nutzen und aktuellen Code- und Teststand prüfen.
7. Eigeninitiative: Nach jeder abgeschlossenen Aufgabe prüfe ich kurz, ob
   sich eine kleine, reversible Verbesserung aus der Evidenz der Session
   ergibt (Fehler, Umwege, Logs, Ideen-Backlog in
   `tools/skill-improvements.md`). Ich setze sie ohne Rückfrage um,
   verifiziere sie und logge sie; Rückfragen nur bei wesentlichen
   Produkt-, Scope- oder destruktiven Entscheidungen. Tägliche Automation
   und `/idee` nutzen denselben Ablauf auch ohne Nutzerwunsch.

## Umsetzung und Testbarkeit

- Bestehende Architektur und Datenmodelle nutzen. UI, Logik und Datenzugriff
  trennen. Blockierende Arbeit außerhalb des Main Threads ausführen.
- Parallele Sessions an derselben App: nur eine Session bearbeitet denselben
  Checkout zur selben Zeit; für längere parallele App-Arbeit getrennte
  Worktrees nutzen. Vor Abfragen Code-Stand und Graph-Frische prüfen - die
  andere Session kann beide jederzeit ändern (keine alten Zeitstempel als
  Beweis werten).
- Fachlogik ohne Android-Laufzeit testbar halten. Für neue oder geänderte
  Integrationen mit SAF, Netzwerk, yt-dlp oder ffmpeg schmale austauschbare
  Schnittstellen verwenden, wenn dadurch relevante Tests möglich werden.
  Keine pauschale Umstellung bestehender Integrationen.
- Bei Fehlerkorrekturen zuerst einen reproduzierenden Test schreiben, wenn das
  praktisch möglich ist. Den Fehlerlauf und die erfolgreiche Korrektur prüfen.
- Lade-, Leer-, Fehler- und Erfolgszustände berücksichtigen. Compose-State und
  Seiteneffekte an den passenden Lebenszyklus binden. SAF-URIs als Dokumente
  behandeln, temporäre Dateien aufräumen und Schreibfehler sichtbar machen.

## Verifikation und Abschluss

- Für Dokumentation und Werkzeuge `python tools/quality_check.py --mode quick`
  ausführen. Für Android-Code, Ressourcen oder Gradle zuerst die Toolchain
  prüfen und dann `python tools/quality_check.py --mode android` ausführen.
- Der Android-Modus führt lokal mit dem Wrapper `:app:assembleDebug`,
  `:app:testDebugUnitTest` und `:app:lintDebug` im Offline-Modus aus.
  Bei fehlender Toolchain den konkreten Fehler und offene Prüfungen nennen.
- Prüfungen und Exit-Codes auswerten. Eigene Fehler beheben und erneut testen.
  Nach drei erfolglosen Versuchen Ursache, Befehle und Ergebnis festhalten.
- Android-Arbeit nur bei erfolgreichem Gate als geprüft abschließen. Bei
  bestehenden Lint-Fehlern oder fehlender Toolchain `BLOCKIERT` mit konkretem
  Grund und bereits erledigten Schritten melden. Keine Fehler verbergen.
- Bei größeren Änderungen den `runner` für eine unabhängige Ausführung der
  passenden Prüfungen einsetzen. Der `reviewer` beurteilt Code und tatsächliche
  Prüfergebnisse. Bei kleinen Änderungen genügt die eigene Prüfung.
- UI- und SAF-Verhalten bei relevanten Änderungen zusätzlich mit
  `python tools/quality_check.py --mode ui` oder auf einem Gerät prüfen.
  Fehlende Gerätetests ausdrücklich nennen.

## Dokumentation und Ergebnis

- Dauerhafte Entscheidungen in `docs/decisions.md` festhalten. Das Wiki mit
  Quellen pflegen und `docs/wiki/index.md` aktuell halten. Keine Notiz für jede
  Kleinigkeit erstellen.
- Modellzuordnung steht in `.opencode/opencode.json` und `.opencode/agents/`.
  Kurze längere Zusammenfassungen bei Bedarf an `summarizer` geben.
- Ergebnis knapp mit Änderungen, tatsächlich ausgeführten Prüfungen und
  verbleibenden Einschränkungen melden.
- Auf ausdrücklichen Wunsch des Nutzers (24.12.2026, für die Automation
  bestätigt am 25.12.2026): Nach jeder App-Verbesserung den vollständigen
  Änderungsumfang (Code, Tests, Doku, Werkzeuge) committen und auf
  `origin/master` pushen. Zusätzlich die APKs für den Handy-Download in der
  GitHub-Release aktualisieren: Version in
  `PlaylistSync/app/build.gradle.kts` erhöhen, Debug- und Release-APK bauen,
  die Release-APK kurz auf dem Emulator prüfen und beide mit
  `gh release upload <tag> <pfade> --clobber` ersetzen (Assets
  `app-debug.apk`, `app-release.apk`); Release-Titel und Notizen mit
  `gh release edit` pflegen. Nur bei erfolgreichem Gate veröffentlichen und
  keine Geheimnisse oder Testartefakte (z. B. `.test-artifacts/`) einchecken.
- „Fertig“ heißt veröffentlicht – für interaktive Sessions und die
  tägliche Automation gleichermaßen: Erst wenn das passende Gate grün ist,
  werden ausschließlich die im jeweiligen Lauf selbst geänderten Dateien
  committet und gepusht; bei App-Code, Ressourcen oder Gradle kommt der
  APK-Release-Ablauf oben dazu, bei reinen Doku-/Werkzeug-Änderungen
  genügen Commit + Push ohne Version-Bump und APK-Release. Vor Start und
  vor dem Commit `git status` prüfen: Fremde uncommittete Änderungen nie
  mitnehmen oder überschreiben. Bei rotem Gate, fehlender Toolchain,
  unklarem Diff oder fremden Änderungen nicht pushen, sondern nur kurz
  berichten (geprüft/geändert/offen/blockiert).

## Fortschritt bei längeren Aufgaben

- An Phasenwechseln und vor einer notwendigen Unterbrechung einen Stand mit
  `python tools/work_checkpoint.py save <name> --goal <ziel> --next <schritt>`
  speichern. `--done`, `--check` und `--blocker` bei Bedarf wiederholen.
- Einen bestehenden eigenen Stand mit `--update` und vollständigem aktuellem
  Inhalt aktualisieren. Fremde Übergaben erhalten. Mit `list` und `show <name>`
  den Stand lesen und gegen den aktuellen Code prüfen.

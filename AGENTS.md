# AGENTS.md – PlaylistSync Workspace

## 1. Projekt

`PlaylistSync/` ist eine native Android-App mit Kotlin und Jetpack Compose.

- Min SDK: 29
- Compile SDK: 36
- Target SDK: 36
- Architektur und Konventionen aus dem bestehenden Projekt übernehmen.
- Änderungen müssen wartbar, nachvollziehbar und vollständig sein.

### Produktziel

Die App verarbeitet öffentliche Spotify-Playlist-Links und verwaltet
lokale Audiodateien in einem vom Nutzer ausgewählten SAF-Ordner.

Vorgesehene Funktionen

- Öffentliche Playlist-Metadaten anzeigen.
- Tracks den lokal verfügbaren, rechtmäßig nutzbaren Audiodateien zuordnen.
- Unterstützte Audiodateien in MP3, WAV oder FLAC konvertieren.
- Dateien über das Storage Access Framework speichern.
- Änderungen durch eine manuell ausgelöste Aktualisierung abgleichen.

### Verbindliche Produktgrenzen

- Kein Nutzer-Login.
- Keine Spotify-Client-ID und kein Client-Secret.
- Kein Spotify-Premium erforderlich.
- Kein eigener Server.
- Kein automatischer Playlist-Abgleich beim App-Start.
- Keine stillschweigende Erweiterung des Produktumfangs.
- Nutzungsrechte und Bedingungen externer Dienste berücksichtigen.

Bei Widersprüchen zur ursprünglichen Spezifikation diese
Produktgrenzen beachten und den Konflikt dokumentieren.

### Dokumentation

- `docs/app-spec.md` enthält die Produktspezifikation.
- `docs/decisions.md` enthält technische Entscheidungen.
- `README.md` enthält Projektübersicht und Arbeitsabläufe.

Vor relevanten Änderungen die passenden Abschnitte lesen.

---

## 2. Arbeitsweise

### Vor jeder Aufgabe

1. Benutzerziel und erwartetes Ergebnis bestimmen.
2. Relevante Projektdateien und vorhandene Entscheidungen lesen.
3. Bestehende Implementierung und Tests untersuchen.
4. Eine möglichst kleine, vollständige Lösung auswählen.
5. Änderungen umsetzen und verfügbare Prüfungen ausführen.
6. Ergebnis und verbleibende Einschränkungen zusammenfassen.

### Umfang

- Nur Änderungen vornehmen, die für die Aufgabe erforderlich sind.
- Bestehende funktionierende Implementierungen erhalten.
- Keine großflächigen Umbenennungen ohne konkreten Nutzen.
- Keine zusätzlichen Frameworks ohne nachvollziehbaren Bedarf.
- Keine fremden Änderungen überschreiben.
- Bei unklaren Anforderungen zuerst vorhandene Dokumentation prüfen.
- Bei wesentlichen ungelösten Produktentscheidungen nachfragen.

### Selbstständig weiterarbeiten

- Den erteilten Auftrag bis zu einem überprüften Ergebnis bearbeiten.
  Keine Zwischenantwort mit der Aufforderung „weiter“ oder „ja“ beenden.
- Bei einer offenen Frage zuerst prüfen, ob Dokumentation oder bestehender
  Code sie beantwortet. Bei kleinen reversiblen Entscheidungen eine sinnvolle
  Annahme treffen und bei Bedarf dokumentieren.
- Bei einer wesentlichen Entscheidung die Frage und Optionen knapp formulieren.
  Bis zur Antwort an unabhängigen, bereits beauftragten Teilaufgaben arbeiten.
  Die von der Antwort abhängigen Schritte zurückstellen.
- Das OpenCode-Tool `question` pausiert die Ausführung. Wenn es benötigt wird,
  zuerst unabhängige Arbeit erledigen oder geeignete Hintergrund-Subagenten
  für klar abgegrenzte Aufgaben starten, sofern verfügbar.
- Bei Werkzeugfehlern einen passenden alternativen Prüfweg versuchen.
  Bei Rate-Limits verfügbare konfigurierte Alternativen nutzen.
- Fortschritt kurz melden und danach weiterarbeiten. Erst abschließen, wenn
  das Auftragsziel erreicht ist oder alle sinnvollen nächsten Schritte blockiert
  sind. Im Blockerfall die konkrete benötigte Entscheidung nennen.
- Keine neuen, sachfremden Aufgaben beginnen, nur um beschäftigt zu bleiben.
  Hintergrundaufträge vor dem Abschluss auswerten, soweit das System dies erlaubt.

### Planung

- Kleine Aufgaben direkt bearbeiten.
- Bei komplexen Aufgaben einen kurzen Plan erstellen.
- Unabhängige Teilaufgaben dürfen parallel bearbeitet werden.
- Abhängigkeiten zwischen Arbeitsschritten berücksichtigen.
- Einen Plan während der Umsetzung bei neuen Erkenntnissen anpassen.

---

## 3. Geschwindigkeit und Werkzeugnutzung

### Parallelisierung

- Unabhängige Werkzeugaufrufe möglichst bündeln.
- Bei geeigneten Code-Mode-Aufrufen `Promise.allSettled` verwenden.
- Fehler einzelner Aufrufe ausdrücklich auswerten.
- Abhängige Schritte in der richtigen Reihenfolge ausführen.
- Für kleine Aufgaben keine unnötigen Agenten starten.

### Externe Prüfungen

- Vorhandene Prüfergebnisse und Dokumentation zuerst berücksichtigen.
- Für mehrere unabhängige Metadatenprüfungen vorhandene
  Python-Skripte bevorzugen.
- Bei geeigneten unabhängigen Prüfungen `ThreadPoolExecutor` nutzen.
- Parallelität begrenzen und Dienstvorgaben beachten.
- Zeitlimits und Fehlerbehandlung vorsehen.
- Bei wiederholten Fehlern keine endlosen Wiederholungen starten.

Vorhandene Prüfskripte

- `tools/check_deps.py`
- `tools/test_playlist.py`
- `tools/verify_ffmpeg.py`

Vor der Verwendung prüfen, ob das jeweilige Skript zur Aufgabe passt.

### Lang laufende Vorgänge

- Geeignete Vorgänge im Hintergrund ausführen.
- Keine eng getakteten Statusabfragen.
- Unabhängige Arbeit währenddessen fortsetzen.
- Ergebnisse vor Abschluss auswerten.

### Recherche

- Bekannte Fakten aus `docs/decisions.md` und `README.md` übernehmen.
- Versionsabhängige Angaben bei Bedarf anhand offizieller Quellen prüfen.
- Unbestätigte Annahmen ausdrücklich kennzeichnen.
- Rechercheergebnisse mit Datum und Quelle dokumentieren.

---

## 4. Technischer Stand

Die folgenden Angaben stammen aus dem dokumentierten Projektstand
vom Dezember 2026.

Vor Versionsänderungen die tatsächlichen Projektdateien prüfen.

### Android

- Android Gradle Plugin 8.13.2
- Gradle 8.13
- JDK 17
- Kotlin 2.3.21
- Compose BOM 2026.06.01
- Compose 1.11.4
- Material 3 1.4.0
- Compile SDK 36
- Target SDK 36
- Min SDK 29

### Python und Chaquopy

- Chaquopy 17.2.0
- Python 3.14
- yt-dlp als Python-Abhängigkeit

### Audio

- `dev.ffmpegkit-maintained:ffmpeg-kit-audio:8.1.9`

Benötigte Audioformate

- MP3
- WAV
- FLAC

### Abhängigkeiten

- Versionskatalog und Build-Dateien als tatsächliche Konfiguration lesen.
- Abhängigkeiten möglichst zentral verwalten.
- Keine Versionsnummern erfinden.
- Kompatibilität vor Versionsänderungen prüfen.
- Keine pauschalen Updates durchführen.
- Generierte Dateien nicht manuell bearbeiten.

---

## 5. Architektur und Implementierung

### Allgemein

- Bestehende Modulstruktur respektieren.
- Verantwortlichkeiten klar trennen.
- UI, Geschäftslogik und Datenzugriff getrennt halten.
- Schnittstellen nur bei erkennbarem Nutzen einführen.
- Bestehende Datenmodelle vor neuen Typen prüfen.
- Fehlerzustände explizit modellieren.

### Kotlin

- Idiomatisches Kotlin verwenden.
- Null-Sicherheit konsequent berücksichtigen.
- Unnötige `!!`-Operatoren vermeiden.
- Unveränderliche Daten bevorzugen.
- Coroutines für geeignete asynchrone Arbeit einsetzen.
- Blockierende Arbeit außerhalb des Main Threads ausführen.
- Cancellation respektieren.
- Exceptions gezielt behandeln.

### Jetpack Compose

- Bestehendes Designsystem verwenden.
- State möglichst auf die passende Ebene anheben.
- UI-Zustände eindeutig darstellen.
- Loading-, Empty-, Success- und Error-Zustände berücksichtigen.
- Seiteneffekte an geeignete Lifecycle-Ereignisse binden.
- Unnötige Recompositions vermeiden.
- Listen mit stabilen Schlüsseln versehen, wenn erforderlich.
- Barrierefreiheit und verständliche Beschriftungen berücksichtigen.
- Keine Netzwerk- oder Dateiarbeit direkt im Composable ausführen.

### State und Datenfluss

- Bestehende ViewModel-Konventionen übernehmen.
- UI-State möglichst über unveränderliche Zustände bereitstellen.
- StateFlow und Flow entsprechend der Projektarchitektur verwenden.
- Ereignisse und dauerhaften Zustand sauber unterscheiden.
- Wiederholte Aktionen und schnelle Mehrfachklicks berücksichtigen.
- Laufende Vorgänge abbrechbar gestalten, soweit sinnvoll.

### Dateiverarbeitung

- SAF-URIs entsprechend Androids Dokumentmodell behandeln.
- Keine festen Dateisystempfade für SAF-Dokumente voraussetzen.
- Dateinamen normalisieren.
- Namenskonflikte berücksichtigen.
- Temporäre Dateien zuverlässig aufräumen.
- Fehler bei Schreibvorgängen sichtbar behandeln.
- Bestehende Nutzerdaten erhalten.

### Externe Dienste

- Externe Daten als potenziell unvollständig behandeln.
- Fehlende Felder und unerwartete Antworten berücksichtigen.
- Timeouts und kontrollierte Wiederholungen vorsehen.
- Fehlerzustände verständlich an die UI weitergeben.
- Bestehende dokumentierte Integrationen respektieren.
- Nur rechtmäßig nutzbare Inhalte verarbeiten.
- Keine Umgehung von Zugriffsbeschränkungen implementieren.

---

## 6. Qualitätsregeln

### Verbindlich

- Relevante Dateien vor Änderungen lesen.
- Bestehende Konventionen einhalten.
- Keine unvollständigen Platzhalter als fertige Lösung ausgeben.
- Keine erfundenen Bibliotheken oder API-Aufrufe verwenden.
- Randfälle berücksichtigen.
- Fehlerbehandlung mitdenken.
- Passende Tests ergänzen oder anpassen.
- Verfügbare Prüfungen tatsächlich ausführen.
- Nicht ausgeführte Prüfungen ausdrücklich nennen.
- Keine erfolgreichen Builds oder Tests behaupten, die nicht liefen.

### Codequalität

- Verständliche Namen verwenden.
- Funktionen auf eine klare Aufgabe begrenzen.
- Duplizierung bei tatsächlichem Wiederholungsbedarf reduzieren.
- Abstraktionen nur bei erkennbarem Nutzen einführen.
- Kommentare für Gründe und komplexe Entscheidungen verwenden.
- Offensichtlichen Code nicht zusätzlich kommentieren.

### Abschlusskriterien

Eine Aufgabe ist abgeschlossen, wenn

- die angeforderte Funktion umgesetzt ist,
- relevante Randfälle berücksichtigt sind,
- verfügbare Prüfungen ausgewertet wurden,
- keine bekannten unbehandelten Fehler verbleiben,
- Einschränkungen transparent dokumentiert sind.

---

## 7. Prüfstrategie

### Umgebung prüfen

- Die Verfügbarkeit von JDK und Android SDK bei Bedarf prüfen.
- Ohne vollständige Toolchain keine aussichtslosen Builds starten.
- Gradle-Dateien und Versionsangaben statisch abgleichen.
- Relevante unabhängige lokale Tests und Prüfskripte ausführen.
- Statische Prüfung ersetzt keine Kompilierung oder Android-Tests.

### Mit verfügbarer Android-Toolchain

- Vorhandene Gradle-Tasks verwenden.
- Relevante Unit-Tests ausführen.
- Kotlin-Kompilierung prüfen.
- Geeignete Android-Lint-Prüfungen ausführen.
- Bei UI-Änderungen passende Compose-Tests berücksichtigen.
- Ergebnisse und Fehler korrekt dokumentieren.

### Testschwerpunkte

- Eingabevalidierung
- Datenverarbeitung
- Fehlerzustände
- State-Übergänge
- Abbruch und Wiederholung
- Dateinamenskonflikte
- Umgang mit fehlenden Metadaten
- Manuell ausgelöster Abgleich
- Verhalten bei unvollständigen Ergebnissen

### Fehlerbehandlung bei Prüfungen

- Fehlgeschlagene Prüfungen untersuchen.
- Eigene Änderungen bei Bedarf korrigieren.
- Bestehende Fehler getrennt dokumentieren.
- Fehlende Werkzeuge als Umgebungsgrenze kennzeichnen.
- Prüfungen nach relevanten Korrekturen wiederholen.

---

## 8. Modell- und Agentenrouting

Die tatsächliche Modellzuordnung wird in der OpenCode-Konfiguration
und den Agentendateien gepflegt.

Diese Dokumentation beschreibt die gewünschte Rollenverteilung.

### Standardaufgaben

`build` und `runner`

- Kleine Änderungen
- Antworten auf einfache Projektfragen
- Dokumentationspflege
- Ausführung vorhandener Prüfungen
- Überschaubare Implementierungen

Bevorzugtes Modell

`opencode/nemotron-3.5-lightning-free`

### Komplexe Aufgaben

`heavy`

- Architekturentscheidungen
- Komplexe Implementierungen
- Schwierige Fehleranalysen
- Umfangreiche Refactorings
- Änderungen über mehrere Schichten

Bevorzugtes Modell

`opencode/subq-savant-1.4-free`

Bei komplexen Änderungen darf `heavy` die Implementierung
vollständig übernehmen.

### Recherche und Koordination

`general`

- Dokumentationsrecherche
- Zusammenfassung unabhängiger Ergebnisse
- Koordination klar abgegrenzter Teilaufgaben

Bevorzugtes Modell

`opencode/muse-ember-1.1-free`

### Review

`reviewer`

- Änderungen auf Korrektheit prüfen
- Regressionen erkennen
- Fehlende Tests identifizieren
- Befunde mit Datei und Zeile angeben

Bevorzugtes Modell

`opencode/deepseek-v4.1-flash-free`

Alternative

`opencode/subq-savant-1.4-free`

### Routing-Regeln

- Kleine Aufgaben direkt erledigen.
- Bei komplexen Aufgaben `heavy` einsetzen, wenn dessen Fähigkeiten helfen.
- Review bei größeren oder risikoreichen Änderungen einsetzen.
- Reviewer sollen keine Dateien verändern.
- Ergebnisse von Teilaufgaben vor der Integration prüfen.
- Bei fehlender Modellverfügbarkeit verfügbare Alternativen nutzen.
- Modellnamen mit dem tatsächlichen OpenCode-Katalog abgleichen.
- Keine Modellleistung allein aus dem Namen ableiten.

---

## 9. Modell-Fallback

### Ziel

Aufgaben bei vorübergehenden Modelllimits möglichst fortsetzen.

### Grundsätze

- Fallbacks nach Rolle priorisieren.
- Komplexe Aufgaben möglichst mit leistungsfähigem Modell fortsetzen.
- Nicht bei jedem Fehler das Modell wechseln.
- Quota- und Rate-Limit-Fehler gezielt behandeln.
- Wiederholte Wechsel begrenzen.
- Bei erschöpfter Kette den Zustand verständlich melden.
- Modellwechsel im verfügbaren Log nachvollziehbar halten.

### Prioritäten

Einfache Aufgaben

1. Nemotron 3.5 Lightning
2. Ein verfügbares schnelles Alternativmodell

Komplexe Aufgaben

1. SubQ Savant 1.4
2. Ein geeignetes leistungsfähiges Alternativmodell

Review

1. DeepSeek V4.1 Flash
2. SubQ Savant 1.4

### Bestehendes Plugin

Die vorhandene Installation des Model-Fallback-Plugins
und die bestehende `model-fallback.json` berücksichtigen.

Vor Änderungen

- Installierte Plugin-Version prüfen.
- Unterstützte Optionen in der Plugin-Dokumentation prüfen.
- Vorhandene Modellkette lesen.
- Verhalten beim Wechsel nachvollziehen.

Das gewünschte Verhalten von
`restoreChainHeadOnNewPrompt: false` beibehalten, sofern die
installierte Plugin-Version diese Option unterstützt.

Die tatsächliche Konfiguration bleibt in den dafür vorgesehenen Dateien.

---

## 10. Skills und wiederkehrende Abläufe

Vorhandene Projekt-Skills bei passender Aufgabe nutzen.

### Projekt-Skills

- `fast-workflow`
- `playlistsync-build-check`
- `playlistsync-regression-check` für lokale Zustände, Abgleich und Speicherung
- `playlistsync-spotify-embed`

### Koordination und Planung

- `delegation`
- `orchestrate`
- `lead-task`
- `implement-with-subagents`
- `to-plan`
- `sharpen`

### Android und Kotlin

- `jetpack-compose-performance`
- `edge-to-edge`
- `anr-audit-and-fix`
- `compose-state-and-effects`
- `kotlin-concurrency-and-flow`
- `compose-component-design`
- `kotlin-api-design`
- `gradle-run`

### Nutzung

- Nur relevante Skills laden.
- Verfügbarkeit und Inhalt vor Verwendung prüfen.
- Projektregeln und Benutzerauftrag berücksichtigen.
- Keine unnötigen Agentenketten erzeugen.
- Ergebnisse auf Übereinstimmung mit dem Projekt prüfen.
- Nach Änderungen an OpenCode-Konfigurationen die dokumentierte
  Aktualisierungsmethode der installierten Version verwenden.

---

## 11. Dokumentation

- `docs/app-spec.md` beschreibt Produktanforderungen.
- `docs/decisions.md` dokumentiert technische Entscheidungen.
- `README.md` beschreibt Einrichtung und Nutzung.
- Diese Datei enthält dauerhaft geltende Arbeitsregeln.

### Änderungen dokumentieren

Dokumentation aktualisieren, wenn sich

- Produktverhalten,
- Architektur,
- externe Abhängigkeiten,
- Prüfabläufe oder
- wichtige technische Entscheidungen

ändern.

Keine Dokumentation für unverändertes Verhalten unnötig erweitern.

---

## 12. Review

Bei größeren Änderungen ein unabhängiges Review durchführen,
wenn ein geeigneter Reviewer verfügbar ist.

### Prüfkriterien

1. Erfüllung der Anforderungen
2. Korrektheit
3. Fehler- und Randfälle
4. Android-Lifecycle
5. Nebenläufigkeit
6. Datenintegrität
7. Wartbarkeit
8. Testabdeckung

### Befunde

- Nach Bedeutung sortieren.
- Datei und Zeile nennen.
- Konkrete Auswirkung erklären.
- Nur nachvollziehbare Probleme melden.
- Berechtigte Befunde vor Abschluss bearbeiten.

---

## 13. Ergebnisformat

Am Ende einer Aufgabe kurz berichten

### Erledigt

- Wesentliche Änderungen

### Prüfung

- Tatsächlich ausgeführte Prüfungen
- Ergebnisse

### Offen

- Nur vorhandene Einschränkungen oder verbleibende Fehler

Keine unnötigen technischen Details bei einfachen Aufgaben.

---

## 14. Projektstruktur

```text
.opencode/
  agents/
  skills/
  commands/

docs/
  app-spec.md
  decisions.md

tools/
  check_deps.py
  test_playlist.py
  verify_ffmpeg.py

PlaylistSync/
  Android-Projekt

README.md
AGENTS.md
```

Vorhandene Struktur prüfen, bevor neue Verzeichnisse angelegt werden.

---

## 15. Prioritäten bei Zielkonflikten

1. Ausdrücklicher Benutzerauftrag
2. Verbindliche Produktanforderungen
3. Korrektheit und Erhalt vorhandener Daten
4. Kompatibilität mit bestehender Architektur
5. Überprüfbarkeit und Wartbarkeit
6. Geschwindigkeit und Modellkosten

Bei wesentlichen Konflikten die Entscheidung nachvollziehbar
dokumentieren.

## Ergänzende Arbeitsabläufe

- Für größere Architekturpläne `gstack-plan-eng-review` verwenden.
- Für spezifikationsorientierte Reviews `matt-code-review`, für einen
  allgemeinen Diff-Review `gstack-review` wählen.
- Für unklare Feature-Anforderungen `gstack-spec` einsetzen.
- Bei schwer reproduzierbaren Fehlern `matt-diagnosing-bugs` nutzen.
- Für testgetriebene Änderungen `matt-tdd` verwenden, wenn ein sinnvoller
  Testpfad vorhanden ist. Bei Domänenbegriffen `matt-domain-modeling` nutzen.
- Für komplexe Aufgaben `pstack-figure-it-out`, bei Bedarf
  `pstack-work-log` und `pstack-independent-progress` heranziehen.
- Für Wissenspflege `llm-wiki` nutzen und zuerst `docs/wiki/index.md` lesen.
- Pro Aufgabe nur passende Skills laden. Bestehende Projektregeln und
  Benutzeraufträge gelten weiterhin. Quellen und Anpassungen stehen in
  `docs/agent-workflows.md`.

## Second Brain

- Für projektbezogene Wissensfragen bei Bedarf `docs/wiki/index.md` lesen.
- Originalquellen bei wichtigen Aussagen prüfen. `docs/decisions.md` und
  `docs/app-spec.md` bleiben maßgeblich.
- Dauerhafte Erkenntnisse mit Quellen im Wiki pflegen. Bei kleinen Aufgaben
  keine zusätzlichen Notizen erzeugen.
- `/brain-query`, `/brain-ingest`, `/brain-lint` und `/brain-handoff`
  stehen für gezielte Wissensarbeit und längere Übergaben bereit.

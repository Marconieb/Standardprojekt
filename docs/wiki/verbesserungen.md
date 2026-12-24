# Setup-Verbesserungen

Vorschläge zur Prüfung, Stand 2026-12-24. Sie sind noch keine beschlossenen
Änderungen an der App oder der Modellkonfiguration.

## Priorität 1

- **Reproduzierbare lokale Prüfungen** ausbauen. Gezielte Tests für Index-
  Konsistenz, abgebrochene Schreibvorgänge und UI-Zustände liefern direkt
  verwertbares Feedback. Vorhandene Tests und verfügbare Toolchain prüfen.
- **Modellwahl messen.** Drei bis fünf repräsentative Aufgaben mit denselben
  Abnahmekriterien vergleichen. Dauer, erfolgreiche Prüfungen und nötige
  Korrekturen notieren. Freie Modelle können sich in Verfügbarkeit ändern.

## Priorität 2

- **Doppelte Abläufe reduzieren.** Für ein Review entweder den allgemeinen
  Diff-Review oder die Prüfung gegen Spezifikation und Konventionen wählen.
- **Übergaben nutzen.** Lange Aufgaben mit Ziel, Stand, Belegen und nächstem
  Schritt festhalten. Kurze Aufgaben brauchen keine Übergabedatei.
- **Wiki gelegentlich prüfen.** Nach Änderungen an Architektur oder
  Produktentscheidungen `/brain-lint` ausführen und betroffene Seiten aktualisieren.

## Quellen

- [Arbeitsregeln](../../AGENTS.md)
- [Agent-Workflows](../agent-workflows.md)
- [Architekturübersicht](architektur.md)

## Umgesetzt am 24.12.2026

- [Modellvergleich](modellvergleich.md) durchgeführt und Rollen angepasst.
- Lokale Speicher- und Matching-Tests ergänzt und mit Gradle ausgeführt.
- Design-, Browser- und Desktop-Abläufe unter [Werkzeuge](../agent-tools.md) dokumentiert.

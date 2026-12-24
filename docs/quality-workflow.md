# Qualitäts- und Arbeitsablauf

## Lokale Prüfung

Aus dem Projektordner `python tools/quality_check.py --mode quick` ausführen.
Der Lauf prüft Wiki-Verweise, Skill-Testfälle und Git-Diff-Formatierung.
`--mode android` und `--mode all` ergänzen lokale Android-Unit-Tests über Gradle
mit `--offline`. Dazu müssen JDK, Android SDK und Abhängigkeiten vorhanden sein.
Geräte- und visuelle Tests sind gesondert durchzuführen.

In OpenCode steht `/quality` zur Verfügung. Bei Änderungen am Android-Code
den Android-Modus wählen. Fehlerursachen untersuchen und nach Korrekturen die
betroffenen Tests wiederholen. Bereits vorhandene Fehler getrennt melden.

## Skill-Auswahl

`tools/skill-routing-cases.json` enthält zehn Aufgaben ohne Skill-Namen und
zulässige Treffer. `python tools/test_skill_routing.py` prüft lokal die Testdaten.
Mit `--live` führt das Skript für jede Aufgabe eine OpenCode-Sitzung aus und
wertet tatsächlich abgeschlossene Skill-Aufrufe aus. Es verwendet den
Agenten `skill-probe` ohne Schreibwerkzeuge. Ergebnisse liegen unter
`tools/agent-tools/artifacts/`. Live-Aufrufe senden Projektanweisungen und
Skill-Beschreibungen an den konfigurierten Modellanbieter und nutzen dessen
Kontingent. Vor einem Live-Lauf Zustimmung für diese Datenübertragung einholen.

Ein Treffer bedeutet mindestens einen erwarteten Skill. Die Auswahl kann
weitere Skills enthalten und sich zwischen Modellläufen ändern. Die Tests
bewerten die Auswahl, die Aufgabenlösung wird nicht ausgeführt.

## Lange Aufgaben

Für längere Unterbrechungen `/brain-handoff <Aufgabe>` verwenden. Die Notiz
enthält Ziel, Fortschritt, Entscheidungen, Prüfergebnisse und nächsten Schritt.
Bei der Fortsetzung die Notiz und relevante Originalquellen lesen. Kurze
Aufgaben benötigen keine zusätzliche Übergabe.

## Verbindlicher Android-Abschlusscheck

`python tools/quality_check.py --mode android` führt `:app:assembleDebug`,
`:app:testDebugUnitTest` und `:app:lintDebug` mit `--offline` aus. Ein Fehler
führt zu einem Exit-Code ungleich null. Berichte liegen unter
`PlaylistSync/app/build/reports/`. Bei bestehenden Fehlern den Ausgangsstand
festhalten und den Abschlusscheck als blockiert melden.

Der am 24.12.2026 geprüfte Ausgangsstand bestand Build und Unit-Tests, während
Lint drei Fehler und zwanzig Warnungen meldete. Gerätetests bleiben gesondert.
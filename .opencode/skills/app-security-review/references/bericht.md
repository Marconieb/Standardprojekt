# Sicherheitsbericht

## Zusammenfassung

Nenne Prüfbereich, Version oder Commit, Datum, Umgebung und wichtigste Risiken. Gib an, ob nur Quellcode geprüft wurde oder auch lokale Tests liefen. Beschreibe Einschränkungen und die nächsten Schritte.

## Abdeckung

| Bereich | Status | Nachweis oder Einschränkung |
| --- | --- | --- |
| Beispiel: Objektberechtigungen | Teilweise geprüft | API-Routen geprüft, Exportdienst ohne Testzugang |

Nutze geprüft, teilweise geprüft, ungeprüft oder nicht anwendbar. Halte auch relevante Bereiche ohne Befund fest.

## Befunde

Für jeden eigenständigen Befund erfassen

- **ID und Titel** mit kurzer Beschreibung der Ursache.
- **Schweregrad und Sicherheit der Einschätzung** getrennt angeben. Bewerte Auswirkung, Erreichbarkeit, erforderliche Rechte, betroffene Daten und vorhandene Schutzmaßnahmen. Begründe die Einstufung.
- **Fundstelle** mit Dateipfad, Zeilen und betroffener Route oder Funktion.
- **Beleg** mit nachvollziehbarem lokalen Test oder Codepfad. Kennzeichne Annahmen und unbestätigte Hinweise. Schwärze sensible Werte.
- **Auswirkung** mit einem konkreten, knappen Missbrauchsszenario.
- **Korrektur** mit Ursache, Änderung und betroffenen Dateien.
- **Verifikation** mit Testname oder Befehl, Ergebnis und etwaigen Einschränkungen.
- **Status** offen, behoben und verifiziert, behoben und ungeprüft oder akzeptiertes Restrisiko. Akzeptanz nur bei tatsächlicher Entscheidung des Verantwortlichen angeben.

## Priorisierung

Kritische und hohe Risiken zuerst behandeln. Wenn ein CVSS-Wert verlangt wird, Version, Vektor und Annahmen nennen. Bei fehlenden Informationen keine Scheingenauigkeit erzeugen. Gruppiere Duplikate nach gemeinsamer Ursache und nenne alle belegten betroffenen Stellen.

## Abschluss

Liste ausgeführte Prüfungen mit Ergebnis, nicht ausgeführte Prüfungen mit Grund und verbleibende Maßnahmen nach Priorität auf. Kennzeichne Befunde aus Scannern ohne Bestätigung als Hinweise. Eine erfolgreiche Testsuite belegt nur die ausgeführten Prüfungen.

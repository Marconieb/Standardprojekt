# Modellvergleich vom 24.12.2026

Drei kleine, isolierte JavaScript-Aufgaben wurden mit OpenCode 2.6.7
ausgeführt. Die Aufgaben prüften Eingabenormalisierung, Zustandsreduktion und
Fortschrittswerte. Die Tests blieben unverändert. Alle neun Durchläufe bestanden.

| Modell | Bestanden | Mittlere Laufzeit |
|---|---:|---:|
| DeepSeek V4.1 Flash Free | 3/3 | 11,4 s |
| Muse Ember 1.1 Free | 3/3 | 13,5 s |
| Nemotron 3.5 Lightning Free | 3/3 | 33,4 s |

Die Laufzeit enthält CLI- und Modellwartezeit. Die Stichprobe ist klein und
misst keine Android-Architekturqualität. SubQ erschien im lokalen Modellkatalog
dieses Durchlaufs nicht. Verfügbarkeit kann sich mit Konto und Zeitpunkt ändern.

## Einordnung

DeepSeek ist ein sinnvoller Startpunkt für kurze Implementierungen. Muse bleibt
eine verfügbare Alternative für längere Aufgaben, deren Qualität separat geprüft
werden sollte. Bei wichtigen Änderungen weiterhin echte Projekttests nutzen.

Wiederholung mit `tools/benchmark-models.ps1`. Die Aufgaben und Messmethode
stehen in [Werkzeugdokumentation](../agent-tools.md).

## Beobachtung beim Skill-Live-Test

Die Skill-Testsessionen lieferten am 24.12.2026 keine abgeschlossenen
Skill-Aufrufe innerhalb des Zeitlimits. Lokale Sitzungsmetadaten zeigten
wiederholte Modellwechsel; das zeitgleiche Fallback-Protokoll enthielt
429-Meldungen. Eine Trefferquote lässt sich daraus nicht bestimmen. Der
globale Fallback wurde für diese Projektprüfung nicht verändert.

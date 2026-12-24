# PlaylistSync Second Brain

Das Wiki ist die gepflegte Wissensübersicht für dieses Projekt. Es verknüpft
vorhandene Quellen und hält wiederverwendbare Erkenntnisse fest.

## Ebenen

1. Quellen bleiben in ihren ursprünglichen Dateien. Die Quellenliste steht in
   [quellen.md](quellen.md). Neue externe Notizen nur mit Herkunft und Datum ablegen.
2. Wiki-Seiten enthalten überprüfbare Zusammenfassungen und Links zu Quellen.
3. Diese Datei beschreibt die Pflege. Verbindliche Produktentscheidungen stehen
   weiterhin in `docs/decisions.md` und Anforderungen in `docs/app-spec.md`.

## Ablauf

- Fragen mit [index.md](index.md) beginnen. Nur relevante Seiten lesen.
- Neue Erkenntnisse gezielt mit `/brain-ingest <Pfad>` einarbeiten.
- Mit `/brain-lint` Links und Widersprüche prüfen.
- Für längere Unterbrechungen `/brain-handoff <Aufgabe>` verwenden.
- Quellen nicht durch die Wiki-Pflege verändern. Widersprüche mit beiden
  Quellen kennzeichnen und bei wesentlichen Entscheidungen klären.
- Nur dauerhafte Erkenntnisse speichern. Laufende Aufgaben gehören in eine
  Übergabenotiz. Das [Log](log.md) hält wesentliche Wiki-Änderungen fest.

## Seitenformat

Titel, kurze Zusammenfassung, Quellen mit relativen Links, Stand und gegebenenfalls
offene Fragen. Verwandte Seiten gegenseitig verlinken. Keine unbelegten Behauptungen
als bestätigte Fakten markieren.

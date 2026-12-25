---
name: code-graph
description: Use automatically at the start of any PlaylistSync (Kotlin) or tools/ (Python) code task, and whenever locating symbols, files, dependencies, usages or change impact - query the code graph before grep or reading whole files.
---

# Code-Graph (schnell finden statt suchen)

Vor jeder Suche im Code zuerst den Graphen fragen - ein Befehl ersetzt
mehrere grep-/Lese-Runden:

```sh
python tools/code_graph.py <Symbol>          # Definition, referenzierende Dateien, Tests, Impact
python tools/code_graph.py --impact <Symbol> # alle transitiv betroffenen Dateien
python tools/code_graph.py --file <Teil>     # Symbole + Zeilen einer Datei
python tools/code_graph.py --hot 15          # am haeufigsten referenzierte Symbole
python tools/code_graph.py --check           # Exit 1 = Graph veraltet, dann neu bauen
```

## Vorgehen

1. Abfrage ausfuehren (baut bei Aenderung der Quellen automatisch neu, ~0,1 s).
   Teiltreffer sind erlaubt; bei mehreren Treffern die Definitionen filtern.
2. Nur die genannten Dateien gezielt lesen - mit Zeilenangabe aus der Ausgabe
   (`read` mit offset/limit um die Zeile), nicht ganze Dateien.
3. Vor Aenderungen an viel genutzten Typen (z. B. `Models.kt`-Typen,
   `StorageManager`, `PlaybackController`) `--impact` ausfuehren und die
   betroffenen Tests gleich mit einplanen.
4. Automatisch aktuell: Das Plugin `.opencode/plugins/code-graph-autorebuild.js`
   baut den Graphen nach jeder `.kt`/`.py`-Änderung (edit/write) debounced neu -
   nicht von Hand nachlaufen. Nach Umbenennungen oder neuen Dateien nur kurz
   `--check` laufen lassen und die generierten Dateien
   (`tools/code-graph.json`, `docs/code-graph.md`) mitliefern.
5. Agenten ohne Shell (`research`): `docs/code-graph.md` bzw.
   `tools/code-graph.json` lesen; Frische per `--check` pruefbar, sonst
   veralteten Stand im Ergebnis kennzeichnen. Beide Dateien sind generiert
   und per `.gitignore` nicht im Repo - fehlt die Datei, erzeugt der
   Build-Agent sie mit einer Abfrage oder das Auto-Rebuild-Plugin neu.

## Grenzen (dann grep nutzen)

- Statische Regex-Auswertung: Call-Kanten (`callEdges`) sind heuristisch
  (Symbol im Deklarationsblock), keine Flussanalyse; Impact ist eine
  Obergrenze auf Dateiebene.
- Referenzen werden nur fuer distinktive Namen gezaehlt (Klassen oder >= 6
  Zeichen), damit Alltagsworte den Graphen nicht fluten.
- Reflection, Gson-Serialisierung, navigation/dynamic lookup sieht der Graph
  nicht - diese Faelle mit grep verifizieren.

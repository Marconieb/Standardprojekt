---
name: skill-improver
description: Use after substantial tasks, on demand, or autonomously when an evidenced improvement opportunity appears, to improve skills and model selection from routing results, verified lessons and quota/fallback logs - and log every change.
---

# Skills & Modelle selbst verbessern

Verbesserungen nur aus Evidenz, nie aus Vermutung. Pro Durchlauf hoechstens
eine Skill-Aenderung und eine Modell-Anpassung, wenn die Lage klar ist.

## Ablauf

1. **Stand pruefen:** `python tools/check_skills.py` (Frontmatter/Gate) und
   `python tools/test_skill_routing.py` (offline). Live-Messung nur bei
   Bedarf: `python tools/test_skill_routing.py --live` (kostet Quote;
   Artefakte unter `tools/agent-tools/artifacts/`).
2. **Evidenz sammeln:** Fehlleitungen aus Routing-Laeufen, wiederholte
   Rueckfragen/Fehler in der Session, verifizierte neue Fakten (z. B. Hook-,
   Tool- oder Build-Verhalten). Nicht verifiziert -> nicht eintragen.
3. **Skill verbessern:** Triggerwoerter in der `description` der betroffenen
   Skills anpassen und einen Routing-Fall in
   `tools/skill-routing-cases.json` ergaenzen; verifizierte Lektion als
   hoechstens 3 Zeilen in den besitzenden Skill schreiben (kurz halten).
4. **Modellwahl pruefen:** Fallback-Log
   `~/.local/share/opencode/log/model-fallback.log` und aktive Modelle
   (models tool, provider `opencode`) auswerten. Tiers:
   Qualitaet (`build`, `heavy`, `plan`) = starkes Modell; Tempo/Breite
   (`runner`, `research`, `skill-probe`, `summarizer`, `general`, `explore`)
   = Flash-Modell; Sofortantwort (`reviewer`, `jarvis`) = Lightning.
   Tote/unverfuegbare Modelle aus der globalen Fallback-Kette entfernen.
   Benchmark nur bei echtem Zweifel: `tools/benchmark-models.ps1`.
5. **Loggen:** Eintrag in `tools/skill-improvements.md` (Datum, Ausloeser,
   Aenderung, Evidenz) und bei Modell-/Strukturentscheidungen in
   `docs/decisions.md`. Danach `python tools/check_skills.py` und
   `python tools/test_skill_routing.py` erneut laufen lassen.

## Autonomie & Ideen

- Nach einer abgeschlossenen Aufgabe: eine naheliegende kleine Verbesserung
  aus Session-Evidenz oder dem Ideen-Backlog (`tools/skill-improvements.md`)
  selbst umsetzen - verifizieren + loggen, statt nur vorzuschlagen.
- Die taegliche Automation und `/idee` starten denselben Ablauf auch ohne
  Nutzerwunsch; der woecchentliche Retro bleibt die tiefere Pruefung.
- Rueckfrage an den Nutzer nur bei wesentlichen Entscheidungen: Produkt/
  Scope, destruktive Aenderungen, Ausgaben oder nennenswerter
  Quota-Verbrauch, Commits/Pushes/Releases.

## Grenzen

- Keine Skill-Aenderung ohne Routing-Fall oder verifizierte Lektion.
- Globale Config (`~/.config/opencode/`) nur minimal und reversibel aendern
  (z. B. toter Kettendeintrag), nie fremde Einstellungen umwerfen.
- Live-Routing/benchmarks laufen auf dieselbe Free-Quote wie die Arbeit -
  sparsam einsetzen, Ergebnis im Log vermerken.

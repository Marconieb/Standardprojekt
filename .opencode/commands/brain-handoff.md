---
description: "Aktuellen Arbeitsstand für eine Fortsetzung speichern"
---

Wähle einen eindeutigen kurzen Aufgabennamen. Speichere mit
`python tools/work_checkpoint.py save` Ziel, erledigte Schritte, tatsächliche
Prüfergebnisse, nächsten Schritt und offene Entscheidungen. Nutze die Optionen
`--goal`, `--done`, `--check`, `--next`, `--blocker`. Bei einem eigenen bereits
bestehenden Stand `--update` verwenden und den vollständigen Stand übergeben.
Beachte den Zusatz des Nutzers und erfinde keine Prüfergebnisse.

Aufgabe: $ARGUMENTS
# Entscheidungen

Die verbindliche Historie steht in [docs/decisions.md](../decisions.md).
Hier nur die häufig benötigten Orientierungspunkte zusammenfassen.

- Playlist-Abgleich wird manuell ausgelöst. Die ursprüngliche Spezifikation
  enthält hierzu einen dokumentierten Konflikt.
- Die dokumentierten Produktgrenzen sehen keinen verpflichtenden Nutzer-Login
  und keinen eigenen Server vor. Optionale Funktionen im aktuellen Stand prüfen.
- Der gemeinsame Musikordner und die Zuordnung in der App sind in den
  Entscheidungen zum Redesign beschrieben.
- Konten/Login sind vollständig entfernt (private Freunde-App); das Profil
  speichert nur einen lokalen Anzeigenamen, Einstellungen sind eine eigene
  Seite. Details in Runde 2 der Entscheidungen.
- Der Equalizer ist ein fester 10-Band-Software-DSP (Media3-AudioProcessor)
  im Player, unabhängig von den Bändern des Geräts.
- Online-Vorschläge und Autoplay mischen Deezer-Artist-Radio und
  YouTube-Auto-Mix anhand des lokalen Hörverlaufs und der Bibliothek.

Stand der Zusammenfassung: 2026-12-24. Bei Änderungen zuerst die verlinkte
Entscheidung und die Implementierung prüfen. Neue Entscheidungen dort festhalten.

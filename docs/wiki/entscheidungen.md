# Entscheidungen

Die verbindliche Historie steht in [docs/decisions.md](../decisions.md).
Hier nur die häufig benötigten Orientierungspunkte zusammenfassen.

- Playlist-Abgleich wird ausschließlich manuell ausgelöst; die ursprüngliche
  Spezifikation enthält hierzu einen dokumentierten Konflikt. Importierte
  Playlists lassen sich in der Detailansicht mit ihrer Quelle abgleichen.
- Kein Nutzer-Login, kein Konto, keine Cloud, kein eigener Server, keine
  Spotify-Client-ID/Secrets und kein Premium-Zwang.
- Keine Online-Wiedergabe, keine Online-Vorschläge/Empfehlungen/Radio und kein
  automatischer Playlist-Abgleich beim App-Start (v1.6.0).
- Gemeinsamer Musikordner mit Standard `/storage/emulated/0/Music/PlaylistSync`;
  Playlist-Zuordnung nur in der App. Ein früher konfigurierter SAF-Ordner
  bleibt erhalten und ist in den Einstellungen änderbar; Wechsel scannen sofort
  neu und erhalten Playlists.
- App-Daten liegen in `filesDir/playlist_sync_v2.json` (atomar). Alte
  Test-Playlists werden nicht migriert; die alte SAF-Ordner-Einstellung bleibt.
- Der Equalizer ist ein fester 10-Band-Software-DSP (Media3-AudioProcessor) im
  Player, unabhängig von den Bändern des Geräts.
- Warteschlange: aktueller/zuletzt gespielter Titel + nächste 10 Titel des
  Playlist-Kontexts, Nachfüllen in 10er-Blöcken bei ≤3 verbleibenden Titeln.
  Einfügen, Entfernen und Umsortieren gelten nur für die Sitzung und ändern
  keine Playlist; beim Start wird die Warteschlange neu aufgebaut. Kurze
  Playlists (≤5 Titel, auch 1 Titel) laufen endlos; dort sind Duplikate
  erlaubt, sonst wird ein bereits enthaltener Titel nicht eingefügt.
- Vor/Zurück springen direkt zum Nachbar-/vorherigen Titel; Überblendung mit
  Fade-in beim Wiederabspielen; EQ 10 Bänder logarithmisch (20 Hz–10 kHz),
  Bass bis +18 dB auf Low-Shelf 70 Hz + Peak 160 Hz.
- „Download nur über WLAN“ blockiert Import/Abgleich/Einzeldownload ohne
  WLAN; Bluetooth-Autostart startet die App nur für ausgewählte gekoppelte
  Geräte (standardmäßig aus). Cover werden aus dem Musikordner gelesen
  (Sidecar/eingebettet/MediaStore) und beim Download lokal abgelegt.
- Fehlende Dateien zeigen eine kurze Meldung und werden automatisch
  übersprungen (beim Laden und bei Wiedergabefehlern).
- Der Mini-Player ist überall außer im Vollbild-Player sichtbar; die
  Warteschlange ist eine Inhaltsseite und kein Overlay.

Details zu Umsetzung, Prüfungen und Einschränkungen (u. a. YouTube-Bot-Prüfung
bei yt-dlp) stehen in [docs/decisions.md](../decisions.md) und
[docs/app-spec.md](../app-spec.md).

Stand: 2026-12-27 (v1.6.3).

# Wiki-Log

- 2026-12-24: Grundstruktur und Projektüberblick aus vorhandener Dokumentation angelegt.
- 2026-12-24: Quellenregister, Architekturübersicht, Übergaben und Prüfablauf ergänzt.
- 2026-12-24: Neun Modellaufgaben ausgewertet und Agentenrollen angepasst.

- 2026-12-24: Lokale Qualitätsprüfung, Skill-Testfälle und Fortsetzung von Übergaben ergänzt. Android-Unit-Tests erfolgreich; Live-Skill-Stichprobe noch offen.

- 2026-12-24: Arbeitsregeln gekürzt und Android-Abschlusscheck erweitert. Build und Unit-Tests bestanden, Lint meldet im Ausgangsstand drei Fehler. Skill-Live-Test durch Zeitlimits und Modellwechsel ohne auswertbaren Treffer.

- 2026-12-24: Feedback-Runde umgesetzt: Profil/Einstellungen getrennt, Konten/Login entfernt, 10-Band-Software-Equalizer, Online-Suche mit Playlist-Import und Rauschfilter, geschmacksnahe Vorschläge/Autoplay, Absturz- und Fehlerpfade gehärtet. Dokumentiert in [docs/decisions.md](../decisions.md), Runde 2. Android-Gate (Build, Unit-Tests, Lint) erfolgreich; Emulator-Prüfung auf API 37 durchgeführt.

- 2026-12-24: Version 1.5.0 (versionCode 6) gebaut; GitHub-Release mit neuen APKs (`app-release.apk`, `app-debug.apk`) aktualisiert, da der Nutzer die App von dort aufs Handy lädt. Release-APK auf Emulator geprüft (Start, Online-Suche inkl. yt-dlp im R8-Build). Künftig Teil jedes Abschlusses laut AGENTS.md.

- 2026-12-25: Version 1.6.0 (versionCode 8): Neuaufbau als Offline-Player mit lokaler Bibliothek, Spotify-ähnlicher Warteschlange (Sitzung-only, Nachfüllen, Drag & Drop, Einfügen/Entfernen), editierbaren Playlists, festem Standard-Musikordner `Music/PlaylistSync` inkl. Audio-Berechtigung, erhaltenem SAF-Ordner und automatischem Sprung bei fehlenden Dateien. Online-Wiedergabe, Vorschläge, Radio und Start-Abgleich entfernt. Dokumentiert in [docs/decisions.md](../decisions.md), Runde 3; Android-Gate und Emulator-Prüfung erfolgreich.

- 2026-12-26: Version 1.6.1 (versionCode 9): Nur MP3/WAV/FLAC („Original“ entfernt), Standardformat in den Einstellungen (MP3 vorausgewählt, „Keines“ fragt einmal pro Download), Überblend-Balken repariert, Bassverstärkung unabhängig vom EQ und bis +18 dB, Ducking in 450 ms, Playlist-Cover = erstes Lied, Sperrbildschirm-Metadaten mit Cover, viel weniger Erklärungstext, Protokoll nur als Popup, Player farbiger mit Wisch zur Playlist-Bearbeitung. Dokumentiert in [docs/decisions.md](../decisions.md), Runde 4; Gates und Emulator-Durchlauf (API 37) erfolgreich.

- 2026-12-26: Version 1.6.2 (versionCode 10): Echte Spotify-artige Überblendung mit zwei Playern im Service (Befehle in `onConnect` als verfügbar anmelden, Reserve-Player ohne Audio-Fokus, eigener EQ-Prozessor je Player). Neue Bibliotheks-Playlist „Alle Songs“ mit endgültigem Löschen (Datei + alle Playlist-Einträge; Android-Löschdialog für fremde Dateien). Offline-Erkennung: Suche zeigt dann nur heruntergeladene Songs. Dokumentiert in [docs/decisions.md](../decisions.md), Runde 5; Gates und Emulator-Läufe (Überblendungs-Log, Offline-Filter) erfolgreich.

# Wiki-Log

- 2026-12-24: Grundstruktur und Projektüberblick aus vorhandener Dokumentation angelegt.
- 2026-12-24: Quellenregister, Architekturübersicht, Übergaben und Prüfablauf ergänzt.
- 2026-12-24: Neun Modellaufgaben ausgewertet und Agentenrollen angepasst.

- 2026-12-24: Lokale Qualitätsprüfung, Skill-Testfälle und Fortsetzung von Übergaben ergänzt. Android-Unit-Tests erfolgreich; Live-Skill-Stichprobe noch offen.

- 2026-12-24: Arbeitsregeln gekürzt und Android-Abschlusscheck erweitert. Build und Unit-Tests bestanden, Lint meldet im Ausgangsstand drei Fehler. Skill-Live-Test durch Zeitlimits und Modellwechsel ohne auswertbaren Treffer.

- 2026-12-24: Feedback-Runde umgesetzt: Profil/Einstellungen getrennt, Konten/Login entfernt, 10-Band-Software-Equalizer, Online-Suche mit Playlist-Import und Rauschfilter, geschmacksnahe Vorschläge/Autoplay, Absturz- und Fehlerpfade gehärtet. Dokumentiert in [docs/decisions.md](../decisions.md), Runde 2. Android-Gate (Build, Unit-Tests, Lint) erfolgreich; Emulator-Prüfung auf API 37 durchgeführt.

- 2026-12-24: Version 1.5.0 (versionCode 6) gebaut; GitHub-Release mit neuen APKs (`app-release.apk`, `app-debug.apk`) aktualisiert, da der Nutzer die App von dort aufs Handy lädt. Release-APK auf Emulator geprüft (Start, Online-Suche inkl. yt-dlp im R8-Build). Künftig Teil jedes Abschlusses laut AGENTS.md.

- 2026-12-25: Version 1.6.0 (versionCode 8): Neuaufbau als Offline-Player mit lokaler Bibliothek, Spotify-ähnlicher Warteschlange (Sitzung-only, Nachfüllen, Drag & Drop, Einfügen/Entfernen), editierbaren Playlists, festem Standard-Musikordner `Music/PlaylistSync` inkl. Audio-Berechtigung, erhaltenem SAF-Ordner und automatischem Sprung bei fehlenden Dateien. Online-Wiedergabe, Vorschläge, Radio und Start-Abgleich entfernt. Dokumentiert in [docs/decisions.md](../decisions.md), Runde 3; Android-Gate und Emulator-Prüfung erfolgreich.

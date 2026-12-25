# Projektüberblick

PlaylistSync ist eine native Android-App mit Kotlin und Jetpack Compose
(v1.6.0). Sie ist ein Offline-Musikplayer mit lokaler Bibliothek,
editierbaren Playlists und Spotify-ähnlicher Warteschlange. Spotify und Deezer
liefern nur Metadaten bzw. Playlist-Links; einzelne Songs und Playlist-Links
werden über yt-dlp heruntergeladen und im gemeinsamen Musikordner gespeichert.

Die Produktgrenzen bleiben verbindlich: kein Login/Konto, kein Server, keine
Spotify-Client-ID/Secrets, kein Premium-Zwang, keine Online-Wiedergabe, keine
Online-Vorschläge/Empfehlungen/Radio und kein automatischer Playlist-Abgleich
beim App-Start. Abgleiche sind manuell; Warteschlangen-Änderungen gelten nur
für die laufende Sitzung.

Aktuelle Anforderungen, Architektur und technische Entscheidungen stehen in den
Originaldokumenten. Bei Änderungen diese zuerst prüfen.

## Quellen

- [Spezifikation](../app-spec.md)
- [Entscheidungen](../decisions.md)
- [Architektur](architektur.md)
- [README](../../README.md)

Stand: 2026-12-25 (v1.6.0).

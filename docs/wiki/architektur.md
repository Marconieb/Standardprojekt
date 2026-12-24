# Architektur

Die Android-App ist nach Verantwortlichkeiten gegliedert. Für konkrete
Änderungen die betroffenen Dateien und Aufrufer im Quellcode prüfen.

| Bereich | Einstieg |
|---|---|
| App und Navigation | `MainActivity.kt`, `ui/AppRoot.kt` |
| Home und UI-Zustand | `ui/home/HomeFeedScreen.kt`, `ui/home/HomeViewModel.kt` |
| Playlist-Abgleich | `sync/PlaylistSyncManager.kt`, `sync/SyncForegroundService.kt` |
| Lokale Daten | `storage/AppPlaylistStore.kt`, `storage/StorageManager.kt` |
| Wiedergabe | `player/PlaybackController.kt`, `player/PlaybackService.kt`, `player/AudioFx.kt` |
| Datenmodelle | `model/Models.kt`, `model/PlaylistSource.kt` |
| Externe Metadaten | `spotify/SpotifyRepository.kt`, `deezer/DeezerRepository.kt` |

Pfade beziehen sich auf das [Java/Kotlin-Quellverzeichnis](../../PlaylistSync/app/src/main/java/com/example/playlistsync/).
Die Tabelle dient der Orientierung und wurde anhand vorhandener Dateien erstellt.

## Quellen

- [README](../../README.md)
- [Quellverzeichnis](../../PlaylistSync/app/src/main/java/com/example/playlistsync/)

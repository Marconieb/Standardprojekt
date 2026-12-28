# Architektur

Die Android-App ist nach Verantwortlichkeiten gegliedert. Für konkrete
Änderungen die betroffenen Dateien und Aufrufer im Quellcode prüfen. Die
Pfade beziehen sich auf
`PlaylistSync/app/src/main/java/com/example/playlistsync/`.

| Bereich | Einstieg |
|---|---|
| App und Navigation | `MainActivity.kt`, `PlaylistSyncApp.kt`, `ui/AppRoot.kt` |
| Home und UI-Zustand | `ui/home/HomeFeedScreen.kt`, `ui/home/HomeViewModel.kt` |
| Suche und Download-Ziel | `ui/search/SearchScreen.kt`, `download/YtDlpBridge.kt`, `download/AudioConverter.kt`, `model/DownloadQueueModels.kt`, `storage/DownloadQueueStore.kt` |
| Import und manueller Abgleich | `sync/PlaylistSyncManager.kt`, `sync/DownloadCancelToken.kt`, `spotify/SpotifyRepository.kt`, `deezer/DeezerRepository.kt` |
| Playlists und Detailansicht | `ui/detail/PlaylistDetailScreen.kt`, `storage/AppPlaylistStore.kt`, `storage/AppStoreCodec.kt`, `storage/LibraryLogic.kt` |
| Warteschlange und Player | `player/QueueLogic.kt`, `player/PlaybackController.kt`, `player/PlaybackService.kt`, `player/QueueSessionPlayer.kt`, `ui/player/QueueScreen.kt`, `ui/player/PlayerScreen.kt` |
| Musikordner und Scan | `storage/StorageManager.kt`, `storage/LocalLibrary.kt`, `storage/CoverStorage.kt` |
| Equalizer und Audio-Effekte | `player/AudioFx.kt`, `player/EqPresetCodec.kt`, `player/TenBandEqualizer.kt` |
| Netzwerkregel und Automation | `sync/DownloadPolicy.kt`, `system/BluetoothAutoStart.kt`, `system/BluetoothAutoStartPolicy.kt`, `system/BluetoothAutoStartReceiver.kt` |
| Datenmodelle | `model/Models.kt`, `model/DownloadQueueModels.kt`, `model/PlaylistSource.kt`, `model/OnlineModels.kt` |
| Persistenz | `filesDir/playlist_sync_v2.json` über `storage/AppPlaylistStore.kt`; Download-Warteschlange `filesDir/download_queue.json`; Einstellungen in `playlist_sync_settings` |

Die Warteschlange liegt als Inhaltsseite in `ui/AppRoot.kt`, damit Kopfzeile,
Mini-Player und Navigation sichtbar bleiben. Es werden ausschließlich lokale
Dateien aus dem Musikordner abgespielt. Die Download-Warteschlange wird
persistent in `filesDir/download_queue.json` geführt; die Sitzungs-Warteschlange
des Players wird zusätzlich über `QueueSessionPlayer` als MediaSession-Timeline
veröffentlicht.

## Quellen

- [README](../../README.md)
- [Spezifikation](../app-spec.md)
- [Entscheidungen](../decisions.md)
- [Quellverzeichnis](../../PlaylistSync/app/src/main/java/com/example/playlistsync/)

Stand: 2026-12-28 (v1.7.0).

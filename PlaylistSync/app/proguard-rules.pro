# R8/Proguard-Regeln (Release-Build ist seit v1.0 minifiziert).

# Gson parst die Datenklassen per Reflection - Klassennamen und Felder muessen
# erhalten bleiben, sonst sind playlist_index.json und die Python-Bridge
# im Release-Build kaputt.
-keep class com.example.playlistsync.model.** { *; }
-keep class com.example.playlistsync.storage.AppPlaylistStore$IndexedTrackAdapter { *; }
-keep class com.example.playlistsync.download.YtDlpBridge$YtCandidateJson { *; }
-keep class com.example.playlistsync.download.YtDlpBridge$DownloadedAudio { *; }
-keepattributes Signature, InnerClasses, *Annotation*

# Offizielle Gson-Empfehlung: alle @SerializedName-Felder behalten.
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

# Chaquopy, FFmpegKit und AndroidX bringen eigene consumer-rules with.
# IndexedTrack ist ein nullable Datenmodell; ältere JSON-Dateien dürfen
# Felder vermissen lassen – der IndexedTrackAdapter behandelt null-sichere
# Defaults, damit UI und Player nie an null-Feldern abstuerzen.
-keep class com.example.playlistsync.model.IndexedTrack { *; }
-keep class com.example.playlistsync.model.StoredPlaylist { *; }
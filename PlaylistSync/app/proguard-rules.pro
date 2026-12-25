# R8/Proguard-Regeln (Release-Build ist seit v1.0 minifiziert).

# Gson parst die Datenklassen der Python-Bridge per Reflection - Klassennamen
# und Felder muessen erhalten bleiben, sonst bricht die Suche/der Download
# im Release-Build.
-keep class com.example.playlistsync.download.YtDlpBridge$YtCandidateJson { *; }
-keep class com.example.playlistsync.download.YtDlpBridge$DownloadedAudio { *; }
-keepattributes Signature, InnerClasses, *Annotation*

# Offizielle Gson-Empfehlung: alle @SerializedName-Felder behalten.
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}

# Chaquopy, FFmpegKit und AndroidX bringen eigene consumer-rules mit.
# Der App-Datenbestand (playlist_sync_v2.json) wird vom eigenen, reflektionsfreien
# AppStoreCodec gelesen/geschrieben - dafuer sind keine Keep-Regeln noetig.

# PlaylistSync – App-Spezifikation (v1.6.0)

PlaylistSync ist eine private Android-App (Kotlin + Jetpack Compose) für Freunde:
ein **Offline-Musikplayer** mit lokaler Bibliothek, editierbaren Playlists und
einer Spotify-ähnlichen Warteschlange. Spotify und Deezer dienen nur als
Quellen für Metadaten und Playlist-Links; Musik wird ausschließlich lokal aus
dem Musikordner abgespielt. Einzelne Songs und Playlist-Links werden über
yt-dlp heruntergeladen und im Musikordner gespeichert.

## 1. Produktgrenzen

- Kein Nutzer-Login, kein Konto, keine Cloud, kein eigener Server.
- Keine Spotify-Client-ID, keine Secrets, kein Premium-Zwang.
- **Keine Online-Wiedergabe**, kein Webplayer, keine Online-Vorschläge,
  Empfehlungen oder Radio-Funktionen.
- **Kein automatischer Playlist-Abgleich beim App-Start.** Abgleiche werden
  ausschließlich manuell ausgelöst.
- Die App ist für den privaten, nicht-kommerziellen Gebrauch gedacht.
  Heruntergeladene Inhalte müssen rechtmäßig nutzbar sein; die Verantwortung
  liegt beim Nutzer.
- Lokale Nutzerdaten (Playlists, Metadaten, zuletzt gespielter Titel,
  Musikordner-Einstellung) bleiben auf dem Gerät und werden nicht in
  Cloud-Backups übernommen.

## 2. Funktionen

### 2.1 Start und Home

- Beim Start öffnet die App **Home** und scannt den aktiven Musikordner
  automatisch (inklusive Unterordner).
- Der zuletzt gespielte Titel wird automatisch gestartet. Wiedergabekontext ist
  die zuletzt gespielte Playlist; die Warteschlange wird bei jedem App-Start
  neu aus diesem Kontext aufgebaut.
- Home zeigt den zuletzt gespielten Titel, die lokalen Playlists sowie
  Einstiege für Suche/Download und Playlist-Link-Import.
- Der Mini-Player bleibt am unteren Rand sichtbar – auf Home, Suche, Playlists,
  Playlist-Detail, Einstellungen und Warteschlange. Nur im Vollbild-Player ist
  er ausgeblendet. Ein Tippen öffnet den Vollbild-Player (aus der
  Warteschlange heraus und schließt diese).

### 2.2 Suche und Einzel-Song-Download

- Das Suchfeld erkennt Spotify-/Deezer-Playlist-Links und startet dann den
  Playlist-Import. Andere Eingaben suchen **einzelne Songs** (über yt-dlp).
- Es gibt keine Playlist- oder Band-Suche und keine Vorschläge auf Home;
  Playlists gelangen nur per Link in die App.
- Jeder Suchtreffer kann einzeln heruntergeladen werden. Im Ziel-Dialog wird
  gewählt:
  - bestehende Playlist,
  - neue Playlist (mit Namen) oder
  - keine Playlist (nur Musikordner).
- Die Audiodatei wird immer im Musikordner gespeichert. In den Einstellungen
  ist das Download-Format wählbar: MP3 (320 kbps), WAV, FLAC oder Original
  (beste verfügbare Qualität, ohne unnötiges Transcoding).
- Bereits vorhandene Dateien werden nicht doppelt angelegt.

### 2.3 Playlist-Link-Import

- Öffentliche Spotify- und Deezer-Playlist-Links können eingefügt oder über
  „Teilen“ an die App gesendet werden.
- Der Import legt eine editierbare Playlist an, liest die Track-Metadaten und
  lädt alle noch fehlenden Titel automatisch in den Musikordner herunter.
- Importierte Playlists können in der Detailansicht jederzeit **manuell** mit
  ihrer Quelle abgeglichen werden. Dabei werden neue Titel ergänzt und nicht
  mehr enthaltene importierte Titel entfernt; lokal manuell hinzugefügte Titel
  bleiben unangetastet.
- Schlägt ein Download fehl, bleibt die Playlist nutzbar und die Meldung wird
  sichtbar angezeigt. Fehlgeschlagene Titel können später erneut abgeglichen
  werden.

### 2.4 Playlists

- Playlists lassen sich erstellen (auch leer), umbenennen, filtern und löschen.
- In der Detailansicht können lokale Songs und heruntergeladene Titel aus dem
  Musikordner hinzugefügt, per X entfernt und per Drag & Drop am Griff sortiert
  werden. Die Songauswahl ist durchsuchbar.
- Die Wiedergabe eines Titels startet die Warteschlange mit diesem Titel und
  den nächsten Titeln der Playlist; danach wird automatisch nachgefüllt.
- Playlist-Änderungen werden dauerhaft in der App gespeichert. Die Audiodateien
  liegen gemeinsam im Musikordner; dieselbe Datei kann in beliebig vielen
  Playlists vorkommen, ohne dupliziert zu werden.

### 2.5 Warteschlange

- Die Warteschlange wird über die Schaltfläche im Vollbild-Player geöffnet und
  als Inhaltsseite innerhalb der App angezeigt (Kopfzeile, Mini-Player und
  Navigation bleiben sichtbar).
- Sie startet mit dem aktuellen bzw. zuletzt gespielten Titel und den nächsten
  bis zu 10 Titeln des Wiedergabekontexts. Sobald höchstens 3 Titel bevorstehen,
  werden die nächsten 10 angehängt.
- **Drag & Drop** am Griff sortiert um; **X** entfernt einen Titel; **+** öffnet
  eine Auswahl lokaler Titel/Downloads und fügt den gewählten Titel an der
  gewünschten Position ein. Beliebig viele Einfügungen sind möglich.
- Ein Tippen auf einen Titel springt direkt dorthin.
- Warteschlangen-Änderungen (Einfügen, Umsortieren, Entfernen) gelten **nur für
  die laufende Sitzung**, verändern niemals Playlists und werden beim nächsten
  App-Start verworfen. Die Warteschlange wird dann neu aufgebaut.
- Wird der aktuelle Titel entfernt, rückt der nächste Titel nach; ist die
  Warteschlange leer, stoppt die Wiedergabe.

### 2.6 Player und Fehlerfälle

- Der Vollbild-Player zeigt Cover, Titel, Interpret, Fortschritt mit Seek,
  Play/Pause, Vorheriger/Nächster, Zufallswiedergabe, Wiederholung
  (aus/alle/einer), Warteschlange und „+“ zum Hinzufügen zur Warteschlange.
- Die Wiedergabe läuft über Media3 als Hintergrunddienst mit
  Benachrichtigungs-/Sperrbildschirm-Steuerung. Es werden ausschließlich lokale
  Dateien aus dem Musikordner abgespielt.
- Ein 10-Band-Software-Equalizer, Bassverstärkung und Überblendung sind in den
  Einstellungen verfügbar.
- **Fehlende oder nicht lesbare Datei** (in Playlist oder Warteschlange, beim
  Laden oder während der Wiedergabe): Die App zeigt eine kurze Meldung
  („Datei fehlt: … – nächster Titel wird gespielt.“) und springt automatisch
  zum nächsten Titel. Am Ende der Warteschlange wird die Wiedergabe beendet.

### 2.7 Musikordner und Scan

- Fester Standardordner: `/storage/emulated/0/Music/PlaylistSync`. Beim ersten
  Start erscheint **kein** Ordner-Auswahldialog.
- Ein bereits früher konfigurierter SAF-Ordner (`root_tree_uri` in
  `playlist_sync_prefs`) bleibt aktiv, solange er erreichbar ist.
- Der Ordner kann nur in den Einstellungen über den Android-Ordner-Picker (SAF)
  geändert oder auf den Standardordner zurückgesetzt werden. Ein Wechsel scannt
  sofort neu, lässt Playlists unverändert und überspringt fehlende Dateien.
- Für den Standardordner wird bei Bedarf die Audio-Berechtigung angefragt
  (Android 13+: `READ_MEDIA_AUDIO`, Android 10–12: `READ_EXTERNAL_STORAGE`);
  geschrieben wird über MediaStore. Ein eigener SAF-Ordner benötigt keine
  zusätzliche Speicherberechtigung.
- Der Scan erfasst Unterordner und die Formate MP3, WAV, FLAC, M4A, AAC, OGG,
  Opus und WebM. Er läuft automatisch beim App-Start und manuell über
  „Jetzt scannen“ in den Einstellungen.

## 3. Screens

- **Home:** zuletzt gespielter Titel, Playlists, Einstiege für Suche/Import,
  Mini-Player.
- **Suche:** Einzel-Song-Suche, Playlist-Link-Import, Download-Ziel-Dialog,
  Fortschritt/Meldungen.
- **Playlists:** Liste, Erstellen, Filtern; Detailansicht mit Umbenennen,
  Löschen, Abspielen, manuellem Abgleich (nur importierte Playlists),
  Hinzufügen/Entfernen/Sortieren.
- **Player:** Vollbild-Player mit Warteschlange öffnen und Titel hinzufügen.
- **Warteschlange:** Sortieren, Entfernen, Einfügen, Direktwahl.
- **Einstellungen:** Musikordner, Scan, Download-Format, Überblendung,
  Equalizer.
- **Seitenmenü/Profil:** lokaler Anzeigename ohne Konto/Login.

## 4. Datenmodell und Persistenz

- App-interner Datenbestand in `filesDir/playlist_sync_v2.json` (atomares
  Schreiben über Temp-Datei + Umbenennen, threadsicher):
  - `Playlist`: stabile ID, Name, Quelle (`local`/`spotify`/`deezer`),
    Quell-Playlist-ID, Cover, Zeitstempel und geordnete `Track`-Liste.
  - `Track`: stabile ID, relative Datei (`filename` im Musikordner), Titel,
    Interpret, Dauer, Cover, optionale YouTube-ID und optionale Quell-Track-ID.
  - `TrackMeta`: Metadaten-Cache je Datei.
  - `LastPlayed`: Kontext-ID, Titel-ID, Titel, Interpret, Cover, Zeitpunkt.
- Der neue Datenbestand wird nicht aus dem früheren Format migriert; alte
  Test-Playlists werden nicht übernommen. Die frühere SAF-Ordner-Einstellung
  bleibt dagegen erhalten.
- Warteschlange und manuelle Warteschlangen-Änderungen leben nur im Speicher
  der laufenden Sitzung.

## 5. Technik und Sicherheit

- Kotlin, Jetpack Compose/Material 3, Media3 (`MediaSessionService`,
  `MediaController`), Chaquopy mit yt-dlp, FFmpegKit-Nachfolger für
  Format-Konvertierung.
- Spotify-Metadaten über öffentliches Embed + anonymen Token + `spclient`
  (vollständige Track-Liste, ohne Login/Client-ID/Premium); Deezer über die
  öffentliche API ohne Schlüssel.
- Nur HTTPS (`usesCleartextTraffic=false`), kein Backup (`allowBackup=false`,
  `fullBackupContent=false`), R8 im Release-Build, keine Secrets in der App
  (Release-Signatur liegt in lokaler, nicht eingecheckter `local.properties`).
- Berechtigungen: `INTERNET`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`,
  `POST_NOTIFICATIONS`, `READ_MEDIA_AUDIO` sowie `READ_EXTERNAL_STORAGE`
  (nur bis Android 12).
- `versionName 1.6.0`, `versionCode 8`.

## 6. Verifikation und Release

- Automatisiertes Gate: `python tools/quality_check.py --mode android`
  (`:app:assembleDebug`, `:app:testDebugUnitTest`, `:app:lintDebug` offline)
  und `python tools/quality_check.py --mode quick`.
- Manuell auf dem Emulator (API 37) geprüft: Erststart/Home, Audio-Berechtigung,
  rekursiver Scan, Playlist-Erstellen/Hinzufügen, Wiedergabe, Warteschlange
  (Nachfüllen, Einfügen, Entfernen, Umsortieren), fehlende Datei mit
  automatischem Sprung (inkl. Fehler während der Wiedergabe), Neustart mit
  automatischem Start des zuletzt gespielten Titels, Mini-Player-Sichtbarkeit,
  SAF-Ordnerwechsel/Reset, Einzel-Song-Suche und Suchtreffer-Ziel-Dialog,
  Playlist-Link-Import.
- **Bekannte externe Einschränkung:** yt-dlp 2026.12.12 kann von YouTube mit
  „Sign in to confirm you're not a bot“ blockiert werden; Downloads können dann
  fehlschlagen, ohne dass die App abstürzt. Suche, Import-Metadaten und
  Oberfläche funktionieren weiterhin.
- Release: Tag `v1.6.0`, Titel „PlaylistSync v1.6.0“, Assets `app-debug.apk`
  und `app-release.apk` in der GitHub-Release.

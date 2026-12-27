# PlaylistSync – App-Spezifikation (v1.6.3)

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
  ist das Download-Format wählbar: MP3 (320 kbps), WAV oder FLAC.
- Downloads laufen so schnell wie technisch möglich: bis zu 4 Titel werden
  parallel gesucht, geladen und konvertiert; yt-dlp nutzt parallele
  Fragment-Downloads und Wiederholungen; Dateinamen werden kollisionsfrei
  vergeben.
- Das YouTube-Vorschaubild wird als Cover geladen, in MP3/FLAC eingebettet und
  zusätzlich dauerhaft in den App-Dateien abgelegt (damit auch WAV und frisch
  heruntergeladene Titel offline ein Cover haben).
- Die Einstellung **„Download nur über WLAN“** (standardmäßig aus) blockiert
  Import, manuellen Abgleich und Einzel-Song-Download ohne aktive
  WLAN-Verbindung mit einer verständlichen Meldung. Die Suche bleibt erlaubt.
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
- Fehlgeschlagene Titel werden einmal automatisch erneut versucht (parallel,
  in ursprünglicher Reihenfolge dokumentiert); bleibt ein Download erfolglos,
  bleibt die Playlist nutzbar und die Meldung wird sichtbar angezeigt.
  Fehlgeschlagene Titel können später erneut abgeglichen werden.
- Die Playlist-Reihenfolge bleibt auch bei parallelen Downloads erhalten; die
  Einträge werden in Quellreihenfolge gespeichert.

### 2.4 Playlists

- Playlists lassen sich erstellen (auch leer), umbenennen, filtern und löschen.
- In der Detailansicht können lokale Songs und heruntergeladene Titel aus dem
  Musikordner hinzugefügt, per X entfernt und per Drag & Drop am Griff sortiert
  werden. Die Songauswahl ist durchsuchbar.
- Die Wiedergabe eines Titels startet die Warteschlange mit diesem Titel und
  den nächsten Titeln der Playlist; danach wird automatisch nachgefüllt.
- In „Alle Songs“ löscht das X einen Song sofort ohne zusätzliche App-Rückfrage:
  app-eigene Dateien werden direkt entfernt, fremde Dateien über genau **einen**
  Android-Systemdialog; der Song wird aus allen Playlists und dem Metadaten-
  Cache entfernt.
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
- **Kurze Playlists** (bis einschließlich 5 Titel, auch ein einzelner Titel)
  laufen endlos in Schleife; die Playlist wird dafür wiederholt angehängt.
  In kurzen Playlists ist die Duplikat-Regel außer Kraft, derselbe Titel darf
  mehrfach in der Warteschlange stehen. Bei längeren Playlists wird ein bereits
  enthaltener Titel nicht erneut eingefügt (Hinweis in der App).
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
- **Vorheriger/Nächster** springen direkt zum vorherigen bzw. nächsten Titel
  (kein Umweg über den Songanfang). Im Shuffle nutzt „Vorheriger“ den
  Wiedergabeverlauf; bei kurzen Playlists, Schleife und Einzeltitel wird
  wiederholt.
- Die Wiedergabe läuft über Media3 als Hintergrunddienst mit
  Benachrichtigungs-/Sperrbildschirm-Steuerung. Es werden ausschließlich lokale
  Dateien aus dem Musikordner abgespielt.
- **Überblendung:** Zwei Player im Service blenden gegenläufig über; beim
  Wiederabspielen (Neustart, Repeat One, kurze Playlist) wird die Musik weich
  von 0 auf volle Lautstärke eingeblendet (Fade-in). Ein Play-Befehl aus
  Benachrichtigung/Sperrbildschirm hebt ein zuvor geducktes Stummschalten
  hörbar auf (kein stummer Wiedergabestart).
- **Equalizer:** 10-Band-Software-DSP mit logarithmischen Bändern (20, 40, 80,
  160, 320, 600, 1200, 2400, 4800, 10000 Hz), je ±12 dB. Die Bassverstärkung
  wirkt unabhängig vom Equalizer bis +18 dB auf mehrere Tieftonfrequenzen
  (Low-Shelf 70 Hz plus Peak 160 Hz) mit Clipping-Schutz.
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
- **Album-Cover aus dem Musikordner:** Beim Scan wird das Cover aus dem
  Musikordner gelesen: zuerst ein Begleitbild im selben Ordner (`<Songname>.<ext>`
  oder `cover`/`folder`/`front`/`album`), dann das in der Audiodatei
  eingebettete Cover (ID3/FLAC/Vorbis, im App-Cache zwischengespeichert), dann
  MediaStore-Albumart. Das Musikordner-Cover hat Vorrang vor zwischengespeicherten
  Online-Metadaten; diese bleiben Fallback.

### 2.8 Einstellungen und Automatik

- **Download nur über WLAN** (`download_wlan_only`): Schalter in den
  Einstellungen; blockiert Download-Start ohne WLAN-Verbindung mit Meldung.
- **Bluetooth-Autostart** (`bluetooth_autostart_enabled`,
  `bluetooth_autostart_devices`): standardmäßig aus. Nach Aktivierung (ab
  Android 12 mit `BLUETOOTH_CONNECT`-Abfrage) lassen sich gekoppelte Geräte
  auswählen. Verbindet sich ein ausgewähltes Gerät (`ACTION_ACL_CONNECTED`),
  startet die App automatisch. Der Empfänger prüft Aktivierung, Berechtigung
  und Geräteauswahl; Android kann Hintergrundstarts je nach Gerät/Version
  einschränken.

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
  Download nur über WLAN, Equalizer/Bass, Bluetooth-Autostart mit Geräteauswahl.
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
- Einstellungen liegen in `playlist_sync_settings` (`default_format`,
  `profile_name`, `fade_seconds`, `fade_enabled`, `eq_enabled`, `eq_preset`,
  `eq_bass`, `eq_bands`, `download_wlan_only`, `bluetooth_autostart_enabled`,
  `bluetooth_autostart_devices`). Lokale Cover-Dateien liegen unter
  `filesDir/covers/`, eingescannte Cover im Cache. Es werden keine Nutzerdaten
  in die Cloud übertragen.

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
  `POST_NOTIFICATIONS`, `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE`
  (nur bis Android 12), `BLUETOOTH` (nur bis Android 11) und
  `BLUETOOTH_CONNECT` (ab Android 12, für Geräteauswahl/Autostart).
- Einziger exportierter Empfänger ist der `BluetoothAutoStartReceiver` für
  `ACTION_ACL_CONNECTED` (prüft Aktivierung, Berechtigung und Geräteauswahl);
  `SyncForegroundService` ist nicht exportiert.
- `versionName 1.6.3`, `versionCode 11`.

## 6. Verifikation und Release

- Automatisiertes Gate: `python tools/quality_check.py --mode quick`,
  `--mode android` und `--mode ui` (`:app:assembleDebug`,
  `:app:testDebugUnitTest`, `:app:lintDebug` offline; Compose-Gerätetests auf
  dem verwalteten Emulator).
- Unit-Tests u. a.: Warteschlangenlogik (`QueueLogicTest` inkl. 1-Titel-Loop,
  kurze Playlist, Duplikatregel), EQ/Bass (`TenBandEqualizerTest`,
  `TenBandEqSpecTest`), lokale Bibliothek inkl. Cover-Vorrang
  (`LocalLibraryTest`), WLAN-Regel (`DownloadPolicyTest`), Bluetooth-Autostart-
  Regel (`BluetoothAutoStartPolicyTest`), Datencodec, Parser, Metadaten.
- Compose-Gerätetests: Home-Einstieg/Playlist-Anlage und direktes endgültiges
  Löschen in „Alle Songs“ ohne zweiten Dialog (`PlaylistDetailScreenTest`).
- Manuell auf dem Emulator geprüft: Erststart/Home, Audio-Berechtigung,
  rekursiver Scan, Playlist-Erstellen/Hinzufügen, Wiedergabe, Warteschlange
  (Nachfüllen, Einfügen, Entfernen, Umsortieren), fehlende Datei mit
  automatischem Sprung, Neustart mit automatischem Start des zuletzt gespielten
  Titels, Mini-Player-Sichtbarkeit, SAF-Ordnerwechsel/Reset, Einzel-Song-Suche,
  Download-Ziel-Dialog, Playlist-Link-Import und Überblendung (Runden 3–5).
- **Nicht auf echter Hardware verifiziert:** Bluetooth-Autostart mit einem
  gekoppelten Gerät, WLAN-Regel mit realem WLAN-Mobilfunkwechsel sowie
  hörbare Wiedergabe über Lautsprecher/Benachrichtigung auf einem physischen
  Gerät. Die Logik ist unit-getestet, die UI-Abläufe sind auf dem Emulator
  geprüft; diese Punkte bleiben gerätespezifisch zu prüfen.
- **Bekannte externe Einschränkung:** yt-dlp 2026.12.12 kann von YouTube mit
  „Sign in to confirm you're not a bot“ blockiert werden; Downloads können dann
  fehlschlagen, ohne dass die App abstürzt. Suche, Import-Metadaten und
  Oberfläche funktionieren weiterhin.
- Release: Tag `v1.6.3`, Titel „PlaylistSync v1.6.3“, Assets `app-debug.apk`
  und `app-release.apk` in der GitHub-Release.

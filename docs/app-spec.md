# PlaylistSync – App-Spezifikation (v1.7.0)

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
- Jeder Suchtreffer kann einzeln oder per **Mehrfachauswahl** (Checkbox bzw.
  Tippen auf die Ergebniskarte) heruntergeladen werden. Im Ziel-Dialog wird
  gewählt:
  - bestehende Playlist,
  - neue Playlist (mit Namen) oder
  - keine Playlist (nur Musikordner).
- Die Audiodatei wird immer im Musikordner gespeichert. In den Einstellungen
  ist das Download-Format wählbar: MP3 (320 kbps), WAV oder FLAC.
- **Persistente Download-Warteschlange:** Suchergebnisse werden in eine
  Warteschlange eingereiht, die in `filesDir/download_queue.json` gespeichert
  wird und einen App-Neustart übersteht. Jeder Eintrag zeigt seinen Zustand
  (`Wartet`, `Lädt` mit Fortschritt in Prozent oder `Fehlgeschlagen` mit
  Meldung). Die Warteschlange bietet „Fehlgeschlagene erneut versuchen (n)“,
  „Fortsetzen“ für wartende Einträge (nicht während eines laufenden Downloads),
  „Leeren“ für alle nicht laufenden Einträge und Entfernen je Eintrag (bei
  laufendem Download deaktiviert).
- **Abbrechbare Downloads:** Ein laufender Download/Import lässt sich abbrechen
  (`DownloadCancelToken` bis in yt-dlp und FFmpegKit); bereits fertig
  heruntergeladene Titel bleiben erhalten, der abgebrochene Eintrag wird als
  fehlgeschlagen markiert. Playlist-Importe und manuelle Abgleiche verarbeiten
  bis zu 4 Titel parallel (`Semaphore`, `--concurrent-fragments`-Verhalten via
  `concurrent_fragment_downloads = 8`, Wiederholungen); Dateinamen werden
  kollisionsfrei vergeben. Einzelne Warteschlangen-Einträge werden
  nacheinander abgearbeitet.
- **Direkte Zielformat-Extraktion mit yt-dlp** ist in der Android-Einbettung
  technisch nicht umsetzbar: Chaquopy enthält keine ausführbare
  ffmpeg-Binary, und FFmpegKit stellt nur native Bibliotheken/Java-API bereit.
  Daher bleibt es bei der Pipeline „yt-dlp lädt den Audio-Stream, FFmpegKit
  konvertiert ins Zielformat“.
- Das YouTube-Vorschaubild wird als Cover geladen, in MP3/FLAC eingebettet und
  zusätzlich dauerhaft in den App-Dateien abgelegt (damit auch WAV und frisch
  heruntergeladene Titel offline ein Cover haben).
- Die Einstellung **„Download nur über WLAN“** (standardmäßig aus) blockiert
  Import, manuellen Abgleich und Einzel-Song-Download (inkl. Start aus der
  Download-Warteschlange) ohne aktive WLAN-Verbindung mit einer verständlichen
  Meldung. Die Suche bleibt erlaubt.
- **Duplikatprüfung über Musikordner-Metadaten:** Vor dem Download werden
  vorhandene Dateien über Dateinamen sowie über die aus den Tags gelesenen
  Titel-/Interpret-Paare erkannt (auch für vom PC kopierte Dateien; Fallback
  auf den Dateinamen, falls Tags fehlen). Bereits vorhandene Titel werden nicht
  doppelt angelegt.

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
  werden. Die Songauswahl ist durchsuchbar; auch innerhalb einer Playlist kann
  über das Suchfeld nach Titel, Interpret, Album oder Dateiname gefiltert
  werden (Originalindizes bleiben für Aktionen erhalten).
- **Bibliothek („Alle Songs“):** sortierbar nach Titel, Interpret, Album, Dauer,
  Format und zuletzt hinzugefügt sowie durchsuchbar und nach Format filterbar
  (MP3, WAV, FLAC, Andere). Die Sortierung/Filterung ändert nur die Anzeige,
  nicht die zugrunde liegende Reihenfolge.
- **Verwaiste Dateien:** Die Playlists-Ansicht zeigt eine Karte „Verwaiste
  Dateien“ mit der Anzahl lokaler Dateien, die in keiner Playlist enthalten
  sind. Sie lassen sich anzeigen und einzeln löschen (Datei wird entfernt).
- **Playlist-Mehrfachauswahl:** In echten Playlists (nicht in „Alle Songs“)
  können mehrere Titel ausgewählt und gesammelt entfernt oder per Hoch/Runter
  verschoben werden; die Auswahl wird an den Rändern nicht verschoben, damit
  sie konsistent bleibt. Während einer Suche ist Drag & Drop deaktiviert.
- Entfernen von Titeln aus einer Playlist oder aus der Warteschlange zeigt eine
  Snackbar mit „Rückgängig“, die die entfernten Einträge wiederherstellt.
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
  Warteschlange leer, stoppt die Wiedergabe. Nach dem Entfernen erscheint eine
  Snackbar mit „Rückgängig“, die den Eintrag an seiner Position wiederherstellt.

### 2.6 Player und Fehlerfälle

- Der Vollbild-Player zeigt Cover, Titel, Interpret, Fortschritt mit Seek,
  Play/Pause, Vorheriger/Nächster, Zufallswiedergabe, Wiederholung
  (aus/alle/einer), Warteschlange, „+“ zum Hinzufügen zur Warteschlange sowie
  Schaltflächen für Tempo und Sleep-Timer.
- **Wiedergabeposition merken:** Die Position des zuletzt gespielten Titels wird
  regelmäßig (alle 5 s) in `LastPlayed.positionMs` gespeichert und beim
  nächsten App-Start an dieser Stelle fortgesetzt.
- **Geschwindigkeit:** Wiedergabegeschwindigkeit von 0,5× bis 2,0× in
  0,25er-Schritten über den Tempo-Dialog („Normal (1×)“ setzt zurück).
- **Sleep-Timer:** wählbar 15, 30, 45, 60 oder 90 Minuten; bei Ablauf wird die
  Wiedergabe pausiert. Der aktive Timer zeigt die Restzeit im Player und lässt
  sich ausschalten.
- **Wischgesten:** Wischen nach links öffnet die Playlist-Bearbeitung, Wischen
  über das Cover nach rechts springt zum nächsten Titel.
- **MediaSession-Warteschlange:** Der Service meldet die Warteschlange über
  `QueueSessionPlayer` als MediaSession-Timeline (Titel, Künstler, Cover, IDs,
  Dauer, aktueller Index) und unterstützt Springen per Session-Befehl; dadurch
  ist die Warteschlange auch für Android Auto/Bluetooth-Steuerungen sichtbar.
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
  (Low-Shelf 70 Hz plus Peak 160 Hz) mit Clipping-Schutz. Eigene
  EQ-Presets lassen sich unter einem Namen speichern und wieder löschen.
- **Loudness-Normalisierung:** Schalter in den Einstellungen; glättet die
  Lautstärke über eine RMS-Normalisierung (Ziel ca. −18,4 dBFS, Gain
  0,25×–2,5×, Stille bleibt unverändert), unabhängig vom Equalizer.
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

- **Sicherung (lokal per SAF):** Karte „Sicherung“ mit „Daten exportieren“
  (JSON-Datei, Vorschlag `onspot-sicherung.json`) und „Daten importieren“;
  exportiert wird der komplette App-Datenbestand (Playlists, Metadaten,
  zuletzt gespielter Titel inkl. Position), der Import führt die Daten lokal
  zusammen. Es findet keine Cloud-Übertragung statt.
- **Equalizer-Presets und Loudness:** Eigene Presets benennen/speichern und
  löschen; Schalter „Lautstärke normalisieren“ (standardmäßig aus).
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
- **Suche:** Einzel-Song-Suche, Mehrfachauswahl, Playlist-Link-Import,
  Download-Ziel-Dialog, Download-Warteschlange mit Fortschritt/Abbruch/Retry.
- **Playlists:** Liste, Erstellen, Filtern, Karte „Verwaiste Dateien“;
  Detailansicht mit Umbenennen, Löschen, Abspielen, manuellem Abgleich (nur
  importierte Playlists), Hinzufügen/Entfernen/Sortieren, Songsuche,
  Mehrfachauswahl und in „Alle Songs“ Sortierung/Formatfilter.
- **Player:** Vollbild-Player mit Warteschlange öffnen, Titel hinzufügen,
  Tempo- und Sleep-Timer-Dialog sowie Wischgesten.
- **Warteschlange:** Sortieren, Entfernen (mit Rückgängig), Einfügen,
  Direktwahl.
- **Einstellungen:** Musikordner, Scan, Download-Format, Überblendung,
  Download nur über WLAN, Equalizer/Bass inkl. eigener Presets, Lautstärke
  normalisieren, Sicherung (Export/Import), Bluetooth-Autostart mit
  Geräteauswahl.
- **Seitenmenü/Profil:** lokaler Anzeigename ohne Konto/Login.

## 4. Datenmodell und Persistenz

- App-interner Datenbestand in `filesDir/playlist_sync_v2.json` (atomares
  Schreiben über Temp-Datei + Umbenennen, threadsicher):
  - `Playlist`: stabile ID, Name, Quelle (`local`/`spotify`/`deezer`),
    Quell-Playlist-ID, Cover, Zeitstempel und geordnete `Track`-Liste.
  - `Track`: stabile ID, relative Datei (`filename` im Musikordner), Titel,
    Interpret, Album, Dauer, Cover, `dateAddedMs`, optionale YouTube-ID und
    optionale Quell-Track-ID.
  - `TrackMeta`: Metadaten-Cache je Datei (inkl. Album und `dateAddedMs`).
  - `LastPlayed`: Kontext-ID, Titel-ID, Titel, Interpret, Cover, Zeitpunkt
    und `positionMs` (Wiedergabeposition).
- Der neue Datenbestand wird nicht aus dem früheren Format migriert; alte
  Test-Playlists werden nicht übernommen. Die frühere SAF-Ordner-Einstellung
  bleibt dagegen erhalten.
- Warteschlange und manuelle Warteschlangen-Änderungen leben nur im Speicher
  der laufenden Sitzung.
- Die Download-Warteschlange wird separat in `filesDir/download_queue.json`
  atomar gespeichert und übersteht einen App-Neustart; laufende Einträge werden
  beim Laden als wartend/fehlgeschlagen behandelt.
- Einstellungen liegen in `playlist_sync_settings` (`default_format`,
  `profile_name`, `fade_seconds`, `fade_enabled`, `eq_enabled`, `eq_preset`,
  `eq_bass`, `eq_bands`, `eq_custom_presets`, `loudness_normalization`,
  `download_wlan_only`, `bluetooth_autostart_enabled`,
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
- `versionName 1.7.0`, `versionCode 12`.

## 6. Verifikation und Release

- Automatisiertes Gate: `python tools/quality_check.py --mode quick`,
  `--mode android` und `--mode ui` (`:app:assembleDebug`,
  `:app:testDebugUnitTest`, `:app:lintDebug` offline; Compose-Gerätetests auf
  dem verwalteten Emulator).
- Unit-Tests (92): u. a. Warteschlangenlogik (`QueueLogicTest` inkl.
  1-Titel-Loop, kurze Playlist, Duplikatregel), EQ/Bass/Loudness/Custom-Presets
  (`TenBandEqualizerTest`, `TenBandEqSpecTest`, `AudioFxTest`,
  `EqPresetCodecTest`), lokale Bibliothek inkl. Cover-Auswahl, Duplikatprüfung
  über Tags, Suche/Filter/Sortierung und verwaiste Dateien (`LocalLibraryTest`,
  `LibraryLogicTest`, `DownloadQueueCodecTest`), Playlist-Mehrfachauswahl
  (`PlaylistEditLogicTest`), WLAN-Regel (`DownloadPolicyTest`),
  Bluetooth-Allowlist (`BluetoothAutoStartPolicyTest`), Datencodec, Parser,
  Metadaten.
- Compose-Gerätetests (22): Smoke-Tests je Screen (Home, Suche, Playlists,
  Playlist-Detail/„Alle Songs“, Player, Warteschlange, Einstellungen, Profil)
  sowie direktes endgültiges Löschen ohne zweiten Dialog, Entfernen aus der
  Warteschlange, Settings-Schalter (WLAN, Equalizer, Loudness), Suche in
  Playlists, Mehrfachauswahl und Verwaiste-Dateien-Löschen.
- Manuell auf dem Emulator geprüft: Erststart/Home, Audio-Berechtigung,
  rekursiver Scan, Playlist-Erstellen/Hinzufügen, Wiedergabe, Warteschlange
  (Nachfüllen, Einfügen, Entfernen, Umsortieren), fehlende Datei mit
  automatischem Sprung, Neustart mit automatischem Start des zuletzt gespielten
  Titels, Mini-Player-Sichtbarkeit, SAF-Ordnerwechsel/Reset, Einzel-Song-Suche,
  Download-Ziel-Dialog, Playlist-Link-Import und Überblendung (Runden 3–5);
  Release-APK-(R8-)Start auf dem Emulator in Runde 7.
- **Lint:** `lintDebug` läuft ohne Fehler; es bleiben 32 Warnungen (u. a.
  `UseKtx`, `OldTargetApi`, `GradleDependency`, `ModifierParameter`,
  `SwitchIntDef`), keine Lint-Baseline-Datei nötig.
- **Nicht auf echter Hardware verifiziert:** Bluetooth-Autostart mit einem
  gekoppelten Gerät, WLAN-Regel mit realem WLAN-Mobilfunkwechsel, MediaSession-
  Warteschlange in Android Auto/Bluetooth sowie hörbare Wiedergabe inkl.
  Loudness-Normalisierung über Lautsprecher/Benachrichtigung auf einem
  physischen Gerät. Die Logik ist unit-getestet, die UI-Abläufe sind auf dem
  Emulator geprüft; diese Punkte bleiben gerätespezifisch zu prüfen.
- **Bekannte externe Einschränkungen:** yt-dlp 2026.12.12 kann von YouTube mit
  „Sign in to confirm you're not a bot“ blockiert werden; Downloads können dann
  fehlschlagen, ohne dass die App abstürzt. Suche, Import-Metadaten und
  Oberfläche funktionieren weiterhin. Eine direkte Zielformat-Extraktion durch
  yt-dlp ist ohne ausführbare ffmpeg-Binary in Chaquopy/FFmpegKit nicht
  möglich; die Konvertierung erfolgt weiter über FFmpegKit.
- Release: Tag `v1.7.0`, Titel „PlaylistSync v1.7.0“, Assets `app-debug.apk`
  und `app-release.apk` in der GitHub-Release.

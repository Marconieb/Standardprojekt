# Security-Review PlaylistSync

Stand: Dezember 2026 (v1.7.0) · Methode: `app-security-review`-Skill (Prüfbereiche), Android Security Tips, OWASP Mobile/MASVS-Grundsätze.
Rahmen: lokale Android-App, kein Server, kein Login, keine eigenen APIs.

## Modell

- **Schützenswerte Werte:** heruntergeladene Audiodateien, Playlist- und
  Metadatenbestand (`playlist_sync_v2.json`), SAF-Zugriff des Nutzers,
  Gerätespeicher.
- **Angreifer:** andere Apps auf dem Gerät; manipulierte Dateien im gewählten
  Speicherort; Netzwerk-MITM.
- **Vertrauensgrenzen:** App-Sandbox ↔ Standard-/SAF-Musikordner ↔
  Spotify/Deezer/YouTube-Server.

## Prüfbereiche

| Bereich | Status | Ergebnis |
|---|---|---|
| Identität/Zugriff | n/a + geprüft | Kein Login/Server. Manifest: Launcher-Activity, Playback-Service (Media3/System-Controls) und `BluetoothAutoStartReceiver` (`ACTION_ACL_CONNECTED`, prüft Aktivierung, `BLUETOOTH_CONNECT` und Geräteauswahl) exportiert; Sync-Service `exported=false`; keine eigenen Permissions. |
| Eingaben/Ausgaben | geprüft | Playlist-Link per Parser validiert (`PlaylistLinkParser`), Track-IDs/Bare-IDs gefiltert, Dateinamen saniert + längenbegrenzt, Track-Referenzen relativ zum Musikordner, keine Shell/`exec`, Gson ohne polymorphe Deserialisierung. |
| Browser/APIs | n/a | Kein WebView, keine Online-Wiedergabe, keine eigenen Endpunkte, keine Cookies. |
| Daten | geprüft | Anonymer Spotify-Token nur im RAM, nie geloggt. Playlist-/Metadatenbestand app-intern in `playlist_sync_v2.json` (atomar), Download-Warteschlange in `download_queue.json`; JSON-Export/Import nur über vom Nutzer gewählte SAF-URIs, keine Cloud. `allowBackup=false` + `fullBackupContent=false`. Cache-Dateien werden je Song gelöscht. |
| Betrieb/Lieferkette | geprüft | Alle Koordinaten von Google Maven/Maven Central; `yt-dlp==2026.12.12` gepinnt; Release mit R8 und lokaler Signatur aus nicht eingecheckter `local.properties`. Keine Secrets im Code. |
| Plattform (Mobile) | geprüft | Permissions minimal: `INTERNET`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`, `READ_MEDIA_AUDIO`, `READ_EXTERNAL_STORAGE` (nur bis Android 12), `BLUETOOTH` (nur bis Android 11) und `BLUETOOTH_CONNECT` (nur für Geräteauswahl/Autostart). Kein Deep Link, `usesCleartextTraffic=false`, PendingIntent `FLAG_IMMUTABLE`. |

## Befunde

1. **[behoben] Ungepinnte Python-Abhängigkeit** – `install("yt-dlp")` hätte bei jedem Build die neueste Version gezogen (Supply-Chain). Jetzt `yt-dlp==2026.12.12`.
2. **[behoben] Kein HTTPS-Zwang im Code** – `httpGetOnce` prüft jetzt `require(url.startsWith("https://"))`.
3. **[akzeptiert] Manipulierbare Audiodateien im Musikordner** – der Nutzer kann den Ordner selbst befüllen; die App liest nur unterstützte Audioformate und spielt sie lokal ab. Bei einem eigenen SAF-Ordner sind Lösch-/Schreibzugriffe auf den vom Nutzer freigegebenen Baum begrenzt (DocumentFile, kein Pfad-Traversal).
4. **[akzeptiert] Redirects** – `HttpURLConnection` folgt Weiterleitungen; durch Cleartext-Verbot und feste HTTPS-Ziele bleibt das Risiko gering.
5. **[behoben] Release-Signatur** – Release-APK wird mit einem lokalen Keystore signiert; die Signaturdaten liegen ausschließlich in der nicht eingecheckten `local.properties`.
6. **[akzeptiert] Externe Download-Blockaden** – YouTube kann yt-dlp-Aufrufe per Bot-Prüfung ablehnen. Die App umgeht das nicht und zeigt die Fehlermeldung sichtbar an.

## Bewusste Grenzen

- Kein dynamisches Pen-Testing auf echtem Gerät (Root/Frida) – nicht erforderlich für eine private Sideload-App.
- Kein OWASP-Dependency-Check offline ausführbar; Versionen stammen aus offiziellen Repositories und wurden manuell geprüft.
- Es wird keine vollständige Sicherheit behauptet – das Dokument ist eine ehrliche Momentaufnahme, keine Zertifizierung.

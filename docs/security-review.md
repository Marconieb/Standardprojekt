# Security-Review PlaylistSync

Stand: Dezember 2026 · Methode: `app-security-review`-Skill (Prüfbereiche), Android Security Tips, OWASP Mobile/MASVS-Grundsätze.
Rahmen: lokale Android-App, kein Server, kein Login, keine eigenen APIs.

## Modell

- **Schützenswerte Werte:** heruntergeladene Audiodateien, Playlist-Index, SAF-Zugriff des Nutzers, Gerätespeicher.
- **Angreifer:** andere Apps auf dem Gerät; manipulierte Dateien im gewählten Speicherort; Netzwerk-MITM.
- **Vertrauensgrenzen:** App-Sandbox ↔ SAF-Ordner ↔ Spotify/YouTube-Server.

## Prüfbereiche

| Bereich | Status | Ergebnis |
|---|---|---|
| Identität/Zugriff | n/a + geprüft | Kein Login/Server. Manifest: nur Launcher-Activity exported, Service `exported=false`, keine eigenen Permissions. |
| Eingaben/Ausgaben | geprüft | Playlist-Link per Regex validiert, Track-IDs gefiltert (`bareIdRegex`), Dateinamen saniert + längenbegrenzt, keine Shell/`exec`, Gson ohne polymorphe Deserialisierung. |
| Browser/APIs | n/a | Kein WebView, keine eigenen Endpunkte, keine Cookies. |
| Daten | geprüft | Anonymer Spotify-Token nur im RAM, nie geloggt. `allowBackup=false` + `fullBackupContent=false`. Cache-Dateien werden je Song gelöscht. |
| Betrieb/Lieferkette | geprüft | Alle Koordinaten von Google Maven/Maven Central; yt-dlp jetzt versionsgepinnt; Release mit R8. Keine Secrets im Code. |
| Plattform (Mobile) | geprüft | Permissions minimal (INTERNET, FGS, FGS_DATA_SYNC, POST_NOTIFICATIONS), kein Deep Link, `usesCleartextTraffic=false`, PendingIntent `FLAG_IMMUTABLE`. |

## Befunde

1. **[behoben] Ungepinnte Python-Abhängigkeit** – `install("yt-dlp")` hätte bei jedem Build die neueste Version gezogen (Supply-Chain). Jetzt `yt-dlp==2026.12.12`.
2. **[behoben] Kein HTTPS-Zwang im Code** – `httpGetOnce` prüft jetzt `require(url.startsWith("https://"))`.
3. **[akzeptiert] Manipulierbarer `playlist_index.json`** – ein gefälschter Index kann höchstens Dateien innerhalb des vom Nutzer freigegebenen SAF-Ordners löschen (DocumentFile `findFile` matcht Display-Namen, kein Pfad-Traversal). Risiko durch den Nutzer selbst begrenzt.
4. **[akzeptiert] Redirects** – `HttpURLConnection` folgt Weiterleitungen; durch Cleartext-Verbot und feste HTTPS-Ziele bleibt das Risiko gering.
5. **[offen, Nutzer] Release-Signatur** – die Release-APK ist unsigniert; für die Testgruppe reicht die Debug-APK, für eine echte Verteilung braucht es einen eigenen Keystore.

## Bewusste Grenzen

- Kein dynamisches Pen-Testing auf echtem Gerät (Root/Frida) – nicht erforderlich für eine private Sideload-App.
- Kein OWASP-Dependency-Check offline ausführbar; Versionen stammen aus offiziellen Repositories und wurden manuell geprüft.
- Es wird keine vollständige Sicherheit behauptet – das Dokument ist eine ehrliche Momentaufnahme, keine Zertifizierung.

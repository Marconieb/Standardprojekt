# Spotify Playlist Downloader ? Android App Spezifikation

> Extrahiert aus: `C:\Users\marco\Downloads\Spotify Playlist Downloader ? Android App Spezifikation.docx`
> Hinweis: Der Abschnitt ?automatischer Abgleich beim App-Start? wurde vom Auftraggeber als Fehler markiert und ist **nicht** umzusetzen.

Spotify Playlist Downloader – Android App
Technische Spezifikation & Entwicklungsplan
Dieses Dokument beschreibt vollständig, was die App können soll, mit welcher Technologie sie gebaut wird und in welcher Reihenfolge die Umsetzung erfolgt. Es ist so geschrieben, dass eine KI (z. B. Claude Code) direkt danach programmieren kann.
1. Ziel & Funktionsumfang
Eine native Android-App, die:
einen vom Nutzer manuell eingefügten Link zu einer öffentlichen Spotify-Playlist entgegennimmt,
alle Songs der Playlist von YouTube herunterlädt (analog zum bekannten Tool spotdl, das auch YouTube als Quelle nutzt),
die Songs automatisch dem wahrscheinlich besten YouTube-Treffer zuordnet (kein manuelles Auswählen durch den Nutzer),
das Zielformat wählbar macht: MP3 (320 kbps), WAV, FLAC,
die Dateien in einem frei wählbaren Speicherort ablegt, in einem Ordner pro Playlist, benannt nach dem Playlistnamen (wie bei der bisherigen PC-Version),
per Update-Button die Playlist erneut mit Spotify abgleicht: aus der Playlist entfernte Songs werden lokal endgültig gelöscht, neue Songs werden nachgeladen — sowohl manuell per Button als auch beim App-Start,
keinen Server benötigt — Suche, Download und Konvertierung laufen vollständig auf dem Gerät,
keinen Nutzer-Login (OAuth) benötigt — es werden ausschließlich öffentliche Playlists unterstützt,
selbsterklärend und einfach bedienbar ist.
Zielgruppe / Phase: Zunächst Verteilung als APK an Freunde zum Testen (Sideload, kein Play Store). Play-Store-Veröffentlichung ist eine mögliche spätere Ausbaustufe, aber nicht Teil der ersten Version.
Zielgeräte: Ausschließlich neuere Android-Geräte vorausgesetzt (Rückwärtskompatibilität zu alten Android-Versionen ist kein Ziel) → Min SDK 29 (Android 10).
Hinweis zur Nutzung: Das Herunterladen von Audio über YouTube berührt YouTubes Nutzungsbedingungen und ggf. Urheberrecht der Inhalte. Die App ist für den privaten, nicht-kommerziellen Gebrauch der Testgruppe gedacht; Verantwortung für die Nutzung liegt beim Anwender.
2. Architektur & Technologie-Stack
Bereich
Technologie
Begründung
UI / App-Logik
Kotlin + Jetpack Compose
Native Android-Entwicklung, beste Play-Store-Kompatibilität, bestes Nutzungsgefühl
Spotify-Zugriff
Spotify Web API, Client Credentials Flow
Kein Nutzer-Login nötig, da nur öffentliche Playlists gelesen werden; Client-ID + Secret sind fest in der App eingebettet (nicht pro Nutzer)
YouTube-Suche & Download
Eingebettetes Python via Chaquopy + yt-dlp
Chaquopy ist seit Version 12.0.1 (gesponsert von Anaconda) kostenlos und Open Source (MIT-Lizenz) — keine Laufzeitbeschränkung oder Lizenzschlüssel mehr nötig, anders als in älteren Chaquopy-Versionen
→ konkrete Bibliothek
„yt-dlp-android“ (Projekt ffmpegkit-maintained/yt-dlp-android)
Bindet Chaquopy + yt-dlp bereits fertig ein und bietet eine saubere Java/Kotlin-API (YtDlp-Klasse). Spart gegenüber einer Eigenintegration erheblichen Aufwand. Vor Implementierung aktuelle Version/Maven-Koordinaten prüfen – Community-Projekt, kein offizielles Google/JetBrains-Produkt
Audio-Konvertierung
ffmpeg auf Android
Das ursprüngliche ffmpeg-kit (arthenica) wurde im April 2025 eingestellt, Artefakte aus Maven Central entfernt. Als Ersatz dient eine Drop-in-Nachfolgebibliothek (z. B. aus dem Projekt ffmpegkit-maintained), die dasselbe Package (com.arthenica.ffmpegkit) und dieselbe API nutzt, nur für Android (arm64-v8a) gepflegt wird. Auch hier: aktuellen Stand vor dem Einbau prüfen, da es sich um einen Community-Fork handelt
Dateizugriff
Storage Access Framework (SAF)
Ermöglicht einen frei wählbaren Speicherort gemäß modernem Android-Scoped-Storage
Lokale Metadaten
JSON-Datei pro Playlist-Ordner
Enthält Track-Liste + IDs als Grundlage für den Update-Abgleich; keine Datenbank nötig, da kein Mehrnutzer-Sync
3. Design: UI-Screens (Compose)
Screen 1 – Start/Übersicht
Eingabefeld: Spotify-Playlist-Link einfügen
Auswahl: Zielformat (MP3 / WAV / FLAC), z. B. als SegmentedButton oder RadioButton-Gruppe
Button „Speicherort wählen“ → öffnet SAF-Dokumentenbaum-Picker (einmalig festlegen, in SharedPreferences/DataStore gespeichert, später änderbar)
Button „Herunterladen“
Darunter: Liste bereits heruntergeladener Playlists (Name, Anzahl Songs, Buttons „Update“ / „Öffnen“ / „Löschen“)
Screen 2 – Fortschritt/Log (während eines Downloads oder Updates)
Gesamtfortschrittsbalken (z. B. „12 / 34 Songs“)
Aktueller Song-Name
Scrollbares Log-Textfeld (Status je Song: wird gesucht / wird geladen / konvertiert / fertig / fehlgeschlagen) — analog zur bisherigen PC-Version
Screen 3 – Playlist-Detail (optional, kann auch später ergänzt werden)
Liste der Songs einer Playlist mit Status (ok / fehlend / Fehler), Möglichkeit, einzelne fehlgeschlagene Songs erneut zu versuchen
Screen 4 – Einstellungen (minimal)
Standardformat, Standard-Speicherort
Visuell: Material-3-Standardtheme genügt für die Testphase, kein aufwendiges Custom-Design nötig.
4. Datenmodell
Pro Playlist-Ordner liegt eine playlist_index.json:
{  "spotify_playlist_id": "37i9dQZF1DXcBWIGoYBM5M",  "name": "Mein Mixtape",  "last_synced": "2026-12-21T10:00:00Z",  "tracks": [    {      "spotify_track_id": "...",      "title": "...",      "artist": "...",      "duration_ms": 215000,      "filename": "Titel - Interpret.flac",      "youtube_id": "..."    }  ]}
Ordnerstruktur:
<gewählter Speicherort>/  Mein Mixtape/    playlist_index.json    Song A.flac    Song B.flac  Anderes Mixtape/    playlist_index.json    ...
5. Matching-Algorithmus (automatische YouTube-Treffer-Auswahl)
Suchanfrage je Track: "<Titel> <Interpret> audio" über yt-dlp-Suche (z. B. ytsearch5:<query>, liefert Top-5-Ergebnisse)
Für jedes Ergebnis einen Score berechnen aus:
Titel-Ähnlichkeit (z. B. Jaro-Winkler oder Levenshtein-Ratio) zwischen Video-Titel und „Titel – Interpret“
Dauer-Abgleich: Toleranz ±5 Sekunden zur Spotify-Trackdauer; Treffer außerhalb der Toleranz werden stark abgewertet oder ausgeschlossen (filtert Live-Versionen, Mixes, Reaction-Videos heraus)
Treffer mit höchstem Score wird automatisch gewählt — keine Nutzerinteraktion nötig
Kein Treffer über einem Mindest-Score (z. B. < 0.5) → Song wird im Log als „fehlgeschlagen“ markiert, Nutzer kann ihn später manuell erneut anstoßen
6. Schritt-für-Schritt Entwicklungsplan
Schritt 1 — Projekt-Setup
Neues Android-Studio-Projekt, Kotlin + Jetpack Compose, Min SDK 29, Target SDK aktuell
Gradle-Abhängigkeiten einrichten: Compose BOM, Retrofit oder Ktor (für Spotify-API-Calls), Kotlin Coroutines
yt-dlp-android-Bibliothek einbinden (Maven-Repository gemäß aktueller Projekt-Dokumentation hinzufügen)
ffmpeg-Nachfolgebibliothek einbinden (aktuelle Maven-Koordinaten prüfen)
Schritt 2 — Spotify-API-Anbindung
Spotify-Developer-Dashboard: App anlegen → Client-ID + Client-Secret erzeugen
Client Credentials Flow implementieren (Access Token per HTTP-POST gegen accounts.spotify.com/api/token, Token cachen, vor Ablauf erneuern)
Funktion: Playlist-ID aus eingefügtem Link extrahieren (Regex auf open.spotify.com/playlist/<id>)
Funktion: Playlist-Metadaten abrufen (Name, alle Tracks inkl. Titel, Interpret, Dauer, Track-ID) über GET /v1/playlists/{id} — Pagination beachten (max. 100 Tracks pro Request)
Schritt 3 — Playlist-Import & Validierung
Eingegebenen Link validieren (ist es ein gültiger Spotify-Playlist-Link? ist die Playlist öffentlich/abrufbar?)
Bei Fehler: verständliche Fehlermeldung im UI (z. B. „Playlist nicht gefunden oder nicht öffentlich“)
Schritt 4 — YouTube-Suche & Matching
Für jeden Track aus Schritt 2: Suche via yt-dlp-android-API ausführen
Matching-Algorithmus aus Abschnitt 5 anwenden, besten Treffer auswählen
YouTube-Video-ID im Datenmodell vermerken
Schritt 5 — Download & Konvertierung
Audiospur des gewählten YouTube-Videos über yt-dlp extrahieren (bestmögliche verfügbare Audioqualität)
Konvertierung in Zielformat über ffmpeg-Bibliothek:
MP3: 320 kbps CBR
WAV / FLAC: verlustfreie Konvertierung aus der heruntergeladenen Quelle (Hinweis: die Ausgangsqualität ist durch YouTubes Audiocodec begrenzt; WAV/FLAC bedeutet hier verlustfreie Speicherung dieser Quelle, keine „Studioqualität“)
Fortschritt pro Song an UI zurückmelden (Callback/Flow)
Schritt 6 — Speicherung & Ordnerstruktur (SAF)
Beim ersten Start: Speicherort über SAF auswählen lassen, URI persistent merken (ContentResolver.takePersistableUriPermission)
Pro Playlist Unterordner anlegen (Name = Playlistname, Sonderzeichen für Dateisystem bereinigen)
Dateien im Zielformat ablegen, Dateinamen z. B. Titel - Interpret.<ext>
Schritt 7 — Metadaten-Persistenz & Update-Logik
Nach jedem Download: playlist_index.json schreiben/aktualisieren
Update-Funktion (Button + beim App-Start für alle vorhandenen Playlists):
Playlist erneut über Spotify-API abrufen
Track-IDs mit gespeichertem Index vergleichen
Entfernte Track-IDs → zugehörige Datei löschen, Eintrag aus JSON entfernen
Neue Track-IDs → Schritte 4–6 für diese Tracks ausführen, JSON ergänzen
Schritt 8 — UI-Implementierung
Screens aus Abschnitt 3 in Compose umsetzen
State-Management z. B. via ViewModel + StateFlow
Navigation zwischen Screens (Compose Navigation)
Schritt 9 — Fehlerbehandlung & Berechtigungen
Netzwerkfehler (Spotify-API, YouTube-Zugriff) abfangen, verständliche Meldungen anzeigen
Rate-Limits der Spotify-API berücksichtigen (HTTP 429 → Backoff/Retry)
Speicherberechtigungen für Android 10+ (SAF deckt das meiste ab, ggf. Internet-Berechtigung in Manifest)
Einzelne fehlgeschlagene Songs dürfen den Gesamtprozess nicht abbrechen (Fehler je Song isoliert behandeln)
Schritt 10 — Build & Testverteilung
Signierte Debug-/Release-APK erzeugen
Verteilung an Freunde z. B. über direkten APK-Download-Link oder Firebase App Distribution
Feedback einsammeln, iterieren
7. Spätere Ausbaustufen (nicht Teil dieser Version)
Play-Store-Veröffentlichung (Richtlinien vorab prüfen — Spotify-bezogene Downloader werden dort häufig abgelehnt)
Eigene Nutzer-OAuth-Logins für private Playlists
Manuelle Song-Auswahl bei unsicheren Treffern statt rein automatischem Matching
iOS-Version
8. Zusammenfassung für die umsetzende KI
Baue eine Kotlin/Jetpack-Compose-Android-App (Min SDK 29), die über die Spotify-Web-API (Client-Credentials-Flow, feste eingebettete Client-ID/Secret) öffentliche Playlists ausliest, zu jedem Track per eingebettetem yt-dlp (über Chaquopy, Bibliothek „yt-dlp-android“) automatisch den besten YouTube-Treffer per Titel-/Dauer-Abgleich findet, das Audio herunterlädt und per ffmpeg (Nachfolgebibliothek von ffmpeg-kit) verlustfrei in MP3/WAV/FLAC konvertiert, die Dateien in einem frei wählbaren Speicherort in einem nach dem Playlistnamen benannten Ordner ablegt, den Zustand in einer playlist_index.json pro Playlist speichert und per Update-Button sowie beim App-Start einen Abgleich mit der aktuellen Spotify-Playlist durchführt (gelöschte Songs entfernen, neue hinzufügen) — ganz ohne Server und ohne Nutzer-Login.

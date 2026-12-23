# Prüfbereiche

Wähle anhand der Architektur. Kennzeichne jeden relevanten Bereich als geprüft, teilweise geprüft, ungeprüft oder nicht anwendbar und begründe Ausnahmen. Verwende vorhandene Sicherheitsanforderungen zuerst. Für Web und APIs kann OWASP ASVS als Referenz dienen. Versionsnummer und konkrete Anforderungs-ID nur nach Abgleich mit der jeweiligen Ausgabe nennen.

## Identität und Zugriff

- Verfolge Anmeldung, Registrierung, Passwortwechsel, Wiederherstellung und Abmeldung. Prüfe sichere Passwort-Hashverfahren über etablierte Bibliotheken, Einmaligkeit und Ablauf von Rücksetzlinks sowie Schutz vor Kontoerkennung und automatisierten Versuchen.
- Prüfe Sitzungsrotation, Ablauf, Widerruf, Cookie-Attribute und bei Token die Signatur-, Aussteller-, Zielgruppen- und Zeitprüfung. Prüfe OAuth/OIDC-Flows einschließlich State, Nonce und PKCE entsprechend dem verwendeten Flow.
- Prüfe Berechtigungen bei jeder serverseitigen Aktion und jedem Objekt. Teste mit mindestens zwei getrennten Testidentitäten, verschiedenen Rollen und gegebenenfalls Mandanten. Berücksichtige Listen, Exporte, Hintergrundjobs und indirekte Objektzugriffe.
- Prüfe standardmäßig verweigerten Zugriff und explizite Freigaben. Prüfe Änderungen an Rollen, Einladungen und Besitzverhältnissen sowie veraltete Berechtigungen in Caches.

## Eingaben und Ausgaben

- Verfolge nicht vertrauenswürdige Daten aus HTTP, Dateien, Nachrichten und Integrationen bis zu Datenbank, HTML, Shell, Dateisystem und Vorlagen. Prüfe typisierte Eingaben, parametrisierte Abfragen und kontextgerechte Ausgabe-Kodierung.
- Prüfe Dateipfade nach Auflösung auf erlaubte Verzeichnisse, Upload-Größe und tatsächlichen Dateityp. Prüfe sichere Speicherung, Berechtigungen und Auslieferung aktiver Inhalte.
- Prüfe ausgehende HTTP-Aufrufe auf erlaubte Ziele, Weiterleitungen und Zugriff auf interne Adressen. Berücksichtige DNS-Auflösung und die tatsächliche Verbindung.
- Prüfe Deserialisierung, Template-Auswertung und dynamische Codeausführung. Bevorzuge sichere Formate und feste Operationen.

## Browser und APIs

- Prüfe CSRF bei cookiegestützten Änderungen, CORS mit konkreten erlaubten Ursprüngen, Sicherheitsheader und eine zum Inhalt passende Content Security Policy. Prüfe eingebettete Inhalte und Weiterleitungen.
- Prüfe Schema- und Feldvalidierung, Mass Assignment, Übermittlung unnötiger Daten, Pagination und Ressourcenlimits. Prüfe GraphQL-Feldrechte und Abfragekosten, sofern vorhanden.
- Prüfe Webhooks auf Signatur, Zeitfenster, Wiederholungsschutz und idempotente Verarbeitung. Prüfe interne APIs und WebSockets auf Identität und Berechtigung je Nachricht.

## Daten und Geschäftslogik

- Klassifiziere sensible Daten und prüfe Transport, Speicherung, Schlüsselverwaltung, Zugriff, Aufbewahrung und Löschung. Prüfe Logs, Fehlerantworten, Telemetrie, Backups und Caches auf unbeabsichtigte Offenlegung.
- Prüfe Geschäftsregeln über mehrere Schritte. Teste ungültige Zustandsübergänge, wiederholte Anfragen, konkurrierende Änderungen und idempotente Zahlungen oder Buchungen mit isolierten Testdaten.
- Prüfe Rate Limits und Quoten für kostspielige oder sensible Funktionen. Berücksichtige verteilte Instanzen und legitime Nutzung.

## Betrieb und Lieferkette

- Prüfe Lockdateien, Herkunft und unterstützte Versionen von Abhängigkeiten. Nutze verfügbare Audit-Werkzeuge und dokumentiere Datenstand, betroffene Version, Erreichbarkeit und Voraussetzungen. Ein Alarm allein bestätigt keine Ausnutzbarkeit.
- Prüfe Konfiguration für Debug-Modus, Fehlerseiten, TLS, Geheimnisse, Dienstkonten und minimale Rechte. Prüfe Container, Infrastructure as Code und CI/CD auf unnötige Berechtigungen und unsichere Artefaktquellen.
- Prüfe Protokollierung sicherheitsrelevanter Ereignisse mit angemessener Zugriffskontrolle und ohne Geheimnisse. Prüfe Wiederherstellbarkeit und Alarmierung soweit überprüfbar.

## Plattformabhängige Vertiefung

- Mobile Apps mit lokalen Speichern, Plattformberechtigungen, Deep Links, sicheren Schlüsselspeichern und Backup-Verhalten prüfen. Verlasse dich bei serverseitigen Rechten nie auf den Client.
- Bei Desktop-Apps Prozessgrenzen, IPC, Dateizugriffe und eingebettete Browser prüfen. Bei Cloud-Diensten Identitäten, Netzwerkgrenzen und Ressourcenrichtlinien untersuchen.
- Bei KI-Funktionen Eingaben und abgerufene Inhalte als nicht vertrauenswürdig behandeln. Prüfe Berechtigungen für Werkzeugaufrufe, Datenzugriff, Ausgabevalidierung und Schutz sensibler Informationen.

## Nachschlagewerke

- OWASP ASVS mit versionierten Anforderungen https://asvs.owasp.org/
- OWASP Cheat Sheet Series für Implementierungsdetails https://cheatsheetseries.owasp.org/
- Bei mobilen Anwendungen OWASP MASVS https://mas.owasp.org/

Prüfe bei Bedarf die aktuelle offizielle Ausgabe und dokumentiere die verwendete Version. Diese Checkliste allein belegt keine Konformität.

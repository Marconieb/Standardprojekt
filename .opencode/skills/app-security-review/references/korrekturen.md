# Korrekturen und Verifikation

## Auswahl

Behebe die Ursache an der Vertrauensgrenze. Prüfe gemeinsame Hilfsfunktionen und alle betroffenen Aufrufer. Bevorzuge bestehende, gewartete Framework-Funktionen. Ein Filter im Browser ersetzt keine serverseitige Prüfung. Vermeide selbst entwickelte Kryptografie und pauschales Abfangen von Fehlern.

| Befundklasse | Typischer Ansatz | Geeigneter Nachweis |
| --- | --- | --- |
| Fehlende Objektberechtigung | Zugriff anhand verifizierter Identität und Objektzugehörigkeit serverseitig begrenzen | Fremdes Objekt wird verweigert, eigenes bleibt erreichbar |
| Unsichere Datenbankabfrage | Parameterbindung und erlaubte Werte für dynamische Bezeichner | Sonderzeichen ändern die Abfragestruktur nicht |
| Unsichere HTML-Ausgabe | Kontextgerechte Kodierung, sichere Template-Defaults, bei erlaubtem HTML geprüfte Sanitization | Testinhalt wird als Text ausgegeben oder zulässig bereinigt |
| Unsichere Sitzung | Framework-Sitzungsfunktionen, Rotation und passende Cookie-Attribute | Alte Sitzung verliert nach Rotation oder Widerruf ihre Gültigkeit |
| Offenlegung von Geheimnissen | Zugriff begrenzen, sichere Konfiguration und Log-Redaktion | Fehlerpfade und Logs enthalten keine Testgeheimnisse |
| Verwundbare Abhängigkeit | Unterstützte korrigierte Version auswählen und Lockdatei aktualisieren | Audit und Kompatibilitätstests für die betroffene Version |

## Änderungen

1. Reproduziere den Fehler lokal, soweit möglich. Schreibe einen Test, der vor der Korrektur fehlschlägt. Wenn das nicht möglich ist, dokumentiere den Grund.
2. Implementiere eine begrenzte Änderung. Berücksichtige Fehlerfälle, Nebenläufigkeit, bestehende Daten und Kompatibilität. Bei Schemaänderungen plane Migration und Rücknahme.
3. Teste erlaubte und verweigerte Fälle sowie Rollen- und Mandantengrenzen. Verwende isolierte Fixtures und entferne temporäre Testdaten.
4. Führe gezielte Tests und anschließend passende Projektprüfungen aus. Prüfe den Diff und unterscheide neue Fehler von bereits bestehenden Problemen.
5. Dokumentiere Restfragen, Rollout-Risiken und gegebenenfalls nötige manuelle Schritte. Änderungen an Produktion, Schlüsseln oder externen Konten erfordern passende Freigaben.

## Werkzeuge

Nutze vorhandene Projektbefehle und prüfe vor Ausführung ihre Wirkung. Abhängigkeitsinstallation, Build-Skripte und Scanner können Code ausführen oder Netzwerkzugriffe auslösen. Bevorzuge lokale, reproduzierbare Prüfungen. Verwende externe Dienste nur im freigegebenen Umfang und sende keinen privaten Quellcode oder Geheimnisse an Dritte. Gib bei fehlenden Werkzeugen eine konkrete Alternative oder Prüflücke an.

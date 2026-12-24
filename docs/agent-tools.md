# Browser, Desktop und Design

## Projektlokale Werkzeuge

Die npm-Abhängigkeiten stehen mit festen Versionen in
`tools/agent-tools/package.json` und `package-lock.json`. Node.js wird benötigt.
Die Wrapper werden aus dem Projektstamm aufgerufen.

| Werkzeug | Aufruf |
|---|---|
| Browser | `& ./tools/agent-browser.ps1 skills get core` |
| Desktop | `& ./tools/agent-desktop.ps1 status` |
| Design | Skill `interface-design` |

Die Werkzeuge stammen von [agent-browser](https://github.com/vercel-labs/agent-browser)
und [agent-desktop](https://github.com/vercel-labs/agent-desktop).
Browser-Sitzungen erhalten einen eigenen Namen mit `--session`.
Desktop-Steuerung betrifft Windows-Anwendungen. Android-Prüfungen benötigen
weiterhin ein Gerät oder einen Emulator.

## Wiederherstellung

Im Ordner `tools/agent-tools` stellt `npm ci` die gepinnten Pakete wieder her.
Für Chrome for Testing kann anschließend `agent-browser install` über
`node_modules/.bin/agent-browser.cmd` ausgeführt werden. Der Wrapper verwendet
einen lokalen Browser unter `tools/agent-tools/chrome/chrome-win64/chrome.exe`,
falls vorhanden, und sonst die automatische Erkennung des Werkzeugs.
Browserdateien und Testartefakte werden nicht in Git aufgenommen.

## Designablauf

Der Skill `interface-design` orientiert sich an der visuellen Ausrichtung,
Typografie und Selbstkritik aus
[Anthropics Frontend-Design-Leitfaden](https://github.com/anthropics/skills/tree/719bc4d770751e89b8937629f83a2f87bcdef070/skills/frontend-design).
Er ergänzt diese für Compose und responsive Websites. Bei größeren Änderungen
einen kurzen Designentwurf erstellen, implementieren und gerenderte Ansichten
prüfen, soweit die passende Laufzeit verfügbar ist.

## Modellvergleich

`& ./tools/benchmark-models.ps1` führt drei
kleine lokale Aufgaben je Modell in separaten temporären Verzeichnissen aus.
Bei Bedarf lässt sich die CLI mit `-Cli <Pfad>` angeben.
Der Modellanbieter erhält die Aufgaben und verbraucht sein übliches Kontingent.
Ergebnisse und Testausgaben liegen unter `tools/agent-tools/artifacts/`.
Die Standardmodelle können mit `-Models` überschrieben werden. Die CLI muss
die angegebenen Modelle anbieten und eine passende Anmeldung haben.

Die Aufgaben prüfen normalisierte Eingaben, eine Zustandsreduktion und
Fortschrittswerte. Bewertet werden Laufzeit und unveränderte Tests. Die
Ergebnisse gelten für diese Aufgaben und sind eine Orientierung für die
Modellwahl. Die vorhandene Modellkonfiguration wird dabei nicht geändert.

## Geprüfter Stand

- Chrome for Testing 159 wurde lokal unter `tools/agent-tools/chrome/` abgelegt.
  Der Browser-Wrapper hat eine öffentliche Testseite geöffnet, gelesen und
  die eigene Sitzung geschlossen.
- Der Desktop-Wrapper nutzt agent-desktop 1.4.1. Ein neu gestartetes
  Paint-Fenster wurde beobachtet und anschließend geschlossen.
- OpenCode CLI 2.6.7 ist projektlokal installiert. Der Modellvergleich
  ist in [modellvergleich.md](wiki/modellvergleich.md) zusammengefasst.
- Die Android-Unit-Tests wurden mit `:app:testDebugUnitTest` erfolgreich
  ausgeführt. Geräte- und Bildschirmtests bleiben separat erforderlich.
---
name: release-vorbereiten
description: Release von LeoSync vorbereiten und ausführen (Rolle Release) - Umfang, Version, Prüfungen, offene Aufträge, Release-Build mit build.bat, Meldung an den Benutzer und bereinigtes Spiegeln in den GitHub-Klon mit tools\sync_github.py. Verwenden, wenn der Benutzer ein Release oder das Spiegeln in den GitHub-Klon will.
argument-hint: "[Version oder Hinweis, optional; 'nur spiegeln' für die Übertragung ohne Build]"
---

# Release vorbereiten

Vorgabe: $ARGUMENTS

**Nur die Rolle Release** (oder auf ausdrücklichen Auftrag des Benutzers). Der Benutzer lädt in die Play Console hoch, committet und pusht selbst. Rechte und Grenzen stehen im Masterprompt `.claude\roles\RELEASE-Specialist.md` §4.

1. **Wunsch und Umfang:** Release-Wunsch des Benutzers bestätigen (ohne ihn weder bauen noch spiegeln). Version aus `version.properties`, Änderungen aus den obersten Einträgen von `PATCHNOTES.md`. Bei «nur spiegeln» weiter mit Schritt 6.
2. **Offene Aufträge:** `powershell -NoProfile -ExecutionPolicy Bypass -File tools\Auftrag.ps1 liste` (ohne `-Rolle`, nur Überblick). Offene CRITICAL/HIGH oder offene Prüfungen von QA/UX zur Release-Version: nicht freigeben, dem Benutzer melden.
3. **Prüfungen** (nur lesend, Ausgaben gefiltert):
   - `powershell -NoProfile -ExecutionPolicy Bypass -File tools\Docs-Check.ps1 -NoTasks`
   - `powershell -NoProfile -ExecutionPolicy Bypass -File tools\check-public-data.ps1`
   - Oberster Eintrag in `PATCHNOTES.md` passt zur Version und ist kein Platzhalter.
4. **Freigaberegeln:** keine Freigabe bei offenen kritischen Fehlern, fehlenden nötigen Tests oder Prüfungen, Build-Problemen, ungeklärten Sicherheitsfragen, unvollständigen Versions- oder Patchnotes-Angaben. Unbekannte Testergebnisse gelten nicht als bestanden.
5. **Bauen:** `cmd /c "<voller Pfad>\build.bat -NoPause"` im Hintergrund; Ausgabe gefiltert, bei Fehlern `.build\last-build.log` nur für den Fehler. Build-Fehler: Auftrag an Development (Build-Fix, Version bleibt), danach erneut. Hat der Builder den PATCH erhöht: Auftrag an Documentation. Danach dem Benutzer melden: Version, Dateien in `releases\`, Prüfergebnisse, Tests auf dem Gerät, Freigabeempfehlung; ausdrücklich fragen, ob gespiegelt werden soll.
6. **In den GitHub-Klon spiegeln** (nur mit Zustimmung des Benutzers im Chat):
   - Probelauf: `python tools\sync_github.py` (ändert nichts). Zahlen nennen und jede Löschung aufzählen.
   - Abbruch im Probelauf: nichts umgehen. Fehlende Namensregel in `tools\sync_github_regeln.txt` ergänzen und wiederholen; andere Funde melden bzw. als Auftrag übergeben.
   - Nach der Zustimmung zu genau diesem Ergebnis: `python tools\sync_github.py --ausfuehren --ja` (der Hook fragt zusätzlich nach). `--viele-loeschen-ok` nur nach ausdrücklicher Bestätigung der Löschungen.
   - Im Klon nichts von Hand lesen, kopieren oder löschen. Danach committet und pusht der Benutzer mit GitHub Desktop.
7. **Abschluss** (nach dem Push, auf Ansage): Auftrag abschliessen, offene Schritte des Benutzers nennen, Abschlussbericht nach Masterprompt §6.

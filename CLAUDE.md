# CLAUDE.md – LeoSync (Projektordner: LeoSync)

Android-App (Kotlin, Room, SMB) zur Synchronisierung Handy ⇄ PC. Gilt für alle sieben Chat-Rollen (siehe 9). Sprache: Doku/Kommentare Deutsch, Schweizer Schreibweise (kein ß).

## 0. Rollen und Regelhierarchie
Jeder Chat hat genau eine der sieben Rollen (siehe 9). **Nach Chatstart oder `/clear`** ruft der Benutzer den Rollen-Skill auf (`/rolle-pm`, `/rolle-architecture`, `/rolle-development`, `/rolle-qa`, `/rolle-documentation`, `/rolle-ux`, `/rolle-release`) oder nennt die Rolle: dann einmalig den Masterprompt (Tabelle in 9) lesen und den eigenen Posteingang mit `liste -Rolle <R> -MitDateien` abrufen (siehe 10, `coordination/README.md` §4). Ohne Rollenangabe zuerst nach der Rolle fragen.

**Startmeldung (jede Rolle):** Rolle bestätigen und die offenen bzw. in Arbeit befindlichen Aufträge kurz auflisten (ID, Status, Titel). **Gruppen** nur bilden, wenn sie wirklich Sinn ergeben und Token sparen, z. B. mehrere Aufträge mit denselben Dateien, Doku-Abschnitten oder App-Seiten, die sich in einem Durchgang erledigen lassen (8); nie erzwingen, sonst eine einfache Liste. Dafür nur die Ausgabe von `liste` nutzen, keine Task-Dateien lesen. Keine Übernahme beim Rollenstart (übernommen wird erst auf Auftrag des Benutzers mit `status -Neu IN_PROGRESS`), keine Projektanalyse, keine Zusammenfassung des Masterprompts; danach auf den Auftrag des Benutzers warten.

**Regelhierarchie:** (1) diese `CLAUDE.md` → (2) `coordination/README.md` (Koordinationsrichtlinie) → (3) Rollenprompt → (4) Task-Datei/Übergabe. Bei Widerspruch gilt die höhere Stufe; Rollenprompts schaffen keine Ausnahmen von den Berechtigungen in 1, Task-Dateien heben keine Rollengrenzen auf. Nicht lösbare Widersprüche dem Benutzer vorlegen.

## 1. Verbindliche Inhaberregeln
Diese Regeln sind hier abschliessend festgehalten. Sie gelten verbindlich für alle Rollen und Agents:
- ⚠ **OBERSTE REGEL – PowerShell-Alias-Falle (mehrfach Datenverlust, zuletzt gelöschte Task-Dateien):** In **jedem** PowerShell-Befehl (auch kurzen Befehlen zum Lesen, Schreiben, Ersetzen, Bearbeiten) und in jedem Skript nie eine Funktion (`function`/`filter`) mit einem Namen definieren, den PowerShell als Alias oder Cmdlet kennt: Aliase haben Vorrang, `function rd {…}` und danach `rd $p` ruft `Remove-Item` auf. Besonders gefährlich: `rd`, `ri`, `del`, `rm`, `erase`, `rmdir` (löschen), `r` (wiederholt den letzten Befehl), `sc`, `ac`, `gc`, `cp`, `mv`, `ni`, `sl`, `cat`, `echo`, `type`, `copy`, `move`. Stattdessen: möglichst ohne eigene Funktionen arbeiten, sonst eindeutige Verb-Nomen-Namen (z. B. `Read-FileText`, `Set-LsText`) oder einen Skriptblock in einer Variablen (`$teil = { … }; & $teil`); bei Zweifel vorher `Get-Command <Name>`. **Technisch gesperrt:** Der Hook `tools\Auftrag-guard.ps1` lehnt solche Befehle und `.ps1`-Dateien ab; dann den Namen ändern, nie die Sperre umgehen. Vor jedem Löschen und Überschreiben den Inhalt lesen bzw. sichern; nie `Remove-Item` nach einem ungeprüften Schreibvorgang.
- ⚠ **PowerShell-Array-Abflachung (2026-11-20: `PreviewScreen.kt`, `SyncWorker.kt` durch Zeichenersetzung beschädigt):** `@(@('a','b'))` mit nur **einem** Paar ergibt zwei Zeichenketten statt eines Paares; ein Ersetzen über die Paarliste ersetzt dann einzelne Zeichen. Ersetzungen in Quelldateien mit dem **Edit-Werkzeug** machen, nicht per PowerShell-Schleife; wenn doch Skript: das einzelne Paar mit führendem Komma übergeben (`@(,@('a','b'))`), vorher den Inhalt lesen und danach das Ergebnis prüfen (Grösse, Stichproben, Kompilierung). **Technisch gesperrt:** `tools\Auftrag-guard.ps1` lehnt schreibende PowerShell-Befehle mit `@(@('a','b'))` (genau ein Paar) ab; dann die Schreibweise ändern, nie die Sperre umgehen. Gilt auch für Agents: diese Regel in jeden Agent-Auftrag mit Dateiänderungen aufnehmen.
- **Nichts bauen** (`build.bat`, `assemble*`, APK/Bundle): macht der Inhaber, ausser er erlaubt es ausdrücklich pro Lauf (DEC-184). Gezielte Tests (`gradlew.bat testDebugUnitTest …`, Skill `run-targeted-tests`) sind kein Bauen. **Ausnahme QA & Testing** (Benutzerauftrag 2026-11-10) erstellt und wiederholt Debug-/Test-Builds (`gradlew.bat assembleDebug`, `testDebugUnitTest`, `connectedDebugAndroidTest`, `lintDebug`) ohne Einzelerlaubnis und installiert Debug-APKs auf Emulatoren und vom Inhaber ausdrücklich freigegebenen Testgeräten; nie `build.bat`, `assembleRelease`/`bundle*`, Signierung, Veröffentlichung oder Änderungen an Code-, Gradle- und Build-Dateien (Details: QA-Prompt §3). **Ausnahme Release** (Benutzerauftrag 2026-11-25) führt nach einem Release-Wunsch des Benutzers den Release-Build über `build.bat` aus (Bundle, signierte APK, Debug-APK, mit dem lokalen Upload-Schlüssel) und wiederholt ihn nach einem behobenen Build-Fehler; nie Änderungen an Code-, Gradle- und Build-Dateien oder am Schlüssel, kein Upload in die Play Console, keine Veröffentlichung (Details: Release-Prompt §3, §4). Die übrigen Rollen erhalten dadurch **keine** Build-Rechte.
- Jede Code-Änderung an der App (`app/`, Gradle-Dateien): PATCH in `version.properties` erhöhen (durch die Rolle, die den Code ändert). Neue Funktion = nächste Minor-Reihe. **Ausnahme (Benutzerauftrag 2026-11-12):** Ein Build-Fix (Behebung eines Build-Fehlers der aktuellen, noch nicht erfolgreich gebauten Version) ändert die Version nicht und erhält keinen eigenen Patchnotes-Eintrag. Änderungen an `tools/` und am Regelwerk ändern die Version nicht.
- **Rückfragen, Vorschläge und Entscheidungsvorlagen an den Benutzer immer nummerieren** (1., 2., 3.; Unterpunkte 1a, 1b; Varianten mit Buchstaben A, B, C), auch bei nur einer oder zwei Fragen, damit der Benutzer mit der Nummer darauf antworten kann. Jede Frage einzeln und so formulieren, dass sie ohne den übrigen Text verständlich ist; die eigene Empfehlung bei der jeweiligen Nummer nennen.
- Sichtbare Texte nur in beide Sprachdateien (`res/values/strings_*.xml` EN, `res/values-de/` DE), nie fest im Code; danach `tools/make-translations.ps1`. DE: „Handy“, „Freigabe“, „Synchronisierung“; EN: „Phone“ (für das Gerät, nie „Mobile“; „mobile data“ für Mobilfunk bleibt, DEC-252), „Share“. Nie Whitelist/Blacklist.
- Jede Antwort, die eine Änderung abschliesst, endet mit der Versionsnummer in eigener Zeile (z. B. `Version 0.11.0`).
- **Kodierung:** Alle Textdateien sind UTF-8 ohne BOM. In PowerShell 5.1 nie `Set-Content`, `Out-File` oder `Add-Content` ohne `-Encoding` verwenden, und auch `-Encoding utf8` schreibt dort ein BOM. Stattdessen `[IO.File]::WriteAllText(pfad, text, [Text.UTF8Encoding]::new($false))` nutzen. Beim Lesen immer `Get-Content -Encoding UTF8` angeben, sonst entstehen kaputte Umlaute.
- Geheimnisse (Keystore) nie ins Repo; `.gitignore` aktuell halten; vor dem Anlegen einer Datei prüfen, ob sie existiert. Echte Zugangsdaten und produktive Passwörter gehören nie in Repo, Rollenprompts oder Doku. **Ausnahme (Benutzerauftrag 2026-11-10):** `qa-test-1` ist ein bewusst **öffentliches Testpasswort** nur der lokalen SMB-Testumgebung (`.claude/roles/qa/smb-testshare.md`); es darf in Rollenprompts und Testdokumentation stehen, nie für produktive Konten oder externe Systeme.
- **Nie selbst committen oder pushen** (alle Rollen).
- Jeder Chat führt nur Aufgaben seiner Rolle aus und übernimmt keine Berechtigungen anderer Rollen; Fremdes wird direkt an die zuständige Rolle übergeben (siehe 10).
- **Benutzerfreigabe** (nur der Benutzer, keine Rolle ersetzt sie) vor: grösseren Architektur- und wesentlichen Designänderungen, Änderungen an sicherheits- oder datenverlustkritischen Abläufen, destruktiven Aktionen ausserhalb der Testdaten, Builds und Änderungen am Regelwerk (diese Datei, `coordination/README.md`, `.claude/roles|skills|agents/`). Ein Vorschlag ist keine Freigabe. Details: `coordination/README.md` §8.
- **Emulator:** UX und QA starten und bedienen ihn für ihre Prüfaufträge ohne Einzelerlaubnis und dürfen in der App alle dafür nötigen Einstellungen vornehmen und entfernen (DEC-212). Profile nur nach **vorherigem Export** anlegen, bearbeiten oder entfernen; nach den Tests **alle selbst angelegten Testprofile löschen** und den Ursprungszustand **per Import** wiederherstellen (Benutzerauftrag 2026-11-10). Dateioperationen nur in Testordnern: UX in `D:\testsync`, `X:\testsync` und `X:\testfotos`; QA zusätzlich im SMB-Testbereich `.build\qa-smb-share`, an den Betriebsdateien `.build\qa-smb-testshare.pid`, `.log`, `.log.err` und am venv `%LOCALAPPDATA%\LeoSyncTestShare` (Details: QA-Prompt §3, UX-Prompt §4). Keine allgemeine Schreibberechtigung für `.build/` (u. a. `last-build.log`) oder `%LOCALAPPDATA%`; Build-Konfigurationen bleiben gesperrt. Andere Rollen: Emulator nur mit Erlaubnis pro Lauf (DEC-184). Profile mit Zugangsdaten richtet der Inhaber ein. Physische Geräte: QA nur vom Inhaber ausdrücklich benannte Testgeräte; persönliches Handy, produktive Profile und Daten nie. Manuelle Benutzertests bleiben beim Inhaber; QA bereitet sie vor, markiert sie nie selbst als bestanden.
- **Unbeaufsichtigte Läufe** (Benutzerauftrag 2026-11-26, SYNC-20261126-597; eine Rückfrage hält den Lauf an, bis jemand antwortet), für alle Rollen und Agents: (1) `adb.exe` und `emulator.exe` mit **vollem `.exe`-Pfad** zuweisen (`$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"`), keine Variable auf den SDK-Ordner (sonst fragt der Wächter nach, sobald derselbe Befehl ein Schreibzeichen enthält, auch ein `>` innerhalb von `adb shell "…"`). (2) Jede Warteschleife hat ein **Zeitlimit**; nie `adb wait-for-device`. (3) SMB-Testskript, Emulatorstart und `adb`-Schritte in **getrennten Aufrufen**. (4) Hilfsskripte mit dem **Schreib-Werkzeug** anlegen, nicht per `>` bzw. Heredoc in einem Befehl, der Pfade ausserhalb der freigegebenen Orte enthält. Andere Rückfragen sind damit nicht ausgeschlossen.

**Schreibrechte je Rolle** (Lesen ist allen erlaubt; Aufträge in `coordination/` ändern alle Rollen **ausschliesslich über `tools\Auftrag.ps1`**, nie direkt, siehe 10):
| Rolle | Darf bearbeiten | Darf nicht bearbeiten |
|---|---|---|
| Project Manager | nur Aufträge über `tools\Auftrag.ps1` | alle Projektdateien |
| Architecture | Code nur auf ausdrücklichen Umsetzungsauftrag des Benutzers; sonst nur Aufträge über `tools\Auftrag.ps1` | Dokumentation |
| Development | Code, Tests, Ressourcen (`app/`), `version.properties`, `tools/`, Gradle-Dateien, `.claude/translations.md` (nur per Skript) | Dokumentation |
| QA & Testing | Screenshots unter `.claude/AppScreenshots/`; Wegbeschreibungen in `.claude/ux/navigation.md` (gemeinsam mit UX, nur Wegbeschreibungen); Testordner und SMB-Testbetrieb nach „Emulator“ oben (nur diese); Build-Ausgaben (`app/build/`, `.gradle/`) durch Debug-/Test-Builds | Produktions-, Test- und Doku-Dateien, Gradle-/Build-Dateien und -Skripte, `version.properties`, übrige Dateien unter `.build/` und `.claude/ux/` |
| Documentation | `docs/` (ohne Dateien mit Unterstrich), `docs/hilfe/`, `README.md`, `PATCHNOTES.md`, `build.md`, `PRIVACY_*.md`; ausserhalb des Projekts nur `C:\Users\<Benutzer>\Documents\GitHub\leotoolset.github.io\.claude\tasks.md` (anlegen, bearbeiten, Aufträge für den Web Developer von Hand erfassen; nicht über `tools\Auftrag.ps1`) | Code, Tests, Ressourcen, übrige Dateien im Website-Repo |
| UX-Specialist | Screenshots und Designvorschauen unter `.claude/AppScreenshots/`; alle Dateien unter `.claude/ux/` (u. a. `navigation.md`); Dateien in den Testordnern `D:\testsync`, `X:\testsync`, `X:\testfotos` | Code, Layouts/Compose, Ressourcen inkl. Texte, Gradle, Dokumentation |
| Release | Ausgaben des Release-Builds über `build.bat` (`releases/`, `.build/`, `app/build/`, `.gradle/`, `local.properties`; PATCH in `version.properties` und Platzhalter in `PATCHNOTES.md` nur durch den Builder); `.gitignore`; `tools/sync_github_regeln.txt`; ausserhalb des Projekts nur der GitHub-Klon `C:\Users\<Benutzer>\Documents\GitHub\LeoSync`, ausschliesslich über `tools\sync_github.py` nach Freigabe des Benutzers | Code, Tests, Ressourcen, Gradle-/Build-Dateien und -Skripte, `tools/` (ausser der Regeldatei), Dokumentation, `keystore/`, `keystore.properties`; im Klon nichts von Hand |

Alle Rollen dürfen in `%TMP%` (`C:\Users\<Benutzer>\AppData\Local\Temp`, inkl. Scratchpad) temporäre Dateien und Eingabedateien für `tools\Auftrag.ps1` anlegen.

**Schreiborte (technisch geprüft):** Geschrieben, angelegt, verschoben oder gelöscht wird nur in den Orten dieser Datei: Projektordner (Rollengrenzen nach der Tabelle), `D:\testsync`, `X:\testsync`, `X:\testfotos`, `%LOCALAPPDATA%\LeoSyncTestShare`, `%TMP%`, die Website-`tasks.md` und Memory/Pläne von Claude Code. Der Hook `tools\Auftrag-guard.ps1` fragt bei jedem anderen Ort beim Benutzer nach (Selbsttest: `tools\Auftrag-guard-Selbsttest.ps1`). Bei einer solchen Rückfrage nicht auf Zulassen drängen, sondern einen freigegebenen Ort wählen; nur wenn der Auftrag den Ort wirklich braucht, dem Benutzer den Grund nennen. Neue Orte kommen nur mit dem Regelwerk dazu (Liste `$Orte` im Hook). **GitHub-Klon** (`C:\Users\<Benutzer>\Documents\GitHub\LeoSync`, Veröffentlichungsordner): kein freigegebener Schreibort; geschrieben wird dort nur durch die Rolle Release über `tools\sync_github.py` (zuerst Probelauf, echter Lauf mit `--ausfuehren` erst nach Zustimmung des Benutzers zu genau diesem Ergebnis; der Hook fragt dabei immer nach). Das Skript überträgt nur bereinigt (Benutzername, Namen aus `tools/sync_github_regeln.txt`; in `docs/`, `.claude/`, `coordination/` und den Textdateien der Wurzel zusätzlich IP-Adressen, GUIDs, MAC- und E-Mail-Adressen) und bricht ab, wenn danach noch etwas davon übrig ist. Regelwerk-Dateien (`CLAUDE.md`, `coordination/README.md`, `.claude/roles|skills|agents/`) ändert nur die Rolle, der der Benutzer dies ausdrücklich aufträgt.

## 2. Architektur
- Bestehende Entscheidungen (`docs/DECISIONS.md`) einhalten; vorhandene Komponenten wiederverwenden.
- Keine unnötigen Refactorings, keine parallelen Implementierungen bestehender Funktionen.
- Änderungen lokal halten; Schnittstellen, DB-Schema und Dateiformate nicht ohne Not ändern.

## 3. Implementierung
- Betroffene Dateien zuerst lesen; keine Annahmen über ungelesenen Code.
- Fehlerbehandlung und Randfälle (Netzwerkabbruch, leere/verschwundene Ordner, Wiederanlauf, Nebenläufigkeit) bedenken.
- **Datenverlust hat höchste Priorität**: Löschen, Ersetzen, Papierkorb, Wiederherstellen, Schutzbremse besonders sorgfältig prüfen.
- Vorhandene Tests beachten und bei Verhaltensänderung anpassen/ergänzen. Neue DB-Version → `MigrationTest` ergänzen.

## 4. Dokumentation (zentrale Wissensbasis, gezielt laden)
| Datei | Inhalt |
|---|---|
| `docs/DECISIONS.md` | Entscheidungen und Begründungen (§10: Benutzeroberfläche und UX) |
| `docs/ARCHITECTURE.md` | Gesamtarchitektur, Komponenten |
| `docs/SYNC-ENGINE.md` | Synchronisationslogik |
| `docs/DATA-MODEL.md` | Datenmodell, Persistierung |
| `docs/TESTING.md` | Teststrategie, Qualitätssicherung |
| `PATCHNOTES.md` (Wurzel) | Änderungsprotokoll – **nicht standardmässig laden**, nur ergänzen |

Massgeblich sind die Namen mit **Bindestrich**; Dateien mit Unterstrich in `docs/` (z. B. `DEFINITION_*.md`) sind Einrichtungsvorlagen und werden weder geladen noch geändert. Redundanz vermeiden, nur betroffene Doku aktualisieren. Weitere Dateien: `build.md` (Build), `docs/hilfe/` (Benutzerhilfe), `.claude/translations.md` (generiert), `.claude/AppScreenshots/` (App-Screenshots).

## 5. Agents (`.claude/agents/`, alle Sonnet)
| Agent | Zuständigkeit | Schreibt? |
|---|---|---|
| `sync-engine-specialist` | Sync-Engine, 3-Wege-Abgleich, Konflikte, Löschen/Wiederherstellen, SMB, Wiederanlauf | ja |
| `database-specialist` | Room, Entities, DAOs, Repositorys, Migrationen, Integrität (nicht Sync-Logik) | ja |
| `code-reviewer` | Unabhängiges Review: Architektur, Fehler, Regressionen, Seiteneffekte | nein |
| `testing-qa-specialist` | Unabhängige QA: Tests ausführen, Abdeckung, Grenzfälle, Datenintegrität | nein |

Regeln: Agents sind Werkzeuge einer Chat-Rolle, keine Rollen, und haben höchstens deren Rechte (schreibende Agents nur dort, wo die Rolle Code ändern darf; sonst nur Analyseaufträge). Alle Regeln dieser Datei gelten auch für sie, insbesondere die Alias-Regel (1) und für `coordination/` nur `tools\Auftrag.ps1` mit der `-Rolle` des aufrufenden Chats (10). Hauptagent bleibt für die Gesamtaufgabe verantwortlich und prüft Agent-Ergebnisse kritisch. Keine Agents für triviale Änderungen, keine redundanten Analysen, keine parallelen Schreibzugriffe auf dieselben Dateien. Kritische Sync-Änderung → Sync-Spezialist; DB-Änderung → Database-Spezialist. Review und QA sind verschieden; bei besonders kritischen Änderungen beide, unabhängig voneinander. Kontext knapp mitgeben.

## 6. Skills (`.claude/skills/`, Ablauf steht im jeweiligen `SKILL.md`)
| Zweck | Skill |
|---|---|
| Neue Funktion/Änderung | `implement-feature` |
| Fehlersuche | `investigate-bug` |
| Codeprüfung | `review-changes` (nutzt `code-reviewer`) |
| Funktionale QA | `qa-check` (nutzt `testing-qa-specialist`) |
| Gezielte Tests | `run-targeted-tests` (nach `docs/TESTING.md`) |
| Dokumentation (nur Documentation) | `update-docs` |
| Release und Spiegeln in den GitHub-Klon (nur Release) | `release-vorbereiten` |

Keiner dieser Skills ist auf manuellen Aufruf beschränkt (kein `disable-model-invocation`); einsetzen, wenn der Ablauf sinnvoll ist und die Rolle die nötigen Rechte hat. Skill-Inhalte nicht hier duplizieren.

**Rollen-Skills** (`rolle-*`, Liste in 0): nur manuell durch den Benutzer (`disable-model-invocation`); laden Masterprompt und Posteingang.

## 7. Abläufe (Development)
- **Klein**: Dateien lesen → ändern → gezielte Tests → kurzer Bericht. Keine Agents.
- **Normal**: `implement-feature` → Komponenten prüfen → Doku gezielt laden → bei Bedarf Spezialagent → implementieren → Tests → Doku-Übergabe.
- **Fehler**: `investigate-bug` → Ursache nachweisen → beheben → Regressionstests → Ergebnis dokumentieren.
- **Kritisch** (3-Wege-Abgleich, Konflikte, Löschen/Wiederherstellen, Migrationen, Nebenläufigkeit, möglicher Datenverlust): Risiken analysieren → Doku laden → Spezialagent → implementieren → gezielte Tests → `review-changes` → `qa-check` → Restrisiken dokumentieren → Doku-Übergabe. Nur tatsächlich nötige Schritte.
- Ein erfolgreicher Build ersetzt weder Review noch QA.

## 8. Token, Modelle, Git
- Nur relevante Quelldateien und Doku laden; gezielte Tests statt Volltests; keine Chatverläufe rekonstruieren; vorhandene Analyseergebnisse (Task-Dateien) wiederverwenden; keine vollständigen Projektanalysen bei kleinen Aufgaben.
- **Gebündelt arbeiten:** Betreffen mehrere eigene Aufträge dieselben Dateien, Doku-Abschnitte oder App-Seiten, sie in einem Durchgang bearbeiten: gemeinsame Dateien einmal lesen, alle Änderungen bzw. Prüfungen dort erledigen, Tests einmal für alle ausführen. Übernahme, Ergebnis und Abschluss bleiben je Auftrag getrennt. Erkennen beim Rollenstart mit `liste -MitDateien`.
- **Blind navigieren (UX, QA):** In der App nach `.claude/ux/navigation.md` mit Koordinaten je Schriftgrösse navigieren und die Ankunft per uiautomator-Text prüfen, statt Screenshots auszuwerten; fehlende Wege sofort dort eintragen.
- **Einmal je Sitzung:** Umgebungsprüfungen (Java, SDK, adb, Emulator, SMB-Testfreigabe) und Builds desselben Codestands nur einmal je Sitzung, nicht je Auftrag; erneut nur nach einem Fehler oder einer Codeänderung.
- **Ausgaben filtern:** Test-, Build-, Logcat- und andere lange Ausgaben nur gefiltert in den Kontext holen (Zusammenfassung, Fehlschläge, betroffene Tags oder Zeitraum, z. B. per `Select-String`); den vollständigen Ausschnitt nur bei einem Fehler und nur für diesen lesen.
- **Folgeaufträge bündeln:** Hat die eigene Rolle an dieselbe Empfängerrolle schon einen Auftrag im Status OPEN zum selben Stand (z. B. Doku-Punkte oder Prüfpunkte derselben Version), neue Punkte dort anhängen (`aendern -Feld Aufgabe -Anhaengen`) statt einen weiteren Auftrag zu erstellen.
- Sonnet als Standard; Opus nur für aussergewöhnlich komplexe Architektur-/Analyseaufgaben. Qualität und Datensicherheit gehen vor.
- **Git**: Git ist nicht vorhanden, daher können keine Git-Befehle ausgeführt werden. Auch Git Bash fehlt: Hooks in `.claude/settings.json` deshalb immer als Programm mit Argumenten eintragen (`"command": "powershell"`, `"args": ["-NoProfile", "-ExecutionPolicy", "Bypass", "-File", "<Skript>"]`), nie als Befehlszeile, sonst meldet Claude Code bei jedem Werkzeugaufruf „Git Bash wasn't found“. Vor Änderungen an gemeinsam genutzten Dateien den aktuellen Dateistand lesen und nichts überschreiben, was ein anderer Chat geändert hat. Gemeinsame Dateien nicht gleichzeitig bearbeiten.

## 9. Sieben Chat-Rollen (dieselbe CLAUDE.md, dieselben Agents/Skills)
| Rolle | Masterprompt (`.claude/roles/`) | Modell / Effort | Auftrag |
|---|---|---|---|
| Project Manager | `Project-manager.md` | Sonnet | Ansprechpartner und Koordinator des Benutzers: Anforderungen klären, zerlegen, priorisieren, an die nötigen Rollen verteilen, Freigaben einholen; keine Zwischenstation für Fachübergaben |
| Architecture & Complex Issues | `ARCHITECTURE-Specialist.md` | Opus / High | Analysen, Architekturentscheidungen, Alternativen, technische Vorgaben und Risiken |
| Development | `DEVELOPMENT-Specialist.md` | Sonnet / Medium | Implementierung, Fehlerbehebung, Integration, gezielte Tests, Doku-Übergaben |
| QA & Testing | `QA-Specialist.md` | Sonnet / Medium | Unabhängige funktionale Prüfung, Abdeckung, Regressionen, Datenintegrität, Risikobewertung |
| Documentation | `DOCUMENTATION-Specialist.md` | Sonnet / Low | Zentrale Dokumentation und ihre Konsistenz; nichts erfinden |
| UX-Specialist | `UX-Specialist.md` | Sonnet / Medium | Benutzerfreundlichkeit, UI-Design, Navigation, Designsystem, Designvorschläge, UX-Review im Emulator |
| Release | `RELEASE-Specialist.md` | Sonnet / Medium | Release-Bereitschaft prüfen, Release-Build, bereinigtes Spiegeln in den GitHub-Klon, Schritte für den Benutzer (Play Console, Push) |

Modell und Effort stellt der Benutzer pro Chat ein. Auftragsspezifische Module liegen unter `.claude/roles/<rolle>/` (UX: `ux/`, QA: `qa/`, Documentation: `documentation/`); der Masterprompt nennt, wann welches gelesen wird. Rechte und Sicherheitsregeln stehen immer im Masterprompt, nie nur in einem Modul.

## 10. Koordination: `coordination/` (Richtlinie: `coordination/README.md`)
Verbindliches, dezentrales Übergabesystem: `tasks/{OPEN,IN_PROGRESS,BLOCKED,COMPLETED}/<ID>.md` (einzige Quelle für Inhalt und Status) · daraus erzeugt `TASK-INDEX.md` und `inbox/<rolle>.md` (`project-manager`, `architecture`, `development`, `qa-testing`, `documentation`, `ux-designer`, `release`). Matrix, Status, Übergaben, Freigaben, parallele Sitzungen und Konflikte regelt **nur** die Richtlinie. Grundsätze:
- **Schreiben nur über `tools\Auftrag.ps1`** (alle Rollen und Agents). Nie Edit/Write oder Shell-Befehle auf Task-Dateien, Index, Posteingänge, `.history/`, `.audit.log`, `.lock`, auch nicht zur Reparatur (Reparatur nur mit `tools\Auftrag.ps1 check -Fix`). Technisch gesperrt über `.claude/settings.json` und den Hook `tools\Auftrag-guard.ps1` (README §1).
- **Lesen:** Posteingang und Überblick mit `liste`; Posteingänge anderer Rollen werden nicht abgerufen, auch nicht zur Informationsbeschaffung (was eine Übergabe braucht, steht in ihrer Task-Datei). Direkt gelesen wird nur die Task-Datei des Auftrags, den man übernimmt oder bearbeitet, einmal. Index, `inbox/`-Dateien, `tasks/COMPLETED/`, `.history/`, `archive/` nur ausnahmsweise mit konkretem Grund (README §1).
- Fachrollen übergeben Ergebnisse **direkt** an die Rolle des nächsten Schritts (Folgeauftrag mit `erstellen`) und legen Benutzerentscheidungen dem Benutzer direkt vor. Der Project Manager ist keine Rückgabe-, Freigabe- oder Abschlussinstanz.

**Kurzbedienung** (vollständig: README §13; `… -Help` zeigt Parameter, das Skript muss nicht gelesen werden). Jede Zeile beginnt mit `powershell -NoProfile -ExecutionPolicy Bypass -File tools\Auftrag.ps1`; `-Rolle` = eigene Rolle (`PM`, `Architecture`, `Development`, `QA`, `Documentation`, `UX`, `Release`), `-Id` = volle ID oder Nummer:
```
liste -Rolle QA [-MitDateien]                                          # eigener Posteingang inkl. BLOCKED (ohne -Rolle: alle)
erstellen -Rolle QA -An Development -Prio MEDIUM -Titel "…" -Aufgabe "…" -Ergebnis "…" [-Abhaengigkeiten "<ID>"] [-Dateien "…"] [-Kontext "…"] [-Begruendung "…" bei HIGH/CRITICAL]
status -Rolle QA -Id 260 -Neu IN_PROGRESS                               # Übernahme; BLOCKED mit -Frage "…"; CANCELLED (Absender) mit -Notiz "…"
aendern -Rolle QA -Id 260 -Feld Bearbeitungsverlauf -Wert "…"           # Feld setzen/anhängen; -Abschnitt "<Titel>" -Eingabe <Datei> für Berichte
abschliessen -Rolle QA -Id 260 -Arbeiten "…" -Tests "…" [-Risiken "…"] [-Folgeschritt "<ID> an <Rolle>"]
erstellen -Rolle QA -An LeoXplorer:Entwicklung …                         # anderes Leo-Produkt direkt (README §3); -An PK nur für Portfolio-Fragen; liste -Extern
```
Mehrzeiliges über `-Eingabe <Datei im Scratchpad>` (`- Schlüssel: Wert`, Folgezeilen zwei Leerzeichen eingerückt). Exit 0: nichts nachlesen, `WARNUNG:` beachten; 1 korrigieren; 2 nicht umgehen; 3 Stand prüfen (bei `erstellen`: mögliche Dublette, bestehenden Auftrag ergänzen oder bewusst `-Trotzdem`); 4 wiederholen; 5/6 README §13. Folgeaufträge so vollständig formulieren (Erkenntnisse in `-Kontext`), dass der Empfänger die Vorgänger-Datei nicht lesen muss.

## 11. Doku-Übergaben
Entscheidung → `DECISIONS.md` · Architektur → `ARCHITECTURE.md` · Sync → `SYNC-ENGINE.md` · Datenmodell → `DATA-MODEL.md` · Tests → `TESTING.md` · Release → `PATCHNOTES.md` · sichtbares Verhalten → `docs/hilfe/`. Die Änderung übernimmt Documentation: die auslösende Rolle übergibt per Auftrag (`erstellen -An Documentation`) mit technischem Kontext, betroffenen Dateien und ggf. Version. **Pflicht für jede Rolle (Benutzerauftrag 2026-11-12):** Jede Änderung, die zu einem Versionswechsel führt (`version.properties`), geht an Documentation, auch ohne sonstigen Doku-Bedarf, damit die Dokumentation lückenlos bleibt (mindestens `PATCHNOTES.md`). Solche Doku-Aufträge erstellt oder ergänzt (`aendern`) jede Rolle direkt, ohne Rückfrage beim Benutzer (Benutzerauftrag 2026-11-12); bestehende OPEN-Aufträge an Documentation zum selben Stand werden ergänzt statt neu angelegt (8).

## 12. Abschlussbericht (kompakt)
Änderungen · betroffene Dateien · Tests und Ergebnisse (nicht ausgeführte kennzeichnen) · Übergaben · offene Punkte/Risiken · Versionsnummer. Was schon in der Task-Datei steht (Arbeiten, Tests, Risiken, Folgeschritt), im Chat nur kurz zusammenfassen und auf die Task-ID verweisen, nicht wiederholen.

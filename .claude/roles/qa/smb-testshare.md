# QA-Modul: lokale SMB-Testfreigabe für den Emulator

Zum Masterprompt `.claude/roles/QA-Specialist.md`. Lesen, sobald eine Prüfung einen eigenen PC/Server braucht (Hostwechsel-Dialog DEC-208, PC-Kennung, Verbindungstest, Synchronisierung gegen eine Freigabe). Rechte stehen im Masterprompt §3 und in `CLAUDE.md` §1; Emulatorablauf im Modul `qa/emulator.md`.

Werkzeug: `tools\qa-smb-testshare.ps1` (+ `qa-smb-testshare.py`, Python/impacket; gemeinsames Werkzeug aller Leo-Produkte, Hauptfassung `_vorlage/module/smb-testshare/`, gepflegt von `Leo:WZ`; Wünsche per Auftrag an `Leo:WZ`). Hilfe: `-Help` (startet nichts; unbekannte Parameter brechen ab). Selbsttest: `tools\qa-smb-testshare-Selbsttest.ps1` (Kopie unter `tmp\`, freier Port, ohne adb; ohne venv werden die Serverfälle übersprungen).
- **Start:** `powershell -NoProfile -ExecutionPolicy Bypass -File tools\qa-smb-testshare.ps1` · `-Status` · `-Stop` (Stop nach der Prüfung) · `-OhneAdb` (nur Server, ohne `adb reverse`). venv: gemeinsam `%LOCALAPPDATA%\LeoTestShare`; fehlt es, nutzt das Skript das bestehende `%LOCALAPPDATA%\LeoSyncTestShare` weiter; erst wenn keines vorhanden ist, legt es `LeoTestShare` an (impacket aus PyPI). Es legt den Freigabeordner `.build\qa-smb-share` an, startet den Server auf `127.0.0.1:4445` und setzt `adb reverse tcp:445 tcp:4445` (nötigenfalls `adb root`; danach ggf. `adb unroot`). Optional `-Guid` (16 Zeichen) für eine andere PC-Kennung, `-Serial` bei mehreren Geräten. Alle Server-Optionen gelten nur beim Start (vorher `-Stop`); `-Status` zeigt die beim Start gesetzte Konfiguration (ohne Passwörter, Datei `.build\qa-smb-testshare.config`).
- **Optionen** (Stand 0.25.12, Development 2026-11-21/22 auf Wunsch von QA und Inhaber, SYNC-20261121-553; Hilfe im Kopf des Skripts):

| Parameter | Wirkung / Einsatz |
|---|---|
| `-VolumeSerial <n\|0xHEX>` | Datenträger-Seriennummer (Standard `0xABCDEFAA`); zwei Starts mit verschiedenem Wert lösen «Anderes Laufwerk erkannt» aus (nur die Seriennummer entscheidet seit 0.25.7, nicht die Ordnerzeit) |
| `-Signing auto\|required\|off` | `auto` Standard (Server signiert, wenn der Client es verlangt), `required` Server verlangt Signierung, `off` Server signiert nie: Fall «Server unterstützt keine Signierung» (Rückfall und Verlaufswarnung, 0.25.12, Auftrag -560) |
| `-User2 <n> -Password2 <pw>` | zweiter Benutzer (anderes Konto am selben PC) |
| `-LockoutAfter <n>` | Konto wird nach n Fehlanmeldungen mit STATUS_ACCOUNT_LOCKED_OUT gesperrt (auch mit richtigem Passwort, bis zum Neustart); für Anmeldepause und Kontosperre-Schutz |
| `-DenyPath <muster>[,…]` | Öffnen passender Pfade ergibt Zugriff verweigert (`fnmatch`, ohne Gross-/Kleinschreibung, Trenner `/`); Ordner selbst und Inhalt getrennt angeben: `Gesperrt` und `Gesperrt/*` |
| `-DiskFullAfterBytes <n>` | nach n geschriebenen Bytes (seit Serverstart) «Datenträger voll» beim Schreiben |
| `-LatencyMs <n>` | jede Anfrage um n ms verzögern |
| `-DropAfterSeconds <s>` | Verbindung s Sekunden nach der ersten Anfrage hart trennen (die ersten `-DropCount` Verbindungen); ergänzt `-DropAfterBytes` |
| `-ThrottleKBps <n>`, `-DropAfterBytes <n>`, `-DropCount <k>` | Datenrate bremsen bzw. Trennung nach n Bytes (Dateiänderung während des Laufs, Abbruchtests) |
| `-ReadOnlyShare` | zusätzliche Freigabe `QARO` nur lesen (`.build\qa-smb-share-ro`) |
| `-SecondShare` | zusätzliche Freigabe `QA2` (`.build\qa-smb-share2`) |
| `-Dir <ordner>`, `-Address <ip>` | anderer Freigabeordner; Bindeadresse (Standard nur `127.0.0.1`, für Tests mit einem Gerät im LAN `0.0.0.0` bzw. die LAN-Adresse, dann ohne `adb reverse`) |
| `-Reset` | Freigabeordner leeren (nur unter `.build`, nur bei gestopptem Server), danach neu starten mit `hallo.txt` |
| `-SetTime <relpfad> -Time "<datum>"` | Änderungszeit einer Datei im Freigabeordner setzen (Konfliktmodus «neuere Datei» mit Toleranz 2 Minuten, Auftrag -554); der Server muss dafür nicht stehen |
- **In der App:** Freigabe-Pfad `\\127.0.0.1\QA`, Benutzer `qa`, Passwort `qa-test-1` (bewusst **öffentliches Testpasswort**, kein Geheimnis, nur für diese lokale Testumgebung; darf in Rollenprompts und Testdokumentation stehen, nie für produktive Konten oder externe Systeme, `CLAUDE.md` §1). Ein zweiter Hostname auf denselben Server (`\\localhost\QA`) dient dem Hostwechsel-Test. Hostwechsel-Dialog erscheint nur bei gespeichertem Profil im Modus «Nur PC-Kennung» oder «Beides».
- **Grenzen:** Die App verbindet fest auf Port 445 (kein Port im Pfad), Windows belegt 445, daher Server auf 4445 plus Umleitung. Der Server meldet immer dieselbe Server-GUID (ausser `-Guid`). impacket spricht nur **SMB 2.0.2**: kein SMB 3, **keine Verschlüsselung** und keine 3.x-Dialekte; der Server ist also immer der Fall «nur SMB 2.x». Verschlüsselung («Wenn möglich» wirksam, «Erforderlich» erfüllt) und SMB 3 brauchen einen echten Windows-PC oder Samba. `-Signing off` ist mit smbj noch nicht belegt (Auftrag -560: Prüfen, ob die smbj-Meldung bei fehlender Signierung das Wort «sign» enthält; sonst den genauen Text festhalten). Der Server wurde im Entwicklungslauf nur mit dem impacket-Client geprüft, nicht mit der App.
- Testprofile für die Freigabe nach der Prüfung löschen und den Ursprungszustand per Import wiederherstellen (Modul `qa/emulator.md`).

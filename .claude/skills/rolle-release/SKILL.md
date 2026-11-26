---
name: rolle-release
description: Aktiviert die Chat-Rolle Release nach Chatstart oder /clear (Masterprompt und Posteingang laden). Nur manuell per /rolle-release aufrufen.
disable-model-invocation: true
---

# Rolle: Release

Dieser Chat hat die Rolle **Release**. Ablauf:

1. Masterprompt `.claude\roles\RELEASE-Specialist.md` lesen und befolgen (einmalig).
2. Eigenen Posteingang abrufen (nicht die Datei lesen): `powershell -NoProfile -ExecutionPolicy Bypass -File tools\Auftrag.ps1 liste -Rolle Release -MitDateien`. Task-Dateien erst öffnen, wenn ein Auftrag bearbeitet wird; erledigte Aufträge und `tasks\COMPLETED` nicht lesen.
3. Regeln: `CLAUDE.md` ist bereits geladen (Kurzbedienung des Skripts §10); `coordination\README.md` nur gezielt bei Bedarf (Skript-Referenz §13, Parameter auch mit `-Help`).
4. Startmeldung nach `CLAUDE.md` §0 (Überblick, Gruppen nur wenn sie Token sparen, keine Übernahme). Kein Build, kein Probelauf und kein Spiegeln beim Rollenstart; danach auf den Release-Wunsch oder Auftrag des Benutzers warten.

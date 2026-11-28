# Synchronisationsengine – LeoSync (Sync2PC)

> **Stand:** Version 0.24.8, nachgeführt; Architecture-Prüfung gegen Code 0.21.1 ( SYNC-20261120-470, nachgeführt von Documentation, SYNC-20261120-473), Room-Datenbankversion 12; danach punktuell bis 0.24.8 ergänzt (0.24.8: smbj 0.14.0, BouncyCastle 1.87, Laufwerkskennung mit Seriennummer, DEC-307; 0.24.6: Pause nach Fehlanmeldung, DEC-306; 0.24.5: PC-Vertrauen nur aus bestätigter Sicherung, DEC-305; 0.24.2: Sicherung Format 2, DEC-304; 0.24.0: Schutzbremse für ersetzte Dateien, DEC-303; 0.23.9: Löschen nach der Sicherung nach Medientyp; 0.23.8: Speicherbudget je Laufwerk; 0.23.7: Konfliktentscheidung bleibt bis zur Übertragung; 0.23.6: Upload-Fortsetzen mit Identität; 0.23.5: Medienberechtigung; 0.23.2: «Speicher freigeben» nur gegen das gewählte Profil; 0.21.2: Aufräumen von Merkern und `.s2ptmp`, DEC-300; 0.23.0: Heimatland ohne Standardwert, DEC-302). Nachgetragen am 2026-11-26: 0.25.9 bis 0.25.12 (Konfliktmodus «neuere Datei», alte Version in den Papierkorb, Endungen `.leotmp`/`.leoold`, Prüfstufe «Aus» entfällt, Signierung ab der ersten Verbindung; DEC-314, DEC-315). Abschnitt 20 bleibt als Änderungsübersicht 0.17.3 bis 0.21.1. **Massgebliche Quelle ist der Quellcode** unter
> `app/src/main/java/com/sync2pc/app/`. Dieses Dokument beschreibt ausschliesslich den **implementierten** Zustand.
> Geplantes steht nur in Abschnitt 18 und ist dort als „nicht umgesetzt“ gekennzeichnet.
>
> **Kennzeichnung im Text**
>
> | Marke | Bedeutung |
> |---|---|
> | **[IMPL]** | im Code nachweisbar umgesetzt |
> | **[RISIKO]** | umgesetzt, aber mit einer Lücke oder einem Datenverlust-Risiko, das hier benannt wird |
> | **[FEHLT]** | ein Schutz, den man erwarten könnte, existiert im Code nicht |
> | **[OFFEN]** | aus dem Code nicht eindeutig nachvollziehbar oder nicht geprüft |
>
> **Zuständigkeit dieser Datei:** Abläufe und Regeln der Synchronisation. Bibliotheken, Modulstruktur und Android-Details
> → `docs/ARCHITECTURE.md`; Tabellen und Spalten → `docs/DATA-MODEL.md`; Entscheidungsgründe (DEC-xxx) →
> `docs/DECISIONS.md`; Build und Testbefehle → `docs/TESTING.md`.

---

## Inhaltsverzeichnis

1. [Quellen und Analysegrundlage](#1-quellen-und-analysegrundlage)
2. [Überblick](#2-überblick)
3. [Synchronisationsablauf](#3-synchronisationsablauf)
4. [3-Wege-Abgleich (Ordner-Profile)](#4-3-wege-abgleich-ordner-profile)
5. [Konflikterkennung und Konfliktbehandlung](#5-konflikterkennung-und-konfliktbehandlung)
6. [Dateioperationen und Übertragung](#6-dateioperationen-und-übertragung)
7. [Löschlogik und Wiederherstellung](#7-löschlogik-und-wiederherstellung)
8. [Metadaten und Dateivergleich](#8-metadaten-und-dateivergleich)
9. [Synchronisationsprofile](#9-synchronisationsprofile)
10. [SMB-Kommunikation](#10-smb-kommunikation)
11. [Nebenläufigkeit und Hintergrundverarbeitung](#11-nebenläufigkeit-und-hintergrundverarbeitung)
12. [Fehlerbehandlung und Wiederanlauf](#12-fehlerbehandlung-und-wiederanlauf)
13. [Datenbank und Synchronisationszustand](#13-datenbank-und-synchronisationszustand)
14. [Kritische Invarianten und Schutzmechanismen](#14-kritische-invarianten-und-schutzmechanismen)
15. [Tests und bekannte Einschränkungen](#15-tests-und-bekannte-einschränkungen)
16. [Konkrete Beispiele](#16-konkrete-beispiele)
17. [Risikoregister](#17-risikoregister)
18. [Offene Fragen, Nicht-Geprüftes, Geplantes](#18-offene-fragen-nicht-geprüftes-geplantes)
19. [Abgrenzung und Verweise](#19-abgrenzung-und-verweise)

---

## 1. Quellen und Analysegrundlage

### 1.1 Tatsächlich gelesen (Zeile für Zeile)

> **Historische Analysegrundlage (0.11.0).** Architecture hat am 2026-11-20 zusätzlich `SyncWorker` (Z. 55–415), `MirrorPlanner`, `SyncScheduler`, `NetworkRules`, `WifiHelper`, `Receivers`, `PcIdentity`, `KnownNets`, `MirrorGuard`, `TransferIntegrity` und `SmbSession` (Signaturen) gegen Code 0.21.1 geprüft (SYNC-20261120-470).

| Bereich | Dateien (alle unter `app/src/main/java/com/sync2pc/app/`) |
|---|---|
| Engines | `sync/SyncEngine.kt` (Fotos), `mirror/MirrorEngine.kt` (Ordner), `sync/SyncRunner.kt` |
| Hintergrund | `sync/SyncWorker.kt`, `sync/SyncScheduler.kt`, `sync/TriggerWorker.kt`, `sync/Receivers.kt`, `sync/TransferLocks.kt`, `sync/PendingCheck.kt` |
| SMB / lokal | `smb/SmbSession.kt`, `mirror/LocalTree.kt`, `media/MediaScanner.kt` |
| Regeln | `mirror/MirrorGuard.kt`, `mirror/TransferPlan.kt`, `mirror/FileFilter.kt`, `sync/PartialHash.kt`, `sync/FolderNames.kt`, `sync/TargetResolver.kt`, `sync/Errors.kt` |
| Papierkorb | `mirror/TrashIndex.kt`, `mirror/TrashPolicy.kt`, `mirror/TrashPurge.kt`, `mirror/TrashCleaner.kt`, `mirror/RestoreManager.kt`, `mirror/MirrorLock.kt`, `mirror/FolderFreer.kt` |
| Löschen Fotos | `sync/DeletionManager.kt`, `sync/SpaceFreer.kt` (nur die ersten 120 Zeilen) |
| Daten | `data/Entities.kt`, `data/SyncDao.kt`, `data/AppDatabase.kt` (Migrationen), `data/GlobalSettings.kt` (nur `minFileAgeMinutes`, `parallelUploads`) |
| Tests | `MirrorGuardTest`, `TransferPlanTest`, `VerifyLevelTest`, `TrashPurgeTest`, `MigrationTest` (Inhalt gelesen); `TrashIndexTest` (Ausschnitt); übrige Testklassen nur über Testnamen und Grep nach Engine-Klassen |
| Doku | `docs/DECISIONS.md` (Abschnitte 2, 3, 4 teilweise, 7 teilweise, 8), `docs/ARCHITECTURE.md` (§7, §12–14), `docs/DATA-MODEL.md` (nur Überschriften), `PATCHNOTES.md` (Kopf), `version.properties` |

### 1.2 Nicht oder nur oberflächlich gelesen

`media/MediaAnalyzer.kt`, `geo/CountryLookup.kt`, `sync/WifiHelper.kt`, `sync/PauseService.kt`, `sync/Notifications.kt`,
`sync/StaleCheck.kt`, `backup/*`, `ui/*` (ausser `ConflictScreen`-Ausschnitt), `README.md`,
der Rest von `sync/SpaceFreer.kt`. Aussagen dazu sind als **[OFFEN]** gekennzeichnet oder verweisen auf DECISIONS.

### 1.3 Abweichungen zwischen Dokumentation und Code

| # | Dokumentation sagt | Code sagt | Hier gilt |
|---|---|---|---|
| A1 | `DECISIONS.md` DEC-035: „Der Ordner-Sync läuft sequenziell.“ | `MirrorEngine.runTransfers` führt Übertragungen mit 1–4 parallelen Workern aus (`MirrorEngine.kt:472`, seit 0.3.0 laut Kommentar). Nur Phase A (Verwaltung) ist sequenziell. | Code |
| A2 | Klassenkommentar `MirrorEngine` (Z. 47–56): „Ersetzte oder gelöschte Dateien landen immer in `.LeoSync-Papierkorb/<Datum>/…`“ | Der Papierkorb heisst seit 0.8.0 `.LeoSync-Bin`, seit 0.16.33 `@LeoSync-Bin` (`MirrorEngine.TRASH_DIR`, DEC-260). Ersetztes landet nicht „immer“ im Papierkorb: bei einseitiger Änderung nur mit `keepVersions` (Abschnitt 6.5). | Code |
| A3 | `DECISIONS.md` DEC-036: „… nie endgültig gelöscht“ | Der Papierkorb wird nach `trashRetentionDays` automatisch und von Hand geleert (`purgeTrash`, `TrashCleaner`). „Nie“ gilt nur für den Sync selbst. | Code |
| A4 | *(erledigt 2026-11-08)* Frühere Verweise auf die Unterstrich-Datei `docs/SYNC_ENGINE.md` (Arbeitsauftrag) | Datei entfernt; `ARCHITECTURE.md` §13 verweist auf `docs/SYNC-ENGINE.md`. | Diese Datei |
| A5 | `DECISIONS.md` DEC-037: „Beide behalten“ → `*_Konflikt-Handy.*` | Seit 0.8.0 `_conflict-phone` (`MirrorEngine.CONFLICT_SUFFIX`); DEC-037 selbst enthält den Nachtrag (DEC-164). | Code |
| A6 | `MirrorEngine`-Kommentar (Z. 52): „auf einer Seite gelöscht → optional übernehmen …, sonst wiederherstellen“ | Zutreffend für `BOTH`, `UPLOAD` und `DOWNLOAD` nur teilweise; bei der Richtung, die nicht zurückschreiben darf, wird nur der Sync-Stand verworfen (`DROP`), nicht wiederhergestellt (Abschnitt 4.5). | Code |

---

## 2. Überblick

### 2.1 Zweck

Die Engine hält Dateien zwischen einem Android-Handy und einem Windows-SMB-Share (PC/NAS) abgeglichen. Es gibt **zwei
voneinander unabhängige Engines**, die dieselbe Schnittstelle `SyncRunner` implementieren (`sync/SyncRunner.kt`):

| Engine | Profiltyp | Prinzip | Klasse |
|---|---|---|---|
| **Foto-Engine** | `PHOTOS` („Bildordner“) | Einweg Handy → PC, sortiert nach der gewählten Ordnerstruktur (V1 `Jahr\Monat[ - Land]`, V2 `Jahr\[Land\]Monat`, V3 `Jahr\Monat\[Land]`, DEC-209); Wiederholung erkannt über die Tabelle `synced_files`; **kein** 3-Wege-Abgleich | `sync/SyncEngine.kt` |
| **Ordner-Engine** | `MIRROR` („Ordner“) | 1:1-Spiegelung eines SAF-Ordners mit einem PC-Ordner, 3-Wege-Abgleich über `mirror_state` | `mirror/MirrorEngine.kt` |

Der **3-Wege-Abgleich existiert nur in der Ordner-Engine**. Die Foto-Engine erkennt weder Löschungen noch Änderungen auf dem
PC und kennt keine Konflikte (Abschnitt 3.2).

### 2.2 Komponenten und Verantwortlichkeiten

| Komponente | Datei | Aufgabe |
|---|---|---|
| `SyncScheduler` | `sync/SyncScheduler.kt` | Plant WorkManager-Aufträge (Auto, Manuell, Nachhol, Wiederholung, Fortsetzen, Sicherheitsnetz, PC-Abfrage, Pause) |
| `TriggerWorker` | `sync/TriggerWorker.kt` | Leichter Auslöser: ruft nur `enqueueAuto` |
| `WifiNetworkReceiver`, `BootReceiver` | `sync/Receivers.kt` | WLAN-Ereignis → `enqueueAuto`; Neustart/Update → `setupAll` |
| `SyncWorker` | `sync/SyncWorker.kt` | Eigentlicher Lauf-Koordinator: wählt Profile, prüft WLAN und PC-Erreichbarkeit, startet je Profil die passende Engine, Benachrichtigungen, Wiederholungen |
| `SyncEngine` | `sync/SyncEngine.kt` | Foto-Lauf eines Profils |
| `MirrorEngine` | `mirror/MirrorEngine.kt` | Ordner-Lauf eines Profils (Planung + Ausführung) |
| `GuardPolicy`, `GuardStore`, `MirrorGuard`, `FolderCheck` | `mirror/MirrorGuard.kt` | Schutzbremse (reine Regeln, Speicher in SharedPreferences, Benutzerantworten, Stichprobe bei Ordnerwechsel) |
| `SmbSession` | `smb/SmbSession.kt` | Alle SMB-Operationen (Auflisten, Hoch-/Herunterladen, Verschieben, Hashes) |
| `LocalTree` | `mirror/LocalTree.kt` | Alle Operationen im Handy-Ordner über das Storage Access Framework |
| `MediaScanner` | `media/MediaScanner.kt` | Fotos/Videos aus dem MediaStore (nur Foto-Engine) |
| `TargetResolver` | `sync/TargetResolver.kt` | Zielordner je Ordnerstruktur (V1–V3, DEC-209) der Foto-Engine |
| `MonthFolderSearch` | `sync/MonthFolderSearch.kt` | Ordner des Monats für die Duplikatsuche, Pfad zerlegen (`locate`) |
| `PartialHash`, `TransferPlan`, `FileFilter`, `FolderNames`, `TrashIndex`, `TrashPolicy`, `TrashPurge` | `sync/`, `mirror/` | Reine Regelobjekte (teilweise getestet, Abschnitt 15) |
| `RestoreManager`, `TrashCleaner`, `FolderFreer`, `SpaceFreer`, `DeletionManager` | `mirror/`, `sync/` | Eingriffe ausserhalb des Syncs (Wiederherstellen, Leeren, Speicher freigeben, Löschen nach Sync) |
| `MirrorLock` | `mirror/MirrorLock.kt` | Mutex zwischen Ordner-Lauf und Handeingriffen |
| `MirrorPlanner` | `mirror/MirrorPlanner.kt` | Reine Entscheidungstabelle des 3-Wege-Abgleichs (`PlanKind`, `decide` mit `overruledDeletion`) |
| `RenameMatcher`, `NameRules`, `TransferIntegrity`, `VolumeCheck`, `TempCleanup` | `mirror/` | Umbenennen-Paare, Windows-Namen und Kollisionen, Übertragungsintegrität, Laufwerkskennung, Aufräumen nach vollständigem Lauf (0.21.2) |
| `KnownNets`/`KnownNetStore`, `ProblemStore`/`ProblemGrouping`, `SyncDecisions`, `ForegroundCheck` | `sync/` | Bekannte Netze, Meldungen je Ursache, reine Worker-Entscheidungen, Prüfung des Vordergrunds |
| `SessionGuard`, `EncryptionAuto` | `smb/` | Antwortprüfung je Verbindung (DEC-292), automatische Verschlüsselungsstufe |
| `AppDatabase`, `SyncDao`, `Entities.kt` | `data/` | Room-Persistenz (Details → `DATA-MODEL.md`) |

```mermaid
flowchart TD
    subgraph Ausloeser["Auslöser"]
        W["WLAN-Ereignis\nWifiNetworkReceiver"]
        C["Neue Medien\nContent-Trigger"]
        S["Sicherheitsnetz 6 h / PC-Abfrage / Nachhol / Wiederholung"]
        M["Manuell (App)"]
        U["Entscheidung des Benutzers\nKonflikt, Schutzbremse, Wiederherstellung"]
    end
    W --> T["TriggerWorker / SyncScheduler.enqueueAuto"]
    C --> T
    S --> T
    M --> SM["SyncScheduler.enqueueManual"]
    U --> SM
    T --> SW["SyncWorker.doWork"]
    SM --> SW
    SW -->|"Profiltyp PHOTOS"| SE["SyncEngine"]
    SW -->|"Profiltyp MIRROR"| ME["MirrorEngine"]
    SE --> SMB["SmbSession"]
    ME --> SMB
    ME --> LT["LocalTree (SAF)"]
    SE --> MS["MediaScanner (MediaStore)"]
    SE --> DB[("Room")]
    ME --> DB
    ME --> SP[("SharedPreferences\nguard / purge / restore /\ndownload_identity / mirror_hints /\nknown_nets / problems")]
    SW --> N["Notifications"]
    SW --> SS["SyncScheduler\nFolgeaufträge"]
```

### 2.3 Einstiegspunkte und Auslöser

Alle automatischen Läufe laufen über **einen** Worker-Typ (`SyncWorker`); `TriggerWorker` reiht nur ein.

| Auslöser | Einstieg | Verhalten |
|---|---|---|
| WLAN verbunden | `WifiNetworkReceiver.onReceive` → `enqueueAuto` | Wartet bis 6 s auf aktives WLAN und löst bei jedem WLAN aus (kein SSID-Abgleich seit 0.19.0, DEC-287); Drosselung 60 s, ausser `resumeOnWifi` gesetzt **[IMPL]** |
| Neue Fotos/Videos | `armContentTrigger` (Content-URI-Trigger) → `TriggerWorker` | Wartet Mindestalter ab (`minFileAgeMinutes`, Standard 5); wird nach einem Lauf nur dann neu scharf gestellt, wenn keiner wartet (`KEEP`, seit 0.16.9; ein wartender Trigger behält seine Frist, neue Medien verlängern sie selbst; Einstellungsänderungen stellen ihn mit `REPLACE` neu); mit `syncOffWifi` auch ausserhalb des WLAN |
| Sicherheitsnetz | `scheduleSafetyNet` | 6 h nach dem letzten Lauf, wird bei jedem Lauf nach hinten geschoben; mit `syncOffWifi` auch ausserhalb des WLAN |
| PC-Abfrage (Ordner-Profile) | `scheduleRemotePoll`, `updateRemotePoll` | Periodisch, mindestens 15 min (WorkManager-Minimum); **seit 0.17.0 ein globales Intervall** (`folderCheckMinutes`, Einstellungen → Übertragung, 15 bis 1440, Standard 60; DEC-272), nur solange ein aktives Ordner-Profil existiert; Startwert beim Update/bei älterer Sicherung = kürzestes bisheriges Profilintervall (`FolderCheck`) |
| Nachhol-Sync | `enqueueFollowUp` (Frist: `FollowUpPlan`) | Für zu junge Fotos. **Seit 0.17.0 (DEC-272)** ein Auftrag `sync-followup` (`REPLACE`) für alle Profile auf dem Reifezeitpunkt der **neusten** jungen Datei (`newestYoungFileAt`, vorher der ältesten); er trägt die IDs der Fotoprofile mit wartenden Dateien (Auftragsdaten und Tags, beim Ersetzen vereinigt) und bearbeitet nur diese. Vorab lokale Prüfung ohne Netzwerk (`PendingCheck.youngFiles`): keine übertragungsbereiten Fotos → kein Lauf, kein Verlaufseintrag, Frist neu nach der neusten jungen Datei (`replanFollowUp`); während des Laufs entstandene Fotos: jetzt + Mindestalter. Frist nicht gespeichert, in jedem Lauf aus dem MediaStore. Frühestens nach 30 s |
| PC nicht erreichbar | `enqueueShareRetry` | Nach 30 min (bei Abbruch mitten im Lauf nach 2 min; ausserhalb des WLAN, nur mobile Daten/VPN, nach 2 h; seit 0.11.7) |
| WLAN-Unterbruch | `enqueueResume` + Receiver | Fortsetzen sobald WLAN da; der Fortsetzen-Auftrag ist expedited (0.20.4); der Wächter `sync-run-guard` (10 min, `armRunGuard`/`disarmRunGuard`, 0.20.9) setzt nach einem Prozess-Kill fort; gibt nach 24 h auf |
| «Erneut versuchen» einer Meldungsgruppe | `SyncScheduler.enqueueManualFor` | Nur die Profile der Gruppe (DEC-296) |
| Nachlauf | `sync-deferred`, `sync-deferred-manual` (`enqueueDeferred`) | Holt eine während eines Laufs verworfene Anfrage genau einmal nach (11.2, DEC-221) |
| Folgelauf nach übersprungenen Dateien | `sync-skip-followup` (`enqueueSkipFollowUp`/`planSkipFollowUp`) | Folgelauf-Bremse 6 h (`folderFollowUpIdleUntil`, 0.17.5); 6.7 |
| Manuell | `enqueueManual` | Hebt eine Pause auf; keine WLAN-Bedingung (nur `CONNECTED`) |
| Benutzerentscheidung | `ConflictScreen.resolve` → `enqueueAuto`; `MirrorGuard.resolve`, `RestoreManager.request` → `enqueueManual` | Entscheidung wird erst im nächsten Lauf angewendet |
| Ende einer Pause | `pause()` → Auftrag `pause-end` | Löst `enqueueAuto` aus |
| Simulation (Trockenlauf) | `ui/PreviewScreen.kt` erzeugt die Engine **direkt** mit `dryRun = true` | Läuft **nicht** über `SyncWorker` und nimmt weder `SyncGate` noch `MirrorLock` |

### 2.4 Unterschiede der Profile (Kurzfassung)

Vollständige Vergleichstabelle in Abschnitt 9. Es gibt effektiv vier Verhaltensvarianten:
`PHOTOS` (immer Handy → PC), `MIRROR` mit Richtung `UPLOAD`, `DOWNLOAD` oder `BOTH`. Zusätzlich beeinflussen
`propagateDeletes`, `conflictMode`, `keepVersions`, `trashRetentionDays`, `massDeletePercent` und die Filter das Ordner-Verhalten;
`deleteMode` und `verifyLevel` das Foto-Verhalten.

---

## 3. Synchronisationsablauf

### 3.1 Koordination durch `SyncWorker` (beide Profiltypen)

`SyncWorker.doWork` → `work()`. Reihenfolge:

1. **Sperre:** `SyncGate` (seit 0.15.0, reine Klasse; ersetzt den früheren `SyncWorker.mutex`, Sperre und Nachlauf-Merker unter einer gemeinsamen `synchronized`-Sperre). Ist bereits ein Lauf aktiv, endet der Worker sofort mit `Result.success()` (Ausgabedaten `deferred = true`), die Anfrage wird aber als **Nachlauf vorgemerkt** und nach dem laufenden Sync genau einmal nachgeholt (Abschnitt 11.2, DEC-221). **Ausnahme (seit 0.16.0, DEC-233):** Aufträge «Fortsetzen» (`KEY_RESUME`), «PC-Wiederholung» (`KEY_RETRY`) und der Folgelauf nach übersprungenen Dateien (6.7) nehmen die Sperre über `SyncGate.tryAcquire()` ohne Merker; ist sie belegt, endet der Worker mit `Result.retry()` (WorkManager behält Auftrag und Eingabedaten, linearer Backoff 30 s), statt in den Nachlauf-Merker umgewandelt zu werden. Daten und die 24-h-Grenze bleiben so erhalten. AUTO/MANUAL-Aufträge sind unverändert.
2. `dao.closeDanglingRuns()`: Läufe mit Status `RUNNING` (App wurde währenddessen beendet) werden auf `INTERRUPTED` gesetzt **[IMPL]**.
3. **Pause:** Nicht-manuell und `settings.isPaused()` → Lauf entfällt (Grund wird notiert).
4. **Profilauswahl:** aktiv (`enabled`), konfiguriert (`isConfigured`), bei automatischen Läufen nicht in `awaitingFirstStart` (neue Profile warten auf ersten manuellen Start, DEC-103), **nicht durch die Schutzbremse blockiert** (`GuardStore.blockedIds`), nicht gerade zum Löschen vorgemerkt (`PendingProfileDelete`).
5. **Netzart (seit 0.19.0, DEC-287):** Automatisch nur auf einem erlaubten Netz: WLAN immer; mobile Daten/VPN nur mit Schalter `syncOffWifi` (seit 0.11.5, DEC-126) und ohne Roaming, sonst Hinweis `skip_roaming` (`NetworkRules.onAllowedNetwork`, `skippedForRoaming`). Es gibt keinen SSID-Abgleich mehr. Manuell: alle. Ein Fortsetzen-Lauf wartet bis 10 s auf das Netz (0.20.6). Der Vordergrund wird bei nicht manuellen Läufen **vor** den Erreichbarkeitsversuchen angefordert (0.20.5).
6. **PC-Erreichbarkeit** (`SmbSession.isReachable`, TCP Port 445, 3 s): automatisch im WLAN bis 5 Versuche (0, 5, 10, 15, 30 s), manuell 2 (0, 3 s), ausserhalb des WLAN (nur mobile Daten/VPN, seit 0.11.7) 2 (0, 5 s) (`NetworkRules.reachabilityWaits`). **Ausnahme:** Foto-Profile ohne übertragungsbereite Dateien (`PendingCheck.readyFiles == 0`) überspringen den Test. Die Zahl der Versuche steuern die bekannten Netze (`reachabilityWaits(manual, offWifi, knownNet, fullAttemptsDue)`): ein unbekanntes WLAN bekommt einen Versuch, ausser einmal je 24 h und Profil (`fullAttemptsDue`). Danach folgt für **alle** Profile mit Host die Vorab-Prüfung der PC-Kennung (Abschnitt 6.0). Die Ergebnisse gehen in den `ProblemStore` (Eintrag bei nicht erreichbar/abgewiesen, Löschen bei bestandener Vorprüfung; DEC-296). **Seit 0.24.6 (DEC-306):** Hat ein PC nach einer abgelehnten Anmeldung (falsches oder fehlendes Passwort, gesperrtes Konto) für dieses Konto eine laufende Pause (`LoginPause`, 24 Stunden), senden automatische Wege keine Zugangsdaten; die Profile zeigen «Anmeldung pausiert» (`skip_login_paused`). Vom Benutzer ausgelöste Wege (manueller Start, «Erneut versuchen», «Verbindung testen», neu gespeicherte Zugangsdaten) versuchen es sofort; eine gelungene Anmeldung hebt die Pause auf (Abschnitt 10.2).
7. **Vordergrunddienst:** `setForeground(...)`; scheitert das (Android 12+), normale Benachrichtigung; danach prüft `ForegroundCheck.granted`, ob der Lauf wirklich im Vordergrund läuft (sonst Verlaufszeile und `BatteryTip.noteRanWithoutForeground`, DEC-297); bei automatischen Läufen wird der Wächter `armRunGuard` gesetzt. `TransferLocks.acquire` hält WLAN- und CPU-Sperre (max. 4 h).
8. **Schleife über alle lauffähigen Profile, nacheinander** (nicht parallel): Engine erzeugen (`MIRROR` → `MirrorEngine`, sonst `SyncEngine`), `engine.run()`, danach Flags auswerten:
   `engine.blocked` → Benachrichtigung „Entscheidung nötig“; `wifiLost && !manual` → `markInterrupted()`; `connectionFailed` → Profil zählt als „nicht erreichbar“ und der Lauf als mitten unterbrochen; `encryptionUnavailable` (seit 0.16.0, DEC-237; Verschlüsselung «Erforderlich», Server bietet sie nicht an) → Verlauf `FAILED`, die Fehlermeldung kommt bei automatischen Läufen je Profil nur einmal (Merker `encNotified`, zurückgesetzt nach einem erfolgreichen Lauf des Profils, auch für WLAN-Profile), bei manuellem Start immer; `FAILED` → harter Fehler. **Seit 0.23.5:** meldet die Engine fehlende oder nur teilweise erteilte Medienberechtigung (`MEDIA_ACCESS`, Abschnitt 3.2 Schritt 0), gilt das als Fehler mit Problemmeldung; `shouldNotify`/`silentFailure` sorgen dafür, dass die Benachrichtigung nur einmal erscheint.
9. **Abschluss:** Sperren freigeben, Zusammenfassungs-Benachrichtigungen (Fehler, Übertragen, Entscheidungen, Konflikte, Speichermangel, Löschfreigaben), Nachhol-Sync für während des Laufs entstandene Medien (`MediaScanner.hasAddedSince`), `handleUnreachable` (Wiederholung bzw. `markInterrupted`; Wartezeit nach `NetworkRules.retryMinutes`: 30 min, mitten im Lauf 2 min, ausserhalb des WLAN immer 2 h; die Wartezeit endet durch neue WLAN-Verbindung, manuellen Start oder erfolgreichen Lauf, neue Auslöser (Fotos, Sicherheitsnetz, Ordner-Prüfung) ignorieren sie, DEC-126).
10. `finally` in `doWork`: Fortschritt entfernen; wenn von Android gestoppt (nicht vom Benutzer) und nicht manuell → `markInterrupted()`; früher Unterbruch-Merker beim Abbruch der Coroutine (`markInterruptedEarly`, `InterruptMarker`, höchstens einmal je Lauf, 0.20.3); `disarmRunGuard`; Pausiert-Anzeige «Wird fortgesetzt» bei Zeitlimit mit Netz (`pausedWaitsForWifi`); Sperre (`SyncGate`) in jedem Fall freigeben (verschachteltes `finally`, auch wenn `markInterrupted`/`cancelProgress` eine Ausnahme werfen); danach genau einen vorgemerkten Nachlauf einreihen (Abschnitt 11.2); `armContentTrigger` (mit `KEEP`: ein bereits wartender Trigger behält seine Frist, seit 0.16.9); Sicherheitsnetz neu starten.

`doWork` gibt in allen regulären Pfaden `Result.success()` zurück (Engine-Ausnahmen werden in den Engines abgefangen); kein `Result.failure()` im Code; `Result.retry()` liefern nur die Sonderaufträge aus Schritt 1 **[IMPL]**. Wiederholungen werden ausschliesslich über eigene Folgeaufträge erzeugt (Abschnitt 12).

```mermaid
flowchart TD
    A["doWork"] --> B{"SyncGate frei?"}
    B -->|"nein"| Z["Nachlauf vorgemerkt bzw. retry"]
    B -->|"ja"| C["closeDanglingRuns"]
    C --> D{"Pause aktiv und nicht manuell?"}
    D -->|"ja"| Z2["Abbruch, Grund notieren"]
    D -->|"nein"| E["Profile filtern:\naktiv, konfiguriert, nicht wartend auf Erststart,\nnicht blockiert, nicht in Löschung"]
    E --> F{"erlaubtes Netz?\nmanuell: immer"}
    F -->|"nein"| Z3["Ende, ggf. Fortsetzen-Auftrag in 15 min"]
    F -->|"ja"| G["PC erreichbar? TCP 445 mit Wiederholungen"]
    G -->|"nein"| H["handleUnreachable:\nRetry 30 min oder markInterrupted"]
    G -->|"ja"| I["Vordergrunddienst + WLAN/CPU-Sperre"]
    I --> J{"Pro Profil nacheinander"}
    J -->|"PHOTOS"| K["SyncEngine.run"]
    J -->|"MIRROR"| L["MirrorEngine.run unter MirrorLock"]
    K --> M["Flags auswerten"]
    L --> M
    M --> J
    J -->|"fertig"| N["Benachrichtigungen,\nNachhol-Sync, Sicherheitsnetz, Content-Trigger"]
```

### 3.2 Foto-Lauf (`SyncEngine.run`)

Kein Vergleich mit dem Zustand des PCs; der Lauf entscheidet allein aus dem Handy-Bestand und der Tabelle `synced_files`.

| # | Schritt | Details / Code |
|---|---|---|
| 1 | Lauf anlegen | `dao.insertRun(SyncRun(...))`; Status `RUNNING`; Logs älter 30 Tage und Läufe älter 90 Tage werden gelöscht (nicht bei `dryRun`). Seit 0.12.0 trägt der Lauf den Auslöser zusätzlich als Kennung (`triggerCode`, aus den Auftragsdaten `KEY_TRIGGER_CODE`, Rückfall auf den Text) und beim Abschluss den Kurztext als `messageCode`; `log()` schreibt Text und `code` aus derselben `Msg` (siehe `DATA-MODEL.md` 3.11). Anzeige und `RunGrouping.isIdle` lesen die Kennung (`RunSummary.NOT_IDLE_KEYS`), die Sync-Entscheidungen ändern sich nicht |
| 0 | **Medienzugriff prüfen (seit 0.23.5)** | `MediaAccess` (`MediaAccessLevel`: voll, teilweise, keiner) in `SyncEngine.run` **vor** dem Scan. Fehlt die Medienberechtigung (entzogen, automatisch zurückgesetzt) oder gilt nur «Nur ausgewählte Fotos» (Android 14, `READ_MEDIA_VISUAL_USER_SELECTED`), endet der Lauf mit Fehler `ProblemKind.MEDIA_ACCESS` (Aktion `OPEN_APP_SETTINGS`) statt still mit «nichts zu tun» (OK); Meldung auf der Startseite («Zugriff erlauben») und einmalige Benachrichtigung. `StaleCheck` meldet «lange nicht gesichert» auch ohne Zugriff (`stale_no_access`). |
| 2 | Lokalen Bestand ermitteln | `MediaScanner.scan(...)` über MediaStore (`RELATIVE_PATH LIKE`, `IS_PENDING = 0`, `size > 0`; ab Android 11/API 30 zusätzlich `IS_TRASHED = 0`, minSdk 29) |
| 3 | Filter | `FileFilter(includePatterns, excludePatterns)` auf `relativePath + displayName` |
| 4 | Bekanntes aussortieren | `dao.syncedLite(profileId)` → Map `sourceKey`; **bekannt** = gleiche `size` **und** gleiches `dateModified` (Sekunden) → übersprungen ohne I/O |
| 5 | Mindestalter | `age = jetzt − max(dateAdded, dateModified) < minFileAgeMinutes` → „zu jung“, frühester Nachholzeitpunkt in `nextYoungFileAt` (nicht bei `dryRun`) |
| 6 | Nichts zu tun? | `todo.isEmpty()` → `finish(OK, NOTHING)` **ohne Netzwerkverbindung** |
| 7 | SMB öffnen | `SmbSession.open(profile)`; bei `dryRun` und Fehler → Offline-Vorschau |
| 8 | Analyse + Zielordner (Produzent, sequenziell) | `mediaInfo()` (Cache `media_info`, gültig bei gleicher `size`/`dateModified`; sonst `MediaAnalyzer`), `TargetResolver.resolve` → `Folder` oder `Ask` |
| 9 | Entscheidungsbedarf | `Ask` → Datei wird **nicht** übertragen, Gruppe wird gezählt; am Lauf-Ende als `PendingDecision` gespeichert (Abschnitt 13) |
| 10 | Übertragung (parallel) | `Channel<Job>(32)`, `parallelUploads` (1–4, Standard 3) Worker mit je eigener `SmbSession` |
| 11 | Pro Datei (`transfer`) | Namensvergabe unter `nameLock`, Duplikatprüfung, Upload mit Temp-Datei, Prüfung nach `verifyLevel`, erst dann `record()`. Wechselt ein Eintrag zwischen Scan und Lesen auf pending/trashed (`IllegalStateException` „Only owner is able to interact with pending/trashed item“, in `openLocal` als `LocalItemNotReadyException` gekapselt), wird die Datei still übersprungen (kein ✗, kein Fehlerzähler, kein Ausschluss); der nächste Lauf versucht sie erneut |
| 12 | Abschluss | Offene Entscheidungen speichern, `DeletionManager.sweep`, Status bestimmen, `finish(...)` |

Statusbestimmung: Standard `OK`; `failed > 0` → `PARTIAL`; WLAN weg → `PARTIAL`; Abbruch durch Android → `INTERRUPTED`; durch Benutzer →
`CANCELLED`; Verbindungsfehler → `INTERRUPTED` (+ `connectionFailed`); sonstiger Fehler → `FAILED`.

**Zielordner (`TargetResolver`, Reihenfolge)** **[IMPL]**: (1) gespeicherte Benutzerentscheidung `folder_mappings` (nur gültig, solange der Ordner existiert oder noch nie gesehen wurde; Pfad wird beim Lesen bereinigt: kein `..`, höchstens 2 Segmente, sonst ignoriert), (2) Standardname existiert bereits (auch in anderer App-Sprache), (3) umbenannte Ordner mit gleicher Monatszahl → Benutzer fragen, (4) Standardname neu anlegen. Die Schritte laufen je nach Ordnerstruktur des Profils (`Profile.folderLayout`, DEC-209) auf anderen Ebenen unterhalb des Jahresordners:

| Vorlage | Ziel (relativ zum Jahr) | Standardname / Länderebene | Rückfrage (Schritt 3) |
|---|---|---|---|
| V1 `MONTH_SUFFIX` (Standard, bisher) | `MM` bzw. `MM - Land` | Land im Monatsnamen; Heimatland ohne Zusatz (seit 0.23.0: nicht festgelegt oder «Kein Heimatland» ⇒ jedes Land mit Ortsangabe bekommt seinen Ordner; ein nicht festgelegter Wert verhält sich wie leer, mit Verlaufswarnung je Lauf, DEC-302) | Gruppe je Jahr, Monat, Land; Ordner „MM“ und „MM - <Land>“ gelten als erzeugt (Ländernamen aller App-Sprachen) |
| V2 `COUNTRY_FOLDER` | `[Land\]MM` | Länderordner im Jahr (nur am Standardnamen erkannt, auch in anderer App-Sprache), darin `MM`; Heimatland: `MM` direkt im Jahr | Gruppe je Jahr, Monat, Land; im Länderordner gilt jeder Ordner mit Monatszahl ausser „MM“ als umbenannt; gespeichert werden bis zu 2 Segmente |
| V3 `COUNTRY_SUBFOLDER` | `MM\[Land]` | Monatsordner `MM`, darin der Länderordner (Standardname); Heimatland: Fotos direkt in `MM` | **eine** Gruppe je Jahr und Monat (nicht je Land); jeder Ordner mit Monatszahl ausser „MM“ gilt als umbenannt; gespeichert wird nur der Monatsordner, der Länderunterordner kommt automatisch dazu |

Fotos liegen immer direkt in der letzten Ebene. Bei V2/V3 gibt es keine Länderliste zur Erkennung erzeugter Namen: Länderordner werden nur am Standardnamen wiedererkannt, jeder andere Ordner mit Monatszahl löst die Rückfrage aus (DEC-019, DEC-209). Die Struktur ist bis zur ersten Synchronisierung des Profils änderbar, danach gesperrt (DEC-209, `FolderLayoutGuard` in `SyncDao.updateProfile`; `FolderLayoutGuard.changed` erkennt einen Vorlagenwechsel, weil offene Ordner-Rückfragen dann zur alten Vorlage gehören).

**Nachtrag 0.21.0 (DEC-299):** Die Zielbestimmung ist jetzt **relativ zur Basis** (nicht mehr zum Jahr). Neben V1 bis V3 gibt es `MONTH_ONLY` (`Jahr\MM`), `YEAR_ONLY` (`Jahr`), `YEAR_COUNTRY_SUFFIX` (`Jahr[ - Land]`), `YEAR_COUNTRY_SUBFOLDER` (`Jahr\[Land]`) und `FLAT` (`Basis\<RELATIVER_PFAD>\Datei`, ohne Analyse von Datum und Ort, jedes Segment bereinigt). Bei Jahres-Codes entsteht die Rückfrage-Gruppe `JJJJ/00/<Land|->` (Anzeige «2026, ganzes Jahr»), wenn der Standardname (auch einer anderen Sprache) fehlt und umbenannte Ordner existieren, die mit der Jahreszahl beginnen; bei `YEAR_COUNTRY_SUBFOLDER` zuerst die Jahresordner-Gruppe, danach die Länderunterordner (Kandidaten ohne Standard-Landesnamen; ohne Land keine Rückfrage). Beim eigenen Namen mit Monat 0 muss der erste Ordner mit der Jahreszahl beginnen (`FolderNames.yearOf`, `defaultYearName`, `isGeneratedYearName`, `isCountryName`, `monthOfGroupKey`). Duplikatsuche und «Speicher freigeben» (`RemoteFinder.existsElsewhere`) arbeiten **je Familie**: Monats-Codes unverändert; Jahres-Codes Zielordner plus alle Ordner, die mit dem Jahr beginnen, und deren direkte Unterordner (`MonthFolderSearch.yearRelated`; Name, Grösse, Teil-Hash); `FLAT` nur Zielordner bzw. exakter Pfad. Warnungen «keine Länderdaten» und «Standort in Fotos fehlt» nur bei Codes mit Land.

**Zusatzebenen Quelle und Typ (seit 0.26.0, DEC-310, `sync/ExtraFolders.kt`):** Mit `Profile.splitBySource` bzw. `Profile.splitByType` entsteht **unter** dem Ordner der Ordnerstruktur zuerst der Quell-Unterordner (`sourceOf`: längster passender Quellordner; `sourceNames`: letztes Segment, bei gleichem Namen mit Elternordner in Klammern, danach nummeriert), dann «Fotos» bzw. «Videos» (App-Sprache; ein vorhandener Ordner mit dem Namen der anderen Sprache wird weiterverwendet, `typeAliases`). Das Video eines Live-Fotos liegt beim Bild (`isVideoFolder`). Bei `FLAT` haben die Schalter keine Wirkung. Die Duplikatsuche (`TargetResolver.siblingFolders`) und `SpaceFreer` (`RemoteFinder.existsElsewhere`, `existsInYearVariants`) beziehen die Zusatzebenen ein (`stripExtras`); ohne sichere Zuordnung gilt «nicht gefunden», die Datei wird nie freigegeben. Beide Schalter aus: unverändertes Verhalten. Sperre nach der ersten Synchronisierung und Überschneidung wie bei der Struktur (`FolderLayoutGuard`, `ProfileOverlap`). Quelle: Development (SYNC-20261125-583, -584); `ExtraFolders` im Code gelesen, die Aufrufstellen nicht.

**Gleicher Ordner und Name im selben Scan (seit 0.25.16, DEC-311):** `MediaScanner.disambiguate` bildet den Schlüssel `sourceKey` mit `MediaKeys`: die Datei mit der kleinsten MediaStore-ID behält Ordner + Name, jede weitere bekommt `~<ID>` vor der Endung. Ohne Kollision ändert sich nichts. `SpaceFreer` verwendet dieselbe Unterscheidung (`MediaKeys.tagsFor`, seit 0.26.0). Wird die Datei mit der kleinsten ID gelöscht, wechselt der Schlüssel einer anderen (einmalige Neuprüfung oder Kopie möglich). Das Protokoll nennt den tatsächlichen Zielnamen.

**Duplikatsuche über Monatsordner (`MonthFolderSearch.related`, vorlagenunabhängig, auch V1)** **[IMPL]**: `TargetResolver.monthFolders(jahr, monat)` liefert alle Ordner des Monats, in denen eine Datei schon liegen könnte: (a) Ordner im Jahr mit der Monatszahl, (b) deren Unterordner (V3: Länderordner), (c) Ordner mit der Monatszahl in Unterordnern ohne Monatszahl (V2: Monatsordner im Länderordner). Ob wirklich ein Duplikat vorliegt, entscheiden Name, Grösse und Teil-Hash (Schritt 3 unten). `SpaceFreer.RemoteFinder` zerlegt den gespeicherten Pfad mit `MonthFolderSearch.locate` (Jahr = letztes vierstelliges Segment, darunter 1–2 Ordner); bei unbekannter Form wird nicht gesucht und die Datei gilt als „nicht gefunden“ (bleibt auf dem Handy; DEC-136, DEC-209).

**Duplikat- und Namenslogik in `transfer()`** **[IMPL]** (Zeilenverweis `SyncEngine.kt:533` seit 0.14.3 veraltet, Funktion `transfer` in `SyncEngine.kt`):

1. Name = `FolderNames.sanitize(displayName)` (Windows-ungültige Zeichen → `_`).
2. Unter `sh.nameLock`: Ordnerliste des Ziels (gecacht je Lauf). Existiert der Name: gleiche Grösse **und** gleicher Teil-Hash (`PartialHash.compute`, Stufe „Wenig“) → „bereits vorhanden“, kein Upload. Seit 0.15.0 (R-F1/R-I4, `PresenceCheck`): bei `deleteMode ≠ KEEP` gilt die vorhandene Zieldatei nur dann als gesichert (`verified = true`), wenn sie mit der Profilstufe, mindestens „Mittel“, auf beiden Seiten übereinstimmt, sonst `verified = false` (keine Löschfreigabe); bei `KEEP` unverändert (DEC-021). Sonst nächster Name `bild_2.jpg`, `bild_3.jpg`, … (`FolderNames.conflictName`).
3. Danach Duplikatsuche in den **anderen Ordnern desselben Monats** (gleicher Grundname, gleiche Grösse, gleicher Teil-Hash); die Ordnerliste liefert `MonthFolderSearch` (auch Länder- und Unterordner, siehe oben).
4. Name wird in `sh.reserved` eingetragen (gegen gleichzeitige Worker), Ordner wird angelegt.
5. Upload (Abschnitt 6.1), danach Grössen- und Inhaltsprüfung (Abschnitt 6.4), dann `record()`.

> **[RISIKO] R-F1 (bis 0.14.7; seit 0.15.0 für `deleteMode ≠ KEEP` behoben, siehe oben):** Bei „bereits vorhanden“ wurde `verified = true` gesetzt, **unabhängig von der gewählten Prüfstufe** des Profils – die Gleichheit stützt sich nur auf Name, Grösse und Teil-Hash (3 × 64 KB). Ist `deleteMode ≠ KEEP`, kann daraus die Freigabe zum Löschen des Handy-Originals entstehen (Abschnitt 7.5). Das Verhalten ist bewusst (DEC-021), umgeht aber die Stufen „Mittel/Viel/Alles“.

> **Seit 0.25.10:** Die Prüfstufe «Aus» gibt es nicht mehr (6.4). Fotos, die früher damit hochgeladen wurden, bleiben in der Datenbank ungeprüft.

> **Konsequenz bei bearbeiteten Fotos:** Ändern sich Grösse oder Änderungsdatum einer bereits gesicherten Datei, gilt sie als „nicht bekannt“. Ist der Inhalt auf dem PC verschieden, wird sie als `name_2.ext` zusätzlich hochgeladen; die Zeile in `synced_files` (Schlüssel `profileId + sourceKey`) wird überschrieben und zeigt danach auf die neue Datei. Die alte PC-Datei bleibt unangetastet liegen.

### 3.3 Ordner-Lauf (`MirrorEngine.runInner`)

`run()` umschliesst `runInner()` mit `MirrorLock.mutex.withLock` – ausser bei der Simulation (`MirrorEngine.kt:143`).

| # | Schritt | Details / Code |
|---|---|---|
| 1 | Lauf anlegen, alte Logs/Läufe löschen | wie Foto-Lauf |
| 2 | **Offene Schutzbremse?** | `guards.get(profileId) != null` → `block()` ohne weitere Arbeit |
| 3 | Berechtigung prüfen | `LocalTree.hasPermission` sonst `LocalFolderException` (`err_local_access_lost`; seit 0.29.12, eigene Unterklasse von `IOException`, damit Meldung und Verlauf die Textkennung statt des Klassennamens zeigen) |
| 4 | Handy-Wurzel prüfen | `tree.stat(rootDocId) != null`; fehlt sie: mit vorhandenem Sync-Stand → `Guard(LOCAL_MISSING)`, ohne Stand → Fehler (`LocalFolderException`, `eng_local_missing`) |
| 5 | SMB öffnen, PC-Basisordner prüfen | fehlt der Ordner: mit Sync-Stand → `Guard(REMOTE_MISSING)`; ohne Stand (Erstabgleich, nicht `dryRun`) → Ordner anlegen |
| 6 | Vorgemerkte Wiederherstellungen ausführen | `runRestores` (nur wenn keine Stichprobe ansteht); danach `runPendingPurges` (Abschnitt 7) |
| 7 | **Lokalen Bestand lesen** | `tree.listRecursive(skipTrash, recover = !dryRun)` – ausserdem Wiederanlauf der alten Version `.leoold`/`.s2pold` (Abschnitt 6.3), dann `FileFilter`, Schlüssel = relativer Pfad **in Kleinbuchstaben** |
| 8 | **Entfernten Bestand lesen** | `s.listRecursive(s.path(), skipTrash)` mit demselben Filter |
| 9 | Konflikte laden | `dao.conflicts(profileId)` (alle, auch entschiedene) |
| 10 | **Stichprobe nach Ordnerwechsel** | `guards.pendingCheck` nicht leer: passt `folderMatches` nicht → `Guard(CHECK_FOLDER)`; sonst Vormerkung löschen |
| 11 | „Nicht löschen“-Einmalfreigabe | `guards.takeKeepFiles` → `propagate = false` für diesen Lauf |
| 12 | Papierkorb-Frist anwenden | `purgeTrash()` (nicht `dryRun`) |
| 13 | **Planen** | Schlüssel = Vereinigung aus lokal, entfernt und `mirror_state`; je Schlüssel Konfliktprüfung oder `plan(...)` → Liste von `Action` |
| 14 | **Schutzbremse für Löschungen** | `GuardPolicy.massDelete` / `vanishedFolder` auf die Löschaktionen; einmalige Freigabe `takeAllowDelete` wird **immer** verbraucht |
| 14a | **Schutzbremse für Ersetzungen (seit 0.24.0, DEC-303)** | `GuardPolicy` `MASS_CHANGE`: Anzahl bereits synchronisierter Dateien, die UPLOAD/DOWNLOAD mit vorhandenem Sync-Stand und vorhandener Zieldatei ersetzen würden (nicht gezählt: neue Dateien, `RECORD`/`DROP`, `KEEP_BOTH`, Löschungen, entschiedene Konflikte); Schwellen wie `massDelete` (ab 100, Prozentsatz, bei höchstens 5 Dateien nur alle). `MASS_DELETE` geht zuerst; höchstens **eine** Bremse je Lauf. Einmalfreigabe `allowChange_<profilId>` (`GuardStore`, mit `commit()`), unabhängig vom Versionsschutz; bei einer Doppelbremse wird die Löschfreigabe bewusst nicht weitergereicht |
| 15 | Erledigte Konflikte entfernen | `dao.deleteConflict` – erst nach der Schutzbremse; Entscheidungen für Übertragungen werden erst in Phase B beansprucht (Abschnitt 5.4) |
| 16 | **Phase A (sequenziell)** | `executeAdmin`: Papierkorb-Moves, `RECORD`, `DROP`, `CONFLICT` anlegen. Alle 10 Aktionen `shouldContinue()` prüfen |
| 17 | **Phase B (parallel)** | `runTransfers`: kleine Dateien zuerst, 1–4 Worker mit eigener `SmbSession`, Speicherbudget für Downloads |
| 18 | Abschluss | Status: `failed > 0` oder `spaceShortage` → `PARTIAL`; `finish(...)` |

```mermaid
flowchart TD
    S["runInner"] --> G0{"Offene Schutzbremse\nin GuardStore?"}
    G0 -->|"ja"| BL["block: Status WAITING"]
    G0 -->|"nein"| P1{"Handy-Wurzel lesbar?"}
    P1 -->|"nein, Sync-Stand vorhanden"| BL
    P1 -->|"nein, kein Stand"| ERR["IOException, Status FAILED"]
    P1 -->|"ja"| P2{"PC-Basisordner vorhanden?"}
    P2 -->|"nein, Sync-Stand vorhanden"| BL
    P2 -->|"nein, kein Stand"| MK["Ordner anlegen"]
    P2 -->|"ja"| RS["Wiederherstellungen und vorgemerktes Leeren"]
    MK --> RS
    RS --> LS["Listen: Handy via SAF, PC via SMB\nFilter, Schlüssel klein geschrieben"]
    LS --> CK{"Stichprobe ausstehend\nund passt nicht?"}
    CK -->|"ja"| BL
    CK -->|"nein"| PU["Papierkorb-Frist anwenden"]
    PU --> PL["Planen: plan() je Pfad,\nKonflikte aus DB berücksichtigen"]
    PL --> MD{"Massenlöschung oder\nUnterordner verschwunden\nund keine Freigabe?"}
    MD -->|"ja, echter Lauf"| BL
    MD -->|"nein"| PA["Phase A sequenziell:\nPapierkorb, RECORD, DROP, CONFLICT"]
    PA --> PB["Phase B parallel:\nUPLOAD, DOWNLOAD, KEEP_BOTH"]
    PB --> FN["finish: OK oder PARTIAL"]
```

### 3.4 Simulation (`dryRun = true`)

Gemeinsam: Es wird weder übertragen noch gelöscht; `log()` schreibt nichts; ein `SyncRun`-Datensatz mit `dryRun = true` wird trotzdem angelegt (Abfragen für Verlauf filtern `dryRun = 0`).

| Verhalten | Foto-Engine | Ordner-Engine |
|---|---|---|
| PC nicht erreichbar | Offline-Vorschau | Offline-Vorschau (`remote` leer; `sameContent` liefert `false`) |
| Nur die ersten N Einträge | `previewLimit` (EXIF/GPS lesen kostet Zeit) | `previewLimit` |
| Schutzbremse | – | Warnung im Ergebnistext, **kein** Blockieren (`massWarn`) |
| Papierkorb leeren, Wiederherstellen, Recovery der alten Version, Konflikte speichern | – | werden **nicht** ausgeführt |
| Sperre | – | `MirrorLock` wird nicht genommen |

### 3.5 Laufstatus (`RunStatus`, `data/Entities.kt`)

```mermaid
stateDiagram-v2
    [*] --> RUNNING: insertRun
    RUNNING --> OK: alles erledigt
    RUNNING --> PARTIAL: Dateifehler, WLAN weg, Speichermangel
    RUNNING --> FAILED: nicht-Netzwerk-Ausnahme
    RUNNING --> INTERRUPTED: Netzwerkfehler, Android-Stopp, closeDanglingRuns
    RUNNING --> CANCELLED: Abbruch durch Benutzer
    RUNNING --> WAITING: Schutzbremse hat angehalten
    OK --> [*]
    PARTIAL --> [*]
    FAILED --> [*]
    INTERRUPTED --> [*]
    CANCELLED --> [*]
    WAITING --> [*]
```

`WAITING` entsteht nur in der Ordner-Engine. `INTERRUPTED` wegen toter App entsteht ausschliesslich über `closeDanglingRuns`
im **nächsten** `SyncWorker`-Lauf.

---

## 4. 3-Wege-Abgleich (Ordner-Profile)

### 4.1 Die drei Vergleichsstände

| Stand | Bedeutung | Herkunft im Code |
|---|---|---|
| **L** (lokal) | aktueller Zustand der Datei im Handy-Ordner | `LocalTree.listRecursive` → `LocalEntry(size, modified)`; Map `local` |
| **R** (remote) | aktueller Zustand der Datei auf dem PC | `SmbSession.listRecursive` → `RemoteEntry(size, modified)`; Map `remote` |
| **S** (Stand) | Zustand beider Seiten beim **letzten erfolgreichen** Abgleich dieser Datei | Tabelle `mirror_state`: `localSize/localModified/remoteSize/remoteModified`; Map `states` |

**Wichtig – abweichend vom Lehrbuch:** S speichert **zwei getrennte Zustände** (einen je Seite), nicht einen einzigen gemeinsamen Ausgangsinhalt. Eine Seite wird immer **nur mit ihrem eigenen früheren Zustand** verglichen (`L` gegen `S.local*`, `R` gegen `S.remote*`). Zeitstempel und Grössen der beiden Seiten werden **nicht gegeneinander** verglichen – ausser (a) bei `ConflictMode.NEWER` (Abschnitt 5.3) und (b) bei der Grössengleichheit vor dem Inhaltsvergleich. Das macht den Vergleich robust gegen die Tatsache, dass das Handy per SAF kein Änderungsdatum setzen kann (DEC-035/137).

Es gibt **keinen** gespeicherten gemeinsamen Inhalts-Hash. „Gleicher Inhalt“ wird bei Bedarf frisch berechnet (Abschnitt 8.3).

### 4.2 Wie S fortgeschrieben wird (und wann nicht)

`record(key, l, r)` (`MirrorEngine.kt:805`) schreibt `MirrorState` (Upsert). Aufrufstellen:

| Wo | Wann |
|---|---|
| `executeAdmin(RECORD)` | Inhalt auf beiden Seiten gleich (Hash) – nur Stand merken, keine Übertragung |
| `upload()` | nach erfolgreichem Upload: Handy-Eintrag `l` aus der Liste, PC-Eintrag per `s.stat` **nach** dem Umbenennen |
| `download()` | nach erfolgreichem Download: Handy-Eintrag per `tree.find` (Ordnerliste), PC-Eintrag `r` aus der Liste |

S wird **gelöscht** (`deleteMirrorState`) bei: `DROP`, `TRASH_LOCAL`, `TRASH_REMOTE`, **vor** jeder Übertragung mit Papierkorb der Gegenseite
(`trashOther`), vor `KEEP_BOTH`, zu Beginn einer Wiederherstellung, durch `FolderFreer` (Speicher freigeben) und durch „Als neu abgleichen“
(`clearMirrorState`).

S wird **nie** fortgeschrieben, wenn eine Übertragung übersprungen (`skipChanged`), fehlgeschlagen oder wegen Speichermangel ausgelassen wurde **[IMPL]**.
Ein offener Konflikt lässt S unverändert.

### 4.3 Änderungserkennung

```text
changedL = (S fehlt) ODER L.size != S.localSize ODER L.modified != S.localModified
changedR = (S fehlt) ODER R.size != S.remoteSize ODER R.modified != S.remoteModified
```

Vergleich ist **exakte Gleichheit** (`MirrorEngine.kt:356`). Es gibt keine Toleranz für Zeitstempel-Granularität (Abschnitt 8.4).
Gelöscht ist eine Datei, wenn sie in der eigenen Seitenliste fehlt, aber S existiert.
Neu ist eine Datei, die auf einer Seite vorkommt, während S fehlt.

### 4.4 Entscheidungsbaum von `plan()` (`MirrorEngine.plan`)

> **Stand 0.21.1:** Quelle der Entscheidung ist `MirrorPlanner.decide` (`mirror/MirrorPlanner.kt`, seit SYNC-20261111-163); `MirrorEngine.plan` delegiert nur (`typealias Kind = PlanKind`). Die Zweige «auf einer Seite gelöscht» kennen `overruledDeletion`: nur bei `BOTH` mit `propagate` führt eine geänderte Gegenseite zur Übertragung statt zu `TRASH_*` (0.17.4, DEC-274). Umbenennen und Verschieben (`RenameMatcher`, nur mit `propagate`) läuft als Vorstufe vor dem Plan (7.4).

```mermaid
flowchart TD
    A["plan: l, r, st"] --> B{"l und r fehlen?"}
    B -->|"ja, st vorhanden"| DROP1["DROP: Stand löschen"]
    B -->|"ja, st fehlt"| NONE0["nichts"]
    B -->|"nein"| C{"nur l vorhanden?"}
    C -->|"ja"| D{"st fehlt?"}
    D -->|"ja"| D1{"dir.up?"}
    D1 -->|"ja"| UP1["UPLOAD"]
    D1 -->|"nein"| NONE1["nichts"]
    D -->|"nein: PC hat gelöscht"| E{"Richtung?"}
    E -->|"UPLOAD"| UP2["UPLOAD: auf PC wiederherstellen"]
    E -->|"anders"| E2{"propagate?"}
    E2 -->|"ja"| TL["TRASH_LOCAL"]
    E2 -->|"nein"| E3{"BOTH?"}
    E3 -->|"ja"| UP3["UPLOAD: wiederherstellen"]
    E3 -->|"nein, DOWNLOAD"| DROP2["DROP: Handy-Kopie bleibt"]
    C -->|"nein"| F{"nur r vorhanden?"}
    F -->|"ja"| G{"st fehlt?"}
    G -->|"ja"| G1{"dir.down?"}
    G1 -->|"ja"| DN1["DOWNLOAD"]
    G1 -->|"nein"| NONE2["nichts"]
    G -->|"nein: Handy hat gelöscht"| H{"Richtung?"}
    H -->|"DOWNLOAD"| DN2["DOWNLOAD: aufs Handy wiederherstellen"]
    H -->|"anders"| H2{"propagate?"}
    H2 -->|"ja"| TR["TRASH_REMOTE"]
    H2 -->|"nein"| H3{"BOTH?"}
    H3 -->|"ja"| DN3["DOWNLOAD: wiederherstellen"]
    H3 -->|"nein, UPLOAD"| DROP3["DROP: PC-Kopie bleibt"]
    F -->|"nein: beide vorhanden"| I{"changedL und changedR\nbeide false?"}
    I -->|"ja"| NONE3["nichts"]
    I -->|"nein"| J{"st fehlt ODER\nbeide geändert?"}
    J -->|"ja"| K{"sameContent?\nGrösse gleich + gründlicher Hash"}
    K -->|"gleich"| REC["RECORD: nur Stand merken"]
    K -->|"verschieden"| L{"Richtung?"}
    L -->|"UPLOAD"| UPT["UPLOAD + PC-Version in Papierkorb"]
    L -->|"DOWNLOAD"| DNT["DOWNLOAD + Handy-Version in Papierkorb"]
    L -->|"BOTH"| M{"conflictMode"}
    M -->|"NEWER"| N{"l.modified >= r.modified?"}
    N -->|"ja"| UPT
    N -->|"nein"| DNT
    M -->|"ASK"| CF["CONFLICT: Eintrag in mirror_conflicts"]
    J -->|"nein: nur eine Seite"| O{"wouldTransfer und Grösse gleich\nund sameContent?"}
    O -->|"ja"| REC
    O -->|"nein"| P{"welche Seite geändert?"}
    P -->|"links"| Q{"dir.up?"}
    Q -->|"ja"| UPK["UPLOAD, Papierkorb nur bei keepVersions"]
    Q -->|"nein"| NONE4["nichts"]
    P -->|"rechts"| R2{"dir.down?"}
    R2 -->|"ja"| DNK["DOWNLOAD, Papierkorb nur bei keepVersions"]
    R2 -->|"nein"| NONE5["nichts"]
```

`dir.up` = Richtung ≠ `DOWNLOAD`; `dir.down` = Richtung ≠ `UPLOAD` (`SyncDirection`, `Entities.kt`).

### 4.5 Entscheidungstabellen

**Tabelle A – beide Seiten vorhanden** (S = Stand vorhanden/fehlt; „geändert“ siehe 4.3)

| S | L geändert | R geändert | Ergebnis |
|---|---|---|---|
| vorhanden | nein | nein | keine Aktion |
| vorhanden | ja | nein | Ist `dir.up`, Grösse gleich und Inhalt gleich → `RECORD`. Sonst `dir.up` → `UPLOAD` (PC-Version in Papierkorb **nur mit `keepVersions`**); sonst keine Aktion |
| vorhanden | nein | ja | Spiegelbildlich mit `dir.down` → `RECORD` / `DOWNLOAD` (Handy-Version in Papierkorb nur mit `keepVersions`) / keine Aktion |
| vorhanden | ja | ja | Inhalt gleich → `RECORD`. Sonst nach Richtung (Tabelle C) |
| fehlt | (ja) | (ja) | Erstabgleich dieser Datei: wie „beide geändert“ |

**Tabelle B – eine Seite fehlt**

| L | R | S | UPLOAD | DOWNLOAD | BOTH |
|---|---|---|---|---|---|
| ja | nein | fehlt (neu auf Handy) | `UPLOAD` | keine Aktion | `UPLOAD` |
| nein | ja | fehlt (neu auf PC) | keine Aktion | `DOWNLOAD` | `DOWNLOAD` |
| ja | nein | vorhanden (**PC hat gelöscht**) | `UPLOAD` (wiederherstellen, auch mit `propagate`) | `propagate` → `TRASH_LOCAL`, sonst `DROP` | `propagate` → `TRASH_LOCAL`, sonst `UPLOAD` |
| nein | ja | vorhanden (**Handy hat gelöscht**) | `propagate` → `TRASH_REMOTE`, sonst `DROP` | `DOWNLOAD` (wiederherstellen) | `propagate` → `TRASH_REMOTE`, sonst `DOWNLOAD` |
| nein | nein | vorhanden | `DROP` | `DROP` | `DROP` |

`propagate` = `Profile.propagateDeletes` (Standard **aus**), kann pro Lauf durch „Nicht löschen“ (`takeKeepFiles`) auf `false` gesetzt werden.

**Tabelle C – Inhalt verschieden, beide Seiten betroffen (Erstabgleich oder beide geändert)**

| Richtung | `conflictMode` | Ergebnis |
|---|---|---|
| UPLOAD | egal | Handy gewinnt: `UPLOAD`, PC-Version **immer** in den PC-Papierkorb (`trashOther = true`, unabhängig von `keepVersions`) |
| DOWNLOAD | egal | PC gewinnt: `DOWNLOAD`, Handy-Version **immer** in den Handy-Papierkorb |
| BOTH | `NEWER` | `l.modified >= r.modified` → `UPLOAD`, sonst `DOWNLOAD`; die unterlegene Version immer in den Papierkorb. Bei Gleichstand gewinnt das **Handy** |
| BOTH | `ASK` | `CONFLICT` – Eintrag in `mirror_conflicts`, Datei wartet (Abschnitt 5) |

### 4.6 Theorie gegen Implementierung

| Aspekt | Theoretischer 3-Wege-Merge | Tatsächlich implementiert |
|---|---|---|
| Basisstand | ein gemeinsamer Ausgangsinhalt | zwei seitenspezifische Metadaten-Stände (Grösse + Änderungszeit), kein Inhalt |
| Konflikt | beide ≠ Basis und L ≠ R | beide ≠ S **und** Inhalt (Hash) verschieden; Gleichheit wird nur bei gleicher Grösse geprüft |
| Löschen gegen Ändern | Konflikt | **kein Konflikt** – die Löschung gewinnt, die geänderte Version landet im Papierkorb (7.3, **R-D1**) |
| Umbenennen/Verschieben | wird oft erkannt | **nicht erkannt** – Löschung + Neuanlage (7.4, **R-D2**) |
| Textmerge | optional | nicht vorhanden – nur ganze Dateien |
| Ordner | Teil des Baums | nur Dateien; leere Ordner und Ordnerlöschungen werden nicht synchronisiert |
| Gleichheit trotz Änderung | – | `RECORD`: Zeitstempel-Verschiebung ohne Inhaltsänderung erzeugt keine Übertragung |
| Einweg-Richtungen | – | die „andere“ Seite wird bei einseitiger Änderung ignoriert (nur Wiederherstellen bzw. `DROP`) |

---

## 5. Konflikterkennung und Konfliktbehandlung

### 5.1 Konfliktarten

Implementiert sind folgende Konfliktfälle:

| Art | Bedingung | Ergebnis |
|---|---|---|
| **K1 – Beidseitige Änderung** (Ordner, `BOTH`, `ASK`) | `changedL && changedR` (oder Erstabgleich), Inhalt verschieden | `Action.CONFLICT`, Eintrag `mirror_conflicts` mit `resolution = NULL` |
| **K2 – Beidseitige Änderung** (`BOTH`, `NEWER`) | wie K1 | automatisch: neuere Datei gewinnt, Unterlegene in Papierkorb; seit 0.25.9 nur bei verlässlichem Zeitvergleich (5.2), sonst wie K1 |
| **K3 – Beidseitige Änderung, Einweg-Profil** | wie K1, Richtung `UPLOAD`/`DOWNLOAD` | kein Konflikt: die Quelle gewinnt, Gegenseite in Papierkorb |
| **K4 – Änderung während des Laufs** | Zieldatei hat sich zwischen Einlesen und Schreiben verändert | Datei wird übersprungen (`skipChanged`, Log-Warnung), nächster Lauf sieht beide Stände |
| **K5 – Ziel entstand während des Laufs** | Download: Handy-Datei gab es beim Einlesen nicht, ist aber inzwischen da (`ChangedDuringRunException`) | Download wird abgebrochen und als „geändert“ übersprungen |
| **K6 – Namenskollision Fotos** | gleicher Zielname, anderer Inhalt | kein Konflikt-Dialog: `name_2.ext`, `name_3.ext` … |

Es gibt **keine** Konflikterkennung für: Löschen-gegen-Ändern (Abschnitt 7.3), Umbenennen gegen Ändern, Ordnerkonflikte,
unterschiedliche Gross-/Kleinschreibung (Abschnitt 8.5).

### 5.2 Kriterien

- **Auslöser:** beide Seiten seit S verändert (4.3).
- **Inhaltsvergleich** (`MirrorEngine.sameContent`): ungleiche Grösse → sofort „verschieden“, **ohne** Hash; gleiche Grösse → Inhaltshash auf beiden Seiten: ≤ 32 MB ganze Datei; **seit 0.15.0 (E1, R-I3) darüber ebenfalls vollständiger Hash beider Seiten** (`ContentCompare`, `PartialHash.comparison`), abbrechbar und mit Fortschritt; Lesefehler oder Abbruch → „nicht gleich“. Bis 0.14.7 galten darüber 32 Stichproben à 64 KB, deren Treffer in `plan()` als `RECORD` gewertet wurde (Änderung zwischen den Stichproben blieb unentdeckt). Ohne SMB-Verbindung → `false`.
- **Zeitstempel** entscheiden nur bei `NEWER` (und im Dialog „Alle: neuere“). Sie stammen aus **verschiedenen Uhren/Anbietern** (SAF `lastModified` gegen SMB `lastWriteTime`).

> **Seit 0.25.9 (SYNC-20261122-554):** `NEWER` entscheidet nur, wenn ein Sync-Stand existiert, beide Änderungszeiten grösser 0 sind und der Abstand mindestens 2 Minuten beträgt (`MirrorPlanner.newerIsReliable`, `NEWER_TOLERANCE_MS` = 120'000 ms; im Code gelesen). Sonst entsteht ein Konflikt wie bei `ASK` (`PlanKind.CONFLICT`). Ausserhalb der Toleranz gewinnt die grössere Zeit, die unterlegene Version kommt immer in den Papierkorb. Der folgende Risiko-Text beschreibt den früheren Stand; eine Uhrenabweichung von mehr als 2 Minuten kann weiterhin die «falsche» Datei gewinnen lassen.
>
> **[RISIKO] R-K1:** `NEWER` vergleicht `l.modified >= r.modified` über zwei unabhängige Quellen. Uhrenabweichung zwischen Handy und PC oder ein SAF-Anbieter, der beim Download die Schreibzeit statt der Originalzeit liefert, kann die „falsche“ Datei gewinnen lassen. Die unterlegene Version wird immer in den Papierkorb gelegt, ist also wiederherstellbar.

### 5.3 Konfliktlösungsstrategien

| Strategie | Wo gewählt | Wirkung im nächsten Lauf (`MirrorEngine.kt:236`) |
|---|---|---|
| **Handy behalten** (`KEEP_LOCAL` = `"LOCAL"`) | `ConflictScreen` | `UPLOAD`, PC-Version in Papierkorb |
| **PC behalten** (`KEEP_REMOTE` = `"REMOTE"`) | `ConflictScreen` | `DOWNLOAD`, Handy-Version in Papierkorb |
| **Beide behalten** (`KEEP_BOTH` = `"BOTH"`) | `ConflictScreen` | Handy-Datei → `<name>_conflict-phone.<ext>` (bzw. `_conflict-phone-2` … , siehe 5.6), diese hochladen, PC-Version unter Originalnamen herunterladen |
| **Alle: neuere** | `ConflictScreen` (Knopf oben) | je Konflikt `KEEP_LOCAL`, wenn gespeichertes `localModified >= remoteModified`, sonst `KEEP_REMOTE` (Werte vom **Erkennungszeitpunkt**) |
| **Immer neuere** | Profil-Option `ConflictMode.NEWER` | automatisch ohne Rückfrage (Tabelle C) |

Vollautomatisch entschieden wird: K2, K3, K4, K5. Benutzereingriff erfordert: K1 (`ASK`).
Ein offener Konflikt (`resolution == NULL`) lässt die betroffene Datei **unberührt** (`continue`), alle anderen Dateien laufen weiter.

### 5.4 Speicherung und Weiterverarbeitung

```mermaid
stateDiagram-v2
    [*] --> Offen: Phase A legt Konflikt an, resolution leer
    Offen --> Entschieden: ConflictScreen setzt resolution LOCAL, REMOTE oder BOTH
    Entschieden --> Planung: nächster Lauf, beide Seiten noch vorhanden
    Planung --> Geloescht: deleteConflict (nach Schutzbremse, vor Ausführung)
    Offen --> Geloescht: eine Seite ist weg, normal weiterplanen
    Geloescht --> [*]
```

- Tabelle `mirror_conflicts` (Schlüssel `profileId + relPath` in Originalschreibweise); Abgleich mit Dateien über `relPath.lowercase()`.
- Eine Entscheidung stösst per `SyncScheduler.enqueueAuto` einen Lauf an; ausgeführt wird sie dort, nicht im Dialog.
- **Stand 0.23.7 (SYNC-20261120-499):** Die Konfliktzeile einer entschiedenen Aktion wird nicht mehr vor Phase A gelöscht, sondern erst unmittelbar vor der Übertragung der jeweiligen Datei beansprucht (`ConflictClaim`, `transferWorker`, Phase B) und bei Misserfolg wieder eingetragen (`restoreClaim`, `SyncDao.restoreConflictIfAbsent` mit `IGNORE`); der nächste Lauf führt die Entscheidung ohne Rückfrage aus. «Rückgängig» wirkt bis zum Start der jeweiligen Übertragung. Die folgenden Aussagen zum Löschen vor der Ausführung beschreiben den früheren Stand (bis 0.23.6).
- `dao.deleteConflict` lief bis 0.23.6 **vor** der Ausführung der Übertragung (`MirrorEngine.kt:266`).
- **Rückgängig atomar (seit 0.16.0, DEC-232):** `ConflictScreen` macht eine Entscheidung nur über `undoResolution(profileId, relPath, expected)` rückgängig (`UPDATE … SET resolution = NULL … AND resolution = :expected`); gezählt wird nur Ergebnis 1, die Zeile wird nie wiederbelebt (kein `upsertConflict` mehr). Die Engine löscht die Zeile für Aktionen aus einer Konfliktentscheidung über `deleteConflictIf(profileId, relPath, expected)` (`DELETE … AND resolution = :expected`); liefert das 0 (der Benutzer hat rückgängig gemacht), entfernt sie die Aktion aus `actions` und führt sie nicht aus. Konflikte, bei denen eine Seite fehlt, werden weiterhin unbedingt gelöscht. Der Sync startet nach einer Entscheidung weiterhin sofort.

> **R-K2 (behoben in 0.23.7, siehe oben; Text beschreibt den Stand bis 0.23.6):** Wird nach dem Löschen der Konfliktzeile und vor/während der Übertragung der Lauf unterbrochen (Netz weg, App beendet), ist die Entscheidung des Benutzers **verloren**. Beim nächsten Lauf gilt die Datei weiterhin als „beide geändert“ und wird erneut als Konflikt gemeldet. Es entsteht kein Datenverlust, aber der Benutzer muss erneut entscheiden.

> **[RISIKO] R-K3:** Der Benutzer sieht Grösse/Datum vom Erkennungszeitpunkt. Wird eine Seite danach nochmals geändert, gilt seine Wahl für die **aktuelle** Version dieser Seite. Die verworfene Seite landet in jedem Fall im Papierkorb (`trashOther = true`).

### 5.5 Auswirkungen auf Dateien

| Entscheidung | Handy-Datei | PC-Datei |
|---|---|---|
| Handy behalten / Handy neuer | bleibt | wird überschrieben; alte Version unter `@LeoSync-Bin\<Datum>\…` |
| PC behalten / PC neuer | wird ersetzt; alte Version in `@LeoSync-Bin/<Datum>/…` | bleibt |
| Beide behalten | Original wird zu `*_conflict-phone.*` bzw. `*_conflict-phone-2.*` … (neue Datei im Sync-Stand), Originalname bekommt PC-Inhalt | Konfliktkopie neu hochgeladen (nie überschreibend), Originalname bleibt |

### 5.6 Sonderfälle

- Eine der beiden Seiten fehlt, obwohl ein Konflikt offen ist → Konfliktzeile wird verworfen, die Datei normal geplant (`MirrorEngine.kt:247`).
- `KEEP_BOTH` prüft **nicht**, ob sich Handy- oder PC-Datei seit dem Einlesen geändert haben.
- **`KEEP_BOTH` seit 0.16.0 (DEC-239, SYNC-20261111-171) [IMPL]:** (1) *Freier Name:* `ConflictName` wählt `name_conflict-phone.ext`, sonst `-2`, `-3` … bis 100 (danach Fehler ohne Änderung); der Name darf weder auf dem Handy (`tree.find`) noch auf dem PC (`stat`) noch in den eingelesenen Listen vorkommen. (2) *Anbieter-Name prüfen:* Nach `tree.rename` wird der Name des zurückgegebenen Dokuments gelesen; weicht er vom geplanten ab (der Speicher-Anbieter hängt « (1)» an), wird nicht übertragen, die Datei bleibt umbenannt, und der nächste Lauf überträgt sie als neu. Hochgeladen wird nur die Datei aus dem Ergebnis des Umbenennens. (3) *Nie überschreibend:* Upload mit `replaceExisting = false`; eine vorhandene PC-Datei führt zu einem Fehler statt zum Überschreiben (vorher konnte eine gleichnamige PC-Datei ohne Papierkorb überschrieben werden). (4) *Sync-Stand* des Originalschlüssels wird sofort nach dem Umbenennen vergessen. (5) *Wiederholbar:* Die Merker `renamedByRun` und `uploadedByRun` (nur für den laufenden Lauf, wie `trashedByRun`) verhindern bei der Wiederholung nach Verbindungsabbruch ein zweites Umbenennen und einen bereits fertigen Upload; fortgesetzt wird mit dem gemerkten Namen und dem Download der PC-Version unter dem Originalnamen.
- `KEEP_BOTH`: Scheitert der Download der PC-Version nach dem Umbenennen und gibt es keine Wiederholung, fehlt der Originalname auf dem Handy. Der Stand für den Originalschlüssel wurde vorher gelöscht; im nächsten Lauf gilt die PC-Datei als „neu auf dem PC“ und wird (bei `dir.down`, hier immer `BOTH`) geladen.
- Konflikte können nur in `BOTH` entstehen; in Einweg-Profilen nie.
- `MirrorConflict.localModified/remoteModified` sind nur Anzeigedaten (Dialog, „Alle: neuere“), keine Beweislage für die Ausführung.

---

## 6. Dateioperationen und Übertragung

### 6.0 PC-Erkennung vor dem Anmelden (DEC-204, DEC-205; im Code seit 0.13.0, Lernen überarbeitet in 0.13.1; APK 0.13.0 und 0.13.1 in `releases\` vorhanden, Gerätetest ausstehend, Stand 2026-11-09)

> **Umgesetzt in 0.19.0 (DEC-287, Development SYNC-20261115-351; der Fliesstext darunter zu `WIFI`, `BOTH` und `learnNetOk` beschreibt den Stand bis 0.18.x und ist überholt):** Der WLAN-Teil entfällt. Es gibt nur noch die PC-Kennung (`GUID`); die Modi `WIFI` und `BOTH`, die Bedingung `learnNetOk` bei `BOTH`, die Entscheidung `WRONG_NET`, das Lesen des WLAN-Namens (`WifiHelper.currentSsid`), das Warten (15 s) auf den Namen und die Standortberechtigungen entfallen. Der Import einer alten Sicherung bildet `WIFI`/`BOTH` auf `GUID` ab. **Bekannte Netze:** Je WLAN bildet die App einen Fingerabdruck (`sync/KnownNets.kt`) aus dem IPv4-Gateway der Standardroute(n), dem IPv4-Präfix der Schnittstelle (Netzadresse und Länge) und der Suchdomäne; bewusst nicht DNS-Server (wechseln per DHCP oder Privat-DNS) und nicht IPv6-Präfix. Gespeichert in SharedPreferences `known_nets`, je Profil höchstens 5 (der älteste fällt weg), nicht in der Sicherung, beim Löschen oder Ersetzen entfernt. Bekanntes WLAN: Erreichbarkeit wie bisher (Abschnitt 2.3, Punkt 6). Unbekanntes WLAN: ein Versuch ohne Wartezeit; volle Versuche nur im Sicherheitsnetz, einmal je 24 h und Profil (noch nie = fällig). Gelernt wird nach bestätigter PC-Kennung (Vorab-Prüfung `ALLOW` im Lauf, nach dem Speichern, «Verbindung testen»); das erste Netz still, jedes weitere mit Verlaufseintrag «Netz geändert, neu gelernt» (vorgemerkt, der nächste Lauf des Profils schreibt ihn). Mobilfunk/VPN: kein Fingerabdruck, die PC-Kennung ist Pflicht, höchstens zwei Versuche, Roaming ausgeschlossen (DEC-278, seit 0.17.6). Der Fingerabdruck steuert nur Akku und Versuche und ist kein Vertrauensmerkmal (DEC-282). Anzeige im Profil: «Bekannte Netze: N» mit «Vergessen» (DEC-289). Schutz bleibt die PC-Kennung vor dem Senden der Zugangsdaten.

> **Stand ab 0.19.0 (DEC-287):** Es gilt nur noch die PC-Kennung. `PcCheckMode.parse` liefert immer `GUID`; `WIFI` und `BOTH` gibt es nur noch für alte Sicherungen und werden als `GUID` gelesen. Die frühere Erkennung über den WLAN-Namen (`WIFI`/`BOTH`, `learnNetOk`, `WRONG_NET`, `needsWifiName`, `mayContinue`, `wifiTriggerMatches`) ist entfernt; die entsprechenden Beschreibungen unten sind historisch und gekennzeichnet. Lernen der Kennung nur unter `SETUP` (Speichern des Profils, «Verbindung testen»). **Bekannte Netze** (`KnownNets`, Prefs `known_nets`, höchstens 5 je Profil) steuern nur den Aufwand der Erreichbarkeitsversuche, nie das Vertrauen.

> **Befund Windows (2026-11-26, SYNC-20261126-611):** Laut MS-SMB2 (2.2.4, Fussnote 26) erzeugen Windows-SMB2-Server die Kennung bei jedem Start neu. Am Test-PC bei einem echten Neustart direkt belegt (SYNC-20261126-625: Präfix f28bd057 vorher, 4b634b15 nachher, Starttyp 0; ein PC, eine Beobachtung); Schnellstart nicht direkt beobachtet. Bis 0.28.1: nach einem Wechsel Entscheidung `CHANGED`, keine Anmeldung bis zum neuen Vertrauen.

> **Seit 0.29.0 (DEC-317):** Weicht die Kennung ab und ist ein Rechnername gespeichert, lautet die Entscheidung `CHECK_NAME`. `PcNameGate` liegt zwischen NTLM-Challenge und Anmeldeantwort: Nur wenn NetBIOS- und DNS-Name passen (`PcIdentity.namesMatch`), entsteht die Antwort; sonst Abbruch ohne Antwort und ohne Eintrag in die Anmeldepause, Verhalten wie `CHANGED` (Rückfrage nur unter `SETUP`). Die neue Kennung wird erst in `commit`, nach Anmeldung und Verbindung zur Freigabe, still gespeichert (`renewPcGuidByName`, eine Transaktion). Bei gleicher Kennung werden die Namen nachgeführt. Die Vorab-Prüfung ohne Anmeldung fragt nur den Namen ab (erster Anmeldeschritt ohne Benutzerdaten, je Host einmal je Lauf); wird die Challenge aus einem anderen Grund als einem Netzfehler nicht erreicht, zählt das Profil als lauffähig, bindend ist die Prüfung bei der Anmeldung. Die Angaben unten zu «abweichend = nicht anmelden» gelten nur noch ohne passenden Namen.

> **Seit 0.29.2 (DEC-317, Aktualisierung):** Die stille Übernahme setzt zusätzlich voraus: Die Challenge meldet Windows (`pcIsWindows`: Versionsfeld Hauptversion ab 10, Build ungleich 0), der Versuch verlangt Signierung (im Rückfall ohne Signierpflicht und ohne Benutzername lautet die Entscheidung `CHANGED`, es entsteht keine Anmeldeantwort), und vor `commit` ist die Sitzung nachweislich signiert oder verschlüsselt (`sessionSecured`). Sonst Sitzung schliessen, keine Erneuerung. Im Profil-Editor folgt dann die Rückfrage. «PC neu suchen» wertet einen Namenstreffer nur bei Windows.

Die Kennung (SMB-Server-GUID) wird nach dem Aushandeln gelesen, **vor** `authenticate`; Zugangsdaten gehen nur bei einer zulässigen Entscheidung an den Server.

**PC-Suche und «PC neu suchen» (seit 0.26.0, DEC-309):** `sync/PcFinder` prüft nur auf Antippen und nur im WLAN höchstens 254 Adressen (bei grösseren Netzen /24; alle eigenen IPv4-Adressen des Handys ausgenommen, 0.27.0; 32 gleichzeitig): Port 445 mit 700 ms, dann Aushandeln (`SmbSession.probePc`, keine Anmeldung), Name per Rückwärtsauflösung mit 1,5 s Zeitlimit; nichts wird gespeichert. Seit 0.30.0 (DEC-338) fragt jede Suche zusätzlich über die erste Anmeldenachricht ohne Benutzer, Domäne und Gerätenamen die Rechnernamen und das Windows-Merkmal ab (`PcNameGate` bricht immer vor der Anmeldeantwort ab; Zeitlimit 4 s; scheitert der Schritt, bleibt der Treffer ohne Namen und Merkmal). `PcFinder.scan` sortiert Windows-Treffer zuoberst, in beiden Gruppen nach Adresse; `PcFinder.displayName` nimmt den aufgelösten Namen, sonst den NetBIOS-Namen. Nur Anzeige: `decideRediscover` ist unverändert. Zustände «kein WLAN» (auch bei VPN) und «Berechtigung fehlt». `PcFinder.decideRediscover` bietet nur einen Treffer mit exakt der gespeicherten Kennung an (keiner, mehrere oder unveränderte Adresse: keine Änderung); angeboten wird die Funktion nur bei einer IPv4-Adresse als Host mit gelernter Kennung (`PcMove.searchGuid`). Nach «Übernehmen» setzt `SyncDao.moveHost` in einer Transaktion `smbPath` (nur den Host) und `pcGuidHost` aller Profile mit gleichem altem Host und gleicher Kennung (`PcMove.plan`); `SigningStatus.carryOver` übernimmt die Signierpflicht auf den neuen Pfad, `EncryptionStatus` den Status (laut Development). Sync-Stand, Laufwerkskennung und Papierkorb hängen nicht an der Adresse; die Anmeldung an der neuen Adresse durchläuft die unten beschriebene Prüfung.

**Ablauf (`SyncWorker`, `SmbSession`):**
1. TCP-Port 445 (`SmbSession.isReachable`, wie bisher, Abschnitt 2 Schritt 6).
2. **Vorab-Prüfung** für alle Profile mit Host (seit 0.19.0; `SyncWorker.precheckPc` → `SmbSession.checkPc`): nur aushandeln und entscheiden, keine Anmeldung, **kein Lernzweig** (seit 0.13.1). Ergebnis: lauffähig / nicht erreichbar (Netzwerkfehler) / abgewiesen (`PcIdentityException`-Entscheidung) / sonstiger Fehler (wird wie «abgewiesen» behandelt, siehe unten). Je Host wird einmal je Lauf ausgehandelt (Host-Zwischenspeicher `PcSeen`, nur im Speicher, keine Datenbankänderung); die Entscheidung fällt je Profil mit dessen eigener gespeicherter Kennung.
3. **Anmeldeweg:** der einzige `authenticate`-Aufruf steht in `smb/PcLogin.kt` (Anmeldelogik hinter den Schnittstellen `PcLink`/`PcTransport`; `SmbSession` ist nur noch der smbj-Adapter, `SmbSession.connectChecked` bleibt der Zugang für `open` und `listShares`): `connect` → Kennung lesen (`getConnectionContext().getServerGuid()`) → `PcIdentity.decide` gegen den aktuellen DB-Stand (Profil per ID neu gelesen, der strengere Modus von Kopie und Datenbank, `currentIdentity`; ungespeichertes Profil: Werte der Kopie, ohne Lernen) → erst bei zulässiger Entscheidung `authenticate`. Sonst wird die Verbindung geschlossen und `PcIdentityException` geworfen (keine Zugangsdaten gesendet). Die Datenbank erreicht `SmbSession` über die Schnittstelle `PcStore` (`RoomPcStore`, gesetzt in `App.kt`).
4. **Lernen (nur Zugriffsart `SETUP`, DEC-205):** erst nach erfolgreicher Anmeldung **und** `connectShare` (bzw. Freigabenliste) schreibt der Commit die Kennung per bedingtem UPDATE (`SyncDao.learnPcGuid`: nur bei leerer Kennung oder anderem Host, mit Moduswächter `pcCheck = :mode`; nie still überschreibend). Gelernt wird nur an zwei Stellen: (a) nach dem Speichern des Profils (`PcLearner.learnAfterSave`, app-weiter Scope, nach dem Schreiben in der Datenbank, 30 s je SMB-Vorgang; Speichern gelingt immer; im Dialog «Wie weiter?» erscheint «PC wird erkannt …»), (b) in «Verbindung testen» (`SmbSession.test` mit `SETUP`). «Freigaben/Ordner wählen» meldet sich unter `SETUP` an, lernt aber nie. Ein automatischer Test beim Moduswechsel entfällt. Lernen und Neuvertrauen nur, wenn der Host der Verbindung dem gespeicherten Host des Profils entspricht.
5. **Kennungswechsel (Neuvertrauen, nur `SETUP`):** aushandeln, Kennung lesen, Verbindung **schliessen**, Benutzer fragen (`onChangedGuid`, Host, alte/neue Kennung), bei «Ja» neu verbinden und prüfen, dass die gesehene Kennung **genau der bestätigten** entspricht (sonst abbrechen, nicht anmelden), erst dann `authenticate`, danach `trustNewPcGuid(host, newGuid)` im Commit (`PcLogin`, `PcStore`; **seit 0.25.1** gilt es je Host: für alle Profile desselben Hosts mit gespeicherter Kennung, auch einer anderen alten; die Rückfrage kommt nach einmaliger Bestätigung nicht erneut; Speicherfehler und 0 geänderte Zeilen werden protokolliert). Scheitert nach der Bestätigung das Verbinden mit der Freigabe, wird nichts gespeichert und die Rückfrage kommt beim nächsten Test erneut. «Nein»/Zeitüberschreitung = nicht vertrauen.

**Historisch (bis 0.18.x): Grundsatz «`WIFI`-Kennung erzeugt nie Vertrauen» (V7).** Er ist seit 0.19.0 gegenstandslos, weil es nur noch `GUID` gibt; `PcEditorRules.keepStoredOnSave` (Kennung bleibt nur, wenn Host unverändert) gilt weiter.

**Regel `PcIdentity.decide(mode, pcGuid, pcGuidHost, host, seenGuid, access)`** (reine Funktion, seit 0.19.0 ohne `learnNetOk`; `PcAccess.AUTO` = automatisch, `USER` = vom Benutzer ausgelöst (manueller Sync, Ansichten), `SETUP` = Profil-Editor):

| Entscheidung | Bedingung |
|---|---|
| `ALLOW` | gespeicherte, gleiche Kennung für den Host |
| `ALLOW_AND_LEARN` | keine gespeicherte Kennung für den Host, nur bei `SETUP` (Lernen nach der Anmeldung) |
| `UNKNOWN` | `GUID`/`BOTH` ohne gespeicherte Kennung bei `AUTO`/`USER`: nicht anmelden (Hinweis «Profil öffnen → Verbindung testen», `smb_err_pc_unknown`). **Seit 0.24.5 (DEC-305)** erzeugt der Import einer Sicherung **keinen** Vertrauensstand: PC-Kennungen (`pcGuid`, `pcGuidHost`) kommen nur aus einer bestätigten Datei (Format 2, Export-Passwort richtig, Prüfsumme geprüft, `ImportTrust`); bei jeder anderen Datei laufen die Profile in diesen Zustand und senden nichts, bis der PC im Profil mit «Verbindung testen» bestätigt ist. Die Bestätigung gilt je Host für alle Profile desselben PCs (`PcLearnPeers`, `RoomPcStore.learn`, `learnPcGuidIfEmpty`) |
| `CHANGED` | gespeicherte Kennung weicht von der gesehenen ab: nicht anmelden; Neuvertrauen nur durch den Benutzer unter `SETUP` (Ablauf Schritt 5, nur bei gespeichertem Profil) |
| `NO_ID` | `GUID`/`BOTH`, der Server liefert keine brauchbare Kennung (leer oder Null-UUID): nie anmelden |

**Historisch (bis 0.18.x): Netzbedingung `learnNetOk`** (`NetworkRules.learnNetOk`, `WRONG_NET`) ist entfernt. Für **bestehende** Profile mit Hostwechsel schliesst weiter eine Rückfrage vor dem Senden der Zugangsdaten das Restrisiko R1 (DEC-208, `PcEditorRules.needsHostConfirm`: Host gegenüber gespeichertem Stand geändert, in der Sitzung noch nicht bestätigt; greift vor Speichern, Verbindungstest und Freigaben-/Ordnerauswahl).
Eine gespeicherte Kennung gilt nur, wenn `pcGuidHost` dem aktuellen Host entspricht (ohne Gross-/Kleinschreibung), sonst gilt sie als unbekannt.

**`PcIdentityException`** ist bewusst keine `IOException` und kein Netzwerkfehler (`isNetworkError` wertet sie als `false`): ein Wiederholen ändert nichts, es wurden keine Zugangsdaten gesendet. Die Vorschau (`SyncEngine`) fängt sie sicher als Offline ab.

**Verhalten bei Abweisung (`SyncWorker`, seit 0.13.1):** das Profil wird übersprungen (`noteSkip` mit `skip_pc_not_recognised`), **kein** FAILED-Lauf. Das gilt auch für Fehler der Vorab-Aushandlung (`PcPre.Failed`, z. B. nur SMB1, unerwarteter Status, Kennung nicht lesbar): eine Meldung je Profil (`GlobalSettings.pcNotified`; der Merker wird gelöscht, sobald das Profil wieder lauffähig ist), keine Dauerbenachrichtigung, kein stilles Überspringen; manuell: Benachrichtigung mit Hinweis. **Kein Timer und kein `shareRetryAt`** für abgewiesene Profile (Port 445 antwortet, die Abweisung ändert nur der Benutzer); sie werden beim nächsten ohnehin stattfindenden Lauf mit einer einzelnen Aushandlung neu bewertet. Die mehrstufige Wartezeit `reachabilityWaits` betrifft nur Port 445 (nicht erreichbar). Der Timer für nicht erreichbare PCs (`handleUnreachable`: 30 min, mitten im Lauf 2 min, ausserhalb des WLAN 2 h) wird nur gesetzt, wenn **kein** Profil lief (frühe Rückkehr) bzw. wenn die Verbindung mitten im Lauf abbrach; ein erreichbares Profil blockiert die anderen nicht (DEC-126/DEC-048 unverändert). Ein Fortsetzen-Auftrag mit nur abgewiesenen Profilen räumt «Pausiert» auf. Die Trigger sind global (Content-Trigger, periodischer Poll, WLAN-Empfänger), nicht je Profil; die Logik fügt keine hinzu, nur eine Aushandlung je Host und Lauf.

**Eignung (seit 0.19.0):** Alle Profile gelten als berechtigt, sobald das Netz erlaubt ist (`NetworkRules.onAllowedNetwork`: WLAN immer; mobile Daten/VPN nur mit `syncOffWifi` und ohne Roaming). Der WLAN-Name wird nicht mehr gelesen, der Standortzugriff entfällt. `WifiNetworkReceiver` löst bei jedem WLAN aus. Die Vorab-Prüfung läuft für alle Profile mit Host. Manueller Sync lernt **nie** (seit 0.13.1, DEC-205): ohne bekannte Kennung `UNKNOWN`, keine Anmeldung.

**Nicht über die Vorab-Prüfung:** Papierkorb, Wiederherstellen, Speicher freigeben (`TrashCleaner`, `RestoreManager`, `FolderFreer`, `SpaceFreer`, `MirrorGuard`) und die Engines nutzen `AUTO`; ohne bekannte Kennung melden sie sich bei `GUID`/`BOTH` nicht an. `MirrorGuard`/`MirrorEngine` und `SyncEngine` laufen über denselben Anmeldeweg.

**Sicherheitsaussage:** Die Kennung ist nicht geheim (unverschlüsselt in der Aushandlung). `GUID`/`BOTH` schützen vor einem fremden Server in einem fremden Netz mit gleicher IP, nicht vor einem gezielten Angreifer, der die Kennung zuvor im eigenen Netz las. `WIFI` behält die bekannte Schwäche (fremdes Netz mit gleichem Namen). Restrisiken: Akku bei `GUID` in fremden WLANs (Prüfung alle 30 min), Stabilität der Kennung bei Samba/NAS (ungeprüft).

> **Umgesetzt in 0.13.1 (DEC-205; APK 0.13.1 in `releases\` vorhanden, Gerätetest nicht dokumentiert):** Beschreibung oben = Stand des Codes laut Development SYNC-20261109-055. Offen: Gerätetest (QA). Bekannte Restpunkte: Ein sofortiger manueller Start direkt nach dem Speichern kann das Lernen knapp verpassen (R5, einmalig «PC unbekannt»); manueller Sync und wiederhergestellte Sicherungen lernen nicht mehr (R3); das Zeitlimit von 30 s gilt je SMB-Vorgang, nicht gesamt; die Einrichtungsausnahme gilt bei Ersteinrichtung weiterhin ohne Rückfrage; bei Hostwechsel eines bestehenden Profils fragt die App seit 0.13.14 (DEC-208, gebaut; Sicherheits-QA -081 bestanden nach Code und Emulator-Gerätetest, Restrisiken: „Speicher freigeben“ bei fremdem PC, EN, Dunkelmodus, Fremd-WLAN; UI-Verdrahtung ohne Unit-Test; der Picker bleibt auf dem Host des Profils, `onPick` übernimmt nur den Pfad).

### 6.1 Hochladen (`SmbSession.upload`) **[IMPL]**

> **Stand 0.23.6 (SYNC-20261120-498):** Ein abgebrochener Upload wird nur fortgesetzt, wenn die Handy-Datei nachweislich dieselbe ist: `TransferIntegrity.uploadResumeOffset` vergleicht Grösse und Änderungszeit der Handy-Datei mit dem beim Start gespeicherten Eintrag (`UploadIdentities`, Prefs `upload_identity`); der Uhrenvergleich Handy/PC und `TransferPlan.resumeOffset` entfallen. Teildateien aus früheren Versionen werden einmalig neu begonnen. Der Teil-Hash bleibt. Bis 0.23.5 galt der Uhrenvergleich (siehe R-UP). **Stand 0.21.1 (`TransferIntegrity`, 0.17.4, DEC-274/-276):** Der **Download** setzt nur mit gespeicherter Identität fort; Teil-Hash beim Fortsetzen oder ab 4 MiB; vor dem Ersetzen wird das Ziel erneut geprüft (`TargetChangedException`). R-T2 und R-I5 sind damit behoben (§17, §20).

> **Hilfsdateien seit 0.25.9 (DEC-314, `mirror/HelperFiles.kt`):** Neu vergeben werden nur `.leotmp` (Teildatei) und `.leoold` (alte Version). `.s2ptmp` und `.s2pold` werden dauerhaft erkannt (Filter, Wiederanlauf, Aufräumen, Papierkorb-Ansicht), aber nicht mehr fortgesetzt: Eine angefangene `.s2ptmp` beginnt neu.

1. Zieldatei `<finalPath>.leotmp` (Konstante `SmbSession.TEMP_SUFFIX`).
2. Vorhandene Temp-Datei (seit 0.23.6): Fortsetzen nur wenn `mayResume` (`TransferIntegrity.uploadResumeOffset`: Temp kleiner als Original, gespeicherte Handy-Identität `Grösse|Änderungszeit ms` gleich der aktuellen) **und** ein `expectedHash` übergeben wurde. Sonst (`onFresh`): Reihenfolge **Teildatei löschen, Eintrag mit `commit()` schreiben, Teildatei anlegen**, `offset = 0` und `FILE_OVERWRITE_IF`. Schlüssel `<profilId>|<Zielpfad klein>`; Profil löschen und Import «Ersetzen» räumen den Merker auf (`ProfileState.forgetAll`). (Bis 0.23.5: `TransferPlan.resumeOffset(tmpSize, tmpModified, size, modifiedMillis)` mit Uhrenvergleich.)
3. Quelle ab `offset` öffnen, in 1-MB-Blöcken lesen/schreiben; vor jedem Block `checkCancel()`.
4. `offset != size` → `IOException` (unvollständig).
5. Nach Fortsetzen: Teil-Hash der Temp-Datei muss `expectedHash()` entsprechen, sonst `deleteOnClose` + `IOException` (nächster Versuch beginnt neu).
6. Änderungs-/Erstelldatum der Temp-Datei auf das Originaldatum setzen (Fehler ignoriert: „nice to have“).
7. `f.rename(finalPath, replaceExisting)` – Foto: `false` (kein Überschreiben), Ordner: `true`.
8. Ist die Handy-Quelle nicht lesbar (seit 0.16.15, -203), wird die Teildatei entfernt, statt als 0-Byte-Datei liegen zu bleiben.

Zugriffe: Foto-Engine `openAt(item, offset)` über `ContentResolver` (mit `setRequireOriginal` für GPS), Ordner-Engine `tree.openInput(docId, offset)`.

### 6.2 Herunterladen (`LocalTree.writeFileResumable`, und `SmbSession.download`) **[IMPL]**

> **Stand 0.21.1:** Fortsetzen nur mit gespeicherter Identität (Prefs `download_identity`, `Grösse|Zeit`, mit `commit()`) und Teil-Hash; R-T1 und R-I6 sind seit 0.17.4 behoben (§17, §20). Seit 0.21.2 räumt `tidyUp` nach einem vollständigen Lauf Identitäten nicht geplanter Pfade und verwaiste `.s2ptmp` (älter 7 Tage, nicht im Papierkorb, nicht geplant) auf (DEC-300).

1. Elternordner anlegen (`ensureDir`, `@Synchronized`), Geschwisterliste lesen.
2. `expectNew` (Datei gab es beim Einlesen nicht) und Datei existiert inzwischen → `ChangedDuringRunException`.
3. Vorhandene `<name>.leotmp` auf dem Handy: `TransferIntegrity.mayResume(tmpSize, gespeicherte Identität, aktuelle Identität)` (`TransferPlan.resumeOffset` wird nur noch vom Upload verwendet; seit 0.23.6 auch dort nicht mehr); erlaubt → Anhängen im Modus `"wa"` (Anbieter ohne Unterstützung: Temp löschen, neu beginnen); sonst Temp löschen und neu.
4. Schreiben in die Temp-Datei, danach **Grössenprüfung** (`stat(...).size == expectedSize`); Abweichung → Temp löschen, `IOException`.
5. `replaceWith(...)`: siehe 6.3.

> **R-T1 (behoben seit 0.17.4, siehe Stand-Hinweis oben; der Text beschreibt den früheren Stand):** Das Fortsetzen von **Downloads** prüfte keinen Inhalt – nur Grösse und Zeitstempelheuristik (`resumeOffset`). Beim **Upload** dagegen ist ein Hash Pflicht (DEC-131). Eine Rückdatierung ist dafür nicht nötig (R-I6): ändert sich die PC-Datei während des Downloads und bricht dieser ab, genügt es, dass die Änderungszeit der PC-Datei nicht nach der der Temp-Datei liegt und die Temp-Datei kleiner ist; verglichen werden dabei die Uhren von PC und Handy. Der Anfang käme dann aus der alten, der Rest aus der neuen Version, danach folgt nur die Grössenprüfung. Ein Test existiert nicht.

### 6.3 Datei sicher ersetzen auf dem Handy (`LocalTree.replaceWith`) **[IMPL]**

> **Stand 0.21.1:** Vor dem Ersetzen prüft `LocalTree` das Ziel erneut (`TransferIntegrity`, R-I5 behoben); Papierkorb-Kopien mit Grössenprüfung, `TRASH_*` mit Einlesestand (R-I7 teilweise behoben).

```
alte Datei  → "<name>.leoold"   (umbenennen)
Temp-Datei  → "<name>"          (umbenennen)
"<name>.leoold" löschen
```

Scheitert das Umbenennen der Temp-Datei, wird die alte Version zurückbenannt (Temp bleibt liegen, wird nie synchronisiert).
**Recovery nach Absturz** in `LocalTree.listRecursive(recover = true)` (nur echte Läufe): Existiert `<name>.leoold` (oder die alte Endung `.s2pold`), aber `<name>` nicht → zurückbenennen (alte Version gilt). Existiert beides → seit 0.25.9 wird die überholte alte Version in den **Handy-Papierkorb** verschoben (Basisname, Datumsordner des Laufs; `OldFileRecovery.Action.TRASH_OLD`), unabhängig vom Versionsschutz; bis 0.25.8 wurde sie gelöscht. Scheitert das Verschieben, bleibt sie liegen und der Verlauf meldet es (`eng_old_trashed`, `eng_old_kept`). `replaceWith` verschiebt eine noch liegende alte Version vor dem Ersetzen ebenfalls in den Papierkorb; gelingt das nicht, wird nicht ersetzt. Die Simulation ändert nichts.
Auf dem **PC** gibt es keine solche Datei: dort ersetzt `rename(replace = true)` die Datei serverseitig in einem Schritt.
**Namensschutz (seit 0.16.15, -203):** Vergibt der Anbieter beim Umbenennen einen anderen Namen (nicht indizierte Datei, «name (1).ext»), wird die Kopie verworfen und ein Fehler gemeldet (Text `tree_err_name_taken`), statt ein Duplikat zu hinterlassen.

### 6.4 Prüfung und Konsistenz

**Foto-Engine** (`SyncEngine.transfer`, `:602`): nach dem Upload immer `smb.fileSize(finalPath) == item.size`; zusätzlich je `verifyLevel`:

| Stufe | Code | Prüfung der Zieldatei |
|---|---|---|
| Aus (nur Altwert, seit 0.25.10) | 0 | wird nicht mehr angeboten und wirkt als «Wenig», beim Entfernen der Fotos als «Mittel» |
| Wenig | 1 | Teil-Hash (3 × 64 KB, ≤ 192 KB ganz) |
| Mittel (Standard) | 2 | ≤ 32 MB ganze Datei, darüber 32 Stichproben à 64 KB |
| Viel | 3 | ≤ 256 MB ganz, darüber 128 Stichproben à 64 KB |
| Alles | 4 | ganze Datei |

Weicht Grösse oder Hash ab, wird die eben hochgeladene Zieldatei gelöscht (`smb.delete`), `IOException(eng_err_verify)` geworfen, die Datei zählt als `failed`, und `record()` wird **nicht** aufgerufen **[IMPL]**. Wer löscht (`deleteMode ≠ KEEP`), prüft mindestens auf „Mittel“, wenn der gespeicherte Wert der Altwert 0 ist (`Profile.verify()` liefert seit 0.25.10 nie `OFF`; keine Migration).

**Ordner-Engine:** Nach Upload nur `s.stat(path)` – Datei muss existieren und die Grösse stimmen. Nach Download Grössenprüfung gegen `r.size` (im `writeFileResumable` und in `download()`).
**Ein Inhalts-Hash nach der Übertragung wird in der Ordner-Engine nicht berechnet.** **[FEHLT]** (Risiko R-T2: Bit-Fehler bei gleicher Grösse bliebe unentdeckt; die Übertragung läuft über TCP/SMB mit eigener Integrität, ein zusätzlicher Schutz ist aber nicht vorhanden.)

### 6.5 Überblick der Operationen (Ordner-Engine)

| Operation | Aktion (`Kind`) | Ablauf |
|---|---|---|
| Neue Datei übertragen | `UPLOAD` / `DOWNLOAD` | Zielordner anlegen, Temp, Umbenennen, `record` |
| Vorhandene aktualisieren (einseitig) | `UPLOAD`/`DOWNLOAD` mit `trashOther = keepVersions` | mit `keepVersions` zuerst Gegenseite in den Papierkorb |
| Ersetzen (beidseitig, Erstabgleich, Entscheidung) | `UPLOAD`/`DOWNLOAD` mit `trashOther = true` | **immer** zuerst Gegenseite in den Papierkorb |
| Kopieren | – | es gibt kein eigenständiges „Kopieren“; Kopie = Neuanlage |
| Verschieben/Umbenennen | – | nicht erkannt (7.4); nur interne Moves in den Papierkorb, bei Wiederherstellung und `KEEP_BOTH` |
| In den Papierkorb | `TRASH_LOCAL`, `TRASH_REMOTE` | Abschnitt 7 |
| Löschen (endgültig) | – | nur durch Frist/Handeingriff am Papierkorb, nie durch den Sync selbst |
| Wiederherstellen | `runRestores` | Abschnitt 7.6 |
| Wiederholen | – | Wiederholung ist implizit: jeder Lauf plant aus dem Ist-Zustand neu; fehlgeschlagene Dateien haben keinen Stand und werden erneut versucht |

**Reihenfolge der Ausführung in Phase B:** nach Grösse aufsteigend (`TransferPlan.smallFirst`) – bei Abbruch sind möglichst viele Dateien fertig.

**Fortschritt:** `emitShared` höchstens alle 700 ms (ausser Schluss); Bytes = fertige + laufende (`inflight`); gemeldet über `onProgress` an `SyncWorker` → Benachrichtigung und `setProgressAsync`.

**Speicherbudget Downloads (seit 0.23.8, SYNC-20261120-508):** Der freie Platz wird auf dem **Laufwerk des gewählten Handy-Ordners** gemessen (`TreeStorage`, `LocalTree.freeBytes`, `MirrorEngine.freeSpace`): `primary` und `raw:/storage/emulated` = intern; Wechseldatenträger (`XXXX-XXXX`) über `StorageManager`/`StorageVolume.getDirectory()` ab Android 11 mit `StatFs`; andere `raw:`-Pfade direkt. Lässt sich das Laufwerk nicht bestimmen (Android 10 bei SD-Karte, Nummern-Kennung `msf:`/`msd:` des Download-Anbieters, fremder Anbieter, Fehler), wird **kein Platzlimit** angesetzt und die einzelne Datei entscheidet. Die Messung per `StatFs` ist nur auf dem Gerät prüfbar. Budget: `freeSpace() − 300 MB` (Reserve unverändert); gemeinsamer Zähler, jeder Download (und `KEEP_BOTH`) reserviert die PC-Dateigrösse; reicht das Budget nicht, wird die Datei übersprungen und `spaceShortage = true` gesetzt (Status `PARTIAL`).

**Sicherheitsmechanismen gegen Datenverlust (Zusammenfassung, Details Abschnitt 14):** Temp-Datei + Umbenennen, `.leoold`, Papierkorb vor Überschreiben, Stand zuerst löschen, Prüfung auf Änderung während des Laufs, Schutzbremse, Stichprobe, Hash-Pflicht beim Fortsetzen von Uploads.

### 6.6 Wiederholung einer Übertragung nach Verbindungsabbruch (seit 0.15.5, SYNC-20261111-166) **[IMPL]**

Bei einem Netzwerkfehler während einer Übertragung (`UPLOAD`/`DOWNLOAD`, Phase B) schliesst der Transfer-Worker die Verbindung und versucht es **einmal** nach 2 s mit einer neuen Verbindung erneut (Abschnitt 10); `.leotmp` wird dabei fortgesetzt (6.1, 6.2). Die Entscheidung vor jedem Versuch trifft die reine Funktion `TransferResume.step` (`mirror/TransferResume.kt`):

| Lage | Schritt |
|---|---|
| Der Lauf hat das Ziel (Handy- oder PC-Datei) schon selbst in den Papierkorb verschoben (`trashedByRun`) und am Ziel liegt keine Datei | `TRANSFER`: nicht erneut verschieben, an der angefangenen `.leotmp` fortsetzen |
| Der Lauf hat das Ziel selbst in den Papierkorb verschoben, aber am Ziel ist inzwischen wieder eine Datei entstanden | `SKIP_CHANGED`: wird **nie überschrieben**, Log «folgt beim nächsten Sync» |
| Erster Versuch, Ziel seit dem Einlesen geändert | `SKIP_CHANGED` (wie bisher) |
| Erster Versuch, Versionsschutz (`trashOther`) und Zieldatei vorhanden | `TRASH_THEN_TRANSFER`: Sync-Stand vergessen, Ziel in den Papierkorb, Merken in `trashedByRun`, dann übertragen |
| Sonst | `TRANSFER` |

`trashedByRun` gilt nur für den laufenden Lauf (Menge der Dateischlüssel in der Engine-Instanz, nicht persistent).

**Behobener Fehler (-166):** Der erste Versuch verschob die alte Version am Ziel in den Papierkorb und brach dann ab. Beim zweiten Versuch fehlte das Ziel, die Prüfung «Ziel unverändert» schlug an, und die Übertragung wurde ohne Fehler übersprungen. Folge: Die Datei fehlte nach einem «erfolgreichen» Lauf, der Status lautete «alles aktuell».

**Stand:** Die Anzeige übersprungener Dateien (6.7, -167/-173) und die Wiederholung von `KEEP_BOTH` (5.6, -168/-171) sind seit 0.16.0 umgesetzt. **Offen:** Gerätetest der Wiederholungspfade (QA SYNC-20261111-178). Getestet ist nur die Entscheidungsfunktion (`TransferResumeTest`, 8 Tests), nicht die Verdrahtung in `MirrorEngine` und kein Verbindungsabbruch im Gerätetest.

### 6.7 Während des Laufs geänderte Dateien: Zähler `deferred` und Folgelauf (seit 0.16.0, DEC-238) **[IMPL]**

- **Zähler:** `MirrorEngine.skipChanged` (Datei wurde während des Laufs auf Handy oder PC geändert bzw. ist neu entstanden; bisher nur eine Warnung im Log) zählt in einem `AtomicInteger deferred`. `finish()` schreibt ihn in `sync_runs.deferred` (DB 11, siehe `DATA-MODEL.md` 3.9). Bewusst nicht `skipped`: Dort heisst der Wert bei Fotoprofilen «bereits vorhanden/unverändert».
- **Status:** Der Lauf bleibt `OK`. Die Verlauf-Zusammenfassung (`RunSummary.mirror`) ergänzt «· N folgen später» (EN «· N follow later»). Die Startseite zeigt bei ausstehenden Dateien nicht «Alles gesichert und aktuell» (`allUpToDate` ist bei `deferred > 0` falsch; Anzeige siehe DEC-241). Die Zahl für die Startseite liefert die Abfrage `pendingDeferredFlow`: Summe `deferred` aus dem jeweils letzten echten (keine Simulation), erfolgreichen Lauf je aktivem Profil.
- **Folgelauf:** Nach einem echten Lauf mit `deferred > 0` plant `SyncWorker` einen automatischen Folgelauf in **5 Minuten** (Auftragsname `sync-skip-followup`, `APPEND_OR_REPLACE`, Bedingungen wie bei automatischen Läufen, Auslöser-Text «Nachholen geänderter Dateien»; Teil von `ALL_SYNC_WORK`, damit «Pausieren/Abbrechen» ihn entfernen). **Begrenzung:** höchstens **einer pro Stunde** (Zeitstempel `lastSkipFollowUpAt` in `GlobalSettings`; reine Funktion, getestet in `SkipFollowUpTest`); danach übernehmen die regulären Auslöser (Ordnerprüfung, WLAN, Sicherheitsnetz 6 h). Pause und «nur manuell» werden wie bei jedem automatischen Lauf beachtet. Bei belegter Sperre gilt `Result.retry()` (3.1, Punkt 1). Ein bestehender `WORK_FOLLOWUP` (junge Fotos) wird nicht ersetzt, deshalb der eigene Name.
- **Handy-Datei ändert sich vor oder während des Uploads (seit 0.16.13, -202):** `MirrorEngine` prüft die Handy-Datei vor dem Start (Ordnerliste, Grösse und `mtime`) und vor dem Umbenennen der Teildatei. Eine Änderung zählt als «folgt später» (`deferred`), nicht mehr als Fehler oder «Teilweise»; die Teildatei wird gelöscht, für die abgebrochene Version wird kein Sync-Stand geschrieben, auf dem PC bleibt nie eine halbe Datei. Bausteine: `mirror/UploadVerdict.kt`, `SourceChangedException`, Parameter `sourceChanged` in `SmbSession.upload`. Fotoprofile unverändert.
- **Folgelauf für nach dem Einlesen neu entstandene Dateien (seit 0.16.14, -213):** Am Laufende prüft `LocalTree.changedSinceListing` die Änderungsstempel der Ordner (`mirror/FolderChange.kt`, höchstens 300 Ordner; keine Aussage bei eigenen Schreibzugriffen des Laufs oder ohne Stempel). Bei einer Änderung plant `SyncWorker` über `SkipFollowUp.mayPlan(…, changedDuringRun)` den Folgelauf (5 Minuten, höchstens einer pro Stunde, wie oben). Der Benutzer hat diesen Folgelauf entschieden; QA-Prüfung in -214 offen.

### 6.8 Download-Abschluss und «letzte Synchronisierung» (seit 0.16.30 bis 0.16.31, 0.16.27) **[IMPL]**

- **Zu kurzes Dateiende (`smb/DownloadEnd.kt`, `classify`):** Endet ein Download vor der erwarteten Grösse (Dateiende trotz fehlender Bytes, z. B. nach Verbindungsabbruch mit Wiederverbinden), gilt das als **unterbrochen** («Verbindung unterbrochen … Rest folgt», nicht als Fehler); die Teildatei bleibt, das Fortsetzen folgt im nächsten Lauf (Text `smb_err_download_cut`). **Nur wenn im Aufruf Bytes gelesen wurden** (Fortschritt); sonst gilt es als Einzelfehler (`DownloadSizeException`, Temp-Datei verworfen, der nächste Lauf beginnt neu), damit nichts dauerhaft blockiert. Ändert sich die PC-Datei in der Zwischenzeit (kleiner), bleibt es beim Fehler «Grösse nach Download stimmt nicht». Test: `DownloadEndTest` (5 Fälle).
- **«Letzte Synchronisierung» (Startseite, seit 0.28.0, DEC-316):** Der `SyncWorker` prüft nach jedem Profil mit `LastSyncRules.secured` (Status `OK`, 0 Fehler, `deferred` = 0, `waiting` = 0, kein Vorschau-Lauf, nicht von der Schutzbremse angehalten, Lauf beendet). Ist das Profil gesichert, schreibt er sofort dessen Zeit und den bisherigen Stand des Laufs in `LastSyncStore` (der Stand bleibt so auch bei Abbruch oder Prozessende erhalten). Der Umfang bezieht sich auf alle beim Lauf aktiven, vollständig eingerichteten und nicht zur Löschung vorgemerkten Profile, unabhängig von Auswahl und Nachhol-Lauf. Vor dem ersten Lauf und beim App-Start werden alte Läufe einmalig übernommen (`SyncDao.securedRunTimes`), bevor die Bereinigung sie entfernt. Bis 0.27.3 galt DEC-257.
- **SMB-Zeitlimits (DEC-262):** `SmbSession.open` mit `smbConfigFor(enc, 60, 90)` (smbj-Zeitlimit 60 s je Anfrage, Socket 90 s); Schnellmodus 30/30 s, `checkPc`/`listShares` 30 s. Ein hartes Schliessen durch den PC wird sofort erkannt; das Limit greift nur bei stummer Gegenstelle (ca. 60 s, höchstens ca. 90 s).
---

## 7. Löschlogik und Wiederherstellung

### 7.1 Wie Löschungen erkannt werden

| Profiltyp | Erkennung |
|---|---|
| **Ordner** | Datei fehlt in der Seitenliste, `mirror_state` existiert (Tabelle B). **Nur die Existenz von S zählt**, nicht der Zeitpunkt. |
| **Fotos** | **Keine Löschungserkennung.** Weder das Löschen auf dem Handy noch auf dem PC wird bemerkt oder propagiert. `synced_files`-Zeilen bleiben bestehen. |

Verlass auf vollständige Listen: Ist eine Seitenliste unvollständig, sähe die Engine Löschungen. Schutz dagegen:

- `LocalTree.children` wirft bei `null`-Cursor einen Fehler statt „leer“ zu liefern (`LocalTree.kt:81`) **[IMPL]**.
- Fehlende Basisordner beider Seiten → Schutzbremse `LOCAL_MISSING`/`REMOTE_MISSING`.
- Massenlöschung und verschwundene Unterordner → `MASS_DELETE`.
- `SmbSession.listDir` liefert für **nicht existierende** Unterordner eine **leere Liste** statt eines Fehlers (`SmbSession.kt:156`). Ein vollständig fehlender Unterordner wird so als „alle Dateien gelöscht“ gesehen und von `vanishedFolder`/`massDelete` abgefangen, **nicht** aber, wenn er höchstens 5 Dateien enthält und das Profil grösser ist **[OFFEN/RISIKO]**.

### 7.2 Aktionen bei erkannter Löschung

| Aktion | Ablauf |
|---|---|
| `TRASH_LOCAL` | `tree.moveToTrash(rel, l, today)` → `@LeoSync-Bin/<yyyy-MM-dd>/<Unterordner>/<Name>`, dann `deleteMirrorState` |
| `TRASH_REMOTE` | `trashRemote` → `<Basis>\@LeoSync-Bin\<Datum>\<Unterordner>\<Name>` (`SmbSession.move`), dann `deleteMirrorState` |
| `DROP` | nur `deleteMirrorState`; die verbliebene Kopie bleibt unverändert und wird später als „neu“ ohne Stand behandelt |
| Wiederherstellung (Löschung rückgängig, `UPLOAD`/`DOWNLOAD` aus Tabelle B) | normale Übertragung; S fehlt → entsteht neu durch `record` |

Namenskollision im Papierkorb am selben Tag: `TrashIndex.uniqueTrashName` → `a (14-32-05).txt`, bei gleicher Sekunde `a (14-32-05-2).txt`. Bis 0.6.x hiessen Duplikate `a_2.txt`; `TrashIndex.originalName` erkennt beide Schemata.
Papierkorbnamen: aktuell überall `@LeoSync-Bin` (seit 0.16.33, DEC-260; vorher `.LeoSync-Bin`, auf dem Handy bei `msd:`-Ordnern seit 0.16.25 `@LeoSync-Bin`, DEC-254). `TRASH_DIR = "@LeoSync-Bin"`; Altnamen in `MirrorEngine.TRASH_DIRS`: `.LeoSync-Bin`, `.LeoSync-Papierkorb` (0.0.12–0.7.x), `.Sync2PC-Papierkorb` (≤ 0.0.11). Sie werden weiter gelesen, gelistet und geleert und sind per `FileFilter.ALWAYS_EXCLUDED` sowie `skipTrash` von der Synchronisation ausgeschlossen; `MEDIASTORE_TRASH_DIR` entfällt.

**Migration (seit 0.16.33, `mirror/TrashMigration.kt`, `TrashMigrationSides.kt`):** je Seite (Handy, PC) einmal pro Lauf, unter `MirrorLock`, vor dem Einlesen, nie im Vorschau-/Simulationslauf; sie wartet bei offener Wiederherstellung, Leeren-Vormerkung oder unbestätigtem Ordner. Gibt es nur den Altnamen, wird der Ordner umbenannt; gibt es beide Namen, werden die Dateien einzeln verschoben (nie kopiert, nie überschrieben, bei Namensgleichheit wird die Uhrzeit angehängt), der alte Ordner wird nur gelöscht, wenn er leer ist. Wiederholbar nach Abbruch. Fehler → Verlaufswarnung, Netzwerkfehler → unterbrochen; «Anbieter kann nicht verschieben» und «unvollständig» stehen nur im Logcat. Erfolg: eine Verlaufszeile je Seite (`eng_trash_migrated_phone/pc`).

**PC-Rückfall (`mirror/PcTrashMover.kt`):** Lehnt der Server den Ordnernamen mit einem Namens-Statuscode ab, wird `.LeoSync-Bin` benutzt (Verlaufswarnung `eng_trash_pc_fallback`). Zugriff verweigert, Quota und Netzwerkfehler lösen keinen Rückfall aus. Seit 0.16.34 merkt sich `mirror/PcTrashNameMemory.kt` (SharedPreferences `trashname`, kein Schema) eine dauerhafte Ablehnung je Profil und PC-Ziel für 7 Tage: gleich der Ausweichname, keine Übernahme, eine einzige Warnung statt zwei je Lauf. Seit 0.16.35 wird der Merker nur bei «Name ungültig» (`PcTrashMover.nameInvalid`) gesetzt, nicht bei Kollision oder NOT_SUPPORTED eines einzelnen Verschiebens. **Wiederherstellen** findet eine Vormerkung mit Altnamen auch unter dem neuen Namen und umgekehrt.

**`.nomedia` und Segment-Filter (seit 0.16.36, DEC-263, laut Development SYNC-20261112-272):** Der Handy-Papierkorb erhält eine leere `.nomedia` (`mirror/TrashNoMedia.kt`, `LocalTree.ensureTrashNoMedia`), damit die Galerie ihn nicht anzeigt; nicht bei `msd:` und `msf:`, nie auf dem PC. Angelegt vor der ersten Datei, einmal je Lauf nach `migrateTrash` (nie im Vorschau-Lauf) und nach der Migration; ein Fehlschlag ist kein Fehler (nur `Log.i`). Das Leeren «Alles» im Lauf (`LocalTree.purgeTrash`) löscht den ganzen Ordner samt `.nomedia`, sie wird vor dem nächsten Verschieben neu angelegt; das Aufräumen in der Ansicht (`TrashCleaner`) löscht nur Datumsordner und Dateien, der Ordner `@LeoSync-Bin` und die `.nomedia` bleiben stehen (Klarstellung Development, SYNC-20261112-283/-272). Seit 0.16.40 löst `ensureTrashNoMedia` nach dem Anlegen einen gezielten `MediaScannerConnection.scanFile` (`.nomedia` und Papierkorb-Ordner, nur `primary:`, nie ein Fehler) aus, weil unter Android 10 bereits indexierte Zeilen sonst bis zum nächsten Systemscan stehen bleiben (am API-29-Emulator bestanden, SYNC-20261112-284; Android 11+ ungeprüft). Die Migration entfernt eine `.nomedia` im Altnamen-Ordner (`TrashSide.deleteNoMedia`), statt sie zu verschieben. `MirrorEngine.isInTrash` (ganze Pfadsegmente, alle `TRASH_DIRS`, Gross-/Kleinschreibung egal) filtert in `MediaScanner.scan` und `SpaceFreer.query`: Papierkorb-Dateien werden von Fotoprofil nicht gesichert und bei «Speicher freigeben» nicht angeboten.

**Bekannte Einschränkungen (kein Fehler, kein Datenverlust):** (a) Bei `msd:`-Ordnern bleiben Papierkorb-Bilder in der Galerie sichtbar (kein `.nomedia`, siehe DEC-263). (b) Handy-Fehler der Migration warnen in jedem Lauf (nur der PC hat den Merker). (c) Der Merker wird beim Löschen eines Profils oder beim Import nicht entfernt (folgenlos, verfällt nach 7 Tagen; bei Tausch des PCs unter gleichem Namen gilt er bis zu 7 Tage). (d) Jeder Lauf listet zusätzlich die Profilwurzel auf Handy und PC, um einen Altordner zu erkennen. (e) Die Handy-Migration listet je Datei den Quellordner (bei sehr grossen Datumsordnern langsam, abbrechbar). (f) Verschachtelte Profile (PC-Ordner B in PC-Ordner A): `@LeoSync-Bin` von B erscheint bei A als Inhalt (galt schon für den Punkt-Namen). (g) Review L1 bis L4: u. a. blockieren erschöpfte Wiederherstellungen die Migration ohne Hinweis; Samba mit «delete veto files».

### 7.3 Löschen gegen Ändern

> **Stand 0.21.1:** Bei `BOTH` mit «Löschungen übernehmen» gewinnt die Änderung der Gegenseite (`overruledDeletion`: Übertragung statt `TRASH_*`, 0.17.4, DEC-274). R-D1 und Beispiel B5 gelten nur noch für die Einwegrichtungen ohne `BOTH`.

`plan()` betrachtet bei fehlender Gegenseite **nicht**, ob die vorhandene Seite seit S geändert wurde.

> **[RISIKO] R-D1 – Löschung überstimmt Änderung.** Fall: PC löscht `a.txt`, Handy hat `a.txt` danach bearbeitet. Mit `propagate = true` (Richtung ≠ `UPLOAD`) ergibt sich `TRASH_LOCAL`: die **bearbeitete** Handy-Version wird in den Handy-Papierkorb verschoben, kein Konflikt. Spiegelbildlich für `TRASH_REMOTE`. Ohne `propagate` und Richtung `BOTH`/`UPLOAD` wird die bearbeitete Datei stattdessen wiederhergestellt (sicher). Die Datei bleibt im Papierkorb wiederherstellbar (Frist `trashRetentionDays`, Standard 30 Tage). Es existiert kein Test für diesen Fall.

### 7.4 Umbenennen und Verschieben

> **Stand 0.21.1:** Mit «Löschungen übernehmen» erkennt LeoSync Paare (`RenameMatcher`, eindeutiges Paar mit Inhaltsprüfung `thoroughHash`; Ordner über `renameDir`/`relocate`, 0.18.0, DEC-280) und benennt auf der anderen Seite um statt zu löschen und neu zu übertragen. R-D2 und Beispiel B6 gelten nur noch ohne «Löschungen übernehmen»; die Erkennung ist je Profil abgeschaltet, wenn der Handy-Speicherort nicht verschieben kann (R-RN).

> **[RISIKO] R-D2:** Eine Umbenennung ist für die Engine „alter Pfad gelöscht + neuer Pfad neu“. Mit `propagate = false` (Standard) wird der alte Pfad auf der Gegenseite **wiederhergestellt** (BOTH/DOWNLOAD bzw. UPLOAD) → die Datei liegt danach unter beiden Namen. Mit `propagate = true` wird die alte Datei der Gegenseite in den Papierkorb verschoben und die neue übertragen (Daten bleiben erhalten, ein zusätzlicher Transfer entsteht). Es gibt keine Umbenennungserkennung (Hash, Datei-ID). Gleiches gilt für Ordnerumbenennungen: der ganze Inhalt wird neu übertragen und – mit `propagate` – die alte Struktur in den Papierkorb verschoben (Schutzbremse: `vanishedFolder`).

### 7.5 Löschen nach dem Sync (nur Fotos)

`DeletionManager.sweep` (am Ende jedes echten Foto-Laufs), Zustandsautomat `DeleteState`:

```mermaid
stateDiagram-v2
    [*] --> NONE: record, deleteMode KEEP oder unverifiziert
    [*] --> WANTED: record, verifiziert und deleteMode ungleich KEEP
    WANTED --> WANTED: nicht alle abdeckenden Profile haben verifiziert gesichert
    WANTED --> QUEUED_TRASH: Android 11 plus, mindestens ein Profil wünscht Papierkorb
    WANTED --> QUEUED_DELETE: Android 11 plus, nur endgültiges Löschen
    WANTED --> DONE: Android 10, direkt gelöscht oder Datei verändert bzw. weg
    QUEUED_TRASH --> DONE: Systemdialog bestätigt oder Datei verändert bzw. weg
    QUEUED_DELETE --> DONE: Systemdialog bestätigt oder Datei verändert bzw. weg
    DONE --> [*]
```

Regeln **[IMPL]**:

- Eine Datei wird nur freigegeben, wenn **alle aktiven Foto-Profile, die ihren Ordner abdecken** (`covers`: Ordner, Unterordner-Option, Bild/Video-Typ), sie `verified` gesichert haben (`syncedAllProfiles`). **Seit 0.23.9 (SYNC-20261120-507):** Ob ein Profil die Datei sichern würde (sicherndes Profil), richtet sich nach dem **tatsächlichen Medientyp** (Foto oder Video laut Android-Medienspeicher, aus `synced_files.mediaUri` über `DeletionManager.kindFromMediaUri`/`mediaKind`: Pfadteil `video`/`images`; die Endungsliste ist nur Rückfall, unbekannt = sichernd), nach dem Ordner und nach den Ein- und Ausschlussmustern des Profils (`FileFilter.accepts(RELATIVE_PATH + DISPLAY_NAME)`); der Ordnervergleich ignoriert Gross-/Kleinschreibung wie der Scan. Videos mit seltenen Endungen (`.mpg`, `.wmv`, `.ts`) werden so einem Profil «nur Videos» richtig zugeordnet; eine von einem zweiten Profil per Muster ausgeschlossene Datei bleibt nicht mehr dauerhaft auf «Löschen gewünscht». Restrisiko: Der Lauf nutzt `MEDIA_TYPE`, `covers` die Adresse (zwei Implementierungen).
- **Ohne vollen Medienzugriff (seit 0.23.5)** ändert `DeletionManager.sweep` den Löschstatus nicht: `phoneNow` liefert `Unknown` statt `Gone`, die Datei gilt also nicht als verschwunden. `SpaceFreer` gibt ohne vollen Zugriff nichts frei (`photoItems`, `recheckUnchanged`).
- „Papierkorb gewinnt“, wenn irgendein abdeckendes Profil nur Papierkorb wünscht.
- Android 11+ (API 30): nie ohne **Systemdialog** (`MediaStore.createTrashRequest`/`createDeleteRequest`, Pakete à 500). Android 10: direkt, vorher `stillSame` (Grösse gleich, sonst `DONE` ohne Löschung).
- `stillSame` vergleicht seit 0.15.0 Grösse **und** `DATE_MODIFIED` mit der DB-Zeile (bis 0.14.7 nur die Grösse, R-I1). Vor dem Löschen (Android 10: `sweep`; ab Android 11: `buildRequests` vor dem Systemdialog) wird die **PC-Kopie erneut geprüft** (Datei vorhanden, gleiche Grösse, gleicher LOW-Teil-Hash gegen die aktuelle Handy-Datei; gemeinsame Funktion mit `SpaceFreer`). Fehlt die Kopie oder weicht sie ab: das Original bleibt, die Zeile wird mit `SyncDao.deleteSynced` entfernt und die Datei beim nächsten Lauf neu gesichert (Toast und Verlaufszeile). PC nicht erreichbar oder von der PC-Erkennung abgelehnt: **nichts löschen**, die Zeilen bleiben vorgemerkt. `syncedBy` zählt eine Zeile nur bei passender Grösse und passendem Änderungsdatum. **[RISIKO]** Android 11+: nach dem Systemdialog keine erneute Prüfung (Zeitfenster).
- Zusammenhang mit R-F1: Eine als „bereits vorhanden“ erkannte Datei erhält bei `deleteMode ≠ KEEP` seit 0.15.0 `verified = true` nur nach Prüfung mindestens auf Stufe „Mittel“ (bis 0.14.7 nach Teil-Hash, unabhängig von der Stufe).

`SpaceFreer` („Speicher freigeben“, Fotos) prüft vor dem Entfernen jede Datei erneut auf dem PC: am gespeicherten Pfad (`RemoteFinder.existsAtPath`) seit 0.15.0 Grösse **und** LOW-Teil-Hash (bis 0.14.7 nur Grösse, R-I2), sonst in den anderen Ordnern des Monats (Name, Grösse, Teil-Hash); als „gesichert“ gilt eine Foto-Zeile nur, wenn Grösse **und** `dateModified` zur aktuellen Datei passen (`photoItems`); seit 0.23.2 zählt nur die Zeile des **gewählten Profils** (`pickRow`), nicht die Sicherung eines anderen Profils mit gleicher Quelle (Benutzerentscheid 2026-11-20, Variante A; die PC-Prüfung vor dem Löschen bleibt). Details in `DECISIONS.md` DEC-091/136; der Rest der Datei wurde hier nicht gelesen (**[OFFEN]**). Seit 0.26.0 berücksichtigt die Suche die Zusatzebenen Quelle und Typ (DEC-310) und die Schlüssel mit `~<ID>` (DEC-311), siehe 3.2. Seit 0.16.15 (-205) prüft `SpaceFreer.recheckUnchanged` unmittelbar vor Papierkorb/Löschen Grösse und Änderungsdatum erneut; eine inzwischen geänderte Datei bleibt, Meldung «inzwischen geändert» (Text `free_changed`). **Bekannte Grenze:** Eine Bearbeitung mit unveränderter Grösse und gleichem Datum wird nicht erkannt. `SpaceFreer` nimmt keinen `MirrorLock` und keinen Worker-Mutex (nur `ensureActive` im Prüfablauf).

### 7.6 Papierkorb, Frist und Wiederherstellung (Ordner-Profile)

**Speicherort:** je Seite `<Profilordner>/@LeoSync-Bin/<yyyy-MM-dd>/<ursprünglicher Unterpfad>/<Name>`.

**Automatische Frist** (`MirrorEngine.purgeTrash`): `trashRetentionDays > 0` → `PurgeRule(OLDER, before = cutoff)` – löscht ganze Datumsordner, deren Name `yyyy-MM-dd` **vor** dem Stichtag liegt; andere Namen werden nie gelöscht (`TrashPolicy.isExpired`). Vorgemerkte Wiederherstellungen bleiben liegen (`TrashPurge.reservedPaths`). Fehler lokal → nur Warnung; Netzwerkfehler auf dem PC → Lauf wird unterbrochen. Läuft bei jedem echten Lauf vor dem Planen.

**Von Hand** (`TrashCleaner`): nimmt `MirrorLock`; Handy sofort, PC sofort wenn erreichbar, sonst als Vormerkung in `PurgeStore` (SharedPreferences `purge`), vom nächsten Lauf ausgeführt (`runPendingPurges`, nach dem Wiederherstellen).

**Wiederherstellung** (`RestoreManager.request` → Tabelle `pending_restores` → `MirrorEngine.runRestores`):

1. Vormerken (kein sofortiger Eingriff); ein Lauf wird angestossen. Ausgeführt wird nur bei erreichbarem PC und keiner ausstehenden Stichprobe.
2. Pro Eintrag: Quelle (Handy- oder PC-Papierkorb) prüfen – fehlt sie, Eintrag verwerfen (Warnung).
3. `deleteMirrorState`, aktuelle Handy-Version und PC-Version (falls vorhanden) **in den Papierkorb**.
4. Alte Version an den ursprünglichen Ort verschieben (`tree.moveFile` bzw. `s.move`), danach auf die andere Seite kopieren (`upload()` bzw. `download()`, setzt den Stand).
5. Eintrag und eventuellen Konflikt löschen.
6. Fehler: `rollbackRestore` stellt die vorherige Lage wieder her (alte Version zurück in den Papierkorb, aktuelle Versionen an ihren Platz) und schreibt bei Erfolg den alten Stand zurück; die Vormerkung bleibt (Fehlermarke und Zähler `attempts` in `RestoreFailures`, SharedPreferences `restore`). Netzwerkfehler: Rollback-Versuch, dann Lauf wird unterbrochen; Vormerkung bleibt, der Fehlversuch zählt nicht.
7. **Wiederholregel (seit 0.11.8, DEC-146):** Ab dem 5. Fehlversuch (`RestoreRetryPolicy.MAX_ATTEMPTS`) überspringt `runRestores` den Eintrag; die Vormerkung bleibt in der Datenbank und schützt die Papierkorb-Version vor dem Löschen. „Erneut versuchen“ (`RestoreManager.retryFailed`) setzt die Zähler zurück und startet einen Sync; „Verwerfen“, Erfolg und Profillöschung entfernen die Zähler. Beim 5. Fehlversuch Verlaufseintrag `eng_restore_gave_up` (nur bei vollständigem Rollback).

**Seit 0.16.5 (SYNC-20261111-190, DEC-240):** `runRestores`/`rollbackRestore` liegen in `mirror/RestoreExecutor` (hinter `RemoteStore`, `LocalFiles` und `RestoreHost`); der Ablauf ist unverändert. **IST-Verhalten (nicht Soll; Klärung in SYNC-20261110-125), durch `RestoreExecutorTest` mit `IST_`-Tests festgehalten:** Bei Prozess- oder Benutzerabbruch gibt es keinen Rollback. Bricht der Lauf nach dem Verschieben der Quelle und vor der Übertragung ab, meldet der nächste Lauf «Quelle fehlt», die Vormerkung wird gelöscht und die Kopie auf die Gegenseite entfällt; Datenverlust entsteht dabei nicht. Bei einem Fehler nach der Übertragung ist das Zurückrollen unvollständig: Der alte Sync-Stand kommt nicht zurück, und die Statistik `trashed` wird nicht zurückgezählt.

> **[OFFEN/RISIKO] R-D3:** Die Wiederherstellung ist **nicht atomar** über Dateisysteme und Datenbank. Bricht der **Prozess** (nicht nur das Netz) mittendrin ab, gibt es kein Rollback; `pending_restores` wird erst am Ende gelöscht. Beim Neuversuch kann die Quelle schon verschoben sein (`restore_gone` → Eintrag wird verworfen) und der Zustand wird dann durch die normale Planung geglättet (neue Datei ohne Stand). Dieses Absturzfenster ist nicht getestet; das Endergebnis wurde hier nicht für alle Richtungen durchgespielt.

### 7.7 Verhinderung ungewollter Wiederbelebung

| Mechanismus | Wirkung |
|---|---|
| Stand `S` bleibt bis zur Ausführung der Löschung erhalten | Fehlschlag der Löschung ⇒ nächster Lauf plant neu |
| `DROP` bei nicht zurückschreibender Richtung | verworfener Stand ⇒ die verbliebene Kopie gilt später als „neu ohne Stand“ und wird, wo `dir` es nicht erlaubt, ignoriert |
| Löschen von `S` **vor** `trashOther`-Übertragung | Fehlschlag ⇒ Datei gilt als neu (wird erneut übertragen) statt als „auf der Gegenseite gelöscht“ (sonst würde auch das Original gelöscht) |
| Papierkorb-Ordner vom Sync ausgeschlossen | Papierinhalt kehrt nie zurück |
| Fotos: `synced_files` | gelöschte Fotos werden nicht wiederbelebt, solange die Zeile mit gleicher Grösse + `dateModified` existiert; verschwundene PC-Dateien werden **nicht** erneut hochgeladen |
| Ordner mit `propagate = false` und Richtung `BOTH` | gelöschte Dateien werden **absichtlich wiederhergestellt** (Datenerhalt hat Vorrang vor Löschung) – das ist das Standardverhalten und keine Panne |

### 7.8 Unterschiedliche Löschzustände beider Seiten

| Zustand | Ergebnis |
|---|---|
| Beide haben gelöscht (L, R fehlen, S vorhanden) | `DROP` – Stand verschwindet, nichts weiter |
| Eine Seite gelöscht, andere unverändert | Tabelle B |
| Eine Seite gelöscht, andere geändert | Tabelle B – Änderung wird **nicht** berücksichtigt (R-D1) |
| Datei im Papierkorb **und** neu angelegt | Papierkorb wird nicht gescannt; die neue Datei ist normale „neue Datei“ |
| Papierkorb-Eintrag zur Wiederherstellung vorgemerkt und gleichzeitig Frist abgelaufen | Eintrag bleibt liegen (`reserved`) |

---

## 8. Metadaten und Dateivergleich

### 8.1 Verwendete Metadaten

| Metadatum | Foto-Engine | Ordner-Engine | Quelle |
|---|---|---|---|
| **Pfad / Name** | `sourceKey = RELATIVE_PATH + DISPLAY_NAME` (Gross-/Kleinschreibung beachtet) | `relPath` mit `/`, **Schlüssel in Kleinbuchstaben**, Anzeige in Originalschreibweise | MediaStore bzw. SAF/SMB-Listing |
| **Grösse** | `size` (Bytes); Filter `> 0` | `localSize`/`remoteSize` | MediaStore `SIZE`; SAF `COLUMN_SIZE`; SMB `endOfFile` |
| **Änderungszeit** | `dateModifiedSec` (Sekunden) | `localModified`/`remoteModified` (ms) | MediaStore `DATE_MODIFIED`; SAF `COLUMN_LAST_MODIFIED`; SMB `lastWriteTime` |
| **Hinzugefügt am** | `dateAddedSec` (nur für Mindestalter) | – | MediaStore `DATE_ADDED` |
| **Hash** | Teil-Hash (`partialHash`) in `synced_files`; Prüfstufen | nicht gespeichert; bei Bedarf frisch (`thorough`) | `PartialHash` |
| **EXIF/GPS/Datum** | `MediaInfo` (`year`, `month`, `dateSource`, `latitude`, `longitude`, Land) | – | `MediaAnalyzer` (nicht gelesen; Reihenfolge nach `MediaInfo`-Kommentar: EXIF, META, FILENAME, MODIFIED; DEC-017) |
| **Identifikatoren** | MediaStore-`id` (nur als Schlüssel für Laufzeit-Fortschritt), `mediaUri` | SAF-`docId` nur innerhalb eines Laufs | – |
| **Versionsinformation** | keine | keine (nur Papierkorb-Datumsordner) | – |
| **Weitere** | `deleteState`, `verified`, `remotePath` | `syncedAt` (nur informativ) | – |

### 8.2 Welche Metadaten für welche Entscheidung

| Entscheidung | Verwendet |
|---|---|
| „Foto schon gesichert?“ | `sourceKey` + `size` + `dateModifiedSec` aus `synced_files` |
| „Foto-Duplikat auf dem PC?“ | gleicher Name (auch `name_N`), `size`, Teil-Hash |
| „Foto-Zielordner“ | EXIF/Metadaten-Datum, GPS → Land (`MediaInfo`, Cache gültig bei gleicher `size` und `dateModified`) |
| „Ordner-Datei geändert?“ | `size` + `modified` je Seite gegen `mirror_state` |
| „Gleicher Inhalt?“ | `size` und `PartialHash.thorough` |
| „Wer gewinnt (NEWER)?“ | `modified` beider Seiten (seitenübergreifend) |
| „Download fortsetzen?“ | `tmpSize`, `tmpModified`, `remoteSize`, `remoteModified` |
| „Datei während des Laufs geändert?“ | `size` + `modified` jeweils gegen die Eintragswerte der Listing-Phase |

### 8.3 Hashverfahren (`PartialHash`, `sync/PartialHash.kt`)

SHA-256 über `[Grösse (8 Byte)] + Bereiche`. Bereiche:

- **Wenig/„compute“:** ≤ 192 KB ganz, sonst 3 × 64 KB (Anfang, Mitte, Ende).
- **Mittel/„thorough“:** ≤ 32 MB ganz (1-MB-Blöcke), sonst 32 gleichmässig verteilte Stichproben à 64 KB. Für den **Ordner-Sync-Vergleich** und „Speicher freigeben“ (Ordner) gilt seit 0.15.0 über 32 MB ein vollständiger Hash beider Seiten (`ContentCompare`); die Stichprobe dient dort nicht mehr als Gleichheitsbeweis. In `synced_files` wird der LOW-Teil-Hash seit 0.15.0 immer abgelegt (`SyncEngine.transfer`), damit `partialHash` ab Stufe „Mittel“ nicht `null` bleibt.
- **Viel:** ≤ 256 MB ganz, sonst 128 Stichproben.
- **Alles:** ganz.

Stichproben-Hashes können Änderungen **zwischen** den Stichproben nicht entdecken (Test `thoroughDetectsChangeInTheMiddle` belegt das für den „Wenig“-Hash bei einer 1-MB-Datei; „Mittel“ liest dort die ganze Datei).

### 8.4 Probleme durch Zeitstempel und Dateisystem

> **Stand 0.21.1 (§20):** Windows-unzulässige Namen werden beim Upload übersprungen und mit Hinweis gemeldet (kein Fehler, `NameRules`, DEC-276, R-W1 entschärft); Namenskollisionen (Gross-/Kleinschreibung) werden gemeldet (R-C1); fehlen bei mindestens 90 % von mindestens 5 Dateien die Änderungszeiten, erscheint der Hinweis «keine Änderungszeit» (R-M1, DEC-281).

| Thema | Verhalten im Code | Bewertung |
|---|---|---|
| SAF kann `lastModified` nicht setzen | nach Download enthält der Handy-Stand die tatsächlich gelesene Zeit (nicht die PC-Zeit); beide Seiten werden getrennt verglichen | **[IMPL]** Kernidee von DEC-035/137 |
| `stat()` und `children()` liefern bei manchen Anbietern (z. B. „Downloads“) verschiedene Zeitstempel | Stände werden immer per Ordnerliste (`tree.find`) gelesen (`download`, `executeTransfer`, `runRestores`) | **[IMPL]** Behebung eines Feldfehlers (DEC-137) |
| Zeitstempel verschoben, Inhalt gleich | `RECORD` statt Übertragung (nur wenn `wouldTransfer` und Grösse gleich) | **[IMPL]** |
| Exakte Gleichheit der Zeit | keine Toleranz (z. B. FAT/exFAT mit 2 s Granularität, Rundung bei Server) | **[OFFEN]** – für `PC`-Seite wird nach dem Upload per `stat` der real gespeicherte Wert gelesen, was Rundung abfängt; für SD-Karten-SAF-Anbieter ungeprüft |
| Zeit `0` (Anbieter liefert `null`) | `LocalTree` setzt `modified = 0`; Änderungen mit gleicher Grösse wären dann unsichtbar | **[RISIKO]** – ob reale Anbieter das tun, ist nicht geprüft; `resumeOffset` behandelt `0` als „unbekannt“ |
| Uhrenabweichung Handy/PC | nur bei `NEWER` relevant (R-K1) | **[RISIKO]** |
| Zeitzone | SMB `FileTime` und SAF-ms sind UTC-Epochenwerte; die Papierkorb-Datumsordner nutzen die lokale Gerätezeit (`SimpleDateFormat(..., Locale.GERMANY)`) | keine Zeitzonen-Vergleiche zwischen Seiten |
| Mehrdeutigkeit Gross-/Kleinschreibung | Schlüssel in Kleinbuchstaben; zwei Dateien `A.txt` und `a.txt` im selben Handy-Ordner kollidieren – die zweite überschreibt die erste in der `local`-Map (`associate`) | **[RISIKO]** Randfall, nicht abgefangen |
| Windows-ungültige Namen (`: ? * " < > |`, Endpunkt/-leerzeichen, reservierte Namen) | `FolderNames.sanitize` wirkt **nur in der Foto-Engine**. Ordner-Dateien mit solchen Namen schlagen beim SMB-Upload fehl und zählen in jedem Lauf als Dateifehler | **[RISIKO]** nicht abgefangen |
| Sehr lange Pfade | im Code nicht behandelt | **[OFFEN]** |

### 8.5 Filter

`FileFilter` (`mirror/FileFilter.kt`): Glob (`*`, `?`, `**`), Gross-/Kleinschreibung egal; Muster mit `/` gelten für den relativen Pfad, sonst für den Dateinamen; Ausschluss hat Vorrang; leere Einschlussliste = alles. Immer ausgeschlossen: `*.leotmp`, `*.leoold`, die alten Endungen `*.s2ptmp`, `*.s2pold`, die Papierkorb-Namen und `.pending-*`, `.trashed-*` (`FileFilter.ALWAYS_EXCLUDED`). Gilt für beide Engines. Ein Filter wirkt auf beide Seiten gleich; bereits gesicherte Dateien, die neu ausgeschlossen werden, verschwinden aus beiden Listen ⇒ `DROP` des Stands (keine Löschung der Dateien).

**NAS- und Windows-Systemordner (0.29.9, SYNC-20261127-678, `mirror/NasSystemDirs.kt` als einzige Namensliste; Vergleich ohne Gross-/Kleinschreibung):** Sie werden auf Handy und PC nie gelesen und nie synchronisiert, auch nicht über ein Einschlussmuster. Nur in der obersten Ebene des Sync-Ordners: `.recycle`, `#recycle`, `@Recycle`, `#snapshot`, `@Recently-Snapshot`, `$RECYCLE.BIN`, `System Volume Information`. In jeder Tiefe: `@eaDir`, `.@__thumb`. Der Ausschluss gilt für beide Seiten gleich: Früher abgeglichene Einträge fehlen in beiden Listen, nur der Sync-Stand wird vergessen (`DROP`), keine Datei wird gelöscht. Die Schutzbremsen (Löschungen, Massenänderung) und die Ordner-Stichprobe rechnen ohne diese alten Einträge (`guardBasis`), sonst würden sie die Anteile verwässern; die Planung nutzt den ganzen Stand. Auch die Zielordner-Bremse der Fotoprofile zählt Systemordner nicht als Inhalt, die PC-Ordnerauswahl bietet sie nicht an, «Verbindung testen» zählt sie nicht, und die Suche «schon vorhanden» beim Speicherfreigeben durchsucht sie nicht. Andere gesperrte Unterordner brechen den Lauf weiterhin ab (`smb/RemoteWalk.kt`, `SmbFolderDeniedException`): Ein unlesbarer Ordner darf nie als leer gelten, sonst sähe sein Inhalt gelöscht aus. Die Meldung nennt den Pfad ab der Freigabe; ist der eingelesene Ordner selbst gesperrt, bleibt die allgemeine Meldung. Grenzen: Mehrere Namen sind nicht durch Herstellerangaben belegt; welcher Pfad am NAS des Befunds gesperrt war, ist nicht nachgewiesen; am echten NAS nicht bestätigt (QA offen).

---

## 9. Synchronisationsprofile

Es gibt zwei Profiltypen (`ProfileType`) und für Ordner drei Richtungen (`SyncDirection`).

### 9.1 Vergleichstabelle

> **Stand 0.21.1:** Fotos: Ordnerstrukturen = 8 Codes (V1–V3, `MONTH_ONLY`, `YEAR_ONLY`, `YEAR_COUNTRY_SUFFIX`, `YEAR_COUNTRY_SUBFOLDER`, `FLAT`) mit Schalter «Nach Land sortieren»; `FLAT` ohne Datumsanalyse; gesperrt nach dem ersten Sync (DEC-299). Ordner: Laufwerkskennung (`VolumeCheck`), Umbenennen-Erkennung, eine Änderung der Gegenseite schlägt die Löschung (nur `BOTH` mit «Löschungen übernehmen»).

| Eigenschaft | **Fotos** (`PHOTOS`) | **Ordner Handy → PC** (`MIRROR`, `UPLOAD`) | **Ordner PC → Handy** (`MIRROR`, `DOWNLOAD`) | **Ordner beidseitig** (`MIRROR`, `BOTH`) |
|---|---|---|---|---|
| Engine | `SyncEngine` | `MirrorEngine` | `MirrorEngine` | `MirrorEngine` |
| Richtung | fest Handy → PC (`Profile.dir()`) | Handy → PC | PC → Handy | beide |
| Quelle Handy | MediaStore (`MediaScanner`) | SAF-Ordner (`LocalTree`) | SAF-Ordner | SAF-Ordner |
| Zielstruktur | `Jahr\Monat[ - Land]` (V1) oder V2/V3, pro Profil wählbar (DEC-209) | 1:1 mit Unterordnern | 1:1 | 1:1 |
| Zustandstabelle | `synced_files` (+`media_info`, `folder_mappings`, `pending_decisions`) | `mirror_state` (+`mirror_conflicts`, `pending_restores`) | gleiche | gleiche |
| Änderungserkennung | nur Handy: `size` + `dateModified` | beide Seiten gegen `mirror_state` | beide | beide |
| Neue Datei | hochladen (ggf. `name_N`) | hochladen | herunterladen | beide Richtungen |
| Einseitig geändert | Handy: erneut als neu/`name_N`; PC: nicht beobachtet | Handy-Änderung → Upload; PC-Änderung ignoriert | PC-Änderung → Download; Handy-Änderung ignoriert | beide → jeweils übertragen |
| Beidseitig geändert | – | Handy gewinnt, PC in Papierkorb | PC gewinnt, Handy in Papierkorb | `ASK` → Konflikt, `NEWER` → neuere gewinnt |
| Konflikte | keine (nur `name_N`) | keine | keine | ja (`ConflictMode`) |
| Löschen auf Handy | nicht erkannt | `propagate` → `TRASH_REMOTE`, sonst `DROP` (PC-Kopie bleibt) | wiederherstellen (Download) | `propagate` → `TRASH_REMOTE`, sonst wiederherstellen |
| Löschen auf PC | nicht erkannt | wiederherstellen (Upload) | `propagate` → `TRASH_LOCAL`, sonst `DROP` | `propagate` → `TRASH_LOCAL`, sonst wiederherstellen |
| Löschen nach Sync | `deleteMode` KEEP/TRASH/DELETE nach verifiziertem Upload | nein (`Profile.delete()` = KEEP) | nein | nein |
| Papierkorb | – (Android-Papierkorb via Systemdialog) | `@LeoSync-Bin` beider Seiten | wie links | wie links |
| Versionsschutz | – | `keepVersions` | `keepVersions` | `keepVersions` |
| Schutzbremse | – | ja | ja | ja |
| Filter | ja | ja | ja | ja |
| Prüfung nach Übertragung | `verifyLevel` (Wenig … Alles; «Aus» nur Altwert) | nur Grösse | nur Grösse | nur Grösse |
| Mindestalter | `minFileAgeMinutes` (Standard 5) | nein | nein | nein |
| Erster Lauf | wartet auf manuellen Start (DEC-103) | wie links | wie links | wie links |
| Speicher freigeben | `SpaceFreer` | `FolderFreer` (nur `UPLOAD` ohne `propagate`) | nein | nein |
| Besonderheit | Live-Foto-Paar im selben Ordner; Ordnerfragen an den Benutzer | – | Speicherbudget (300 MB Reserve) | – |

### 9.2 Einschränkungen und Wechselwirkungen

- `FolderFreer.eligible` verlangt Richtung `UPLOAD` **und** `propagateDeletes = false`; sonst würde das Fehlen auf dem Handy zur Löschung auf dem PC propagiert.
- Profile mit überlappenden Ordnern oder Zielen: `ProfileOverlap` blockiert identische Profile und warnt bei Überschneidung (DEC-092/134) – nur auf Eingabeebene, nicht zur Laufzeit **[OFFEN]**.
- Die Wirkung von Konfigurationsänderungen (z. B. `propagateDeletes` einschalten) auf bestehende Stände ist rein regelbasiert (`plan()`); eine Migration der Stände findet nicht statt.

---

## 10. SMB-Kommunikation

Bibliotheken und Abhängigkeiten → `ARCHITECTURE.md` §8. Hier der konkrete Einsatz.

### 10.1 Schnittstelle `SmbSession`

> **Stand 0.21.1:** Die Schnittstellen `RemoteDirs`/`RemoteFiles`/`RemoteStore` stehen in `SmbSession.kt`. Dazu kommen `volumeStamp`, `thoroughHash`, `renameDir`, `deleteEmptyDir`, `levelHash`, `withRange`/`readAt` und `testDetailed`.

Eine `SmbSession` kapselt Verbindung, Anmeldung und **eine** Share (`DiskShare`). Alle Pfade sind relativ zur Share-Wurzel mit `\`; die Engines
bauen Pfade über `SmbSession.path(...)` (Basisordner des Profils + Teile). Ordner-Engine rechnet `/` ↔ `\` in `remotePath`.

| Funktion | Aufgabe | Aufrufer |
|---|---|---|
| `SmbSession.open(profile)` | Verbinden, anmelden, Share öffnen | beide Engines, Worker, `FolderCheck`, `RestoreManager`, `TrashCleaner`, `FolderFreer`, `SpaceFreer` |
| `isAlive()` | `share.isConnected && connection.isConnected` | vor jeder Nutzung durch Worker/Produzent |
| `isReachable(host)` | TCP-Connect Port 445, 3 s, **ohne Anmeldung** | `SyncWorker`, `FolderCheck`, `RestoreManager`, `TrashCleaner` |
| `listDir`, `listRecursive` | Auflisten (Dateien: Name, Grösse, `lastWriteTime`) | Planung, Duplikatsuche, Papierkorb |
| `stat`, `fileSize`, `dirExists` | Existenz/Grösse/Zeit | `executeTransfer`, Verifikation |
| `upload`, `download` | Übertragen (1-MB-Puffer) | Engines |
| `move` | Umbenennen/Verschieben (`DELETE`+`READ`, `rename(to, false)`) | Papierkorb, Wiederherstellung |
| `ensureDir` | Ordnerkette anlegen; verträgt Parallelität (ignoriert Fehler, wenn der Ordner inzwischen existiert) | Upload, Papierkorb |
| `delete`, `deleteDir` | Datei bzw. Ordner **rekursiv** endgültig löschen | Verifikationsfehler (Foto), Papierkorb leeren |
| `partialHash`, `levelHash`, `contentHash` | Hashes durch Lesen von Bereichen | Verifikation, `sameContent`, Duplikatsuche |
| `listShares` | Freigaben über `srvsvc` auflisten | Profilauswahl (nicht Teil des Sync-Laufs) |
| `close()` | Share, Session, Verbindung, Client schliessen (je mit eigenem try/catch) | `finally` in Engines/Workern |

`SmbSession.probePc(host)` (seit 0.26.0) handelt für die PC-Suche aus und liest die PC-Kennung, seit 0.30.0 in jeder Suche auch Rechnernamen und Windows-Merkmal; ohne Anmeldung und ohne Zugangsdaten (Abschnitt 6.0, DEC-309, DEC-338).

### 10.2 Verbindungsaufbau und Authentifizierung

> **Stand 0.21.1:** `SessionGuard` prüft die Antworten je Verbindung (DEC-292); Gast/anonym wird abgelehnt (`SessionPolicy`, DEC-283); die automatische Stufe «Erforderlich» steuert `EncryptionAuto` (Prefs `enc_auto`); Signier-Merker `SigningStatus` (Prefs `sign_status`).

`SmbSession.open` : `SmbConfig` über die gemeinsame Fabrik `smbConfigFor` (verwendet von `open`, `checkPc` und der Freigabenliste) mit Timeout 60 s, Socket-Timeout 90 s, `multiProtocolNegotiate = true`; `client.connect(host)`; `AuthenticationContext(user, password, domain|null)` mit dem **entschlüsselten** Passwort (`CredentialCrypto`, Android-Keystore); `connectShare(share) as? DiskShare`. Bei jedem Fehler werden `connection` und `client` geschlossen und die Ausnahme weitergeworfen. Verschlüsselung je Profil (`smbEncryption`, seit 0.15.0, DEC-222): «Aus» = wie bisher (`withEncryptData(false)`); «Wenn möglich» (Standard, auch für bestehende Profile) = `withEncryptData(true)`: smbj verschlüsselt automatisch (AES-128-GCM/CCM), sobald der Server SMB3-Verschlüsselung kann, sonst läuft die Verbindung unverschlüsselt weiter; «Erforderlich» = zusätzlich nur Dialekte SMB 3.1.1/3.0.2/3.0 und Pflichtprüfung in `PcLogin` **vor** `authenticate()` (ohne ausgehandelte Verschlüsselung Abbruch ohne Senden der Zugangsdaten, `SmbEncryptionUnavailableException`) und nach der Anmeldung (Sitzung muss einen Verschlüsselungsschlüssel haben). «Verbindung testen» zeigt Dialekt und Verschlüsselungsstatus (`SmbSession.testDetailed`). Es gibt keinen Zertifikatsschalter (SMB3 über TCP nutzt keine Zertifikate, smbj unterstützt kein SMB über QUIC). *(Zur Signierung gilt seit 0.25.12 der Punkt weiter unten; die folgende Aussage, Signieren werde nicht verlangt, beschreibt den früheren Stand.)* **Ist-Stand smbj (Bytecode-Prüfung von 0.13.0, Architecture SYNC-20261110-126; seit 0.24.8 smbj 0.14.0 mit BouncyCastle 1.87, DEC-307: `SmbConfig.isSigningEnabled` standardmässig an, von `smbConfigFor` in allen Stufen nicht abgeschaltet, der Handlerkette-Aufbau unverändert):** Signieren wird nicht verlangt (`withSigningRequired(false)`), Dialekte 3.1.1, 3.0.2, 3.0, 2.1, 2.0.2, nur NTLMv2/SPNEGO, Pre-Auth-Integrity für 3.1.1, **keine** `FSCTL_VALIDATE_NEGOTIATE_INFO`-Prüfung für 3.0.x, nur TCP (keine Zertifikate, kein QUIC); Sicherheitsanbieter BouncyCastle. Offen/nicht entschieden: Signieren erzwingen, Sicherheitsanbieter (Risiken R-SMB2 bis R-SMB5, Abschnitt 17).

**Antwortprüfung oberhalb von smbj (seit 0.19.4, DEC-292; Befunde Architecture SYNC-20261115-360, Bytecode-Prüfung von smbj 0.13.0):**
- *Signierpflicht:* Verlangt die Sitzung die Signierung (`withSigningRequired` oder der Server verlangt sie), verwirft smbj unsignierte und falsch signierte Antworten; ausgenommen sind Zwischenantworten und Oplock-Breaks.
- *Rückfall bei nicht signierendem Server (0.25.13, SYNC-20261122-561/-564):* Bei einem neuen Profil (kein Signier-Merker) erkennt LeoSync einen Server ohne Signierung (z. B. Samba) sofort am Signatur-Flag der letzten SESSION_SETUP-Antwort (`SessionGuard.setupResponseSigned`, `SigningPolicy.serverNotSigning`, aufgerufen in `SmbSession.authenticate()`) statt am Fehlertext und baut die Verbindung ohne Signierpflicht auf (vorher 60 s Wartezeit und falsche Meldung). Mit gespeichertem Merker bleibt es bei der Ablehnung ohne Wartezeit; seit 0.25.14 zeigt der Verlauf dafür den Hinweis «PC signiert nicht mehr». Tests laut Development: `SigningFallbackTest` 12, `PacketPolicyTest` 14, `ErrorsTest` 13, `ErrorAdviceTest` 3, `ProblemsTest` 25, alle grün. Die zugrunde liegende Signierpflicht ab der ersten Verbindung steht im nächsten Punkt.
- *Signierung ab der ersten Verbindung (0.25.12, DEC-315; `SigningPolicy`, `SmbSession.open` im Code gelesen):* Ist ein Benutzername eingetragen, verlangt LeoSync die Signierung von sich aus (`requireSigning`), unabhängig vom Merker und von der Verschlüsselungsstufe; der Gastzugang bleibt unverändert. Der Merker (`SigningStatus`) entsteht nach gelungener Anmeldung und TREE_CONNECT, wenn die Sitzung unverschlüsselt, weder Gast noch anonym und signiert ist und die Stufe nicht «Erforderlich» lautet. **Rückfall** ohne Signierpflicht: genau einmal im selben Aufruf, nur ohne Merker und nur bei `SmbSigningUnsupportedException` (`openWithFallback`); der Verlauf warnt je Profil einmal (`eng_sign_fallback`, `fallbackWarningDue`), und die nächste Verbindung versucht die Signierung erneut. **Mit Merker kein Rückfall** (fail closed). Grenze: Beim ersten Kontakt kann ein Angreifer den Rückfall erzwingen. In 0.25.12 griff der Rückfall gegen einen nicht signierenden Server noch nicht (SYNC-20261122-560), behoben in 0.25.13. Geprüft (QA, Emulator): Windows-Freigabe mit Signierpflicht und lokaler Testserver (SMB 2.0.2, Signierung an und aus); Samba, NAS und Windows ohne Signierpflicht sind nicht geprüft.
- *Dateifehler im Verlauf (0.25.13/0.25.14):* Bei vollem Speicher am PC und fehlenden Schreibrechten zeigt die Verlaufszeile je Datei eine verständliche Meldung mit Handlungsempfehlung (`Errors.fileError`, `LogScreen.errorAdviceRes`); seit 0.25.14 als Msg-Kennung (`fileErrorMsg`/`fileErrorId`, DE/EN, folgt dem Sprachwechsel) in `SyncEngine.kt` und `MirrorEngine.kt`.
- *SESSION_SETUP:* smbj prüft diese Antworten nicht. Den Nachweis, dass der Server das Passwort kennt, liefert erst die erste geschützte Antwort danach (TREE_CONNECT).
- *Verschlüsselte Sitzungen:* smbj setzt bei gesetztem Serverflag `ENCRYPT_DATA` die Signierpflicht auf false und nimmt Klartext-Antworten an. LeoSync weist sie mit einem eigenen Wrapper vor der Handlerkette ab (`smb/SessionGuard.kt`: `PacketPolicy`, `SessionGuard`, `SigningPolicy`, `SigningStatus`; Zugriff per Reflection auf `Connection.packetHandlerChain`, Registrierung nach der Anmeldung): In verschlüsselt ausgehandelten Sitzungen ist eine Klartext-Antwort unzulässig, die Verbindung wird getrennt, der Lauf endet als Fehler (fail-closed); bei Stufe «Erforderlich» ohne einsetzbaren Handler wird die Anmeldung abgelehnt wie bei «Verschlüsselung nicht verfügbar». Der Verschlüsselungsstatus wird erst nach erfolgreichem TREE_CONNECT geschrieben.
- *B11b (Signierung merken):* Hat ein Server ohne Verschlüsselung einmal signiert (kein Gast, nicht anonym, Stufe «Wenn möglich» oder «Aus»), verlangt LeoSync künftig die Signierung (`withSigningRequired`; seit 0.25.12 entsteht der Merker auch, wenn nur LeoSync sie verlangt hat); wird sie später abgelehnt, erscheint die Karte «Signierung nicht mehr verfügbar» mit «Ohne Signierung erlauben» (Zurücksetzen nur durch bewusste Benutzeraktion, wie bei der Verschlüsselung, B4).
- *Restrisiko:* Sitzungen ohne Verschlüsselung und ohne Signierung bleiben protokollbedingt fälschbar. smbj: im Projekt seit 0.24.8 0.14.0 (vorher 0.13.0); smbj 0.15.0 ist bewusst nicht übernommen (Verzeichnis-Leases standardmässig an, offene smbj-Meldung 914 mit unvollständigen Listen und `STATUS_FILE_CLOSED`, `withDirectoryLeasingEnabled(false)` wirkt nicht, neuer Handler `SMB2LeaseBreakPacketHandler`; DEC-307). Bei einem späteren Wechsel zuerst diese Punkte prüfen.
- *Hinweis:* Die Vorabklärung in -360 («smbj verwirft unsignierte Antworten nicht») ist für reine Signier-Sitzungen widerlegt und gilt nicht.

**Pause nach Fehlanmeldung (seit 0.24.6, DEC-306, SYNC-20261120-517):** `LoginPause` (Prefs `login_pause`, Schlüssel SHA-256 von PC|Benutzer|Domäne, Wert Zeitpunkt des letzten Fehlversuchs, nicht in der Sicherung) sitzt zentral in `smb/PcLogin.connect` (`SmbSession.loginPause`, `pcAccess` der Engines, Standard `AUTO`). Auslöser ist eine **serverseitig abgelehnte Anmeldung** (falsches oder fehlendes Passwort, gesperrtes Konto; eine Gastsitzung gilt als Fehlversuch). Danach sendet LeoSync im Hintergrund höchstens einmal in 24 Stunden Zugangsdaten je PC und Konto, unabhängig von der Zahl der Profile und der Auslöser. Der Lauf prüft die Pause **vor** der Erreichbarkeit (3.1 Schritt 6); innerhalb eines Laufs sperrt sie weitere Versuche desselben Kontos, und die Worker brechen bei abgelehnter Anmeldung ab. Benutzeraktionen (Start von Hand, «Erneut versuchen», «Verbindung testen», neu gespeicherte Zugangsdaten) versuchen es sofort; ein Fehlschlag von «Verbindung testen» im Profil-Editor setzt die Pause für das Konto bewusst mit (Benutzerentscheid 2026-11-20). Benachrichtigung nur beim ersten Fehlschlag. Die übrigen Profile desselben Kontos zeigen «Anmeldung fehlgeschlagen».

### 10.3 Fehlerbehandlung, Abbrüche, Wiederverbindung

> **Stand 0.21.1:** `CredentialUnreadableException` und `CredentialUnavailableException` werden vor der Anmeldung geworfen (Keystore-Passwort nicht lesbar bzw. nicht verfügbar, 0.17.5).

- **Klassifikation:** `isNetworkError(e)` (`sync/Errors.kt`) – `SocketException`, `SocketTimeoutException`, `UnknownHostException`, `EOFException`, Klassennamen mit `TransportException`, Meldungen „already been closed“ / „not connected“, bis Tiefe 8. Alles andere ist ein Datei-/Logikfehler (`failed`).
- **Wiederverbindung:** `SmbSession` verbindet **nie** selbst neu. Die Aufrufer tun es:
  - Foto-Produzent (`producerSmb`) und alle Worker prüfen vor Gebrauch `isAlive()` und öffnen bei Bedarf neu (Windows trennt unbenutzte Verbindungen nach ca. 15 min).
  - Bei einem Netzwerkfehler in einer Datei: Verbindung schliessen, **ein** Wiederholungsversuch nach 2 s mit neuer Verbindung (Upload/Download setzt an der Abbruchstelle fort); beim zweiten Fehler wird der **ganze Lauf** unterbrochen (`INTERRUPTED`). Wiederholungsentscheidung bei bereits verschobenem Ziel: Abschnitt 6.6.
  - Phase A der Ordner-Engine und `purgeTrash` nutzen die **Hauptverbindung** ohne `isAlive()`-Prüfung; ein Netzwerkfehler dort unterbricht den Lauf sofort ohne Wiederholungsversuch.
- **Berechtigungs-/Anmeldefehler** (`STATUS_LOGON_FAILURE`, `STATUS_ACCESS_DENIED` …) sind keine Netzwerkfehler: Lauf endet als `FAILED` mit verständlicher Meldung (`friendlyError`), bzw. bei Dateien als Dateifehler.
- Seit 0.29.5: Fehlt das Schreibrecht auf dem Zielordner selbst, hält der Lauf mit einer Meldung an, statt jede Datei einzeln zu melden (siehe Abschnitt 20, «Halt ohne Schreibrecht»).
- **Ressourcenfreigabe:** siehe `close()`-Aufrufe; Worker schliessen ihre Sitzung im `finally`; der Hauptlauf `smb?.close()` im `finally` von `run`/`runInner`.

### 10.4 Lokale Gegenstelle `LocalTree`

Alle Handy-Zugriffe laufen über `DocumentsContract`/`ContentResolver` mit einer dauerhaften Baum-Berechtigung. Ordner-IDs werden pro Lauf in einer `ConcurrentHashMap` gecacht (`dirIds`, Kleinbuchstaben-Schlüssel); `ensureDir` ist `@Synchronized`. Wichtig für die Engine: Listen liefern `LocalEntry(docId, name, size, modified, isDir)`; fehlende Berechtigung wird vor dem Lauf geprüft, ein Verlust während des Laufs führt zu einer Ausnahme der jeweiligen Operation.

---

## 11. Nebenläufigkeit und Hintergrundverarbeitung

### 11.1 Ebenen der Koordination

| Ebene | Mechanismus | Zweck |
|---|---|---|
| WorkManager (Einreihen) | eindeutige Aufträge je Art: `sync-auto` (`KEEP`), `sync-manual` (`KEEP`), `sync-followup`, `sync-share-retry`, `sync-resume` (`REPLACE`/`APPEND_OR_REPLACE`), `trigger-content`, `trigger-safety`, `trigger-remote-poll`, `pause-end` | verhindert Mehrfach-Einträge derselben Art |
| Exklusivlauf (seit 0.24.1) | `ExclusiveRun` mit `SyncGate` als Exklusivsperre | Profil löschen, «Ersetzen» (Import) und «Sync-Stand zurücksetzen» laufen nur bei freiem Gate; während eines Syncs wird das endgültige Löschen aufgeschoben (`PendingProfileDelete` `deferred`/`hiddenIds`, Profil bleibt ausgeblendet), «Ersetzen» und «Zurücksetzen» werden mit Hinweis abgelehnt (`sync_running_try_later`); der Worker schliesst aufgeschobene Profile aus, und währenddessen startet kein neuer Lauf |
| Sync-Sperre | `SyncGate` (prozessweit, seit 0.15.0; vorher `SyncWorker.mutex` mit `tryLock`): Sperre und persistenter Nachlauf-Merker (`GlobalSettings.deferredStart`, `commit`) unter einer gemeinsamen kurzen `synchronized`-Sperre | höchstens **ein** Lauf in der ganzen App; ein währenddessen verworfener Start wird genau einmal nachgeholt |
| `MirrorLock` | `Mutex` um `MirrorEngine.run` (echt) | Handeingriffe (Papierkorb leeren, endgültig löschen, Speicher freigeben Ordner) warten auf den Lauf |
| Pro Foto-Lauf | `Shared.nameLock` (Mutex), `reserved`, `listings`, atomare Zähler, `Channel(32)` | eindeutige Zielnamen bei parallelen Uploads |
| Pro Ordner-Lauf | `ConcurrentLinkedQueue`, atomare Zähler, geteiltes `Shared.budget`, `stop`-Flag | parallele Übertragungen |

### 11.2 Verhalten und Grenzen

> **Stand 0.21.1:** `PauseService` begrenzt sich ab Android 15 selbst auf 30 Minuten (`PausePolicy`, DEC-294); der Wächter `sync-run-guard` (10 min) setzt nach einem Prozess-Kill fort (DEC-297); Fortschritt ohne Vordergrund wird höchstens alle 5 s aktualisiert. Wo unten «Mutex» für den Worker steht, gilt `SyncGate`.

- **Parallelität:** `parallelUploads` 1–4 (Standard 3) Worker mit **je eigener** SMB-Verbindung; Profile laufen **nacheinander**.
- **Gleichzeitige Läufe:** durch `SyncGate` ausgeschlossen. `WORK_AUTO` und `WORK_MANUAL` sind verschiedene Auftragsnamen und könnten sich überschneiden; der zweite Worker beendet sich sofort (Ausgabe `deferred = true`) und hinterlässt einen Nachlauf-Merker.
- **Nachlauf (seit 0.15.0, DEC-221):** Der Inhaber der Sperre prüft nach der Freigabe den Merker und reiht genau einen Nachlauf ein (`SyncScheduler.enqueueDeferred`, Namen `sync-deferred` und `sync-deferred-manual`, `APPEND_OR_REPLACE`, Auslöser «nachgeholt»); manuell bleibt manuell. Keine Schleife: ein weiterer Nachlauf entsteht nur, wenn während seiner Laufzeit erneut ein Start verworfen wurde. `SyncScheduler.setupAll` holt einen Merker nach Prozess-Kill nach. «Pausieren» und «Abbrechen» (`cancelAll`) verwerfen den Merker. Schnittstelle für die Oberfläche: `enqueueManual`/`enqueueAuto` liefern `StartResult`, `deferredState()` als StateFlow.

> **[RISIKO] R-N1 (bis 0.14.7; seit 0.15.0 durch den Nachlauf behoben, DEC-221):** Wurde ein Start gestartet, während ein Lauf aktiv war, beendete sich der Worker sofort mit `success` und tat **nichts**; die Anfrage wurde nicht gemerkt. Das betraf alle fünf Sync-Namen (`sync-auto`, `sync-manual`, `sync-followup`, `sync-share-retry`, `sync-resume`). Die Oberfläche zeigte nichts an (Home wertet nur RUNNING/ENQUEUED). Daten gingen nicht verloren (Entscheidungen, Konfliktwahl, Wiederherstellungs-Vormerkungen und Guard-Freigaben sind vorher in DB/`GuardStore` persistiert), verloren ging nur die Wirkung von `manual` (u. a. Erststart neuer Profile, Umgehung von WLAN-Regel und Wartezeit). Aufgefangen wurde sie durch WLAN-Ereignis, Medien-Trigger, Poll oder das Sicherheitsnetz (6 h, wird nach jedem Lauf neu gesetzt) – **nicht** bei „Für immer pausiert“ (Sicherheitsnetz aus).

- **Simulation** läuft ausserhalb von Worker-Mutex und `MirrorLock`; sie liest, schreibt aber `SyncRun`/Cache-Daten (z. B. `media_info`-Einträge werden nur bei `!dryRun` aktualisiert).
- **Abbrüche:** `CancellationException` wird in beiden Engines gefangen, in `withContext(NonCancellable)` mit Status `INTERRUPTED` (Android hat gestoppt, mit Grund) oder `CANCELLED` (Benutzer) abgeschlossen und **erneut geworfen**. Übertragungsschleifen rufen `ensureActive()` pro 1-MB-Block und pro Datei. Temp-Dateien bleiben liegen (Fortsetzen).
- **Stopp durch Android** (`isStopped` ≠ `STOP_REASON_CANCELLED_BY_APP`): `markInterrupted()` setzt `resumeOnWifi`, plant `enqueueResume` und zeigt „Pausiert“ (`PauseService`). **Ab Android 15 (API 35, seit 0.19.10, DEC-294)** beendet sich der Dienst nach 30 Minuten selbst (gemeinsame Routine `endPause()`: Vordergrund entfernen, normale «Pausiert»-Benachrichtigung, `stopSelf`; die Grenze zählt ab dem ersten Start, `PausePolicy.limitMillis`); ein Fortsetzen-Lauf im falschen WLAN startet ihn nicht neu (`PausePolicy.mayStart`, Start nur aus `SyncWorker.markInterrupted`). Android ≤ 14 unverändert.
- **Ressourcen:** `TransferLocks` (WLAN `FULL_HIGH_PERF` + `FULL_LOW_LATENCY`, Teil-Wakelock, Obergrenze 4 h), Vordergrunddienst, Speicherbudget für Downloads, `parallelUploads ≤ 4`, 1-MB-Puffer je Verbindung, `Channel`-Kapazität 32 für Foto-Jobs.
- **Race Conditions im Ordner-Lauf:**
  - *Zeitfenster* zwischen Einlesen (Schritt 7/8) und Ausführung: dateibezogene Prüfung `unchanged(...)` vor `UPLOAD` (PC) und `DOWNLOAD` (Handy); nicht bei `TRASH_*`, `RECORD`, `DROP`, `KEEP_BOTH`.
  - *Handy-Seite beim Upload:* es wird **nicht** erneut geprüft, ob sich die Handy-Datei während des Lesens ändert; eine Änderung würde beim nächsten Lauf (Zustand ≠ `S`) erneut hochgeladen.
  - *TOCTOU* PC: zwischen `unchanged(...)` und `rename(replace)` kann sich die PC-Datei ändern. Mit `trashOther` wird die dann vorhandene Datei zuerst in den Papierkorb verschoben (kein Verlust); ohne Versionsschutz überschreibt `rename(replace)` direkt **[RISIKO]** gering.
  - *Gleiche Datei in zwei Läufen:* durch Mutex ausgeschlossen. Simulation während eines Echtlaufs liest und kann inkonsistente Vorschauen zeigen (kein Schaden).

### 11.3 Inkonsistente Zustände

- `closeDanglingRuns()` räumt nur Lauf-Datensätze auf. Datei-Zustände werden über Hilfsdateien (`.leotmp`, `.leoold`) und die Neuplanung eines jeden Laufs geglättet.
- Die Aufrufstelle `dao.closeDanglingRuns()` ist nur sicher, weil sie unter dem Worker-Mutex steht; Simulationen sind per `dryRun = 0` ausgeschlossen.

---

## 12. Fehlerbehandlung und Wiederanlauf

### 12.1 Klassifikation

| Fehlerklasse | Beispiele | Reaktion | Kategorie |
|---|---|---|---|
| **Netzwerk** | WLAN weg, PC im Ruhezustand, Leerlauf-Trennung, Timeout | ein Wiederholungsversuch pro Datei (2 s), danach `INTERRUPTED`, kein Dateifehler; Folgeauftrag (2 min bei bestehendem WLAN mitten im Lauf, 30 min bei nicht erreichbarem PC, sofort beim Wiederverbinden bei WLAN-Verlust; ausserhalb des WLAN jeweils 2 h) | automatisch + erneuter Versuch |
| **Verbindung beim Start** | `isReachable` scheitert | im WLAN bis 5 Versuche über ca. 1 min, danach 30-min-Wartezeit; ausserhalb des WLAN 2 Versuche, danach 2 h | automatisch |
| **Anmeldung/Rechte** | `STATUS_LOGON_FAILURE`, `STATUS_ACCESS_DENIED` | Lauf `FAILED`, Fehlertext, Benachrichtigung | **Benutzereingriff** |
| **Dateifehler** | Name ungültig, Datei gesperrt, PC-Platte voll (`STATUS_DISK_FULL`), Handy-Speicher | `failed`++ , Log `E`, Lauf läuft weiter, Status `PARTIAL`; Datei hat keinen Stand und wird im nächsten Lauf erneut versucht | erneuter Versuch (ggf. Benutzer) |
| **Speichermangel Download** | Budget (frei − 300 MB) überschritten | Datei übersprungen, `spaceShortage`, `PARTIAL`, Benachrichtigung | Benutzer (Platz schaffen) |
| **Prüffehler Foto** | Grösse/Hash verschieden | Zieldatei löschen, `failed`, kein DB-Eintrag | erneuter Versuch |
| **Geändert während des Laufs** | Zieldatei verändert | `skipChanged`, Log `W` (kein `failed`) | automatisch im nächsten Lauf |
| **Schutzbremse** | fehlender Ordner, Massenlöschung, **Massenersetzung (seit 0.24.0)**, falscher Ordner | Status `WAITING`, Profil ruht bis zur Entscheidung | **Benutzereingriff** |
| **Fehlende Berechtigung SAF** | Baumrecht entzogen | `LocalFolderException` (seit 0.29.12), `FAILED` | Benutzer (Ordner neu wählen) |
| **Ordner-Entscheidung Fotos** | umbenannte Monatsordner | Datei wartet (`PendingDecision`), Benachrichtigung | Benutzer |
| **App-Absturz / Prozess beendet** | Hersteller-Killer, Update | `closeDanglingRuns` markiert `INTERRUPTED`; Temp-Dateien bleiben; Wiederaufnahme durch nächsten Auslöser | automatisch |
| **Datenbankfehler** | Room-Ausnahme | wird wie jede andere Ausnahme behandelt (`FAILED` mit `shortError`); keine Sonderbehandlung | Benutzer / Entwickler |
| **Fehlende DB-Migration** | Schemaversion ohne Migration | **absichtlich Absturz** statt stiller Datenlöschung (`AppDatabase`: kein `fallbackToDestructiveMigration`) | Entwickler |

`isNetworkError` wird auch in der Produzentenphase (Foto-Analyse mit Ordnerliste) angewendet: dort bricht ein Netzwerkfehler den gesamten Lauf ab, jeder andere Fehler zählt als Analysefehler der Datei.

### 12.2 Wiederaufnahme

| Mechanismus | Wirkung |
|---|---|
| Neuplanung je Lauf | Eine Ordner-Datei ohne Stand wird erneut übertragen; eine Foto-Datei ohne Zeile in `synced_files` ebenso |
| `.leotmp` (PC und Handy) | Fortsetzen ab Abbruchstelle (Upload mit Hash-Pflicht, Download mit Zeit-/Grössenheuristik) |
| `.leoold` bzw. `.s2pold` (Handy) | beim nächsten `listRecursive(recover = true)`: Zurückbenennen bzw. Papierkorb (6.3) |
| `resumeOnWifi` + `enqueueResume` + Receiver | Fortsetzen nach WLAN-Verlust; nach 24 h Aufgabe |
| `shareRetryAt` + `enqueueShareRetry` | 30-min-Wiederholung bei unerreichbarem PC |
| `pending_restores`, `PurgeStore` | Handeingriffe warten auf den nächsten Lauf mit erreichbarem PC |
| `GuardStore` | Entscheidungen überleben Neustart (SharedPreferences) |
| Sicherheitsnetz 6 h | Fängt verlorene Auslöser |

### 12.3 Fehlerprotokollierung

Tabellen `sync_runs` (Status, Zähler, Nachricht) und `log_entries` (Ebenen `I`, `W`, `E`); im Dry-Run keine Logeinträge. Aufbewahrung Logs 30 Tage, Läufe 90 Tage. `shortError` (innerste Ursache), `friendlyError` (bekannte `STATUS_*` und Netzwerkklassen → übersetzte Meldung mit nächstem Schritt). Absturzprotokoll separat (`diag/CrashReporter.kt`, nicht Teil der Engine).

### 12.4 Garantien

**Die Implementierung bietet:**
- *Keine unvollständige Zieldatei unter dem Zielnamen:* Temp + Umbenennen auf PC und Handy.
- *Keine Fortschreibung des Stands ohne abgeschlossene Dateioperation* (Ordner) bzw. ohne Verifikation (Foto).
- *Papierkorb vor Überschreiben* in allen Fällen mit `trashOther` und bei jeder Löschung durch den Sync.
- *Selbstheilung durch Neuplanung:* jeder Lauf berechnet aus Ist-Zustand + `S` neu; Wiederholungen sind idempotent.
- *Konvergenz (best effort):* wiederholte Läufe ohne Eingriffe führen beide Seiten zusammen.

**Die Implementierung bietet nicht:**
- *Transaktionale Atomarität* zwischen Dateisystem, SMB und Room (kein `@Transaction`/`withTransaction` im Sync-Pfad, nur im Backup-Import). Zwischenzustände nach Prozessabbruch werden durch die Neuplanung korrigiert, nicht durch Rollback. (Ausnahme: `rollbackRestore` bei Wiederherstellungsfehlern, ohne Prozessabbruch.)
- *Erkennung von Umbenennen/Verschieben, von Löschen-gegen-Ändern und von Inhaltsbeschädigung nach Übertragung in der Ordner-Engine.*
- *Exactly-once* oder garantierte Reihenfolge der Dateien.
- *Cross-Profil-Koordination* bei überlappenden Ordnern (nur Warnung bei der Eingabe).

---

## 13. Datenbank und Synchronisationszustand

Schema, Spalten, Migrationen → `DATA-MODEL.md`. Hier nur die Nutzung durch die Engines.

### 13.1 Vor dem Lauf geladen

| Daten | Engine | Quelle |
|---|---|---|
| Profil | beide | Parameter des Konstruktors (Objekt zum Aufrufzeitpunkt, kein erneutes Lesen) |
| `synced_files` (kompakt: `sourceKey`, `size`, `dateModified`) | Foto | `dao.syncedLite` |
| `media_info` | Foto | `dao.mediaInfo(sourceKey)` je Datei |
| `folder_mappings` | Foto | `dao.mapping` im `TargetResolver` |
| `mirror_state` | Ordner | `dao.mirrorStates` (Map über `relPath`) |
| `mirror_conflicts` | Ordner | `dao.conflicts(profileId)` |
| `pending_restores` | Ordner | `dao.pendingRestores(profileId)` |
| Nicht-DB-Zustand | Ordner | `GuardStore` (`guard`), `PurgeStore` (`purge`), `RestoreFailures` (`restore`), `GlobalSettings` |

### 13.2 Während und nach dem Lauf geschrieben

| Zeitpunkt | Schreibvorgang |
|---|---|
| Laufstart | `insertRun` (RUNNING) |
| Foto: jede erfolgreiche/erkannte Datei | `upsertSynced` **nach** Verifikation bzw. bei erkanntem Duplikat |
| Foto: Analyse | `upsertMediaInfo` |
| Foto: Ende des Produzenten | `deleteDecisionsOfProfile` zu Beginn, `upsertDecision` für offene Gruppen am Ende |
| Ordner: Phase A | `deleteMirrorState` (TRASH/DROP), `upsertMirrorState` (RECORD), `upsertConflict` |
| Ordner: Phase B | `deleteMirrorState` vor dem Papierkorb-Schritt, `upsertMirrorState` nach erfolgreicher Übertragung |
| Ordner: Planung | `deleteConflict` (erledigte) – vor der Ausführung |
| Lauf-Ende | `updateRun` mit Status/Zählern (`finish`) |
| Log | `insertLog` pro Ereignis (nicht Dry-Run) |

### 13.3 Abhängigkeiten zwischen Datenbank und Dateioperationen

- **Reihenfolge Datei → DB:** Der Stand wird **nach** der Dateioperation geschrieben (Upload/Download/Verifikation). Folge: Stürzt der Prozess nach der Dateioperation und vor dem `upsert` ab, gilt die Datei im nächsten Lauf als geändert/neu und wird erneut gesichtet. Das ist sicher, kostet aber Übertragung bzw. Hashing.
- **Reihenfolge DB → Datei bei Gefahr:** Vor einer überschreibenden Übertragung wird der Stand **zuerst gelöscht** (`executeTransfer`, `KEEP_BOTH`, `runRestores`). Ein Abbruch danach macht die Datei zu „neu“ statt zu „gelöscht“.
- **Keine Transaktionen:** jede DAO-Operation ist für sich atomar. Es gibt keinen Mechanismus, der Stand und Datei zusammen bindet.
- **Zustandswiederherstellung:** nach Abbruch nur über Neuplanung und die Resteinträge (Temp-Dateien, `pending_*`, SharedPreferences). `closeDanglingRuns` erzeugt dafür einen sauberen Verlaufseintrag.
- **Zustand ausserhalb der DB:** `GuardStore.set(...)` und die Einmal-Freigaben (`allowDelete_*`, `keepFiles_*`) nutzen `SharedPreferences.apply()` (asynchron). Dass diese Werte einen sofortigen Prozess-Kill überleben, ist nicht garantiert **[OFFEN]**; die Entscheidung wäre dann erneut zu treffen, die Schutzbremse greift erneut (sicher).
- **Backup/Import:** `BackupManager` setzt Sync-Stände im Import in `db.withTransaction`; importierte Ordner-Profile warten auf den ersten Start und eine Stichprobe (DEC-135).

---

## 14. Kritische Invarianten und Schutzmechanismen

Legende: **[IMPL]** vorhanden, **[RISIKO]** vorhanden mit Lücke, **[FEHLT]** nicht vorhanden, **[OFFEN]** nicht nachweisbar.

| # | Invariante | Technische Bedeutung | Komponenten | Absicherung im Code | Status |
|---|---|---|---|---|---|
| I-01 | Zieldatei erscheint nie unvollständig unter ihrem Namen | Upload/Download in `.leotmp`, danach Umbenennen | `SmbSession.upload`, `LocalTree.writeFileResumable/replaceWith` | `TEMP_SUFFIX`, `rename`, Grössenprüfung (`offset != size`, `written != expectedSize`) | **[IMPL]** |
| I-02 | Alte Handy-Version geht beim Ersetzen nie verloren | `.leoold`-Wechsel | `LocalTree.replaceWith`, `listRecursive(recover)` | alte → `.leoold`; bei Fehler zurück; Absturz-Recovery; überholte alte Version in den Papierkorb (0.25.9) | **[IMPL]** |
| I-03 | Keine Fortschreibung des Stands ohne Erfolg | `mirror_state`/`synced_files` bilden nur Abgeschlossenes ab | `MirrorEngine.record`, `SyncEngine.record` | `record` nur nach `upload`/`download`/Verifikation; nicht bei `skipChanged`/Fehler | **[IMPL]** |
| I-04 | Fotos gelten nur nach Prüfung als gesichert | `verified`/`WANTED` hängen an Verifikation | `SyncEngine.transfer`, `Profile.verify()` | Grösse + Hash nach Stufe; bei Fehler Zieldatei löschen (best-effort, R-I4; ein Fehler wird seit 0.15.0 im Verlauf gemeldet), kein `record`; Löschen erzwingt ≥ „Mittel“ (auch bei „bereits vorhanden“ seit 0.15.0, `PresenceCheck`) | **[IMPL]**, Rest R-I4 (best-effort) |
| I-05 | Eine Überschreibung hinterlässt eine wiederherstellbare Vorversion | `trashOther` | `MirrorEngine.plan/executeTransfer/trashRemote`, `LocalTree.moveToTrash` | `trashOther = true` bei beidseitiger Änderung/Erstabgleich; bei einseitiger nur mit `keepVersions` | **[RISIKO]** (`keepVersions = false`) |
| I-06 | Fehlschlag einer Überschreibung wird nie als Löschung gewertet | Stand vor der Operation entfernen | `executeTransfer`, `KEEP_BOTH`, `runRestores` | `deleteMirrorState` vor `trashRemote/moveToTrash` | **[IMPL]** (DEC-133) |
| I-07 | Nichts wird überschrieben, was sich seit dem Einlesen geändert hat | Prüfung der Gegenseite vor dem Schreiben | `executeTransfer`, `unchanged`, `writeFileResumable(expectNew)` | Vergleich `size` + `modified`; `ChangedDuringRunException` | **[RISIKO]** nicht bei `KEEP_BOTH`, `TRASH_*`; kleines TOCTOU-Fenster |
| I-08 | Kein Löschen grosser Mengen ohne Rückfrage | `GuardPolicy` | `MirrorGuard.kt`, `MirrorEngine.runInner` | > `massDeletePercent` (Standard 20 %), ≥ 100 Löschungen, Unterordner > 5 Dateien weg, kleine Profile nur bei „alles“ | **[IMPL]**, gezählt werden nur `TRASH_*` (nicht `trashOther`) |
| I-09 | Fehlender Basisordner ist keine „Massenlöschung“ | beide Seiten | `runInner` | `LOCAL_MISSING`, `REMOTE_MISSING`; SAF-`children` wirft bei `null` | **[IMPL]** |
| I-10 | Falscher Ordner nach Wechsel wird erkannt | Stichprobe | `FolderCheck`, `folderMatches`, `GuardPolicy.sample/matches` | 20 Dateien + 20 Top-Ordner, ≥ 80 % gleiche Grösse | **[IMPL]** |
| I-11 | Höchstens ein Lauf gleichzeitig | `SyncGate`, `MirrorLock` | `SyncGate`, `MirrorLock` | `tryAcquireOrDefer`/`tryAcquire` mit Nachlauf-Merker; `withLock` | **[IMPL]** (R-N1 seit 0.15.0 behoben) |
| I-12 | Handeingriffe laufen nie parallel zum Ordner-Lauf | `MirrorLock` | `TrashCleaner`, `FolderFreer`, `MirrorEngine.run` | `MirrorLock.mutex.withLock` | **[IMPL]**; `SpaceFreer` (Fotos) ohne Sperre |
| I-13 | Zum Wiederherstellen vorgemerkte Versionen werden nie gelöscht | `reservedPaths/Keys` | `purgeTrash`, `TrashCleaner`, `LocalTree.purgeTrash` | `keep`-Pfade werden übersprungen | **[IMPL]** |
| I-14 | Nur Datumsordner werden automatisch gelöscht | `TrashPolicy.isExpired` | `purgeTrash`, `PurgeRule.matches` | Regex `\d{4}-\d{2}-\d{2}` und `name < cutoff` | **[IMPL]** |
| I-15 | Papierkorb und Temp-Dateien werden nie synchronisiert | Ausschluss | `FileFilter.ALWAYS_EXCLUDED`, `skipTrash` | feste Muster; seit 0.29.9 dazu die NAS-/Windows-Systemordner (`NasSystemDirs`, Abschnitt 8.5) | **[IMPL]** |
| I-16 | Fortsetzen eines Uploads nur bei passendem Quellinhalt | Hash-Pflicht | `SmbSession.upload` | `expectedHash == null ⇒ offset = 0`; Prüfung nach Fortsetzen | **[IMPL]**; seit 0.23.6 zusätzlich nur bei gleicher gespeicherter Handy-Identität (Grösse und Änderungszeit beim Start, `UploadIdentities`), kein Uhrenvergleich mehr |
| I-17 | Fortsetzen eines Downloads nur bei unverändertem PC-Original | Identität | `TransferIntegrity.mayResume`, `writeFileResumable` | (bis 0.17.3: Zeitstempelvergleich + Grössenprüfung via `TransferPlan.resumeOffset`) | **[IMPL]** seit 0.17.4: Fortsetzen nur mit gespeicherter Identität und Teil-Hash (R-T1 behoben, `TransferIntegrity`) |
| I-18 | Fotos werden vom Handy nur nach bestätigter, verifizierter Sicherung entfernt | `DeleteState`, `DeletionManager` | `DeletionManager.sweep/buildRequests` | alle abdeckenden Profile `verified`; Systemdialog ab API 30; `stillSame` | **[IMPL]**, `stillSame` nur Grösse |
| I-19 | Kein stilles Löschen der Datenbank bei fehlender Migration | Schemaschutz | `AppDatabase` | kein `fallbackToDestructiveMigration` | **[IMPL]** |
| I-20 | Eindeutige Zielnamen bei parallelen Foto-Uploads | Namenssperre | `SyncEngine.transfer`, `Shared.nameLock/reserved` | Mutex + `reserved`; Rename ohne `replace` | **[IMPL]** |
| I-21 | Löschung mit gleichzeitiger Änderung wird als Konflikt behandelt | – | – | – | **[IMPL]** seit 0.17.4 für `BOTH` mit «Löschungen übernehmen»: die Änderung der Gegenseite schlägt die Löschung (`overruledDeletion`, kein Konflikt; R-D1) |
| I-22 | Umbenennung wird nicht als Löschung + Neuanlage gewertet | – | – | – | **[IMPL]** seit 0.18.0 mit «Löschungen übernehmen» (`RenameMatcher`, R-D2) |
| I-23 | Ordner-Übertragungen werden nach dem Transfer inhaltlich geprüft | – | – | nur Grösse | **[IMPL]** seit 0.17.4: Teil-Hash beim Fortsetzen und ab 4 MiB (R-T2 behoben) |
| I-24 | Stand und Dateisystem sind transaktional gekoppelt | – | – | keine Transaktionen | **[FEHLT]**; Ersatz: Neuplanung (12.4) |
| I-25 | Entscheidungen des Benutzers überstehen Unterbrechungen | `ConflictClaim` | `mirror_conflicts`, `MirrorEngine.transferWorker` | Konfliktzeile wird erst unmittelbar vor der Übertragung der Datei beansprucht und bei Misserfolg wieder eingetragen (`restoreConflictIfAbsent`) | **[IMPL]** seit 0.23.7 (R-K2 behoben) |
| I-26 | Windows-ungültige Namen werden in der Ordner-Engine behandelt | – | – | nur Foto-Engine `FolderNames.sanitize` | **[IMPL]** seit 0.17.4: `NameRules` überspringt unzulässige Namen mit Hinweis (R-W1 entschärft) |
| I-27 | Wiederherstellung übersteht Prozessabbruch | – | `runRestores` | Rollback nur bei Ausnahmen, nicht bei Prozessabbruch | **[OFFEN]** (R-D3) |
| I-28 | Manuelle Startanfrage geht bei laufendem Sync nicht verloren | – | – | `SyncGate`: Merker, genau ein Nachlauf (E2) | **[IMPL]** seit 0.15.0 (DEC-221) |
| I-29 | Ein Laufwerkswechsel blockiert vor jeder Dateioperation | `VolumeCheck` | seit 0.29.2 `VolumeGate.openChecked` für alle Wege mit Dateioperationen oder Löschfreigabe beider Profiltypen (vorher nur `MirrorEngine`), `MirrorGuard` | Halt `VOLUME_CHANGED`, Freigabe nur durch den Benutzer (`ACCEPT_VOLUME`, gilt für das beim Anhalten gesehene Laufwerk); offene Frage sperrt alle echten Wege; seit 0.24.8 zwei Kennzeichen, ohne Aussage nie. Seit 0.29.4 Vergleich je Ebene, auch bei fehlendem Zielordner | **[IMPL]** seit 0.19.1 (DEC-284), erweitert 0.29.2 |
| I-30 | Fortsetzen nur mit gespeicherter PC-Identität | `TransferIntegrity` | `SmbSession.upload`, `LocalTree.writeFileResumable` | Identität (`download_identity`) fehlt ⇒ Neustart bei Offset 0 | **[IMPL]** seit 0.17.4 |
| I-31 | Konfliktentscheidung gilt nur für die entschiedenen Versionen | `mirror_conflicts` | `MirrorEngine` | geänderte Version ⇒ Konflikt neu geöffnet (`eng_conflict_reopened`) | **[IMPL]** seit 0.17.4 (R-K3) |
| I-32 | Umbenennen nur bei eindeutigem Paar mit Inhaltsprüfung | `RenameMatcher` | `MirrorEngine.detectRenames/executeRenames` | eindeutiges Paar, `thoroughHash` | **[IMPL]** seit 0.18.0 (nur mit «Löschungen übernehmen») |
| I-33 | Verwaiste Teildateien werden nur nach einem vollständigen Lauf und nur bei sicherer Zuordnung gelöscht | `TempCleanup` | `MirrorEngine.tidyUp`, `SyncEngine.tidyUp` | `.leotmp`/`.s2ptmp`, älter 7 Tage, nicht im Papierkorb, im Lauf nicht geplant; Wiederholungsprüfung der Änderungszeit; Fotos nur in gelisteten Ordnern und ohne WLAN-Verlust | **[IMPL]** seit 0.21.2 (DEC-300) |
| I-34 | Viele ersetzte Dateien gehen nie ohne Rückfrage durch | `GuardPolicy` (`MASS_CHANGE`) | `MirrorEngine.runInner`, `MirrorGuard` | ab 100 Ersetzungen bzw. Prozentsatz, Einmalfreigabe `allowChange_<profilId>`, unabhängig vom Versionsschutz | **[IMPL]** seit 0.24.0 (DEC-303) |
| I-35 | Fehlende oder teilweise Medienberechtigung endet nie still mit OK | `MediaAccess` | `SyncEngine.run`, `SyncWorker`, `StaleCheck` | Fehler `MEDIA_ACCESS` vor dem Scan; kein Löschstatus und kein Freigeben ohne vollen Zugriff | **[IMPL]** seit 0.23.5 |
| I-36 | Höchstens ein Anmeldeversuch je PC und Konto in 24 Stunden nach einer Ablehnung (automatisch) | `LoginPause` | `smb/PcLogin.connect`, `SmbSession` | Pause-Schlüssel SHA-256 von PC, Benutzer und Domäne; Benutzeraktionen sofort | **[IMPL]** seit 0.24.6 (DEC-306) |

---

## 15. Tests und bekannte Einschränkungen

Befehle und Struktur → `docs/TESTING.md`. Es wurden **keine Tests oder Builds ausgeführt**; die Aussagen beruhen auf dem Lesen des Testcodes (Grep im Testverzeichnis, Stand 0.17.2; Nachführung nach der Analyse Architecture SYNC-20261114-320, Auftrag -336).

### 15.1 Vorhandene Testklassen (`app/src/test`, JUnit 4; `app/src/androidTest` für Gerät/Emulator)

> **Stand 0.21.1 (Quelltext-Zählung Architecture, nicht ausgeführt):** Zusätzlich zu den unten genannten Klassen gibt es `RenameMatcherTest`, `NameRulesTest`, `TransferIntegrityTest`, `MirrorPlannerInvariantTest` (kein `@Ignore` mehr), `FakeShareInjectionTest`, `VolumeCheckTest`, `PacketPolicyTest`, `SessionPolicyTest`, `EncryptionAutoTest`, `EncryptionStatusTest`, `ProblemsTest`, `PausePolicyTest`, `InterruptMarkerTest`, `UploadVerdictTest`, `FolderChangeTest`, `MediaProbeTest`, `ProviderNamesTest`, `TrashSystemEntriesTest`; androidTest: `ConflictDaoTest`, `SchedulerWiringTest`, `EncryptionStatusForgetTest`. Seit 0.21.2 bis 0.23.0 laut Development: `TempCleanupTest`, `ProfileKeysTest`, `PaletteContrastTest`, `ColorModeTest`, `HomeCountryTest`. Zahlen und Ausführungsstand: `docs/TESTING.md`.

Es gibt **kein Mocking-Framework**, aber Fakes: `FakeShare` (implementiert `RemoteStore`) und `FakeMappings` (`MappingStore`) für Tests ohne SMB und SAF. Die Entscheidungstabelle des Ordner-Abgleichs ist als `MirrorPlanner` aus `MirrorEngine.plan` herausgelöst (SYNC-20261111-163) und direkt testbar. **Kein Unit-Test ruft** `MirrorEngine`, `SyncEngine`, `SmbSession` (ausser den reinen Funktionen), `LocalTree` (ausser reinen Teilen wie `rawPathLabel`), `DeletionManager` oder den `SyncWorker` mit echtem Lauf auf; `SyncScheduler`/`SyncWorker` werden nur in `androidTest` berührt (Grep nach diesen Klassen im Testverzeichnis).

| Testklasse | Getestete Komponente | Relevant für die Engine |
|---|---|---|
| `MirrorPlannerTest` (23) | `MirrorPlanner` (Entscheidungstabelle A–C: neu, gelöscht, `propagate`, Richtungen, Konflikt `NEWER`/`ASK`, Versionsschutz, Hash-Vermeidung, «ohne Stand wird nie gelöscht», Quelle der Wahrheit) | 3-Wege-Abgleich, Löschen |
| `MirrorGuardTest` | `GuardPolicy` (Massenlöschung, kleine Ordner, ab 100, Prozent, verschwundener Unterordner, Stichprobe, `matches`), `PartialHash.thorough` | Schutzbremse und Inhaltsvergleich |
| `DataIntegrityTest`, `FolderFreerTest` | `ContentCompare`/`PartialHash`, `PresenceCheck`, Löschfreigabe und PC-Prüfung (DEC-223), `FolderFreer` | Löschfreigabe, Speicher freigeben |
| `TransferPlanTest`, `TransferResumeTest`, `DownloadEndTest`, `UploadVerdictTest` | Fortsetzen und Reihenfolge, Entscheidung vor/bei Wiederholung einer Übertragung, Download-Abschluss, Upload-Urteil | Fortsetzen von Downloads/Uploads |
| `RestoreExecutorTest` (21; mit `FakeShare`) | `RestoreExecutor` (Erfolg beider Richtungen, Fehler in jedem Schritt mit Rollback, Netzwerkfehler, `IST_`-Tests zu Prozessabbruch und unvollständigem Rollback) | Wiederherstellung (R-D3) |
| `TrashIndexTest`, `TrashPurgeTest`, `TrashPurgeConfirmedTest`, `TrashPolicyTest`, `TrashNamesTest`, `TrashRemoteTest`, `TrashMigrationTest`, `TrashNoMediaTest`, `TrashViewRulesTest` | Papierkorb: Zuordnung, Leeren, Frist, Namen, PC-Ablage, Migration, `.nomedia`, Ansichtsregeln | Papierkorb |
| `VerifyLevelTest` | `PartialHash.levelRegions/forLevel`, `Profile.verify()` | Prüfstufen Fotos |
| `FileFilterTest`, `FolderNamesTest`, `FilenameDateParserTest`, `FreeRulesTest`, `FolderLayoutGuardTest`, `RemoteFinderTest`, `RemoteFolderNameTest`, `TargetResolverTest` (27; mit Fakes) | Filter, Foto-Namenslogik, Datum, Auswahl «Speicher freigeben», Zielordner (V1–V3) | Fotos, Zielordner |
| `ErrorsTest`, `SmbConfigTest`, `SmbSessionPureTest`, `PcLoginTest`, `PcIdentityTest`, `NetworkRulesTest` | Fehlerklassifikation, SMB-Konfiguration, reine Funktionen von `SmbSession`, PC-Anmeldung und -Erkennung, Netzregeln | SMB, Netzwerk |
| `SyncGateTest`, `SyncDecisionsTest`, `WorkerOutcomeDecisionsTest`, `SkipFollowUpTest`, `FollowUpPlanTest`, `FolderCheckTest`, `FolderChangeTest` | Sperre/Nachlauf (DEC-221), Lauf- und Ausgangsentscheidungen, Folgelauf-Fristen, Prüfintervall | Lauf-Koordination (reine Entscheidungen) |
| `ProfileOverlapTest`, `ProfileWizardTest`, `CredentialGroupsTest`, `ProfileNamesTest`, `ChangeConfirmTest`, `InterventionRegistryTest`, `RunSummaryTest`, `HomeStatusTest`, `ProfileStatusIconsTest`, `ScreenLogicTest`, `UiStateTest`, `NumberInputTest`, `EtaTest`, `MsgTest` | Profilkonfiguration, Anzeige- und Oberflächenlogik | indirekt / Anzeige |
| `BackupCodecTest`, `DiagnosticsTest`, `LocalTreeLabelTest`, `StringsParityTest`, `TestTexts`, `ConflictNameTest`, `PendingTrashedErrorTest`, `ReleaseNotesTest`, `RestoreRetryPolicyTest` | Nebenfunktionen | nicht Engine |
| `androidTest`: `MigrationTest` (7), `SyncWorkerGateTest` (3, `work-testing` 2.10.0), `ContentTriggerArmTest` (5), `CredentialCryptoInstrumentedTest` (7), `PcGuidDaoTest` (6), `MsgInstrumentedTest` (6) | Room-Migrationen, Sperr-Verhalten des Workers, Content-Trigger (`KEEP`/`REPLACE`), Keystore-Verschlüsselung, DAO, Texte | Gerät/Emulator nötig |

Die Zahlen in Klammern sind `@Test`-Zählungen laut Quelltext (Stand 0.17.2); Einzelfälle der übrigen Klassen wurden nicht erneut geprüft.

### 15.2 Szenarien-Übersicht (nur nach tatsächlichen Tests bewertet)

| Szenario | Test vorhanden? | Testdatei | Bewertung |
|---|---|---|---|
| Entscheidungstabelle (Tabellen A–C) | ja | `MirrorPlannerTest` | die reinen Entscheidungen; `plan()`-Einbindung in `runInner` ungetestet |
| Neue/geänderte/gelöschte Datei im 3-Wege-Abgleich | ja | `MirrorPlannerTest` | auf Planerebene; nicht die Ausführung |
| Beidseitige Änderung, Konflikt, `NEWER`, `KEEP_BOTH` | teilweise | `MirrorPlannerTest`, `ConflictNameTest` | Entscheidung und Namen; Konfliktzeile-Lebenszyklus nicht |
| Löschen gegen Ändern, Umbenennen | **fehlt** | – | nicht getestet (R-D1, R-D2) |
| Schutzbremse: Schwellen und Stichprobe | ja | `MirrorGuardTest` | nur die reinen Regeln; die Einbindung in `runInner` ist ungetestet |
| `GuardStore`-Zustandsübergänge (Einmal-Freigaben, `block`) | **fehlt** | – | nicht getestet (R-S1) |
| Gründlicher Inhaltsvergleich | ja | `MirrorGuardTest`, `DataIntegrityTest` | Bereiche und Änderungserkennung; nicht der Aufruf in `sameContent` |
| Resume-Entscheidung | ja | `TransferPlanTest`, `TransferResumeTest`, `DownloadEndTest`, `UploadVerdictTest` | gut für die reinen Funktionen; `SmbSession.upload`/`writeFileResumable` ungetestet |
| Upload-Hash-Pflicht beim Fortsetzen | **fehlt** | – | nicht getestet |
| Ersetzen und Recovery der alten Version (`.leoold`) | teilweise | `HelperFilesTest` (seit 0.25.9), Regeln aus `OldFileRecovery` | reine Namens- und Entscheidungsregeln; Ablauf in `LocalTree` ungetestet |
| Prüfstufen (Regionen, `verify()`) | ja | `VerifyLevelTest` | Regeln getestet; Ablauf in `transfer()` nicht |
| Foto-Namensvergabe `name_2`, Duplikatsuche | teilweise | `FolderNamesTest` | Namensfunktionen; nicht die Duplikatlogik in `transfer()` |
| `TargetResolver` | ja | `TargetResolverTest` | mit Fakes, je Vorlage V1–V3 |
| Papierkorb-Namen, Zuordnung, Auswahl, Migration | ja | `TrashIndexTest`, `TrashNamesTest`, `TrashMigrationTest` | gut |
| Papierkorb-Frist, Leeren, Schutz vorgemerkter Einträge | ja | `TrashPolicyTest`, `TrashPurgeTest`, `TrashPurgeConfirmedTest`, `TrashRemoteTest` | reine Regeln; `LocalTree.purgeTrash`/`TrashCleaner.purgeRemote` ungetestet |
| Wiederherstellung inkl. Rollback | ja | `RestoreExecutorTest` | mit `FakeShare`; Prozessabbruch nur als `IST_`-Test (Ist-Verhalten, kein Rollback) |
| Löschen nach dem Sync (`DeletionManager`) | **fehlt** | – | nicht getestet (Teilregeln in `DataIntegrityTest`) |
| Fehlerklassifikation (`isNetworkError`, `friendlyError`) | ja | `ErrorsTest` | |
| SMB-Verbindung, Wiederverbindung, Timeouts | teilweise | `SmbConfigTest`, `SmbSessionPureTest` | nur reine Funktionen; kein Test mit Verbindung |
| `SyncWorker`/`SyncScheduler`/WorkManager | teilweise | `SyncWorkerGateTest`, `ContentTriggerArmTest` (androidTest, `work-testing`) | nur Sperr-Verhalten und Content-Trigger; Receiver, `PauseService`, `TriggerWorker` nicht |
| Wiederanlauf nach Prozessabbruch | **fehlt** | – | nicht getestet |
| Room-Migrationen | ja | `MigrationTest` | Schemata und Profildaten; Sync-Tabellen nicht auf Inhalt geprüft |

### 15.3 Kritische, nicht ausreichend getestete Szenarien (Prioritäten)

1. **`plan()`-Einbindung und Ausführung** (Planer selbst ist getestet): `runInner`, Konfliktentscheidungen, `executeTransfer`, Zusammenspiel mit der Schutzbremse.
2. **Löschen gegen Ändern / Umbenennen** (R-D1, R-D2).
3. **Wiederherstellung: Absturzfenster** (R-D3; `IST_`-Tests halten das Ist-Verhalten fest, kein Soll).
4. **`executeTransfer`-Reihenfolge** (Stand löschen → Papierkorb → Upload) bei Fehlschlag in jedem Schritt.
5. **Fortsetzen und Recovery der Hilfsdateien**, besonders Download ohne Hash (R-T1).
6. **Konfliktzeile-Lebenszyklus** bei Unterbrechung (R-K2).
7. **Foto-Duplikatlogik und `verified = true`-Pfad** (R-F1).
8. **Netzwerkfehler-Wiederholung** (ein Versuch, dann Lauf abbrechen; Zustand der anderen Worker).
9. **Simulation vs. Echtlauf** (gleiche Ergebnisse der Planung).
10. **Worker-Ebene** (R-N1/R-BG7): Entscheidungslogik per `SyncGateTest`, Sperr-Verhalten per `SyncWorkerGateTest`; Receiver, `PauseService`, `TriggerWorker` und ein echter Lauf bleiben ungetestet.
---

## 16. Konkrete Beispiele

Annahme: Ordner-Profil `Doku`, Zustand `S` je Datei als `(Grösse, Zeit)`.

### B1 – `BOTH`, `ASK`, beide Seiten ändern dieselbe Datei
`S(report.docx) = L(1000, t100) / R(1000, t200)`. Handy bearbeitet → `L(1200, t300)`; PC bearbeitet → `R(1100, t400)`.
`changedL` und `changedR` wahr; Grösse verschieden ⇒ ohne Hash „verschieden“ ⇒ `CONFLICT`. Der Benutzer sieht beide Versionen im Dialog; wählt er „Handy behalten“, wird im nächsten Lauf die PC-Version nach `@LeoSync-Bin\<Datum>\report.docx` verschoben und die Handy-Datei hochgeladen. `S` wird danach mit den frisch gelesenen Werten beschrieben.

### B2 – Zeitstempel verschoben, Inhalt gleich
PC-Tool setzt die Änderungszeit von `foto.pdf` neu (`R(500, t999)`), Grösse gleich, `dir = BOTH`. Nur `changedR`. `wouldTransfer = dir.down = true`, Grösse gleich ⇒ `thorough`-Hash beider Seiten gleich ⇒ `RECORD` (Stand neu merken), **kein Download**.

### B3 – `UPLOAD`-Profil, Erstabgleich, PC hat abweichende Datei
`a.txt` existiert auf beiden Seiten, `S` fehlt, Inhalt verschieden ⇒ Handy gewinnt: PC-Version nach `@LeoSync-Bin\<Datum>\a.txt`, Handy-Datei hochgeladen. (Bei `BOTH`/`ASK` stattdessen `CONFLICT`.)

### B4 – Löschung am Handy, `BOTH`
`S(b.txt)` vorhanden, `b.txt` vom Handy gelöscht, auf dem PC unverändert.
- `propagate = false` (Standard): Tabelle B ⇒ `DOWNLOAD` – die Datei wird auf dem Handy **wiederhergestellt**.
- `propagate = true`: `TRASH_REMOTE` – die PC-Datei geht nach `@LeoSync-Bin\<Datum>\b.txt`, der Stand wird gelöscht.

### B5 – Löschen gegen Ändern (R-D1)
`S(c.txt)` vorhanden. Der PC löscht `c.txt`; das Handy ändert `c.txt` danach. `propagate = true`, `BOTH`: `l != null, r == null, st != null` ⇒ `TRASH_LOCAL`. Die bearbeitete Handy-Datei landet im Handy-Papierkorb, **ohne Rückfrage**. Mit `propagate = false` stattdessen `UPLOAD` (Handy-Version bleibt erhalten).

### B6 – Umbenennen am Handy (R-D2)
`x.txt` → `y.txt`, `BOTH`, `propagate = false`: `y.txt` wird hochgeladen (neu); `x.txt` fehlt lokal, existiert auf dem PC mit Stand ⇒ `DOWNLOAD` ⇒ `x.txt` erscheint wieder auf dem Handy. Ergebnis: beide Namen auf beiden Seiten. Mit `propagate = true`: `x.txt` auf dem PC in den Papierkorb, `y.txt` hochgeladen.

### B7 – Schutzbremse
100 Dateien im Profil; auf dem PC wird ein Unterordner mit 30 Dateien gelöscht; `propagate = true`. `toTrash = 30` > 20 % ⇒ `MASS_DELETE`, Status `WAITING`, Benachrichtigung. „Nicht löschen“ ⇒ nächster Lauf mit `propagate = false` (stellt die 30 Dateien wieder her); „Trotzdem löschen“ ⇒ einmalige Freigabe.

### B8 – Foto bearbeitet
`DCIM/Camera/IMG_1.jpg` war gesichert (`size 4 MB, mod 1700000000`). Das Handy speichert die Datei neu (`size 3.8 MB`). Nicht mehr „bekannt“ ⇒ Zielname `IMG_1.jpg` existiert mit anderer Grösse ⇒ `IMG_1_2.jpg` wird hochgeladen und verifiziert; `synced_files` zeigt danach auf `IMG_1_2.jpg`; die ursprüngliche PC-Datei bleibt.

### B9 – Abbruch mitten in einem grossen Upload
WLAN verschwindet bei 60 %. Worker: Netzwerkfehler ⇒ Sitzung schliessen, 2 s warten, ein Neuversuch; scheitert dieser ebenfalls ⇒ `sh.stop`, `connectionFailed`, Lauf `INTERRUPTED`. `x.mp4.leotmp` bleibt auf dem PC. Beim nächsten Lauf: Resume nur, wenn die gespeicherte Identität der Handy-Datei noch passt (seit 0.23.6, 6.1) **und** der Hash von Anfang/Mitte/Ende der Temp-Datei dem der Handy-Datei entspricht; sonst Neubeginn.

---

## 17. Risikoregister

| ID | Risiko | Wirkung | Schutz heute | Abschnitt |
|---|---|---|---|---|
| R-D1 | Löschung überstimmt Änderung der Gegenseite | geänderte Version in Papierkorb statt Konflikt | **behoben 0.17.4** für `BOTH` mit «Löschungen übernehmen» (`overruledDeletion`, DEC-274); Rest: Einwegrichtungen wie beschrieben (Papierkorb, `propagate` standardmässig aus) | 7.3 |
| R-D2 | Umbenennen/Verschieben = Löschung + Neu | Dubletten oder doppelte Übertragung | **behoben 0.18.0** mit «Löschungen übernehmen» (`RenameMatcher`, DEC-280); ohne bleiben beide Namen (gewollt); Papierkorb, Schutzbremse | 7.4 |
| R-D3 | Wiederherstellung nicht atomar bei Prozessabbruch | Restzustand, evtl. verworfene Vormerkung | **akzeptiert** (Benutzerentscheid 2026-11-22, Variante B: das Fortsetzen abgebrochener Wiederherstellungen wird nicht umgesetzt). Präzisierung (Architecture, Code 0.25.8): Bei einem Abbruch (`CancellationException`, Prozessende) rollt `RestoreExecutor` nicht zurück. Liegt die alte Version schon am Zielort, findet der nächste Lauf die Quelle im Papierkorb nicht mehr und verwirft die Vormerkung mit «nicht mehr vorhanden». Kein Datenverlust (es wird nur verschoben); die andere Seite holt der normale Abgleich nach, ausser bei Einweg-Profilen gegen die Richtung: dort bleibt die andere Seite ohne die Datei. Papierkorb, Neuplanung | 7.6 |
| R-K1 | `NEWER` vergleicht zwei Uhren | falsche Datei gewinnt | **entschärft 0.25.9** (nur mit Sync-Stand und ab 2 Minuten Abstand, sonst Rückfrage); Rest: grössere Uhrenabweichung. Unterlegene Version im Papierkorb | 5.2 |
| R-K2 | Konfliktzeile vor Ausführung gelöscht | Entscheidung geht bei Unterbrechung verloren (kein Datenverlust, erneute Rückfrage) | **behoben 0.23.7** (`ConflictClaim`: Entscheidung erst unmittelbar vor der Übertragung beansprucht, bei Misserfolg wieder eingetragen; DEC-Nachweis SYNC-20261120-499). Rest: Prozessende während der Übertragung und Dauerfehler wirken wie ein wiederholter Versuch | 5.4 |
| R-K3 | Entscheidung gilt für neuere Version als angezeigt | unerwartete Version bleibt/geht | **behoben 0.17.4** (SYNC-20261114-333): Konfliktentscheidung gilt nur für die entschiedenen Versionen, sonst neu geöffnet | 5.4 |
| R-T1 | Download-Resume ohne Hash | theoretische Mischdatei | **behoben 0.17.4** (`TransferIntegrity`, SYNC-20261114-333): Fortsetzen nur mit gespeicherter Identität | 6.2 |
| R-T2 | Kein Inhalts-Hash nach Übertragung (Ordner) | unentdeckte Bit-Fehler bei gleicher Grösse | **behoben 0.17.4** (`TransferIntegrity`): Teil-Hash beim Fortsetzen und ab 4 MiB | 6.4 |
| R-F1 | Foto „bereits vorhanden“ ⇒ `verified = true` unabhängig von Prüfstufe (bis 0.14.7) | Löschfreigabe auf Basis eines Teil-Hash | seit 0.15.0 bei `deleteMode ≠ KEEP` Prüfung mindestens „Mittel“ (`PresenceCheck`); bei `KEEP` bewusst unverändert (DEC-021); Systemdialog ab API 30 | 3.2, 7.5 |
| R-N1 | Start bei laufendem Sync wurde verworfen (alle fünf Sync-Namen; Mittel, kein Datenverlust) | Wirkung von `manual` ging verloren (u. a. Erststart neuer Profile) | **behoben in 0.15.0** (Nachlauf, `SyncGate`, DEC-221); bis dahin Sicherheitsnetz (nicht bei „Für immer pausiert“) | 11.2 |
| R-W1 | Windows-ungültige Dateinamen (Ordner-Engine) | Dateifehler in jedem Lauf | **entschärft 0.17.4**: Upload übersprungen mit Hinweis, kein Fehler (DEC-276, `NameRules`) | 8.4 |
| R-M1 | `modified = 0` bei Anbietern ohne Zeit | Änderungen mit gleicher Grösse unsichtbar | Hinweis «keine Änderungszeit» seit 0.17.4 (DEC-281); Grenze bleibt | 8.4 |
| R-C1 | Dateien nur in der Gross-/Kleinschreibung verschieden | eine Datei wird ignoriert | Kollision wird gemeldet seit 0.17.4; Grenze bleibt | 8.4 |
| R-L1 | `SmbSession.listDir` liefert für fehlenden Ordner „leer“ | fehlender Unterordner = „alles gelöscht“ | **entschärft** (Analyse Architecture -320, Code 0.17.2): ein fehlender PC-Basisordner löst die Schutzbremse `REMOTE_MISSING` aus; `listRecursive` steigt nur in gemeldete Ordner ab; Rest = Wettlauf während des Einlesens; zusätzlich `vanishedFolder` (> 5 Dateien), `massDelete` | 7.1 |
| R-V1 | `keepVersions = false` | einseitige Überschreibung ohne Vorversion | bewusst gewählte Einstellung | 6.5 |
| R-S1 | `GuardStore` mit `apply()` | Entscheidung/Block könnte bei Prozess-Kill fehlen; betroffen ist vor allem das Verbrauchen der Einmal-Freigabe «Trotzdem löschen» (Präzisierung Architecture -320) | **behoben 0.17.5** (`commit()`) | 13.3 |
| R-I1 | Löschfreigabe Foto ohne erneute PC-Prüfung (Hoch, Codeanalyse; Architecture -125) | Original gelöscht trotz fehlender/abweichender PC-Kopie | **behoben in 0.15.0** (PC-Prüfung vor dem Löschen, `stillSame` mit Datum; DEC-223). Rest: Android 11+ keine erneute Prüfung nach dem Systemdialog | 7.5 |
| R-I2 | „Speicher freigeben“ am gespeicherten Pfad nur nach Grösse (Hoch) | Original entfernt trotz abweichender PC-Datei | **behoben in 0.15.0** (Grösse + LOW-Teil-Hash, `photoItems` mit Datum; DEC-223); seit 0.23.2 zählt als gesichert nur die Zeile des gewählten Profils mit gleicher Grösse und gleichem Änderungsdatum (`pickRow`, `photoItems`; Benutzerentscheid 2026-11-20, Variante A), die PC-Prüfung vor dem Löschen bleibt | 7.5, 3.2 |
| R-I3 | Ordner-Sync wertet Stichproben-Gleichheit über 32 MB als Gleichheit (Hoch) | in-place geänderte grosse Datei erreicht die Gegenseite nie, Konflikt geht still verloren, `FolderFreer` kann Original entfernen | **behoben in 0.15.0** (Vollhash beider Seiten über 32 MB, abbrechbar; DEC-223). Rest: Hashen unter `nameLock`; kein Integrationstest | 5.2, 8.3 |
| R-I4 | Fehlgeschlagene Foto-Verifikation löscht die Zieldatei nur best-effort (Mittel) | liegen gebliebene Datei galt über R-F1 als „vorhanden“ | seit 0.15.0 durch `PresenceCheck` (Stufe ≥ „Mittel“) entschärft; Fehler beim Aufräumen im Verlauf; Löschen bleibt best-effort | 3.2, 14 (I-04) |
| R-I5 | Ersetzen am Ende der Übertragung ohne erneute Zielprüfung (Mittel; Upload `rename(replace)`, Download `replaceWith` mit alter Geschwisterliste); ungeklärt: `renameDocument` kann „name (1)“ vergeben | Zeitfenster = Übertragungsdauer | **behoben 0.17.4**: Zielprüfung vor dem Ersetzen (`TargetChangedException`), Papierkorb (`trashOther`) | 6.1, 6.3, 14 (I-07) |
| R-I6 | Download-Fortsetzen ohne Rückdatierung und mit Uhrenvergleich PC/Handy (Mittel; Präzisierung R-T1) | Mischdatei aus alter und neuer PC-Version | **behoben 0.17.4**: Identität statt Uhrenvergleich | 6.2 |
| R-I7 | Kleinigkeiten (Niedrig): Ausweich-Kopieren in `moveToTrash`/`moveFile` ohne Prüfung; `.s2ptmp` auf dem PC (Fotos) nie aufgeräumt; `.s2pold`-Recovery löscht, sobald der Basisname existiert; `KEEP_BOTH`/`TRASH_*` ohne „unverändert seit Listing“ (I-07) | selten, kleine Wirkung | **teilweise behoben 0.17.4** (Papierkorb-Kopie mit Grössenprüfung, `TRASH_*` mit Einlesestand); verwaiste `.s2ptmp` auf dem PC (Fotos) **behoben 0.21.2** (`TempCleanup`, DEC-300: nach vollständigem Lauf, älter 7 Tage, nicht im Papierkorb, nicht geplant); überholte `.leoold`/`.s2pold` gehen seit **0.25.9** in den Papierkorb statt gelöscht zu werden | 6.3 |
| R-BG1 | `PauseService` verbrauchte das `dataSync`-Tagesbudget (Android 15/16, 6 h/24 h), keine eigene Laufzeitgrenze (Hoch, Codeanalyse; Architecture -124) | Budget fehlt danach dem eigentlichen Sync | **erledigt**: Eigengrenze 30 min ab Android 15 seit 0.19.10 (DEC-294), im Messlauf -390 (API 36) gemessen; `onTimeout` im Emulator nicht auslösbar; Android ≤ 14 unverändert (unbegrenzt, nicht messbar) | 11, `ARCHITECTURE.md` |
| R-BG2 | Nicht expedited Läufe (`resume`, `followup`, `retry`, nur beim Laden) bekommen den Vordergrund voraussichtlich nicht (Mittel) | Abbruch langer Läufe | **erledigt/akzeptiert**: Fortsetzen-Lauf expedited seit 0.20.4, Vordergrund früh angefordert seit 0.20.5; ohne Akku-Ausnahme bleibt ein Lauf ohne Vordergrund möglich, der Rückfall ist akzeptiert (Entscheid -433, DEC-297); Verlaufszeile und erneute Akku-Tipp-Karte seit 0.20.8 | 11 |
| R-BG3 | `PauseService.onTimeout` nur `stopSelf()`, keine Rückfall-Anzeige (Niedrig, Code nachgewiesen) | Anzeige verschwindet | **behoben** seit 0.17.5 (normale «Pausiert»-Anzeige), ohne Laufzeitnachweis (`onTimeout` nicht auslösbar) | 11 |
| R-BG4 | Sperre blieb bei Ausnahme in `markInterrupted`/`cancelProgress` vor dem Freigeben hängen (Mittel, theoretisch) | jeder weitere Sync stumm verworfen bis Prozessende | **behoben in 0.15.0** (Freigabe in jedem Fall, verschachteltes `finally`) | 3.1 |
| R-BG5 | `enqueueResume` konnte vor dem Freigeben starten und verworfen werden (Niedrig, theoretisch) | Fortsetzung verworfen | **behoben in 0.15.0** (Freigabe vor dem Einreihen, `APPEND_OR_REPLACE`) | 3.1, 11.2 |
| R-BG6 | Android-16-Kontingente für FGS/expedited, Standby-Buckets rare/restricted (Mittel; wie DEC-183) | unbekannt | **akzeptiert mit Restrisiko**: im Emulator nicht messbar (Messlauf -390, SYNC-20261116-442) | 11 |
| R-BG7 | Tests für `SyncWorker`, `SyncScheduler`, `TriggerWorker`, `PauseService`, Receiver nur teilweise (Mittel) | fehlende Absicherung | **teilweise erledigt**: `SyncGateTest`, `WorkerOutcomeDecisionsTest`, `MirrorPlannerTest`, `work-testing` 2.10.0 mit `SyncWorkerGateTest` und `ContentTriggerArmTest` (androidTest); seit 0.25.11 `BackgroundChainTest` für die ausgelagerten Receiver-Entscheidungen (`SyncDecisions`); Rest (`onReceive` der Receiver, `PauseService`, `TriggerWorker`, echter Lauf) **offen**, siehe SYNC-20261122-555 | 15 |
| R-BG8 | `BootReceiver` mit `exported="true"` im Manifest (Niedrig, theoretisch) | – | **behoben 0.17.5** (`exported=false`, nur zwei Aktionen) | – |
| R-BG9 | Fortsetzen im Doze verzögert sich bis zum Wartungsfenster, zum Aufwecken oder zum Sicherheitsnetz (Mittel; Plattformgrenze) | Fortsetzung nach WLAN-Rückkehr kommt verspätet | **akzeptiert** (Entscheid -442, DEC-297); mit Akku-Ausnahme zuverlässiger; Wächter-Auftrag (0.20.9) und wartender WLAN-Auslöser (0.20.11) mildern | 11 |
| R-SMB1 | Keine Verschlüsselung; Freigaben mit Verschlüsselungspflicht nicht nutzbar (Mittel, belegt) | Dateiinhalte im Netz lesbar | **behoben in 0.15.0**: Verschlüsselung je Profil (Aus / Wenn möglich (Standard) / Erforderlich, DEC-222); echter Test gegen Windows (EncryptData und Signierpflicht) **erbracht** in SYNC-20261115-370 | 10.2 |
| R-SMB2 | Signieren clientseitig nicht verlangt (Mittel, belegt; setzt aktiven Angreifer im LAN voraus) | Dateiinhalte im Transport veränderbar bei Servern ohne Signierpflicht | **teilweise erledigt**: B11a (Verschlüsselung merken und auf «Erforderlich» umstellen) seit 0.17.7; B11b (Signierpflicht nach beobachteter Server-Signierung) und Klartext-Sperre seit 0.19.4, je Verbindung statt je Sitzung seit 0.19.6 (Korrektur -371); Sitzungen ohne Verschlüsselung und ohne Signierung bleiben fälschbar. **Präzisierung (Architecture, Code 0.25.8):** Der Signier-Merker wird nur gesetzt, wenn der Server die Signierung selbst verlangt (`SigningPolicy.shouldRemember` mit `session.isSigningRequired`); Server mit «möglich, nicht Pflicht» ohne Verschlüsselung bleiben fälschbar. **Umgesetzt 0.25.12, Rückfall korrigiert 0.25.13** (DEC-315): Signierung wird bei Profilen mit Benutzername ab der ersten Verbindung verlangt und gemerkt, mit Rückfall, solange kein Merker gesetzt ist. Die Präzisierung davor beschreibt den Stand 0.25.8. Rest: erzwungener Rückfall beim ersten Kontakt; Samba und NAS ungeprüft. Die Verschlüsselungsstufe «Aus» bleibt eine bewusste Wahl des Benutzers und wird nie automatisch geändert (DEC-222) | 10.2 |
| R-SMB3 | Herabstufung: Dialekte ab 2.0.2 angeboten, keine Negotiate-Validierung für 3.0.x (Mittel) | Angreifer kann Verbindung ohne Verschlüsselung erzwingen | mit Stufe „Erforderlich“ geschützt (nur SMB 3.x, Pflichtprüfung); bei „Wenn möglich“ seit 0.17.7 (B11a) automatische Umstellung auf «Erforderlich», sobald der Server verschlüsselt, und Karte «Verschlüsselung nicht verfügbar» bei späterem Wegfall; ohne Verschlüsselung des Servers bleibt die Herabstufung möglich. Seit 0.25.12 Signierung ab der ersten Verbindung (siehe R-SMB2) | 10.2 |
| R-SMB4 | NTLMv2-Antwort an gefälschten Server (GUID-Fälschung) erlaubt Offline-Angriff auf das Passwort (theoretisch; Mittel bei schwachem Passwort) | Passwort ratbar | Eigenschaft von NTLM; PC-Erkennung; Hilfe-Empfehlung eigenes Konto (seit 2026-11-14 in `docs/hilfe/*` ergänzt) | 6.0 |
| R-SMB5 | `CredentialCrypto.decrypt` liefert bei Keystore-Verlust still `""` (Niedrig; Präzisierung Architecture -320: die App meldet sich mit leerem Passwort an, mögliche Kontosperre) | Meldung „Anmeldung fehlgeschlagen“ statt „Passwort neu eingeben“ | **behoben in 0.17.5** (`CredentialCrypto.decryptResult` Ok/Unreadable/Unavailable erzeugt nie einen Schlüssel; `SmbSession` meldet vor der Anmeldung `CredentialUnreadableException` bzw. `CredentialUnavailableException`, nie Anmeldung mit leerem Passwort) | – |
| R-SMB6 | Klartext-Antworten in verschlüsselt ausgehandelten Sitzungen (smbj 0.13.0 setzt bei `ENCRYPT_DATA` die Signierpflicht auf false; Mittel, belegt, aktiver Angreifer im LAN) | Antworten im Transport veränderbar trotz «Verschlüsselung» | **behoben in 0.19.4, Korrektur in 0.19.6** (Klartext-Sperre, fail-closed, Abschnitt 10.2; Aufträge -360/-365/-371: Prüfung je Verbindung, jedes Paket ab der Anmeldung, auch SessionId 0 und fremde SessionId, hinter dem Compound-Handler, jeder Teil einzeln); Veröffentlichung im Repository LeoToolset/LeoSync ab einer Version 0.19.6 im geschlossenen Play-Test (Benutzerentscheid 2026-11-15 zu -378, Variante B; DEC-292); **Bedingung erfüllt 2026-11-17, Push-Sperre beendet (DEC-298)** | 10.2 |
| R-SMB7 | `PacketEncryptor.getNewNonce` in smbj bildet den Einmalwert jedes verschlüsselten Pakets aus `System.nanoTime()` (8 Bytes, Rest Nullen; in 0.13.0, 0.14.0, 0.15.0 und im Hauptzweig; Korrektur als Vorschlag 908 im smbj-Projekt, nicht veröffentlicht; Niedrig, nur verschlüsselte Sitzungen) | Wiederholung eines Einmalwerts nur bei sehr grober Uhr | **offen, akzeptiert (Restrisiko gering, nicht null)**: jede parallele Übertragung hat eine eigene `SmbSession` mit eigener Verbindung und eigenen Schlüsseln (`SyncEngine.worker`, `MirrorEngine.transferWorker`, getrennte Verbindung des Planers); smbj serialisiert das Schreiben je Verbindung (`DirectTcpTransport.write` erzeugt und verschlüsselt das Paket unter der Schreibsperre). Grundsatz: eine `SmbSession` nie gleichzeitig aus mehreren Threads benutzen (nicht einzeln geprüft: Ansichten der Oberfläche, `DeletionManager` mit einer Sitzung je Profil nacheinander). Bei einem smbj-Update prüfen, ob die Korrektur enthalten ist | 10.2 |
| R-D4 | «Beide behalten» konnte eine während der Übertragung neu angelegte Handy-Datei unter dem Originalnamen ersetzen (Analyse Architecture -320) | Verlust der neu angelegten Datei im Zeitfenster der Übertragung | **behoben 0.17.4**: `KEEP_BOTH` ersetzt keine neu entstandene Handy-Datei mehr | 5.4 |
| R-VOL | (bis 0.24.7) Laufwerkskennung (`VolumeStamp`) ist die Erstellungszeit des Freigabe-Stamms und weniger eindeutig als eine Seriennummer; **seit 0.24.8** zusätzlich Seriennummer und Erstellungszeit des Datenträgers am Basisordner (`SmbSession.volumeId()`, `DiskShare.getVolumeInfo()`, DEC-307), das Risiko der Fehlalarme sinkt, bleibt aber für Server ohne lesbare Seriennummer: Fehlalarm bei neu angelegtem Stamm oder instabiler Samba-Zeit; fälschbar | nur Halt `VOLUME_CHANGED`, nie Datenverlust | bewusst gewählt (DEC-284); Freigabe durch den Benutzer (`ACCEPT_VOLUME`) | 6.5, 14 |
| R-FLAT | «Struktur beibehalten» (`FLAT`): nach Verschieben oder Umbenennen auf dem Handy erneuter Upload, die alte PC-Kopie bleibt | zusätzlicher Speicher auf dem PC, keine Datenverluste | Entscheid 5A (DEC-299), in der Hilfe erklärt | 20 |
| R-MA | Fotosicherung ohne Medienberechtigung endete still mit OK (Mittel bis Hoch; Gesamtprüfung Architecture, -496 Nachtrag 1) | keine Sicherung, keine Meldung im Hintergrund | **behoben 0.23.5** (`MediaAccess`, Fehler `MEDIA_ACCESS`, Meldung und einmalige Benachrichtigung, `StaleCheck` auch ohne Zugriff; ohne vollen Zugriff kein Löschstatus und kein Freigeben; SYNC-20261120-497) | 3.2, 7.5 |
| R-UP | Upload-Fortsetzen mit Zeitvergleich und Teil-Hash (Mittel; Gegenstück zu R-T1/R-I6; -496 Nachtrag 2) | Mischdatei, wenn sich die Handy-Datei während des Uploads änderte | **behoben 0.23.6** (`UploadIdentities`, `uploadResumeOffset`; SYNC-20261120-498) | 6.1 |
| R-MC | Schutzbremse zählte nur Löschungen (Mittel; -496 Nachtrag 4) | viele ersetzte Dateien ohne Rückfrage: ohne Versionsschutz Versionen weg, mit Versionsschutz verfallen sie nach der Papierkorb-Frist | **behoben 0.24.0** (`MASS_CHANGE`, DEC-303). Rest: Ersetzungen über mehrere Läufe unter der Schwelle; entschiedene Konflikte laufen ohne Bremse | 3.3 |
| R-DM | Löschen nach der Sicherung ordnete nach Dateiendung zu; ein per Muster ausgeschlossenes Profil blockierte die Freigabe dauerhaft (Mittel) | Video mit seltener Endung zu früh freigegeben bzw. Datei ständig auf «Löschen gewünscht» | **behoben 0.23.9** (Medientyp, Ein-/Ausschlussmuster; SYNC-20261120-507). Rest: zwei Implementierungen (`MEDIA_TYPE` im Lauf, `covers` die Adresse) | 7.5 |
| R-IMP | Import einer nicht bestätigten Sicherung übernahm Ziel und PC-Kennung (Mittel; DEC-305) | Fotoprofil lädt auf den Host aus einer veränderten Datei; bei Format 1 NTLM-Antwort des echten Passworts | **behoben 0.24.5** (Kennung nur aus bestätigter Datei, Format 2 mit Prüfsumme seit 0.24.2, DEC-304). Akzeptiert: Bestätigung im Profil sendet Zugangsdaten bewusst an den angezeigten Host; Wiedereinspielen einer echten älteren Sicherung wird nicht erkannt; Format-1-Dateien sind ungeschützt | 6.0, 10.2 |
| R-LP | Wiederholte Fehlanmeldungen im Hintergrund (Mittel; Architecture -496 Nachtrag) | Kontosperre am PC bzw. IP-Sperre am NAS (abhängig von dessen Einstellungen, nicht geprüft) | **behoben 0.24.6** (`LoginPause`, 24 Stunden, DEC-306) | 10.2 |
| R-PCID | Windows erzeugt die PC-Kennung bei jedem echten Start neu (MS-SMB2; direkt belegt, SYNC-20261126-625) | bis 0.28.1: nach Neustart «Anderer PC», Sicherungen stehen bis zum neuen Vertrauen; kein Datenverlust | seit 0.29.0 Rechnername als zweites Merkmal, seit 0.29.2 nur für Windows mit signierter oder verschlüsselter Sitzung (DEC-317); Nachweis dieses Verhaltens am echten PC offen; ohne gespeicherten Namen oder ohne diese Bedingungen weiterhin Rückfrage | 6.0 |
| R-PCNAME | Gerät unter gleicher Adresse mit gleichem Rechnernamen | 0.29.0: jedes Gerät konnte still als derselbe PC gelten (möglicher Datenverlust bei Fotoprofilen). **Seit 0.29.2** nur noch ein Gerät, das Windows meldet und eine signierte oder verschlüsselte Sitzung aufbaut | Restrisiko: eigener zweiter Windows-PC mit gleichem Namen, Konto, Freigabe und Adresse; Anmeldeantwort ist vor der Sitzungsprüfung gesendet; Merkmal fälschbar. Zusätzlich Laufwerksprüfung für beide Profiltypen (DEC-284); QA offen (SYNC-20261126-642) | 6.0 |
| R-RN | Umbenennen-Erkennung ist je Profil abgeschaltet, wenn der Handy-Speicherort nicht verschieben kann (`mirror_hints`, `renameOff`) | Löschen + Neu wie früher | gewollt (DEC-280), Hinweis im Verlauf | 7.4 |

---

## 18. Offene Fragen, Nicht-Geprüftes, Geplantes

### 18.1 Nicht eindeutig nachvollziehbar / nicht geprüft
- Verhalten von `tree.rename` bei bereits existierendem `*_conflict-phone.*` (SAF-Anbieter-abhängig). Seit 0.16.0 durch freien Namen und Prüfung des Anbieter-Namens abgefangen (5.6); am Gerät nicht geprüft (QA SYNC-20261111-178).
- Verhalten von SAF-Anbietern ohne `COLUMN_LAST_MODIFIED` (R-M1) und von SD-Karten (Zeitstempel-Granularität).
- ~~Ob die Oberfläche einen verworfenen manuellen Start (R-N1) sichtbar macht~~ – geklärt: bis 0.14.7 nicht sichtbar (Home wertete nur RUNNING/ENQUEUED); seit 0.15.0 zeigt die Oberfläche den Nachlauf (Snackbar, Zeile «Danach: …», DEC-224).
- ~~SMB-Sicherheitsparameter~~ – belegter Ist-Stand in Abschnitt 10.2; Signieren ist seit 0.25.12 geklärt (DEC-315); offen bleiben der Sicherheitsanbieter (BouncyCastle gegen JCE), Verhalten gegen echte Windows-/NAS-Server mit Verschlüsselungspflicht, Zusammenspiel `withMultiProtocolNegotiate` mit eingeschränkten Dialekten, Durchsatz mit/ohne Verschlüsselung, SMB-Verschlüsselung des lokalen QA-Testservers.
- Verhalten sehr langer Pfade und reservierter Windows-Namen.
- Exakte Reihenfolge der Datumsermittlung (`MediaAnalyzer`, nur nach `Entities.kt`-Kommentar und DEC-017).
- Rest von `SpaceFreer` (nach Zeile 120).
- Ob `SyncWorker`-Abbrüche in allen Android-Versionen gleich `STOP_REASON_*` melden.

### 18.2 Geplant bzw. nicht umgesetzt (nur zur Abgrenzung, nicht Teil des Ist-Stands)
Quelle `DECISIONS.md`/`ARCHITECTURE.md` §14: Der Paketwechsel `ch.leo.sync` und die Play-Store-Integration sind **umgesetzt** (0.19.0, DEC-286). (Die Umsetzung von DEC-205 ist seit 0.13.1 erfolgt, Abschnitt 6.0.) Die PC-Erkennung nach DEC-204 ist im Code vorhanden (Abschnitt 6.0); APK ab 0.13.0 in `releases\` vorhanden. Der Rest betrifft die Synchronisationslogik nicht. („Ordner anlegen“, DEC-192, ist seit 0.11.3 umgesetzt; „Verlauf mit Kennungen“, DEC-159/DEC-202, seit 0.12.0/0.12.1, siehe Lauf-Schritt 1 „Lauf anlegen“.)

### 18.3 Offene Dokumentationspunkte
- Ergänzung nach Prüfung von `MediaAnalyzer`, `Notifications`, `WifiHelper`, `PauseService` (Abschnitte 2.3 und 11).
- Sobald Tests für `runInner` und `executeTransfer` existieren: Abschnitt 15.2 anpassen (die Entscheidungstabelle `MirrorPlanner` ist seit SYNC-20261111-163 getestet); Befehle gehören in `TESTING.md`.
- Von Architecture (-320) geprüfte Vorschläge, die sich als erledigt oder nicht zutreffend erwiesen: `parallelUploads` ist im Getter mit `coerceIn(1, 4)` begrenzt; keine `IN(:liste)`-Abfragen in `SyncDao`; EXIF-Ortszeit bewusst ohne Umrechnung; `StaleCheck` erfasst auch wartende Import-Profile (kein Befund).

---

## 19. Abgrenzung und Verweise

| Thema | Dokument |
|---|---|
| Modulstruktur, Bibliotheken, Android-Konfiguration | `docs/ARCHITECTURE.md` |
| Entscheidungen und Begründungen (DEC-001 ff.) | `docs/DECISIONS.md`, Abschnitte 2–4, 7, 8, 9 |
| Tabellen, Spalten, Migrationen, SharedPreferences-Schlüssel | `docs/DATA-MODEL.md` |
| Tests, Build- und Prüfbefehle | `docs/TESTING.md` |
| Patch-Historie | `PATCHNOTES.md` |

Diese Datei verändert keine anderen Dokumente.
## 20. Änderungsübersicht 0.17.3 bis 0.21.1 (Stand 2026-11-15; Inhalte in die Hauptabschnitte übernommen, siehe dortige Stand-Hinweise)

Quelle: Rückmeldungen Development (SYNC-20261115-356, -362, -366, -375, -387, -410, -435, -443 und die dort genannten Aufträge); von Architecture im Code 0.21.1 stichprobenartig bestätigt (SYNC-20261120-470: `TransferIntegrity`, `MirrorPlanner` `overruledDeletion`, `NameRules`, Zeit 0, `RenameMatcher` mit `thoroughHash`/`renameDir`/`relocate`, `VolumeCheck`, `SessionGuard`, `KnownNets`, `ForegroundCheck`, `WORK_RUN_GUARD`, Receiver-Wartezeit 6 s). Die Hauptabschnitte tragen Stand-Hinweise; hier steht die Übersicht der Änderungen.

- **Übertragungsintegrität (0.17.4, -333; R-T1, R-T2, R-I5, R-I6, R-I7, R-K3; `mirror/TransferIntegrity.kt`):** Ein Download setzt nur mit gespeicherter PC-Identität (Grösse und Zeit, SharedPreferences `download_identity`) fort, kein Uhrenvergleich. Die Teil-Prüfsumme wird vor dem Umbenennen nach jedem Fortsetzen und bei Dateien ab 4 MiB geprüft, in beide Richtungen. Das Ziel wird unmittelbar vor dem Ersetzen geprüft (Upload: `TargetChangedException`; Download: Liste neu gelesen). `KEEP_BOTH` ersetzt keine neu entstandene Handy-Datei mehr. Die Papierkorb-Kopie (Ausweichen) prüft die Grösse, bevor das Original gelöscht wird; sonst wird die Umbenennung zurückgenommen. `TRASH_LOCAL`/`TRASH_REMOTE` prüfen vorher den Einlesestand. Eine Konfliktentscheidung gilt nur für die entschiedenen Versionen, sonst wird der Konflikt neu geöffnet (Text `eng_conflict_reopened`).
- **Änderung schlägt Löschung (0.17.4, -337, B1/R-D1; DEC-274):** Nur Richtung beidseitig mit «Löschungen übernehmen»: auf einer Seite gelöscht, auf der anderen geändert → übertragen statt Papierkorb; Verlaufseintrag `eng_deletion_overruled_*`; zählt nicht zur Schutzbremse.
- **Windows-unzulässige Namen (0.17.4, B5; DEC-276; `mirror/NameRules.kt`):** Zeichen, Punkt oder Leerzeichen am Ende und reservierte Namen werden nicht hochgeladen, sondern mit Hinweis übersprungen (kein Fehler, `eng_name_invalid_pc`); Namenskollisionen (Gross-/Kleinschreibung, NFC/NFD) werden gemeldet (`eng_name_collision_*`).
- **Speicherorte ohne Änderungszeit (0.17.4, B6/R-M1; DEC-281):** Einmaliger Hinweis je Profil und Ordner, wenn mindestens 90 % von mindestens 5 Dateien keine Änderungszeit liefern (`eng_zero_time`).
- **Kleine Härtungen (0.17.5, -334):** R-SMB5 behoben (Abschnitt 17); `BootReceiver` `exported=false`, verarbeitet nur `BOOT_COMPLETED` und `MY_PACKAGE_REPLACED` (R-BG8); `PauseService.onTimeout` zeigt die normale «Pausiert»-Anzeige (R-BG3); `GuardStore` schreibt Verbrauch der Einmal-Freigaben, `set`, `clear`, `setPendingCheck` mit `commit()` (R-S1); Folgelauf-Bremse: ein leerer Folgelauf sperrt Folgeläufe allein wegen Ordnerstempel für 6 h (`GlobalSettings.folderFollowUpIdleUntil`, `SkipFollowUp.folderIdle/idleUntilAfter`), Arbeit hebt die Sperre auf, übersprungene Dateien planen weiter; Gast- und anonyme Sitzungen werden bei konfiguriertem Benutzer abgelehnt (`SessionPolicy`, `SmbGuestSessionException`; DEC-283). Nicht umgesetzt: optionale Bereinigung verwaister `.s2ptmp` im Foto-Zielordner. Die Planung des Folgelaufs nach verschobenen Dateien liegt seit 0.17.3 in `SyncScheduler.planSkipFollowUp` (nur Testnaht).
- **Roaming (0.17.6, B7; DEC-278):** `NetworkRules.onAllowedNetwork`/`offWifiSyncActive` mit Parameter `roaming` (`WifiHelper.isRoaming`: aktives Netz ohne `NET_CAPABILITY_NOT_ROAMING`); kein automatischer Lauf über mobile Daten/VPN im Roaming (Hinweis `skip_roaming`); WLAN und manueller Start unverändert.
- **Automatische Verschlüsselungsstufe (0.17.7, B11a; DEC-277, DEC-288):** Steht ein Profil auf «Wenn möglich» und die Sitzung ist tatsächlich verschlüsselt, stellt die App es einmalig auf «Erforderlich» um (`smb/EncryptionAuto.kt`, atomare Abfrage `SyncDao.upgradeEncryption`, Verlaufseintrag `eng_enc_auto_required`, Status mit neuem Fingerabdruck ohne Flackern). Ändert der Benutzer die Stufe, ist das endgültig (Merker je Profil-ID in SharedPreferences `enc_auto`, beim Löschen oder Ersetzen entfernt, nicht in der Sicherung); «Aus» wird nie automatisch geändert. Wettlauf Editor/Umstellung: eine unangetastete Stufe im Editor übernimmt die aktuelle aus der Datenbank. Die Sicherung exportiert die neue Stufe.
- **Umbenennen und Verschieben (0.18.0, -340; DEC-280; `mirror/RenameMatcher.kt`):** Nur mit «Löschungen übernehmen»; ohne diese Einstellung bleiben beim Umbenennen beide Namen auf beiden Seiten (gewollte Dubletten). In der Planung gibt es für den alten Namen eine übernommene Löschung und für den neuen eine Übertragung derselben Richtung. Ein Paar gilt nur bei gleicher Grösse und gleicher Änderungszeit wie der Sync-Stand (Zeit 0 und leere Dateien nie), mit genau einem Kandidaten in beide Richtungen, unveränderter Gegenseite und ohne Konfliktzeile; danach Inhaltsprüfung `PartialHash.thorough` (bis 32 MB die ganze Datei, darüber 32 Stichproben; `SmbSession.thoroughHash`, Handy per `readAt`). Ordner: Verschwindet ein Ordner und sind alle Dateien des Stands darunter als Paare zu einem neuen Ordner mit gleichem Rest erkannt, der auf der Gegenseite noch nicht existiert und unter dessen altem Gegenstück keine weiteren Dateien liegen, wird der ganze Ordner umbenannt (`SmbSession.renameDir` bzw. `LocalTree.relocate`), sonst Einzeldatei-Paare. Ausführung in Phase A vor den Übertragungen mit Vorprüfung (Quelle unverändert, Ziel frei); jeder Fehler lässt das Paar unberührt, der nächste Lauf entscheidet. Kann der Handy-Speicherort nichts verschieben, wird die Erkennung für das Profil abgeschaltet (kein Kopieren; SharedPreferences `mirror_hints` `renameOff`). Schutzbremse: erkannte Paare zählen nicht als Löschung. Verlauf: «umbenannt/verschoben: alt → neu», Zähler in der Zusammenfassung; die Simulation zeigt «Umbenannt/verschoben». Das Verschieben von 7.4 («nicht erkannt») gilt damit nur noch ohne «Löschungen übernehmen».
- **Play-only, ohne WLAN-Namen, bekannte Netze (0.19.0; DEC-286, DEC-287):** `PcCheckMode.parse` ergibt immer `GUID` (Enum-Werte `WIFI`/`BOTH` nur noch für alte Sicherungen), `Profile.pcMode()` immer `GUID`; Import speichert `WIFI`/`BOTH` als `GUID` (die bekannte PC-Kennung bleibt, sonst wartet das Profil auf «Verbindung testen»), `wifiSsids` wird ignoriert. `NetworkRules` kennt nur noch `onAllowedNetwork`, `offWifiSyncActive`, `skippedForRoaming`, `retryMinutes`, `reachabilityWaits`, `fullAttemptsDue`. `WifiHelper.currentSsid`/`isLocationEnabled` entfallen, `WifiNetworkReceiver` und `PauseService` lösen bei jedem WLAN aus, das 15-s-Warten auf den WLAN-Namen im `SyncWorker` entfällt. Bekannte Netze: siehe Abschnitt 6.0. Zustandsquelle der abgelehnten Verschlüsselung: `EncryptionAuto.rejected/isRejected` (Stufe «Erforderlich» und letzter Lauf scheiterte an der Verschlüsselung), Aktion `allowUnencrypted` (Stufe zurück auf «Wenn möglich», Merker «vom Benutzer gewählt»). Tote Reste laut Development: `Profile.ssids`/`wifiSsids`, `WIFI`-Zweige in `PcIdentity`; Altzeilen mit `pcCheck = WIFI` in einer bestehenden Datenbank behalten den Text, eine früher still gelernte Kennung gilt dort als vertraut (Grundsatz V7 greift nicht mehr).
- **Laufwerkskennung (0.19.1, -341, B12; DEC-284, DEC-288):** Nur Ordner-Sync (Foto-Profile ausgenommen). Nach der Anmeldung liest `SmbSession.volumeStamp()` (`getFileInformation("")`, `creationTime`) die Erstellungszeit des Freigabe-Stamms in Sekunden (Variante B; eine Seriennummer bietet smbj 0.13.0 nicht öffentlich an, `FileFsVolumeInformation` per Reflection verworfen). **Stand 0.24.8 (SYNC-20261120-522, DEC-307):** smbj 0.14.0 liefert `DiskShare.getVolumeInfo()`; `SmbSession.volumeId()` liest Seriennummer und Erstellungszeit des Datenträgers am Basisordner als zweites Kennzeichen (`VolumeStamp.volumeId`). `VolumeCheck.decide` hält an, wenn mindestens ein Kennzeichen vergleichbar (gemerkt und lesbar) und abweichend ist; ohne Aussage nie; die Ablösung bestehender Profile geschieht still, ein gewollter Umzug auf eine neue Festplatte hält einmal an und wird mit «Übernehmen» bestätigt. **Stand 0.24.10 (SYNC-20261120-531):** Die Kennung trägt die Ebene der Abfrage (`b:` Basisordner, `r:` Freigabe-Stamm; `VolumeStamp.withLevel`/`sameLevel` in `MirrorGuard.kt`, `SmbSession.volumeId`, `MirrorEngine`); verglichen werden nur gleiche Ebenen. Beim Wechsel Stamm → Basisordner (der Basisordner wird erst im ersten Lauf angelegt) wird still neu gemerkt statt «Anderes Laufwerk» gemeldet; alte Kennungen ohne Ebene werden einmal still neu gemerkt. **Stand 0.25.7 (SYNC-20261121-543, Freigabe Inhaber):** Falschalarm nach jedem Upload behoben. Ursache: Ein Server (der Inhaber bestätigt ein NAS, wohl Samba) liefert als «Erstellungszeit» des Freigabe-Stamms und des Datenträgers die Zeit des Verzeichnisses, die sich bei jedem Upload ändert (im Verlauf 0.25.1 «Anderes Laufwerk erkannt» in 3 von 3 Fällen jeweils im Lauf nach einem Upload). Neu entscheidet `VolumeCheck.decide` (`VolumeStamp.serialOf`), sobald die Seriennummer des Datenträgers gemerkt **und** lesbar ist, allein über sie (gleich = dasselbe Laufwerk trotz abweichender Zeit, verschieden = anderes Laufwerk); ohne lesbare Seriennummer gilt der Zeitvergleich wie bisher. Restrisiko: Ein getauschtes Laufwerk mit gleicher Seriennummer wird nicht erkannt. **Diagnose (0.25.3):** Der Diagnose-Export zeigt bei Ordnerprofilen die Zeilen «Laufwerk-Prüfung» (letzte 3 Prüfungen: Entscheidung, gemerkter und aktueller Stamm bzw. Kennung, maskiert); nur Fehlersuche, kein geändertes Verhalten. Gemerkt in `volumeId_<Profil>` (siehe DATA-MODEL.md 11.3). `VolumeCheck.decide` (`MirrorGuard.kt`) entscheidet vor jeder Dateioperation: erstes Mal oder anderer Fingerabdruck (Pfad|Freigabe|Unterordner) = still merken; gleich = weiter; abweichend = Schutzbremse `GuardKind.VOLUME_CHANGED` (Status WAITING, Karte auf der Startseite, Verlauf «wartet auf Entscheidung»); keine Aussage (Abfrage scheitert, Wert fehlt, vor 1980/1601) = nie blockieren und nichts merken. Gemerkt in SharedPreferences `guard` (`volume_<id>`), nicht in der Sicherung, beim Löschen oder Zurücksetzen entfernt. Aktion «Ist das richtige Laufwerk – weiter» (`Choice.ACCEPT_VOLUME`): neues Kennzeichen übernehmen und `setPendingCheck(REMOTE)`, der nächste Lauf prüft den PC-Ordner gegen den Sync-Stand; «Nicht synchronisieren» lässt die Karte stehen. Die Simulation meldet nur. **Grenzen:** Die Erstellungszeit ist weniger eindeutig als eine Seriennummer; Fehlalarm, wenn der Freigabe-Stamm auf demselben Laufwerk neu angelegt wird oder ein Server (z. B. Samba) die Erstellungszeit nicht stabil liefert (dann wiederholt Nachfrage, nie Datenverlust). Kein Schutz gegen gezielte Angreifer (fälschbar).
- **Laufwerksprüfung seit 0.29.2 (SYNC-20261126-639; ersetzt im Punkt davor «Nur Ordner-Sync» und das einmalige Merkzeichen bei «weiter»):** `mirror/VolumeGate.openChecked` öffnet die Sitzung und prüft in einem Schritt; genutzt von `MirrorEngine`, `SyncEngine` (Fotolauf), `DeletionManager`, `SpaceFreer`, `FolderFreer`, `RestoreManager` und `TrashCleaner` (verbindet vor dem ersten Löschen). Ohne Prüfung bleiben nur Wege ohne Dateioperation (Profil-Editor, Prüfverbindungen; festgehalten in `VolumeGatePathsTest`). Solange `VOLUME_CHANGED` offen ist, halten alle echten Wege an, auch wenn wieder das alte Laufwerk antwortet; `requireNoOpenQuestion` verhindert dann auch das Vormerken im PC-Papierkorb. «Weiter» (`VolumeGate.accept`) übernimmt die beim Anhalten gesehenen Kennzeichen (`volumeSeen_<Profil>`); ohne sie (offene Frage aus 0.29.1 oder älter) gilt einmal die nächste Prüfung. Ein angehaltenes Fotoprofil lädt nichts hoch, gibt nichts zur Löschung frei und entfernt keine Sync-Stand-Zeilen. Bekannte Punkte (Development): möglicher Fehlalarm auf NAS ohne Seriennummer (hält an, kein Datenverlust); Netzfehler der Abfrage zählten als «nicht lesbar» (geändert in 0.29.4, siehe unten); ein durch das Aufräumen angehaltenes anderes Profil erhält nur die Karte, keine Benachrichtigung.
- **Laufwerksvergleich je Ebene (0.29.4, SYNC-20261126-644):** Die gemerkte Kennung wird immer mit der aktuellen derselben Ebene verglichen (`b:` Zielordner, `r:` Freigabe-Stamm). Gemerkt `b:` und Zielordner fehlt: nur die Seriennummer gegen die des Stamms. Gemerkt `r:` und Zielordner vorhanden: zuerst Stamm mit Stamm, erst bei Gleichheit wird `b:` neu gemerkt; ist der Stamm dabei nicht lesbar, läuft LeoSync weiter und behält `r:`. Die Erstellungszeit wird nie über die Ebenen verglichen; ist eine Seriennummer nicht lesbar, gilt «nicht vergleichbar» (blockiert nicht). Netz- und Verbindungsfehler der Abfragen werden weitergereicht: Der Weg endet als Verbindungsfehler und wird wie üblich wiederholt. Folge: Ein gelöschter Zielordner auf einem unterhalb eingehängten Datenträger ergibt «Anderes Laufwerk».
- **Zielordner bei Fotoprofilen (0.29.4, `mirror/TargetFolderGate.kt`; DEC-319):** Nach der Laufwerksprüfung in `VolumeGate.openChecked`. Hat das Profil geprüfte Zeilen im Sync-Stand und fehlt der Zielordner oder enthält er nichts ausser den Papierkorb-Ordnern der App, entsteht `REMOTE_MISSING`: nichts wird angelegt, hochgeladen oder gelöscht, keine Zeile des Sync-Stands entfernt, kein Speicher freigegeben; die Simulation meldet nur. Solange die Frage offen ist, ruhen alle echten Wege; eine offene Frage «Anderes Laufwerk» wird nicht überschrieben. Antworten: **Neuen Ordner wählen** (ein leerer neuer Ordner hält erneut an; ein Zielwechsel verwirft Frage und Antwort), **Erneut prüfen** (der nächste Lauf verbindet auch ohne neue Fotos, `recheck_<Profil>`), **Ordner ist richtig, weiter** (`emptyOk_<Profil>` mit Ziel-Fingerabdruck; gilt bis zur ersten Sicherung bzw. bis wieder Inhalt da ist; zum Löschen vorgemerkte Fotos ohne Kopie werden erneut gesichert). Ordner-Profile behalten ihr bisheriges Verhalten. Grenzen: Ein leeres Ziel mit anderen als den in Abschnitt 8.5 genannten Systemordnern zählt als Inhalt (seit 0.29.9 zählen die dort genannten nicht mehr); ein fehlendes Laufwerk, das der Server nicht als fehlenden oder leeren Ordner zeigt, wird so nicht erkannt; geprüft wird nur beim Verbinden; der Zielordner wird bei jedem Öffnen gelistet.
- **Halt ohne Schreibrecht (0.29.5/0.29.6, `sync/PcWriteGate.kt`; DEC-320):** Beim ersten abgewiesenen Schreibzugriff (`STATUS_ACCESS_DENIED` oder schreibgeschützter Datenträger) prüft der Lauf einmal den Zielordner (`SmbSession.canWriteBase`, Öffnen mit angefordertem Recht, legt nichts an; fehlt der Ordner, zählt im nächsten vorhandenen Elternordner das Recht auf Unterordner). Er hält nur an, wenn weder Dateien noch Unterordner erlaubt sind und in diesem Lauf noch kein Schreibzugriff gelungen ist; sonst, auch bei unklarer Prüfung, bleibt es bei Fehlern je Datei. Der Halt ist kein Netzwerkfehler und keine Schutzbremse: Lauf `FAILED`, eine Meldung (`ProblemKind.WRITE_DENIED`), Benachrichtigung bei automatischen Läufen nur beim Wechsel. Er löst keine Löschung aus. Wurde der Sync-Stand vor einem Verschieben in den PC-Papierkorb schon vergessen und weist der PC ab, wird er wiederhergestellt; das Aufräumen am Laufende entfällt. Seit 0.29.6 werden die übrigen parallelen Übertragungen nicht abgebrochen: laufende Dateien werden beendet, keine neue begonnen, dann kommt die Meldung. Bei **Beide behalten** wird nach abgewiesenem Upload die Umbenennung auf dem Handy zurückgenommen und der Sync-Stand wiederhergestellt (gelingt das nicht, steht eine Warnung im Verlauf). Restrisiken: Andere Abbrüche (Netz, Anmeldung, anderes Laufwerk, Benutzer) können weiterhin einen Download treffen, nachdem die alte Fassung verschoben wurde; sie liegt dann im Handy-Papierkorb, der nächste Lauf holt die Datei. Wird erst das abschliessende Umbenennen auf dem PC abgewiesen, kann dort eine `.leotmp` bleiben. Wiederherstellungen nutzen die Prüfung nicht. Die Verlässlichkeit der Rechteprüfung gegen echtes Windows und NAS ist nicht nachgewiesen.
- **Verlauf «Lauf fehlgeschlagen» (0.29.7, SYNC-20261127-660):** `SyncEngine` und `MirrorEngine` speichern in `eng_run_failed` übersetzbare Fehlertexte (Schreibrecht, PC-Kennung, Verschlüsselung, Anmeldepause, Laufwerks-Halt) als Kennung (`shortErrorMsg`, `sync/Errors.kt`); sie folgen damit einem Sprachwechsel. Unbekannte technische Fehler und alte Einträge bleiben wörtlich.
- **Bekannte Anzeigepunkte beim Fotoabgleich (bewertet in SYNC-20261127-660, unverändert):** Die Zeile «bereits vorhanden in <Ordner>» nennt auch bei einem Fund im Nachbarordner den Zielordner. Zwei inhaltsgleiche Handy-Fotos können bei parallelem Upload doppelt abgelegt werden (Namen werden reserviert, der Inhalt ist erst nach dem Upload vergleichbar; kein Datenverlust).
- **Konflikt-Auflösung (0.19.5, -367; DEC-291):** `mirror_conflicts` hat die Spalten `remoteWidth`, `remoteHeight`, `remoteDurationMs` (DB 12). Die PC-Seite wird im Lauf bei `Kind.CONFLICT` gelesen (`MirrorEngine.probeRemote`, nur Bild- und Videoendungen, höchstens 1 MiB und 5 s je Datei, 64-KiB-Blöcke über `SmbSession.withRange`, nur bei neuem oder geändertem Konflikt, ein Fehlversuch = 0 wird nicht wiederholt); die Handy-Seite wird live im Dialog über `LocalTree.readAt` gelesen. Lesefunktion `media/MediaProbe.kt` (JPEG, PNG rein in Kotlin, mit EXIF-Orientierung) und `media/AndroidMediaProbe.kt` (Video und HEIC per `MediaMetadataRetriever`, WebP per `BitmapFactory`). Anzeige ohne Vorauswahl, die Zeile entfällt bei fehlendem Wert. Bekannte Grenze: Ein neu geöffneter Konflikt (R-K3) erhält die PC-Werte erst bei einer neuen Konflikterkennung.
- **Antwortprüfung je Verbindung (0.19.6, -371; DEC-292):** `SessionGuard` mit Modus `None`/`Encrypted`/`Signed`, eingesetzt hinter dem `SMB2CompoundedPacketHandler` von smbj (`installBehindCompound`), bei allen Stufen. Ab der Anmeldung wird jedes eingehende Paket geprüft, auch mit SessionId 0 und fremder SessionId; jeder Teil eines zusammengesetzten Pakets einzeln. Verschlüsselte Verbindung: nur entschlüsselte Pakete; Signier-Modus bei Pflicht des Servers oder Merker. Fail-closed bei «Erforderlich» oder Merker; die Gast-Signier-Ausnahme folgt der Gast-Ablehnung.
- **Ordner auf dem Handy (0.19.8, -374):** Benennt ein Dokumentanbieter einen neu angelegten Ordner eigenmächtig um (z. B. «Testsync (1)»), wird er entfernt und der Lauf meldet den Fehler, statt Duplikate zu erzeugen; bei pfadbasierten Anbietern wird ein nicht aufgelisteter Ordner direkt gefunden (`mirror/LocalTree.kt`). «Erforderlich» gegen einen PC ohne Verschlüsselung zeigt nach dem Speichern die Karte «Verschlüsselung nicht verfügbar» (`sync/PcLearner.kt`, -373). R8: Ausnahmeklassen behalten ihre Namen (`app/proguard-rules.pro`).
- **Profileditor und Import (0.19.9, -377, -384):** War das gespeicherte Passwort nicht lesbar und wird kein neues eingegeben, bleibt der alte Chiffretext (`PasswordKeep.encFor`); `SmbSession.open` wirft dann `CredentialUnreadableException` statt sich mit leerem Passwort anzumelden. Ein Fotos-Profil mit Fotos und Videos beide aus wird nicht gespeichert; `BackupCodec.normalizedMedia`/`mediaFlags` setzen es beim Import auf beide an.
- **Pausendienst ab Android 15 (0.19.10, -389; DEC-294, R-BG1):** siehe Abschnitt 11.2. Speichermessung (SYNC-20261114-335, Debug 0.19.7, Emulator Android 17): Einlesen und Planung von 15'504 Dateien (8184 zu übertragen) mit Heap-Spitze 25,6 MB (Ruhewert 19,5 MB), unkritisch bis mindestens 60'000 Dateien; kein Hinweis auf eine Dateizahl nötig. R-BG2 und R-BG6 bleiben bis zum Messlauf mit dem neuen Verhalten unverändert.
- **Startseite (0.19.9 bis 0.19.13; DEC-295):** Die rote Karte «Einrichtung unvollständig» (`Permissions.missing()`) enthält ohne Akku nur Medien und Benachrichtigungen; der Akku-Hinweis ist die Tipp-Karte `BatteryTipCard` (Merker `BatteryTip.shouldShow`, «Nicht jetzt» dauerhaft). Reihenfolge der Karten (0.19.12): Entscheidungen (Konflikte, Entscheidungen, Löschbestätigung, Verschlüsselung/Signierung nicht verfügbar, Anderes Laufwerk), Einrichtung unvollständig, Statuskasten, Akku-Tipp. Statuskasten: «Pausiert bis 13:07 Uhr», bei Pause für immer «Pausiert – nur manuell» (0.19.13 auch bei offenem Konflikt). Das WLAN-Symbol der Profilkarte entfällt. Papierkorb-Ansicht blendet `.thumbnails` aus (nur Anzeige, 0.19.11).
- **Meldungen je Ursache (0.20.0 bis 0.20.2; DEC-296; `sync/Problems.kt`, `ui/MessagePager.kt`, `ui/MessagesCard.kt`):** `ProblemKind` mit Stufen 1 bis 5, `ProblemStore` (SharedPreferences `problems`, je Profil höchstens ein Eintrag, nicht in der Sicherung), `ProblemGrouping.group` (Gruppenschlüssel nach Art und Ziel; PC-Schlüssel = `pcGuid`, sonst Host; Ebenen PC, PC + Freigabe, PC + Benutzer + Domäne, Gerät, je Profil, PC + Text, je Art), Schwelle 24 h für «PC nicht erreichbar». `SyncWorker` schreibt je Profil Einträge (Vorprüfung, Laufergebnis FAILED/PARTIAL) und löscht sie bei Erfolg, beim Löschen des Profils und bei bestandener Vorprüfung. `SyncScheduler.enqueueManualFor` wiederholt nur die Profile einer Gruppe. Die Benachrichtigung ist eine Sammelmeldung je Lauf. `HomeStatus`: Überschriften «Fehler» (Stufen 1 bis 3, Pflichtberechtigung), «Wartet auf dich» (Stufe 4), «Meldungen» (Stufe 5); die Statuskarte richtet sich nach dem letzten Lauf je Profil.
- **Unterbruch und Fortsetzen (0.20.3 bis 0.20.11; DEC-297):** Netzverlust wird nach dem Stopp durch Android sofort markiert (höchstens einmal je Lauf, Merker sofort gespeichert; Benutzerabbruch und manuelle Läufe setzen keinen Pausenzustand). Der Fortsetzen-Lauf ist expedited (0.20.4); `SyncWorker.work()` fordert den Vordergrund bei nicht manuellen Läufen früh an und wartet bei Fortsetzen bis 10 s auf ein erlaubtes Netz (0.20.5/0.20.6); `WifiNetworkReceiver` wartet bis 6 s auf das WLAN (0.20.11). `ForegroundCheck` (`getRunningServices`, bis 3 s) erkennt einen Lauf ohne Vordergrund; Verlaufszeile Stufe W (`run_no_foreground`), kein Fehler; `SyncDecisions.pausedWaitsForWifi`: Zeitlimit-Stopp bei vorhandenem Netz zeigt «Wird fortgesetzt». Wächter: `WORK_RUN_GUARD` (10 min, `armRunGuard`/`disarmRunGuard`), Fortschritt ohne Vordergrund höchstens alle 5 s (0.20.9).
- **Kleinere Korrekturen (0.20.7):** `LocalTree.realName` erkennt `.trashed-*` per Dokument-ID (der Speicheranbieter meldet den Anzeigenamen ohne Präfix), das Galerie-Löschen wird als Löschung übernommen; «Wiederherstellung fehlgeschlagen» nutzt die Profil-ID (`RestoreFailures.failedProfileIds`).
- **Ordnerstruktur und Länder-Schalter (0.21.0, -454; DEC-299; `data/Entities.kt` `FolderLayout`, `sync/TargetResolver.kt`):** Siehe Abschnitt 4, «Nachtrag 0.21.0» unter «Zielordner»: fünf neue Codes, Zielbestimmung relativ zur Basis, `FLAT` ohne Analyse, Rückfrage «ganzes Jahr», Duplikatsuche je Familie. Der Schalter «Nach Land sortieren» (`FolderLayout.switchCountry`, `choices`) hat kein eigenes Feld; die Sperre nach der ersten Synchronisierung gilt auch für ihn. Bei «Struktur beibehalten» wird nach Verschieben oder Umbenennen auf dem Handy erneut hochgeladen, die alte PC-Kopie bleibt (Entscheid 5A).
- **Ordnerstruktur bleibt bei Konfigurationswechsel (0.21.1, -467):** `ownLayout` (`ProfileScreen`) und `lastCountryOn`/`lastWithCountry` (`FolderLayoutCard`) sind `rememberSaveable`; vorher war `ownLayout` nach einem Activity-Neustart (Sprache, Hell/Dunkel, Schriftgrösse) `null`, `effectiveLayout` lieferte V1 und überschrieb `p.folderLayout`. Prüfung im Emulator offen.

# Architektur – Sync2PC / LeoSync

Technische Referenz der **aktuell implementierten** Architektur (Stand: Quellcode, App-Version aus `version.properties` (Stand: Version 0.24.8, nachgeführt; Architecture-Prüfung gegen Code 0.21.1 am 2026-11-20 (SYNC-20261120-470) und nachgeführt von Documentation (SYNC-20261120-473); danach punktuell bis 0.23.0 ergänzt: Merker-Bereinigung `data/ProfileState.kt` und `mirror/TempCleanup.kt` (0.21.2), Farbschema `ui/LeoSyncPalette.kt`/`ui/ColorMode.kt` (0.22.0), Heimatland `data/HomeCountry.kt`/`ui/HomeCountryPicker.kt` (0.23.0), Medienzugriff `sync/MediaAccess.kt` (0.23.5), Upload-Identität (0.23.6), `ConflictClaim` (0.23.7), `TreeStorage` (0.23.8), Schutzbremse `MASS_CHANGE` (0.24.0), `ExclusiveRun` (0.24.1), Sicherung Format 2 (0.24.2), Aufräumen (0.24.3), `ImportTrust` (0.24.5), `LoginPause` (0.24.6), smbj 0.14.0/BouncyCastle 1.87 und `volumeId` (0.24.8); Room-Datenbankversion 12). Maßgeblich ist der Quellcode; `docs/DECISIONS.md` liefert Hintergründe (DEC-IDs). Geplantes steht ausschliesslich in Abschnitt 14 und ist dort als solches gekennzeichnet.

> Hinweis: Die frühere `docs/ARCHITECTURE.md` enthielt nur den Arbeitsauftrag für diese Dokumentation, keine Architektur. Sie wurde daher ersetzt.

Sichtbarer App-Name: **LeoSync**. Repo, Paket (`com.sync2pc.app`), DB-Name (`sync2pc.db`) und Keystore-Alias heissen bewusst weiter *Sync2PC* (DEC-008; Änderung bedeutet Datenverlust bzw. eine neue App). **Seit 0.19.0 (DEC-286):** Die `applicationId` ist auf `ch.leo.sync` (Debug `ch.leo.sync.debug`), der `namespace` und damit alle Kotlin-Pakete bleiben `com.sync2pc.app`; Umzug der Daten nur über Export/Import.

---

## 1. Projektüberblick

LeoSync ist eine Android-App (minSdk 29, targetSdk/compileSdk 36), die Dateien vom Handy über SMB2/SMB3 auf eine Windows-Freigabe überträgt. Es gibt zwei **Profiltypen** (`ProfileType` in `app/src/main/java/com/sync2pc/app/data/Entities.kt`):

| Typ | Engine | Handy-Zugriff | Ablage auf dem PC |
|---|---|---|---|
| `PHOTOS` (Bildordner) | `SyncEngine` | MediaStore | `Jahr\Monat[ - Land]\` (V1, Standard) oder V2/V3, pro Profil wählbar (DEC-209); Richtung nur Handy → PC |
| `MIRROR` (normaler Ordner) | `MirrorEngine` | Storage Access Framework (`LocalTree`) | 1:1, Richtung Handy → PC, PC → Handy oder beidseitig |

**Technik:** Kotlin, Jetpack Compose (Material 3), Room (KSP), WorkManager, smbj, AndroidX ExifInterface, Coroutines. Kein DI-Framework, keine ViewModels, kein Navigation-Component (siehe Abschnitt 9). Der Code ist ein einzelnes Gradle-Modul `app`.

Die Fachlogik des Abgleichs steht in `docs/SYNC-ENGINE.md`, das Datenmodell in `docs/DATA-MODEL.md` – hier nur die Struktur.

---

## 2. Gesamtarchitektur

Schichten (von oben nach unten): **UI** → **Steuerung/Auslöser** (Scheduler, Worker, Receiver) → **Engines** → **SMB / Handy-Zugriff** und **Persistenz**. Quer dazu: Benachrichtigungen, Diagnose, Lokalisierung.

```mermaid
flowchart TD
    subgraph UI["ui/ (Compose, MainActivity)"]
        Main[MainActivity + AppRoot<br/>Screen-Zustand]
        Screens[Home / Profile / Trash / FreeSpace /<br/>Log / Stats / Settings / Decisions / Conflicts …]
    end

    subgraph Trigger["Auslöser (sync/)"]
        Sched[SyncScheduler]
        Recv[WifiNetworkReceiver<br/>BootReceiver]
        TW[TriggerWorker]
        Pause[PauseService]
    end

    SW[SyncWorker<br/>CoroutineWorker, SyncGate]

    subgraph Engines
        SR{{SyncRunner}}
        SE[SyncEngine<br/>Bildordner]
        ME[MirrorEngine<br/>Ordner-Spiegelung]
    end

    subgraph Handy["Handy-Zugriff"]
        MS[media/ MediaScanner +<br/>MediaAnalyzer + geo/]
        LT[mirror/LocalTree<br/>SAF]
    end

    SMB[smb/SmbSession<br/>smbj]
    PC[(Windows-Freigabe)]

    subgraph Persist["Persistenz (data/)"]
        Room[(Room: AppDatabase / SyncDao)]
        GS[GlobalSettings +<br/>SharedPreferences]
        Cred[CredentialCrypto<br/>Android Keystore]
    end

    Notif[sync/Notifications]
    Misc[diag/ · backup/ · l10n/]

    Main --> Screens
    Screens -->|enqueueManual, pause, resume| Sched
    Screens -->|Flow / DAO| Room
    Screens --> GS
    Recv --> Sched
    TW --> Sched
    Sched -->|WorkManager| SW
    SW --> SR
    SR -.-> SE
    SR -.-> ME
    SE --> MS
    ME --> LT
    SE --> SMB
    ME --> SMB
    SMB --> PC
    SE --> Room
    ME --> Room
    SMB --> Cred
    SW --> Notif
    SW --> Pause
    SW --> GS
    Screens --> Misc
```

Zentrale Schnittstellen:

- **`SyncRunner`** (`sync/SyncRunner.kt`): gemeinsames Interface der beiden Engines (`run()`, `preview`, `connectionFailed`, `wifiLost`, `blocked`, `newConflicts`, `spaceShortage`, `nextYoungFileAt`). `SyncWorker` kennt nur dieses Interface.
- **`SyncDao`** (`data/SyncDao.kt`): einziger DB-Zugang; liefert für die UI `Flow`s (`profilesFlow()`, `decisionsFlow()` …).
- **`SmbSession`** (`smb/SmbSession.kt`): einziger Ort mit smbj-Aufrufen. Seit 0.13.0 führt ein einziger Anmeldeweg (`connectChecked`: connect → PC-Kennung prüfen → `authenticate`) die Prüfung der PC-Kennung aus (DEC-204, `docs/SYNC-ENGINE.md` 6.0); die Datenbank erreicht `SmbSession` nur über die Schnittstelle `PcStore` (`RoomPcStore`, gesetzt in `App.kt`). Seit 0.15.0 baut die gemeinsame Fabrik `smbConfigFor` die `SmbConfig` für alle drei Verbindungsstellen (`open`, `checkPc`, Freigabenliste) abhängig von der Verschlüsselungsstufe des Profils (DEC-222).
- **`GlobalSettings`** (`data/GlobalSettings.kt`): profilübergreifende Einstellungen und Zustandsmerker (SharedPreferences „global“).
- **`Notifications`** (`sync/Notifications.kt`): einziger Ort, der Benachrichtigungen erzeugt; öffnet die UI über Intent-Extra `EXTRA_OPEN`.

---

## 3. Verzeichnis- und Modulstruktur

```
LeoSync/                    Arbeitsordner, Documents\Leo\LeoSync
  app/                      einziges Gradle-Modul
    build.gradle.kts        Abhängigkeiten, Versionierung (version.properties), Signierung (keystore.properties)
    proguard-rules.pro      R8-Keep-Regeln (smbj, dcerpc, BouncyCastle …)
    schemas/…AppDatabase/   exportierte Room-Schemas 1.json–12.json (für MigrationTest)
    src/main/
      AndroidManifest.xml
      assets/geo/countries.geojson   Natural-Earth-Länderdaten (Offline-Ländererkennung)
      java/com/sync2pc/app/          Kotlin-Quellcode, siehe unten
      res/values, values-de           Texte (strings_*.xml je Bereich, Deutsch + Englisch), themes
      res/layout                      nur RemoteViews der Benachrichtigungen
      res/xml                         file_paths (FileProvider), locales_config
    src/test/…              JVM-Unit-Tests (Reine Logik)
    src/androidTest/…       9 instrumentierte Klassen (MigrationTest, MsgInstrumentedTest, PcGuidDaoTest, ConflictDaoTest,
                            SchedulerWiringTest, SyncWorkerGateTest, ContentTriggerArmTest, CredentialCryptoInstrumentedTest,
                            EncryptionStatusForgetTest)
  docs/                     Dokumentation (DECISIONS, SYNC-ENGINE, DATA-MODEL, TESTING, …)
  tools/                    PowerShell/C#-Werkzeuge: Builder (build.ps1), Icons/Animation, Geodaten,
                            Übersetzungstabelle (das PC-Import-Werkzeug LeoSync-Import.* entfiel mit 0.24.3, DEC-068)
  build.md, README.md, PATCHNOTES.md, PRIVACY_*.md
  version.properties        VERSION_MAJOR/MINOR/PATCH
```

Pakete unter `app/src/main/java/com/sync2pc/app/`:

| Paket | Aufgabe |
|---|---|
| (Wurzel) | `App.kt` – Application |
| `ui/` | Compose-Oberfläche, Navigation, Berechtigungs-UI |
| `sync/` | Auslöser, Worker, Bildordner-Engine, Benachrichtigungen, Löschen, „Speicher freigeben“ (Fotos), WLAN |
| `mirror/` | Ordner-Spiegelung: Engine, SAF-Zugriff, Schutzbremse, Papierkorb, Wiederherstellen |
| `smb/` | SMB-Verbindung (smbj) |
| `data/` | Room, Entitäten, DAO, Einstellungen, Passwort-Verschlüsselung, reine Profil-Logik |
| `media/` | MediaStore-Scan, EXIF/Video-Metadaten, Datum aus Dateinamen |
| `geo/` | Offline-Ländererkennung (Punkt-in-Polygon) |
| `diag/` | Diagnose, Absturzberichte, Hersteller-Hinweise |
| `backup/` | Export/Import von Profilen und Einstellungen |
| `l10n/` | Sprache (DE/EN) und Textzugriff ausserhalb von Compose |

---

## 4. Datei- und Klassenübersicht

Legende Relevanz: **●** zentral, **○** unterstützend. Pfade relativ zu `app/src/main/java/com/sync2pc/app/`. „Rein“ = ohne Android-Abhängigkeit und per Unit-Test abgedeckt.

### 4.1 Wurzel und `data/`

| Datei | Verantwortlichkeit / Inhalt | Zusammenarbeit | Rel. |
|---|---|---|---|
| `App.kt` | `Application.onCreate`: `CrashReporter.install`, `GlobalSettings.applyInstallDefaults`, `Texts.init`, `Notifications.createChannels`, `SyncScheduler.setupAll`; `onConfigurationChanged` lädt Texte neu | diag, l10n, sync | ● |
| `data/AppDatabase.kt` | Room-Datenbank `sync2pc.db`, Version 12, 10 Entitäten, Migrationen 1→2 … 11→12, **kein** `fallbackToDestructiveMigration` | `SyncDao`, `schemas/` | ● |
| `data/Entities.kt` | Alle Entitäten und Enums: `Profile`, `SyncedFile`, `MirrorState`, `MirrorConflict`, `PendingRestore`, `FolderMapping`, `PendingDecision`, `MediaInfo`, `SyncRun`, `LogEntry`; `ProfileType`, `SyncDirection`, `DeleteMode`, `VerifyLevel`, `ConflictMode`; Konstanten `RunStatus`, `DeleteState`, `ConflictResolution`; `FolderLayout` (8 Codes, `switchCountry`, `choices`, DEC-299), `SmbEncryption` | überall | ● |
| `data/SyncDao.kt` | Alle Abfragen (Flows für die UI, suspend-Funktionen für Engines) | Room | ● |
| `data/GlobalSettings.kt` | Profilübergreifende Einstellungen und Zustandsmerker (Pause `pausedUntil`/`manualOnly`, `resumeOnWifi`, `shareRetryAt`, `deferredStart` (Nachlauf-Merker), `awaitingFirstStart`, `createdHereAwaiting` (0.29.15: selbst angelegte wartende Profile, nicht im Import-Tipp), `folderCheckMinutes`, `folderFollowUpIdleUntil`, `pcNotified`, `encNotified`, `colorMode` (0.22.0), `homeCountryIso` (`String?`, drei Zustände, 0.23.0), Benachrichtigungs-Schalter …) | Scheduler, Worker, UI | ● |
| `data/ProfileState.kt` (0.21.2) | `ProfileState.forgetAll` entfernt alle profilbezogenen Merker zentral (Schlüsselmuster in `ProfileKeys`, seit 0.23.6 auch `upload_identity`; DEC-300); aufgerufen von `PendingProfileDelete` und beim Import «Ersetzen» | `PendingProfileDelete`, `BackupManager` | ○ |
| `data/HomeCountry.kt` (0.23.0) | Reine Logik des Heimatlandes: drei Zustände (fehlt / leer = «Kein Heimatland» / Code), `normalize`, Migration auf CH für bestehende Installationen (DEC-302) | `GlobalSettings`, `SyncEngine`, UI | ○ rein |
| `data/ChangeConfirm.kt`, `data/NumberInput.kt`, `data/ProfileNames.kt`, `data/RunTexts.kt` | Reine Hilfslogik: Bestätigung bei Änderungen, Zahleneingabe, Profilnamen (Eindeutigkeit), Lauftexte | UI | ○ rein |
| `data/FolderLayoutGuard.kt` | Sperrregel der Ordnerstruktur: ab dem ersten Sync gilt immer der gespeicherte Wert (auch für den Länder-Schalter); unbekannte Codes werden normalisiert | `SyncDao.updateProfile` | ○ rein |
| `data/CredentialCrypto.kt` | Ver-/Entschlüsselung der SMB-Passwörter mit nicht exportierbarem Android-Keystore-Schlüssel; `encrypt` und `decryptResult` Ok/Unreadable/Unavailable (0.17.5; das alte `decrypt` entfiel mit 0.24.3), `PasswordKeep` (Chiffretext behalten, 0.19.9) | `SmbSession`, `BackupManager` | ● |
| `data/CredentialGroups.kt` | Gruppiert Profile mit gleichen Zugangsdaten (Übernehmen im Profilformular) | `ProfileScreen` | ○ rein |
| `data/ProfileOverlap.kt` | Erkennt identische/überlappende Profile (IDENTICAL, PARTIAL); bei Fotoprofilen mit gleichem Ziel und anderer Ordnerstruktur blockiert (DEC-209) | `ProfileScreen`, `BackupManager` | ○ rein |
| `data/ProfileWizard.kt` | Schrittfolge des Profil-Assistenten | `ProfileScreen` | ○ rein |
| `data/RunGrouping.kt` | Fasst aufeinanderfolgende „Nichts zu tun“-Läufe im Verlauf zusammen (`LogItem`) | `LogScreen`, `RunSummary` | ○ rein |

### 4.2 `sync/` – Auslöser, Worker, Bildordner-Engine

| Datei | Verantwortlichkeit / Inhalt | Zusammenarbeit | Rel. |
|---|---|---|---|
| `sync/SyncScheduler.kt` | Alle WorkManager-Aufträge und Auslöser: `enqueueAuto/Manual/FollowUp/Resume`, `enqueueShareRetry`, `armContentTrigger` (MediaStore-Content-URI-Trigger), `scheduleSafetyNet` (6 h), `onOffWifiChanged` (Neuplanung und Verwerfen der Wartezeit bei Wechsel von `syncOffWifi`, auch nach Sicherung einspielen), `scheduleRemotePoll`/`updateRemotePoll`, `enqueueManualFor` (Wiederholen je Meldungsgruppe, DEC-296), `enqueueSkipFollowUp`/`planSkipFollowUp`, `enqueueDeferred` (Nachlauf), `armRunGuard`/`disarmRunGuard` (Wächter `sync-run-guard`, 10 min, DEC-297), `pause/pauseForever/resume/cancelAll`, `setupAll` | `SyncWorker`, `TriggerWorker`, `WifiHelper`, `StaleCheck` | ● |
| `sync/SyncWorker.kt` | `CoroutineWorker`; ein Lauf für alle passenden Profile: Pause/Wartebedingungen prüfen, Netzart prüfen (WLAN immer; mobile Daten/VPN nur mit Schalter und ohne Roaming), Vordergrund früh anfordern (`ForegroundCheck`), PC-Erreichbarkeit testen (bekannte Netze steuern die Zahl der Versuche), PC-Kennung vorab prüfen (alle Profile mit Host), Meldungen in `ProblemStore`, je Profil `SyncRunner` wählen und ausführen, Wächter-Auftrag, Abschluss-Benachrichtigungen, Folgeaufträge; `SyncGate` (seit 0.15.0, ersetzt den globalen `Mutex`) gegen parallele Läufe mit Nachlauf-Merker (DEC-221) | `SyncEngine`, `MirrorEngine`, `Notifications`, `PauseService`, `TransferLocks`, `GuardStore` | ● |
| `sync/SyncRunner.kt` | Interface beider Engines | Worker, Engines | ● |
| `sync/SyncEngine.kt` | Bildordner-Lauf pro Profil: Scan → bekannte Dateien per DB aussortieren → Analyse + Zielordner (sequenziell) → parallele Uploads (je eigene SMB-Verbindung), Verifikation, Log. Enthält `SyncProgress`, `PreviewEntry` | `MediaScanner`, `MediaAnalyzer`, `TargetResolver`, `SmbSession`, `PartialHash`, `DeletionManager`, DAO | ● |
| `sync/TargetResolver.kt` | Bestimmt den Zielordner je Ordnerstruktur des Profils (V1/V2/V3, `FolderLayout`, DEC-209): gespeicherte Entscheidung, Standardname, umbenannte Ordner → Rückfrage. Enthält die Schnittstelle `MappingStore` (Tests: Fake, Produktion: `SyncDao`) | `SyncEngine`, `FolderNames`, `CountryLookup`, `MonthFolderSearch` | ● |
| `sync/MonthFolderSearch.kt` | Vorlagenunabhängige Suche aller Ordner eines Monats für die Duplikatsuche; `locate` zerlegt gespeicherte PC-Pfade (Jahr + 1–2 Ordner) | `TargetResolver`, `SpaceFreer.RemoteFinder` | ○ rein |
| `sync/FolderNames.kt` | Namensregeln für Zielordner/-dateien | `TargetResolver`, `SyncEngine` | ○ rein |
| `sync/ExtraFolders.kt` (0.26.0) | Zusatzebenen Quelle und Typ unter der Ordnerstruktur eines Fotoprofils (DEC-310) | `SyncEngine`, `TargetResolver`, `SpaceFreer` | ○ rein |
| `sync/PcFinder.kt` (0.26.0) | PC-Suche im Heimnetz (nur auf Antippen, nur WLAN, ohne Anmeldung) und Entscheidung «PC neu suchen» (DEC-309); Kandidaten und Ablauf rein, Netzprüfung Android; seit 0.30.0 Windows-Treffer zuoberst und Rechnername als Ersatzname, nur Anzeige (DEC-338) | `ui/PcSearchDialog`, `SmbSession.probePc` | ● |
| `sync/PcMove.kt` (0.26.0) | Host-Wechsel nach «PC neu suchen»: betroffene Profile und neuer Zielpfad (DEC-309) | `SyncDao.moveHost` | ○ rein |
| `sync/LastSync.kt` (0.28.0) | «Letzte Synchronisierung» mit Umfang und «Zuletzt gesichert» je Profil: Regeln `LastSyncRules`, Speicher `LastSyncStore` (Prefs `last_sync`, DEC-316) | `SyncWorker`, `App`, `ProfileState`, `ui/HomeScreen` | ○ Regeln rein |
| `MediaKeys` in `media/MediaScanner.kt` (0.25.16) | Schlüssel des Foto-Sync-Stands, Zusatz `~<ID>` bei gleichem Ordner und Namen (DEC-311) | `MediaScanner`, `SpaceFreer` | ○ rein |
| `sync/PartialHash.kt` | Teil-Prüfsumme und Prüfstufen (`levelRegions`) für Duplikat- und Upload-Prüfung | `SyncEngine`, `MirrorEngine`, `SmbSession` | ● |
| `sync/PendingCheck.kt` | Netzwerkfreie Prüfung, ob Fotos übertragungsbereit warten (spart Akku, vermeidet PC-Kontakt) | `SyncWorker`, `StaleCheck` | ○ |
| `sync/DeletionManager.kt` | Löschen/Papierkorb der Handy-Quelle nach verifiziertem Upload (Android 10 direkt, 11+ per Systemdialog) | `SyncEngine`, `MainActivity` | ● |
| `sync/SpaceFreer.kt` | „Speicher freigeben“ für Bildordner (nach Einzelprüfung auf dem PC, Live-Foto-Paare gemeinsam) | `FreeSpaceScreen`, `FreeRules` | ● |
| `sync/FreeRules.kt` | Auswahlregeln (Alter, Ordner, Typ, Grösse, Ausnahmen) für „Speicher freigeben“ | `SpaceFreer`, `FolderFreer`, UI | ○ rein |
| `sync/Notifications.kt` | Kanäle (`sync_progress`, `sync_alerts`), Fortschritt/Foreground-Info, Zusammenfassungen, Hinweise; Intent-Extras `EXTRA_OPEN`/`OPEN_*` | Worker, `MainActivity` | ● |
| `sync/PauseService.kt` | Foreground-Service (`dataSync`) „Pausiert – wartet auf WLAN“ nach WLAN-Unterbruch; `PausePolicy` (Eigengrenze 30 min ab Android 15, `mayStart`; DEC-294) | `SyncWorker`, `SyncScheduler` | ● |
| `sync/SyncGate.kt` | Reine Klasse (0.15.0, DEC-221): prozessweite Sync-Sperre und persistenter Nachlauf-Merker unter einer gemeinsamen `synchronized`-Sperre; Entscheidungslogik per `SyncGateTest` geprüft | `SyncWorker`, `SyncScheduler` | ○ |
| `sync/PresenceCheck.kt` | Prüfung «bereits vorhanden» bei Löschmodus ≠ KEEP mindestens auf Stufe «Mittel» (0.15.0, DEC-223) | `SyncEngine` | ○ |
| `mirror/ContentCompare.kt` | Vollständiger Hash-Vergleich beider Seiten für Dateien über 32 MB, abbrechbar mit Fortschritt (0.15.0, DEC-223) | `MirrorEngine`, `FolderFreer` | ○ |
| `sync/Receivers.kt` | `WifiNetworkReceiver` (System-Callback; wartet bis 6 s auf aktives WLAN und löst bei jedem WLAN aus, kein SSID-Abgleich), `BootReceiver` (nur `BOOT_COMPLETED`/`MY_PACKAGE_REPLACED`, `exported=false`) | `SyncScheduler`, `WifiHelper` | ● |
| `sync/WifiHelper.kt` | `currentNetFingerprint` (bekannte Netze), `isOnWifi`, `isOnMobileOrVpn`, `isRoaming`, `onAllowedNetwork`, `offWifiSyncActive`, `skippedForRoaming`, Registrierung des `NetworkCallback` über `PendingIntent`; ruft `NetworkRules` auf | Receiver, Worker, Scheduler | ● |
| `sync/NetworkRules.kt` | Reine Netzentscheidungen (seit 0.11.7, DEC-126): `onAllowedNetwork`, `offWifiSyncActive`, `skippedForRoaming` (mit `roaming`), `retryMinutes` (30 min / 2 min / 2 h ausserhalb WLAN), `reachabilityWaits(manual, offWifi, knownNet, fullAttemptsDue)`, `fullAttemptsDue` (Wegfall von `needsWifiName`, `eligible`, `mayContinue`, `wifiTriggerMatches`, `learnNetOk` mit 0.19.0) | `WifiHelper`, `SyncWorker`, `Receivers`, `PauseService` | ○ |
| `sync/KnownNets.kt` | `KnownNets`, `KnownNetStore` (Prefs `known_nets`, höchstens 5 je Profil): bekannte Netze steuern nur den Aufwand der Erreichbarkeitsversuche, kein Vertrauen (DEC-287) | `SyncWorker`, `NetworkRules`, `ProfileScreen` | ○ |
| `sync/SyncDecisions.kt` | `SyncDecisions`, `InterruptMarker`: reine Worker-Entscheidungen und früher Unterbruch-Merker (0.20.3) | `SyncWorker` | ○ rein |
| `sync/FollowUpPlan.kt`, `sync/SkipFollowUp.kt` | Planung von Folgeläufen und des Folgelaufs nach übersprungenen Dateien (Bremse 6 h, `folderFollowUpIdleUntil`) | `SyncScheduler` | ○ rein |
| `sync/PcIdentity.kt` | PC-Erkennung per SMB-Server-GUID (seit 0.13.0, DEC-204): `PcCheckMode.parse` liefert seit 0.19.0 immer `GUID` (`WIFI`/`BOTH` nur für alte Sicherungen), `PcAccess` (`AUTO`/`USER`/`SETUP`, `SETUP` als einzige lernende Art, DEC-205), `PcDecision` (ALLOW, ALLOW_AND_LEARN, UNKNOWN, CHANGED, NO_ID; kein `WRONG_NET` mehr), reine Regel `PcIdentity.decide` (ohne `learnNetOk`), `PcEditorRules` (Editor-Regeln, z. B. `keepStoredOnSave`), `PcIdentityException` (kein Netzwerkfehler) | `SmbSession`, `SyncWorker`, `NetworkRules`, `Profile` | ○ |
| `sync/TriggerWorker.kt` | Leichtgewichtiger Auslöser (neue Medien, Sicherheitsnetz, PC-Abfrage, Pausenende): stellt nur einen Sync ein | `SyncScheduler` | ○ |
| `sync/StaleCheck.kt` | Tägliche Erinnerung „lange nicht gesichert“ (`StaleCheckWorker`); meldet seit 0.23.5 auch bei fehlendem Medienzugriff (`stale_no_access`) |
| `sync/MediaAccess.kt` (0.23.5) | `MediaAccess`, `MediaAccessLevel` (voll/teilweise/keiner): Vorprüfung in `SyncEngine.run` vor dem Scan; Fehler `ProblemKind.MEDIA_ACCESS` (Aktion `ProblemAction.OPEN_APP_SETTINGS`); ohne vollen Zugriff kein Löschstatus (`DeletionManager`) und kein Freigeben (`SpaceFreer`) | `SyncEngine`, `SyncWorker`, `StaleCheck`, `Problems`, `DeletionManager`, `SpaceFreer` | ○ |
| `sync/LoginPause.kt` (0.24.6, DEC-306) | Pause nach abgelehnter Anmeldung je PC und Konto (Prefs `login_pause`, Schlüssel SHA-256 von PC\|Benutzer\|Domäne, 24 h); zentrale Sperre in `smb/PcLogin.connect`, `SmbSession.loginPause`, `pcAccess` der Engines (Standard `AUTO`); Benutzeraktionen sofort | `PcLogin`, `SmbSession`, Engines, `SyncWorker` | ● |
| `sync/ExclusiveRun.kt` (0.24.1) | Exklusivvorgänge (Profil löschen, «Ersetzen», «Sync-Stand zurücksetzen») nur bei freiem `SyncGate`; `SyncGate` dient als Exklusivsperre | `ProfileScreen`, `HomeScreen`, `BackupManager`, `SyncWorker` | ○ | `PendingCheck`, `Notifications` | ○ |
| `sync/TransferLocks.kt` | WLAN-/CPU-Wakelock nur während eines Laufs | `SyncWorker` | ○ |
| `sync/Errors.kt` | Klassifiziert Netzwerk- gegenüber Datei-Fehlern; verständliche Fehlermeldungen (`friendlyError`) | Engines, UI | ● |
| `sync/RunSummary.kt` | Kurztext eines Laufs für Verlauf und Benachrichtigung; `NOT_IDLE_KEYS` (Schlüssel, die einen Lauf „nicht ruhig“ machen, für `RunGrouping.isIdle`) | Engines, `RunGrouping` | ○ rein |
| `sync/Problems.kt` | Meldungen je Ursache: `ProblemKind` (Stufen 1 bis 5), `ProblemStore` (Prefs `problems`, je Profil ein Eintrag), `ProblemGrouping` (DEC-296). Seit 0.29.14: Die Meldung zum verlorenen Zugriff auf den Handy-Ordner (`PHONE_FOLDER_LOST`) leitet die Startseite allein aus der Berechtigung ab; gespeicherte Einträge dieser Art blendet sie aus (`ProblemKinds.shownFromPermissionOnly`) | `SyncWorker`, `ui/MessagesCard.kt` | ● |
| `sync/ForegroundCheck.kt` | Prüft per `ActivityManager.getRunningServices`, ob ein Lauf im Vordergrund läuft (DEC-297) | `SyncWorker` | ○ |

### 4.3 `mirror/` – Ordner-Spiegelung

| Datei | Verantwortlichkeit / Inhalt | Zusammenarbeit | Rel. |
|---|---|---|---|
| `mirror/MirrorEngine.kt` | 3-Wege-Abgleich Handy (L) / PC (R) / letzter Stand (S), Planung über `MirrorPlanner.decide` (seit SYNC-20261111-163; `typealias Kind = PlanKind`), Phasen, Umbenennen/Verschieben (`detectRenames`/`executeRenames`), Papierkorb, vorgemerkte Wiederherstellungen/Leerungen, `tidyUp` (Aufräumen nach vollständigem Lauf, 0.21.2); Papierkorb-Konstanten: `TRASH_DIR = "@LeoSync-Bin"` (seit 0.16.33, DEC-260), `DOT_TRASH_DIR` (`.LeoSync-Bin`, PC-Rückfall), Altnamen `.LeoSync-Papierkorb`, `.Sync2PC-Papierkorb` | `MirrorPlanner`, `LocalTree`, `SmbSession`, `MirrorGuard`, `TrashPolicy`, `TransferPlan`, `FileFilter`, DAO | ● |
| `mirror/MirrorPlanner.kt` | Reine Entscheidungstabelle: `PlanKind` (UPLOAD, DOWNLOAD, TRASH_LOCAL, TRASH_REMOTE, RECORD, DROP, CONFLICT, KEEP_BOTH), `MirrorPlanner.decide` mit `overruledDeletion` (geänderte Gegenseite schlägt Löschung, nur `BOTH` mit `propagate`) | `MirrorEngine` | ● rein |
| `mirror/RenameMatcher.kt`, `mirror/NameRules.kt` | Erkennung umbenannter/verschobener Dateien und Ordner (eindeutiges Paar mit Inhaltsprüfung, `thoroughHash`, `renameDir`, `relocate`, 0.18.0); Namensregeln (Windows-unzulässige Namen, Kollisionen, «keine Änderungszeit») | `MirrorEngine` | ○ rein |
| `mirror/TransferIntegrity.kt`, `mirror/TransferResume.kt`, `mirror/UploadVerdict.kt`, `mirror/DownloadEnd.kt` | Übertragungsintegrität (0.17.4, DEC-274/-276): gespeicherte Identität (Prefs `download_identity`, `DownloadIdentities`; seit 0.23.6 auch für Uploads: Prefs `upload_identity`, `UploadIdentities`, `uploadResumeOffset`, Schlüssel `<profilId>\|<Zielpfad klein>`, Wert `<Grösse>\|<Änderungszeit ms>` der Handy-Datei), Fortsetzen nur mit Identität, Teil-Hash, Zielprüfung vor dem Ersetzen (`TargetChangedException`), Upload-Urteil | `MirrorEngine`, `SyncEngine`, `LocalTree` | ● |
| `mirror/TempCleanup.kt` | `TempCleanup`, `IdentityCleanup` (0.21.2, DEC-300): verwaiste `.leotmp` und alte `.s2ptmp` (älter 7 Tage, nicht im Papierkorb, nicht geplant) und Identitäten nicht geplanter Pfade nach vollständigem Lauf entfernen | `MirrorEngine`, `SyncEngine` | ○ rein |
| `mirror/HelperFiles.kt` (0.25.9, DEC-314) | Endungen der Hilfsdateien: `.leotmp`, `.leoold`; die alten `.s2ptmp`, `.s2pold` werden weiter erkannt | `LocalTree`, `TempCleanup`, Papierkorb, Wiederherstellung | ○ rein |
| `mirror/FolderChange.kt`, `mirror/ConflictName.kt`, `mirror/PendingIntervention.kt` | Änderung der Ordnerauswahl erkennen, Namen von Konfliktkopien, Eingriffsregister (`InterventionRegistry`) | `MirrorEngine`, UI | ○ |
| `mirror/PcTrashMover.kt`, `mirror/PcTrashNameMemory.kt`, `mirror/TrashMigration.kt`, `mirror/TrashMigrationSides.kt`, `mirror/TrashNoMedia.kt`, `mirror/TrashViewRules.kt` | PC-Papierkorb: Rückfall `.LeoSync-Bin` (Merker `trashname`), Übernahme `.LeoSync-Bin` → `@LeoSync-Bin` vor dem Einlesen, `.nomedia`, Regeln der Papierkorb-Ansicht | `MirrorEngine`, `RestoreManager`, `TrashScreen` | ○ |
| `mirror/LocalTree.kt` | Zugriff auf den freigegebenen Handy-Ordner (SAF/`DocumentsContract`), Einlesen, Kopieren, Ersetzen (Recovery der alten Version `.leoold`/`.s2pold`; eine überholte kommt seit 0.25.9 in den Papierkorb), Exceptions (`ChangedDuringRunException`); `relocate` (Ordner umbenennen, 0.18.0), `realName` (`.trashed-*`, 0.20.7), `OldFileRecovery`, Schutz gegen eigenmächtig umbenannte Ordner (0.19.8) | `MirrorEngine`, `FolderFreer`, `RestoreManager` | ● |
| `mirror/MirrorGuard.kt` | Schutzbremse (seit 0.24.0 auch `GuardKind.MASS_CHANGE`, `Guard.massChange`, `Choice.CHANGE_ANYWAY`, Einmalfreigabe `allowChange_<profilId>`, DEC-303): `GuardPolicy` (rein), `GuardStore` (SharedPreferences „guard“, auch `volume_<id>`), `FolderCheck` (Stichprobe), `VolumeStamp`/`VolumeCheck` (Laufwerkskennung, `GuardKind.VOLUME_CHANGED`, DEC-284; seit 0.24.8 zusätzlich `VolumeStamp.volumeId` mit Seriennummer und Erstellungszeit des Datenträgers, `GuardStore` `volumeId_<id>`, DEC-307), `MirrorGuard.Choice` (auch `ACCEPT_VOLUME`) | `MirrorEngine`, `SyncWorker`, `HomeScreen`, `ProfileScreen` | ● |
| `mirror/VolumeGate.kt` (0.29.2, DEC-284) | Gemeinsamer Einstieg `openChecked` für alle Wege mit Dateioperationen oder Löschfreigaben beider Profiltypen: Sitzung öffnen und Laufwerk prüfen; bei Abweichung `VolumeChangedException` (kein Netzwerkfehler). Regel `VolumeCheck.decide`, Speicher `GuardStore` (`VolumeMemory`) | `MirrorEngine`, `SyncEngine`, `DeletionManager`, `SpaceFreer`, `FolderFreer`, `RestoreManager`, `TrashCleaner` |
| `mirror/TargetFolderGate.kt` (0.29.4, DEC-319) | Fotoprofile: hält an, wenn trotz Sicherungen der Zielordner fehlt oder leer ist (`REMOTE_MISSING`); Merker über `TargetMemory` (`GuardStore`) | `VolumeGate.openChecked`, `SyncEngine`, `DeletionManager`, `SpaceFreer` |
| `sync/PcWriteGate.kt` (0.29.5, 0.29.6, DEC-320) | Fehlendes Schreibrecht auf dem PC: Entscheidung über den Halt, Wiederherstellen des Sync-Stands bei abgewiesenem Zugriff, parallele Übertragungen ohne Abbruch beenden | `SyncEngine`, `MirrorEngine` |
| `sync/TargetNameChoice.kt` (0.29.6) | Wahl des Zielnamens einer Fotodatei (schon vorhanden oder freier Name), aus `SyncEngine` herausgelöst; liest nur | `SyncEngine` |
| `mirror/MirrorLock.kt` | Prozessweite Sperre: Papierkorb-Eingriffe warten auf laufenden Ordner-Sync | Engine, `TrashCleaner`, `FolderFreer` | ● |
| `mirror/RestoreManager.kt` | Papierkorb beider Seiten einlesen, Wiederherstellungen vormerken (`PendingRestore`), `RestoreFailures` | `TrashScreen`, `MirrorEngine.runRestores` | ● |
| `mirror/TrashCleaner.kt` | „Leeren“ und „Endgültig löschen“ (Handy sofort, PC sofort oder vorgemerkt) | `TrashScreen`, `PurgeStore`, `MirrorLock` | ● |
| `mirror/TrashPurge.kt` | Regeln (`PurgeRule`, `PurgeSides`), `TrashPurge` (rein), `PurgeStore` (SharedPreferences „purge“) | `TrashCleaner`, `MirrorEngine` | ○ |
| `mirror/TrashIndex.kt` | `TrashEntry`, Zuordnung von Papierkorb-Pfaden zu Originalpfaden | `RestoreManager`, UI | ○ rein |
| `mirror/TrashPolicy.kt` | Automatische Papierkorb-Frist (Datumsordner) | `MirrorEngine` | ○ rein |
| `mirror/LocalFiles.kt` (seit 0.16.5) | Schmale Handy-Schnittstelle nur für das Wiederherstellen: `find`, `stat`, `moveFile`, `moveToTrash`; `LocalTree` implementiert sie 1:1 (bewusst keine allgemeine Schnittstelle für ganz `LocalTree`, DEC-240) | `RestoreExecutor`, `LocalTree` | ○ |
| `mirror/RestoreExecutor.kt` (seit 0.16.5) | Ausgeführte Wiederherstellungen (`runRestores`/`rollbackRestore`), verhaltensgleich aus `MirrorEngine` ausgelagert; `RestoreHost` bündelt alles, was Datenbank, Zähler, Protokoll und Übertragung der Engine betrifft | `MirrorEngine`, `RemoteStore`, `LocalFiles`, `RestoreManager` | ● |
| `mirror/FolderFreer.kt` | „Speicher freigeben“ für Ordner-Profile Handy → PC | `FreeSpaceScreen`, `LocalTree`, `SmbSession` | ● |
| `mirror/FileFilter.kt` | Muster „Nur diese Dateien“ / „Ausschliessen“ | `MirrorEngine`, `PendingCheck`, `SyncEngine` | ○ rein |
| `mirror/NasSystemDirs.kt` (0.29.9) | Einzige Namensliste der NAS- und Windows-Systemordner, die nie gelesen und synchronisiert werden; `guardBasis` für Schutzbremsen | `FileFilter`, `MirrorEngine`, `MirrorGuard`, `TargetFolderGate`, `SpaceFreer`, `SmbSession`, Profil-Editor | ○ rein |
| `mirror/TransferPlan.kt` | Regeln für parallele Übertragungen des Ordner-Syncs (`smallFirst`; `resumeOffset` entfiel mit 0.23.6) | `MirrorEngine` | ○ rein |

### 4.4 `smb/`, `media/`, `geo/`

| Datei | Verantwortlichkeit / Inhalt | Zusammenarbeit | Rel. |
|---|---|---|---|
| `smb/SmbSession.kt` | `SmbTarget` (Pfad-Parser), `RemoteEntry`, `SmbSession`: `open`, `listShares` (dcerpc/srvsvc), `isReachable` (TCP 445), `checkPc` (Vorab-Prüfung ohne Anmeldung), `test`, Listen/Stat/Upload mit Temp-Datei `.leotmp`/Download/Move/Delete/`partialHash`; seit 0.13.0 einziger Anmeldeweg `connectChecked` (connect → PC-Kennung prüfen → `authenticate`, Lernen nach der Anmeldung), Hook `pcStore` | smbj, dcerpc, `CredentialCrypto`, `PcIdentity`, `PcStore` | ● |
| `smb/RemoteWalk.kt` (0.29.9) | Rekursives Einlesen der Freigabe (`walkRemote`); jeder Fehler bricht ab, ein gesperrter Unterordner wird benannt (`SmbFolderDeniedException`) | `SmbSession` | ○ rein |
| `RemoteDirs`/`RemoteFiles`/`RemoteStore` in `SmbSession.kt` (seit 0.16.5; eine Datei `RemoteStore.kt` gibt es nicht) | Schnittstelle `RemoteStore : RemoteFiles, Closeable` mit den Schreib- und Strukturoperationen `dirExists`, `listRecursive`, `ensureDir`, `move`, `delete`, `deleteDir`, `contentHash`; `SmbSession` implementiert sie mit den vorhandenen Methoden und kennt zusätzlich `volumeStamp`, `thoroughHash`, `renameDir`, `deleteEmptyDir`, `levelHash`, `withRange`/`readAt`, `testDetailed`. `RemoteFiles` bleibt nur lesend (geringste Rechte für den Löschweg Fotos). `TrashCleaner`/`RestoreManager` nehmen `RemoteStore`. Entscheid und verworfene Alternativen: DEC-240 | `SmbSession`, `RestoreExecutor`, `TrashCleaner` | ○ |
| `smb/PcLogin.kt` | Anmeldelogik der PC-Erkennung (seit 0.13.1) hinter den Schnittstellen `PcLink`/`PcTransport` (Fake-testbar): connect → Kennung → Entscheidung → `authenticate` (einziger `authenticate`-Aufruf), Lernen/Neuvertrauen nach dem Commit; `PcSeen` (Host-Zwischenspeicher je Host und Lauf, nur Speicher). `SmbSession` ist dafür nur der smbj-Adapter | `SmbSession`, `PcIdentity`, `PcStore` | ● |
| `smb/PcNameGate.kt` (0.29.0, DEC-317; seit 0.29.2 mit Windows-Merkmal `pcIsWindows` für die stille Übernahme) | Prüfpunkt im Anmeldeaustausch (`GatedNtlmAuthenticator`, einziger angebotener Anmeldeweg): Die Anmeldeantwort entsteht erst, wenn der Rechnername aus der NTLM-Challenge zur Regel passt; `PcLogin` bleibt der einzige Weg zum Server. DFS muss in der smbj-Konfiguration ausgeschaltet bleiben, damit keine Anmeldung an diesem Prüfpunkt vorbei zu einem anderen Server führt (Vorgabe Development) | `SmbSession`, `PcLogin`, `PcIdentity` | ● |
| `sync/PcLearner.kt` | `PcLearner.learnAfterSave`: Lernen der PC-Kennung nach dem Speichern eines Profils (app-weiter Scope, nach dem DB-Schreiben, 30 s je SMB-Vorgang, Speichern gelingt immer; DEC-205) | `ProfileScreen`, `SmbSession`, `PcStore` | ○ |
| `smb/PcStore.kt` | Schnittstelle `PcStore` (Profil lesen, Kennung lernen, neu vertrauen) und `RoomPcStore` über `SyncDao` (`learnPcGuid`, `trustNewPcGuid`, `clearPcGuid`, seit 0.29.0 `renewPcGuidByName`, `updatePcNames` und der Diagnose-Merker `PcRenewNote`; seit 0.24.5 Lernen einmal je Host für alle Profile desselben PCs: `PcLearnPeers`, `learn`, `SyncDao.learnPcGuidIfEmpty`); hält `SmbSession` frei von Room (gesetzt in `App.kt`; Fake für Tests möglich) | `SmbSession`, `App`, `SyncDao` | ● |
| `smb/SessionGuard.kt` | Antwortprüfung je Verbindung: `SessionGuard`, `SigningPolicy`, `SigningStatus` (Prefs `sign_status`; DEC-292; seit 0.25.12 Signierung ab der ersten Verbindung mit Rückfall ohne Merker, DEC-315) | `SmbSession` | ● |
| `smb/SessionPolicy.kt`, `smb/DownloadEnd.kt` | Gast/anonym wird abgelehnt (DEC-283); Ende-Regeln des Downloads | `SmbSession` | ○ rein |
| `smb/EncryptionAuto.kt`, `smb/EncryptionStatus.kt` | Automatische Stufe «Erforderlich» (Prefs `enc_auto`, ruft auch `SigningStatus.forget`) und Merker der Verschlüsselung (Prefs `enc_status`) | `SmbSession`, `ProfileScreen` | ○ |
| `media/MediaProbe.kt`, `media/AndroidMediaProbe.kt` | Medienwerte (Dauer, Auflösung) für die Konfliktanzeige (DEC-291) | `MirrorEngine` (`probeRemote`) | ○ |
| `media/MediaScanner.kt` | Fotos/Videos über MediaStore (`MediaItem`, `FolderInfo`), `hasAddedSince` | `SyncEngine`, `PendingCheck`, UI | ● |
| `media/MediaAnalyzer.kt` | Aufnahmedatum (EXIF/Video-Metadaten → Dateiname → Änderungsdatum) und GPS; nutzt `MediaInfo`-Cache | `FilenameDateParser`, `CountryLookup`, ExifInterface | ● |
| `media/FilenameDateParser.kt` | Datum aus Dateinamen (IMG_…, PXL_…, WhatsApp …) | `MediaAnalyzer` | ○ rein |
| `geo/CountryLookup.kt` | Offline-Punkt-in-Polygon aus `assets/geo/countries.geojson`; `Country` mit Namen je Sprache; `allCountries` (Länderliste für die Heimatland-Auswahl, 0.23.0) | `MediaAnalyzer`, `TargetResolver` | ● |

### 4.5 `diag/`, `backup/`, `l10n/`

> **Historisch (0.19.0, DEC-286, Benutzerentscheid 2026-11-14):** Das frühere Paket `update/` (Selbst-Update über GitHub Releases) ist entfernt zusammen mit `REQUEST_INSTALL_PACKAGES`, `UPDATE_REPO`, der Update-Seite, `Screen.Update`, dem Einstellungsbereich «Updates» und den zugehörigen `GlobalSettings`-Schlüsseln; die Aktualisierung kommt über Google Play. Die in 0.19.x neuen Klassen stehen in 4.2 bis 4.4 und 4.6.

| Datei | Verantwortlichkeit / Inhalt | Rel. |
|---|---|---|
| `diag/Diagnostics.kt` | Diagnosetext ohne Passwörter (Gerät, Berechtigungen, Aufträge, Läufe), zufällige Geräte-ID | ● |
| `diag/Redactor.kt` | Maskiert und pseudonymisiert Diagnosedaten (Platzhalter je Export, Mustererkennung im Freitext); reine Kotlin-Klasse ohne Android, von `Diagnostics` genutzt (DEC-203, 0.12.4) | ● |
| `diag/CrashReporter.kt` | Uncaught-Exception-Handler, Absturzbericht lokal in Datei | ○ |
| `diag/VendorHints.kt` | Hersteller-spezifische Stromspar-Hinweise (OnePlus/Oppo/Realme, Samsung, Xiaomi, Huawei/Honor) | ○ |
| `backup/BackupCodec.kt` | Format `leosync-backup` (v1; seit 0.24.2 mit Export-Passwort Format 2 mit Prüfsumme `payload`/`crypto`/`mac`, `mac`, `aadFor`, `MAX_ITERATIONS` seit 0.24.5 1 000 000, DEC-304; Dateiendung seit 0.25.9 `.leo`, DEC-314), Serialisierung/Verschlüsselung (`BackupContent`, `ParsedBackup` mit `verified`, `ImportTrust`, `BackupException`) | ● rein |
| `backup/BackupManager.kt` | Export/Import: Profile, Einstellungen, Sync-Status; prüft Überlappung; prüft die Datei vor dem Schreiben (0.24.2); Merker erst nach erfolgreichem Abschluss (0.24.1); übernimmt PC-Kennungen nur aus bestätigter Datei, `ImportResult.confirmPc`/`withoutPassword`, `ExportResult.unreadablePasswords` (0.24.3/0.24.5) | ● |
| `l10n/Texts.kt` | Textzugriff ausserhalb von Compose (`Texts.init`, `str`, `plural`, `locale`); `Texts.Resolver` löst auch Ressourcen-Namen auf (`entryName`, `stringByName`, `pluralByName`, seit 0.12.0) | ● |
| `l10n/Msg.kt` | Meldung mit Kennung statt fertigem Text (JSON: Ressourcen-Name, Argumente, Mehrzahl, Verkettung); `render` in der aktiven Sprache mit Rückfalltext; gespeichert in `sync_runs.messageCode/triggerCode`, `log_entries.code` (seit 0.12.0, DEC-159/DEC-202) | ○ |
| `l10n/AppLanguage.kt` | Sprachwahl (System/DE/EN), `localized(context)`; SharedPreferences „lang“ | ○ |
| `l10n/TimeFormat.kt` | Datum und Uhrzeit nach den Systemeinstellungen des Handys | ○ |

### 4.6 `ui/`

| Datei | Verantwortlichkeit / Inhalt | Rel. |
|---|---|---|
| `ui/MainActivity.kt` | Einzige Activity (`singleTop`, Hochformat nur auf Telefonen; Tablets und Desktop-Fenster drehen frei, Mindestgrösse 360 × 480 dp, seit 0.25.0, DEC-152; `ui/WideLayout.kt`: Startseite ab 840 dp zweispaltig, übrige Seiten höchstens 720 dp breit). `sealed class Screen` (Navigationszustand), `AppRoot`, Splash, Intent-Verarbeitung (`Notifications.OPEN_*`), Löschfluss; `Screen` = Home, Settings, ProfileEdit, Decisions, Preview, Log, Stats, Conflicts, FreeSpace, Trash | ● |
| `ui/HomeScreen.kt`, `ui/HomeParts.kt` | Startseite: Status, Profile, Werkzeuge, Schutzbremse-Karten, Pause-Dialog; Profilkarte mit PC- und Verschlüsselungssymbol (WLAN-Symbol entfällt seit 0.19.9); `HomeStatus.kt` (Statusüberschrift und Vorrang) | ● |
| `ui/MessagesCard.kt`, `ui/MessagePager.kt` | Sammelkachel «Meldungen» (Blätterkachel, Passwort-Dialog je PC und Konto, Tipp-Seiten) und ihre Blätterlogik (DEC-296) | `sync/Problems.kt` | ● |
| `ui/ProfileScreen.kt`, `ui/ProfileCards.kt`, `ui/ProfileParts.kt` | Profil anlegen/bearbeiten (Assistent, Mirror-/Foto-Optionen, Freigaben- und Ordnerauswahl; `RemoteFolderPicker` kann seit 0.11.3 Ordner unterhalb einer Freigabe anlegen, `SmbSession.ensureDir`, DEC-192; Karte „PC-Kennung“ mit Status, „Verbindung testen“ mit Rückfrage bei Kennungswechsel; Ordnerstruktur-Karte (`FolderLayoutCard`) mit Länder-Schalter (DEC-299) und Pflichtauswahl des Heimatlandes (`ui/HomeCountryPicker.kt`, DEC-302); bekannte Netze (Anzahl, vergessen)) | ● |
| `ui/ProfileSaver.kt`, `ui/ProfileStatusIcons.kt`, `ui/ScreenLogic.kt`, `ui/SymbolText.kt`, `ui/InterventionPanel.kt` | Speichern des Profils, Statussymbole, reine Bildschirmlogik, Symbole im Text, Panel für Eingriffe (`InterventionRegistry`) | ○ |
| `ui/ProtectCards.kt` | Schutzkarten (Verschlüsselung/Signierung, DEC-288/-292); die Karten `BatteryTipCard`, `EncRejectedCard` und die Import-Checkliste (`ImportChecklistCard`) entfielen mit 0.24.3 bzw. 0.24.4 | ● |
| `ui/LeoSyncPalette.kt`, `ui/ColorMode.kt` (0.22.0) | Farbschema hell/dunkel (`LeoSyncPalette`, `LeoSyncExtraColors` über `LocalLeoSyncExtraColors`) und Farbmodus «Systemfarben» (`ColorModeState`, Einstellung `colorMode`); Kontrast per `PaletteContrastTest` geprüft (DEC-301) | `Common.kt` | ○ |
| `ui/SettingsScreen.kt` | Einstellungen in Rubriken (`SettingsSection`: NOTIFICATIONS, TRANSFER, PERMISSIONS, APP, DIAGNOSE); Seite «Sprache & Farben» (`appPage`: Sprache, `ColorsCard`, Länderordner/Heimatland `CountryFoldersCard`) und «Diagnose & Sicherung» (`diagnosePage`) seit 0.22.0 | ● |
| `ui/TrashScreen.kt` | Papierkorb: wiederherstellen, aufräumen | ● |
| `ui/FreeSpaceScreen.kt` | „Speicher freigeben“ mit Vorschau | ● |
| `ui/LogScreen.kt`, `ui/StatsScreen.kt` | Verlauf bzw. Statistik | ○ |
| `ui/DecisionScreen.kt`, `ui/ConflictScreen.kt`, `ui/PreviewScreen.kt` | Ordner-Rückfragen, Konflikte, Simulation | ● |
| `ui/BackupSection.kt` | Export/Import-UI | ○ |
| `ui/PendingProfileDelete.kt` | Prozessweiter Zustand „Profil wird gelöscht (Rückgängig)“; seit 0.24.1 `deferred`/`hiddenIds` (während eines Syncs wird das endgültige Löschen aufgeschoben, das Profil bleibt ausgeblendet); `SyncWorker` überspringt dieses Profil | ● |
| `ui/Permissions.kt`, `ui/PermissionRows.kt` | `PermNeeds`/`PermStatus` (seit 0.23.5 mit `mediaPartial` für «Nur ausgewählte Fotos»), Berechtigungsanzeige; `BatteryTip` (Akku-Tipp, Prefs `battery_tip`); `UnusedAppTip` (Tipp «Berechtigungen behalten» bei automatischem Berechtigungsentzug, Android 11+, über `PackageManagerCompat`; `HomePage.UnusedTip`) | ○ |
| `ui/FirstSync.kt` | Hinweise vor dem ersten Sync | ○ |
| `ui/Common.kt` | `LeoSyncTheme`, `LeoSyncExtraColors`, `ScreenScaffold` (Pflichtparameter `nav` seit 0.27.1), `Modifier.navRoot()`, `SectionCard`/`CollapsibleCard`, `SwitchRow`, Hinweis-Komponenten. **Navigations-Kennungen:** `testTag` nach `nav_<fenster>_<element>`, Fenstererkennung `nav_<fenster>_titel`. `navRoot()` (`testTagsAsResourceId`) steht an der Wurzel in `MainActivity` und zusätzlich an jedem Dialog, `DropdownMenu` und `ModalBottomSheet` (eigene Fenster); neue brauchen es ebenfalls | ○ |
| `ui/DogStatus.kt`, `ui/AppIcons.kt`, `ui/SplashScreen.kt` | Statusfigur, Icons, Startbild | ○ |

### 4.7 Tests und Konfiguration

- `app/src/test/java/com/sync2pc/app/` – Quelltext-Zählung 0.21.1 (Architecture, nicht ausgeführt): 81 Unit-Testklassen mit 858 `@Test` (0.21.2 bis 0.23.0 kommen laut Development weitere Klassen hinzu, z. B. `TempCleanupTest`, `ProfileKeysTest`, `PaletteContrastTest`, `ColorModeTest`, `HomeCountryTest`), plus `TestTexts` als Hilfsklasse. Abgedeckt sind die reinen Logikklassen sowie `StringsParityTest` (DE/EN-Textparität). Zahlen, Klassenliste und Ausführungsstand: `docs/TESTING.md`.
- `app/src/androidTest/java/com/sync2pc/app/` – 9 Klassen mit 49 `@Test` (Quelltext-Zählung 0.21.1, nicht ausgeführt): Room-Migrationen und DAOs auf Gerät/Emulator (Schemas aus `app/schemas`), WorkManager-Verdrahtung (`work-testing`), Keystore.
- `app/build.gradle.kts`, `proguard-rules.pro`, `AndroidManifest.xml`, `res/xml/*` – siehe Abschnitte 8 und 9.

---

## 5. Komponenten und Verantwortlichkeiten

- **Benutzeroberfläche (`ui/`)** – Darstellung und Eingabe. Liest Daten direkt über `SyncDao`-Flows und `GlobalSettings`, startet Arbeit nur über `SyncScheduler` oder die Helfer-Objekte (`SpaceFreer`, `RestoreManager`, `TrashCleaner`, …). Enthält keine Abgleichslogik.
- **Synchronisationssteuerung (`SyncScheduler`, `SyncWorker`, `TriggerWorker`, Receiver)** – entscheiden *ob und wann* gelaufen wird (Pause, Netzart, Erreichbarkeit, Wiederholungen). Sie entscheiden nicht, *was* kopiert wird.
- **Engines (`SyncEngine`, `MirrorEngine`)** – entscheiden *was* pro Profil passiert; schreiben Läufe/Logs/Zustand in die DB. Eine Engine verarbeitet genau ein Profil.
- **Profile** – `Profile` (Entität, `data/Entities.kt`) bündelt Ziel-Share, verschlüsselte Zugangsdaten, Quellen und Optionen; reine Hilfslogik in `ProfileOverlap`, `ProfileWizard`, `CredentialGroups`.
- **SMB (`SmbSession`)** – Transport; kennt weder Profile-Regeln noch UI. Pro paralleler Übertragung eine eigene Verbindung.
- **Handy-Zugriff** – `MediaScanner` (MediaStore, nur Fotos/Videos) gegenüber `LocalTree` (SAF, beliebige Dateien). Die Trennung folgt aus Android 11+, wo der MediaStore keine Dokumente liefert.
- **Datenbank (`data/`)** – Room als zentraler Zustandsspeicher (DEC-003). Vollständiges Schema: `docs/DATA-MODEL.md`.
- **Metadaten/EXIF (`media/`, `geo/`)** – Datum und Land einer Datei; Ergebnis wird in `MediaInfo` zwischengespeichert, damit Dateien nicht mehrfach geöffnet werden.
- **Hintergrundverarbeitung** – ausschliesslich WorkManager plus System-Callbacks; kein eigener Dauerdienst für Synchronisierung. `PauseService` ist ein `dataSync`-Vordergrunddienst; ab Android 15 begrenzt er sich selbst auf 30 Minuten (`PausePolicy`, DEC-294) und teilt das `dataSync`-Tagesbudget mit dem Vordergrunddienst des Sync-Workers (R-BG1; Abschnitt 9).
- **Einstellungen** – profilbezogen in `Profile` (Room), profilübergreifend in `GlobalSettings` (SharedPreferences „global“), kleinere Zustände in eigenen SharedPreferences: `global`, `guard`, `purge`, `restore`, `lang`, `problems`, `known_nets`, `enc_auto`, `enc_status`, `sign_status`, `download_identity`, `mirror_hints`, `trashname`, `battery_tip`, `protect_notes`, `perm_requests`, `last_sync` (Details `docs/DATA-MODEL.md` §11.3).
- **Diagnose/Logging** – Lauf-Log in der DB (`SyncRun`, `LogEntry`), Diagnosetext (`Diagnostics`), lokaler Absturzbericht (`CrashReporter`). Es wird nichts automatisch übertragen.
- **Lokalisierung (`l10n/`)** – Deutsch/Englisch, Texte ausschliesslich in `res/values*/strings_*.xml`.

### 5.1 Innenaufbau der grossen Dateien (vollständig gelesen)

Die fachliche Entscheidungstabelle steht in `docs/SYNC-ENGINE.md`; hier nur der Aufbau, damit man die richtige Stelle findet.

#### `mirror/MirrorEngine.kt` (≈ 1250 Zeilen, implementiert `SyncRunner`)

> Ergänzungen seit der ersten Beschreibung (Code 0.21.1): Nach dem Verbinden prüft die Engine die Laufwerkskennung (`volumeStamp` → `VolumeCheck`, Halt `VOLUME_CHANGED`). Die Papierkorb-Übernahme `.LeoSync-Bin` → `@LeoSync-Bin` läuft vor dem Einlesen. Geplant wird über `MirrorPlanner.decide`; es gelten Namensregeln (`skipInvalidWindowsNames`, Kollisionen, `reportMissingTimes`). Umbenennen/Verschieben (`detectRenames`/`executeRenames`) läuft in Phase A vor den Übertragungen. Konflikt-Medienwerte kommen aus `probeRemote`. Nach einem vollständigen Lauf räumt `tidyUp` auf (0.21.2, DEC-300).

- **Konstruktor:** `context`, `profile`, `trigger`, `dryRun`, `shouldContinue` (false = sauber beenden, setzt `wifiLost`), `onProgress`, `interruptReason`, `previewLimit`. Zustand je Instanz: `local`/`remote` (Schlüssel = relativer Pfad in Kleinbuchstaben → Originalpfad + Eintrag), `propagate` (Löschungen übernehmen, für einen Lauf durch die Schutzbremse abschaltbar), Zähler als `Atomic*`, Flags `connectionFailed`, `wifiLost`, `spaceShortage`, `blocked`, `newConflicts`.
- **Einstieg:** `run()` – echte Läufe unter `MirrorLock.mutex`, die Simulation (`dryRun`) ohne Sperre. `runInner()` gliedert sich in:
  1. *Vorbereitung:* Lauf anlegen, alte Logs/Läufe löschen (30/90 Tage), offene Schutzbremse → `block()`.
  2. *Einlesen:* SAF-Berechtigung prüfen, Handy-Wurzel vorhanden? (sonst `GuardKind.LOCAL_MISSING`), SMB öffnen, PC-Basisordner vorhanden? (sonst `REMOTE_MISSING`, ausser Erstabgleich), vorgemerkte Wiederherstellungen (`runRestores`) und PC-Leerungen (`runPendingPurges`), beide Seiten rekursiv listen (Papierkorb-Ordner und `FileFilter` ausgenommen), Stichprobe nach Ordnerwechsel (`folderMatches` → `CHECK_FOLDER`), Papierkorb-Frist (`purgeTrash`).
  3. *Planen:* pro Schlüssel aus Vereinigung von `local`, `remote`, `MirrorState` → `plan()` (delegiert an `MirrorPlanner.decide`) liefert eine `Action` (`Kind`). Offene Konflikte (`MirrorConflict`) werden vor dem Planen berücksichtigt.
  4. *Schutzbremse:* `GuardPolicy.massDelete` / `vanishedFolder` → `block(Guard(MASS_DELETE…))`, ausser eine einmalige Freigabe liegt vor (`takeAllowDelete`). In der Simulation nur Hinweistext.
  5. *Ausführen:* Phase A `executeAdmin` (sequenziell, Haupt-Verbindung: `TRASH_*`, `RECORD`, `DROP`, `CONFLICT`), Phase B `runTransfers` (parallel: `UPLOAD`, `DOWNLOAD`, `KEEP_BOTH`).
  6. *Abschluss:* `finish()` schreibt `SyncRun`; Status `OK`/`PARTIAL`/`WAITING`/`INTERRUPTED`/`CANCELLED`/`FAILED` (Konstanten `RunStatus`).
- **`plan()` (3-Wege):** vergleicht Grösse und Änderungszeit (L, R) gegen `MirrorState` (S). Inhaltsvergleich (`sameContent`, `PartialHash.thorough` auf beiden Seiten) nur beim Erstabgleich, bei beidseitiger Änderung und bei einseitiger Änderung mit gleicher Grösse (Zeitstempel-Drift → `RECORD`). Einseitig geänderte Zieldatei wird nur bei `profile.keepVersions` in den Papierkorb gelegt; bei beidseitiger Änderung gewinnt je nach `ConflictMode` die neuere Seite oder es entsteht ein `CONFLICT`. Fehlt eine Seite, entscheiden Richtung und `propagate` zwischen Papierkorb, Wiederherstellen und Verwerfen des Stands (`DROP`).
- **Parallele Übertragung:** `TransferPlan.smallFirst` ordnet die Aufträge; `Shared` hält Zähler, Bytes in Arbeit, Stop-Flag und das Speicherbudget (freier Speicher − 300 MB Reserve, nur für Downloads; seit 0.23.8 gemessen auf dem Laufwerk des gewählten Handy-Ordners über `TreeStorage`/`LocalTree.freeBytes`, ohne bestimmbares Laufwerk kein Limit). Entschiedene Konflikte beansprucht `transferWorker` erst unmittelbar vor der Übertragung (`ConflictClaim`, `restoreClaim`, 0.23.7). `GlobalSettings.parallelUploads` (1–4) bestimmt die Worker-Zahl, jeder Worker nutzt eine eigene `SmbSession`, die bei Bedarf neu aufgebaut wird. Netzfehler → einmal nach 2 s wiederholen, danach Stopp des ganzen Laufs (`connectionFailed`); sonstige Fehler zählen als Dateifehler.
- **Schutzmechanismen bei der Ausführung:** `unchanged()` vergleicht vor jedem Überschreiben mit dem eingelesenen Stand (sonst `skipChanged`, nächster Lauf entscheidet); vor dem Ersetzen wird der `MirrorState` gelöscht, damit ein gescheiterter Upload nicht als „auf Gegenseite gelöscht“ gilt; nach jeder Übertragung wird die Grösse geprüft und erst dann `record()` aufgerufen; Downloads schreiben über `LocalTree.writeFileResumable` (`expectNew`).
- **Papierkorb/Wiederherstellung:** `trashRemote` (PC: `<Basis>\@LeoSync-Bin\<Datum>\…`, Rückfall `.LeoSync-Bin` über `PcTrashMover`), `LocalTree.moveToTrash` (Handy), `purgeTrash` (Frist `trashRetentionDays`), `runRestores` mit `rollbackRestore` (macht ein gescheitertes Wiederherstellen rückgängig; Vormerkung bleibt, `RestoreFailures.mark`), `runPendingPurges` (lässt vorgemerkte Wiederherstellungen aus: `TrashPurge.reservedPaths`).
- **Simulation (`dryRun`):** schreibt weder Dateien noch Log noch Zustand (ausser dem `SyncRun`-Eintrag); ohne PC-Verbindung wird nur eine Offline-Vorschau gebildet. Ergebnis in `preview` (`PreviewEntry`).
- **Fehlerpfade:** `CancellationException` → in `NonCancellable` als `INTERRUPTED` (mit `interruptReason`) bzw. `CANCELLED` abschliessen und weiterwerfen; Netzfehler (`sync/Errors.kt`) → `INTERRUPTED`; alles andere → `FAILED`. `smb` wird im `finally` geschlossen.
- **Kopplung:** greift auf `sync`-Hilfen zu (`shortError`, `userError`, `isNetworkError`, `RunSummary`, `Notifications.formatBytes`, `PartialHash`) – eine Rückrichtung `mirror` → `sync`.

#### `sync/SyncEngine.kt` (≈ 680 Zeilen, implementiert `SyncRunner`)

- **Konstruktor** wie `MirrorEngine`. Gleichzeitig definiert die Datei `SyncProgress` und `PreviewEntry`, die auch `MirrorEngine` und die UI verwenden.
- **Ablauf in `run()`:**
  1. *Scan:* `MediaScanner.scan` (Ordner, Unterordner, Bilder/Videos), `FileFilter`; bekannte Dateien (`SyncedFile` mit gleicher `sourceKey`, Grösse, Änderungszeit) fallen ohne I/O heraus; zu junge Dateien (`minFileAgeMinutes`) werden übersprungen und über `nextYoungFileAt` für einen Folgeauftrag gemeldet. Ist nichts zu tun, endet der Lauf vor dem Verbinden.
  2. *Verbinden:* `SmbSession.open`; die „Produzenten“-Verbindung wird vor jeder Nutzung auf `isAlive()` geprüft und neu aufgebaut (Windows trennt Leerlauf nach ca. 15 Min.).
  3. *Produzent (sequenziell):* lokale Funktion `plan(item)` – `mediaInfo` (Cache `MediaInfo`, sonst `MediaAnalyzer` + `CountryLookup`), Live-Foto-Paarung (Video übernimmt Ordner des gleichnamigen Bildes), `TargetResolver.resolve` → entweder `Job` (Jahr/Zielordner je Ordnerstruktur, plus alle Ordner desselben Monats für die Duplikatsuche über `MonthFolderSearch`) oder Rückfrage (gesammelt als `DecisionAcc`, am Ende als `PendingDecision` gespeichert).
  4. *Konsumenten:* `Channel<Job>` (Kapazität 32) → `parallel` Worker (`settings.parallelUploads`), jeder mit eigener `SmbSession`, Wiederholung nach Netzfehler wie bei `MirrorEngine`.
  5. *Abschluss:* offene Entscheidungen speichern, `DeletionManager.sweep`, `finish()`.
- **`transfer()` (Kern):** Namensvergabe (`bild.jpg`, `bild_2.jpg` …) und Duplikatprüfung gegen Zielordner und Geschwisterordner unter `Shared.nameLock` (Ordnerlisten werden je Lauf zwischengespeichert, Namen vorab in `reserved` eingetragen); Upload über `SmbSession.upload` mit `expectedHash` (Fortsetzen nur bei passender Handy-Datei); Verifikation nach `VerifyLevel` (Grösse immer, Prüfsumme ab „Wenig“; bei Fehlschlag wird die Zieldatei gelöscht); `record()` schreibt `SyncedFile`, `DeleteState.WANTED` nur bei verifizierter Datei und Löschmodus ≠ `KEEP`. Die Freigabe der Namensreservierung läuft im `finally` unter `NonCancellable`.
- **Original-GPS:** bei erteilter `ACCESS_MEDIA_LOCATION`-Berechtigung wird `MediaStore.setRequireOriginal` verwendet, sonst entfernt Android die Standortdaten aus der Kopie.
- **Simulation/Offline:** `dryRun` oder fehlende PC-Verbindung → nur `plan()` für die ersten `previewLimit` Dateien, nichts wird angelegt oder geschrieben (Ausnahme: `SyncRun`).
- **Fehlerpfade:** wie bei `MirrorEngine` (Abbruch → `INTERRUPTED`/`CANCELLED`, Netzfehler → `INTERRUPTED` mit `connectionFailed`, sonst `FAILED`); „bereits vorhanden“-Meldungen werden pro Ordner gesammelt (`flushAlready`).
- **Geklärt:** `GlobalSettings.parallelUploads` begrenzt der Getter mit `coerceIn(1, 4)` (siehe `docs/SYNC-ENGINE.md` §18.3).
- **Heimatland und Aufräumen (0.21.2, 0.23.0):** Der Lauf liest das Heimatland einmal (`String?`; nicht festgelegt verhält sich wie «Kein Heimatland», dazu eine Verlaufswarnung je Lauf, DEC-302); nach einem vollständigen Lauf räumt `tidyUp` Merker und verwaiste Teildateien (`.leotmp`, `.s2ptmp`) auf (DEC-300).

#### `mirror/LocalTree.kt` (≈ 760 Zeilen)

Kapselt die Storage-Access-Framework-Zugriffe auf einen freigegebenen Handy-Ordner; Pfade sind relativ, Trenner `/`. Enthält zusätzlich `LocalEntry`, die Konstanten `OLD_SUFFIX` (`.leoold`) und `LEGACY_OLD_SUFFIX` (`.s2pold`) sowie `ChangedDuringRunException`.

- **Lesen:** `children` (Abfrage ohne Antwort ist ein Fehler, nicht „leer“ – sonst gälten alle Dateien als gelöscht), `listRecursive` (mit Wiederanlauf liegengebliebener alter Versionen), `find`/`findDir`, `stat`, `contentHash` (gründlicher Hash), `readAt`, `openInput`.
- **Schreiben:** `ensureDir` (`@Synchronized`, sonst „Ordner (1)“ bei parallelen Übertragungen), `writeFile`, `writeFileResumable` (setzt eine vorhandene `.leotmp` nur fort, wenn `TransferIntegrity.mayResume` es erlaubt: gespeicherte Identität der PC-Datei in `DownloadIdentities`, kein Uhrenvergleich; danach Grössenprüfung und Teil-Hash (`verify`) vor dem Ersetzen), `replaceWith`, `rename`, `delete`.
- **Sicheres Ersetzen (`replaceWith`):** alte Datei → `<name>.leoold`, Temp-Datei → `<name>`, erst dann Alt löschen; scheitert das Umbenennen, wird die alte Version zurückbenannt. Bricht die App ab, stellt der nächste `listRecursive`-Lauf (`recover = true`) die gültige Datei wieder her bzw. verschiebt die überholte in den Papierkorb (seit 0.25.9).
- **Papierkorb:** `moveToTrash` (eindeutiger Name per `TrashIndex.uniqueTrashName`; kann der Anbieter nicht verschieben: kopieren + löschen), `listTrash`, `moveFile` (Wiederherstellen), `purgeTrash` + `deleteExcept` (schont vorgemerkte Wiederherstellungen), `deleteTrashFile`.
- **Zwischenspeicher:** `dirIds` (Ordnerpfad klein → Dokument-ID, `ConcurrentHashMap`); wird beim Listen gefüllt und nur über `forgetDirs` (nach `purgeTrash`) verworfen. Eine `LocalTree`-Instanz gilt deshalb für genau einen Lauf; Änderungen am Ordner ausserhalb der Instanz machen den Zwischenspeicher veraltet.
- **Statische Helfer:** `hasPermission`, `label`/`rawPathLabel` (Anzeigename; Unit-Test `LocalTreeLabelTest`), `mimeOf`.
- **Abhängigkeiten:** `TrashIndex`, `TransferPlan`, `PurgeRule`, `Side`, `SmbSession.TEMP_SUFFIX` (gleiches Temp-Suffix auf beiden Seiten) und – zyklisch – `MirrorEngine.TRASH_DIR`/`isTrashDir`.
- **Beachten:** Werte aus `stat()` und `children()` nie mischen (siehe Regel 8 in Abschnitt 11); die Engine liest nach Schreibvorgängen deshalb bewusst über `find()` nach.

---

## 6. Abhängigkeiten und Kommunikationswege

Aufrufrichtung (erlaubt): `ui` → `sync`/`mirror`/`data`; `sync.SyncWorker` → Engines → `smb` + `data` + `media`/`mirror.LocalTree`. Rückwärts kommunizieren Engines **nicht** zur UI, sondern über:

- **Room-Flows** (UI beobachtet Zustand, Engines schreiben ihn),
- **`onProgress`-Callback** → `Notifications.updateProgress` und `setProgressAsync` (WorkManager-Progress),
- **Benachrichtigungs-Intents** (`Notifications.EXTRA_OPEN`) → `MainActivity.handleIntent` → `Screen`,
- **`GlobalSettings`** als gemeinsamer Zustandsspeicher zwischen Worker, Scheduler und UI.

Daten zwischen Engines und Worker laufen über die `SyncRunner`-Eigenschaften und das Ergebnis `SyncRun`.

Auffällige Kopplungen (Ist-Zustand, keine Wertung als Fehler):

- Die UI greift direkt auf `AppDatabase.get(ctx).dao()` zu (kein Repository, keine ViewModels); Zustand lebt in Composables (`remember`, `mutableStateOf`).
- `SyncWorker` kennt konkrete UI-Zustände (`ui/PendingProfileDelete`) – eine Rückkopplung von `sync` nach `ui`.
- `MirrorEngine` ist mit rund 1250 Zeilen die grösste Datei und bündelt Planung, Ausführung, Papierkorb und Wiederherstellung; Änderungen daran haben die grösste Hebelwirkung (Aufbau: Abschnitt 5.1; siehe auch Abschnitte 10 und 11).
- `MirrorEngine` ↔ `LocalTree` kennen sich gegenseitig (`LocalTree` nutzt `MirrorEngine.TRASH_DIR`/`isTrashDir`); `mirror` greift zudem auf Hilfen aus `sync` zu (`Errors`, `RunSummary`, `PartialHash`, `Notifications.formatBytes`).
- Die Lese-Schleife für Teil-Hashes (Kanal lesen bis Puffer voll) existiert dreifach: `LocalTree.contentHash`, `LocalTree.readAt`, `SyncEngine.localLevelHash`.
- `LocalTree.dirIds` ist ein Zwischenspeicher ohne allgemeine Invalidierung; die Instanz darf nicht über mehrere Läufe wiederverwendet werden.
- `MirrorLock` wirkt nur innerhalb des Prozesses.
- ~~Teil-Prüfsumme, Ordnerregeln und Länderregeln existieren doppelt (Kotlin und `tools/LeoSyncImport.cs`/`.ps1`) und müssen synchron bleiben (DEC-021/024).~~ Entfallen: Das PC-Import-Skript wird nicht mehr gepflegt (DEC-068); die Kotlin-Logik ist die einzige gepflegte Fassung.

Möglichst unabhängig bleiben sollen: alle als „rein“ markierten Klassen (kein Android-Import, Unit-testbar), `SmbSession` (keine Profil-/UI-Logik) und `BackupCodec`.

---

## 7. Datenflüsse und Verarbeitungsabläufe

### 7.1 Auslöser bis Lauf

```mermaid
sequenceDiagram
    participant T as Auslöser (WLAN, neue Medien, 6-h-Netz, PC-Abfrage, manuell)
    participant S as SyncScheduler
    participant W as SyncWorker
    participant E as SyncRunner (Sync-/MirrorEngine)
    participant P as SmbSession
    participant D as Room
    participant N as Notifications

    T->>S: enqueueAuto / enqueueManual
    S->>W: WorkManager (Constraint UNMETERED, ggf. expedited)
    W->>W: Pause? erlaubtes Netz? PendingCheck? bekannte Netze → isReachable (TCP 445) → Vorab-Prüfung PC-Kennung
    W->>E: je Profil: run()
    E->>P: open(profile), Listen/Upload/Download
    E->>D: SyncedFile / MirrorState / SyncRun / LogEntry
    E-->>W: onProgress, SyncRun, Flags
    W->>N: Fortschritt, Zusammenfassung, Rückfragen
    W->>S: armContentTrigger, scheduleSafetyNet, ggf. enqueueFollowUp
```

### 7.2 Bildordner (`SyncEngine`)

MediaStore-Scan → Abgleich mit `SyncedFile` → `MediaAnalyzer` (+`CountryLookup`) → `TargetResolver` → parallele Uploads → Verifikation (`PartialHash`) → Eintrag in `SyncedFile` → optional `DeletionManager`. Offene Ordnerfragen landen als `PendingDecision` in der DB und erscheinen in `DecisionScreen`.

### 7.3 Ordner-Spiegelung (`MirrorEngine`)

Schutzbremse prüfen → `LocalTree` und `SmbSession` einlesen → 3-Wege-Plan aus `MirrorState` → Phasen (Übertragen, Papierkorb) → `MirrorState` aktualisieren. Konflikte als `MirrorConflict` (UI: `ConflictScreen`). Aufbau: Abschnitt 5.1, fachliche Details: `docs/SYNC-ENGINE.md`.

### 7.4 Unterbruch und Fortsetzen

Verliert das Handy das Ziel-WLAN, markiert `SyncWorker.markInterrupted()` den Zustand (`GlobalSettings.resumeOnWifi`), plant `enqueueResume` ein und startet `PauseService` (oder eine „Pausiert“-Benachrichtigung). Fortgesetzt wird über `WifiNetworkReceiver` *oder* den Resume-Auftrag, spätestens nach Ablauf von 24 h wird aufgegeben (gilt nur im Worker-Pfad; `PauseService` begrenzt sich ab Android 15 auf 30 Minuten, DEC-294). Der Resume-Auftrag ist expedited; ein Wächter-Auftrag (`WORK_RUN_GUARD`, 10 min) setzt nach einem Prozess-Kill fort; im Doze verzögert sich das Fortsetzen (R-BG9, DEC-297).

---

## 8. Externe Bibliotheken (aus `app/build.gradle.kts`)

| Bibliothek | Version | Zweck | Komponenten |
|---|---|---|---|
| Compose BOM / `ui`, `material3`, `material-icons-core`, `ui-tooling-preview` | 2024.12.01 | UI | `ui/` |
| `androidx.activity:activity-compose` | 1.9.3 | `ComponentActivity`, Activity-Result-APIs | `MainActivity` |
| `androidx.core:core-ktx` | 1.15.0 | Android-Kotlin-Erweiterungen, `FileProvider`, `PackageManagerCompat` (automatischer Berechtigungsentzug, `UnusedAppTip`, seit 0.23.5) | überall |
| `androidx.lifecycle:lifecycle-runtime-ktx` / `-compose` | 2.8.7 | Lifecycle in Compose (`collectAsState`) | `ui/` |
| `kotlinx-coroutines-android` | 1.9.0 | Nebenläufigkeit (Engines, Worker, Flows) | `sync/`, `mirror/`, `ui/` |
| `androidx.work:work-runtime-ktx` | 2.10.0 | Hintergrundaufträge, Content-Trigger, Expedited | `SyncScheduler`, `SyncWorker`, `TriggerWorker`, `StaleCheck` |
| `androidx.exifinterface` | 1.3.7 | EXIF-Datum/GPS | `MediaAnalyzer` |
| `androidx.room` (runtime, ktx, compiler via KSP) | 2.8.5 | Datenbank, Schema-Export | `data/` |
| `com.hierynomus:smbj` | 0.14.0 (seit 0.24.8, vorher 0.13.0; 0.15.0 bewusst nicht übernommen, DEC-307) | SMB2/SMB3-Client | `SmbSession` |
| `org.bouncycastle:bcprov-jdk18on` | 1.87 (seit 0.24.8, ausdrücklich gesetzt; smbj 0.14.0 bringt 1.79 mit) | Kryptografie für SMB (NTLM, Verschlüsselung, Signierung) | `SmbSession` (über smbj) |
| `com.rapid7.client:dcerpc` | 0.12.13 | Freigaben auflisten (`srvsvc`); smbj und BouncyCastle ausgeschlossen | `SmbSession.listShares` |
| Test: JUnit 4.13.2, `org.json:json` 20240303; androidTest: room-testing, `androidx.work:work-testing` 2.10.0, test.ext:junit, test:runner | – | Unit-/Migrationstests | `src/test`, `src/androidTest` |

Build: Android Gradle Plugin 9 mit eingebautem Kotlin, Compose-Compiler-Plugin und KSP; R8 (`isMinifyEnabled`, `isShrinkResources`) im Release – fehlende Keep-Regeln in `proguard-rules.pro` zeigen sich erst zur Laufzeit. Java-Ziel 17. `versionCode = major·1.000.000 + minor·1.000 + patch`. Debug-Build: Suffix `.debug`. Die Gradle-/AGP-Versionen stehen in `settings.gradle.kts`/Wrapper (hier nicht im Detail geprüft).

---

## 9. Android-spezifische Architektur

- **Application:** `App` (Reihenfolge in `onCreate` ist wichtig: Crash-Handler zuerst, dann Install-Defaults, Texte, Kanäle, Scheduler).
- **Activity:** nur `MainActivity` (`singleTop`, `portrait`, `adjustResize`, edge-to-edge). Sprachkontext via `attachBaseContext` (`AppLanguage.localized`) für Android 10–12.
- **Navigation:** eigener Zustand, **kein** Navigation-Component: `var screen by mutableStateOf<Screen>` in `MainActivity`, `AppRoot` schaltet per `when`. Screens: Home, Settings(section), ProfileEdit(id), Decisions, Preview(profileId), Log, Stats, Conflicts, FreeSpace, Trash.
- **ViewModels:** keine vorhanden.
- **Services/Receiver:** `PauseService` (`foregroundServiceType=dataSync`), WorkManagers `SystemForegroundService` (dataSync, per `tools:node="merge"`), `WifiNetworkReceiver` (nicht exportiert), `BootReceiver` (`exported=false` seit 0.17.5; `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`), `FileProvider` für den Verlauf-Export.
- **WorkManager:** Eindeutige Aufträge (Konstanten in `SyncScheduler`): `sync-auto`, `sync-manual`, `sync-followup`, `sync-share-retry`, `sync-resume`, `sync-deferred`, `sync-deferred-manual`, `sync-skip-followup`, `sync-run-guard`, `trigger-content`, `trigger-safety`, `trigger-remote-poll`, `pause-end`; außerdem `stale-check` (`StaleCheck`). Die frühere Konstante `WORK_PERIODIC` (`trigger-periodic`) entfiel mit 0.24.3; es gibt keine Update-Prüfung mehr. Automatische Läufe verlangen `NetworkType.UNMETERED` (optional Laden), mit eingeschaltetem Schalter `syncOffWifi` seit 0.11.5 `CONNECTED` (`SyncScheduler.autoConstraints`, DEC-126); manuelle `CONNECTED`. Einzelne Läufe laufen expedited bzw. als Foreground (`getForegroundInfo`, `setForeground`).
- **Berechtigungen (Manifest, Stand 0.19.0 und später):** `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE` (höchstens SDK 32), `WRITE_EXTERNAL_STORAGE` (höchstens SDK 29), `READ_MEDIA_IMAGES/VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED` (seit 0.23.5 deklariert; Android 14 «Nur ausgewählte Fotos» wird als Teilzugriff erkannt und gemeldet), `ACCESS_MEDIA_LOCATION` (erst bei Strukturen mit Land, DEC-289/-299), `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE(_DATA_SYNC)`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`. Mit DEC-286 entfielen `REQUEST_INSTALL_PACKAGES` und `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (die Akku-Ausnahme läuft über die Systemliste bzw. die App-Info), mit DEC-287 die Standortberechtigungen (kein WLAN-Name mehr, nur noch die PC-Kennung). Anzeige und Anforderung: `ui/Permissions.kt`, `ui/PermissionRows.kt`. Umsetzung: SYNC-20261114-346 und SYNC-20261115-351 (0.19.0).
- **Benachrichtigungen:** zwei Kanäle (`sync_progress` niedrig, `sync_alerts` Standard) in `Notifications.createChannels`; eigene RemoteViews-Layouts `res/layout/notif*.xml`.
- **Speicherzugriff:** MediaStore (Fotos/Videos), SAF mit dauerhafter Berechtigung (beliebige Ordner), SMB über Netzwerk. `allowBackup=false`.
- **Kompatibilität:** minSdk 29 (Löschen: Android 10 direkt, 11+ per Systemdialog; Sprache: ab 13 System, davor eigener Weg); targetSdk 36 (Hochformat-Sperre auf grossen Bildschirmen dort wirkungslos, DEC-152). Zeitlimit des `dataSync`-Dienstes ab Android 15: Eigengrenze des `PauseService` von 30 Minuten (DEC-294), gemessen im Messlauf SYNC-20261116-442 (R-BG1).

---

## 10. Einstiegs- und Erweiterungspunkte

| Aufgabe | Ansatzpunkt |
|---|---|
| Neuer Bildschirm | `Screen` in `ui/MainActivity.kt` ergänzen, Zweig in `AppRoot`, Composable in `ui/`; Einstieg ggf. als Tool-Kachel in `ui/HomeParts.kt`/`HomeScreen.kt`; `ScreenScaffold` aus `ui/Common.kt` verwenden |
| Neue Einstellung (global) | Property in `data/GlobalSettings.kt`, UI in der passenden `SettingsSection` (`ui/SettingsScreen.kt`), Texte DE+EN in `res/values*/strings_settings.xml`; Sicherung: `backup/BackupCodec.kt`/`BackupManager.kt` prüfen |
| Neue Profiloption | Feld in `Profile` (`data/Entities.kt`) **mit Default**, DB-Version erhöhen + `Migration` in `AppDatabase`, Schema-Export, `MigrationTest`, UI in `ProfileCards.kt`/`ProfileScreen.kt`, Backup (`BackupCodec`) |
| Abgleichsverhalten Ordner-Sync | `MirrorEngine` (Planung/`Kind`), ggf. `MirrorGuard`, `TrashPolicy`, `TransferPlan`; reine Regeln als eigene Klasse auslagern und testen |
| Verhalten Bildordner | `SyncEngine`, `TargetResolver`, `FolderNames`, `MediaAnalyzer`; das PC-Import-Skript in `tools/` wird nicht mehr gepflegt (kennt nur Struktur V1, DEC-068/DEC-209) |
| Neue DB-Abfrage | `SyncDao` (Flow für UI, suspend für Engines) |
| Neue SMB-Funktion | `SmbSession` – ausschliesslich dort; Verbindungsabbrüche über `sync/Errors.kt` klassifizieren |
| Neue Hintergrundaufgabe | Worker im passenden Paket, Auftrag und Konstante in `SyncScheduler` (bzw. eigene `schedule()` wie `StaleCheck`), Registrierung in `SyncScheduler.setupAll` |
| Neue Benachrichtigung | Methode und ggf. `OPEN_*` in `Notifications`, Behandlung in `MainActivity.handleIntent`; Schalter in `GlobalSettings` |
| Diagnose erweitern | `diag/Diagnostics.kt` (keine Passwörter, Test: `DiagnosticsTest`); Hersteller-Hinweise: `diag/VendorHints.kt` |
| Neue Sprache/Texte | `res/values*/strings_<bereich>.xml`, Parität prüft `StringsParityTest`; Zugriff ausserhalb von Compose über `l10n/Texts.kt` (`str`/`plural`) |

---

## 11. Architekturregeln und Einschränkungen

1. **Keine Texte im Code** – alle sichtbaren Texte in `strings_*.xml` (DE + EN); Verlaufseinträge werden als Kennung (`Msg`) plus Rückfalltext gespeichert und in der aktiven Sprache angezeigt (DEC-159, DEC-202; Details `DATA-MODEL.md` 3.11).
2. **Migrationen nie destruktiv**, neue Spalten mit `DEFAULT`; kein `fallbackToDestructiveMigration()` (DEC-084). DB-Name, Paket-ID und Keystore-Alias nicht ändern.
3. **Eine Engine pro Profil, ein Lauf zugleich** (`SyncGate`). Neue Auslöser müssen über `SyncScheduler` gehen, nicht direkt Engines starten.
4. **Nebenläufigkeit:** `SyncWorker.doWork` läuft auf `Dispatchers.IO`; geteilter Zustand in Engines ist `@Volatile`/atomar; jede parallele Übertragung nutzt eine eigene `SmbSession`.
5. **Verbindungsabbrüche sind kein Dateifehler** (`sync/Errors.kt`, DEC-053): Lauf unterbrechen, nicht als Fehler zählen.
6. **Datensicherheit vor Komfort:** Löschen nur nach verifizierter Prüfung (`VerifyLevel`, `DeletionManager`, `SpaceFreer`/`FolderFreer` prüfen jede Datei erneut auf dem PC). Ersetzte/gelöschte Ordner-Dateien gehen in den Papierkorb (`@LeoSync-Bin`; Altnamen `.LeoSync-Bin`, `.LeoSync-Papierkorb`, `.Sync2PC-Papierkorb` bleiben erkannt, `MirrorEngine.TRASH_DIRS`).
7. **Schutzbremse nicht umgehen** (`MirrorGuard`): Änderungen an `MirrorEngine.plan` dürfen insbesondere nicht dazu führen, dass bei Handy → PC ohne „Löschungen übernehmen“ ein Fehlen auf dem Handy zum Löschen auf dem PC wird (Grundlage von „Speicher freigeben“ für Ordner, DEC-147).
8. **SAF-Zeitstempel:** Werte aus `stat()` und `children()` nie mischen (DEC-137).
9. **Eingriffe in den Papierkorb/Handy-Ordner** laufen über `MirrorLock` und warten auf einen laufenden Sync.
10. **Reine Logik ohne Android-Abhängigkeit halten** und mit Unit-Test absichern.
11. *(entfallen: Das PC-Import-Skript `tools/LeoSyncImport.cs` wird nicht mehr gepflegt, DEC-068; die Nummern bleiben stabil, weil andere Dokumente auf sie verweisen.)*
13. **Eine `SmbSession` nie gleichzeitig aus mehreren Threads benutzen** (Grundsatz seit 0.24.8, DEC-307): jede parallele Übertragung hat ihre eigene Sitzung mit eigener Verbindung und eigenen Schlüsseln; smbj bildet den Einmalwert der Verschlüsselung aus `System.nanoTime()` (R-SMB7 in `SYNC-ENGINE.md`), die Trennung je Verbindung hält das Restrisiko gering.
12. **Kotlin-Falle:** kein `/**` innerhalb von Blockkommentaren (Build-Fehler, DEC-Risiko 10/30).
13. **Zustände ausserhalb der Datenbank** (`GlobalSettings` und die Prefs-Stores aus Abschnitt 5: `guard`, `purge`, `restore`, `lang`, `problems`, `known_nets`, `enc_auto`, `enc_status`, `sign_status`, `download_identity`, `mirror_hints`, `trashname`, `battery_tip`, `protect_notes`, `perm_requests`, `last_sync`) werden bei Neuinstallation nicht wiederhergestellt und nur teilweise gesichert.
14. **R8:** neue Bibliotheken mit Reflection brauchen Keep-Regeln in `proguard-rules.pro` und einen Release-Test.
15. **Akku:** keine Dauerdienste, nur Callbacks/WorkManager; Wakelocks nur während eines Laufs (`TransferLocks`).

---

## 12. Offene Punkte und nicht eindeutig nachvollziehbare Details

- Gradle-/AGP-/Kotlin-/KSP-Versionen (`settings.gradle.kts`, Wrapper) wurden nicht im Detail geprüft; AGP 9 mit eingebautem Kotlin wird nur aus Kommentaren in `build.gradle.kts` abgeleitet.
- `MirrorEngine`, `SyncEngine` und `LocalTree` wurden vollständig gelesen (Abschnitt 5.1). Die Klassen-Inhalte von `ProfileScreen`, `TrashScreen` und `FreeSpaceScreen` wurden dagegen nur anhand von Kopfkommentaren, Signaturen und DECISIONS erfasst, nicht Zeile für Zeile gelesen.
- Genaue Aufrufbeziehungen einzelner Hilfsklassen (z. B. `StaleCheck` ↔ `PendingCheck`, `TargetResolver` ↔ `CountryLookup`) sind aus Kommentaren abgeleitet.
- Lebensdauer von `PendingProfileDelete` über Prozessneustarts: nicht geprüft.

---

## 13. Verweise auf weitere Dokumentation

Massgeblich sind die Dateien mit Bindestrich (alle vorhanden); die Unterstrich-Varianten sind Entwürfe und nicht massgeblich:

- `docs/DECISIONS.md` – nummerierte Entscheidungen (DEC-xxx) mit Begründung, verworfene Ansätze, offene Punkte und Risiken.
- `docs/SYNC-ENGINE.md` – fachliche Funktionsweise beider Engines (Ordnerauflösung, Duplikate, 3-Wege-Entscheidungstabelle, Papierkorb, Zeitregeln).
- `docs/DATA-MODEL.md` – Tabellen, Schlüssel, Migrationen, `GlobalSettings`-Schlüssel.
- `docs/TESTING.md` – Unit-/Migrationstests, manuelle Feldtests.
- Ausserdem: `build.md` (Build, Release-Checkliste), `README.md`, `PATCHNOTES.md`.

---

## 14. Geplant oder noch nicht umgesetzt (Quelle: DECISIONS, **nicht** implementiert)

- ~~Paketwechsel zu `ch.leo.sync` und Play-Store-Integration~~ – umgesetzt in 0.19.0 (DEC-286; DEC-109/-110 überholt). ~~PC-Erkennung~~ – im Code umgesetzt (0.13.0, DEC-204; Abschnitte 4.2, 4.4, `docs/SYNC-ENGINE.md` 6.0). ~~Lernen der PC-Kennung nur beim Speichern und in „Verbindung testen“ (DEC-205)~~ – umgesetzt in 0.13.1.
- Heimnetz-Berechtigung ab targetSdk 37 voraussichtlich nötig (DEC-183).
- ~~„Verlauf mit Kennungen statt fertiger Texte“ (DEC-159)~~ – umgesetzt in 0.12.0/0.12.1 (DEC-202).

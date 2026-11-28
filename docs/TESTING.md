# Tests, Build und Qualitätssicherung – LeoSync (Sync2PC)

Stand: Version 0.24.8, nachgeführt; Quelltext-Zählung gegen Code 0.21.1 ( Architecture, SYNC-20261120-470, nachgeführt von Documentation, SYNC-20261120-473; Room-Datenbankversion 12), danach bis 0.24.8 ergänzt (4.2, laut Development-Übergaben; die Gesamtzahlen in Abschnitt 1 und 2 sind nicht neu gezählt). Angaben zu Testläufen mit Datum und Version sind **historische Läufe**, kein aktueller Teststand. Grundlage: `build.gradle.kts`, `app/build.gradle.kts`, `gradle/wrapper/gradle-wrapper.properties`, `build.md` und alle Dateien unter `app/src/test` und `app/src/androidTest` (inhaltlich gelesen).

Diese Datei beschreibt **nur** Tests, Build und Qualitätssicherung. Fachliche Abläufe stehen in `docs/SYNC-ENGINE.md`, `docs/DATA-MODEL.md`, `docs/ARCHITECTURE.md`, Entscheidungen in `docs/DECISIONS.md`.
Kennzeichnung: **[vorhanden]** = im Repository nachweisbar, **[fehlt]** = nachweislich nicht vorhanden, **[manuell]** = nur per Checkliste prüfbar, **[Empfehlung]** = nicht umgesetzt.

---

## 1. Überblick

| Testart | Status | Framework | Ort | Läuft auf |
|---|---|---|---|---|
| JVM-Unit-Tests (reine Logik) | vorhanden: **81 Klassen mit 858 `@Test`** laut Quelltext 0.21.1 (Zählung Architecture, SYNC-20261120-470; nicht ausgeführt, nicht von QA bestätigt). Bis 0.23.0 kommen laut Development weitere Tests hinzu (0.21.2: `TempCleanupTest` 12, `ProfileKeysTest` 3; 0.22.0: `PaletteContrastTest` 6, `ColorModeTest` 3; 0.23.0: `HomeCountryTest` 10; 0.23.5 bis 0.24.6: siehe 4.2, z. B. `MediaAccessTest` 16, `ConflictClaimTest` 5, `TreeStorageTest` 6, `ExclusiveRunTest` 5, `ImportTrustTest` 7, `LoginPauseTest` 25, `PcLoginPauseTest` 14), jeweils gezielt grün gemeldet. Der letzte von QA ausgeführte Gesamtlauf ist **historisch**: 2026-11-11, 0.15.2, 40 Klassen, 377 Tests, 0 Fehlschläge (QA, SYNC-20261111-164). Der frühere Verlauf der Development-Angaben steht in «Historischer Verlauf der Testzahlen» unten. | JUnit 4.13.2, `org.json:json:20240303` | `app/src/test/java/com/sync2pc/app/` | PC (JVM), kein Gerät |
| Instrumentierte Tests | vorhanden: **9 Klassen mit 49 `@Test`** laut Quelltext 0.21.1 (Zählung Architecture, nicht ausgeführt): `MigrationTest` 9, `MsgInstrumentedTest` 6, `PcGuidDaoTest` 6, `ConflictDaoTest` 6 (0.23.7: laut Development 4 weitere), `ProfileDeleteDaoTest` (0.24.1, 2; neu), `SchedulerWiringTest` 5, `ContentTriggerArmTest` 5, `CredentialCryptoInstrumentedTest` 8, `SyncWorkerGateTest` 3, `EncryptionStatusForgetTest` 1. Ausführungsstand nur aus QA-Berichten (historisch: QA 2026-11-09, 0.13.2, `connectedDebugAndroidTest` 16/16 grün); `connectedDebugAndroidTest` wurde für 0.15.x und später nicht von QA bestätigt. | AndroidJUnit4, `room-testing` (`MigrationTestHelper`) | `app/src/androidTest/java/com/sync2pc/app/` | Gerät/Emulator |
| Textparität DE/EN | vorhanden (als Unit-Test) | JUnit 4 | `StringsParityTest.kt` | PC (JVM) |
| Manuelle Release-Checkliste | vorhanden, dokumentiert | – | `build.md` (Abschnitte „Release-Checkliste“, „Test …“) | echtes Handy + PC/NAS |
| UI-/Compose-Tests | **[fehlt]** | – | – | – |
| SMB-/Netzwerk-Tests (echt oder Fake) | automatisiert **[fehlt]**; lokale SMB-Testfreigabe für Emulator-Prüfungen **[vorhanden]** (`tools\qa-smb-testshare.ps1`, siehe §14.3) | – | `tools/` | Emulator + PC |
| Engine-Tests (`SyncEngine`, `MirrorEngine`, Worker) | **[fehlt]** | – | – | – |
| CI/CD (z. B. `.github/`) | **[fehlt]**, kein Workflow vorhanden | – | – | – |
| Statische Analyse (detekt, ktlint, eigene Lint-Konfiguration) | **[fehlt]**, nichts konfiguriert | – | – | – |

Mocking-Bibliotheken (Mockito, MockK, Robolectric, Turbine …) sind **nicht** eingebunden. Fakes gibt es nur für Verzeichnis- und Dateiabfragen (`RemoteDirs`/`RemoteFiles` in `TargetResolverTest`, `RemoteFinderTest`) und für Verbindung und PC-Kennung (`PcTransport`/`PcLink` in `PcLoginTest`); **Seit 0.16.5** implementiert der gemeinsame `FakeShare` (`app/src/test/java/com/sync2pc/app/FakeShare.kt`) `RemoteStore` (Verzeichnis-, Verschiebe- und Löschoperationen, Hash-Lesen) mit Fehlerinjektion `onOp` und Protokoll `ops`; Upload- und Download-Protokolle der Übertragung (`SmbSession.upload`, `LocalTree.writeFileResumable`) sind weiterhin nicht nachgebaut (nur ihre Entscheidungen als reine Funktionen). `FakeShare` hat zusätzlich Fehlerinjektion `rejectedNames` und `change`. Die früheren Lücken B1, B4, B5, P5 und S5 sind geschlossen (`SyncWorkerGateTest`, `ContentTriggerArmTest`, `CredentialCryptoInstrumentedTest`); **nicht abgedeckt** bleibt `FolderFreer.verifyAndDelete` (Context/Room/LocalTree). Die vorhandenen Tests prüfen ausschliesslich Klassen, die ohne Android-Abhängigkeit und ohne Netzwerk auskommen (im Quellcode als „rein“ gebaut, siehe `docs/ARCHITECTURE.md` 4.7).

### Historischer Verlauf der Testzahlen (Angaben Development und QA bis 0.16.x, nicht aktuell)

**JVM-Unit-Tests:** vorhanden: 45 Klassen mit `@Test`, 442 `@Test` laut Quelltext (Stand 0.15.5, Documentation 2026-11-11 per Zählung; neu seit 0.15.1 u. a. `TransferResumeTest` mit 8 Tests, SYNC-20261111-166/-170). Development meldet für 0.15.5 442 Tests; nicht von QA oder Documentation ausgeführt. **Stand 0.16.3 (Angabe Development, SYNC-20261111-186, `gradlew testDebugUnitTest`, JDK 17): 47 Klassen, 464 Tests, 0 Fehler; nicht von QA bestätigt, nicht von Documentation gezählt.** Neu seit 0.16.0: `ConflictNameTest`, `SkipFollowUpTest` (4.1); erweitert: `SyncGateTest`, `ProfileOverlapTest`, `PcLoginTest`, `BackupCodecTest`, `HomeStatusTest` (4.1, 4.2); ein `canUndo`-Test entfällt (Rückgängig atomar, DEC-232). Die Einzelzahlen in den Tabellen 4.1/4.2 sind für diese Klassen nicht nachgezählt. **Stand 0.16.6 (Angabe Development, SYNC-20261111-190/-192): 49 Klassen, 493 Tests, 0 Fehler; nicht von QA bestätigt.** Neu seit 0.15.4/0.16.5 (Teststufen 1 und 2, SYNC-20261111-163): `ErrorsTest` 14, `SyncDecisionsTest` 14, `SmbSessionPureTest` 8, `MirrorPlannerTest` 23 (Stufe 1, 0.15.4), `TrashRemoteTest` 8, `RestoreExecutorTest` 18 (davon 7 `IST_`-Tests, die heutiges Fehlverhalten festhalten; Soll hängt von SYNC-20261110-125 ab); `HomeStatusTest` +3 (0.16.6) und +1 (0.16.7, `uebersprungenerStartMitQueueIstWartendNichtFehler`; gezielt grün). **Stand 0.16.35 (Angabe Development, SYNC-20261111-240/-246): 600 Unit-Tests grün (0.16.27: 535; 0.16.28: 542; 0.16.30: 546; 0.16.31: 547; 0.16.33: 595; 0.16.34: 598); nicht von QA bestätigt, nichts am Gerät geprüft.** Neu: `ScreenLogicTest.timeSkeletonFollowsSystemSettings` und `timeFallbackWithoutAndroid` (Zeitformat, Ersatzformat `yyyy-MM-dd HH:mm` ohne Android), `ProfileNamesTest` (7), `ErrorsTest` (Hinweis Verschlüsselung bei «Zugriff verweigert»), `DownloadEndTest` (5), `TrashMigrationTest` (38), `TrashNamesTest` (10), `RestoreExecutorTest` (+3). **Nicht abgedeckt (Testlücken aus dem `qa-check`):** `MirrorEngine`-Verdrahtung (`trashMigrationAllowed`, `pcRejectsNewTrashName`, Warnung in `finish`), `PcTrashNameMemory` (SharedPreferences-Teil), `PhoneTrashSide` (SAF) und die smbj-Adapter (`renameDir`, `deleteEmptyDir`) ohne Fake, `progressed`/`current == null` und Verwerfen der `.s2ptmp` bei `DownloadSizeException`, Migration und Wiederherstellen im selben Lauf, parallele Übertragungen gegen `PcTrashMover.dirName`, Papierkorb als Sync-Inhalt über echte Ordnerlisten. **Seit 0.16.15 (Angabe Development, SYNC-20261111-217):** `DataIntegrityTest` +1 Test (`speicherFreigeben_neupruefungVorLoeschenErkenntBearbeitung`); Gesamtzahl nicht nachgemeldet. **Stand 0.16.11 (Angabe Development, SYNC-20261111-209): 50 Klassen, 509 Tests, 0 Fehler; nicht von QA bestätigt.** Neu: `WorkerOutcomeDecisionsTest` 14 Tests für die neuen reinen Entscheidungen in `SyncDecisions` (`mergeFailures`, `summaryKind`, `staleResolved`, `unreachableAction`) und `OldFileRecovery` (P5; Auslagerung ohne Verhaltensänderung, 0.16.10/0.16.11). Zusätzliche instrumentierte Tests (nur Emulator/Gerät, QA): `ContentTriggerArmTest` (B5, Test-WorkManager) und `CredentialCryptoInstrumentedTest` (S5 «Schlüssel gelöscht» über `CredentialCrypto.alias`, nur für Tests; der echte Schlüssel bleibt unberührt). Die Lücken «B1 Ausnahme in work()», B4, P5, B5 und S5 aus SYNC-20261111-163 gelten damit als geschlossen; die Ausführung der androidTests liegt bei QA (SYNC-20261111-208). androidTest (nur kompiliert, Ausführung durch QA, SYNC-20261111-189): `SyncWorkerGateTest` 3, `CredentialCryptoInstrumentedTest` 5; Abhängigkeit `androidx.work:work-testing` nur als `androidTestImplementation` (DEC-240). **Letzter von QA ausgeführter Lauf:** 2026-11-11 01:07, JDK 17, Version 0.15.2, `gradlew.bat :app:testDebugUnitTest --rerun --no-build-cache`: 40 Klassen, 377 Tests, 0 Fehlschläge, 0 Fehler, 0 übersprungen (QA, SYNC-20261111-164). Frühere Stände: 0.15.0 373 Tests (Angabe Development, SYNC-20261111-142 bis -146, -152); 0.14.7 287 Tests (Gesamtlauf Development SYNC-20261110-119, 2026-11-10, JDK 17); QA -088 2026-11-09 nach 0.14.3: 32 Klassen, 272 Tests grün; 0.12.1: 25 Klassen, 143 Tests grün

**Instrumentierte Tests:** vorhanden: 3 Klassen, 18 `@Test` laut Quelltext (`MigrationTest` 6, `MsgInstrumentedTest` 6, `PcGuidDaoTest` 6; Documentation 2026-11-11 per Zählung). Letzter dokumentierter Lauf: QA 2026-11-09 auf Emulator `LeoSync_API29(AVD)` (Android 10), damals nur `MigrationTest` mit 3 Tests: 3/3 bestanden. QA 2026-11-09 (Stand 0.13.2, SYNC-20261109-053): `connectedDebugAndroidTest` 16/16 grün (`MigrationTest` 4, `MsgInstrumentedTest` 6, `PcGuidDaoTest` 6). **Nicht ausgeführt:** der aktuelle Stand mit 18 Tests, insbesondere `MigrationTest.folderLayoutFromVersion8` (8→9 am Emulator mit echten Daten geprüft, QA -088) `MigrationTest.smbEncryptionFromVersion9` (Migration 9→10, 0.15.0; laut Development nicht ausgeführt); `connectedDebugAndroidTest` wurde für 0.15.x insgesamt nicht ausgeführt (der QA-Lauf 2026-11-11 umfasste nur `testDebugUnitTest`)

### Qualitätssicherungsmechanismen im Überblick

| Mechanismus | Wirkung | Quelle |
|---|---|---|
| Unit-Tests beim Standard-Build | `build.bat` führt `testDebugUnitTest bundleRelease assembleRelease assembleDebug` aus und legt `releases\LeoSync-<v>.aab`, `.apk` (signiert) und `-debug.apk` ab (seit 0.19.0; `-Debug` nur `assembleDebug`); ein Testfehler bricht den Build ab (ausser `-SkipTests`) | `build.md` |
| Kompilierung mit R8 im Release | `isMinifyEnabled`/`isShrinkResources` = true; deckt fehlende Keep-Regeln erst zur Laufzeit auf, nicht im Test | `app/build.gradle.kts` |
| Room-Schema-Export | `exportSchema = true`, Schemas `1.json`–`12.json` in `app/schemas/…/` (Stand 0.19.5; seit 0.29.0 DB-Version 14); Grundlage für `MigrationTest` | `AppDatabase.kt`, `app/build.gradle.kts` |
| Strings-Parität | schlägt fehl, wenn DE/EN-Schlüssel, Platzhalter oder Plural-Formen abweichen | `StringsParityTest.kt` |
| Schutzbremse etc. zur Laufzeit | Fachliche Sicherungen der App (Löschschutz, Prüfstufen), keine Testmechanismen; Logik teilweise per Unit-Test abgesichert | `MirrorGuardTest`, `VerifyLevelTest` |
| Manuelle Release-Checkliste | Deckt Engine, SMB, Hintergrund, Migration auf echtem Gerät ab | `build.md` |
| Selbsttest Auftragsverwaltung | `tools/Auftrag-Selbsttest.ps1` prüft `tools/Auftrag.ps1` (DEC-264): 17 Fälle, zuletzt 212 Prüfungen (laut Auftrag SYNC-20261112-260; Fall 17: Eingabeprüfung, `-Help`, Pfade, Kurznamen, `check`-Zusammenfassung). Kein Teil des App-Builds. Bedienung: `coordination/README.md` §13 | `tools/Auftrag-Selbsttest.ps1` |
| Selbsttests der Werkzeuge: Arbeitsordner und weitere | Die Selbsttests arbeiten unter `tmp/` im Projekt, nicht im Temp-Ordner (DEC-323). Weitere: `tools/decisions-Selbsttest.py`, `tools/Auftrag-guard-Selbsttest.ps1`, `tools/navigiere-Selbsttest.ps1`. Stand 2026-11-27 laut SYNC-20261127-674: `decisions` 21/21, `Auftrag-guard` 112/112 (von Documentation nicht ausgeführt). Kein Teil des App-Builds | `tools/` |

---

### Stand 0.30.0 (2026-11-28, PC-Suche mit Windows-Kennzeichnung; laut Development, SYNC-20261128-725)
- `testDebugUnitTest`: 117 Klassen, 1283 Tests, 0 Fehler (2 neue in `PcFinderTest`). Netzschritt und Darstellung haben keinen eigenen automatischen Test; nicht gebaut, nicht im Emulator geprüft.
- **QA** (SYNC-20261128-729, Emulator API 35; kein App-Fehler): `testDebugUnitTest` 1283 Tests, 0 Fehler, `assembleDebug` erfolgreich; `lintDebug` und `connectedDebugAndroidTest` nicht ausgeführt. Bestanden: echter Windows-PC mit Rechnername, Kennzeichnung und Platz zuoberst (auch bei kleinerer Adresse eines Geräts ohne Kennzeichnung), Antippen übernimmt nur die Adresse; echtes NAS und nachgestelltes Samba ohne Kennzeichnung und ohne Gegenaussage; «PC neu suchen» mit gespeichertem Namen in 4 Fällen (gleiche Kennung mit neuer Adresse; anderer Name; gleicher Name mit Windows-Merkmal; gleicher Name ohne). Ohne gespeicherten Rechnernamen nicht eigens im Emulator geprüft. Suchdauer unverändert: nur Windows-PC 5,83–5,85 s (0.29.11: 5,84–5,89 s; je 3 Läufe), mit 3 Geräten 5,85–6,00 s. Ein Gerät, das den Anmeldeschritt unbeantwortet lässt, ist nicht geprüft (laut Code höchstens 4 s je Gerät, parallel).
- **Protokollierung am Windows-PC** (Nachtrag in 729; Ausgaben vom Benutzer geliefert): Im Zeitfenster der Prüfsuchen am 2026-11-28, 15:10–15:45, bei eingeschalteter Überwachung der Anmeldung (Erfolg und Fehler) kein Ereignis 4625 und keine Einträge in `SMBServer/Security` und `SMBServer/Operational`. Grenzen: ein Rechner mit seinen Einstellungen, andere Protokolle und Überwachungsrichtlinien nicht geprüft, keine Gegenprobe mit absichtlichem Fehlversuch. Am NAS offen.
- **UX** (SYNC-20261128-728, `LeoSync_API36`, ein echter Windows-Treffer): bestanden in EN hell Schrift 1,0 sowie DE dunkel 1,5 und 2,0; Antippen übernimmt die Adresse. Nicht geprüft: lange Namen, «Name unbekannt», mehrere Treffer und Reihenfolge im Bild, DE hell, EN dunkel, grosse Schrift hell, TalkBack (nur Oberflächenbaum gelesen), «PC neu suchen».
- **Beobachtung, Ursache ungeklärt, kein App-Fehler nachgewiesen:** Das Ergebnisfenster war vereinzelt nur teilweise gezeichnet (unten abgeschnitten), obwohl der Elementbaum vollständig war: bei UX in 2 von 12 Suchen (nach Auslesen des Baums und 8 s vollständig; nicht nur direkt nach dem Emulatorstart), bei QA zweimal direkt nach dem Emulatorstart (auch nach 10 s und Wischen), danach 10 von 10 vollständig. Offen, ob es am Emulator oder an der App liegt und ob es schon vor 0.30.0 auftrat; Empfehlung UX: beim Test am echten Handy darauf achten.

### QA-Stand 0.29.12 bis 0.29.15 (2026-11-28, Emulator; Kette K-20261128-1 und Vorlauf)
Angaben aus den QA-, UX- und Development-Aufträgen; von Documentation nicht ausgeführt. Nur Emulator und lokaler SMB-Testserver, kein echtes Gerät.
- **Unit-Tests ohne Fehler:** 1276 (0.29.12), 1277 (0.29.13), 1280 (0.29.14), 1281 (0.29.15). Neu: `TextFindingsTest` (4, darunter ein Wächter gegen «Sync» allein in `res/values-de`), `EdgeToEdgeThemeTest` (1), 3 Tests in `ProblemsTest`, 1 Test in `ImportChecklistTest`. `lintDebug` mit 0.29.13: 0 Fehler (269 Warnungen, 1 Hinweis).
- **0.29.12** (SYNC-20261128-711, API 35, bestanden): Der Grund in der Statuszeile folgt dem Sprachwechsel; kein «IOException:» in Meldungen und Verlauf; Hinweis bei anderem Laufwerk in DE. **Nicht geprüft:** der Hinweis auf geänderte Dateien im Emulator, weitere Überspring-Gründe wie «Anmeldung pausiert» (nur Unit-Test), alte Einträge aus 0.29.11.
- **0.29.13** (SYNC-20261128-715, bestanden): Systemleisten lesbar und Inhalt nicht verdeckt (API 35 mit Gesten und drei Tasten; API 29, dort mit 0.29.14). API 35 mit eingeschalteter Beschränkung `FGS_BOOT_COMPLETED_RESTRICTIONS`: Nach dem Neustart wurde der Vordergrunddienst abgelehnt, WorkManager fing das ab, kein Absturz, der Lauf übertrug vollständig. Nach einem App-Update keine Ablehnung, Lauf vollständig. **Nicht geprüft:** Android 11 bis 14, 16 und 17; Neustart mit vorgemerktem Fortsetzen-Lauf.
- **0.29.14** (QA SYNC-20261128-719, API 35; UX SYNC-20261128-718, API 36; bestanden): je Profil genau eine Meldung bei verlorenem Zugriff (ein und zwei Profile), sie verschwindet nach der Neuwahl ohne Lauf; andere Meldungen unverändert; UX auch bei Schrift 1,5. **Nicht geprüft:** Update mit gespeicherter Meldung aus 0.29.12 (keine passende APK). Meldungen aus Läufen vor 0.29.12 können laut Development bis zum nächsten gelungenen Lauf eine zweite Seite zeigen.
- **0.29.15** (QA SYNC-20261128-722, API 35, nur Englisch; bestanden): Der Import-Tipp zählt nur importierte Profile (Import «Hinzufügen» und «Ersetzen»), neu angelegte warten ohne Tipp. Nach einem Lauf mit erreichbarem PC erschien beim Zugriffsverlust genau eine Seite. **UX SYNC-20261128-723** (API 36, bestanden): neues Profil und Import in EN hell 1,0 bzw. DE dunkel 1,5. **Nicht geprüft:** durch UX ein Lauf bzw. Verbindungstest mit erreichbarem PC, DE hell 1,0 und EN 1,5; durch QA vor 0.29.15 angelegte Profile.
- **Liste der Freigaben am Testserver** (SYNC-20261128-709, API 35, App 0.29.11): nach dem zweiten Fix des Werkzeugs bestanden (`-ReadOnlyShare -SecondShare`, mehrfaches Öffnen), ebenso die Gegenprobe `QARO`.

### QA-Stand 0.29.11 (2026-11-27, Emulator; SYNC-20261127-701)
- Instrumentierte Tests (`connectedDebugAndroidTest`): je **63 Fälle, 0 Fehler** auf API 29, 35, 36 und 37; auf API 35 bis 37 je 2 übersprungen (`MsgInstrumentedTest`: `sameCodeFollowsTheActiveLanguage`, `storedRunShowsActiveLanguageNotWritingLanguage`).
- Funktionsprüfungen nur auf API 35 am lokalen SMB-Testserver (nur SMB 2.0.2), Ergebnisse je Punkt in §8. Keine Fehler mit Datenverlust gefunden. **Kein echter PC oder NAS in diesem Lauf, kein Release-Build.** Folgeaufträge an Development: SYNC-20261127-702 (fehlende automatisierte Tests), SYNC-20261127-703 (Zähler im Verlauf).

### QA-Stand 0.27.1 bis 0.27.3 (2026-11-26, Emulator; SYNC-20261126-606, -620, -622)
- Debug 0.27.2 und 0.27.3 (AVD `LeoSync_API35`): `testDebugUnitTest` **1145 Tests, 0 Fehler**; `assembleDebug` und `lintDebug` erfolgreich.
- Bestanden: Statistik-Hinweis DE/EN, deutscher Tipp-Titel bei Schrift 2,0, «Übernehmen» aus dem Profil-Editor (kein Lauf, Überschrift «Ready»), Teilübernahme bei zwei PCs. Der Fehler aus 0.27.2 bei Übernahme nacheinander ist mit 0.27.3 behoben und nachgeprüft.
- Navigation (Debug 0.27.1, `Medium_Phone_API_37.0`): siehe §14.11.
- **Release-APK 0.27.0** (R8, SYNC-20261126-607): Kernabläufe, Export/Import, Konflikt, Papierkorb, Fotoprofil, Statuskarte bei Schrift 2,0, PC-Suche und «PC neu suchen» mit nachgestelltem IP-Wechsel (Testfreigabe) bestanden; ein nachgestellter fremder Rechner erhielt nur `NEGOTIATE`. Grenzen: nur Emulator, keine Update-Installation über eine ältere Release-Version.

### QA-Stand: Version 0.27.0 (2026-11-26, SYNC-20261126-591, -593)
- `testDebugUnitTest`: **105 Klassen, 1142 Tests, 0 Fehler**; `assembleDebug`, `assembleDebugAndroidTest` und `lintDebug` erfolgreich.
- Instrumented-Tests (`am instrument`): **58 Tests OK auf API 35 und auf API 37**; `MigrationTest` (inkl. `splitSwitchesFromVersion12`, DB-Version 13) und `MoveHostDaoTest` auf API 37 einzeln: 12 Tests OK.
- Android 17 (API 37, AVD `Medium_Phone_API_37.0`, targetSdk 36) geprüft: Update-Start, Berechtigungen Benachrichtigungen und Medien (ohne, teilweise, voll), Foreground-Dienst `dataSync`, Pause, WLAN-Unterbruch mit Nachlauf, Akku-Hinweis, SMB 2.0.2 (Testfreigabe), Profil-Export/Import.
- **Nicht geprüft:** SMB 3/Verschlüsselung auf API 37; targetSdk 37 (`ACCESS_LOCAL_NETWORK` ist dort vorhanden, Flag `REVOKE_WHEN_REQUESTED`; keine Aussage für targetSdk 37).
- Neue Testklassen seit 0.25.16 (laut Development): `MediaKeysTest`, `ExtraFoldersTest`, `SplitSwitchesTest`, `PcFinderTest`, `UxHelpers589Test` (JVM), `MoveHostDaoTest` (androidTest); ergänzt: `MediaAccessTest`, `FolderLayoutGuardTest`, `MigrationTest`.

Die Zahlen in den folgenden Tabellen beschreiben ältere Stände und sind nicht neu gezählt.

---

## 2. Build-System

| Komponente | Wert | Quelle |
|---|---|---|
| Gradle | 9.8.2 (Wrapper) | `gradle/wrapper/gradle-wrapper.properties` |
| Android Gradle Plugin | 9.5.0 (Kotlin eingebaut, kein `kotlin-android`-Plugin) | `build.gradle.kts` |
| Kotlin | 2.4.21 (`kotlin-gradle-plugin`, Compose-Compiler-Plugin gleich) | `build.gradle.kts` |
| KSP | 2.3.13 (Room-Compiler) | `build.gradle.kts` |
| Room | 2.8.5 | `app/build.gradle.kts` |
| Compose BOM | 2024.12.01 | `app/build.gradle.kts` |
| WorkManager | 2.10.0 | `app/build.gradle.kts` |
| SMB | `com.hierynomus:smbj:0.14.0` (seit 0.24.8), `org.bouncycastle:bcprov-jdk18on:1.87` (ausdrücklich), `com.rapid7.client:dcerpc:0.12.13` | `app/build.gradle.kts` |
| SDK | compileSdk 36, targetSdk 36, minSdk 29 | `app/build.gradle.kts` |
| Java | Source/Target 17; Build läuft mit JDK 17–25 | `app/build.gradle.kts`, `build.md` |
| Modul | nur `:app` (Einzelmodul) | `settings.gradle.kts` |
| Flavors | **keine** | `app/build.gradle.kts` |
| Gradle-Optionen | `org.gradle.parallel=true`, `org.gradle.caching=true`, 3 GB Heap | `gradle.properties` |

**Build-Typen**

- `debug`: `applicationIdSuffix = ".debug"`, `versionNameSuffix = "-debug"` (parallel zur Release-App installierbar).
- `release`: R8 + Ressourcen-Shrinking, `proguard-rules.pro`; signiert nur, wenn `keystore.properties` existiert (wird vom Builder erzeugt, nicht in Git).
- Version aus `version.properties` (`versionCode = MAJOR*1_000_000 + MINOR*1_000 + PATCH`).

**Besonderheiten für Tests**

- `ksp { arg("room.schemaLocation", "$projectDir/schemas") }`: Schemas werden beim Build nach `app/schemas` geschrieben.
- `kspReleaseKotlin` läuft nach `kspDebugKotlin` (verhindert Schema-Race, siehe Kommentar in `app/build.gradle.kts`).
- `androidTest`-Assets enthalten `app/schemas` (für `MigrationTestHelper`).
- `TestTexts` (Unit-Test-Hilfsklasse) sucht `src/main/res` bzw. `app/src/main/res` relativ zum Arbeitsverzeichnis. Gradle startet Unit-Tests im Modulordner `app/`; ein Aufruf aus einer IDE mit anderem Arbeitsverzeichnis kann daran scheitern.

### Befehle

Alle Befehle aus dem Projektwurzelordner (Windows: `gradlew.bat`). Die Tasks sind Standard-AGP-Tasks; die Projektkonfiguration definiert **keine** eigenen Test- oder Prüf-Tasks. Der Hinweis „nicht ausgeführt“ gilt für diese Dokumentation: Befehle wurden hier aus der Konfiguration abgeleitet, nicht gestartet. **Berechtigungen:** Debug-/Test-Builds, Tests, Lint und Emulator-Installationen darf QA & Testing selbstständig ausführen; Release-Builds und `build.bat` nur der Inhaber; andere Rollen bauen nicht (`CLAUDE.md` §1).

| Befehl | Zweck | Umfang | Wann |
|---|---|---|---|
| `build.bat` | Standard-Build des Projekts: Hash-Prüfung, Versionserhöhung, Unit-Tests, Release-APK nach `releases\` | Debug-Unit-Tests + `bundleRelease` + `assembleRelease` + `assembleDebug` (seit 0.19.0; `-Debug` nur `assembleDebug`) | **Nur Projektinhaber** (Release; ändert `version.properties`). Auch QA verwendet es nicht |
| `build.bat -SkipTests` / `-Force` / `-Debug` / `-NoPause` | Tests überspringen / immer bauen / Debug-APK / ohne Tastendruck am Ende | wie oben | Nur Inhaber, nach Absprache |
| `gradlew.bat testDebugUnitTest` | Alle JVM-Unit-Tests (Debug) | 81 Testklassen (858 `@Test`, Quelltext 0.21.1), kein Gerät; Gradle braucht JDK 17+ (die Shell-Standard-`JAVA_HOME` zeigt auf Java 8; z. B. `C:\Program Files\Android\Android Studio\jbr` verwenden) | Nach jeder Änderung an Logikklassen, Texten (`strings_*.xml`) oder Datenmodell-Klassen |
| `gradlew.bat testDebugUnitTest --tests "com.sync2pc.app.MirrorGuardTest"` | Eine Testklasse | 1 Klasse | gezielte Prüfung nach kleinem Eingriff |
| `gradlew.bat testDebugUnitTest --tests "com.sync2pc.app.MirrorGuardTest.massDeleteAbove20Percent"` | Eine Testmethode | 1 Test | Fehlersuche |
| `gradlew.bat testReleaseUnitTest` | Unit-Tests gegen die Release-Variante | wie oben | selten; nur bei Verdacht auf Varianten-Unterschiede |
| `gradlew.bat assembleDebug` | Debug-APK (kompiliert alles inkl. Compose/KSP), Ausgabe unter `app\build\outputs\apk\debug\` | kein Test | **QA darf selbstständig bauen** (`CLAUDE.md` §1); schneller Kompilier-Check, Emulator-Installation |
| `gradlew.bat assembleRelease` | Release-APK mit R8 | kein Test | **nur Inhaber**; nach Änderungen an Abhängigkeiten, Reflection, Room, smbj/dcerpc (R8-Keep-Regeln) |
| `gradlew.bat bundleRelease` | Release-AAB für Google Play (`releases\LeoSync-<v>.aab`) | kein Test | **nur Inhaber** |
| `gradlew.bat testDebugUnitTest bundleRelease assembleRelease assembleDebug` | Befehl, den `build.bat` ausführt; auch „Manuell bauen“ in `build.md` | Tests + Release | Vollprüfung vor Release |
| `gradlew.bat connectedDebugAndroidTest` | Instrumentierte Tests (9 Klassen: `MigrationTest`, `MsgInstrumentedTest`, `PcGuidDaoTest`, `ConflictDaoTest`, `SchedulerWiringTest`, `SyncWorkerGateTest`, `ContentTriggerArmTest`, `CredentialCryptoInstrumentedTest`, `EncryptionStatusForgetTest`) | 49 `@Test` laut Quelltext 0.21.1, braucht Gerät/Emulator (API ≥ 29); QA und UX ohne Einzelerlaubnis, übrige Rollen nur mit Erlaubnis pro Lauf (`CLAUDE.md` §1; laut Auftrag SYNC-20261112-276) | Nur bei geändertem Entity/Schema (`Entities.kt`, `AppDatabase.kt`, Schemas) und laufendem Gerät/Emulator |
| `gradlew.bat lintDebug` | Android-Lint (AGP-Standardtask) | keine projektspezifische Lint-Konfiguration vorhanden | optional; QA darf ausführen; Ergebnis bisher nicht dokumentiert |

Reports: JUnit-HTML unter `app/build/reports/tests/testDebugUnitTest/`; Build-Log von `build.bat` unter `.build/last-build.log`.

---

## 3. Teststruktur

```
app/
  schemas/com.sync2pc.app.data.AppDatabase/1.json … 12.json   (Room-Schemas, Testgrundlage)
  src/
    test/java/com/sync2pc/app/          JVM-Unit-Tests (81 Klassen mit 858 `@Test` laut Quelltext 0.21.1, zuzüglich Hilfsklasse TestTexts)
    androidTest/java/com/sync2pc/app/   9 Klassen (49 @Test): MigrationTest, MsgInstrumentedTest, PcGuidDaoTest, ConflictDaoTest, SchedulerWiringTest, SyncWorkerGateTest, ContentTriggerArmTest, CredentialCryptoInstrumentedTest, EncryptionStatusForgetTest
```

Es gibt keine `testFixtures`, keine Testressourcen-Ordner (`src/test/resources`), keine gemeinsamen Testdatendateien. Testdaten werden in den Tests selbst aufgebaut (Hilfsfunktionen wie `st()`, `e()`, `p()`, `item()`). Einzige Hilfsklasse: `TestTexts.kt` (lädt `strings*.xml` aus `src/main/res` und installiert einen deutschen `Texts.Resolver`, damit Texte in JVM-Tests aufgelöst werden; ohne Android-Context).

Testarten und Zuständigkeiten:

```mermaid
flowchart LR
  A[Logik-Klassen ohne Android] -->|JUnit, JVM| B[testDebugUnitTest]
  C[Room-Migrationen, DAO-Tests, WorkManager-Verdrahtung work-testing] -->|AndroidJUnit4| D[connectedDebugAndroidTest]
  E[SyncEngine / MirrorEngine / SMB / Worker / UI] -->|nur manuell| F[build.md Checkliste]
```

---

## 4. Vorhandene Tests im Detail

Pfade relativ zu `app/src/test/java/com/sync2pc/app/` (Ausnahme: `MigrationTest`). Zahl = `@Test`-Methoden.

### 4.1 Synchronisations-nahe Logik (Ordner-Sync, Entscheidungshilfen)

| Datei | Getestet | Geprüfte Szenarien (aus dem Testinhalt) | Tests |
|---|---|---|---|
| `MirrorGuardTest.kt` | `mirror/GuardPolicy`, `mirror/MirrorGuard` (Schutzbremse und Inhaltsvergleich) | Massenlöschung > 20 % (genau 20 % noch erlaubt); kleine Ordner ≤ 5 Dateien nur bei „alles weg“; ab 100 Löschungen immer Rückfrage; Prozentgrenze pro Profil, 100 % = nur feste Regeln; verschwundener Unterordner; Stichprobe begrenzt; oberste Verzeichnisse aus Schlüsseln; Abgleich Soll/Ist (alles da, fehlende Datei/Ordner = Abweichung, einzelne Grössenabweichungen toleriert, Grösse der geprüften Seite); gründlicher Vergleich (kleine Dateien komplett gehasht, grosse per Stichprobe, Änderung in der Mitte erkannt) | 14 |
| `TransferPlanTest.kt` | `mirror/TransferPlan` | kleine Dateien zuerst. Die Tests zu `resumeOffset` (Fortsetzen nach Zeitstempel) entfielen mit 0.23.6, weil `TransferPlan.resumeOffset` entfernt wurde; laut Development bleibt 1 Test | 1 (laut Development SYNC-20261120-498; vorher 3) |
| `TransferResumeTest.kt` | `mirror/TransferResume` (Entscheidung vor einer Übertragung, auch bei Wiederholung nach Verbindungsabbruch; SYNC-20261111-166, seit 0.15.5) | erster Versuch wie bisher (mit Versionsschutz erst Papierkorb, dann übertragen; ohne Versionsschutz oder ohne Zieldatei direkt übertragen; geändertes Ziel wird übersprungen); Wiederholung nach eigenem Papierkorb-Verschieben setzt fort statt zu überspringen und verschiebt nie erneut; neu entstandene Zieldatei wird nie überschrieben; Invariante: nie «überspringen» bei fehlendem Ziel nach eigenem Papierkorb. Nur die Entscheidungsfunktion, nicht die Verdrahtung in `MirrorEngine` | 8 (laut Quelltext; Development meldet grün, nicht von QA oder Documentation ausgeführt) |
| `ConflictNameTest.kt` | `mirror/ConflictName` (freier Konfliktname für «Beide behalten», SYNC-20261111-171, seit 0.16.0) | Namenswahl `_conflict-phone`, `-2`, `-3` … mit Obergrenze 100; belegte Namen werden übersprungen. Nur die reine Namensfunktion; die Engine-Fehlerpfade (Umbenennen, Anbieter-Name, Wiederholung) sind nur am Gerät prüfbar (QA SYNC-20261111-178) | n. b. (Zahl nicht angegeben; Development meldet grün) |
| `SkipFollowUpTest.kt` | Begrenzung des Folgelaufs nach übersprungenen Dateien (SYNC-20261111-173, seit 0.16.0) | reine Funktion: höchstens ein Folgelauf pro Stunde (`lastSkipFollowUpAt`); Planung nur bei `deferred > 0` | n. b. (Zahl nicht angegeben; Development meldet grün) |
| `VerifyLevelTest.kt` | `VerifyLevel`/`Profile.verify()`, `PartialHash`, `BackupCodec` (Stufen) | Stufen Wenig/Mittel erzeugen dieselbe Prüfsumme wie früher; „Aus“ liest nichts; „Viel“ komplett bis 256 MB, dann Stichprobe; „Komplett“ deckt jedes Byte lückenlos ab; „Aus“ ist seit 0.25.10 nur noch Altwert und wirkt als „Wenig“, beim Entfernen von Dateien als „Mittel“; unbekannter Code → Standard; Sicherung behält Stufe und trimmt Namen; alte Sicherung ohne Stufe nutzt `verifyUpload` | 7 |
| `FileFilterTest.kt` | `mirror/FileFilter` | leerer Filter akzeptiert alles ausser Temp-Dateien; Positivliste; Negativliste gewinnt; Namensmuster gilt in Unterordnern; seit 0.14.7 meldet `unbalancedPattern` Muster mit nicht geschlossener Klammer | 5 (laut Quelltext, vorher 4) |
| `TrashIndexTest.kt` | `mirror/TrashIndex` (Papierkorb-Index, Wiederherstellen) | Eintrag aus Papierkorb-Pfad (Datumsordner nötig); Versionsnamen mit Uhrzeit, Rückführung auf Originalnamen, Altformat `_2`, nummerierte Namen nur bei vorhandenem Basisnamen; neueste Version pro Datei; alles eines Tages; ganzer Ordner inkl. Unterordner; nur eine Version pro Datei auswählbar; Datums-Sortierung | 8 |
| `TrashPolicyTest.kt` | `mirror/TrashPolicy` | Ablauf alter Datumsordner (Stichtag selbst bleibt), fremde Ordnernamen laufen nie ab, Stichtagsberechnung | 3 |
| `TrashPurgeTest.kt` | `mirror/TrashPurge` | Regeln (nie fremde Ordner löschen), gleicher Stichtag wie Aufbewahrung, Kodierung/Dekodierung, Betroffenheit nach Seite, reservierte Einträge bleiben erhalten | 5 |
| `TrashPurgeConfirmedTest.kt` | `mirror/TrashPurge.planConfirmed` (bestätigter Stand beim Aufräumen, DEC-144) | ganzer Tag; neuere Version bleibt; geänderte Grösse; vorgemerkte bleiben; verschwundene Einträge/Tage unabhängig; `dateDir`; seit 0.11.10 | 6 |
| `InterventionRegistryTest.kt` | `mirror/InterventionRegistry` (Zustandslogik der Eingriffe beim laufenden Sync) | Warten/Laufen/Fertig; ein Eingriff je Profil; Abbrechen nur wartend; Neustart nach Abbrechen; Zustellung bzw. nicht zustellbares Ergebnis; Fehlertext; Zähler; Stand nach Development -036 | 8 |
| `FreeRulesTest.kt` | `sync/FreeRules` (Speicher freigeben) | Alter, Ordner inkl. Unterordner, Typen/Endungen, Grösse und Ausnahmen, Auswahl behält ungesicherte Favoriten und ganze Gruppen | 5 |
| `FolderNamesTest.kt` | `sync/FolderNames`, `sync/PartialHash` | Monat aus umbenannten Ordnern; Standardnamen; erzeugte Namen sind keine Kandidaten; Konfliktnamen ab „2“; gleicher Basisname; Bereinigung; Teilhash-Bereiche und Abhängigkeit von der Dateigrösse | 9 (laut Quelltext) |
| `FilenameDateParserTest.kt` | `media/FilenameDateParser`, `smb/SmbTarget` | gängige Datumsmuster im Dateinamen, Epoch-Millisekunden, kein Datum, SMB-Pfad-Parser | 4 |
| `LocalTreeLabelTest.kt` | `mirror/LocalTree` (nur Beschriftung) | Download-Picker-Pfade werden gekürzt | 1 |

**Nachtrag 0.21.0 (SYNC-20261120-464):** Neue Testfälle in `TargetResolverTest` (`MONTH_ONLY`, Jahres-Codes inkl. Rückfrage und Mapping, `FLAT`-Pfade, Schalter-Zuordnung, `choices`, Codeeigenschaften, Eingabeprüfung Monat 0), `RemoteFinderTest` (Jahresvarianten, `FLAT`), `FolderLayoutGuardTest` (Sperre für alle Codes), `ProfileOverlapTest` (neue Codes blockiert) und `BackupCodecTest` (neue Codes werden gelesen; der Test «unbekannter Code» nutzt jetzt `YEAR_MONTH_DAY`). Stand Development 2026-11-20: `gradlew.bat testDebugUnitTest` 858 Tests, 0 Fehler (gezielt vorher 131 Tests in `TargetResolverTest`, `RemoteFinderTest`, `FolderLayoutGuardTest`, `ProfileOverlapTest`, `BackupCodecTest`, `ProfileWizardTest`); kein Build, kein Emulator-Test. 0.21.1 (Compose-State, `rememberSaveable`) ist nicht testbar ausgeführt; Prüfung im Emulator durch UX/QA offen.

### 4.2 Daten, Profile, Sicherung, Diagnose

| Datei | Getestet | Geprüfte Szenarien | Tests |
|---|---|---|---|
| `BackupCodecTest.kt` | `backup/BackupCodec`; zusätzlich `StaleCheck`, `SpaceFreer` | Round-Trip ohne Passwort; Passwörter verschlüsselt und wiederhergestellt; falsches/fehlendes Passwort importiert Profile trotzdem; ältere Sicherung bekommt Standardwerte; fremde und zukünftige Dateien werden abgelehnt; Erinnerung „veraltet“ alle drei Tage; Live-Photo-Paare bleiben zusammen; Schalter `syncOffWifi` im Round-Trip (Boolean) und fehlender Schlüssel bleibt fehlend (seit 0.11.7). Seit 0.13.0 drei Tests zur PC-Erkennung: Round-Trip von `pcCheck`/`pcGuid`/`pcGuidHost`; ältere Sicherung ohne diese Felder → `WIFI` und leer; Normalisierung beim Einlesen (Kleinbuchstaben/Host getrimmt; unbekannter Modus oder Null-UUID → `WIFI`/leer). Seit 0.14.3 (DEC-209) zusätzlich `folderLayout`: Round-Trip, fehlendes Feld → V1, unbekannter Code → Profil wird nicht importiert | 17 (laut Quelltext; seit 0.15.0 inkl. `smbEncryption`-Feld; Gesamtlauf Development 373 grün). Seit 0.16.0 erweitert: unbekannter `smbEncryption`-Wert → `REQUIRED`, fehlender → `PREFERRED` (DEC-234); Zahl nicht nachgezählt |
| `ProfileOverlapTest.kt` | `data/ProfileOverlap` (seit 0.15.0 typübergreifend Fotos ↔ Ordner-Profil und kanonischer Handy-Ordner, DEC-092/-134) | gleiche Quelle trotz anderer Schreibweise; zusätzlicher Ordner = teilweise; Oberordner = teilweise; anderes Ziel/andere Ordner = ok; Bearbeiten desselben Profils ist kein Konflikt; Ordner-Profile vergleichen lokalen Ordner; verschachtelte Ordner-Profile warnen. Seit 0.14.3 zusätzlich Ordnerstruktur (DEC-209): zweites Fotoprofil mit gleichem Ziel und anderer Struktur wird blockiert, verschachteltes Ziel warnt | 19 (laut Quelltext, vorher 13; 0.15.0 laut Development grün). Seit 0.16.0 erweitert: Fotos ↔ Ordner datenträgerunabhängig (SD-Karte), Ordner auf der Speicherwurzel warnt (DEC-235); Zahl nicht nachgezählt |
| `ProfileWizardTest.kt` | `data/ProfileWizard` | Schritte je Profiltyp (Schutzbremse nur bei Ordner-Profilen, zuletzt); Pflichtfelder (WLAN optional); Speichern ab erstem optionalem Schritt. Seit 0.14.3/0.14.4 zusätzlich Vorlagenwahl im Assistenten (Eigentümer-Vorlage nur Anzeige, `effectiveLayout`, DEC-209) | 6 (laut Quelltext, vorher 3) |
| `TargetResolverTest.kt` | `sync/TargetResolver` (mit Fakes für `RemoteDirs`/`MappingStore`; DEC-209) | je Vorlage V1/V2/V3: neue Ordner, vorhandener Standardname auch in anderer App-Sprache, Heimatland/ohne GPS, Rückfrage bei umbenanntem Ordner (V3: eine Gruppe je Monat), gespeicherte Zuordnung mit 1 bzw. 2 Segmenten, Bereinigung jedes Segments, verschwundener Zuordnungsordner wird neu entschieden, Simulation schreibt keine Zuordnungen, Live-Foto-Video im selben Ordner, `monthFolders` (a/b/c, für jede Vorlage gleich, Cache und `folderCreated`), offline listet nichts, `decisionSegments` je Vorlage | 27 (laut Quelltext; Lauf QA -088 grün) |
| `RemoteFinderTest.kt` | `sync/MonthFolderSearch` (`locate`, `monthOfLocation`), `SpaceFreer.RemoteFinder` (DEC-136, DEC-209) | Pfad zerlegen (letztes Jahressegment, 1–2 Ordner, unbekannte Form → null); Fund je Vorlage in Monats-, Länder- und Unterordnern, nach Handverschiebung, nie in anderen Monaten; gleicher Name und gleiche Grösse mit anderem Inhalt gilt nicht als gefunden; nicht lesbare Handy-Datei bleibt; Prüfung des Entscheidungspfads (`validateDecisionPath`) | 17 (laut Quelltext; Lauf QA -088 grün) |
| `FolderLayoutGuardTest.kt` | `data/FolderLayoutGuard`, `FolderLayout` (DEC-209) | gesperrtes Profil behält gespeicherte Vorlage, übrige Felder werden gespeichert; ungesperrtes Profil darf wechseln, offene Rückfragen gehören dann zur alten Vorlage; unbekannter Code wird auf einen gültigen normalisiert (nie ungültig in die DB); Codes stabil, `parse` streng | 6 (laut Quelltext; Lauf QA -088 grün) |
| `NumberInputTest.kt` | `data/NumberInput` (Zahlenfelder Profilformular, DEC-217) | leer/nicht numerisch ist nie ein Wert; Grenzen Papierkorb-Tage, Prüfintervall, Schutzbremse; Zwischenwerte beim Tippen ergeben nie eine falsche Zahl; Tippfilter lässt nur Ziffern zu und begrenzt die Länge | 6 |
| `ChangeConfirmTest.kt` | `data/ChangeConfirm` (Bestätigung bei Richtung/Löschungen, DEC-216) | keine Änderung = kein Dialog; Richtungswechsel fragt; Einschalten von «Löschungen übernehmen» fragt, Ausschalten nicht; beide Auslöser ergeben zwei Absätze; neues Profil, Fotos-Profil und fehlender Ausgangsstand fragen nie | 5 |
| `CredentialGroupsTest.kt` | `data/CredentialGroups` | gleicher Benutzer/Server/Passwort = ein Eintrag; Abweichungen getrennt; Profile ohne Benutzer ignoriert | 3 |
| `TrashNoMediaTest.kt` | `mirror/TrashNoMedia`, `MirrorEngine.isInTrash` (DEC-263) | `.nomedia` im Handy-Papierkorb, Ausnahmen `msd:`/`msf:`, Segment-Filter (laut Auftrag SYNC-20261112-272; Einzelfälle nicht im Quelltext geprüft) | nicht gezählt (0.16.36; Development: Gesamtlauf 611 Tests grün) |
| `TrashMigrationTest.kt` | `mirror/TrashMigration` (DEC-260, DEC-263) | Altnamen-Migration; `.nomedia` im Altordner wird entfernt statt verschoben (0.16.36, laut Auftrag; Datei war schon vorher vorhanden, Zahl nicht nachgezählt) | nicht gezählt |
| `TrashViewRulesTest.kt` | `mirror/TrashViewRules` (Seitenfilter, Auswahlbereinigung, DEC-269; seit 0.16.43 `emptyIsPhoneOnly`) | neu in 0.16.38 laut Auftrag SYNC-20261112-278; Einzelfälle nicht geprüft; 0.16.43: 1 neuer Test (laut -291) | nicht gezählt |
| `ProfileStatusIconsTest.kt` | `ui/ProfileStatusIcons.visible` (DEC-270) | alle 8 Kombinationen WLAN/PC/Schild, Reihenfolge, keine Lücke (laut Auftrag SYNC-20261112-285) | 9 laut Development (0.16.41); Gesamtlauf 637 Tests (0.16.41/0.16.42), 638 (0.16.43), jeweils 0 Fehler, Angabe Development |
| `sync/LastSyncTest.kt` (0.28.0) | `LastSyncRules`, `LastSyncStore`, `missingNames` (DEC-316); dazu seit 0.28.0 in `ProfileStatusIconsTest.kt` der Fall «deaktiviert: kein Symbol» (SYNC-20261126-617) | rein | 9 `@Test` in `LastSyncTest` (im Quelltext gezählt, von Documentation nicht ausgeführt) |
| `PcNameTest.kt` (0.29.0, erweitert 0.29.2) | Rechnername als zweites Merkmal der PC-Erkennung, Bedingungen der stillen Übernahme (DEC-317) | rein | 27 `@Test` (Stand 0.29.6, im Quelltext gezählt, von Documentation nicht ausgeführt); Nachweis gegen echten PC offen (QA) |
| `smb/GatedNtlmTest.kt` (0.29.0, erweitert 0.29.2) | Prüfpunkt im NTLM-Austausch (`PcNameGate`) | rein | 9 `@Test` (Stand 0.29.3, gezählt, nicht ausgeführt); dazu `MigrationTest.pcNamesFromVersion13` (DB 13 → 14, instrumentiert) |
| `mirror/VolumeGateTest.kt` (0.29.2) | `VolumeGate`: Halten, offene Frage, «weiter» nur für das gesehene Laufwerk (DEC-284) | rein (Fake-Speicher) | 26 `@Test` (Stand 0.29.6, gezählt) |
| `mirror/VolumeGatePathsTest.kt` (0.29.2) | Zählt die Wege auf, die eine Sitzung ohne Laufwerksprüfung öffnen dürfen | Quelltextprüfung | 2 `@Test` (gezählt, nicht ausgeführt) |
| `mirror/TargetFolderGateTest.kt` (0.29.4) | Zielordner fehlt oder ist leer bei Fotoprofilen, Antworten (DEC-319) | rein (Fake-Speicher) | 11 `@Test` (gezählt) |
| `sync/PcWriteGateTest.kt` (0.29.5, erweitert 0.29.6) | Halt ohne Schreibrecht, Sync-Stand bei Abweisung, parallele Übertragungen ohne Abbruch (DEC-320) | rein | 11 `@Test` (gezählt) |
| `sync/TargetNameChoiceTest.kt` (0.29.6) | Namenskollision und Duplikat bei Fotodateien | rein (Fake-Freigabe) | 6 `@Test` (gezählt) |
| `VolumeCheckTest.kt`, `DataIntegrityTest.kt` (Stand 0.29.6) | Regel der Laufwerksprüfung bzw. Löschfreigabe und PC-Prüfung (Zeilen weiter unten) | rein | 24 bzw. 37 `@Test` (gezählt, nicht ausgeführt) |
| `NotifDogBudgetTest.kt` (0.28.1) | Bildspeicher der Fortschritts-Benachrichtigung unter der Android-Grenze (DEC-318); Anzeige auf API 37 durch QA offen | rein | 1 `@Test` (gezählt, nicht ausgeführt) |
| `FollowUpPlanTest.kt` | `sync/FollowUpPlan` (Frist nach der neusten jungen Datei, Profil-IDs, DEC-272) | neu in 0.17.0 laut Auftrag SYNC-20261113-309; Einzelfälle nicht im Quelltext geprüft | 9 laut Development |
| `FolderCheckTest.kt` | `sync/FolderCheck` (Startwert des globalen Prüfintervalls, DEC-272) | neu in 0.17.0 laut Auftrag; Einzelfälle nicht geprüft | 4 laut Development; Gesamtlauf 651 Tests, 0 Fehler (Angabe Development, nicht von QA bestätigt); `ProfileWizardTest` angepasst; nicht ausgeführt: Gerätetest (WorkManager, MediaStore) |
| `RunSummaryTest.kt` | `sync/RunSummary`, `data/RunGrouping` | Zusammenfassung zeigt nur Geschehenes; Nullwerte entfallen; aufeinanderfolgende ruhige Läufe gruppiert; einzelner ruhiger Lauf bleibt einzeln; Filter Fehler/Übertragung; „gefunden auf PC/Papierkorb“ ist nicht ruhig; Altformat bis 0.3.3 | 6 |
| `DiagnosticsTest.kt` | `diag/Diagnostics`, `VendorHints`, `CrashReporter` | Log-Verdichtung (neues/altes Format, Einzelzeile); Herstellererkennung; Absturzprotokoll behält neueste drei; Trace gekürzt; seit 0.12.4 Maskierung/Pseudonymisierung über `Redactor` (DEC-203); seit 0.14.6 `pcStatusShowsOnlyStateWord` (PC-Status nur als Zustandswort) | 17 (`@Test` im Quelltext gezählt 2026-11-10; Stand 2026-11-09 laut Development 15, grüner Gesamtlauf; Gesamtlauf 2026-11-10 nach 0.14.7 287/287 grün, enthält die Klasse) |
| `RemoteFolderNameTest.kt` | `invalidFolderName` (Ordnername in der PC-Auswahl) | Namensprüfung (leer, Länge, verbotene Zeichen, „.“/„..“, Ende mit Punkt/Leerzeichen, Dublette); seit 0.11.3; im QA-Lauf 2026-11-08 ausgeführt und bestanden | 4 |
| `NetworkRulesTest.kt` | `sync/NetworkRules` (reine Netzentscheidungen, DEC-126) | Tabelle erlaubte Netzart (`onAllowedNetwork`); Schalter + mobile Daten/VPN nötig (`offWifiSyncActive`); Weiterlaufen nach SSID bzw. Netzart (`mayContinue`); Wartezeiten (`retryMinutes`); Erreichbarkeitsversuche (`reachabilityWaits`); seit 0.11.7. Seit 0.13.0 (DEC-204) zusätzlich je Modus `WIFI`/`GUID`/`BOTH`: `needsWifiName`, `eligible`, `mayContinue(mode, …)`, `wifiTriggerMatches` | 12 (laut Quelltext, 6 neu seit 0.13.0; im Gesamtlauf 287/287 grün, QA -053 und Development -119) |
| `PcIdentityTest.kt` | `sync/PcIdentity`, `PcIdentityException` (DEC-204) | Normalisierung der Kennung (Kleinbuchstaben, Null-UUID/leer ungültig); `PcCheckMode.parse` fällt auf `WIFI` zurück; gespeicherte Kennung gilt nur für denselben Host (ohne Gross-/Kleinschreibung); Tabelle `decide` je Modus: `WIFI` blockiert nie, `GUID`/`BOTH` ohne Kennung nie anmelden, ohne gespeicherte Kennung nur bei `USER` lernen, mit gespeicherter Kennung gleich/abweichend; nur `ALLOW`/`ALLOW_AND_LEARN` dürfen anmelden; `PcIdentityException` ist kein Netzwerkfehler (auch verschachtelt) und keine `IOException`, echte Netzwerkfehler werden weiter erkannt; Meldungen lesbar mit Host. Neu seit 0.13.0 | 19 (laut Quelltext; im Gesamtlauf grün, QA -053 und Development -119) |
| `FolderFreerTest.kt` | `mirror/FolderFreer` (`isProtectedDir`, `emptyDirCandidates`; DEC-147) | Profil-Wurzel immer geschützt; `DCIM/Camera` geschützt (handgeschriebene Labels); andere Ordner nicht geschützt; Kandidaten tiefster Ordner zuerst ohne geschützte; geschützte übersprungen, andere bleiben; seit 0.11.8 | 5 |
| `RestoreRetryPolicyTest.kt` | `mirror/RestoreRetryPolicy` (DEC-146) | ab dem 5. Fehlversuch erschöpft; Zähler je Wiederherstellungs-ID; ID-Präfix wird nicht verwechselt (1/12); seit 0.11.8 | 3 |
| `MsgTest.kt` | `l10n/Msg` (Kennung), `data/RunTexts`, `RunGrouping.isIdle`, `RunSummary.NOT_IDLE_KEYS` (DEC-159/DEC-202) | Code rendert wie der Originaltext; Ressourcen-Namen statt IDs gespeichert; Mehrzahl und Verschachtelung überstehen die Speicherung; wörtlicher Text ohne Code; Rückfalltext bei unbrauchbarem Code; unbekannte Felder ignoriert, Tiefe begrenzt; Anzeige in der aktiven statt der Schreibsprache; `isIdle` über Schlüssel bzw. Merkmal-Wörter ohne Code; Log-Zeilen aus Code oder Rückfalltext; `NOT_IDLE_KEYS` sind echte Ressourcen; seit 0.12.0 | 11 (QA-Lauf 2026-11-09 bestanden) |
| `PcLoginTest.kt` | `smb/PcLogin` (Fake-Verbindung, DEC-204/-205) | siehe §7 «PC-Erkennung»: kein `authenticate` bei UNKNOWN/CHANGED/NO_ID/WRONG_NET, Reihenfolge connect → Kennung → Entscheidung → authenticate, Lernen/Neuvertrauen nur nach Commit; seit 0.15.0 zusätzlich Verschlüsselungs-Pflichtprüfung vor/nach `authenticate()` (DEC-222) | 31 (laut Quelltext; vorher 19). Seit 0.16.0 erweitert (`encryptionUnavailable`, DEC-237); Zahl nicht nachgezählt |
| `EtaTest.kt` | `ui/etaSeconds` (Restzeitschätzung) | keine Schätzung vor Mindestdauer/ohne Mindestmenge/bei Fertig oder Überschreitung/über Obergrenze; Schätzung bei belastbarer Rate; Obergrenze genau | 6 (laut Quelltext; im Gesamtlauf grün) |
| `PendingTrashedErrorTest.kt` | `isPendingOrTrashed`, `LocalItemNotReadyException` | siehe §7 «Android-spezifisch» | 4 (Development -050 gezielt grün; im Gesamtlauf enthalten) |
| `DataIntegrityTest.kt` | `ContentCompare`/`PartialHash.comparison`, `PresenceCheck`, Löschfreigabe und PC-Prüfung (DEC-223, R-I1 bis R-I4) | Vollhash über 32 MB, Lesefehler = nicht gleich, Stufe ≥ «Mittel» bei «bereits vorhanden», PC-Kopie vor dem Löschen (laut Auftrag SYNC-20261111-142; Einzelfälle nicht im Quelltext geprüft) | 25 (laut Quelltext; seit 0.15.0, Development: grün) |
| `SyncGateTest.kt` | `sync/SyncGate` (DEC-221) | Sperre, Nachlauf-Merker, Nachlaufart (manuell/automatisch), kein Verlust zwischen Prüfung und Freigabe (laut Auftrag SYNC-20261111-143) | 15 (laut Quelltext; seit 0.15.0, Development: grün). Seit 0.16.0 erweitert um `SyncGate.tryAcquire()` ohne Merker (Sonderaufträge bei belegter Sperre, DEC-233); Zahl nicht nachgezählt |
| `SmbConfigTest.kt` | `smbConfigFor` (DEC-222; Testfall S1 aus SYNC-20261110-129) | Abbildung der Verschlüsselungsstufe auf die smbj-Konfiguration, reine Funktion ohne Verbindung | 6 (laut Quelltext; seit 0.15.0, Development: grün) |
| `HomeStatusTest.kt` | Statuskarte (SYNC-20261110-113 A1/A2/A9) | gut = «alle aktuell»; offener Konflikt, keine Verbindung, Fehler im letzten Lauf nie «aktuell»; ohne/deaktivierte Profile nie «gesichert»; Vorrang «läuft»; Pause; Verbindungsermittlung | 11 (laut Quelltext; seit 0.15.0, Development: grün). Seit 0.16.1 erweitert um den Zustand «Noch nicht alles gesichert» (ausstehende Dateien, DEC-241) und den Standort-Hinweis (DEC-242); Zahl nicht nachgezählt |
| `ScreenLogicTest.kt` | reine Logik von Vorschau, Ordnerauswahl und Konflikten (SYNC-20261110-135 V4/O1, -136 K1) | laut Kopfkommentar der Testklasse; Einzelfälle nicht im Quelltext geprüft | 8 (laut Quelltext; seit 0.15.0, Development: grün) |
| `MirrorPlannerInvariantTest.kt` | `MirrorPlanner`: Invarianten über alle Kombinationen (Seiten, Stand, Richtung, Löschmodus) (seit 0.17.3) | kein `@Ignore` mehr (Architecture 0.21.1) | Anzahl nicht gezählt |
| `FakeShareInjectionTest.kt` | `FakeShare`-Fehlerinjektion `rejectedNames`, `change` (seit 0.17.3) | Fehlerpfade der Übertragung gegen die Fake-Freigabe | laut Auftrag -356 |
| `TransferIntegrityTest.kt` | `mirror/TransferIntegrity` (0.17.4, -333; Upload-Fälle seit 0.23.6) | Fortsetzen nur mit gespeicherter Identität, Teil-Hash, Prüfung des Ziels vor dem Ersetzen; Upload: `uploadResumeOffset` nur bei gleicher Handy-Identität (Grösse, Änderungszeit) | 17 (laut Development SYNC-20261120-498) |
| `NameRulesTest.kt` | `mirror/NameRules` (0.17.4, -337) | Windows-unzulässige Namen, Kollisionen (Gross-/Kleinschreibung, NFC/NFD) | laut Auftrag -356 |
| `RenameMatcherTest.kt` | `mirror/RenameMatcher` (0.18.0, -340) | Paarbildung für Umbenennen/Verschieben (Grösse, Zeit, Kandidat, Ordner) | laut Auftrag -356 |
| `ImportChecklistTest.kt` | `ui/ProtectCards` `nextChecklistStep` (0.19.2) | nächster Schritt der Checkliste «Nach dem Import» | laut Auftrag -362 |
| `VolumeCheckTest.kt` | `mirror/MirrorGuard` `VolumeCheck`/`VolumeStamp` (0.19.1, DEC-284; seit 0.24.8 mit `VolumeStamp.volumeId`, DEC-307) | Laufwerkskennung, Halt bei Wechsel, Einmal-Freigabe; seit 0.24.8 zwei Kennzeichen (Freigabe-Stamm, Datenträger-Seriennummer/Erstellungszeit), Halt nur bei vergleichbarem und abweichendem Kennzeichen, ohne Aussage nie, stille Ablösung bestehender Profile | 19 (laut Development SYNC-20261120-524) |
| `SmbConfigTest.kt` (Erweiterung 0.24.8) | `smbConfigFor` | `signingStaysEnabledInAllLevels`: die gebaute `SmbConfig` hat `isSigningEnabled` (neu ab smbj 0.14.0) in allen Verschlüsselungsstufen an; LeoSync ruft `withSigningEnabled(false)` nie auf | laut Development SYNC-20261120-521; `PacketPolicyTest`, `SmbSessionPureTest` grün; Gesamtlauf `testDebugUnitTest` 94 Klassen, 1030 Tests, 0 Fehler (laut Development, 0.24.8) |
| `PacketPolicyTest.kt` | `smb` Antwortprüfung `SessionGuard` (0.19.4/0.19.6, DEC-292) | Paketprüfung je Verbindung | Anzahl nicht gezählt |
| `SessionPolicyTest.kt` | `smb/SessionPolicy` (0.17.5, DEC-283) | Gast/anonym wird abgelehnt | Anzahl nicht gezählt |
| `EncryptionAutoTest.kt`, `EncryptionStatusTest.kt` | `smb/EncryptionAuto` (0.17.7), `EncryptionStatus` | automatische Stufe «Erforderlich», Verschlüsselungsstatus | Anzahl nicht gezählt |
| `ProblemsTest.kt`, `MessagePagerTest.kt` | `sync/Problems` (0.20.0, DEC-296), `ui/MessagePager` | Meldungen je Ursache, Gruppierung, Blätterlogik | Anzahl nicht gezählt |
| `PausePolicyTest.kt` | `sync/PausePolicy` (0.19.10, DEC-294) | Eigengrenze 30 min ab Android 15 | Anzahl nicht gezählt |
| `InterruptMarkerTest.kt` | `sync/InterruptMarker` (0.20.3) | früher Unterbruch-Merker | Anzahl nicht gezählt |
| `BatteryTipTest.kt` | `ui/Permissions` `BatteryTip` (0.19.9/0.20.8) | Akku-Tipp, «lief ohne Vordergrund» | Anzahl nicht gezählt |
| `EditorRulesTest.kt`, `UiStateTest.kt` | Editor- und UI-Zustandslogik | reine Regeln | Anzahl nicht gezählt |
| `UploadVerdictTest.kt`, `FolderChangeTest.kt` | `mirror/UploadVerdict`, `mirror/FolderChange` | Upload-Urteil, Änderung der Ordnerauswahl | Anzahl nicht gezählt |
| `MediaProbeTest.kt` | `media/MediaProbe` (0.19.5, DEC-291) | Medienwerte für Konflikte | Anzahl nicht gezählt |
| `ProviderNamesTest.kt`, `TrashSystemEntriesTest.kt` | `mirror` Anbieternamen (0.19.8), `.thumbnails` u. a. (0.19.11) | Namensregeln der Anbieter, Systemeinträge im Papierkorb | Anzahl nicht gezählt |
| `TempCleanupTest.kt`, `ProfileKeysTest.kt` | `mirror/TempCleanup` (0.21.2, DEC-300), `data/ProfileState` | verwaiste Teildateien (seit 0.25.9 `.leotmp` und `.s2ptmp`), Schlüsselmuster der profilbezogenen Merker; seit 0.23.6 `uploadIdentityProfile1NeverTouchesProfile12` | 13 und 3 (laut Development SYNC-20261120-498, grün) |
| `PaletteContrastTest.kt`, `ColorModeTest.kt` | `ui/LeoSyncPalette` (0.22.0, DEC-301), `ui/ColorMode` | Kontrast der Farbpaare, Farbmodus | 6 und 3 (laut Development SYNC-20261120-484, grün) |
| `HomeCountryTest.kt` | `data/HomeCountry` (0.23.0, DEC-302) | drei Zustände, `normalize`, Migration, Export/Import | 10 (laut Development SYNC-20261120-487, grün; `BackupCodecTest` 20, `ProfileWizardTest` 7) |
| `MediaAccessTest.kt`, `UnusedAppTipTest.kt` | `sync/MediaAccess` (0.23.5), `ui/Permissions` (`UnusedAppTip`) | voller, teilweiser und fehlender Medienzugriff (Android 14 «Nur ausgewählte Fotos»), Tipp «Berechtigungen behalten» | 16 und 3 (laut Development SYNC-20261120-509, grün; `ProblemsTest` 25, `DataIntegrityTest` 27, `BatteryTipTest` 7, `StringsParityTest` 5, `MsgTest` 11 ebenfalls grün) |
| `HelperFilesTest.kt`, `BackgroundChainTest.kt`, `SigningFallbackTest.kt` | `mirror/HelperFiles` (0.25.9), ausgelagerte Entscheidungen aus `SyncDecisions` (0.25.11), `SigningPolicy` (0.25.12/0.25.13) | alte und neue Endungen der Hilfsdateien; Start durch WLAN- und Boot-Empfänger; Signier-Rückfall genau einmal, nie mit Merker, keine Fehlanmeldung. Seit 0.25.9 bis 0.25.12 ausserdem ergänzt: `MirrorPlannerTest` (Toleranz «neuere Datei»), `MirrorPlannerInvariantTest`, `TempCleanupTest`, `FileFilterTest`, `VerifyLevelTest` (Altwert «Aus»), `WorkerOutcomeDecisionsTest`. Bewusst nicht abgedeckt: `TriggerWorker`, Start und `onTimeout` von `PauseService`, `onReceive` der Empfänger (SYNC-20261122-555) | `BackgroundChainTest` 6, `SigningFallbackTest` 12 (0.25.13); Gesamtlauf QA 1080 Tests ohne Fehlschlag (App 0.25.12, SYNC-20261122-562) |
| `ConflictClaimTest.kt` | `mirror/ConflictClaim` (0.23.7) | Entscheidung erst vor der Übertragung beanspruchen, bei Misserfolg wieder eintragen | 5 (laut Development SYNC-20261120-499; dazu androidTest `ConflictDaoTest` 4 neue Tests für `restoreConflictIfAbsent`, nicht ausgeführt) |
| `TreeStorageTest.kt` | `mirror/LocalTree` (`TreeStorage`, 0.23.8) | Laufwerkszuordnung (intern, Wechseldatenträger, `raw:`, nicht bestimmbar = kein Budget); die `StatFs`-Messung ist nur auf dem Gerät prüfbar | 6 (laut Development SYNC-20261120-508) |
| `DataIntegrityTest.kt` (Erweiterung 0.23.2/0.23.9) | `SpaceFreer.pickRow`/`photoItems`, `DeletionManager` (`kindFromMediaUri`, `covers`, `sweep`) | «Speicher freigeben» nur gegen das gewählte Profil (`speicherFreigeben_nurZeilenDesGewaehltenProfils`); Löschen nach der Sicherung nach Medientyp und Mustern (8 Tests `c507_*`) | 35 insgesamt (laut Development SYNC-20261120-507; 0.23.2: 1 neuer Test) |
| `MirrorGuardTest.kt` (Erweiterung 0.24.0) | `GuardPolicy` `MASS_CHANGE`, `GuardStore` `allowChange_<id>`, Einmalfreigabe | Schwellen, was als Ersetzung zählt, Doppelbremse | 21 (laut Development SYNC-20261120-505/-512; vorher kleiner) |
| `ExclusiveRunTest.kt` | `sync/ExclusiveRun` (0.24.1) | Exklusivvorgänge nur bei freiem `SyncGate`, Aufschub | 5 (laut Development SYNC-20261120-501; dazu androidTest `ProfileDeleteDaoTest` 2, nicht ausgeführt) |
| `BackupCodecTest.kt` (Erweiterungen 0.24.2 bis 0.24.5) | `backup/BackupCodec` | Format 2, Manipulation über die `payload`-Zeichenkette, Prüfsumme, Parametergrenzen, kein Schreiben von `wifiSsids` (`exportDoesNotWriteWifiNames`), bestätigte Datei | 33 (0.24.2) → 34 (0.24.3) → 41 (0.24.5) (laut Development) |
| `ImportTrustTest.kt` | `backup/ImportTrust` (0.24.5, DEC-305) | PC-Kennungen nur aus bestätigter Datei | 7 (laut Development SYNC-20261120-515) |
| `LoginPauseTest.kt`, `PcLoginPauseTest.kt` | `sync/LoginPause`, `smb/PcLogin` (0.24.6, DEC-306) | Pause je PC und Konto (24 h), Benutzeraktionen sofort, Aufhebung nach Erfolg, zentrale Sperre in `PcLogin.connect` | 25 und 14 (laut Development SYNC-20261120-517) |
| `HomeCountryTest.kt` (Erweiterung 0.23.4) | `data/HomeCountry.importValue` | Heimatland-Code ausserhalb der Länderliste wird beim Import ignoriert (`importValueRejectsCodesOutsideTheCountryList`); «Kein Heimatland» bleibt gültig | laut Development SYNC-20261120-495 (`BackupCodecTest` grün) |
| `StringsParityTest.kt` | `res/values*/strings*.xml` über `TestTexts` | gleiche Schlüssel, Plural-Formen `one`/`other`, gleiche Platzhalter, Formate funktionieren, Apostrophe maskiert | 5 |

**Angaben Development zu 0.29.2/0.29.3 (nicht von QA bestätigt):** `testDebugUnitTest` 1212 Tests, 0 Fehler. Nicht ausgeführt: Instrumentierung, Lint, APK-Build, Gerät/PC/NAS. Keine Verhaltenstests für `SyncEngine`, das Aufräumen in `DeletionManager`, `SpaceFreer` und `FolderFreer` (Android-Kontext); Nachweis durch QA offen (SYNC-20261126-642). **Testschalter targetSdk 37 (0.29.3):** Debug-Build mit `.\gradlew.bat assembleDebug '-Pleosync.targetSdk=37'` (siehe `build.md`); `assembleDebug` mit dem Schalter wurde von Development nicht ausgeführt. Beide Stände tragen dieselbe Version und Paket-ID, daher vor dem Test den installierten Stand prüfen.

**Stand 0.29.6 (2026-11-27, Angaben aus den Aufträgen SYNC-20261127-657 und -653, von Documentation nicht ausgeführt):** QA: `testDebugUnitTest` 114 Klassen, 1257 Tests, 0 Fehler; `assembleDebug` erfolgreich; `lintDebug` 0 Fehler (269 Warnungen); `connectedDebugAndroidTest` auf API 37 mit vorhandenen App-Daten 63 Tests, 0 Fehler, 2 übersprungen (Sprachtests nur bis Android 12); API 29 63/63 auf 0.29.5. `SchedulerWiringTest` stellt seit 0.29.6 «nur manuell» und die Folgelauf-Sperre selbst ein und wieder zurück (zuvor 2 Fehler auf einem Stand mit App-Daten). Im Emulator mit der lokalen Testfreigabe bestanden: Warnung und Halt ohne Schreibrecht samt Gegenproben (gesperrter Unterordner und Einzeldatei), Halt Handy → PC, Konflikt «Beide behalten» auf Lese-Freigabe, Namenskollision beim Fotoabgleich, Karte «PC-Ordner nicht gefunden» nach der Löschbestätigung, Laufwerks- und Zielordnerprüfungen. Nicht ausgeführt (Auswahl, vollständig im QA-Bericht Runde 3 in SYNC-20261127-653, dort noch in Arbeit): Meldung nach gesendeter Anmeldung (-652; braucht eine Antwort mit Windows-Versionsfeld, nur Unit-Tests), «PC neu suchen» mit Nicht-Windows-Gerät, leerer Stamm eines echten NAS, Fotoprofil-Lauf auf Lese-Freigabe, Konflikt «Behalten Handy», 4 parallele Übertragungen, Recht «nur Ordner erstellen», automatische Folgeläufe; mit dem Benutzer: nur lesbare Windows-Freigabe, echter PC-Neustart. Für `SyncEngine.transfer` und `SpaceFreer.verify` als Ganzes gibt es keinen JVM-Test.

**Stand 0.29.7 (2026-11-27, Angaben aus SYNC-20261127-659, -660 und -661, von Documentation nicht ausgeführt):** Development: gezielter Lauf (`PcLogin`, `PcLoginPause`, `PcName`, `SigningFallback`, `Msg`, `StringsParity`, `PcWriteGate`, `ErrorAdvice`) 123 Tests, 0 Fehler, darunter neu `MsgTest.runFailedKeepsTheKeyOfTranslatedErrors` (Laufwerks-Halt darin nicht abgedeckt); kein neuer Gesamtlauf. UX im Emulator (0.29.7-debug, API 35, Assistent Fotoprofil): Warnung ohne Schreibrecht hell/EN und dunkel/DE je Schrift 1,0 und 2,0 bestanden. Nicht geprüft: Profil-Editor, Schrift 1,5, Vertrauensdialog bei schon gesendeter Anmeldung und die Meldung beim Freigeben von Speicher (im Emulator nicht auslösbar), Sprachwechsel im Verlauf im Emulator. Die Verdrahtung des Vermerks in `SmbSession.open`/`listShares` hat keinen eigenen Test.

**Stand 0.29.9 (2026-11-27, Angaben aus SYNC-20261127-678 und -682, von Documentation nicht ausgeführt):** Alle Unit-Tests laut -678: 115 Klassen, 1270 Tests, 0 Fehler (-682 nennt 1269), neu `NasSystemDirsTest` (9 `@Test`, gezählt). Nicht gebaut, nicht im Emulator, nicht am echten NAS. Die Schutzbremsen mit Systemordnern sind in `MirrorEngine` nicht durch einen Ablauftest abgedeckt, nur Rechengrundlage und Regeln; der Nachtrag aus dem Review wurde nicht erneut unabhängig geprüft. QA-Prüfung: SYNC-20261127-683. SMB-Testserver: Selbsttest 21/21 laut SYNC-20261127-681.

**0.29.9 am echten NAS bestätigt** (QA 2026-11-27, SYNC-20261127-692; NAS-Testfreigabe des Inhabers, Freigabe-Stamm mit eingeschaltetem Papierkorb, beidseitiges Ordner-Profil): Mit 0.29.8 nachgestellt (Simulation meldet «No access to this folder»), mit 0.29.9 behoben: Simulation und Lauf ohne Abbruch, 191 Uploads bitgleich, Folgelauf «Nothing to do», `.recycle` unverändert und nicht heruntergeladen. Das ersetzt für diesen Fall die Angabe «nicht am echten NAS» oben. **Nicht geprüft am NAS:** Löschen/Papierkorb und Fotoprofil.

**Stand 0.29.10 und 0.29.11** (2026-11-27, Angaben aus SYNC-20261127-689, -696, -697, -698, -699, von Documentation nicht ausgeführt): Neue Tests `pickerOffersNoSystemFoldersAtAnyDepth` und `hiddenNamesCannotBeCreated`; Debug-Builds, `lintDebug` ohne Fehler, Unit-Tests 1271 (0.29.10) und 1272 (0.29.11) ohne Fehler. Im Emulator am lokalen SMB-Testserver bestanden: Meldungstext zum gesperrten Ordner, PC-Ordnerauswahl ohne Systemordner in Unterordnern, Eintrag «⬆ ..» in der Fehleransicht, «Diesen Ordner verwenden» erst nach dem Laden (0.29.10); «Neuer Ordner» weist Systemordner- und App-Namen ohne Unterschied der Gross-/Kleinschreibung ab, Meldung DE und EN (0.29.11). **Nicht an echtem PC oder NAS geprüft.** **Offen:** Am lokalen Testserver lädt die Liste der Freigaben weiterhin nicht (QA SYNC-20261127-700; die Abweisung von `srvsvc` ist behoben, die Gegenprobe mit `QARO` bestanden; Befund an Leo:WZ, LEO-20261127-024; **seit dem 2026-11-28 behoben**, SYNC-20261128-709). Development hat dazu beobachtet, dass bei nicht erkannten Fehlern der Rohtext als Hauptmeldung erscheint (aus dem Code, an echtem PC nicht nachgestellt, nichts geändert).

### 4.3 Instrumentation

`app/src/androidTest/java/com/sync2pc/app/MigrationTest.kt` (`@RunWith(AndroidJUnit4)`, `MigrationTestHelper`, braucht Gerät/Emulator):

- `fromVersion1ToLatest`: Profil der DB-Version 1 durchläuft alle Migrationen (`MIGRATION_1_2` … `MIGRATION_11_12`) und `runMigrationsAndValidate(..., 12, true, …)` (seit 0.19.5; zuvor 10 seit 0.15.0, 9 seit 0.14.3, 8 seit 0.13.0); prüft Schema und eine übernommene Spalte (Prüfung an → „Wenig“).
- `verifyLevelFromVersion5`: `MIGRATION_5_6` mit Datenzeilen (KEEP/Prüfung aus → „Aus“; TRASH/Prüfung aus → „Wenig“; Prüfung an → „Wenig“).
- `runCodesFromVersion6` (seit 0.12.0): `MIGRATION_6_7`; bestehender Lauf und bestehende Log-Zeile behalten ihren Text, die neuen Spalten `messageCode`, `triggerCode`, `code` sind `NULL`; eine Kennung lässt sich danach schreiben. Ausgeführt durch QA 2026-11-09 (Emulator API 29): bestanden.
- `pcCheckFromVersion7` (seit 0.13.0, DEC-204): `MIGRATION_7_8`; ein bestehendes Profil behält Name, Pfad, verschlüsseltes Passwort und die (heute als Altfeld geltende, seit 0.19.0 ignorierte) WLAN-Liste, die neuen Spalten stehen auf `pcCheck = 'WIFI'`, `pcGuid = ''`, `pcGuidHost = ''`. **Nicht ausgeführt.**
- `folderLayoutFromVersion8` (seit 0.14.3, DEC-209): `MIGRATION_8_9`; bestehende Profile erhalten `folderLayout = 'MONTH_SUFFIX'`. **Nicht ausgeführt** (QA -088); die Migration wurde stattdessen am Emulator mit echten Daten (0.13.14 → 0.14.3) erfolgreich geprüft. Die Zahl „3“ in der Zählung älterer Läufe gilt nur für den ausgeführten Stand 0.12.1.
- `deferredFromVersion10` (seit 0.16.0, DEC-238): `MIGRATION_10_11`; `sync_runs.deferred` steht auf `0`. **Nicht ausgeführt.**
- `conflictResolutionFromVersion11` (seit 0.19.5, DEC-291): `MIGRATION_11_12`; die neuen nullbaren Spalten der Konflikte (`remoteWidth`, `remoteHeight`, `remoteDurationMs`). **Nicht ausgeführt.**
- `dataTablesSurviveTheWholeChain` (seit 0.17.3): Kette 1 bis 11 mit Daten (androidTest); mit 0.19.5 um die Migration 11 → 12 (`MIGRATION_11_12`, Schema `12.json`) ergänzt, laut Development kompiliert und nicht ausgeführt.
- `ConflictDaoTest` (6, In-Memory-Room, DAO der Konflikte), `PcGuidDaoTest` (6), `SchedulerWiringTest` (5, Verdrahtung der Planung mit `work-testing`), `ContentTriggerArmTest` (5), `SyncWorkerGateTest` (3), `CredentialCryptoInstrumentedTest` (8, Keystore) und `EncryptionStatusForgetTest` (1) (androidTest; Zahlen Quelltext-Zählung Architecture 0.21.1; Ausführungsstand nur aus QA-Berichten, laut Auftrag -356 nicht auf dem Gerät belegt).
- `smbEncryptionFromVersion9` (seit 0.15.0, DEC-222): `MIGRATION_9_10`; liest nach der Migration Name, `smbPath`, `smbPasswordEnc`, `wifiSsids`, `folderLayout` und `smbEncryption` eines bestehenden Profils (Schema gegen `10.json`). **Nicht ausgeführt.**

`app/src/androidTest/java/com/sync2pc/app/MsgInstrumentedTest.kt` (seit 0.12.2, 6 Tests laut Development -043/-039): Namen-Round-Trip mit echtem `AndroidResolver`, Plural/verschachtelt, Rückfall, DE/EN, `triggerData/triggerOf`; Sprachwechsel nur bis Android 12. **Ausgeführt:** 6/6 grün (QA 2026-11-09, Emulator API 29, Stand 0.13.2, SYNC-20261109-053); seither nicht wiederholt. Zusätzlicher Gerätetest beim Inhaber (nicht ausgeführt): Hinweise für LeoSync aus → Eingriff → Ansicht öffnen (Ergebnis bleibt stehen).

Einzelne Migrationen 1→2, 2→3, 3→4, 4→5 werden **nur als Teil der Kette** gegen das Schema validiert, nicht mit eigenen Datenprüfungen (nachweisbar nur die oben genannten Datenprüfungen).

---

## 5. Datenbank- und Migrationstests

| Aspekt | Stand |
|---|---|
| Migrationskette 1→12 | **[vorhanden]** `MigrationTest.fromVersion1ToLatest` (Gerät/Emulator, validiert gegen Version 12) und `dataTablesSurviveTheWholeChain` (Kette mit Daten); bis Version 8 am 2026-11-09 auf Emulator bestanden (QA -053, Stand 0.13.2); die Erweiterung auf 9 und 10 ist als Test **nicht ausgeführt** (Migration 8→9 am Emulator mit echten Daten geprüft, QA -088) |
| Datenerhalt bei 7→8 (`pcCheck`, `pcGuid`, `pcGuidHost`) | **[vorhanden]** `MigrationTest.pcCheckFromVersion7` (QA 2026-11-09, Emulator API 29: bestanden, Schema gegen `8.json` validiert) |
| Datenerhalt bei 9→10 (`smbEncryption`, 0.15.0) | **[vorhanden]** `MigrationTest.smbEncryptionFromVersion9` (**nicht ausgeführt**) |
| Datenerhalt bei 10→11 (`sync_runs.deferred`, 0.16.0) | **[vorhanden]** `MigrationTest` 10 → 11 (nur als androidTest, **nicht ausgeführt**; laut Development SYNC-20261111-173; Schema `11.json` vorhanden) |
| Datenerhalt bei 5→6 (`verifyLevel`) | **[vorhanden]** `MigrationTest.verifyLevelFromVersion5` |
| Datenerhalt bei 6→7 (Kennungsspalten) | **[vorhanden]** `MigrationTest.runCodesFromVersion6` (QA 2026-11-09 bestanden) |
| Datenerhalt bei 1→2, 2→3, 3→4, 4→5 mit eigenen Daten | **[fehlt]** (nur Schema-Validierung innerhalb der Kette) |
| Spalten `mirrorState`, `syncedFile`, `folderMapping`, `pendingRestore` usw. nach Migration | **[fehlt]** (nicht geprüft; nur eine Spalte des Profils) |
| DAO-Tests (`SyncDao`) | **[teilweise]** `ConflictDaoTest` (6), `PcGuidDaoTest` (6) als androidTest mit In-Memory-Room; übrige Abfragen ohne eigene Tests |
| Repository-/Entity-Tests, Transaktionen, Fremdschlüssel, Eindeutigkeit | **[fehlt]** |
| Persistierung von Sync-Ständen (`MirrorState`, `SyncedFile`) | **[fehlt]** als Datenbanktest; `MirrorState` wird nur als Datenobjekt in `MirrorGuardTest`/`BackupCodecTest` verwendet |
| Duplikaterkennung über Datenbank | **[fehlt]** |
| Backup/Restore der Profil-Daten (JSON, kein Room) | **[vorhanden]** `BackupCodecTest`, `VerifyLevelTest` |
| Schema-Datei zur aktuellen DB-Version vorhanden | `1.json`–`12.json` vorhanden (DB-Version 12); der Test prüft die Schemas nur, wenn `connectedDebugAndroidTest` läuft |

Wichtig: Das Gradle-Setup führt `MigrationTest` **nicht** beim Standard-Build (`build.bat`) aus. Ohne manuellen Lauf mit Gerät/Emulator ist eine Datenbankänderung beim Build ungeprüft. `build.md` verlangt zusätzlich einen Update-Test über die bestehende Installation.

---

## 6. Synchronisationsengine (Details: `docs/SYNC-ENGINE.md`)

`SyncEngine` (Bildordner), `MirrorEngine` (Ordner; die Entscheidungstabelle ist als `MirrorPlanner` ausgelagert und getestet), `SyncWorker` (teilweise: `SyncGateTest`, `WorkerOutcomeDecisionsTest`, `SyncDecisionsTest`, androidTest `SyncWorkerGateTest`), `SyncRunner`, `DeletionManager`, `RestoreManager`, `TrashCleaner`, `FolderFreer` haben **keine direkten Tests des Laufs** (`FolderFreerTest` prüft nur die Hilfsfunktionen `isProtectedDir`/`emptyDirCandidates`; `verifyAndDelete` ist ungetestet). Getestet sind nur ausgelagerte reine Hilfsklassen, seit 0.15.0 zusätzlich `SyncGate` (Sperre und Nachlauf-Entscheidung), `ContentCompare`/`PresenceCheck` und `smbConfigFor`, seit 0.15.5 `TransferResume` (Entscheidung vor/bei Wiederholung einer Übertragung).

| Szenario | Vorhandener Test | Testdatei | Bewertung |
|---|---|---|---|
| Neue Dateien erkennen (`plan()`) | `MirrorPlannerTest` | `MirrorPlannerTest.kt` | **auf Planerebene getestet**; die Ausführung (`runInner`, `executeTransfer`) bleibt ungetestet |
| Geänderte Dateien erkennen | `MirrorPlannerTest` | `MirrorPlannerTest.kt` | auf Planerebene getestet |
| Gelöschte Dateien erkennen | `MirrorPlannerTest`, `MirrorPlannerInvariantTest` | `MirrorPlannerTest.kt`, `MirrorPlannerInvariantTest.kt` | auf Planerebene getestet |
| 3-Wege-Abgleich / Entscheidungsbaum | `MirrorPlannerTest` (Entscheidungstabelle), `MirrorPlannerInvariantTest` (Fortschreibung von S) | s. links | auf Planerebene getestet |
| Gleichzeitige Änderungen / Konflikterkennung | `MirrorPlannerTest`, `MirrorPlannerInvariantTest` | s. links | auf Planerebene getestet |
| Umbenennen-Paare (0.18.0) | `RenameMatcherTest` | `RenameMatcherTest.kt` | getestet (Paarbildung) |
| Übertragungsintegrität (0.17.4) | `TransferIntegrityTest` | `TransferIntegrityTest.kt` | getestet (Entscheidungen) |
| Windows-unzulässige Namen und Kollisionen | `NameRulesTest` | `NameRulesTest.kt` | getestet |
| Laufwerkswechsel (0.19.1) | `VolumeCheckTest` | `VolumeCheckTest.kt` | getestet |
| Fehlerinjektion gegen die Fake-Freigabe | `FakeShareInjectionTest` | `FakeShareInjectionTest.kt` | getestet |
| Konfliktbehandlung (`ConflictMode`, `MirrorConflict`) | `MirrorPlannerTest` (Planerebene), `ConflictNameTest`, `ConflictDaoTest` (androidTest) | s. links | Entscheidung und DAO getestet; Ausführung ungetestet |
| Massenlösch-Schutzbremse (Entscheidungsfunktion) | `massDeleteAbove20Percent` u. a. | `MirrorGuardTest.kt` | getestet (reine Funktion `GuardPolicy`; Einbindung in den Lauf nicht getestet) |
| Soll/Ist-Abgleich nach verschwundenem PC-Ordner | `vanishedSubfolder`, `matchesWhenEverythingIsThere`, `missingFileOrDirIsMismatch` | `MirrorGuardTest.kt` | getestet (Funktion, nicht der Lauf) |
| Gründliche Inhaltsprüfung (Hash/Stichprobe) | `thorough*`, `fullCoversEveryByteWithoutGaps` | `MirrorGuardTest.kt`, `VerifyLevelTest.kt` | getestet |
| Reihenfolge der Übertragung | `smallFilesFirst` | `TransferPlanTest.kt` | getestet |
| Abgebrochene Übertragung fortsetzen / neu starten | `resumeWhenPcFileUnchanged`, `restartWhenPcFileChangedOrUnclear` | `TransferPlanTest.kt` | Entscheidungslogik getestet; die tatsächliche Dateiübertragung (`writeFileResumable`, `SmbSession.upload/download`) **fehlt** |
| Wiederholung nach Verbindungsabbruch: kein stilles Überspringen nach eigenem Papierkorb-Verschieben (-166, 0.15.5) | `retryAfterOwnTrashContinuesInsteadOfSkipping`, `retryNeverTrashesAgain`, `retryWithNewFileAtTargetIsNeverOverwritten`, `skipNeverHappensForAbsentTargetAfterOwnTrash` | `TransferResumeTest.kt` | Entscheidungsfunktion getestet; Verdrahtung in `MirrorEngine.executeTransfer`/`transferWorker` (`trashedByRun`, Wiederholung mit neuer Verbindung) und das Fortsetzen an der `.s2ptmp` **fehlen** (QA-Prüfung SYNC-20261111-169 offen) |
| Wiederholungsversuche, Fehlerbehandlung (`Errors.kt`) | `ErrorsTest` | `ErrorsTest.kt` | Klassifikation getestet; Wiederholung im Lauf ungetestet |
| Wiederanlauf nach App-Abbruch / Neustart | – | – | **fehlt** (nur manuell, siehe Abschnitt 8) |
| Sichere Dateiersetzung (`replaceWith`, Temp-Datei `.leotmp`) | `HelperFilesTest` (nur Namens- und Wiederanlaufregeln) | – | Ablauf **fehlt** |
| Löschmodi / Papierkorb-Zuordnung | `entryFromTrashPath`, `versionNamesWithTime` u. a. | `TrashIndexTest.kt` | Namens- und Indexlogik getestet; Verschieben/Löschen selbst **fehlt** |
| Aufbewahrungsfrist Papierkorb | `olderFoldersExpire`, `cutoffIsDaysBack` | `TrashPolicyTest.kt` | getestet |
| Papierkorb leeren (Regeln, Vormerkung) | `rules`, `reservedEntriesAreKept` | `TrashPurgeTest.kt` | Regeln getestet; Ausführung **fehlt** |
| Wiederherstellen (Auswahl der Version) | `onlyOneVersionPerFileSelected`, `latestVersionPerFile` | `TrashIndexTest.kt` | Auswahl getestet; `RestoreManager`/`PendingRestore` **fehlt** |
| Speicher freigeben (Auswahlregeln) | `FreeRulesTest` (5) | `FreeRulesTest.kt` | Regeln getestet; `SpaceFreer`/`FolderFreer`-Ablauf **fehlt** |
| Bildordner: Datumsermittlung aus Dateiname | `commonPatterns`, `epochMillis` | `FilenameDateParserTest.kt` | getestet |
| Bildordner: Zielordnernamen, Konfliktnamen | `FolderNamesTest` | `FolderNamesTest.kt` | getestet |
| Bildordner: EXIF, Länderzuordnung (`MediaAnalyzer`, `CountryLookup`), Live-Photo-Paare | Live-Photo-Logik via `livePhotoPairs...` | `BackupCodecTest.kt` | Live-Photo-Test enthält lokale Hilfsklasse `F`; ob er produktiven Code aufruft, ist im Test nur über `SpaceFreer` erkennbar; EXIF/Land **fehlt** |
| Synchronisationsprofile (Überschneidung, Wizard, Zugangsdaten-Gruppen) | `ProfileOverlapTest`, `ProfileWizardTest`, `CredentialGroupsTest` | siehe 4.2 | getestet |
| Ein Lauf für alle Profile, Mutex, Pausen, WLAN-/PC-Bedingungen (`SyncWorker`) | – | – | **fehlt** |
| Simulation (`dryRun`) | – | – | **fehlt** |

---

## 7. SMB-, Netzwerk- und Android-Tests

### SMB / Netzwerk (`smb/SmbSession.kt`, `sync/WifiHelper.kt`)

Nachweislich **keine** Tests für Verbindungsaufbau, Authentifizierung, Freigabenliste (`listShares`), Verzeichnisoperationen, Upload/Download, `isReachable` (TCP 445), Timeouts, Wiederverbindung oder Netzwerkfehler. Es gibt keine echten SMB-Tests, aber Fakes und reine Tests: `FakeShare` (`RemoteStore`), `SmbConfigTest`, `SmbSessionPureTest`, `PacketPolicyTest` (Antwortprüfung), `SessionPolicyTest` (Gast/anonym) und `PcLoginTest` (Fake-Verbindung). Aus der SMB-Schicht getestet sind ausserdem: der Pfad-Parser `SmbTarget` (in `FilenameDateParserTest.smbPaths`) und der Teilhash-Berechnungsteil (`PartialHash`, in `FolderNamesTest`/`MirrorGuardTest`/`VerifyLevelTest`) mit lokalen Byte-Arrays.

### PC-Erkennung (DEC-204, DEC-205; **historisch, Stand 2026-11-09, Code 0.13.0**; zu den Tests siehe jeweils «ausgeführt/nicht ausgeführt»)

> **Seit 0.19.0 (DEC-287):** Es gilt nur noch die PC-Kennung; die Modi `WIFI`/`BOTH`, `learnNetOk` und `WRONG_NET` sind entfernt, die untenstehenden Angaben dazu sind historisch. Bekannte Netze (`KnownNets`) haben keinen eigenen Testnamen; nachweisbar sind nur `reachabilityWaits`/`fullAttemptsDue` über `NetworkRulesTest` (Architecture 0.21.1, nicht im Detail geprüft).

- **Unit (vorhanden, ausgeführt: QA -053 2026-11-09 grün, Gesamtlauf 2026-11-10 287/287 grün):** `PcIdentityTest`, `NetworkRulesTest` (je Modus), `BackupCodecTest` (3 neue Tests), Instrumentation `MigrationTest` 7→8 (Abschnitte 4.2, 4.3, 5). Ebenfalls grün: `StringsParityTest` (neue Texte `profile_pc_*`, `home_profile_pc_*`, `skip_pc_not_recognised`, `smb_err_pc_*`).
- **Neu/erweitert in 0.13.1 (vorhanden, ausgeführt: QA -053 grün; Development SYNC-20261109-055):** `PcLoginTest` (Fake-Verbindung: kein `authenticate` bei UNKNOWN/CHANGED/NO_ID/WRONG_NET, Reihenfolge connect → Kennung → Entscheidung → authenticate, Lernen/Neuvertrauen nur nach Commit, strengerer Modus, Grundsatz V7, Host-Zwischenspeicher, Host-Prüfung); `PcIdentityTest` erweitert (Modus × Zugriffsart × `learnNetOk`, V7, `PcEditorRules`, `WRONG_NET`-Meldung); `NetworkRulesTest` (`learnNetOk`); `DiagnosticsTest` (PC-Kennung/Host pseudonymisiert; die Zeilen in `Diagnostics.build` selbst nicht JVM-testbar); androidTest `PcGuidDaoTest` (SQL `learnPcGuid`/`trustNewPcGuid`/`clearPcGuid` inkl. Moduswächter, In-Memory-Room). `PcGuidDaoTest` 6/6 auf Emulator grün (QA -053, Stand 0.13.2).
- **Neu in 0.13.14 (Development SYNC-20261109-079):** `PcIdentityTest.hostChangeAsksOnlyForExistingGuidProfilesWithNewUnconfirmedHost` (`PcEditorRules.needsHostConfirm`, DEC-208). Gezielter Lauf `testDebugUnitTest` (`PcIdentityTest`, `MsgTest`) am 2026-11-09 grün (JDK 17) laut Development; nicht von Documentation ausgeführt. Nicht abgedeckt: UI-Verdrahtung (`confirmHost`).
- **Lücken:** keine Tests für `SyncWorker.precheckPc` und die Oberfläche (`ProfileScreen`, `HomeParts`; nur die ausgelagerte reine Regel `PcEditorRules` ist per JVM-Test abgedeckt).
- **Gerätetest (SYNC-20261109-053, G1–G15 und U1/U2 belegt, Emulator mit eigenem Testserver durch QA bzw. am echten Gerät/PC durch den Inhaber):** u. a. ein fremder PC unter gleicher IP erhält keinen SESSION_SETUP; Verhalten bei Kennungswechsel. **Offen:** G7 Akku bei `GUID` in fremden WLANs (Inhaber); Stabilität der Kennung bei Samba/NAS (ungeprüft).
- **Gerätetest (DEC-205, durch QA am Emulator belegt, SYNC-20261109-053 G11/G12, Stand 0.13.11):** Speichern und «Verbindung testen» in fremdem WLAN bei `BOTH` ohne Kennung → kein SESSION_SETUP; manueller Sync ohne Kennung → keine Anmeldung (Hinweis «Profil öffnen → Verbindung testen»). Zur Kompilierung unsicher laut Development (inzwischen gebaut, APK 0.13.1 vorhanden): `ConnectionContext.getServerGuid()`, Compose `collectAsState` in `createdId?.let`.

### Android-spezifisch

| Bereich | Stand |
|---|---|
| Activity/Lifecycle (`MainActivity`) | **[fehlt]** |
| ViewModels | im Projekt nicht als eigene Klassen erfasst; **keine** ViewModel-Tests |
| Compose-UI / Navigation | **[fehlt]** (keine `compose-ui-test`-Abhängigkeit) |
| Berechtigungen (`Permissions.kt`, `PermissionRows.kt`) | **[fehlt]**, nur manuell |
| Speicherzugriff (SAF, `LocalTree`, MediaStore) | **[fehlt]**; nur Label-Funktion getestet. `PendingTrashedErrorTest` (4 Tests, **[vorhanden]**) prüft nur die Fehlererkennung (`isPendingOrTrashed`, `LocalItemNotReadyException`, keine Verwechslung mit Netzwerkfehlern); reale Verifikation des MediaStore-Verhaltens (`IS_TRASHED`-Filter, Überspringen) auf dem Gerät fehlt |
| WorkManager (`SyncWorker`, `TriggerWorker`, `SyncScheduler`) | **[teilweise]** `androidx.work:work-testing` 2.10.0 als androidTest: `SyncWorkerGateTest` (3), `ContentTriggerArmTest` (5), `SchedulerWiringTest` (5); dazu die reine Klasse `SyncGate` per `SyncGateTest`. Nicht ausgeführt (QA) |
| Benachrichtigungen (`Notifications.kt`) | **[fehlt]** |
| Receivers (`Receivers.kt`), `PauseService` | **[fehlt]** |
| Verschlüsselung (`CredentialCrypto`, Android Keystore) | `CredentialCryptoInstrumentedTest` (8, androidTest) **[vorhanden]**; Passwort-Round-Trip in `BackupCodecTest` betrifft den Sicherungs-Codec, nicht den Keystore |
| Room-Migration | `MigrationTest` (9 Tests, Abschnitt 5); Instrumentation insgesamt 9 Klassen (Abschnitt 4.3) |

Instrumentation (Gerät/Emulator nötig): `MigrationTest`, `MsgInstrumentedTest`, `PcGuidDaoTest`. Alle anderen automatisierten Tests laufen auf der JVM.

---

## 8. Manuelle Tests und reale Geräte

Die Quelle ist `build.md`; sie wird hier nicht kopiert. Ergänzend die Einordnung.

**Zwingend (laut `build.md` Release-Checkliste, nur manuell möglich):**

1. Update über bestehende Version installieren; Profile, Verlauf, Sync-Stand vorhanden (Migration auf echtem Datenbestand).
2. Bildordner-Profil: Simulieren und Synchronisieren, richtige Monats-/Länderordner, keine Duplikate.
3. Ordner-Profil beidseitig: Änderung auf Handy und PC wird abgeglichen („Test Ordner-Sync“).
4. WLAN während des Syncs trennen → „Pausiert“; wieder verbinden → Fortsetzen (inkl. „fortgesetzt ab … MB“).
5. Schutzbremse (PC-Ordner umbenannt, > 20 % gelöscht, ganzer Unterordner) – „Test Schutzbremse“.
6. Papierkorb/Wiederherstellen/Aufräumen, auch bei ausgeschaltetem PC (Vormerkung) – „Test Versionsschutz …“, „Test Papierkorb aufräumen“.
7. Speicher freigeben (Fotos und Ordner) – „Test Speicher freigeben …“.
8. Sicherung Export/Import mit und ohne Passwort.
9. Sprache DE/EN auf allen Seiten.
10. Selbst-Update nach Release auf einem Gerät mit Vorversion. *(Entfällt mit DEC-286; an seine Stelle tritt die Release-Prüfung des signierten Play-Builds durch QA, SYNC-20261114-347: R8-Minify, Freigabenliste/dcerpc, Verschlüsselung/BouncyCastle, Msg-Lokalisierung mit anderer `applicationId`, Berechtigungsfluss, Export/Import-Umzug.)* **Seit 0.24.8 (smbj 0.14.0, BouncyCastle 1.87, DEC-307) braucht der Release-Build mit R8 diese Release-Prüfung ausdrücklich (Inhaber; ProGuard-Regeln unverändert, neue Warnungen zu fehlenden Klassen prüfen). SMB-Verhalten am Server (Verbindung testen, Freigabenliste, Fotolauf und Ordner-Sync in den Stufen «Aus», «Wenn möglich», «Erforderlich», Signier-Merker, Gastsitzung, PC-Kennung) prüft QA mit Debug-Build (SYNC-20261120-523); `PacketPolicyTest.handlerChainFieldsAreReachableByReflection` sichert die Reflection auf die Handlerkette.**

**Ergänzend (empfohlen, in `build.md` nicht oder nur teilweise geregelt) [Empfehlung]:**

- Unterschiedliche NAS-/SMB-Implementierungen und Windows-Versionen (Samba, Synology, Windows-Freigabe).
- App-Abbruch (Prozess beenden) mitten in Upload, Download und Papierkorb-Aktion.
- Neustart des Geräts; Akkuoptimierung/Hintergrundbeschränkung der Hersteller (siehe `VendorHints`).
- Berechtigungen entziehen während Betrieb (Foto-, Speicher-, Benachrichtigungs-, Akku-Berechtigung). **Neu seit 0.23.5 (manueller Prüfpunkt):** Medienberechtigung entziehen bzw. auf «Nur ausgewählte Fotos» (Android 14) stellen und den Auslöser abwarten: Fotosicherung meldet Fehler statt «nichts zu tun», Meldung «Zugriff erlauben» und einmalige Benachrichtigung erscheinen; ebenso den automatischen Berechtigungsentzug (Android 11+, Tipp «Berechtigungen behalten»). Auch nur auf dem Gerät prüfbar: `StatFs`-Messung auf SD-Karte (0.23.8) und echter Anmeldeversuch am PC mit falschem Passwort (Pause 24 h, 0.24.6).
- Sehr viele Dateien, sehr grosse Dateien, zu wenig Speicherplatz auf Handy oder PC.
- Mehrere Android-Versionen (minSdk 29 bis targetSdk 36), v. a. Speicherzugriff und Hintergrundlimits.
- Lokaler Ordner mit Sonderzeichen/langen Pfaden; Zeitzonen- und Uhrenabweichung zwischen Handy und PC.

---

### Emulator-Prüfungen zu 0.25.9 bis 0.25.14 (QA 2026-11-22, lokaler Testserver mit SMB 2.0.2)

- **Bestanden:** Abbruch beim Hochladen mit Fortsetzen über `.leotmp` (Prüfsumme identisch, SYNC-20261122-562); Abbruch beim Herunterladen und bei einer Papierkorb-Aktion ohne Verlust; Konfliktmodus «neuere Datei» (1 Minute Abstand ergibt Konflikt, 60 Minuten entscheiden, SYNC-20261122-565); Signierung: Windows-Freigabe mit Signierpflicht (App 0.25.12, SYNC-20261122-560), Rückfall gegen einen nicht signierenden Server und sofortige Ablehnung mit Merker erst mit 0.25.13 (SYNC-20261122-567; in 0.25.12 fehlerhaft). Verlaufstexte siehe SYNC-20261122-569; der dort bemängelte Signier-Hinweis wurde mit 0.25.15 geändert.
- **Nicht geprüft bzw. in den gelesenen Berichten nicht belegt:** Samba, NAS, Windows ohne Signierpflicht, Durchsatz mit und ohne Signierung; Update-Fall mit liegengebliebenen `.s2ptmp`/`.s2pold`; `.leo`-Export an weiteren Speicherorten als «Download» und Import einer alten `.json` mit 0.25.9; Oberfläche zur Prüfstufe (0.25.10). Offene manuelle Punkte des Inhabers: SYNC-20261122-563.

### Emulator-Prüfungen zu 0.29.11 (QA 2026-11-27, SYNC-20261127-701; `LeoSync_API35`, schreibgeschützt gestartet, lokaler Testserver mit SMB 2.0.2)

Diese Prüfungen ersetzen keine Tests am echten Gerät, PC oder NAS. Die offenen Punkte des Inhabers stehen in SYNC-20261122-563 (Abschnitt «QA-Stand 0.29.11»).

**Bestanden:**
- **Falsches Passwort / Anmeldepause:** Meldung zu falschem Benutzer oder Passwort; manuelle Läufe melden sich jedes Mal an (laut Code gewollt); in der Pause kein automatischer Anmeldeversuch am Server; nach Ablauf (Uhr +25 h) genau einer, 1,5 h später kein weiterer (Aufträge per Uhrverstellung und `cmd jobscheduler` ausgelöst).
- **Geräteneustart:** Aufträge neu eingeplant; ein erzwungener Hintergrundlauf übertrug eine neue Datei ohne geöffnete App.
- **Virtuelle SD-Karte:** Bei zu wenig Platz auf der SD-Karte (intern frei) wird der Download mit «Not enough storage» übersprungen und nach dem Freigeben nachgeholt.
- **Fotoprofil** (Checkliste Punkt 2): Monatsordner nach EXIF, Prüfsummen gleich, keine Duplikate. **Länderordner nicht geprüft** (keine GPS-Daten bzw. Standortberechtigung).
- **Ordner-Profil beidseitig** (Punkt 3): 26 Dateien (Umlaute, Sonderzeichen, leere und 40-MB-Datei), Änderungen auf beiden Seiten und ein Konflikt wie erwartet; der Konflikt wurde nicht aufgelöst.
- **Netzabbruch** (Punkt 4): harte Trennung und Abschalten von WLAN und mobilen Daten, der Lauf wurde fortgesetzt. Die Anzeige «0 / 0 transferred» dabei ist als SYNC-20261127-703 gemeldet.
- **Schutzbremse** (Punkt 5): 10 von 26 gelöscht und ganzer Unterordner mit 7 Dateien halten an, beide Antworten wirken; ein Unterordner mit 1 Datei hält nicht an (Regel: mehr als 5). **Umbenannter PC-Ordner nicht geprüft.**
- **Speicher freigeben, Fotoprofil** (Punkt 7): Ablehnen löscht nichts, ein auf dem PC geändertes Foto bleibt. **Ordner-Profil nicht geprüft.**
- **Export/Import** (Punkt 8): mit Passwort bestanden (Folgelauf ohne Übertragung); ohne Passwort nur die Vorschau, nicht importiert.
- **App hart beendet** beim Hoch- und Herunterladen (keine halbe Zieldatei, nach Neustart vollständig), **Speicher voll** auf PC und Handy, **2000 Dateien**, **Wechsel der Zeitzone**.

**Teilweise:**
- **Verschlüsselungsstufen und Signierung:** «Aus» und «Wenn möglich» laufen unverschlüsselt (SMB 2.0.2), «Erforderlich» wird ohne Anmeldung abgelehnt; mit gemerkter Signierung wird der nicht signierende Server abgelehnt, ohne Merker Verbindung mit Warnung. **Nicht ausführbar:** wirksame Verschlüsselung am Testserver; die Freigabenliste lud in diesem Lauf nicht (LEO-20261127-024, seit dem 2026-11-28 behoben, SYNC-20261128-709). Das NAS wurde nicht erneut geprüft.
- **Papierkorb** (Punkt 6): Wiederherstellen bei ausgeschaltetem PC wird vorgemerkt und nachgeholt; **endgültiges Löschen und Aufräumen nicht erneut geprüft**. Ein App-Abbruch während einer Papierkorb-Aktion wurde nicht erneut geprüft (belegt mit 0.25.9).
- **Sprache** (Punkt 9): nur Stichprobe in DE, nicht alle Seiten.
- **Berechtigungsentzug:** Fotozugriff entzogen, nur der Lauf direkt danach. **Nicht geprüft:** «Nur ausgewählte Fotos», Benachrichtigung, automatischer Auslöser.

**Nicht ausführbar bzw. nicht geprüft:** Update über eine ältere Debug-Version (Punkt 1; keine passende APK vorhanden, 0.29.8 → 0.29.9 ist mit SYNC-20261127-683 belegt), lange Pfade, Uhrenabweichung zwischen PC und Handy mit Konflikt, sehr grosse Dateien (über 60 MB), Funktionsprüfungen auf anderen Android-Versionen als API 35.

### Offene manuelle Tests aus 0.25.16 bis 0.27.0 (QA SYNC-20261125-582, -585, SYNC-20261126-591; **offen, nicht bestanden**)

**Einrichtung unter Windows 11 und am NAS (-582, Inhaber)** **[manuell]**:
1. Einstellungen > Konten > Andere Benutzer: lokales Konto mit Passwort anlegen; Menünamen notieren.
2. Ordner anlegen > Eigenschaften > Freigabe > Erweiterte Freigabe > Berechtigungen «Ändern» und «Lesen»; Register Sicherheit «Ändern».
3. Netzwerkprofil «Privat», Datei- und Druckerfreigabe einschalten; IPv4-Adresse ablesen; Adresse im Router reservieren.
4. LeoSync: Ziel `\\<Adresse>\<Freigabe>`, neues Konto, Verbindung testen, Lauf Handy → PC.
5. Fehlerfälle: falsches Passwort, Microsoft-Konto, Netzwerkprofil «Öffentlich», Gastnetz, fehlende Berechtigung; Meldungen notieren.
6. NAS: Freigabe, Profil, Verbindungstest, Lauf; notieren: Verschlüsselung, Signierung, PC-Kennung nach NAS-Neustart gleich, Papierkorbname.

Die Menüwege und Berechtigungen (Schritte 1 bis 3) sind **nicht** von QA bestätigt (keine Änderungen am Testrechner erlaubt). Geprüft: lokale SMB-Testfreigabe (nur SMB 2.0.2) auf API 35 und 37. Linux/Samba nicht eingerichtet, macOS nicht verfügbar. An der Testfreigabe belegte Meldungen (EN): falsches Passwort «User name or password is wrong. …», PC nicht erreichbar «The PC is not reachable. Is it switched on and on the same Wi-Fi?», Ordner gesperrt «No access to this folder. …», nicht vorhandene Freigabe «The folder was not found on the PC. Was it renamed or moved?» (Verhalten an echtem Windows ungeprüft).

**PC-Suche und Adresswechsel (-585, -591, Inhaber)** **[manuell]**:
1. PC-Suche im echten WLAN: Windows-PC wird gefunden, Antippen übernimmt die Adresse.
2. PC-Suche mit NAS und mit einem Gerät ohne Namensauflösung; ein fremder Rechner mit offenem Port 445 erscheint nur in der Liste, ohne Anmeldedaten. Seit 0.30.0 zusätzlich: Ein Windows-PC ab Windows 10 trägt «Windows» und steht oben; ein NAS bzw. Samba trägt keine Kennzeichnung; beobachten, ob das NAS die Suche als Fehlanmeldung protokolliert (am geprüften Windows-PC kein Eintrag, siehe Stand 0.30.0) und ob das Ergebnisfenster am echten Handy vollständig erscheint.
3. Mit verweigerter Heimnetz-Berechtigung: verständliche Meldung (wirkt erst ab targetSdk 37, mit targetSdk 36 nicht prüfbar).
4. Adresswechsel an einem echten PC («PC neu suchen»): Merker für Signierung/Verschlüsselung und der Papierkorb bleiben.

QA-Nachtrag 2026-11-26 (SYNC-20261125-585; App 0.27.0, AVD `Medium_Phone_API_37.0`, nur Testprofil, lokale Testfreigabe):
- **«Löschen nach der Sicherung» (In den Papierkorb) mit beiden Zusatzschaltern, ohne Länderordner: bestanden.** 3 Testfotos übertragen; die App und der Android-Dialog nannten genau diese 3 Dateien; danach nicht mehr im Quellordner, auf der Freigabe vorhanden; zweiter Lauf ohne Übertragung und ohne Dubletten. **Nicht geprüft:** Inhalt des Galerie-Papierkorbs (per adb nicht auslesbar); kein Hash-Vergleich ausserhalb der App (Prüfung der App, Stufe «Mittel»).
- **Export/Import («Ersetzen»): beide Schalter bleiben an und gesperrt**; das Ergebnis nannte 1 Profil und den Sync-Stand für 3 Dateien. Ein Folgelauf nach dem Import wurde nicht ausgeführt.

QA-Nachtrag 2 vom 2026-11-26 (SYNC-20261125-585; App 0.27.0, AVD `LeoSync_API35` mit Root, lokale Testfreigabe, virtuelle SD-Karte, nachgestellter IP-Wechsel). **Im Emulator bestanden und nicht mehr als offene manuelle Tests geführt:**
- **Gleicher Ordner und Name über zwei Speicher:** Lauf 1 lädt beide (`_2`, Prüfsummen wie auf dem Handy), Lauf 2 lädt nichts. Nach dem Löschen der Datei mit der kleinsten MediaStore-ID meldet der Folgelauf einmalig «bereits vorhanden», ohne neue Kopie; der Lauf danach hat nichts zu tun. «Speicher freigeben» bestätigte alle 4 Dateien auf dem PC; im Android-Dialog mit «Ablehnen» abgebrochen, also **nichts gelöscht**.
- **Live-Foto mit beiden Zusatzschaltern:** Bild und Video landen beide unter «Photos» (das Video hatte Zufallsinhalt).
- **«PC neu suchen», Erfolgsfall** (zwei Profile, derselbe PC; Schritte aus SYNC-20261126-591): «Abbrechen» ändert nichts, «Übernehmen» ändert beide Profile; der Folgelauf überträgt nur das eine neue Foto, ohne erneute Uploads und Dubletten. INFO: Bis zum nächsten Lauf steht die Meldung «PC nicht erreichbar» noch da, nun mit der neuen Adresse.
- **PC-Suche ohne WLAN:** verständliche Meldung mit «Erneut suchen».

**An echtem Windows 11 und am NAS belegt** (2026-11-26, Debug 0.27.1 im Emulator mit vom Inhaber eingerichteten Profilen; SYNC-20261125-582, -585, Übergabe SYNC-20261126-614):
- **Windows 11 Pro** (PC nur gelesen): lokales Konto, Freigabe- und NTFS-Recht «Vollzugriff» für dieses Konto (zusätzlich geerbtes «Ändern» für Authentifizierte Benutzer). SMB1 aus, Signierung erforderlich, `EncryptData` aus; LeoSync meldete «Encrypted (SMB 3.1.1)» bei «Erforderlich». Läufe in beide Richtungen (Umlaut-Dateiname), Papierkorb `@LeoSync-Bin\<Datum>` und Wiederherstellen bestanden. Meldungen für fehlende Freigabe, fehlenden Unterordner (wird beim ersten Lauf angelegt), falsches Passwort und nicht auflösbaren Rechnernamen gesehen. Das Netzwerkprofil war «Öffentlich»; weil der Emulator auf demselben PC läuft, sagt das nichts über die Firewall.
- **«PC neu suchen» gegen den echten Windows-PC:** Treffer per Kennung, Merker «verschlüsselt, Erforderlich» gilt für die neue Adresse, Sync-Stand und Papierkorb bleiben, Folgelauf ohne Übertragung. Signier-Merker gab es keine.
- **NAS** (Hersteller und Modell nicht geprüft): Verschlüsselung «Erforderlich» erfüllt (SMB 3.1.1), Signierung am Server möglich, nicht Pflicht, keine Warnung. 191 Downloads und 2 Uploads bitgleich; Papierkorb `@LeoSync-Bin\<Datum>`, Wiederherstellen und endgültiges Löschen bestanden. PC-Kennung gleich wie in den Sicherungen seit 2026-11-10; ein NAS-Neustart war bei dieser Übergabe noch nicht geprüft (siehe Nachtrag unten).
- Die gespeicherte Kennung des Windows-Test-PCs hatte sich geändert (ohne Vertrauen wurden keine Zugangsdaten gesendet). **Ursache offen** (SYNC-20261126-611).

**Nachtrag zur Einrichtung** (2026-11-27, QA SYNC-20261127-691):
- **NAS:** Die PC-Kennung war nach einem NAS-Neustart gleich (2026-11-26).
- **Windows 11:** Die PC-Kennung ist über Neustarts nicht stabil.
- **Echtes Windows 11 mit 0.29.9** (SYNC-20261127-653, Runde 5): Bei nur NTFS-Leserecht warnt der Verbindungstest, der Lauf hält mit einer Meldung an, nichts wird gelöscht. Bei nur «Ordner erstellen» gibt es weder Warnung noch Halt: Ordner werden angelegt, je Datei erscheint ein Fehler. PC → Handy lädt bei Leserecht normal. Beidseitig mit ausstehenden Uploads hält der Lauf an, dann gibt es auch keine Downloads.
- **Älterer Stand (0.28.0):** Bei nur Leserecht erschien je Datei «No write permission on the PC share»; das ist durch den Halt aus 0.29.x ersetzt. Ganz ohne Rechte erschien «No access to this folder …».
- Die Variante mit nur den Freigaberechten «Ändern» und «Lesen» wurde nicht eigens nachgestellt; der Test entfällt laut Entscheid des Inhabers. Linux/Samba und macOS sind nicht geprüft.

**Angaben des Inhabers zur Einrichtung unter Windows 11** (2026-11-26, im Chat an Documentation, SYNC-20261125-581; keine QA-Prüfung): Die Menüwege «Einstellungen > Konten > Andere Benutzer» (lokales Konto; alternativ per Befehl, die Befehle sind nicht festgehalten) und «Eigenschaften > Freigabe > Erweiterte Freigabe > Diesen Ordner freigeben» stimmen. LeoSync kann mit Freigaberecht «Ändern» und «Lesen» sowie «Ändern» im Register Sicherheit arbeiten (Frage: hochladen, ersetzen, löschen). Eine Einstellung der Windows-Firewall war nicht nötig. Die IP-Adresse wurde mit `ipconfig` ausgelesen. Nachtrag: Die Anmeldung mit einem Microsoft-Konto hat geklappt; dem Benutzer musste ausdrücklich der Zugriff berechtigt werden (als Benutzername wurde die E-Mail-Adresse des Kontos eingegeben).

**Weiterhin offen (ersetzt die Listen und den Absatz zu den Menüwegen oben, soweit hier belegt; Meldungen bei fehlender Berechtigung und Vergleich der Kennung nach Neustarts siehe Nachtrag oben):** Netzwerkprofil «Öffentlich»/«Privat» und Gastnetz; PC-Suche im echten Heimnetz auf einem physischen Gerät (Windows, NAS, Gerät ohne Namensauflösung); verweigerte Heimnetz-Berechtigung (bei targetSdk 36 nicht prüfbar, auch nicht mit `am compat … RESTRICT_LOCAL_NETWORK` auf API 37). macOS und Linux/Samba waren nicht verfügbar. Seit 0.29.6 automatisiert (laut Development SYNC-20261127-705): Namensvergabe bei Kollision und Duplikat (`sync/TargetNameChoiceTest.kt`, dort auch die Reihenfolge erst Pfadprüfung, dann Suche mit zwei Zusatzebenen); die Suche mit Zusatzebenen zusätzlich in `SplitSwitchesTest.kt`. **Weiterhin nicht automatisiert und zurückgestellt:** der Ablauf von `SyncEngine.transfer` (Reservierung, Übertragung, Nachprüfung, Verbuchen) und `SpaceFreer.verify` als Ganzes. Grund: Ein Ende-zu-Ende-Test bräuchte neue Schnittstellen in datenverlustkritischem Produktionscode oder Gerätetests.

**Technik für diese Emulator-Prüfungen:** SD-Karte mit `sm set-virtual-disk true` und anschliessendem Einrichten als öffentlicher Speicher (`sm partition … public`). IP-Wechsel mit `iptables`-`REDIRECT` auf zwei erfundene Adressen (nur AVD mit Root; Regeln und virtuelle Karte danach entfernen).

---

## 9. Regressionsanfälligkeit und Testauswahl

| Änderung an … | Mindestens ausführen | Zusätzlich manuell |
|---|---|---|
| `GuardPolicy`/`MirrorGuard`, Schutzbremse | `testDebugUnitTest --tests "*MirrorGuardTest"` | „Test Schutzbremse“ |
| Prüfstufen, `PartialHash`, Hashing | `*VerifyLevelTest`, `*MirrorGuardTest`, `*FolderNamesTest` | Sync mit Prüfstufe „Viel“/„Komplett“ |
| Übertragung (Reihenfolge, Fortsetzen, Wiederholung) | `*TransferPlanTest`, `*TransferResumeTest` | Test Ordner-Sync inkl. WLAN-Trennung; Engine-Verhalten ist nicht automatisiert abgesichert |
| `MirrorEngine.plan()`, 3-Wege-Abgleich, Konflikte | **keine automatisierten Tests vorhanden**; sicherheitshalber komplette Unit-Tests | Test Ordner-Sync und Schutzbremse, Konflikt-Szenario mit gleichzeitiger Änderung |
| Löschen, Papierkorb, Wiederherstellen | `*TrashIndexTest`, `*TrashPolicyTest`, `*TrashPurgeTest` | „Test Versionsschutz“, „Test Papierkorb aufräumen“ |
| Speicher freigeben | `*FreeRulesTest`, `*BackupCodecTest` (`livePhotoPairs…`) | „Test Speicher freigeben“ |
| Datenmodell/Entity/Migration | `testDebugUnitTest` + `connectedDebugAndroidTest` (neues Schema `N.json`, neue Migration in `MigrationTest.all` aufnehmen) | Update über bestehende App |
| Sicherung/Backup-Format | `*BackupCodecTest`, `*VerifyLevelTest` | Export/Import |
| Profile, Wizard, Überschneidung | `*ProfileWizardTest`, `*ProfileOverlapTest`, `*CredentialGroupsTest` | Profil anlegen/bearbeiten |
| Texte/Strings | `*StringsParityTest` (alle `strings_*.xml` synchron) | Sprachumschaltung |
| Verlauf/Zusammenfassung | `*RunSummaryTest` | Verlauf-Ansicht |
| Dateifilter | `*FileFilterTest` | – |
| SMB-Zugriff | **keine Tests** | Test Ordner-Sync und Bildordner mit echtem PC; `assembleRelease` (R8) |
| WorkManager/Hintergrund/Berechtigungen | **keine Tests** | WLAN-Trennung, Neustart, Akku-Einschränkung, Berechtigungen |
| UI (Compose) | `assembleDebug` | Sichtprüfung auf Gerät |
| Abhängigkeiten, Gradle, Proguard | `testDebugUnitTest` + `assembleRelease` | Release-APK starten (R8-Abstürze nur zur Laufzeit sichtbar) |

Empfohlener Prüfablauf:

```mermaid
flowchart TD
  A[Änderung] --> B{Art}
  B -->|Reine Logik| C[Gezielte Testklasse] --> D[testDebugUnitTest]
  B -->|Entity/DB| E[testDebugUnitTest + connectedDebugAndroidTest]
  B -->|Engine/SMB/Worker| F[testDebugUnitTest + manuelle Checkliste]
  B -->|UI/Texte| G[assembleDebug, StringsParityTest]
  D --> H[Ergebnis ehrlich berichten]
  E --> H
  F --> H
  G --> H
```

---

## 10. Abdeckung und Lücken

| Bereich | Automatisierte Tests | Manuelle Tests | Erkannte Lücken |
|---|---|---|---|
| Schutzbremse / Löschschutz | Entscheidungslogik (`MirrorGuardTest`) | ja | Einbindung in den Lauf nicht getestet |
| Dateifilter, Namen, Datum | ja | teilweise | EXIF/Land (`MediaAnalyzer`, `CountryLookup`) ungetestet |
| Papierkorb, Versionen, Wiederherstellen | Index-/Regel-Logik | ja | Ausführung (`TrashCleaner`, `RestoreManager`, `DeletionManager`) ungetestet |
| Speicher freigeben | Auswahlregeln | ja | Ausführung ungetestet |
| Prüfstufen/Hashing | ja | ja | Vergleich mit echter SMB-Datei ungetestet |
| Übertragungsplanung | ja | ja | Echte Übertragung und Abbruch ungetestet; Wiederholungs-Entscheidung (`TransferResume`) getestet, ihre Verdrahtung in `MirrorEngine` nicht |
| Sync-Engine Ordner (`MirrorEngine`, 3-Wege) | **keine** | ja | **Kritisch:** `plan()`, Konflikte, Zustandsfortschreibung (S) ohne Test |
| Sync-Engine Bilder (`SyncEngine`) | **keine** (nur Hilfsklassen) | ja | **Kritisch:** Zielzuordnung, Duplikate, Live-Photo-Ablauf |
| SMB (`SmbSession`) | **keine** | ja | **Kritisch:** kein Fake, kein Integrationstest |
| Datenbank | nur Migrationstest (Gerät) | ja (Update) | DAO, Constraints, Datenerhalt der Zwischenmigrationen |
| WorkManager/Receiver/Pause | **teilweise** | ja | `work-testing` nur als androidTest (`SyncWorkerGateTest`, `ContentTriggerArmTest`, `SchedulerWiringTest`), keine Receiver-/`PauseService`-Tests; `SyncGate` und `PausePolicy` (reine Teile) geprüft; Pausen-, Wartebedingungslogik ungetestet |
| UI/Compose, Navigation | **keine** | ja | Keine UI-Tests |
| Berechtigungen, Benachrichtigungen | **keine** | ja | nur manuell |
| Verschlüsselung (`CredentialCrypto`) | **keine** | indirekt | Keystore-Verhalten ungetestet |
| Selbst-Update | **keine** | ja | nur manuell *(entfällt mit DEC-286)* |
| Sicherung/Import | ja | ja | – |
| Texte DE/EN | ja | ja | – |
| CI / statische Analyse | **keine** | – | Kein automatischer Lauf ausserhalb von `build.bat` |

**Testkonzepte:** Die Lückenmatrix und die priorisierten Testfälle (B/P/N) stehen in den Berichten SYNC-20261110-127, -128 und -129 (`coordination/tasks/COMPLETED/`) und werden hier nicht kopiert. Die Zeilen zu R-N1/R-BG4 (Testfälle T1/T5) sind seit 0.15.0 als Logik durch `SyncGateTest` getestet; die Verdrahtung im Worker (`SyncWorker`, `SyncScheduler`) ist es nicht.

**Nicht eindeutig feststellbar** (Quellcode der betreffenden Klassen wurde für diese Datei nicht auf versteckte Testbarkeit geprüft): ob `livePhotoPairsStayTogether` produktiven Code oder nur lokale Testlogik prüft; ob weitere Funktionen von `Diagnostics`/`LocalTree` getestet sind, als die in 4.1/4.2 genannten. Es wurde keine Coverage-Messung (JaCoCo) durchgeführt; Zahlen zur Zeilenabdeckung sind unbekannt.

Testlücken mit höchster Priorität (ableitbar, [Empfehlung], nicht umgesetzt): (1) `MirrorEngine.plan()` mit Entscheidungstabellen aus `docs/SYNC-ENGINE.md` als Unit-Test, dafür reine Funktion ohne SMB nötig; (2) Fake für `SmbSession` hinter einer Schnittstelle; (3) Migrations-Datenprüfungen für alle Schritte und alle Tabellen; (4) DAO-Tests mit In-Memory-Room; (5) `work-testing` für `SyncWorker`; (6) CI-Lauf von `testDebugUnitTest` auf GitHub; (7) Nach 0.11.7 sind Netzregeln (`NetworkRulesTest`) und `syncOffWifi`-Round-Trip getestet. Weiter ohne Test (QA 2026-11-08): Orchestrierung in `SyncWorker` (Wartestufen, `handleUnreachable` mit `midRun`/Schalter), `SyncScheduler.onOffWifiChanged`, Aufhebung der Wartezeit in `WifiNetworkReceiver`, „Problem melden“ (`reportProblem`). Manuelle Gerätetests (Netzwechsel, Mail-App, Sicherung) bleiben beim Inhaber und wurden nicht ausgeführt. Die Gesamtzahl: 109 → 110 (0.11.7) nicht erklärt; 118 = 110 + 5 + 3 (0.11.8, laut QA -029).
(8) Ohne Test nach 0.11.8/0.11.9 (QA -029; `deleteDirIfEmpty` mit `rawChildCount` und `RestoreFailures` sind nicht JVM-testbar): `FolderFreer.verifyAndDelete`, `LocalTree.deleteDirIfEmpty` (SAF), `RestoreFailures` (Prefs), `runRestores`-Filter und Rollback, Kartenarithmetik „vorgemerkt − fehlgeschlagen“ auf der Startseite, `RestoreManager.retryFailed`; `isProtectedDir` nur mit handgeschriebenen Labels, nicht mit der echten Ausgabe von `LocalTree.label`; Verhalten von `deleteDocument` auf Ordnern am echten Anbieter nicht automatisierbar. Manuelle Gerätetests beim Inhaber (nicht ausgeführt): Ordner leeren (Unterordner, `DCIM/Camera`, SD-Karte, `.nomedia`, Netzabbruch) und 5 Fehlversuche provozieren (Erneut versuchen, Verwerfen, Papierkorb leeren).
(9) Ohne Test nach 0.11.10 (QA -035/-038): `TrashCleaner.purgeConfirmed`/`deleteEntries` mit I/O; `FolderFreer.verifyAndDelete` mit `onStart`; `MirrorEngine` Leeren nach Stichprobe (Development -034); `Notifications`; Abbrechen genau zwischen Sperrerwerb und `onStart`. Die Zustandslogik der Eingriffe (`InterventionRegistry`, früher `PendingIntervention`) ist seit -036 getestet. Manuelle Gerätetests beim Inhaber (nicht ausgeführt): Aufräumen während laufendem Sync (Wartezustand, Ansicht verlassen, Ergebnis als Hinweis); „Abbrechen“ im Wartezustand, auch kurz vor Sync-Ende wiederholt; PC aus → „Alles“ → Ordnerwechsel → Sync mit Ersetzungen → nächster Sync (ersetzte Versionen bleiben); Speicher freigeben während Sync; Prozess beenden im Wartezustand (nichts gelöscht); System-Hinweise für LeoSync aus → Eingriff → Ansicht schliessen → Ergebnis prüfen.
(10) Ohne Test nach 0.12.1 (QA -040): `SyncScheduler.triggerData`/`triggerOf`, `SyncDao.closeDanglingRuns`, Auflösung der Kennungen per Name mit echten Android-Ressourcen (`MsgTest` nutzt nur `TestTexts`), Sprachwechsel im Verlauf. Manuelle Gerätetests beim Inhaber (nicht ausgeführt): Update von 0.11.x mit bestehendem Verlauf (alte Einträge als Text); Sprachwechsel DE↔EN mit Verlauf (Lauf-Karte, aufgeklappte Zeilen, Export); Release-APK starten und Verlauf prüfen.
**Qualitätsrisiko (möglich, nicht belegt): Ressourcen-Namen im App-Bundle.** Kennungen speichern Ressourcen-**Namen** (`getResourceEntryName`) und lösen per `getIdentifier` auf. Im APK bleiben die Namen erhalten (QA: `aapt2 dump resources` am Release-APK 0.12.1, 799 Strings lesbar, u. a. `run_nothing`, `run_trashed`, `run_conflicts`). Für ein App-Bundle (AAB, Play Store) nicht geprüft; Bundle-Optimierung kann Namen verkürzen, dann würden gespeicherte Kennungen nach einem Update falsch oder nicht aufgelöst (Rückfalltext). Vor dem ersten AAB-Upload prüfen.

---

## 11. Empfehlungen je Aufgabe

| Aufgabe | Vorgehen |
|---|---|
| Kleine UI-Änderung | `assembleDebug`; bei Textänderung `StringsParityTest`; Sichtprüfung auf Gerät, falls möglich. Kein vollständiger Testlauf nötig |
| Entity/Datenbank | Version in `AppDatabase` erhöhen, Migration schreiben, Schema `N.json` committen, `MigrationTest` erweitern (Daten prüfen!), `testDebugUnitTest`, `connectedDebugAndroidTest`, Update-Test auf Gerät. Ohne Gerät: ausdrücklich als nicht ausgeführt melden |
| Sync-Engine | `testDebugUnitTest` komplett; Logik wenn möglich in reine Funktion auslagern und Test ergänzen; manuell „Test Ordner-Sync“ und „Test Schutzbremse“ |
| SMB-Zugriff | `assembleRelease` (R8), manueller Test gegen echten PC; ohne Tests Restrisiko benennen |
| WorkManager/Hintergrund | keine automatisierten Tests; manuell WLAN-Trennung, Neustart, Hintergrundbeschränkung; Risiko benennen |
| Backup-Format | `BackupCodecTest`, `VerifyLevelTest`; Altformat-Test ergänzen |
| Neue reine Logikklasse | Test in `app/src/test/java/com/sync2pc/app/` im Stil der bestehenden Tests (JUnit 4, Hilfsfunktionen, deutsche Kommentare) |

---

## 12. Qualitätsregeln für Claude Code

1. Vor Abschluss die zur Änderung passenden Tests aus Abschnitt 9 ausführen.
2. Testergebnisse nie erfinden; nur berichten, was tatsächlich gelaufen ist.
3. Fehlgeschlagene Tests und Build-Fehler immer nennen, auch wenn sie nicht zur Änderung gehören.
4. Build-Erfolg ist keine Aussage über funktionale Korrektheit (besonders Engine, SMB, Worker).
5. Bei Änderungen an `MirrorEngine`, `SyncEngine`, Löschlogik, Datenmodell und Migrationen gezielte Regressionstests und die passenden manuellen Szenarien aus `build.md` nennen.
6. Nicht ausgeführte Tests ausdrücklich als „nicht ausgeführt“ kennzeichnen (z. B. `connectedDebugAndroidTest` ohne Gerät).
7. Bei fehlenden Tests das verbleibende Risiko benennen.
8. Bei kleinen Änderungen gezielte Tests statt Vollläufen.
9. Projektregel (`CLAUDE.md` §1): Release-Builds und `build.bat` löst nur der Projektinhaber aus. Einzige Ausnahme: Die Rolle QA & Testing erstellt Debug-/Test-Builds (`assembleDebug`) selbstständig; Development, UX, Documentation, Architecture und PM bauen nicht.
10. Neue oder geänderte Texte immer in beiden `strings_*.xml` pflegen (sonst scheitert `StringsParityTest`).
11. Bei DB-Änderungen Schema-Datei und Migration committen; `MigrationTest.all` ergänzen.

---

## 13. Pflege dieser Datei

Bei neuen Testklassen: Abschnitt 4 und die Tabellen in 6, 9, 10 aktualisieren. Anzahl und Pfade der Tests sind in `docs/ARCHITECTURE.md` 4.7 ebenfalls erwähnt; bei Änderungen dort mitführen. Die Testanzahl (Quelltext-Zählung Documentation 2026-11-11, Stand 0.15.5: 45 Klassen/442 `@Test` JVM, 3 Klassen/18 `@Test` instrumentiert; zuletzt von QA ausgeführter Gesamtlauf: 2026-11-11, Version 0.15.2, 40 Klassen/377 Tests grün) ist bei jeder Änderung neu zu prüfen. Aussagen zu Zahlen in den Abschnitten 4 und 10 stammen teils aus älteren Läufen; massgeblich ist der jeweils jüngste QA-Lauf.

---

## 14. Eigenständige QA-Durchführung (seit 2026-11-10)

### 14.1 Ablauf eines Testauftrags (QA & Testing)
1. **Umgebung prüfen** (nur Nötiges, Ergebnis im Bericht): Java (`gradlew.bat` braucht JDK 17+; `JAVA_HOME` zeigt in der Shell auf Java 8, daher für den Aufruf `$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'` setzen), SDK laut `local.properties` (Build-Tools 34.0.0 und 36.0.0 vorhanden), `adb.exe` unter `%LOCALAPPDATA%\Android\Sdk\platform-tools` (nicht im PATH), `emulator.exe -list-avds` (Stand 2026-11-10: `LeoSync_API29`, `Medium_Phone_API_37.0`), `adb devices` (Android-Version per `getprop ro.build.version.release`/`sdk`), Erreichbarkeit der SMB-Testfreigabe (§14.3). Fehlendes dokumentieren, nichts umkonfigurieren; zusätzliche Software nur mit Erlaubnis des Inhabers.
2. **Tests wählen** nach §9 anhand der tatsächlichen Änderung; gültige Ergebnisse desselben Stands wiederverwenden, nur Nötiges neu bauen/ausführen.
3. **Bauen und installieren:** `gradlew.bat assembleDebug` → `adb install -r app\build\outputs\apk\debug\<apk>`. Debug-App hat die Kennung `….debug` und läuft parallel zur Release-App; Release-Installation des Inhabers nie anfassen.
4. **Ausführen:** `testDebugUnitTest [--tests …]`, `connectedDebugAndroidTest` (Emulator läuft; **der Lauf deinstalliert die App** – den Emulator dafür mit `-read-only` starten, dann bleibt der AVD-Stand erhalten, auf `LeoSync_API35` nachgeprüft, SYNC-20261127-701), optional `lintDebug`; Emulator-Prüfung nach `CLAUDE.md` §1 (Profile vor Änderung exportieren; nach dem Test alle angelegten Testprofile löschen und den Ursprungszustand per Import des Exports wiederherstellen; Dateioperationen nur in `D:\testsync`/`X:\testsync` und im SMB-Testbereich `.build\qa-smb-share`). App-Daten für isolierte Tests: `adb shell pm clear <Paket>` (nur beim Debug-Paket und nur im Emulator/Testgerät).
5. **Berichten:** Befehl, Anzahl, Ergebnis; nicht Ausgeführtes mit Grund; Fehler als Fehlerbericht (§14.4).

Verboten für QA bleiben: Code-, Gradle- und Skriptänderungen, `version.properties`, `build.bat`, Release-Build, Signierung, Veröffentlichung, produktive Daten.

### 14.2 Testdaten und Testprofile
- Getrennt von produktiven Daten: Testprofile des Emulators (Profil «test» nur mit Export/Rückstellung, eigene Profile wie «QA-Host» danach immer löschen; Ursprungszustand per Profilexport wiederherstellen), Testordner `D:\testsync\LeoSync`, `X:\testsync\LeoSync` und `X:\testfotos\LeoSync` (die übergeordneten Ordner teilen sich seit 2026-11-27 alle Leo-Produkte; Testprofile nie auf den ganzen Ordner; der Umzug ist abgeschlossen, DEC-329), Freigabeordner `.build\qa-smb-share`. Eine zentrale Testdatendatei/Fixture gibt es **nicht** (siehe §3); der Datenbestand wird je Szenario angelegt.
- **Profilexporte für Emulator-Prüfungen** (QA, Kette K-20261128-1): Ein Export ohne Export-Passwort enthält keine SMB-Passwörter. Für Verbindungstests verschlüsselter Profile nach einer Wiederherstellung braucht es einen Export mit Passwörtern.
- **Testprofile** (Benutzerentscheid 2026-11-28, DEC-337; Regelwerk angepasst, LEO-20261128-027/-028): QA und UX dürfen mit den Testprofilen der Test-Emulatoren und den Dateien darin alles tun, was die Tests erfordern. Vorher exportieren und den Export nachprüfen (Datei vorhanden, nicht leer), sonst nichts ändern oder zurücksetzen; am Schluss per Import wiederherstellen, angelegte Profile löschen, im Bericht vermerken. Löschen und Wiederherstellen erst nach Nachprüfung in der Profilliste als erledigt melden. Verbindlich ist `CLAUDE.md` §1.
- Abzudeckende Szenarien, soweit der Auftrag sie braucht: Dateien verschiedener Grösse, verschachtelte Ordner, Sonderzeichen, lange Namen, gleicher Name mit anderem Inhalt, unterschiedliche Änderungszeiten, Konflikt (gleichzeitige Änderung), Löschen/Wiederherstellen, abgebrochene Übertragung (WLAN trennen/Prozess beenden), unvollständiger Lauf. **[Empfehlung]** Die Anlage dieser Daten bisher manuell/ad hoc; ein Skript dafür wäre ein Development-Auftrag, QA darf es nicht schreiben.

### 14.3 SMB-Testumgebung
- **PC-Suche ab 0.30.0:** Der unveränderte Testserver (impacket) meldet im Versionsfeld nur Einsen und erscheint deshalb als «Windows» (QA, SYNC-20261128-729; Wunsch an Leo:WZ, LEO-20261128-029). Er taugt so nicht als Gegenprobe ohne Kennzeichnung.
- **Vorhanden:** `tools\qa-smb-testshare.ps1`/`.py` (Python + impacket; seit 2026-11-27 gemeinsames Werkzeug aller Leo-Produkte, venv gemeinsam unter `%LOCALAPPDATA%\LeoTestShare`, bis zu dessen Einrichtung weiter `%LOCALAPPDATA%\LeoSyncTestShare`; Hilfe mit `-Help`, nur Server ohne adb mit `-OhneAdb`, Selbsttest `tools\qa-smb-testshare-Selbsttest.ps1`): Server auf `127.0.0.1:4445`, `adb reverse tcp:445 tcp:4445`, Freigabe `\\127.0.0.1\QA`. Start/Status/Stop und App-Einstellungen: `.claude/roles/QA-Specialist.md` §3 «Werkzeug». Zugang: Benutzer `qa`, Passwort `qa-test-1`. Das ist ein bewusst **öffentliches Testpasswort** (kein Geheimnis, `CLAUDE.md` §1): es gilt nur für diese lokale SMB-Testumgebung, darf in Rollenprompts und Testdoku stehen und nie für produktive Konten oder externe Systeme verwendet werden. Echte Zugangsdaten und produktive Passwörter gehören nie in Repo, Rollenprompts oder Doku. Schreibbereich von QA hier: Testdaten in `.build\qa-smb-share` sowie `.build\qa-smb-testshare.pid` und `.build\qa-smb-testshare.log` sowie das genannte venv (sonst keine Schreibberechtigung für `.build\` oder `%LOCALAPPDATA%`).
- **Anpassung 2026-11-27 (SYNC-20261127-658, nur Testwerkzeug):** Nur-lesen-Freigaben (`:ro`, z. B. `QARO`) weisen wie Windows schon das Öffnen mit Schreib- oder Löschrecht bzw. zum Anlegen ab; damit ist das fehlende Schreibrecht nachstellbar. Binärdateien werden dort unverändert gelesen (vorher Abbruch am Byte 0x1A). Ein zweiter Start auf belegtem Port wird abgewiesen (Startskript und Server). `--deny-path` ist unverändert. Von Development mit einem impacket-Client geprüft (13 von 13); QA hat die Warnung danach mit der App ausgelöst. Frühere Ergebnisse zu fehlendem Schreibrecht, die parallel zu einem zweiten Server entstanden, hat QA neu geprüft bzw. als nicht neu belegt vermerkt (SYNC-20261127-657).
- **Anpassung 0.16.2 (SYNC-20261111-182, Development):** Der Testserver gleicht vier Abweichungen von impacket gegenüber einem echten Server aus: `NAME_NOT_FOUND` für fehlende Namen, `END_OF_FILE` als Fehler-Antwort, Umbenennen mit geschlossenem Handle, Schliessen der Handles abgebrochener Verbindungen. **Nur lokal gegen den impacket-Client geprüft; der Emulatorlauf durch QA ist offen (SYNC-20261111-180).** Keine Änderung an der App.
- **Neue Optionen (SYNC-20261111-198, Folgeschritt aus -196):** `tools\qa-smb-testshare.ps1 -ThrottleKBps <n>` bremst die Daten auf n KB/s; `-DropAfterBytes <n>` trennt die Verbindung nach n Datenbytes hart; `-DropCount <k>` begrenzt das auf die ersten k Verbindungen (Standard 1). Die Optionen gelten nur beim Start (vorher `-Stop`). Python-Seite: `--throttle-kbps`, `--drop-after-bytes`, `--drop-count`. **Grenze:** Der impacket-Server spricht nur SMB 2.0.2; SMB3-Verschlüsselung ist damit nicht testbar (Alternativen in SYNC-20261111-196, Entscheid des Inhabers offen). Ob die App damit geprüft ist, steht nicht hier; QA prüft in SYNC-20261111-197.
- **Bestätigt und Messwerte (QA, App 0.16.25, SYNC-20261111-238):** `-ThrottleKBps` und `-DropAfterBytes`/`-DropCount` funktionieren am Emulator. `-DropAfterBytes` zählt Nutzbytes je Verbindung; ist die Grenze gleich der Dateigrösse, trennt der Server direkt nach dem letzten Datenblock (Fall «Abbruch beim Umbenennen»). Ein harter Verbindungsabbruch kostet ca. 63 s (ein Timeout von ca. 60 s) plus Neuversuch, ein nie aufgebauter Verbindungsversuch ca. 12 s; beides ohne zusätzliches Blockieren von `SmbSession.close()`. Der Ordner-Folgelauf kam nach ca. 5 bis 8 Minuten, höchstens einer pro Stunde (beobachtet; `SYNC-ENGINE.md` 6.7 nennt 5 Minuten als geplante Verzögerung, die Streuung ist WorkManager-Zeitsteuerung, keine Abweichung). Die Testfälle B9, B10, E1–E3, N6, Rename-Abbruch, «Beide behalten» mit Abbruch, -173, P5, -203/-205 stehen in den QA-Berichten SYNC-20261111-180, -189, -197, -206, -208, -211, -214, -216.
- **Weitere Grenzen aus den QA-Läufen:** WLAN-Abschalten am Emulator unterbricht den Lauf nicht (Transport über `adb reverse`/Loopback). Der Testserver spricht nur SMB 2.0.2. Bei mehreren Emulatoren muss `adb reverse` je Gerät von Hand gesetzt werden (das Startskript ruft `adb` ohne `-Serial` auf und scheitert bei zwei Geräten; Änderung läge bei Development). Per `adb` angelegte Dateien erscheinen im Ordner-Sync erst nach `MEDIA_SCANNER_SCAN_FILE` (MediaStore). Dateien mit Punkt-Namen (`.LeoSync-Bin`) sind in `msd:`-Bäumen nicht auflistbar; der Handy-Papierkorb heisst dort `@LeoSync-Bin` (DEC-254). Für das Anlegen von 40-MB-Testdateien war eine lokale Antivirus-Ausnahme für das Repo nötig. Der Emulator `Medium_Phone_API_37.0` stürzt gelegentlich ab und startet nur aus dem Ausgangs-Snapshot (Zustand geht verloren, Wiederaufbau per Profil-Import).
- **Abdeckbar damit (manuell im Emulator):** Verbindungsaufbau, Anmeldung, Dateiliste, Upload/Download, Überschreiben, Konflikt, Löschen/Papierkorb, Hostwechsel-Dialog, PC-Kennung; Verbindungsabbruch/Wiederverbindung durch Stoppen und Neustarten des Servers; nicht erreichbarer Server (Server gestoppt).
- **Grenzen:** App verbindet fest auf Port 445 (daher Umleitung); keine Samba-/NAS-/Windows-Freigabe-Eigenheiten; automatisierte SMB-Tests **[fehlt]** (kein Fake hinter einer Schnittstelle, siehe §7/§10). Eine echte dedizierte Test-Freigabe auf einem PC/NAS gibt es nicht; wäre eine Bereitstellung nötig, entscheidet der Inhaber.

### 14.4 Fehlerbericht
Task-Referenz · Funktion · App-Version und Build-Typ · Android-Version/API · Gerät/Emulator · Testfall · Ausgangslage · Schritte · erwartet · tatsächlich · Logauszüge (gekürzt) · Screenshot nur bei Nutzen · Reproduzierbarkeit · Ursache: **beobachtet** und **Vermutung** getrennt. Übergabe direkt an Development (`coordination/README.md` §7).

### 14.5 Manuelle Benutzertests
Weiterhin beim Inhaber (§8, `build.md`): persönliches Handy, produktive Profile und Daten, Entscheidungen mit persönlichem Bezug, Selbst-Update (entfällt mit DEC-286), verschiedene NAS-/Windows-Freigaben. QA bereitet vor, dokumentiert offene Punkte, nimmt Ergebnisse entgegen und markiert nie selbst «bestanden». Erinnerungen an offene Tests bleiben beim Project Manager.

### 14.6 Bekannte Einschränkungen und Lücken
Kein CI, keine UI-/Compose-Tests, keine Engine-/SMB-/Worker-Tests (§6, §7, §10), keine JaCoCo-Messung, kein Test über das echte Netzwerk ausser der lokalen Testfreigabe, nur Emulator-API 29 und 37 vorhanden (kein Android 11–15 dazwischen), persönliches Handy für QA nicht freigegeben. Release-Build/R8-Verhalten kann QA nicht prüfen (Inhaber).

**Lücken seit 0.15.0 (laut Development SYNC-20261111-142 bis -146, -157 und Architecture SYNC-20261110-124/-125/-126):** Worker-Ebene (`SyncWorker`, `SyncScheduler`, Receiver, `PauseService`) ohne Test (kein `work-testing`, R-BG7); kein Integrationstest für `MirrorEngine.plan()`/`FolderFreer` über 32 MB und `DeletionManager`; `MigrationTest` (auch 9→10) läuft nur als androidTest und wurde zu 0.15.0 nicht ausgeführt; Verschlüsselung nicht gegen echte Windows-/NAS-Server geprüft (ob der lokale QA-Testserver SMB3-Verschlüsselung unterstützt, ist ungeklärt), keine Durchsatzmessung; `msd:`-Auflösung der Überschneidungsprüfung nur am Gerät prüfbar; UX-Review 0.15.0 ausstehend (SYNC-20261111-154).

### 14.7 Hinweise für Emulator-Prüfungen (QA, Quelle SYNC-20261115-423; -400, -404, -412, -415, -419, -420)
1. **Papierkorb der Galerie:** Der `ExternalStorageProvider` meldet für `.trashed-<ts>-<name>` den Anzeigenamen **ohne** Präfix (belegt mit `adb shell content query … children`). Namensfilter müssen am `document_id` prüfen (Befund -419; behoben 0.20.7 in `LocalTree.realName`).
2. **Grenzen des QA-Testservers (impacket):** Er spricht nur SMB 2.0.2, kann weder Verschlüsselung noch SMB 3; die Stufe «Erforderlich» scheitert dort immer an der Aushandlung, die automatische Umstellung der Stufe lässt sich dort nicht prüfen. Die Karte «Verschlüsselung nicht verfügbar» entsteht nur über `PcLearner.learnAfterSave` (Speichern mit gelöschter PC-Kennung), nicht über Sync-Läufe (Befund -404).
3. **Zustände für UX-Reviews reproduzierbar herstellen (Emulator):** Profilzeilen in `sync2pc.db` klonen (App stoppen, Datenbank per `run-as`/base64 kopieren, WAL einchecken, mit `cat | run-as` zurückschreiben, `wal`/`shm` löschen); `shared_prefs` `problems.xml`, `guard.xml`, `global.xml` (`manualOnly` verhindert automatische Läufe); Laufwerksstempel in `guard.xml`; Akku-Ausnahme per `dumpsys deviceidle whitelist`. Nur mit den Rechten und Testordnern nach CLAUDE.md §1 (Emulator).
4. **Import-Check ohne Echtgerät:** Alte App 0.17.2 und neue Debug-App auf demselben Emulator; Sicherung exportieren und per «Add» importieren.

### 14.8 Messlauf Hintergrund (SYNC-20261115-390, Ergebnis SYNC-20261116-442, -443)
Gemessen am Emulator Android 17 (API 36), Debug 0.20.3 bis 0.20.11: 30-Minuten-Grenze des Pausendienstes ab Android 15 (DEC-294), Fortsetzen nach WLAN-Rückkehr, Lauf ohne Vordergrund, Wächter-Auftrag. **Nicht im Emulator messbar:** Doze, Standby-Buckets rare/restricted, `onTimeout`, Android ≤ 14; ein freiwilliger Test des Inhabers am Gerät bleibt möglich. Entscheide: Lauf ohne Vordergrund und Fortsetzen im Doze akzeptiert (DEC-297; SYNC-ENGINE.md §17 R-BG1, R-BG2, R-BG3, R-BG6, R-BG9). Speichermessung: SYNC-ENGINE.md §20.
### 14.9 Befund Emulator-ANR «LeoSync isn't responding» (kein App-Fehler; QA SYNC-20261116-452, Quelle SYNC-20261113-318, Version 0.20.14)
- **Befund:** Beim Aufnehmen vieler Screenshots (Emulator Medium_Phone_API_37.0, Android 17) erschien zweimal der Systemdialog «LeoSync isn't responding» (Emulatorzeit 2026-11-09 10:15:10 und 10:30:15; eine weitere Beobachtung am Abend ohne Trace). **Kein Absturz, kein Tombstone, kein Java-Fehler.** Die ANR-Traces liegen in `/data/anr` (nur das System liest sie) und sind per `adb bugreport` erreichbar (`FS/data/anr/anr_*` im `br.zip`); die Dropbox war leer (vermutlich wegen der Uhr-Änderungen). Schweregrad INFO.
- **Auswertung der Hauptthreads:** (1) 10:15:10: im System in `ViewRootImpl.performTraversals` → `destroyHardwareResources` → `HardwareRenderer.clearContent`, kein Frame aus `com.sync2pc`, rund 51 % Kernelzeit, kaum Benutzerzeit. (2) 10:30:15: Hauptthread untätig (`Looper.loop` → `nativePollOnce`), Meldung «Waited 5001ms for FocusEvent(hasFocus=false)».
- **Einschätzung (Vermutung, nicht bewiesen):** Emulator- bzw. GPU-Artefakt bei vielen schnellen harten Neustarts (`am start` mit `CLEAR_TASK`) sowie Thema- und Sprachwechseln; kein App-Fehler.
- **Empfehlung für Tests:** Die App für Varianten (hell/dunkel, DE/EN) nicht neu starten, nur Thema oder Sprache umschalten und einmal navigieren; einen ANR-Dialog mit «Close app» schliessen und die Seite neu herstellen. Tritt das im normalen Betrieb ohne Automatisierung auf, neu bewerten und Development melden.

### 14.10 Hinweise aus der Prüfung 0.26.0/0.27.0 (QA, SYNC-20261126-593, Nachtrag -594)
1. **Im Emulator nie den Startseiten-Knopf «Sync» bzw. «Start anyway» verwenden, solange Profile mit echten Netzadressen aktiv sind**; diese vorher (nach Export) deaktivieren. Anlass: Vorfall vom 2026-11-26 (SYNC-20261125-585): ein vorhandenes Profil mit echter Netzadresse lief an; laut Lauf-Datenbank nur Downloads in den Emulator, keine Uploads, Löschungen oder Konflikte, am Ziel nichts geändert.
2. `tools\qa-smb-testshare.ps1` kehrt auch mit umgeleiteter oder gepipter Ausgabe zurück, wenn es selbst als erstes den adb-Dienst startet (SYNC-20261126-598, -602; Start, `-Status` und `-Stop` von QA in -603 mit Emulator API 35 und 37 sowie ohne Gerät geprüft; physisches Gerät und mehrere Geräte mit `-Serial` nicht). Vorher hing der Aufruf in diesem Fall. **Ausserhalb des Skripts:** Startet ein anderer Aufruf mit umgeleiteter Ausgabe als erster den adb-Dienst, kann er nach Einschätzung von Development weiterhin hängen (nicht geprüft). `adb kill-server` entfernt auch `adb reverse`; danach das Skript erneut aufrufen.
3. Das AVD `Medium_Phone_API_37.0` lädt mit `-no-snapshot-save` bei **jedem Start einen alten Schnellstart-Stand** (App 0.20.11, alte Daten). Nach jedem Start die installierte Version prüfen bzw. die aktuelle Debug-APK installieren.

### 14.11 Blinde Navigation und Kennungen (seit 0.27.1, SYNC-20261126-606, -608)
- Die App setzt Navigations-Kennungen als `testTag` (im uiautomator-Dump als `resource-id`): `nav_<fenster>_<element>`, Fenstererkennung `nav_<fenster>_titel` (Aufbau: `docs/ARCHITECTURE.md`, `ui/Common.kt`).
- `tools/navigiere.ps1 -Ziel "<Abschnitt>"` führt das Wegnetz aus `.claude/ux/navigation.md` (Regel 10) aus und meldet das Ergebnis in einer Zeile; `-Liste` zeigt Abschnitte mit und ohne Weg. Offline-Selbsttest: `tools/navigiere-Selbsttest.ps1`.
- QA 2026-11-26 (Debug 0.27.1, `Medium_Phone_API_37.0`): Selbsttest 16/16; Wege zu Startseite, Statistik, Verlauf, Pause, Einstellungen, Profil bearbeiten, Papierkorb und Neues Profil (bis zur Typwahl) inklusive Rückweg bestanden, einzelne zusätzlich bei Schrift 1,5 und 2,0 sowie auf Deutsch. Kennungen auch in Dialog, Einstellungsmenü und Aufräum-Sheet vorhanden. 31 Abschnitte hatten noch keinen Weg; sie werden bei der nächsten Benutzung umgestellt.
- **Stand 0.29.8 (2026-11-27, laut SYNC-20261127-672; Stichprobe im Skript, von Documentation nicht ausgeführt):** `navigiere.ps1` kennt je Weg eine optionale Zeile «Rueckweg», `wische bis` wischt erst abwärts, dann aufwärts, und liegt eine fremde App vorn, startet das Skript neu. `qa-smb-testshare.ps1 -Status`/`-Stop` gelten ohne `-Serial` für alle bereiten Geräte (die ältere Grenze «scheitert bei zwei Geräten» gilt dafür nicht mehr). Die gemeinsamen Werkzeuge pflegt seit dem 2026-11-27 die Leo-Rolle Werkzeuge (DEC-325).

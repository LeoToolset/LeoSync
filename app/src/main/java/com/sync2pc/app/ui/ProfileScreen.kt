@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sync2pc.app.ui

import androidx.compose.ui.platform.testTag
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import com.sync2pc.app.data.VerifyLevel
import com.sync2pc.app.data.CredentialGroups
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Delete
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.CredentialCrypto
import com.sync2pc.app.data.DecryptResult
import com.sync2pc.app.data.PasswordKeep
import com.sync2pc.app.data.DeleteMode
import com.sync2pc.app.data.ConflictMode
import com.sync2pc.app.data.ChangeConfirm
import com.sync2pc.app.data.NumberInput
import com.sync2pc.app.data.Profile
import com.sync2pc.app.mirror.FileFilter
import com.sync2pc.app.data.ProfileNames
import com.sync2pc.app.data.ProfileOverlap
import com.sync2pc.app.data.ProfileWizard
import com.sync2pc.app.data.ProfileWizard.Step
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.produceState
import com.sync2pc.app.data.ProfileType
import com.sync2pc.app.data.SmbEncryption
import com.sync2pc.app.data.SyncDirection
import com.sync2pc.app.l10n.str
import com.sync2pc.app.mirror.FolderCheck
import com.sync2pc.app.mirror.GuardKind
import com.sync2pc.app.mirror.GuardStore
import com.sync2pc.app.mirror.VolumeStamp
import com.sync2pc.app.mirror.LocalTree
import com.sync2pc.app.mirror.MirrorEngine
import com.sync2pc.app.mirror.MirrorGuard
import com.sync2pc.app.mirror.Side
import com.sync2pc.app.smb.SmbSession
import com.sync2pc.app.smb.SmbTarget
import com.sync2pc.app.sync.ExclusiveRun
import com.sync2pc.app.sync.PcCheckMode
import com.sync2pc.app.sync.PcDecision
import com.sync2pc.app.sync.PcEditorRules
import com.sync2pc.app.sync.PcIdentityException
import com.sync2pc.app.sync.SyncScheduler
import com.sync2pc.app.sync.WifiHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Heimatland im Assistenten noch nicht gewählt (SYNC-20261120-481); "" ist «Kein Heimatland» */
private const val HOME_NOT_PICKED = "?"

@Composable
fun ProfileScreen(profileId: Long, onBack: () -> Unit, onSimulate: (Long) -> Unit = {}) {
    val ctx = LocalContext.current
    val dao = remember { AppDatabase.get(ctx).dao() }
    val scope = rememberCoroutineScope()

    var loaded by remember { mutableStateOf(profileId == 0L) }
    // SYNC-20261111-218 B6: Profil, Typwahl, Zahlenfelder und Vergleichsstand überstehen eine Konfigurationsänderung
    val pState = rememberSaveable(stateSaver = ProfileSaver.saver) { mutableStateOf(Profile(name = str(R.string.profile_default_photos))) }
    var p by pState
    var password by remember { mutableStateOf("") }
    var pwUnreadable by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testFailed by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testDetail by remember { mutableStateOf<String?>(null) }
    // -146 Teil B: Verschlüsselungszeile des Verbindungstests, Hilfeknopf und Signal zum Aufklappen der Karte
    var encLine by remember { mutableStateOf<String?>(null) }
    var encHelp by remember { mutableStateOf(false) }
    var encOpenSignal by remember { mutableStateOf(0) }
    // SYNC-20261115-352: Herabsetzen von «Erforderlich» braucht eine Bestätigung; Info-Zeile «automatisch umgestellt» bis «OK»
    var lowerEncTo by remember { mutableStateOf<SmbEncryption?>(null) }
    var autoInfoTick by remember { mutableStateOf(0) }
    var gphotosTipGone by remember { mutableStateOf(false) }
    // PC-Erkennung: zuletzt "anderer PC" gemeldet? Rückfrage zum Neuvertrauen
    var pcChanged by remember { mutableStateOf(false) }
    /** SYNC-20261127-649: Verbindung in Ordnung, aber ohne Schreibrecht (Warnfarbe; Speichern bleibt möglich) */
    var testNoWrite by remember { mutableStateOf(false) }
    var trustAsk by remember { mutableStateOf<TrustAsk?>(null) }
    var hostAsk by remember { mutableStateOf<HostAsk?>(null) }
    var pcSearch by remember { mutableStateOf<String?>(null) }
    // SYNC-20261126-589 B3: Hinweis unter dem Pfadfeld nach der Wahl eines Treffers, bis ein Verbindungstest läuft oder der Pfad von Hand geändert wird
    var pickedHint by rememberSaveable { mutableStateOf(false) }
    var confirmedHost by remember { mutableStateOf<String?>(null) }
    var folderError by remember { mutableStateOf<String?>(null) }
    // V1: Bestätigung bei Änderung von Richtung / «Löschungen übernehmen» (bestehendes Ordner-Profil)
    var changeAsk by remember { mutableStateOf<ChangeAsk?>(null) }
    var confirmedChange by remember { mutableStateOf<String?>(null) }
    // Assistent (0.5.0): aktueller Schritt; «Hinweis fehlt» nach einem blockierten «Weiter» (-120: auch bei ungültigem Zahlenfeld)
    var step by rememberSaveable { mutableStateOf(Step.NAME) }
    var showMissing by remember { mutableStateOf(false) }
    // SYNC-20261112-252 P4: Speichern ohne WLAN-Namen blockiert: Hinweis fest über «Speichern» statt eines Toasts, der die Schaltfläche überdeckt
    // SYNC-20261111-235: Namen der anderen Profile (Einmaligkeit); Fehlertext erst nach «Weiter»/«Speichern»
    var otherNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var showNameError by remember { mutableStateOf(false) }
    LaunchedEffect(profileId) {
        // Ein zum Löschen vorgemerktes Profil (Rückgängig-Frist, bis 15 s) zählt nicht: sein Name ist sofort wieder frei (SYNC-20261112-252)
        otherNames = withContext(Dispatchers.IO) {
            val gone = PendingProfileDelete.hiddenIds()
            dao.profiles().filter { it.id != profileId && it.id !in gone }.map { it.name }
        }
    }
    // Android-Systemdialog zur Ordnerauswahl. Die Auswahl wird in einen MediaStore-Pfad
    // umgerechnet (z. B. "DCIM/Camera/"); gelesen wird weiterhin schnell über den MediaStore.
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val rel = treeUriToRelativePath(uri)
        if (rel == null) {
            // P3: Grund dauerhaft unter der Karte statt nur als flüchtiger Hinweis
            folderError = str(treeUriProblem(uri))
            Toast.makeText(ctx, folderError, Toast.LENGTH_LONG).show()
        } else {
            folderError = null
            p = p.copy(sourceFolders = Profile.joinLines(p.folders() + rel))
        }
    }
    // Ordner-Spiegelung: Handy-Ordner mit dauerhafter Lese-/Schreibberechtigung (für alle Dateitypen)
    val treePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, LocalTree.FLAGS)
            p = p.copy(localTreeUri = uri.toString())
        } catch (e: SecurityException) {
            Toast.makeText(ctx, str(R.string.profile_no_persistent_access), Toast.LENGTH_LONG).show()
        }
    }
    /** Neues Profil: zuerst Typ wählen (Assistent) */
    var typeChosen by rememberSaveable { mutableStateOf(profileId != 0L) }
    var showRemotePicker by remember { mutableStateOf(false) }
    val trashState = rememberSaveable { mutableStateOf("") }
    var trashText by trashState
    var guardText by rememberSaveable { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmFullVerify by remember { mutableStateOf(false) }
    var showCredentialPicker by remember { mutableStateOf(false) }
    var overlap by remember { mutableStateOf<ProfileOverlap.Hit?>(null) }
    // Ordnerwechsel (0.4.1): Stichprobe läuft / passt nicht
    var checkingFolder by remember { mutableStateOf(false) }
    var folderWarning by remember { mutableStateOf<FolderWarning?>(null) }
    // Stand beim Öffnen -> ungespeicherte Änderungen erkennen (0.3.1)
    var baseline by rememberSaveable(stateSaver = ProfileSaver.nullableSaver) { mutableStateOf<Profile?>(null) }
    var basePassword by remember { mutableStateOf("") }
    var askLeave by remember { mutableStateOf(false) }
    /** Gerade neu angelegtes Profil -> Dialog "Wie weiter?" */
    var createdId by remember { mutableStateOf<Long?>(null) }
    var chargeWarnFor by remember { mutableStateOf<Long?>(null) }
    // Berechtigungen bei Bedarf (0.11.0): nach dem Erteilen neu lesen (onResume)
    val permTick = rememberResumeTick()
    val perms = remember(permTick) { PermStatus.read(ctx) }
    // Andere Profile mit Zugangsdaten -> zum Übernehmen anbieten
    val allProfiles by remember { dao.profilesFlow() }.collectAsState(initial = emptyList())
    // Nicht lesbare Passwörter (Schlüssel weg/ungültig) werden nicht als Quelle mit leerem Passwort angeboten
    val credentialSources = allProfiles.filter { it.id != profileId && it.smbUser.isNotBlank() }
    val credentialPasswords = remember(credentialSources) {
        credentialSources.associate { it.id to CredentialCrypto.decryptResult(it.smbPasswordEnc) }
    }
    val readableCredentialSources = credentialSources.filter { credentialPasswords[it.id] is DecryptResult.Ok }

    // Ordnerstruktur der Fotos (SYNC-20261109-085): gesperrt nach dem ersten Sync (aus der DB) oder während eines Laufs
    val wm = remember { androidx.work.WorkManager.getInstance(ctx) }
    val syncRunning by remember {
        kotlinx.coroutines.flow.combine(SyncScheduler.ALL_SYNC_WORK.map { wm.getWorkInfosForUniqueWorkFlow(it) }) { arr ->
            arr.any { list -> list.any { it.state == androidx.work.WorkInfo.State.RUNNING } }
        }
    }.collectAsState(initial = false)
    var layoutLocked by remember { mutableStateOf(false) }
    LaunchedEffect(profileId, syncRunning) {
        if (profileId != 0L) layoutLocked = withContext(Dispatchers.IO) { dao.layoutLocked(profileId) }
    }
    val layoutEditable = ProfileWizard.layoutEditable(p, layoutLocked, syncRunning)
    // Gleiches Ziel wie ein anderes Fotoprofil: dessen Struktur übernehmen (Hinweis; Abweichung wird beim Speichern blockiert)
    val layoutOwner = ProfileWizard.layoutOwner(p, allProfiles)
    // Eigene Wahl getrennt merken (nur Auswahl in der Zeile "Ordnerstruktur" bzw. gespeicherter Wert); die Vorlage des
    // Eigentümers überschreibt sie nur in der Anzeige und geht bei Zieländerung wieder verloren (SYNC-20261109-089)
    // rememberSaveable (SYNC-20261120-467): bei Sprach-, Theme- und Schriftwechsel (Activity-Neustart) bleibt die Wahl erhalten;
    // sonst fiele effectiveLayout auf V1 zurück und überschriebe p.folderLayout
    var ownLayout by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.Saver<com.sync2pc.app.data.FolderLayout?, String>(
        save = { it?.code ?: "" },
        restore = { com.sync2pc.app.data.FolderLayout.parse(it.ifEmpty { null }) },
    )) { mutableStateOf<com.sync2pc.app.data.FolderLayout?>(null) }
    // Heimatland (SYNC-20261120-481, UX -480 §5): global; noch nicht festgelegt -> Pflichtauswahl bei Struktur mit Land. Die Wahl wird erst
    // beim Speichern des Profils global geschrieben (ohne Dialog). homePick = String (kein State-Objekt, vgl. Fehler 0.21.1) und bleibt
    // über Konfigurationswechsel erhalten; "?" = nichts gewählt, "" = «Kein Heimatland», sonst Ländercode
    val homeSettings = remember { com.sync2pc.app.data.GlobalSettings(ctx) }
    var homeStored by remember { mutableStateOf(homeSettings.homeCountryIso) }
    var homePick by rememberSaveable { mutableStateOf(HOME_NOT_PICKED) }
    var homeScrollTick by remember { mutableStateOf(0) }
    val geoAvailable by produceState(true) {
        value = withContext(Dispatchers.IO) { com.sync2pc.app.geo.CountryLookup.get(ctx).isAvailable }
    }
    val homeIso: String? = homeStored ?: homePick.takeIf { it != HOME_NOT_PICKED }
    fun homeNeeded(): Boolean = ProfileWizard.homeCountryNeeded(p, homeStored, homePick != HOME_NOT_PICKED, geoAvailable)
    // SYNC-20261115-354: Standort in Fotos erst bei der Wahl der Länderordner (Erklärung vor dem Systemdialog)
    var askLocationFor by remember { mutableStateOf<com.sync2pc.app.data.FolderLayout?>(null) }
    var locationAskedPending by remember { mutableStateOf<com.sync2pc.app.data.FolderLayout?>(null) }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val layout = locationAskedPending; locationAskedPending = null
        // Abgelehnt: die Wahl wird nicht übernommen (der Schalter bleibt aus); erteilt: Länderordner übernehmen
        if (layout != null && res[android.Manifest.permission.ACCESS_MEDIA_LOCATION] == true) {
            ownLayout = layout; p = p.copy(folderLayout = layout.code)
        }
    }
    fun requestLocation(layout: com.sync2pc.app.data.FolderLayout?) {
        locationAskedPending = layout
        val need = (if (PermStatus.read(ctx).media) emptyList() else PermStatus.mediaPermissions.toList()) +
            android.Manifest.permission.ACCESS_MEDIA_LOCATION
        locationLauncher.launch(need.toTypedArray())
    }
    val effectiveLayout = ProfileWizard.effectiveLayout(ownLayout, layoutOwner?.layout(), layoutEditable, p.layout())
    LaunchedEffect(effectiveLayout) {
        if (effectiveLayout.code != p.folderLayout) p = p.copy(folderLayout = effectiveLayout.code)
    }
    // SYNC-20261125-583: gleiches Ziel wie ein anderes Fotoprofil: auch dessen Zusatzschalter übernehmen (Abweichung würde beim Speichern blockiert)
    LaunchedEffect(layoutOwner?.id, layoutEditable) {
        val o = layoutOwner
        if (o != null && layoutEditable && (p.splitByType != o.splitByType || p.splitBySource != o.splitBySource))
            p = p.copy(splitByType = o.splitByType, splitBySource = o.splitBySource)
    }

    LaunchedEffect(profileId) {
        if (profileId != 0L) {
            withContext(Dispatchers.IO) {
                dao.profile(profileId)?.let { loadedProfile ->
                    // 0.11.0: alter Unterordner wird Teil des Freigabe-Pfads (gleiches Ziel, nur ein Feld)
                    val it = if (loadedProfile.remoteSubfolder.isBlank()) loadedProfile else loadedProfile.copy(
                        smbPath = loadedProfile.smbPath.trimEnd('\\', '/') + "\\" + loadedProfile.remoteSubfolder.trim('\\', '/'),
                        remoteSubfolder = "",
                    )
                    ownLayout = it.layout()
                    p = it
                    // SYNC-20261115-377: unlesbares Passwort nicht still zu «leer» machen (sonst Anmeldung mit leerem Passwort)
                    val pwResult = CredentialCrypto.decryptResult(it.smbPasswordEnc)
                    pwUnreadable = pwResult !is DecryptResult.Ok
                    password = (pwResult as? DecryptResult.Ok)?.plain.orEmpty()
                    baseline = it
                    basePassword = password
                    trashText = it.trashRetentionDays.toString()
                    guardText = it.massDeletePercent.toString()
                }
            }
            loaded = true
        }
    }

    /** Seit 0.19.0 (SYNC-20261115-351) gibt es nur noch die Erkennung per PC-Kennung (kein WLAN-Name mehr) */
    fun pcModeNow(): PcCheckMode = PcCheckMode.GUID

    /** Was fehlt im Schritt noch? ([ProfileWizard.missing]) */
    fun missingFor(s: Step): String? = ProfileWizard.missing(p, s, homeNeeded())

    fun withPassword(): Profile =p.copy(
        smbPasswordEnc = PasswordKeep.encFor(p.smbPasswordEnc, pwUnreadable, password) { CredentialCrypto.encrypt(it) },
        pcCheck = pcModeNow().name,
    )

    /**
     * Rückfrage, bevor dem neuen PC vertraut wird (blockiert den IO-Thread, bis der Benutzer antwortet; ohne Antwort = nicht
     * vertrauen). [loginSent]: Die Anmeldung ging schon an diesen PC, der Dialog sagt das (SYNC-20261127-659).
     */
    fun askTrust(host: String, loginSent: Boolean): Boolean {
        val answer = java.util.concurrent.CompletableFuture<Boolean>()
        trustAsk = TrustAsk(host, loginSent, answer)
        return try { answer.get(45, java.util.concurrent.TimeUnit.SECONDS) } catch (e: Exception) { false } finally { trustAsk = null }
    }

    /**
     * Hostwechsel bei bestehendem Profil (GUID/BOTH): vor jedem Senden von Zugangsdaten an den neuen Host fragen (-079).
     * Ohne Bestätigung wird [action] nicht ausgeführt (keine Anmeldung, nichts gespeichert).
     */
    fun confirmHost(action: () -> Unit) {
        val oldHost = baseline?.let { SmbTarget.hostOf(it.smbPath) }
        val newHost = SmbTarget.hostOf(p.smbPath).orEmpty()
        if (PcEditorRules.needsHostConfirm(p.id != 0L && baseline != null, pcModeNow(), oldHost, newHost, confirmedHost))
            hostAsk = HostAsk(oldHost.orEmpty(), newHost, action)
        else action()
    }

    fun runTestNow() {
        // P2: Eingabe zuerst prüfen, keine rohe Ausnahme zeigen
        if (SmbTarget.hostOf(p.smbPath) == null) {
            testResult = "✗ " + str(R.string.profile_test_need_path, "\\\\192.168.1.20"); testFailed = true; testDetail = null
            return
        }
        pickedHint = false
        testing = true; testResult = null; testFailed = false; testDetail = null; pcChanged = false; encLine = null; encHelp = false; testNoWrite = false
        scope.launch {
            val prof = withPassword()
            withContext(Dispatchers.IO) {
                try {
                    // Der Test lernt als einziger Weg neben dem Speichern die PC-Kennung
                    val r = SmbSession.testDetailed(prof) { host, _, _, loginSent -> askTrust(host, loginSent) }
                    testNoWrite = r.noWritePermission
                    testResult = (if (r.noWritePermission) "" else "✓ ") + r.message
                    // Kontakt mit bestätigter PC-Kennung: aktuelles WLAN als bekanntes Netz merken (SYNC-20261115-351)
                    if (prof.id != 0L) com.sync2pc.app.sync.KnownNetStore.confirmContact(ctx, prof.id, WifiHelper.currentNetFingerprint(ctx))
                    // Zeile zur Verschlüsselung: Symbol plus Text, die SMB-Version steht immer in Klammern
                    when {
                        r.encrypted -> encLine = str(R.string.enc_test_ok, r.dialect)
                        r.setting == SmbEncryption.OFF -> encLine = str(R.string.enc_test_off)
                        else -> { encLine = str(R.string.enc_test_warn, r.dialect); encHelp = true }
                    }
                    // Gelernte/übernommene Kennung in die Ansicht holen (übrige Eingaben bleiben unangetastet)
                    if (prof.id != 0L) dao.profile(prof.id)?.let { db ->
                        p = p.copy(pcGuid = db.pcGuid, pcGuidHost = db.pcGuidHost, pcName = db.pcName, pcDnsName = db.pcDnsName)
                        baseline = baseline?.copy(pcGuid = db.pcGuid, pcGuidHost = db.pcGuidHost, pcName = db.pcName, pcDnsName = db.pcDnsName)
                    }
                } catch (e: Exception) {
                    if (e is PcIdentityException && e.decision == PcDecision.CHANGED) pcChanged = true
                    if (e is com.sync2pc.app.smb.SmbEncryptionUnavailableException) {
                        // Erforderlich, aber der PC kann nicht verschlüsseln: keine Anmeldedaten gesendet; Karte klappt auf
                        testResult = str(R.string.enc_test_required_fail); testFailed = true
                        testDetail = com.sync2pc.app.sync.shortError(e); encHelp = true; encOpenSignal++
                        testing = false
                        return@withContext
                    }
                    // 0.11.0: verständlich, technischer Text aufklappbar
                    testResult = "✗ " + (if (e is IllegalArgumentException) str(R.string.profile_test_bad_input)
                        else com.sync2pc.app.sync.userError(e)); testFailed = true
                    testDetail = com.sync2pc.app.sync.shortError(e)
                }
            }
            testing = false
        }
    }

    fun saveNow(force: Boolean, folderChoice: FolderChoice?) {
        scope.launch {
            // Leer- und Steuerzeichen am Rand des Namens entfernen (sonst "(Fotos )" im Verlauf); verifyUpload spiegelt die Stufe
            // SYNC-20261122-556: ein gespeicherter Altwert «Aus» (0) wird hier durch die wirksame Stufe ersetzt
            val toSave = withPassword().let {
                it.copy(name = ProfileNames.normalize(it.name), verifyUpload = it.mustVerify(),
                    verifyLevel = if (VerifyLevel.of(it.verifyLevel) == VerifyLevel.OFF) it.verify().code else it.verifyLevel)
            }
            // SYNC-20261111-235: Name einmalig (Stand aus der Datenbank, nicht aus dem Editor); bestehende Doppelnamen nur melden
            val nameVerdict = withContext(Dispatchers.IO) {
                val gone = PendingProfileDelete.hiddenIds() // vorgemerktes Löschen: Name frei
                val names = dao.profiles().filter { it.id != toSave.id && it.id !in gone }.map { it.name }
                otherNames = names
                ProfileNames.verdict(toSave.name, if (toSave.id == 0L) null else baseline?.name, names)
            }
            if (nameVerdict == ProfileNames.Verdict.TAKEN || nameVerdict == ProfileNames.Verdict.EMPTY) {
                showNameError = true
                if (profileId == 0L) { showMissing = nameVerdict == ProfileNames.Verdict.EMPTY; step = Step.NAME }
                return@launch
            }
            // Doppelte Profile verhindern bzw. bei Überschneidung warnen
            val hit = withContext(Dispatchers.IO) {
                val cache = HashMap<String, String?>()
                ProfileOverlap.check(toSave, dao.profiles()) { uri -> cache.getOrPut(uri) { LocalTree.canonical(ctx, uri) } }
            }
            if (hit != null && (hit.kind != ProfileOverlap.Kind.PARTIAL || !force)) {
                overlap = hit
                return@launch
            }
            val isNew = toSave.id == 0L
            // Ordner-Profil mit gewechseltem Ordner (0.4.1): Stichprobe, ob der neue Ordner zum Sync-Stand passt
            val base = baseline
            val changedSides: Set<Side> = if (isNew || base == null || toSave.type() != ProfileType.MIRROR) emptySet() else buildSet {
                if (toSave.localTreeUri != base.localTreeUri) add(Side.LOCAL)
                if (ProfileOverlap.target(toSave) != ProfileOverlap.target(base)) add(Side.REMOTE)
            }
            var checked = false
            if (changedSides.isNotEmpty() && folderChoice == null) {
                checkingFolder = true
                val result = FolderCheck.check(ctx, toSave, changedSides)
                checkingFolder = false
                when (result) {
                    FolderCheck.Result.MISMATCH -> { folderWarning = FolderWarning(changedSides, force); return@launch }
                    FolderCheck.Result.OK -> checked = true
                    FolderCheck.Result.UNAVAILABLE -> {} // prüft der nächste Lauf
                }
            }
            if (folderChoice == FolderChoice.ACCEPT) checked = true
            val savedId = withContext(Dispatchers.IO) {
                // Gelernte Kennung stammt immer aus der Datenbank (der Editor kann veraltet sein) und gilt nur für den
                // aktuellen Host; bei Hostwechsel wird sie verworfen (nie eine Kennung eines anderen PCs behalten)
                val db = if (isNew) null else dao.profile(toSave.id)
                val host = SmbTarget.hostOf(toSave.smbPath)?.let { com.sync2pc.app.sync.PcIdentity.normalizeHost(it) }.orEmpty()
                // V7: eine bei WIFI still gelernte Kennung wird nie zu Vertrauen (Modus in der Datenbank WIFI, neu GUID/BOTH)
                val keep = PcEditorRules.keepStoredOnSave(db?.pcMode(), toSave.pcMode(), db?.pcGuidHost, host)
                // B11a (-338): Hat der Benutzer die Verschlüsselungsstufe nicht angefasst, gilt die aktuelle aus der Datenbank (die
                // automatische Umstellung auf «Erforderlich» wird nie still rückgängig gemacht); eine bewusste Änderung ist endgültig
                val lvl = com.sync2pc.app.smb.EncryptionAuto.levelOnSave(base?.encryption(), toSave.encryption(), db?.encryption())
                val finalProfile = toSave.copy(
                    pcGuid = if (keep) db!!.pcGuid else "", pcGuidHost = if (keep) db!!.pcGuidHost else "", smbEncryption = lvl.level.name,
                    pcName = if (keep) db!!.pcName else "", pcDnsName = if (keep) db!!.pcDnsName else "",
                )
                // Heimatland (SYNC-20261120-481): gewählte Angabe global festlegen, VOR dem Profil (ein automatischer Lauf soll es schon kennen)
                if (homeStored == null && homePick != HOME_NOT_PICKED) {
                    homeSettings.homeCountryIso = homePick
                    homeStored = homeSettings.homeCountryIso
                }
                val id = if (isNew) dao.insertProfile(finalProfile) else { dao.updateProfile(finalProfile); toSave.id }
                // SYNC-20261120-517: gespeicherte Zugangsdaten bzw. Ziel heben die Pause nach einer Fehlanmeldung für diesen PC und dieses Konto auf
                SmbSession.loginPause?.clear(com.sync2pc.app.sync.LoginPauseRule.keyOf(finalProfile))
                if (lvl.userChose) com.sync2pc.app.smb.EncryptionAuto.setUserChose(ctx, id)
                if (changedSides.isNotEmpty()) MirrorGuard.afterFolderChange(
                    ctx, id, changedSides, resetState = folderChoice == FolderChoice.RESET, checked = checked,
                )
                // SYNC-20261126-639/-644: Fotoprofil mit neuem Ziel: die offene Frage «Anderes Laufwerk» bzw. «PC-Ordner nicht
                // gefunden» gilt nicht mehr (wie beim Ordnerwechsel der Ordner-Profile); der nächste Zugriff prüft das neue Ziel
                if (!isNew && base != null && toSave.type() != ProfileType.MIRROR &&
                    VolumeStamp.fingerprint(toSave.smbPath, toSave.remoteSubfolder) !=
                    VolumeStamp.fingerprint(base.smbPath, base.remoteSubfolder)
                ) GuardStore(ctx).let { g ->
                    if (g.get(id)?.kind == GuardKind.VOLUME_CHANGED || g.get(id)?.kind == GuardKind.REMOTE_MISSING) g.clear(id)
                    g.clearEmptyTarget(id) // eine frühere Antwort «Ordner ist richtig» gilt nach einem Zielwechsel nie wieder
                }
                // Neues Profil: erst nach dem ersten manuellen Start automatisch (VOR setupAll, sonst startet
                // der WLAN-Auslöser sofort einen Sync)
                if (isNew) com.sync2pc.app.data.GlobalSettings(ctx).setAwaitingFirstStart(id, true, createdHere = true)
                SyncScheduler.updateRemotePoll(ctx, dao.profiles())
                id
            }
            SyncScheduler.setupAll(ctx)
            // PC-Kennung nach dem Speichern lernen (V5): app-weit, nach dem DB-Schreiben; Speichern gelingt unabhängig vom Ergebnis
            com.sync2pc.app.sync.PcLearner.learnAfterSave(ctx, savedId)
            Toast.makeText(ctx, str(R.string.profile_saved_toast), Toast.LENGTH_SHORT).show()
            if (isNew) {
                // Stand gilt jetzt als gespeichert (keine Nachfrage beim Verlassen)
                p = toSave.copy(id = savedId); baseline = p; basePassword = password
                createdId = savedId
            } else onBack()
        }
    }

    /**
     * Speichern. [force] = Überschneidung bestätigt. [folderChoice] = Antwort auf "Ist das wirklich der richtige
     * Ordner?" (null = Stichprobe noch nicht gemacht).
     */
    fun save(force: Boolean = false, folderChoice: FolderChoice? = null) {
        // SYNC-20261111-218 B7: nie mit fehlender Pflichtangabe eines früheren Schritts speichern (z. B. «kein Handy-Ordner»);
        // der Assistent springt zum ersten unvollständigen Schritt und zeigt den Hinweis
        if (profileId == 0L) ProfileWizard.steps(p).firstOrNull { missingFor(it) != null }?.let { bad ->
            step = bad; showMissing = true
            if (bad == Step.TARGET && homeNeeded()) homeScrollTick++
            return
        }
        // SYNC-20261111-235: Name leer oder von einem anderen Profil belegt: vor allen Rückfragen stoppen (saveNow prüft nochmals gegen die Datenbank)
        ProfileNames.verdict(p.name, if (profileId == 0L) null else baseline?.name, otherNames).let { v ->
            if (v == ProfileNames.Verdict.TAKEN || v == ProfileNames.Verdict.EMPTY) {
                showNameError = true
                if (profileId == 0L) { showMissing = v == ProfileNames.Verdict.EMPTY; step = Step.NAME }
                else Toast.makeText(ctx, str(if (v == ProfileNames.Verdict.EMPTY) R.string.wizard_missing_name else R.string.profile_name_taken), Toast.LENGTH_LONG).show()
                return
            }
        }
        // SYNC-20261115-384: auch in der Profilbearbeitung nie ein Fotos-Profil ohne Fotos und Videos speichern
        if (profileId != 0L && p.type() == ProfileType.PHOTOS && !p.includeImages && !p.includeVideos) {
            Toast.makeText(ctx, str(R.string.wizard_missing_media), Toast.LENGTH_LONG).show()
            return
        }
        // P7/P8: nie mit leerem oder ungültigem Zahlenfeld speichern (sonst stiller Zwischenwert)
        val badStep = ProfileWizard.firstInvalidNumberStep(p, trashText, guardText)
        if (badStep != null) {
            // -120: im Assistenten zum ersten fehlerhaften Schritt zurückspringen, damit der Fehlertext sichtbar ist
            if (profileId == 0L) { showMissing = false; step = badStep }
            Toast.makeText(ctx, str(R.string.profile_number_blocked), Toast.LENGTH_LONG).show()
            return
        }
        // P9: ungültiges Filtermuster nicht speichern
        (FileFilter.unbalancedPattern(p.includePatterns) ?: FileFilter.unbalancedPattern(p.excludePatterns))?.let { bad ->
            Toast.makeText(ctx, str(R.string.profile_filter_bad, bad), Toast.LENGTH_LONG).show()
            return
        }
        // V1: Bestätigung vor dem Speichern, einmal je Änderung (auch bei späterem Wiederaufruf nach anderen Dialogen)
        val sig = "${p.direction}|${p.propagateDeletes}"
        val text = ChangeConfirm.text(baseline, p, MirrorEngine.TRASH_DIR)
        if (text != null && confirmedChange != sig) { changeAsk = ChangeAsk(text, sig, force, folderChoice); return }
        confirmHost { saveNow(force, folderChoice) }
    }

    // Ungespeicherte Änderungen? Dann beim Verlassen nachfragen (Zurück-Pfeil, Zurück-Geste, "Abbrechen")
    val dirty = typeChosen && baseline != null && (p != baseline || password != basePassword)
    fun leave() { if (dirty) askLeave = true else onBack() }
    BackHandler(enabled = dirty) { askLeave = true }

    // Profil-Assistent (0.5.0): neues Profil Schritt für Schritt
    val wizard = profileId == 0L
    val steps = ProfileWizard.steps(p)
    val stepIndex = steps.indexOf(step).coerceAtLeast(0)
    // Zurück-Geste im Assistenten: einen Schritt zurück (später registriert -> hat Vorrang)
    BackHandler(enabled = wizard && typeChosen && stepIndex > 0) { showMissing = false; step = steps[stepIndex - 1] }

    val trashName = MirrorEngine.TRASH_DIR
    // Fenstername der Navigations-Kennungen (SYNC-20261126-608)
    val navWindow = if (!wizard) "profil" else if (loaded && !typeChosen) "assistent_typ" else "assistent"

    // Anderer PC unter demselben Server: Rückfrage VOR dem Senden der Zugangsdaten (nur "Verbindung testen")
    trustAsk?.let { ask ->
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { ask.answer.complete(false) },
            title = { Text(str(R.string.profile_pc_trust_title), modifier = Modifier.testTag("nav_profil_pc_vertrauen_titel")) },
            text = { DialogScroll { Text(str(if (ask.loginSent) R.string.profile_pc_trust_body_sent else R.string.profile_pc_trust_body, ask.host)) } },
            confirmButton = { TextButton(onClick = { ask.answer.complete(true) }, modifier = Modifier.testTag("nav_profil_pc_vertrauen_bestaetigen")) { Text(str(R.string.profile_pc_trust_yes)) } },
            dismissButton = { TextButton(onClick = { ask.answer.complete(false) }, modifier = Modifier.testTag("nav_profil_pc_vertrauen_abbrechen")) { Text(str(R.string.profile_pc_trust_no)) } },
        )
    }

    // SYNC-20261125-580: PC-Suche im Heimnetz ("find") bzw. «PC neu suchen» nach IP-Wechsel ("again"); beides nur auf Antippen
    pcSearch?.let { mode ->
        val savedHost = baseline?.let { SmbTarget.hostOf(it.smbPath) }.orEmpty()
        val savedGuid = if (mode == "again") baseline?.let { com.sync2pc.app.sync.PcIdentity.storedFor(it.pcGuid, it.pcGuidHost, savedHost) } else null
        PcSearchDialog(
            savedGuid = savedGuid, savedHost = savedHost,
            savedNames = if (savedGuid == null) null else baseline?.let { com.sync2pc.app.sync.PcNames.of(it.pcName, it.pcDnsName) },
            onPick = { host ->
                // Nur die Adresse übernehmen; Benutzername, Passwort und «Verbindung testen» laufen wie bisher (Kennung wird dort gelernt)
                p = p.copy(smbPath = if (p.smbPath.isBlank()) "\\\\$host" else com.sync2pc.app.sync.PcMove.replaceHost(p.smbPath, host))
                testResult = null; testDetail = null; pcSearch = null; pickedHint = true
            },
            onMove = { old, new ->
                pcSearch = null
                scope.launch {
                    val changes = applyPcMove(ctx, dao, old, savedGuid.orEmpty(), new)
                    val newHostNorm = com.sync2pc.app.sync.PcIdentity.normalizeHost(new)
                    // nur anzeigen, was in der Datenbank wirklich geändert wurde
                    if (changes.none { it.before.id == p.id }) return@launch
                    p = p.copy(smbPath = com.sync2pc.app.sync.PcMove.replaceHost(p.smbPath, new), pcGuidHost = newHostNorm)
                    baseline = baseline?.copy(smbPath = com.sync2pc.app.sync.PcMove.replaceHost(baseline!!.smbPath, new), pcGuidHost = newHostNorm)
                    testResult = null; testDetail = null
                    android.widget.Toast.makeText(ctx, str(R.string.pcsearch_again_done, new), android.widget.Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { pcSearch = null },
        )
    }

    // Hostwechsel bei bestehendem Profil: Rückfrage VOR dem Senden der Zugangsdaten (-079)
    hostAsk?.let { ask ->
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { hostAsk = null },
            title = { Text(str(R.string.profile_host_change_title), modifier = Modifier.testTag("nav_profil_hostwechsel_titel")) },
            text = { DialogScroll { Text(str(R.string.profile_host_change_body, ask.oldHost, ask.newHost)) } },
            confirmButton = { TextButton(onClick = { confirmedHost = ask.newHost; hostAsk = null; ask.action() }, modifier = Modifier.testTag("nav_profil_hostwechsel_bestaetigen")) { Text(str(R.string.profile_host_change_yes)) } },
            dismissButton = { TextButton(onClick = { hostAsk = null }, modifier = Modifier.testTag("nav_profil_hostwechsel_abbrechen")) { Text(str(R.string.common_cancel)) } },
        )
    }

    ScreenScaffold(
        title = str(if (profileId == 0L) R.string.profile_title_new else R.string.profile_title_edit),
        nav = navWindow,
        onBack = { if (wizard && typeChosen && stepIndex > 0) { showMissing = false; step = steps[stepIndex - 1] } else leave() },
        actions = {
            // Im Assistenten erst ab den optionalen Schritten speichern (vorher fehlen Pflichtangaben)
            if (loaded && typeChosen && (!wizard || step.optional)) IconButton(onClick = { save() }, enabled = p.name.isNotBlank(), modifier = Modifier.testTag("nav_${navWindow}_haken")) {
                Icon(Icons.Filled.Check, str(R.string.common_save))
            }
            // Löschen liegt seit 0.9.0 unten unter "Wartung" (nicht mehr direkt neben Speichern)
        },
        // Beim Bearbeiten: Speichern/Abbrechen fest unten (0.9.0), statt mitten auf der langen Seite
        bottomBar = {
            if (loaded && typeChosen && !wizard) Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { leave() }, modifier = Modifier.testTag("nav_profil_abbrechen").weight(1f)) { Text(str(R.string.common_cancel)) }
                        Button(onClick = { save() }, enabled = p.name.isNotBlank(), modifier = Modifier.testTag("nav_profil_speichern").weight(1f)) {
                            Text(str(R.string.common_save))
                        }
                    }
                }
            }
        },
    ) { pad ->
        if (!loaded) {
            Row(Modifier.fillMaxSize().padding(pad), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
            return@ScreenScaffold
        }
        if (!typeChosen) {
            ProfileTypeChooser(Modifier.padding(pad)) { type ->
                p = p.copy(
                    profileType = type.name,
                    name = str(if (type == ProfileType.MIRROR) R.string.profile_default_folder else R.string.profile_default_photos),
                    direction = if (type == ProfileType.MIRROR) SyncDirection.BOTH.name else SyncDirection.UPLOAD.name,
                )
                trashText = p.trashRetentionDays.toString()
                guardText = p.massDeletePercent.toString()
                baseline = p
                basePassword = password
                typeChosen = true
            }
            return@ScreenScaffold
        }
        val isMirror = p.type() == ProfileType.MIRROR
        // Assistent (0.5.0): nur der aktuelle Schritt; beim Bearbeiten alle Karten in derselben Reihenfolge
        fun show(s: Step) = !wizard || step == s
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (wizard) item {
                Column {
                    LinearProgressIndicator(
                        progress = { (stepIndex + 1f) / steps.size }, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        str(if (step.optional) R.string.profile_step_optional else R.string.profile_step,
                            stepIndex + 1, steps.size, step.title),
                        style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("nav_assistent_schritt_${step.name.lowercase()}").padding(top = 8.dp),
                    )
                    Text(stepIntro(step, isMirror), style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 4.dp))
                }
            }

            // SYNC-20261115-352: Meldung «Verschlüsselung nicht verfügbar» und einmalige Info «automatisch umgestellt»
            if (!wizard && profileId != 0L) {
                if (com.sync2pc.app.smb.EncryptionAuto.isRejected(ctx, p)) item(key = "enc-rejected") { EncRejectedBanner() }
                if (autoInfoTick >= 0 && com.sync2pc.app.smb.EncryptionAuto.autoInfoPending(ctx, profileId)) item(key = "enc-autoinfo") {
                    EncAutoInfoCard {
                        com.sync2pc.app.smb.EncryptionAuto.setAutoInfo(ctx, profileId, false); autoInfoTick++
                    }
                }
            }

            if (show(Step.NAME)) item {
                // Im Assistenten ohne Überschrift und ohne "Profil aktiv" (ein neues Profil ist immer aktiv)
                SectionCard(if (wizard) null else str(R.string.profile_general)) {
                    // SYNC-20261111-235: bestehender Doppelname wird beim Bearbeiten immer gemeldet (nicht blockiert),
                    // ein neuer Doppelname erst nach «Weiter»/«Speichern» (dann gesperrt)
                    val nameVerdict = ProfileNames.verdict(p.name, if (wizard) null else baseline?.name, otherNames)
                    val nameNote = when {
                        nameVerdict == ProfileNames.Verdict.TAKEN && showNameError -> str(R.string.profile_name_taken)
                        nameVerdict == ProfileNames.Verdict.TAKEN_UNCHANGED -> str(R.string.profile_name_taken_existing)
                        else -> null
                    }
                    OutlinedTextField(p.name, { p = p.copy(name = it); showNameError = false }, label = { Text(str(R.string.profile_name)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        isError = nameNote != null, supportingText = nameNote?.let { { Text(it) } })
                    if (!wizard) SwitchRow(str(R.string.profile_active), p.enabled) { p = p.copy(enabled = it) }
                    Hint(str(if (isMirror) R.string.profile_type_mirror else R.string.profile_type_photos, p.type().label))
                }
            }

            if (isMirror && show(Step.SOURCE)) item {
                SectionCard(str(R.string.profile_local_folder)) {
                    val treeUri = p.localTreeUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                    if (treeUri == null) HintMore(str(R.string.profile_no_folder_yet))
                    else {
                        Text(LocalTree.label(ctx, treeUri))
                        if (!LocalTree.hasPermission(ctx, treeUri))
                            Text(str(R.string.profile_access_lost), color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedButton(onClick = { treePicker.launch(null) }) {
                        Text(str(if (treeUri == null) R.string.profile_choose_folder else R.string.profile_choose_other_folder))
                    }
                    HintMore(str(R.string.profile_local_folder_hint))
                }
            }

            if (!isMirror && show(Step.SOURCE)) item {
                SectionCard(str(R.string.profile_sources)) {
                    // Medienzugriff erst hier erfragen, wo er gebraucht wird (0.11.0)
                    PermissionRows(perms, showDone = false, needs = PermNeeds(media = true, base = false))
                    if (p.folders().isEmpty()) HintMore(str(R.string.profile_sources_empty))
                    p.folders().forEach { f ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(f, Modifier.weight(1f))
                            IconButton(onClick = { p = p.copy(sourceFolders = Profile.joinLines(p.folders() - f)) }) {
                                Icon(Icons.Filled.Close, str(R.string.profile_remove))
                            }
                        }
                    }
                    OutlinedButton(onClick = { folderPicker.launch(null) }) { Text(str(R.string.profile_add_folder)) }
                    folderError?.let { ErrorText(it) }
                    HintMore(str(R.string.profile_sources_hint))
                    // SYNC-20261126-589 E1/E2: Auffindbarkeit «getrennt ablegen»; bei gesperrter Struktur der Weg über ein weiteres Profil
                    HintMore(str(if (layoutLocked) R.string.profile_sources_separate_locked else R.string.profile_sources_separate))
                    SwitchRow(str(R.string.profile_subfolders), p.includeSubfolders,
                        subtitle = str(R.string.profile_subfolders_sub)) { p = p.copy(includeSubfolders = it) }
                    SwitchRow(str(R.string.profile_photos), p.includeImages) { p = p.copy(includeImages = it) }
                    SwitchRow(str(R.string.profile_videos), p.includeVideos) { p = p.copy(includeVideos = it) }
                    if (!p.includeImages && !p.includeVideos) ErrorText(str(R.string.wizard_missing_media))
                }
            }

            if (show(Step.TARGET)) item {
                SectionCard(str(R.string.profile_target)) {
                    // 0.10.0: ein Knopf statt eines Chips pro Profil; gleiche Zugangsdaten erscheinen nur einmal
                    if (readableCredentialSources.isNotEmpty()) OutlinedButton(onClick = { showCredentialPicker = true }) {
                        Text(str(R.string.profile_copy_credentials_button))
                    }
                    // SYNC-20261126-589 B1: ein Knopf über dem Pfadfeld. Ist «PC neu suchen» möglich (gespeichertes Profil mit IP-Adresse und
                    // gelernter Kennung), nur dieser, sonst «PC im Heimnetz suchen»; beides nur auf Antippen (SYNC-20261125-580)
                    val knownForSearch = p.id != 0L && baseline?.let { com.sync2pc.app.sync.PcMove.searchGuid(it) } != null
                    OutlinedButton(onClick = { pcSearch = if (knownForSearch) "again" else "find" }) {
                        Text(str(if (knownForSearch) R.string.pcsearch_again_button else R.string.pcsearch_button))
                    }
                    OutlinedTextField(
                        p.smbPath, { p = p.copy(smbPath = it); pickedHint = false },
                        label = { Text(str(R.string.profile_share_path)) },
                        placeholder = { Text("\\\\192.168.1.20\\" + str(R.string.profile_share_example)) },
                        isError = p.smbPath.isNotBlank() && SmbTarget.parse(p.smbPath) == null,
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    if (pickedHint) Text(str(R.string.pcsearch_picked_hint), style = MaterialTheme.typography.bodyMedium)
                    HintMore(str(R.string.profile_share_format))
                    // 0.11.0: kein eigenes Unterordner-Feld mehr; Freigabe und Ordner wählt man unten im PC-Browser
                    OutlinedTextField(p.smbUser, { p = p.copy(smbUser = it) }, label = { Text(str(R.string.profile_user)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        password, { password = it; pwUnreadable = false }, label = { Text(str(R.string.profile_password)) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(p.smbDomain, { p = p.copy(smbDomain = it) },
                        label = { Text(str(R.string.profile_domain)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    HintMore(str(R.string.profile_domain_hint))
                    // Freigabe und Ordner auf dem PC auswählen (0.11.0): braucht nur Server und Zugangsdaten
                    OutlinedButton(
                        enabled = SmbTarget.hostOf(p.smbPath) != null && p.smbUser.isNotBlank(),
                        onClick = { confirmHost { showRemotePicker = true } },
                    ) { Text(str(R.string.profile_pick_pc_folder)) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(enabled = !testing, onClick = { confirmHost { runTestNow() } }, modifier = Modifier.testTag("nav_profil_testen")) { Text(str(R.string.profile_test)) }
                        if (testing) CircularProgressIndicator(Modifier.padding(start = 12.dp))
                    }
                    testResult?.let { if (testFailed) ErrorText(it) else if (testNoWrite) NoWriteWarning(it) else Text(it) }
                    testDetail?.let { ErrorDetails(it) }
                    encLine?.let { Text(it) }
                    if (encHelp) TextButton(onClick = {
                        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(encryptionHelpUrl())))
                    }) { Text(str(R.string.enc_help)) }
                    // SYNC-20261115-353: aufklappbare Schritte zum Einschalten der Verschlüsselung
                    if (encHelp) EncMoreSteps()
                }
            }

            if (!isMirror && show(Step.TARGET)) item {
                FolderLayoutCard(
                    layout = p.layout(),
                    lockedText = when {
                        layoutLocked -> str(R.string.profile_layout_locked)
                        syncRunning -> str(R.string.profile_layout_running)
                        else -> null
                    },
                    adoptedFrom = layoutOwner?.takeIf { layoutEditable }?.name,
                    splitType = p.splitByType, splitSource = p.splitBySource,
                    exampleSource = p.folders().let { f -> f.firstOrNull()?.let { com.sync2pc.app.sync.ExtraFolders.sourceNames(f)[it] } },
                    onSplitType = { on -> p = p.copy(splitByType = on) },
                    onSplitSource = { on -> p = p.copy(splitBySource = on) },
                    homeIso = homeIso, homeEditable = homeStored == null,
                    homeError = wizard && showMissing && step == Step.TARGET && homeNeeded(), homeScrollTick = homeScrollTick,
                    onHomePick = { homePick = it },
                    // Bei gleichem Ziel gilt die Vorlage des Eigentümers: Auswahl gesperrt (Anzeige mit Hinweis)
                    pickable = layoutOwner == null || !layoutEditable,
                    onPick = { l ->
                        // Länderordner brauchen den Aufnahmeort: zuerst erklären, dann der Systemdialog; Strukturen ohne Land
                        // (Jahr\MM, Nur Jahr, Struktur beibehalten) und V1 fragen nicht (SYNC-20261117-454)
                        if (l.asksLocation && !PermStatus.read(ctx).mediaLocation) askLocationFor = l
                        else { ownLayout = l; p = p.copy(folderLayout = l.code) }
                    },
                )
            }

            // Entzogen oder nie erteilt: Zeile im Profil mit «Erteilen» (nicht in der Einrichtungskarte)
            if (!isMirror && show(Step.TARGET) && p.layout().asksLocation && !perms.mediaLocation) item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(str(R.string.loc_missing), color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = { askLocationFor = p.layout() }) { Text(str(R.string.loc_grant)) }
                }
            }

            if (show(Step.OPTIONS)) item {
                SectionCard(str(R.string.profile_pc_check)) {
                    HintMore(str(R.string.profile_pc_check_hint))
                    val host = SmbTarget.hostOf(p.smbPath).orEmpty()
                    val known = com.sync2pc.app.sync.PcIdentity.storedFor(p.pcGuid, p.pcGuidHost, host) != null
                    Text(
                        str(when {
                            pcChanged -> R.string.profile_pc_status_changed
                            known -> R.string.profile_pc_status_known
                            p.id == 0L -> R.string.profile_pc_status_new
                            else -> R.string.profile_pc_status_unknown
                        }),
                        color = if (pcChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    // Bekannte Netze (SYNC-20261115-351 Teil 4): Anzeige und Aktion «Vergessen» (Gestaltung folgt der UX-Vorgabe -354)
                    if (p.id != 0L) {
                        var knownTick by remember { mutableStateOf(0) }
                        val nets = remember(p.id, knownTick, permTick) { com.sync2pc.app.sync.KnownNetStore.count(ctx, p.id) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(str(R.string.profile_known_nets, nets), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            if (nets > 0) TextButton(onClick = { com.sync2pc.app.sync.KnownNetStore.forget(ctx, p.id); knownTick++ }) {
                                Text(str(R.string.profile_known_nets_forget))
                            }
                        }
                        HintMore(str(R.string.profile_known_nets_hint))
                    }
                }
            }
            // Verschlüsselung (-146 Teil B): direkt unter «PC-Kennung», standardmässig eingeklappt
            if (show(Step.OPTIONS)) item {
                val enc = p.encryption()
                CollapsibleCard(
                    str(R.string.enc_title), startOpen = false, closedHint = str(R.string.enc_intro),
                    headerModifier = Modifier.testTag("nav_profil_verschluesselung"),
                    titleSuffix = str(when (enc) {
                        SmbEncryption.OFF -> R.string.enc_value_off
                        SmbEncryption.PREFERRED -> R.string.enc_value_preferred
                        SmbEncryption.REQUIRED -> R.string.enc_value_required
                    }),
                    openSignal = encOpenSignal,
                ) {
                    HintMore(str(R.string.enc_intro))
                    listOf(
                        Triple(SmbEncryption.OFF, R.string.enc_off, R.string.enc_off_sub),
                        Triple(SmbEncryption.PREFERRED, R.string.enc_preferred, R.string.enc_preferred_sub),
                        Triple(SmbEncryption.REQUIRED, R.string.enc_required, R.string.enc_required_sub),
                    ).forEach { (m, title, sub) ->
                        val choose = {
                            // Herabsetzen von «Erforderlich» ist sicherheitskritisch: erst nach Bestätigung
                            if (enc == SmbEncryption.REQUIRED && m != SmbEncryption.REQUIRED) lowerEncTo = m
                            else p = p.copy(smbEncryption = m.name)
                        }
                        Row(Modifier.fillMaxWidth().clickable { choose() }, verticalAlignment = Alignment.CenterVertically) {
                            // Je Option eine Kennung für die blinde Navigation (SYNC-20261127-667)
                            RadioButton(selected = enc == m, onClick = { choose() }, modifier = Modifier.testTag("nav_profil_verschluesselung_" + when (m) {
                                SmbEncryption.OFF -> "aus"
                                SmbEncryption.PREFERRED -> "moeglich"
                                SmbEncryption.REQUIRED -> "erforderlich"
                            }))
                            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                                Text(str(title))
                                Hint(str(sub))
                            }
                        }
                    }
                    Hint(str(R.string.prot_enc_auto_note))
                }
            }

            if (isMirror && show(Step.OPTIONS)) item {
                MirrorOptionsCard(pState, trashState, trashName)
            }

            if (!isMirror && show(Step.OPTIONS)) item {
                PhotoOptionsCard(pState) { confirmFullVerify = true }
            }

            // Optionale Bereiche: beim Bearbeiten zugeklappt, solange nichts eingestellt ist (0.9.0)
            if (show(Step.FILTER)) item {
                // P9: Kurzfassung der eingeklappten Karte; ungültiges Muster (nicht geschlossene Klammer) zeigt einen Fehlertext
                val badInclude = FileFilter.unbalancedPattern(p.includePatterns)
                val badExclude = FileFilter.unbalancedPattern(p.excludePatterns)
                val filterSummary = listOfNotNull(
                    p.includePatterns.takeIf { it.isNotBlank() }
                        ?.let { str(R.string.profile_filter_summary_include, FileFilter.split(it).joinToString(", ")) },
                    FileFilter.split(p.excludePatterns).size.takeIf { it > 0 }
                        ?.let { str(R.string.profile_filter_summary_exclude, it) },
                ).joinToString(" · ").ifEmpty { str(R.string.profile_section_unset) }
                OptionalCard(
                    str(R.string.profile_filter),
                    headerModifier = Modifier.testTag("nav_profil_filter"),
                    startOpen = wizard || p.includePatterns.isNotBlank() || p.excludePatterns.isNotBlank(),
                    collapsible = !wizard,
                    closedHint = filterSummary,
                ) {
                    OutlinedTextField(
                        p.includePatterns, { p = p.copy(includePatterns = it) },
                        label = { Text(str(R.string.profile_filter_include)) },
                        placeholder = { Text("*.pdf, *.docx") },
                        isError = badInclude != null,
                        supportingText = when {
                            badInclude != null -> {{ Text(str(R.string.profile_filter_bad, badInclude)) }}
                            p.includePatterns.isNotBlank() -> {{ Text(str(R.string.profile_filter_include_hint)) }}
                            else -> null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        p.excludePatterns, { p = p.copy(excludePatterns = it) },
                        label = { Text(str(R.string.profile_filter_exclude)) },
                        placeholder = { Text("Thumbs.db, *.tmp, Temp/**") },
                        isError = badExclude != null,
                        supportingText = if (badExclude != null) {{ Text(str(R.string.profile_filter_bad, badExclude)) }} else null,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    HintMore(str(R.string.profile_filter_hint))
                }
            }

            // Schutzbremse (0.4.2): letzte der optionalen Einstellungen (so auch im Profil-Assistenten ab 0.5.0)
            if (isMirror && show(Step.GUARD)) item {
                OptionalCard(
                    str(R.string.profile_guard),
                    headerModifier = Modifier.testTag("nav_profil_schutzbremse"),
                    startOpen = wizard || p.massDeletePercent != Profile().massDeletePercent,
                    collapsible = !wizard,
                ) {
                    OutlinedTextField(
                        guardText,
                        { v ->
                            guardText = NumberInput.filter(v, 3)
                            NumberInput.parse(guardText, NumberInput.GUARD_PERCENT.first, NumberInput.GUARD_PERCENT.last)
                                ?.let { p = p.copy(massDeletePercent = it) }
                        },
                        label = { Text(str(R.string.profile_guard_percent)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = !NumberInput.isValid(guardText, NumberInput.GUARD_PERCENT),
                        supportingText = rangeError(guardText, NumberInput.GUARD_PERCENT),
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    HintMore(str(R.string.profile_guard_hint))
                }
            }

            // Assistent: Zurück / Weiter, ab dem ersten optionalen Schritt direkt "Speichern"
            if (wizard) item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val missingText = missingFor(step)
                    // Heimatland fehlt: die Meldung steht schon am Feld (mit Symbol und rotem Rand), nicht doppelt (SYNC-20261120-492)
                    val homeMsgAtField = step == Step.TARGET && homeNeeded() && missingText == str(R.string.wizard_missing_home)
                    if (showMissing && missingText != null && !homeMsgAtField) Text(missingText, color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (stepIndex > 0) OutlinedButton(onClick = { showMissing = false; step = steps[stepIndex - 1] }, modifier = Modifier.testTag("nav_assistent_zurueck")) {
                            Text(str(R.string.common_back))
                        }
                        Spacer(Modifier.weight(1f))
                        if (stepIndex < steps.lastIndex) {
                            val next: () -> Unit = {
                                if (missingText != null) { showMissing = true; if (step == Step.TARGET && homeNeeded()) homeScrollTick++ }
                                else if (step == Step.NAME && ProfileNames.verdict(p.name, null, otherNames) == ProfileNames.Verdict.TAKEN) {
                                    // SYNC-20261111-235: Prüfung direkt bei «Weiter»; Fehlertext steht am Namensfeld
                                    showNameError = true
                                }
                                else if (ProfileWizard.numberBlocksStep(p, step, trashText, guardText)) {
                                    // -120: Fehlertext steht schon unter dem Feld; zusätzlich Hinweis, kein stilles Korrigieren
                                    showMissing = false
                                    Toast.makeText(ctx, str(R.string.profile_number_step_blocked), Toast.LENGTH_LONG).show()
                                }
                                else {
                                    // B7: ein früherer Schritt darf nicht unvollständig sein (z. B. nach einem Neuaufbau der Activity)
                                    val bad = steps.take(stepIndex).firstOrNull { missingFor(it) != null }
                                    showMissing = bad != null
                                    step = bad ?: steps[stepIndex + 1]
                                }
                            }
                            if (step.optional) OutlinedButton(onClick = next, modifier = Modifier.testTag("nav_assistent_weiter")) { Text(str(R.string.profile_next)) }
                            else Button(onClick = next, modifier = Modifier.testTag("nav_assistent_weiter")) { Text(str(R.string.profile_next)) }
                        }
                        if (step.optional || stepIndex == steps.lastIndex) Button(onClick = { save() }, modifier = Modifier.testTag("nav_assistent_speichern")) { Text(str(R.string.common_save)) }
                    }
                    if (step.optional && stepIndex < steps.lastIndex)
                        HintMore(str(R.string.profile_optional_hint))
                }
            }

            // Simulation dieses Profils (nur gespeicherte Profile; simuliert wird der gespeicherte Stand)
            if (profileId != 0L) item {
                SectionCard(str(R.string.profile_simulation)) {
                    HintMore(str(R.string.profile_simulation_hint))
                    OutlinedButton(onClick = { onSimulate(profileId) }, enabled = !dirty, modifier = Modifier.testTag("nav_profil_simulieren")) { Text(str(R.string.profile_simulate)) }
                    if (dirty) HintMore(str(R.string.profile_simulation_save_first))
                }
            }

            // Wartung (zugeklappt): Sync-Status zurücksetzen und Profil löschen – beides weit weg von "Speichern"
            if (profileId != 0L) item {
                OptionalCard(str(R.string.profile_maintenance), startOpen = false, collapsible = true, headerModifier = Modifier.testTag("nav_profil_wartung"),
                    closedHint = str(R.string.profile_maintenance_closed)) {
                    HintMore(str(R.string.profile_maintenance_hint))
                    OutlinedButton(onClick = { confirmReset = true }, modifier = Modifier.testTag("nav_profil_zuruecksetzen")) { Text(str(R.string.profile_reset)) }
                    HintMore(str(R.string.profile_delete_section_hint))
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.testTag("nav_profil_loeschen"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    ) {
                        Icon(Icons.Filled.Delete, null); Spacer(Modifier.width(8.dp)); Text(str(R.string.profile_delete_button))
                    }
                }
            }
        }
    }

    if (showRemotePicker) RemoteFolderPicker(
        profile = { withPassword() },
        onDismiss = { showRemotePicker = false },
        // Ergebnis ist der ganze Pfad \\Server\Freigabe\Ordner (0.11.0, ohne separaten Unterordner)
        onPick = { p = p.copy(smbPath = it, remoteSubfolder = ""); testResult = null; testDetail = null; showRemotePicker = false },
    )

    // V1: Änderung von Richtung / Löschungen bestätigen (nur «Abbrechen» und «Speichern»)
    changeAsk?.let { ask ->
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { changeAsk = null },
            title = { Text(str(R.string.profile_confirm_title), modifier = Modifier.testTag("nav_profil_aenderung_titel")) },
            text = { DialogScroll { Text(ask.text) } },
            confirmButton = {
                TextButton(onClick = { changeAsk = null; confirmedChange = ask.signature; save(ask.force, ask.folderChoice) }, modifier = Modifier.testTag("nav_profil_aenderung_bestaetigen")) {
                    Text(str(R.string.common_save))
                }
            },
            dismissButton = { TextButton(onClick = { changeAsk = null }, modifier = Modifier.testTag("nav_profil_aenderung_abbrechen")) { Text(str(R.string.common_cancel)) } },
        )
    }

    if (confirmDelete) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = { confirmDelete = false },
        title = { Text(str(R.string.profile_delete_title), modifier = Modifier.testTag("nav_profil_loeschen_dialog_titel")) },
        text = { DialogScroll { Text(str(R.string.profile_delete_text)) } },
        confirmButton = {
            TextButton(onClick = {
                // 0.11.0: erst vormerken; die Startseite zeigt "Profil gelöscht – Rückgängig"
                PendingProfileDelete.request(ctx, profileId, p.name.trim())
                confirmDelete = false; onBack()
            }, modifier = Modifier.testTag("nav_profil_loeschen_dialog_bestaetigen")) { Text(str(R.string.common_delete)) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }, modifier = Modifier.testTag("nav_profil_loeschen_dialog_abbrechen")) { Text(str(R.string.common_cancel)) } },
    )

    // Nach dem Anlegen: zuerst simulieren, gleich synchronisieren oder später (bis dahin keine Automatik)
    createdId?.let { id ->
        // Kennung wird gerade gelernt (V5): kurze Anzeige, damit ein sofortiger Start nicht an «PC unbekannt» scheitert
        val learning by com.sync2pc.app.sync.PcLearner.running.collectAsState()
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { createdId = null; onBack() },
            title = { Text(str(R.string.profile_created_title), modifier = Modifier.testTag("nav_profil_gespeichert_titel")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.profile_created_text))
                    // SYNC-20261115-352 (B10): einmaliger, ausblendbarer Hinweis nach dem Fotos-Assistenten
                    if (p.type() != ProfileType.MIRROR && !gphotosTipGone && !ProtectNotes.gphotosTipDone(ctx)) {
                        Row(verticalAlignment = Alignment.Top) {
                            androidx.compose.material3.Icon(Icons.Filled.Info, null,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(str(R.string.prot_gphotos_tip), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { ProtectNotes.setGphotosTipDone(ctx); gphotosTipGone = true }) {
                                    Text(str(R.string.prot_understood))
                                }
                            }
                        }
                    }
                    if (id in learning) Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(str(R.string.profile_pc_learning), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                DialogButtonColumn {
                    StackedButton(str(R.string.home_sync), modifier = Modifier.testTag("nav_profil_gespeichert_sync")) {
                        createdId = null
                        scope.launch {
                            // Neues Profil = erste Synchronisierung -> ohne Ladegerät vorher warnen
                            if (!FirstSync.isCharging(ctx)) chargeWarnFor = id
                            else { SyncScheduler.enqueueManual(ctx); onBack() }
                        }
                    }
                    StackedButton(str(R.string.profile_later), modifier = Modifier.testTag("nav_profil_gespeichert_spaeter")) { createdId = null; onBack() }
                    StackedButton(str(R.string.profile_simulate), modifier = Modifier.testTag("nav_profil_gespeichert_simulieren")) { createdId = null; onSimulate(id) }
                }
            },
        )
    }
    // Erklärung vor dem Systemdialog (muss in der App stehen); «Nicht jetzt» lässt die Länderordner aus
    askLocationFor?.let { layout ->
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { askLocationFor = null },
            title = { DialogTitleText(str(R.string.loc_title), Modifier.testTag("nav_standort_titel")) },
            text = { Text(str(R.string.loc_text)) },
            confirmButton = {
                DialogButtonColumn {
                    StackedButton(str(R.string.loc_continue), modifier = Modifier.testTag("nav_standort_bestaetigen")) { askLocationFor = null; requestLocation(layout) }
                    StackedButton(str(R.string.loc_not_now), modifier = Modifier.testTag("nav_standort_abbrechen")) { askLocationFor = null }
                }
            },
        )
    }
    lowerEncTo?.let { target ->
        LessProtectionDialog(
            onConfirm = { p = p.copy(smbEncryption = target.name); lowerEncTo = null },
            onDismiss = { lowerEncTo = null },
        )
    }
    chargeWarnFor?.let {
        ChargeWarningDialog(
            onStart = { chargeWarnFor = null; SyncScheduler.enqueueManual(ctx); onBack() },
            onDismiss = { chargeWarnFor = null; onBack() },
        )
    }

    if (askLeave) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = { askLeave = false },
        title = { Text(str(R.string.profile_leave_title), modifier = Modifier.testTag("nav_profil_verlassen_titel")) },
        text = { Text(str(R.string.profile_leave_text)) },
        // R1: drei Knöpfe gestapelt, von oben Speichern, Verwerfen, Abbrechen
        confirmButton = {
            DialogButtonColumn {
                StackedButton(str(R.string.common_save), modifier = Modifier.testTag("nav_profil_verlassen_speichern")) { askLeave = false; save() }
                StackedButton(str(R.string.home_discard), modifier = Modifier.testTag("nav_profil_verlassen_verwerfen")) { askLeave = false; onBack() }
                StackedButton(str(R.string.common_cancel), modifier = Modifier.testTag("nav_profil_verlassen_abbrechen")) { askLeave = false }
            }
        },
    )

    overlap?.let { hit ->
        // IDENTICAL und BLOCKED (andere Ordnerstruktur bei gleichem Ziel, SYNC-20261109-083): nicht speicherbar
        val identical = hit.kind != ProfileOverlap.Kind.PARTIAL
        val blocked = hit.kind == ProfileOverlap.Kind.BLOCKED
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { overlap = null },
            title = { Text(str(when {
                blocked -> R.string.profile_layout_blocked_title
                identical -> R.string.profile_exists_title
                else -> R.string.profile_overlap_title
            }), modifier = Modifier.testTag("nav_profil_ueberlappung_titel")) },
            text = {
                // BLOCKED: roter Fehler (DEC-207) mit Namen des anderen Profils und seiner Struktur (DEC-189), kein «Trotzdem speichern»
                DialogScroll {
                if (blocked) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ErrorText(hit.message())
                    Text(str(R.string.profile_not_saved))
                } else Text(hit.message() + if (identical) "\n\n" + str(R.string.profile_not_saved) else "")
                }
            },
            confirmButton = {
                if (identical) TextButton(onClick = { overlap = null }, modifier = Modifier.testTag("nav_profil_ueberlappung_bestaetigen")) { Text(str(R.string.common_ok)) }
                else TextButton(onClick = { overlap = null; save(force = true) }, modifier = Modifier.testTag("nav_profil_ueberlappung_bestaetigen")) { Text(str(R.string.profile_save_anyway)) }
            },
            dismissButton = { if (!identical) TextButton(onClick = { overlap = null }, modifier = Modifier.testTag("nav_profil_ueberlappung_abbrechen")) { Text(str(R.string.common_cancel)) } },
        )
    }

    if (checkingFolder) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = {},
        title = { Text(str(R.string.profile_checking_folder), modifier = Modifier.testTag("nav_profil_ordnerpruefung_titel")) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text(str(R.string.profile_checking_folder_text))
            }
        },
        confirmButton = {},
    )

    // Stichprobe nach einem Ordnerwechsel passt nicht (0.4.1) – bewusst ohne Zahlen
    folderWarning?.let { w ->
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { folderWarning = null },
            title = { Text(str(R.string.profile_folder_warning_title), modifier = Modifier.testTag("nav_profil_ordnerwarnung_titel")) },
            text = {
                DialogScroll(Arrangement.spacedBy(8.dp)) {
                    Text(str(R.string.profile_folder_warning_text))
                    // P10: Wirkung der Optionen erklären
                    HintMore(str(R.string.profile_folder_warning_options))
                }
            },
            confirmButton = {
                DialogButtonColumn {
                    StackedButton(str(R.string.guard_choose_other), modifier = Modifier.testTag("nav_profil_ordnerwarnung_anderer")) {
                        folderWarning = null
                        if (Side.LOCAL in w.sides) treePicker.launch(null) else showRemotePicker = true
                    }
                    StackedButton(str(R.string.guard_accept), modifier = Modifier.testTag("nav_profil_ordnerwarnung_uebernehmen")) { folderWarning = null; save(w.force, FolderChoice.ACCEPT) }
                    StackedButton(str(R.string.guard_as_new), modifier = Modifier.testTag("nav_profil_ordnerwarnung_als_neu")) { folderWarning = null; save(w.force, FolderChoice.RESET) }
                    StackedButton(str(R.string.common_cancel), modifier = Modifier.testTag("nav_profil_ordnerwarnung_abbrechen")) { folderWarning = null }
                }
            },
        )
    }

    // Zugangsdaten übernehmen (0.10.0): Auswahl aus den zusammengefassten Zugangsdaten der anderen Profile
    if (showCredentialPicker) {
        val groups = remember(readableCredentialSources) {
            CredentialGroups.group(readableCredentialSources) { (credentialPasswords[it.id] as? DecryptResult.Ok)?.plain.orEmpty() }
        }
        AlertDialog(
            modifier = Modifier.navRoot(), onDismissRequest = { showCredentialPicker = false },
            title = { Text(str(R.string.profile_copy_credentials_title), modifier = Modifier.testTag("nav_profil_zugangsdaten_titel")) },
            text = {
                // SYNC-20261112-252: DialogScroll (wie die übrigen Dialoge) statt eigenem verticalScroll: Liste bis zum letzten Eintrag erreichbar,
                // Titel und «Abbrechen» bleiben fest
                DialogScroll(spacing = Arrangement.spacedBy(4.dp)) {
                    HintMore(str(R.string.profile_copy_credentials_hint))
                    groups.forEach { g ->
                        Column(
                            Modifier.fillMaxWidth().clickable {
                                val src = g.source
                                p = p.copy(
                                    smbUser = src.smbUser,
                                    smbDomain = src.smbDomain,
                                    // Server/Freigabe nur vorschlagen, wenn noch leer
                                    smbPath = p.smbPath.ifBlank { src.smbPath },
                                )
                                password = (credentialPasswords[src.id] as? DecryptResult.Ok)?.plain.orEmpty()
                                pwUnreadable = false
                                testResult = null
                                showCredentialPicker = false
                                Toast.makeText(ctx, str(R.string.profile_credentials_copied, g.user), Toast.LENGTH_SHORT).show()
                            }.padding(vertical = 8.dp),
                        ) {
                            val who = if (g.domain.isBlank()) g.user else "${g.domain}\\${g.user}"
                            Text(if (g.host.isBlank()) who else "$who · ${g.host}", style = MaterialTheme.typography.bodyLarge)
                            HintMore(str(R.string.profile_copy_credentials_profiles, g.profileNames.joinToString(", ")))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showCredentialPicker = false }, modifier = Modifier.testTag("nav_profil_zugangsdaten_abbrechen")) { Text(str(R.string.common_cancel)) } },
        )
    }

    // Prüfstufe "Komplett" (0.9.0): einmal bestätigen lassen, weil sie viel Zeit und Akku braucht
    if (confirmFullVerify) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = { confirmFullVerify = false },
        title = { Text(str(R.string.verify_full_title), modifier = Modifier.testTag("nav_profil_pruefung_komplett_titel")) },
        text = { Text(str(R.string.verify_full_text)) },
        confirmButton = {
            TextButton(onClick = { confirmFullVerify = false; p = p.copy(verifyLevel = VerifyLevel.FULL.code) }, modifier = Modifier.testTag("nav_profil_pruefung_komplett_bestaetigen")) {
                Text(str(R.string.verify_full_confirm))
            }
        },
        dismissButton = { TextButton(onClick = { confirmFullVerify = false }, modifier = Modifier.testTag("nav_profil_pruefung_komplett_abbrechen")) { Text(str(R.string.common_cancel)) } },
    )

    if (confirmReset) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = { confirmReset = false },
        title = { Text(str(R.string.profile_reset_title), modifier = Modifier.testTag("nav_profil_zuruecksetzen_dialog_titel")) },
        text = { DialogScroll { Text(str(R.string.profile_reset_text)) } },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    // SYNC-20261120-501: nie neben einem laufenden Sync; die Sperre bleibt gehalten, bis alles geschrieben ist
                    val outcome = withContext(Dispatchers.IO) {
                        ExclusiveRun.run(SyncScheduler.gate(ctx), { SyncScheduler.enqueueDeferred(ctx, it) }) {
                            dao.resetSyncState(profileId) // eine Transaktion
                            GuardStore(ctx).forget(profileId) // Merker erst nach erfolgreicher Transaktion
                        }
                    }
                    confirmReset = false
                    val msg = if (outcome is ExclusiveRun.Outcome.Busy) R.string.sync_running_try_later else R.string.profile_reset_done
                    Toast.makeText(ctx, str(msg), Toast.LENGTH_SHORT).show()
                }
            }, modifier = Modifier.testTag("nav_profil_zuruecksetzen_dialog_bestaetigen")) { Text(str(R.string.profile_reset_button)) }
        },
        dismissButton = { TextButton(onClick = { confirmReset = false }, modifier = Modifier.testTag("nav_profil_zuruecksetzen_dialog_abbrechen")) { Text(str(R.string.common_cancel)) } },
    )
}

/** Optionaler Bereich: beim Bearbeiten aufklappbar, im Assistenten eine normale Karte (0.9.0) */
@Composable
private fun OptionalCard(
    title: String,
    startOpen: Boolean,
    collapsible: Boolean,
    closedHint: String = str(R.string.profile_section_unset),
    headerModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (collapsible) CollapsibleCard(title, startOpen, closedHint, headerModifier = headerModifier, content = content)
    else SectionCard(title, content = content)
}

/** Einleitung je Schritt des Assistenten: Was stellt man hier ein und warum? */
private fun stepIntro(step: Step, mirror: Boolean): String = str(when (step) {
    Step.NAME -> R.string.wizard_intro_name
    Step.SOURCE -> if (mirror) R.string.wizard_intro_source_mirror else R.string.wizard_intro_source_photos
    Step.TARGET -> R.string.wizard_intro_target
    Step.OPTIONS -> if (mirror) R.string.wizard_intro_options_mirror else R.string.wizard_intro_options_photos
    Step.FILTER -> R.string.wizard_intro_filter
    Step.GUARD -> R.string.wizard_intro_guard
})

/** Antwort auf "Ist das wirklich der richtige Ordner?" */
enum class FolderChoice { ACCEPT, RESET }

/** Offene Ordner-Warnung: betroffene Seiten und ob eine Überschneidung schon bestätigt war */
data class FolderWarning(val sides: Set<Side>, val force: Boolean)

/**
 * Wandelt eine Ordner-URI des Systemdialogs in einen MediaStore-Pfad um.
 * content://…/tree/primary%3ADCIM%2FCamera  ->  "DCIM/Camera/"
 * Funktioniert auch für SD-Karten ("1234-ABCD:DCIM"). null = Speicher-Wurzel oder unbekannter Anbieter.
 */
fun treeUriToRelativePath(uri: Uri): String? {
    val docId = try { DocumentsContract.getTreeDocumentId(uri) } catch (e: Exception) { return null }
    if (uri.authority == "com.android.providers.downloads.documents") {
        // Über "Downloads" gewählt: "raw:/storage/emulated/0/Download/Test" -> "Download/Test/" (interner Speicher)
        val raw = docId.removePrefix("raw:").takeIf { docId.startsWith("raw:") } ?: return null
        val rest = Regex("""^/storage/emulated/\d+/?""").replace(raw, "").trim('/')
        return if (rest.isEmpty() || rest == raw.trim('/')) null else "$rest/"
    }
    if (uri.authority != "com.android.externalstorage.documents") return null
    val path = docId.substringAfter(':', "").trim('/')
    return if (path.isEmpty()) null else "$path/"
}

/** Warum [treeUriToRelativePath] null liefert (Text-Ressource): oberster Ordner des Speichers oder nicht unterstützter Anbieter */
fun treeUriProblem(uri: Uri): Int {
    val docId = try { DocumentsContract.getTreeDocumentId(uri) } catch (e: Exception) { return R.string.profile_folder_unusable }
    return when {
        uri.authority == "com.android.externalstorage.documents" && docId.substringAfter(':', "").trim('/').isEmpty() ->
            R.string.profile_folder_unusable_root
        uri.authority == "com.android.providers.downloads.documents" && docId.startsWith("raw:") &&
            Regex("""^/storage/emulated/\d+/?$""").matches(docId.removePrefix("raw:")) -> R.string.profile_folder_unusable_root
        uri.authority == "com.android.providers.downloads.documents" && docId.startsWith("raw:") -> R.string.profile_folder_unusable
        uri.authority == "com.android.providers.downloads.documents" -> R.string.profile_folder_unusable_provider
        else -> R.string.profile_folder_unusable
    }
}

/** Offene Bestätigung V1: Text, Kennung der bestätigten Änderung und die Parameter des unterbrochenen Speicherns */
private class ChangeAsk(val text: String, val signature: String, val force: Boolean, val folderChoice: FolderChoice?)

/** Offene Rückfrage zum Neuvertrauen eines anderen PCs (Antwort kommt vom Dialog, wartet der IO-Thread) */
private class HostAsk(val oldHost: String, val newHost: String, val action: () -> Unit)
private class TrustAsk(val host: String, val loginSent: Boolean, val answer: java.util.concurrent.CompletableFuture<Boolean>)

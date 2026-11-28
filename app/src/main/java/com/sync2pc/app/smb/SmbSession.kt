package com.sync2pc.app.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msdtyp.FileTime
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileBasicInformation
import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMBApiException
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2CreateOptions
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.sync2pc.app.data.CredentialCrypto
import com.sync2pc.app.data.CredentialUnavailableException
import com.sync2pc.app.data.CredentialUnreadableException
import com.sync2pc.app.data.DecryptResult
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.SmbEncryption
import com.sync2pc.app.sync.PartialHash
import com.sync2pc.app.sync.PcAccess
import com.sync2pc.app.sync.PcDecision
import java.io.Closeable
import java.io.InputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/** Zerlegt "\\server\share\unter\ordner" (auch smb://server/share/...) */
data class SmbTarget(val host: String, val share: String, val basePath: String) {
    companion object {
        fun parse(input: String): SmbTarget? {
            var s = input.trim()
            if (s.lowercase().startsWith("smb:")) s = s.substring(4)
            val parts = s.replace('/', '\\').split('\\').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size < 2) return null
            return SmbTarget(parts[0], parts[1], parts.drop(2).joinToString("\\"))
        }

        /** Nur der Server ("\\192.168.1.20" reicht, 0.11.0), null wenn leer */
        fun hostOf(input: String): String? {
            var s = input.trim()
            if (s.lowercase().startsWith("smb:")) s = s.substring(4)
            return s.replace('/', '\\').split('\\').map { it.trim() }.firstOrNull { it.isNotEmpty() }
        }
    }
}

data class RemoteEntry(val name: String, val size: Long, val isDirectory: Boolean, val modified: Long = 0L)

/**
 * Gemeinsame Verbindungskonfiguration für [SmbSession.open], [SmbSession.checkPc] und [SmbSession.listShares]
 * (SYNC-20261111-144). Zeitlimits wie bisher: [timeoutSec] (Verbindung/Transaktion), [soTimeoutSec] nur wenn gesetzt,
 * [multiProtocol] nur für open. Verschlüsselung:
 * - OFF: wie bisher (smbj-Standard, nie verschlüsseln);
 * - PREFERRED: `withEncryptData(true)` (verschlüsselt, sobald der Server SMB3-Verschlüsselung kann, sonst still unverschlüsselt);
 * - REQUIRED: zusätzlich nur die Dialekte SMB 3.1.1, 3.0.2 und 3.0 (die Pflichtprüfung vor/nach der Anmeldung steht in [PcLogin]).
 * [signingRequired] (B11b, SYNC-20261115-365): der Server hat für dieses Profil einmal signiert, die Signierung wird jetzt verlangt
 * (`withSigningRequired(true)`; smbj verwirft unsignierte Antworten, bei Verschlüsselung schaltet es die Pflicht selbst ab).
 */
internal fun smbConfigFor(
    encryption: SmbEncryption, timeoutSec: Long, soTimeoutSec: Long? = null, multiProtocol: Boolean = false,
    signingRequired: Boolean = false, gate: PcGateSlot = PcGateSlot(),
): SmbConfig {
    val b = SmbConfig.builder().withTimeout(timeoutSec, TimeUnit.SECONDS)
    // Einziger Anmeldeweg mit Prüfpunkt (SYNC-20261126-627); ohne Prüfpunkt im [gate] entsteht nie eine Anmeldeantwort
    b.withAuthenticators(listOf<com.hierynomus.protocol.commons.Factory.Named<com.hierynomus.smbj.auth.Authenticator>>(
        GatedNtlmAuthenticator.Provider(gate)))
    if (signingRequired) b.withSigningRequired(true)
    if (soTimeoutSec != null) b.withSoTimeout(soTimeoutSec, TimeUnit.SECONDS)
    if (multiProtocol) b.withMultiProtocolNegotiate(true)
    when (encryption) {
        SmbEncryption.OFF -> {}
        SmbEncryption.PREFERRED -> b.withEncryptData(true)
        SmbEncryption.REQUIRED -> {
            b.withEncryptData(true)
            b.withDialects(SMB2Dialect.SMB_3_1_1, SMB2Dialect.SMB_3_0_2, SMB2Dialect.SMB_3_0)
        }
    }
    return b.build()
}

/**
 * Abfrage eines Laufwerks-Kennzeichens (SYNC-20261126-644): «nicht lesbar» (null) nur bei einer Antwort des Servers ohne
 * brauchbaren Wert (nicht unterstützt, Zugriff verweigert, unlesbar). Netz- und Verbindungsfehler gehen nach aussen, sonst
 * liefe der Weg ungeprüft weiter.
 */
internal fun <T> volumeQuery(read: () -> T?): T? = try {
    read()
} catch (e: Exception) {
    if (com.sync2pc.app.sync.isNetworkError(e)) throw e
    null
}

/** Verschlüsselt die angemeldete Sitzung tatsächlich? (SMB 3.x, Ver- und Entschlüsselungsschlüssel, smbj verschlüsselt Pakete) */
internal fun smbSessionEncrypted(session: Session): Boolean = try {
    val ctx = session.sessionContext
    session.connection.connectionContext.negotiatedProtocol.dialect.isSmb3x &&
        ctx.encryptionKey != null && ctx.decryptionKey != null && session.shouldEncryptData()
} catch (e: Exception) { false }

/** Dialekt als Text ("3.1.1", "3.0.2", "3.0", "2.1", "2.0.2"), sonst der Aufzählungsname */
internal fun smbDialectText(d: SMB2Dialect?): String = when (d) {
    null -> "?"
    SMB2Dialect.SMB_3_1_1 -> "3.1.1"
    SMB2Dialect.SMB_3_0_2 -> "3.0.2"
    SMB2Dialect.SMB_3_0 -> "3.0"
    SMB2Dialect.SMB_2_1 -> "2.1"
    SMB2Dialect.SMB_2_0_2 -> "2.0.2"
    else -> d.name
}

/**
 * Ergebnis von [SmbSession.testDetailed]: bisheriger Meldetext plus Verbindungsdaten (strukturiert, kein UI-Text).
 * [dialect] z. B. "3.1.1" ("?" unbekannt), [smb3] Dialekt ist SMB 3.x, [encrypted] die angemeldete Sitzung ist verschlüsselt,
 * [cipher] Verfahren ("AES_128_GCM" / "AES_128_CCM") nur wenn [encrypted], [serverEncryption] der PC bietet Verschlüsselung an
 * (bei [setting] OFF und SMB 3.0/3.0.2 nicht erkennbar: dann false, da der Client keine Verschlüsselung anmeldet), [setting] die Einstellung des getesteten Profils.
 * [folderMissing] true: der Zielordner fehlt ([message] ist dann der Hinweis), sonst ist [message] die Erfolgsmeldung.
 */
data class SmbTestResult(
    val message: String,
    val folderMissing: Boolean,
    val dialect: String,
    val smb3: Boolean,
    val encrypted: Boolean,
    val cipher: String?,
    val serverEncryption: Boolean,
    val setting: SmbEncryption,
    /** Das Profil schreibt auf den PC, im Zielordner fehlt aber das Schreibrecht (SYNC-20261127-649); [message] ist dann der Hinweis */
    val noWritePermission: Boolean = false,
)

/** Nur Ordnerlisten des Share (für [com.sync2pc.app.sync.TargetResolver]; in Tests durch ein Fake ersetzbar). */
interface RemoteDirs {
    /** Pfad relativ zur Share-Wurzel, ausgehend vom Basisordner des Profils */
    fun path(vararg parts: String): String
    fun listDir(path: String): List<RemoteEntry>
}

/** Lesezugriff für die Suche nach vorhandenen Dateien (für `SpaceFreer`; in Tests durch ein Fake ersetzbar). */
interface RemoteFiles : RemoteDirs {
    fun stat(path: String): RemoteEntry?
    fun partialHash(path: String, size: Long): String
}

/**
 * Schreibender Zugriff auf die Freigabe mit genau den Operationen, die Papierkorb-Aufräumen, Wiederherstellen und
 * «Speicher freigeben» brauchen (SYNC-20261111-163 Stufe 2, Entscheid Architecture -183). [RemoteFiles] bleibt bewusst nur
 * lesend. [SmbSession] implementiert dies mit seinen vorhandenen Methoden; in Tests ersetzt es ein Fake.
 */
interface RemoteStore : RemoteFiles, Closeable {
    fun dirExists(path: String): Boolean
    fun listRecursive(basePath: String, skipDir: (String) -> Boolean = { false }): Map<String, RemoteEntry>
    fun ensureDir(path: String)
    fun move(from: String, to: String)
    fun delete(path: String)
    fun deleteDir(path: String)
    /** Ordner (samt Inhalt) umbenennen; das Ziel darf nicht existieren, der Zielelternordner muss es (Papierkorb-Übernahme) */
    fun renameDir(from: String, to: String)
    /** Ordner löschen, **nur wenn er leer ist** (nie rekursiv); wirft, wenn er Inhalt hat oder nicht gelöscht werden kann */
    fun deleteEmptyDir(path: String)
    fun contentHash(path: String, size: Long, check: () -> Unit = {}, onBytes: (Long) -> Unit = {}): String
}

/** Eine offene Verbindung zu einem Windows-Share (SMB2/SMB3 via smbj). */
class SmbSession private constructor(
    private val client: SMBClient,
    private val connection: Connection,
    private val session: Session,
    private val share: DiskShare,
    val target: SmbTarget,
) : RemoteStore {

    /** Diese Sitzung entstand im Rückfall ohne Signierpflicht (SYNC-20261122-558): der Aufrufer schreibt die Warnung in den Verlauf */
    @Volatile var signingFallback: Boolean = false
        internal set

    /** Ist diese Sitzung tatsächlich verschlüsselt? (für die automatische Umstellung der Stufe, B11a) */
    val isEncrypted: Boolean get() = smbSessionEncrypted(session)

    companion object {
        /** Teildatei einer Übertragung (SYNC-20261122-559; vorher ".s2ptmp", siehe [LEGACY_TEMP_SUFFIX]) */
        const val TEMP_SUFFIX = ".leotmp"
        /** Alte Endung der Teildatei: wird nie mehr vergeben, aber dauerhaft erkannt und aufgeräumt, nie fortgesetzt */
        const val LEGACY_TEMP_SUFFIX = ".s2ptmp"
        private const val BUFFER = 1 shl 20 // 1 MB

        /** Freigabe-Pfad + optionaler Unterordner des Profils */
        fun targetOf(profile: Profile): SmbTarget? {
            val t = SmbTarget.parse(profile.smbPath) ?: return null
            val sub = profile.remoteSubfolder.replace('/', '\\').split('\\').map { it.trim() }.filter { it.isNotEmpty() }
            return if (sub.isEmpty()) t
            else t.copy(basePath = (listOf(t.basePath) + sub).filter { it.isNotEmpty() }.joinToString("\\"))
        }

        /**
         * Zugriff auf den aktuellen Stand der PC-Kennung (SYNC-20261109-047). Wird in [com.sync2pc.app.App] gesetzt.
         * Ohne Speicher und mit gespeichertem Profil (id != 0) wird nie angemeldet (sicherer Ausfall).
         */
        @Volatile var pcStore: PcStore? = null

        /**
         * Pause nach einer Fehlanmeldung (SYNC-20261120-517), wird in [com.sync2pc.app.App] gesetzt. Wirkt zentral in [PcLogin.connect]:
         * jeder automatische Zugriff ([PcAccess.AUTO], Standard von [open]) für einen pausierten PC und ein pausiertes Konto wirft
         * [SmbLoginPausedException], ohne zu verbinden. Ohne Wert (Tests) keine Pause.
         */
        @Volatile var loginPause: com.sync2pc.app.sync.LoginPause? = null

        /** Ganzes Wort «sign», «signing», «signed», «signature» in einer smbj-Meldung (Review 558) */
        internal val SIGNING_WORD = Regex("""\bsign(?:ing|ed|ature)?\b""", RegexOption.IGNORE_CASE)

        /** smbj-Verbindung hinter der Schnittstelle von [PcLogin] (Aushandlung hier, Anmeldung erst in [authenticate]) */
        private class SmbLink(
            private val client: SMBClient, private val connection: Connection, private val profile: Profile,
            private val guard: SessionGuard? = null,
            /** LeoSync verlangt in diesem Versuch die Signierung (Merker oder SYNC-20261122-558: Benutzername vorhanden, nicht im Rückfall) */
            private val requireSigning: Boolean = false,
            /** Prüfpunkt der Konfiguration dieser Verbindung */
            private val gateSlot: PcGateSlot,
        ) : PcLink<Session> {
            override fun serverGuid(): String? = connection.getConnectionContext().getServerGuid()?.toString()
            // smbj 0.14.0: Dialekt SMB 3.x und ConnectionContext.supportsEncryption() (3.1.1: Verfahren ausgehandelt;
            // 3.0/3.0.2: Client-Fähigkeit [nur mit withEncryptData(true)] und Server-Fähigkeit)
            override fun encryptionAvailable(): Boolean = try {
                val cc = connection.getConnectionContext()
                cc.negotiatedProtocol.dialect.isSmb3x && cc.supportsEncryption()
            } catch (e: Exception) { false }
            override fun queryNames(gate: PcNameGate) {
                gateSlot.gate = gate
                try {
                    // Anonymer Kontext: nur die erste Nachricht (ohne Benutzer-, Domänen- und Gerätenamen); der Prüfpunkt
                    // bricht nach der Challenge ab
                    connection.authenticate(AuthenticationContext("", CharArray(0), null)).close()
                } finally {
                    gateSlot.gate = null
                }
            }
            override fun authenticate(gate: PcNameGate): Session {
                // Nie mit leerem Passwort anmelden, wenn das gespeicherte nicht lesbar ist (R-SMB5, -334): Fehlanmeldungen können am
                // PC eine Kontosperre auslösen
                val password = when (val r = CredentialCrypto.decryptResult(profile.smbPasswordEnc)) {
                    is DecryptResult.Ok -> r.plain
                    DecryptResult.Unreadable -> throw CredentialUnreadableException()
                    DecryptResult.Unavailable -> throw CredentialUnavailableException()
                }
                val remembered = SigningStatus.required(profile)
                val signingExpected = remembered || requireSigning
                gateSlot.gate = gate
                val session = try {
                    connection.authenticate(AuthenticationContext(
                        profile.smbUser, password.toCharArray(), profile.smbDomain.ifBlank { null },
                    ))
                } catch (e: Exception) {
                    if (gate.rejected) throw e // Abbruch durch den Prüfpunkt: keine Signier- oder Gastprüfung
                    val chain = generateSequence<Throwable>(e) { t -> t.cause?.takeIf { it !== t } }.take(9).toList()
                    // Gastsitzung bei Signierpflicht gehört zur Gast-Ablehnung, nicht zur Signier-Karte (SYNC-20261115-371)
                    if (chain.any { it is com.hierynomus.smbj.session.SMB2GuestSigningRequiredException }) throw SmbGuestSessionException()
                    // B11b: verlangt LeoSync Signierung, der Server bietet sie nicht mehr an, scheitert die Anmeldung in smbj.
                    // Ohne Merker (SYNC-20261122-558) ist das der Fall «Server unterstützt keine Signierung»: Rückfall in open()
                    // Review 558: nur ganze Wörter (nicht «design», «assign» in Benutzer-/Hostnamen) und nie bei einer abgelehnten Anmeldung
                    // (falsches Passwort): sonst gäbe es einen zweiten Anmeldeversuch (Kontosperre)
                    if (signingExpected && com.sync2pc.app.sync.friendlyErrorId(e) != com.sync2pc.app.R.string.err_friendly_login &&
                        chain.any { SIGNING_WORD.containsMatchIn(it.message.orEmpty()) })
                        throw if (remembered) SmbSigningRejectedException(e) else SmbSigningUnsupportedException(e)
                    throw e
                } finally {
                    // Der Authenticator hält den Prüfpunkt selbst; jede spätere (verschachtelte) Anmeldung findet keinen und sendet nichts
                    gateSlot.gate = null
                }
                // Gast- und anonyme Sitzungen ablehnen, wenn ein Benutzer konfiguriert ist (-334 Punkt 6): ein falsches Passwort
                // wird von manchen Servern still zur Gastsitzung, ein gefälschter Server könnte jede Anmeldung so annehmen
                if (SessionPolicy.rejectGuest(profile.smbUser.isNotBlank(), session.isGuest, session.isAnonymous)) {
                    try { session.close() } catch (ignored: Exception) {}
                    throw SmbGuestSessionException()
                }
                // Antwortprüfung (SYNC-20261115-365/-371): ab jetzt gilt sie für jedes Paket der Verbindung, vor jeder weiteren Anfrage
                // (TREE_CONNECT, srvsvc). Signierpflicht = der Server verlangt sie oder der B11b-Merker (bei Verschlüsselung entfällt sie).
                val encrypted = smbSessionEncrypted(session)
                // SYNC-20261122-561: signiert der Server die Anmeldung nicht, obwohl Signierung erwartet wird, sofort abbrechen
                // (sonst wird die unsignierte TREE_CONNECT-Antwort verworfen und es folgt eine 60-s-Wartezeit). Ohne Merker
                // Rückfall in open(), mit Merker fail closed («signiert nicht mehr»).
                if (SigningPolicy.serverNotSigning(signingExpected, guard?.setupResponseSigned, encrypted, session.isGuest, session.isAnonymous)) {
                    try { session.close() } catch (ignored: Exception) {}
                    throw if (remembered) SmbSigningRejectedException() else SmbSigningUnsupportedException()
                }
                guard?.setMode(PacketPolicy.modeAfterLogin(encrypted, signingExpected || session.isSigningRequired, session.sessionId))
                return session
            }
            override fun sessionEncrypted(session: Session): Boolean = smbSessionEncrypted(session)
            override fun signingRequested(): Boolean = requireSigning || SigningStatus.required(profile)
            // Das Signatur-Flag der Anmeldeantwort allein ist kein Beweis: mit Signierpflicht prüft smbj danach die Signatur der
            // TREE_CONNECT-Antwort, und [PcLogin.commit] läuft erst nach dem TREE_CONNECT (SYNC-20261126-639 B2)
            // Ohne Antwortprüfung ([SessionGuard]) wäre auch «verschlüsselt» unbewiesen: smbj nähme Klartext an
            override fun sessionSecured(session: Session): Boolean = try {
                guard != null && (smbSessionEncrypted(session) || (guard.setupResponseSigned == true && session.isSigningRequired))
            } catch (e: Exception) { false }
            override fun close() {
                try { connection.close() } catch (ignored: Exception) {}
                try { client.close() } catch (ignored: Exception) {}
            }
            val rawClient: SMBClient get() = client
            val rawConnection: Connection get() = connection
        }

        private class SmbTransport(
            /** Baut die Konfiguration zum Prüfpunkt der Verbindung: so hat jede Verbindung ihren eigenen */
            private val config: (PcGateSlot) -> SmbConfig, private val profile: Profile, private val requireSigning: Boolean = false,
        ) : PcTransport<Session> {
            override fun connect(host: String): PcLink<Session> {
                val gateSlot = PcGateSlot()
                val client = SMBClient(config(gateSlot))
                return try {
                    val connection = client.connect(host)
                    // Antwortprüfung hinter dem Compound-Handler, bei allen Stufen (auch «Aus»: der Server kann Signierung verlangen)
                    val remembered = SigningStatus.required(profile)
                    val guard = SessionGuard.install(connection)
                    if (PacketPolicy.mustAbortWithoutGuard(profile.encryption(), remembered, installed = guard != null)) {
                        try { connection.close() } catch (ignored: Exception) {}
                        if (profile.encryption() == SmbEncryption.REQUIRED) throw SmbEncryptionUnavailableException(host)
                        throw SmbSigningRejectedException()
                    }
                    SmbLink(client, connection, profile, guard, requireSigning, gateSlot)
                } catch (e: Exception) {
                    try { client.close() } catch (ignored: Exception) {}
                    // «Erforderlich» schränkt die Dialekte auf SMB 3.x ein: lehnt der Server die Aushandlung ab
                    // (STATUS_NOT_SUPPORTED, nur SMB 2.x), ist das "Verschlüsselung nicht verfügbar", kein Verbindungsfehler
                    if (profile.encryption() == SmbEncryption.REQUIRED && isDialectRejected(e))
                        throw SmbEncryptionUnavailableException(host, cause = e)
                    throw e
                }
            }

        }

        /**
         * SYNC-20261111-232 (6): Verlangt die Freigabe Verschlüsselung (EncryptData), die Sitzung ist aber unverschlüsselt
         * (Stufe «Aus»), meldet der Server beim Verbinden mit der Freigabe «Zugriff verweigert». Das sieht aus wie ein
         * Rechteproblem. Deshalb wird dieser Fall bei Stufe «Aus» mit einem Hinweis auf die Verschlüsselung markiert
         * ([SmbShareAccessDeniedException]); der Server unterscheidet beide Ursachen nicht.
         */
        private fun connectShareHinted(session: Session, share: String, enc: SmbEncryption) = try {
            session.connectShare(share)
        } catch (e: SMBApiException) {
            if (enc == SmbEncryption.OFF && e.statusCode == NtStatus.STATUS_ACCESS_DENIED.value)
                throw SmbShareAccessDeniedException(e)
            throw e
        }

        /** Lehnt der Server die Dialekt-Aushandlung ab (STATUS_NOT_SUPPORTED, nur SMB 2.x)? Auch als Ursache in der Kette. */
        internal fun isDialectRejected(e: Throwable): Boolean =
            generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
                .any { it is SMBApiException && it.statusCode == NtStatus.STATUS_NOT_SUPPORTED.value }

        /** Nur normale Datei-Freigaben (Typ Disk, keine versteckten/administrativen «C$», «IPC$»), nach Name sortiert */
        internal fun filterShares(shares: List<Pair<String, Int>>): List<String> =
            shares.filter { (name, type) -> (type and 0x0FFFFFFF) == 0 && !name.endsWith("$") }
                .map { it.first }
                .sortedBy { it.lowercase() }

        private fun connectChecked(
            profile: Profile, host: String, config: (PcGateSlot) -> SmbConfig, access: PcAccess,
            learn: Boolean, learnNetOk: Boolean,
            onChangedGuid: PcTrustAsk?,
            authenticate: Boolean, seen: PcSeen? = null, requireSigning: Boolean = false,
        ): PcChecked<Session> = PcLogin.connect(
            profile, host, SmbTransport(config, profile, requireSigning), pcStore, access, learn, learnNetOk, onChangedGuid, authenticate, seen, loginPause,
        )

        /**
         * Öffnet eine Verbindung. [access]: SETUP (Profil-Editor) darf bei GUID/BOTH eine unbekannte Kennung anmelden
         * ([learnNetOk] = Netzbedingung, [learn] = nach Erfolg lernen), USER/AUTO (Standard AUTO) melden bei unbekannter Kennung nie
         * an. Wirft [PcIdentityException], wenn der PC nicht sicher erkannt ist (dann wurden keine Zugangsdaten gesendet).
         * [quick]: kurze Zeitlimits (30 s) für das Lernen nach dem Speichern.
         */
        fun open(
            profile: Profile,
            access: PcAccess = PcAccess.AUTO,
            onChangedGuid: PcTrustAsk? = null,
            learn: Boolean = false,
            learnNetOk: Boolean = true,
            quick: Boolean = false,
        ): SmbSession {
            // SYNC-20261122-558: Signierung ab der ersten Verbindung verlangen (Benutzername vorhanden); ohne Merker ein einziger
            // Rückfall ohne Signierpflicht, mit Merker nie (fail closed). Der Rückfall zählt weder als Fehlanmeldung noch als Netzfehler.
            val remembered = SigningStatus.required(profile)
            val requested = remembered || SigningPolicy.requireSigning(profile.smbUser)
            var fellBack = false
            // Review 558: eine im Profil-Editor bestätigte geänderte PC-Kennung nicht im zweiten Versuch erneut erfragen
            // SYNC-20261127-659: Im Rückfall hat der erste Versuch die Anmeldung schon gesendet; die Rückfrage erfährt das
            val ask = onChangedGuid?.let { f -> PcLogin.askOnce(f) { fellBack } }
            val s = SigningPolicy.openWithFallback(remembered, requested,
                attempt = { require -> openOnce(profile, access, ask, learn, learnNetOk, quick, require) },
                onFallback = { fellBack = true })
            s.signingFallback = fellBack
            return s
        }

        private fun openOnce(
            profile: Profile, access: PcAccess,
            onChangedGuid: PcTrustAsk?,
            learn: Boolean, learnNetOk: Boolean, quick: Boolean, signing: Boolean,
        ): SmbSession {
            val target = targetOf(profile)
                ?: throw IllegalArgumentException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_path, profile.smbPath))
            val config = { gate: PcGateSlot ->
                if (quick) smbConfigFor(profile.encryption(), 30, 30, multiProtocol = true, signingRequired = signing, gate = gate)
                else smbConfigFor(profile.encryption(), 60, 90, multiProtocol = true, signingRequired = signing, gate = gate)
            }
            val c = connectChecked(profile, target.host, config, access, learn, learnNetOk, onChangedGuid, authenticate = true, requireSigning = signing)
            try {
                val link = c.link as SmbLink
                val session = c.session!!
                val share = connectShareHinted(session, target.share, profile.encryption()) as? DiskShare
                    ?: throw IllegalStateException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_not_disk, target.share))
                PcLogin.commit(c, pcStore)
                // Erst nach dem erfolgreichen TREE_CONNECT gilt die Sitzung als verschlüsselt (Klartext-Antworten wären abgewiesen worden)
                EncryptionStatus.record(profile, smbSessionEncrypted(session))
                // B11b: signiert die Sitzung nachweislich (Server verlangt es oder LeoSync hat es verlangt und die Anmeldung gelang;
                // ohne Verschlüsselung), künftig verlangen. Im Rückfall ohne Signierpflicht ist isSigningRequired nur wahr, wenn der Server es verlangt.
                if (SigningPolicy.shouldRemember(profile.encryption(), smbSessionEncrypted(session), session.isGuest, session.isAnonymous, session.isSigningRequired))
                    SigningStatus.remember(profile)
                return SmbSession(link.rawClient, link.rawConnection, session, share, target)
            } catch (e: Exception) {
                c.close()
                throw e
            }
        }

        /**
         * Vorab-Prüfung ohne Anmeldung (nur Aushandeln, es werden keine Zugangsdaten gesendet): Entscheidung für den
         * Host des Profils. Verbindungsfehler (PC aus, Netz) werden als Exception geworfen. Mit [seen] wird je Host und Lauf
         * nur einmal ausgehandelt (die Entscheidung gilt weiter je Profil mit dessen eigener Kennung).
         */
        fun checkPc(profile: Profile, access: PcAccess = PcAccess.AUTO, seen: PcSeen? = null): PcDecision {
            val host = SmbTarget.hostOf(profile.smbPath)
                ?: throw IllegalArgumentException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_path, profile.smbPath))
            val signing = SigningStatus.required(profile)
            val config = { gate: PcGateSlot -> smbConfigFor(profile.encryption(), 30, signingRequired = signing, gate = gate) }
            return connectChecked(profile, host, config, access, false, true, null, authenticate = false, seen = seen).decision
        }

        /**
         * Ergebnis von [probePc]: ausgehandelt; [guid] = normalisierte PC-Kennung (null = nicht lesbar), [names] = Rechnernamen
         * (null = nicht lesbar), [windows] = die Challenge meldet Windows
         */
        class PcProbe(val guid: String?, val names: com.sync2pc.app.sync.PcNames? = null, val windows: Boolean = false)

        /**
         * PC-Suche (SYNC-20261125-580): aushandeln, PC-Kennung lesen und die Rechnernamen samt Windows-Merkmal über den ersten
         * Anmeldeschritt erfragen (SYNC-20261126-627; bei jeder Suche seit SYNC-20261128-725). Ohne Profil; es werden nie
         * Zugangsdaten gesendet. null = kein SMB2/3-Gerät oder Fehler; scheitert nur der Anmeldeschritt, bleibt der Treffer ohne
         * Namen und Merkmal. Kurze Zeitlimits.
         */
        fun probePc(host: String): PcProbe? = try {
            val link = SmbTransport({ gate -> smbConfigFor(SmbEncryption.OFF, 4, 4, gate = gate) }, Profile()).connect(host)
            try {
                val guid = com.sync2pc.app.sync.PcIdentity.normalize(try { link.serverGuid() } catch (e: Exception) { null })
                val gate = PcNameGate { false }
                try { link.queryNames(gate) } catch (ignored: Exception) { /* der Prüfpunkt bricht immer ab */ }
                PcProbe(guid, gate.seen, gate.windows)
            } finally { link.close() }
        } catch (e: Exception) { null }
        /**
         * Freigaben des PCs auflisten (0.11.0, über den Windows-Dienst "srvsvc", Bibliothek dcerpc).
         * Nur normale Datei-Freigaben, keine versteckten/administrativen ("C$", "IPC$" …).
         * Gleiche Kennungsprüfung wie [open] (Standard AUTO; der Profil-Editor übergibt SETUP, lernt hier aber nie).
         */
        fun listShares(
            profile: Profile,
            access: PcAccess = PcAccess.AUTO,
            onChangedGuid: PcTrustAsk? = null,
            learnNetOk: Boolean = true,
        ): List<String> {
            val host = SmbTarget.hostOf(profile.smbPath)
                ?: throw IllegalArgumentException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_path, profile.smbPath))
            // SYNC-20261122-558: wie open(): Signierung verlangen, ohne Merker ein Rückfall
            val remembered = SigningStatus.required(profile)
            var fellBack = false
            val ask = onChangedGuid?.let { f -> PcLogin.askOnce(f) { fellBack } }
            return SigningPolicy.openWithFallback(remembered, remembered || SigningPolicy.requireSigning(profile.smbUser),
                attempt = { require -> listSharesOnce(profile, host, access, ask, learnNetOk, require) },
                onFallback = { fellBack = true })
        }

        private fun listSharesOnce(
            profile: Profile, host: String, access: PcAccess,
            onChangedGuid: PcTrustAsk?, learnNetOk: Boolean, signing: Boolean,
        ): List<String> {
            val config = { gate: PcGateSlot -> smbConfigFor(profile.encryption(), 30, signingRequired = signing, gate = gate) }
            val c = connectChecked(profile, host, config, access, false, learnNetOk, onChangedGuid, authenticate = true, requireSigning = signing)
            try {
                val transport = com.rapid7.client.dcerpc.transport.SMBTransportFactories.SRVSVC.getTransport(c.session!!)
                val shares = filterShares(
                    com.rapid7.client.dcerpc.mssrvs.ServerService(transport).shares1.map { it.netName to it.type }
                )
                PcLogin.commit(c, pcStore)
                return shares
            } finally {
                c.close()
            }
        }

        /**
         * Schneller, akkuschonender Erreichbarkeitstest: nur TCP-Verbindung auf Port 445,
         * ohne Anmeldung. true = der PC antwortet.
         */
        fun isReachable(host: String, timeoutMs: Int = 3000, port: Int = 445): Boolean = try {
            java.net.Socket().use { it.connect(java.net.InetSocketAddress(host, port), timeoutMs) }
            true
        } catch (e: Exception) {
            false
        }

        /** Verbindung testen: verbinden, Zielordner prüfen. Liefert eine lesbare Meldung (Kurzform von [testDetailed]). */
        fun test(
            profile: Profile,
            learnNetOk: Boolean = true,
            onChangedGuid: PcTrustAsk? = null,
        ): String = testDetailed(profile, learnNetOk, onChangedGuid).message

        /**
         * Wie [test], liefert aber zusätzlich den ausgehandelten Dialekt und den Verschlüsselungsstatus der Sitzung
         * (SYNC-20261111-144, strukturierte Daten in [SmbTestResult]). Fehler (inkl. [SmbEncryptionUnavailableException]) werden
         * wie bei [test] geworfen.
         */
        fun testDetailed(
            profile: Profile,
            learnNetOk: Boolean = true,
            onChangedGuid: PcTrustAsk? = null,
        ): SmbTestResult = open(profile, PcAccess.SETUP, onChangedGuid, learn = true, learnNetOk = learnNetOk).use { s ->
            val base = s.target.basePath
            val missing = base.isNotEmpty() && !s.share.folderExists(base)
            val shown = "${s.target.host}\\${s.target.share}" + (if (base.isNotEmpty()) "\\$base" else "")
            // SYNC-20261127-649: nur wenn das Profil auf den PC schreibt; ohne Testdatei, eine unklare Prüfung ändert nichts
            val noWrite = !missing && profile.dir() != com.sync2pc.app.data.SyncDirection.DOWNLOAD &&
                (try { s.canWriteBase() } catch (e: Exception) { null }) == false
            val message = if (missing)
                com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_test_missing_folder, base)
            else {
                // Systemordner des NAS bzw. von Windows nicht mitzählen (SYNC-20261127-678)
                val n = s.listDir(base).count { !(it.isDirectory && com.sync2pc.app.mirror.NasSystemDirs.isSystemDir(it.name)) }
                if (noWrite) com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_test_no_write, shown)
                else com.sync2pc.app.l10n.plural(com.sync2pc.app.R.plurals.smb_test_ok, n, shown, n)
            }
            val cc = try { s.connection.getConnectionContext() } catch (e: Exception) { null }
            val dialect = try { cc?.negotiatedProtocol?.dialect } catch (e: Exception) { null }
            val encrypted = smbSessionEncrypted(s.session)
            SmbTestResult(
                message = message,
                folderMissing = missing,
                dialect = smbDialectText(dialect),
                smb3 = dialect?.isSmb3x == true,
                encrypted = encrypted,
                cipher = if (encrypted) try { cc?.cipherId?.name } catch (e: Exception) { null } else null,
                serverEncryption = try { dialect?.isSmb3x == true && cc?.supportsEncryption() == true } catch (e: Exception) { false },
                setting = profile.encryption(),
                noWritePermission = noWrite,
            )
        }
    }

    /** Verbindung noch nutzbar? (Windows trennt unbenutzte Verbindungen nach ca. 15 Minuten) */
    fun isAlive(): Boolean = try { share.isConnected && connection.isConnected } catch (e: Exception) { false }

    /** Pfad relativ zur Share-Wurzel, ausgehend vom Basisordner des Profils */
    override fun path(vararg parts: String): String =
        (listOf(target.basePath) + parts).filter { it.isNotEmpty() }.joinToString("\\")

    /** Existiert der Ordner? Die Wurzel der Freigabe ("") existiert immer */
    override fun dirExists(path: String): Boolean = path.isEmpty() || share.folderExists(path)

    override fun listDir(path: String): List<RemoteEntry> {
        if (path.isNotEmpty() && !share.folderExists(path)) return emptyList()
        val dirFlag = FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value
        return share.list(path)
            .filter { it.fileName != "." && it.fileName != ".." }
            .map {
                RemoteEntry(
                    it.fileName, it.endOfFile, (it.fileAttributes and dirFlag) != 0L,
                    it.lastWriteTime?.toEpochMillis() ?: 0L
                )
            }
    }

    /**
     * Alle Dateien unterhalb von [basePath] (rekursiv), Schlüssel = relativer Pfad mit "/".
     * [skipDir] erhält den relativen Ordnerpfad und kann ganze Zweige auslassen.
     */
    override fun listRecursive(basePath: String, skipDir: (String) -> Boolean): Map<String, RemoteEntry> =
        walkRemote(basePath, skipDir, ::listDir)

    /**
     * Kennzeichen des Laufwerks hinter der Freigabe (B12, SYNC-20261114-341, Variante B): Erstellungszeit des Freigabe-Stamms in
     * Sekunden (altes Kennzeichen, bleibt bestehen). Null = keine Aussage (Abfrage scheitert, Wert fehlt oder
     * unsinnig): dann nie blockieren und nichts merken. Kein Schutz gegen gezielte Angreifer (faelschbar).
     */
    fun volumeStamp(): Long? = volumeQuery {
        com.sync2pc.app.mirror.VolumeStamp.fromMillis(share.getFileInformation("").basicInformation.creationTime?.toEpochMillis())
    }

    /**
     * Zweites Kennzeichen (SYNC-20261120-522): Seriennummer und Erstellungszeit des Datenträgers (FileFsVolumeInformation), abgefragt am
     * Basisordner des Profils (so wird auch ein im Unterordner eingehängter Datenträger erkannt), sonst am Freigabe-Stamm. Null = keine
     * Aussage (Abfrage scheitert, Seriennummer 0, Zeit fehlend oder vor 1980): dann nie blockieren. Die Kennung trägt die Ebene
     * («b:» Basisordner, «r:» Stamm; SYNC-20261120-531): Manche Server liefern die Erstellungszeit des abgefragten Verzeichnisses, dann
     * unterscheiden sich Stamm und Basisordner, ohne dass das Laufwerk gewechselt hat (Basisordner entsteht erst im ersten Lauf).
     */
    fun volumeId(): String? = volumeQuery {
        val base = path()
        queryVolumeId(if (base.isNotEmpty() && share.folderExists(base)) base else "")
    }

    /** Dieselbe Kennung am Freigabe-Stamm («r:», SYNC-20261126-644) */
    fun rootVolumeId(): String? = volumeQuery { queryVolumeId("") }

    private fun queryVolumeId(dir: String): String? {
        val info = share.openDirectory(
            dir, EnumSet.of(AccessMask.FILE_READ_ATTRIBUTES), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null
        ).use { d ->
            val out = share.queryInfo(
                d.fileId, com.hierynomus.mssmb2.messages.SMB2QueryInfoRequest.SMB2QueryInfoType.SMB2_0_INFO_FILESYSTEM, null, null,
                com.hierynomus.msfscc.FileSystemInformationClass.FileFsVolumeInformation
            ).outputBuffer
            com.hierynomus.msfscc.fileinformation.VolumeInfo.parseFileFsVolumeInformation(
                com.hierynomus.protocol.commons.buffer.Buffer.PlainBuffer(out, com.hierynomus.protocol.commons.buffer.Endian.LE)
            )
        }
        return com.sync2pc.app.mirror.VolumeStamp.volumeId(info.volumeSerialNumber, info.volumeCreationTime?.toEpochMillis())
            ?.let { com.sync2pc.app.mirror.VolumeStamp.withLevel(it, fromBase = dir.isNotEmpty()) }
    }

    /**
     * Darf dieses Konto im Zielordner des Profils schreiben (SYNC-20261127-649)? Ohne etwas anzulegen: Der Ordner wird nur
     * mit angefordertem Schreibrecht geöffnet (FILE_OPEN legt nie an), der Server prüft die Rechte dabei. Existiert der
     * Zielordner noch nicht, zählt im nächsten vorhandenen Elternordner das Recht, Unterordner anzulegen. true = vorhanden,
     * false = fehlt, null = keine Aussage. Netzfehler werden geworfen.
     */
    fun canWriteBase(): Boolean? {
        var dir = path()
        while (dir.isNotEmpty() && !share.folderExists(dir)) dir = dir.substringBeforeLast('\\', "")
        if (dir != path()) return mayOpenWith(dir, AccessMask.FILE_ADD_SUBDIRECTORY)
        val files = mayOpenWith(dir, AccessMask.FILE_ADD_FILE)
        if (files != false) return files
        // «Keine Dateien, aber Ordner anlegen» (z. B. Rechte erst in den Unterordnern): keine Aussage, nie anhalten
        return if (mayOpenWith(dir, AccessMask.FILE_ADD_SUBDIRECTORY) == false) false else null
    }

    /** Ordner mit angefordertem Recht [right] öffnen (FILE_OPEN legt nie an); true erteilt, false abgewiesen, null unklar */
    private fun mayOpenWith(dir: String, right: AccessMask): Boolean? = try {
        share.openDirectory(dir, EnumSet.of(right), null, SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null).use { true }
    } catch (e: SMBApiException) {
        if (com.sync2pc.app.sync.isWriteDenied(e)) false
        else if (com.sync2pc.app.sync.isNetworkError(e)) throw e
        else null
    }

    /** Grösse und Änderungszeit einer Datei, null wenn nicht vorhanden */
    override fun stat(path: String): RemoteEntry? {
        if (!share.fileExists(path)) return null
        val info = share.getFileInformation(path)
        return RemoteEntry(
            path.substringAfterLast('\\'), info.standardInformation.endOfFile, false,
            info.basicInformation.lastWriteTime?.toEpochMillis() ?: 0L
        )
    }

    /**
     * Lädt eine Datei herunter und schreibt sie in [out]. onProgress(bytes inkl. [startOffset]).
     * [startOffset] > 0: Fortsetzen – es wird erst ab dieser Stelle gelesen.
     */
    fun download(
        path: String, out: java.io.OutputStream, onProgress: (Long) -> Unit, checkCancel: () -> Unit,
        startOffset: Long = 0,
        /** Erwartete Grösse laut Einlesen; -1 = unbekannt (kein Abschlusscheck). Siehe [DownloadEnd]. */
        expectedSize: Long = -1,
    ) {
        share.openFile(
            path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { f ->
            val buf = ByteArray(BUFFER)
            var offset = startOffset
            if (offset > 0) onProgress(offset)
            while (true) {
                checkCancel()
                val n = f.read(buf, offset, 0, buf.size)
                if (n <= 0) break
                out.write(buf, 0, n)
                offset += n
                onProgress(offset)
            }
            // SYNC-20261111-232 (2): Ein vorzeitiges Ende (Lesen liefert «Dateiende», obwohl noch Bytes fehlen, z. B. nach einem
            // Verbindungsabbruch mit Wiederverbinden) darf nicht als fertiger Download gelten. Die Temp-Datei bleibt dann liegen
            // und der Download setzt beim nächsten Lauf fort.
            if (expectedSize >= 0 && offset != expectedSize) {
                val current = try { f.fileInformation.standardInformation.endOfFile } catch (e: Exception) { null }
                when (DownloadEnd.classify(offset, expectedSize, current, progressed = offset > startOffset)) {
                    DownloadEnd.Kind.COMPLETE -> {}
                    DownloadEnd.Kind.CHANGED -> throw DownloadSizeException(
                        com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_size, offset, expectedSize))
                    DownloadEnd.Kind.INTERRUPTED -> throw java.io.EOFException(
                        com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_download_cut, offset, expectedSize))
                }
            }
        }
    }

    /** Verschiebt/benennt eine Datei um (Zielordner muss existieren) */
    override fun move(from: String, to: String) {
        share.openFile(
            from, EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE)
        ).use { it.rename(to, false) }
    }

    /** Benennt einen Ordner um (Ziel darf nicht existieren; kein Überschreiben). [move] taugt nur für Dateien. */
    override fun renameDir(from: String, to: String) {
        share.openDirectory(
            from, EnumSet.of(AccessMask.DELETE, AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { it.rename(to, false) }
    }

    /** Löscht einen Ordner nur, wenn er leer ist (nicht rekursiv: der Server lehnt einen gefüllten Ordner ab) */
    override fun deleteEmptyDir(path: String) {
        if (path.isNotEmpty() && share.folderExists(path)) share.rmdir(path, false)
    }

    /** Legt alle Ebenen an, falls nötig (verträgt parallele Aufrufe aus mehreren Verbindungen) */
    override fun ensureDir(path: String) {
        if (path.isEmpty() || share.folderExists(path)) return
        val parts = path.split('\\')
        var cur = ""
        for (p in parts) {
            cur = if (cur.isEmpty()) p else "$cur\\$p"
            if (!share.folderExists(cur)) {
                try { share.mkdir(cur) } catch (e: SMBApiException) {
                    if (!share.folderExists(cur)) throw e
                }
            }
        }
    }

    fun fileSize(path: String): Long? =
        if (!share.fileExists(path)) null
        else share.getFileInformation(path).standardInformation.endOfFile

    override fun delete(path: String) {
        if (share.fileExists(path)) share.rm(path)
    }

    /** Ordner samt Inhalt endgültig löschen */
    override fun deleteDir(path: String) {
        if (path.isNotEmpty() && share.folderExists(path)) share.rmdir(path, true)
    }

    override fun partialHash(path: String, size: Long): String =
        share.openFile(
            path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { f -> PartialHash.compute(size) { off, len -> readFully(f, off, len) } }

    /**
     * Gründliche Prüfsumme für die Erkennung von Umbenennungen (SYNC-20261114-340, [PartialHash.thorough]): bis 32 MB die ganze Datei,
     * darüber 32 Stichproben; so wird eine grosse Datei nicht komplett gelesen.
     */
    fun thoroughHash(path: String, size: Long): String =
        share.openFile(
            path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { f -> PartialHash.thorough(size) { off, len -> readFully(f, off, len) } }

    /** Prüfsumme nach Prüfstufe (0.9.0, siehe [PartialHash.forLevel]) */
    fun levelHash(path: String, size: Long, level: Int): String =
        share.openFile(
            path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { f -> PartialHash.forLevel(level, size) { off, len -> readFully(f, off, len) } }

    /**
     * Vollständiger Inhalts-Hash für den Ordner-Vergleich (siehe [PartialHash.comparison]): ganze Datei, auch über
     * 32 MB (SYNC-20261111-142). [check] bricht per Exception ab, [onBytes] meldet den Fortschritt.
     */
    override fun contentHash(path: String, size: Long, check: () -> Unit, onBytes: (Long) -> Unit): String =
        share.openFile(
            path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { f -> PartialHash.comparison(size, { off, len -> readFully(f, off, len) }, check, onBytes) }

    /**
     * Lesezugriff auf Teile einer PC-Datei (SYNC-20261115-367, Auflösung und Dauer im Konflikt): die Datei wird nur für die Dauer von [block] geöffnet.
     * Die Begrenzung (Budget, Zeitlimit) setzt der Aufrufer ([com.sync2pc.app.media.BudgetedSource]).
     */
    fun <T> withRange(path: String, size: Long, block: (com.sync2pc.app.media.RangeSource) -> T): T =
        share.openFile(
            path, EnumSet.of(AccessMask.GENERIC_READ), null, SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN, null
        ).use { f ->
            block(object : com.sync2pc.app.media.RangeSource {
                override val size: Long = size
                override fun readAt(offset: Long, length: Int): ByteArray = readFully(f, offset, length)
            })
        }

    private fun readFully(f: com.hierynomus.smbj.share.File, off: Long, len: Int): ByteArray {
        val buf = ByteArray(len)
        var read = 0
        while (read < len) {
            val n = f.read(buf, off + read, read, len - read)
            if (n <= 0) break
            read += n
        }
        return if (read == len) buf else buf.copyOf(read)
    }

    /**
     * Lädt eine Datei hoch: zuerst in "<name>.s2ptmp", danach Umbenennung.
     * Eine angefangene Temp-Datei wird nur fortgesetzt, wenn [mayResume] es erlaubt (seit SYNC-20261120-498: gespeicherte
     * Identität der Quelldatei vom Neubeginn gleich der aktuellen, Temp-Datei kleiner als die Quelle; kein Uhrenvergleich, siehe
     * [com.sync2pc.app.mirror.TransferIntegrity.mayResume]). Nach einem Fortsetzen wird die Temp-Datei vor dem
     * Umbenennen mit [expectedHash] (Teil-Hash) geprüft; passt er nicht, wird sie verworfen.
     * @param openInput liefert einen Stream ab dem gegebenen Offset
     * @param onProgress Bytes dieser Datei bisher
     * @param checkCancel wirft eine Exception, wenn abgebrochen werden soll
     * @param modifiedMillis ursprüngliches Änderungsdatum, wird auf der Zieldatei gesetzt (kein Teil der Fortsetzen-Entscheidung mehr)
     * @param sourceChanged Prüfung kurz vor dem Umbenennen: Hat sich die Quelle geändert, wird die Temp-Datei gelöscht und
     *   [com.sync2pc.app.mirror.SourceChangedException] geworfen (SYNC-20261111-202)
     * @return Stelle, ab der fortgesetzt wurde (0 = neu)
     */
    fun upload(
        finalPath: String,
        size: Long,
        openInput: (offset: Long) -> InputStream,
        onProgress: (Long) -> Unit,
        checkCancel: () -> Unit,
        modifiedMillis: Long? = null,
        /** Vorhandene Zieldatei ersetzen (Ordner-Spiegelung) */
        replaceExisting: Boolean = false,
        /** Teil-Hash der Quelldatei (PartialHash.compute) – Pflichtprüfung nach dem Fortsetzen */
        expectedHash: (() -> String)? = null,
        /** true = Quelldatei hat sich seit dem Einlesen geändert (Ordner-Spiegelung, -202); null = keine Prüfung */
        sourceChanged: (() -> Boolean)? = null,
        /** false = die Zieldatei auf dem PC hat sich seit dem Einlesen geändert (Ordner-Spiegelung, -333); null = keine Prüfung */
        targetUnchanged: (() -> Boolean)? = null,
        /** true = die vorhandene Teildatei dieser Grösse darf fortgesetzt werden (gespeicherte Identität der Quelldatei stimmt, -498); null = nie */
        mayResume: ((tmpSize: Long) -> Boolean)? = null,
        /** läuft vor jedem Neubeginn, vor dem Anlegen der Teildatei: Identität der Quelldatei dauerhaft speichern; wirft bei Misserfolg */
        onFresh: (() -> Unit)? = null,
    ): Long {
        val tempPath = finalPath + TEMP_SUFFIX
        val tmp = stat(tempPath)
        // Fortsetzen nur, wenn der Aufrufer es anhand der gespeicherten Identität der Quelldatei erlaubt (SYNC-20261120-498,
        // R-T1/R-I6): kein Uhrenvergleich Handy/PC. Ohne Prüfmöglichkeit (expectedHash) oder ohne Rückruf nie fortsetzen
        // (sonst könnte eine Mischung aus zwei Versionen entstehen).
        var offset = com.sync2pc.app.mirror.TransferIntegrity.uploadResumeOffset(tmp?.size, expectedHash != null, mayResume)
        val resumedAt = offset
        if (offset == 0L) {
            // Neubeginn: eine nicht fortsetzbare Teildatei ZUERST entfernen, dann die Identität dauerhaft speichern, dann die neue
            // Teildatei anlegen. Sonst könnte eine alte Teildatei unter der Identität der neuen Quelle liegen bleiben, wenn das
            // Anlegen scheitert. Scheitert das Speichern, wird nichts angelegt (Fehler wie beim Download).
            if (tmp != null) share.rm(tempPath)
            onFresh?.invoke()
        }
        val disposition = if (offset > 0) SMB2CreateDisposition.FILE_OPEN else SMB2CreateDisposition.FILE_OVERWRITE_IF
        share.openFile(
            tempPath,
            EnumSet.of(AccessMask.GENERIC_READ, AccessMask.GENERIC_WRITE, AccessMask.DELETE),
            EnumSet.of(FileAttributes.FILE_ATTRIBUTE_NORMAL),
            SMB2ShareAccess.ALL,
            disposition,
            EnumSet.of(SMB2CreateOptions.FILE_NON_DIRECTORY_FILE),
        ).use { f ->
            onProgress(offset)
            // Quelle auf dem Handy nicht lesbar (z. B. Phantomzeile im MediaStore, ENOENT): angelegte Temp-Datei entfernen,
            // sie wäre eine 0-Byte-Rest-Datei auf dem PC (SYNC-20261111-203). Netzwerkfehler betreffen nur das Schreiben (unten).
            val source = try { openInput(offset) } catch (e: java.io.IOException) {
                if (resumedAt == 0L) try { f.deleteOnClose() } catch (ignored: Exception) {}
                throw e
            }
            source.use { input ->
                val buf = ByteArray(BUFFER)
                while (true) {
                    checkCancel()
                    // Puffer möglichst voll machen -> weniger SMB-Roundtrips
                    // Höchstens ein Byte über die erwartete Grösse lesen: wächst die Datei, genügt das zum Erkennen (-202)
                    var filled = 0
                    while (filled < buf.size) {
                        val room = com.sync2pc.app.mirror.UploadVerdict.room(size, offset + filled, buf.size - filled)
                        if (room <= 0) break
                        val n = input.read(buf, filled, room)
                        if (n < 0) break
                        filled += n
                    }
                    if (filled == 0) break
                    f.write(buf, offset, 0, filled)
                    offset += filled
                    onProgress(offset)
                    if (filled < buf.size) break
                }
            }
            // Quelle noch wie beim Einlesen? (-202) Geändert -> Temp-Datei verwerfen und zurückstellen, nie eine halbe oder
            // gemischte Version zur fertigen Datei machen. Die Prüfung gilt auch bei passender Bytezahl (Änderung gleicher Länge).
            when (com.sync2pc.app.mirror.UploadVerdict.of(size, offset, sourceChanged?.invoke() ?: false)) {
                com.sync2pc.app.mirror.UploadVerdict.DEFER -> {
                    try { f.deleteOnClose() } catch (ignored: Exception) {}
                    throw com.sync2pc.app.mirror.SourceChangedException()
                }
                com.sync2pc.app.mirror.UploadVerdict.INCOMPLETE ->
                    throw java.io.IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_incomplete, offset, size))
                com.sync2pc.app.mirror.UploadVerdict.COMMIT -> {}
            }
            // Teil-Hash der Temp-Datei vor dem Umbenennen: nach jedem Fortsetzen und bei Dateien ab 4 MiB (R-T2, -333)
            if (expectedHash != null && com.sync2pc.app.mirror.TransferIntegrity.needsHashCheck(size, resumedAt > 0)) {
                val h = PartialHash.compute(size) { off, len -> readFully(f, off, len) }
                if (h != expectedHash()) {
                    // Angefangene bzw. beschädigte Datei gehört nicht zur Quelle -> verwerfen, nächster Versuch beginnt neu
                    try { f.deleteOnClose() } catch (ignored: Exception) {}
                    throw java.io.IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_resume))
                }
            }
            if (modifiedMillis != null && modifiedMillis > 0) {
                // Erstell- und Änderungsdatum = Original. Nach explizitem Setzen ändert Windows es beim Schliessen nicht mehr.
                val t = FileTime.ofEpochMillis(modifiedMillis)
                try {
                    f.setFileInformation(
                        FileBasicInformation(t, FileBasicInformation.DONT_SET, t, FileBasicInformation.DONT_SET, 0L)
                    )
                } catch (ignored: Exception) {
                    // Zeitstempel ist "nice to have" – Upload deswegen nicht scheitern lassen
                }
            }
            // Ziel unmittelbar vor dem Ersetzen noch wie beim Einlesen? Sonst Temp-Datei verwerfen, nichts überschreiben (R-I5, -333).
            // Verbleibendes Fenster zwischen dieser Prüfung und dem Umbenennen: Millisekunden.
            if (targetUnchanged != null && !targetUnchanged()) {
                try { f.deleteOnClose() } catch (ignored: Exception) {}
                throw com.sync2pc.app.mirror.TargetChangedException()
            }
            f.rename(finalPath, replaceExisting)
        }
        return resumedAt
    }

    override fun close() {
        try { share.close() } catch (ignored: Exception) {}
        try { session.close() } catch (ignored: Exception) {}
        try { connection.close() } catch (ignored: Exception) {}
        try { client.close() } catch (ignored: Exception) {}
    }
}

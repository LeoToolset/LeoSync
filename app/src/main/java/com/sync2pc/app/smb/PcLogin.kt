package com.sync2pc.app.smb

import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.SmbEncryption
import com.sync2pc.app.sync.LoginPause
import com.sync2pc.app.sync.LoginPauseRule
import com.sync2pc.app.sync.PcAccess
import com.sync2pc.app.sync.PcCheckMode
import com.sync2pc.app.sync.PcDecision
import com.sync2pc.app.sync.PcIdentity
import com.sync2pc.app.sync.PcIdentityException
import com.sync2pc.app.sync.PcNames

/**
 * Anmeldelogik der PC-Erkennung (SYNC-20261109-047/-055/-058), getrennt von smbj, damit sie ohne Gerät testbar ist (T1):
 * connect -> Kennung lesen -> entscheiden -> erst dann anmelden. [SmbSession] liefert die smbj-Verbindung dahinter.
 * Es gibt keinen zweiten Weg zum Anmelden.
 */

/** Eine ausgehandelte, noch nicht angemeldete Verbindung */
interface PcLink<S> {
    /** Server-Kennung aus der Aushandlung (vor der Anmeldung), null wenn nicht lesbar */
    fun serverGuid(): String?

    /**
     * Ist für die ausgehandelte Verbindung SMB3-Verschlüsselung verfügbar (Dialekt SMB 3.x und ein Verschlüsselungsverfahren
     * ausgehandelt)? Vor der Anmeldung abfragbar; bei Zweifel false (sicherer Ausfall, SYNC-20261111-144).
     */
    fun encryptionAvailable(): Boolean

    /** Anmelden (sendet die Zugangsdaten). [gate] entscheidet zwischen Challenge und Antwort, ob die Antwort entsteht. */
    fun authenticate(gate: PcNameGate): S

    /**
     * Nur der erste Anmeldeschritt OHNE Benutzerdaten, um die Rechnernamen an [gate] zu geben (das immer ablehnt). Ohne
     * Umsetzung wird die Challenge nicht erreicht.
     */
    fun queryNames(gate: PcNameGate) {}

    /** Verschlüsselt diese angemeldete Sitzung tatsächlich (Schlüssel vorhanden, Pakete werden verschlüsselt)? Bei Zweifel false. */
    fun sessionEncrypted(session: S): Boolean

    /**
     * Verlangt dieser Versuch die Signierung (SYNC-20261126-639 B2)? false im Rückfall ohne Signierpflicht
     * ([SigningPolicy.openWithFallback]): dort gibt es nie eine stille Übernahme der PC-Kennung. Bei Zweifel false.
     */
    fun signingRequested(): Boolean = false

    /** Ist die angemeldete Sitzung nachweislich signiert (Anmeldeantwort signiert, Signierpflicht) oder verschlüsselt? Bei Zweifel false. */
    fun sessionSecured(session: S): Boolean = false

    fun close()
}

/**
 * SMB3-Verschlüsselung ist für das Profil «Erforderlich», aber nicht verfügbar (SYNC-20261111-144). Bewusst keine
 * [java.io.IOException] und kein Netzwerkfehler ([com.sync2pc.app.sync.isNetworkError] wertet sie als false): Wiederholen
 * ändert nichts, nur der Benutzer (Einstellung ändern oder Verschlüsselung am PC aktivieren). Wird wie eine abgewiesene
 * Aushandlung behandelt (eine Meldung, kein Timer, keine Dauerbenachrichtigung).
 * [afterLogin] false: die Zugangsdaten wurden NICHT gesendet (Prüfung vor der Anmeldung bzw. Aushandlung ohne SMB 3).
 * [afterLogin] true: Anmeldung erfolgte, die Sitzung hat aber keinen Verschlüsselungsschlüssel; sie wurde geschlossen.
 */
/** «Zugriff verweigert» beim Verbinden mit der Freigabe bei Verschlüsselung «Aus»: kann ein Rechte- oder ein Verschlüsselungsproblem sein (SYNC-20261111-232) */
class SmbShareAccessDeniedException(cause: Throwable) : Exception(cause)

/**
 * Automatischer Zugriff nach einer Fehlanmeldung für denselben PC und dasselbe Konto (SYNC-20261120-517): die Zugangsdaten wurden NICHT
 * gesendet, es wurde nicht einmal verbunden. Kein Netzwerkfehler und selbst kein Auslöser einer neuen Pause.
 */
class SmbLoginPausedException(val host: String) : Exception() {
    override val message: String get() = com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.err_friendly_login_paused, host)

    /** Kennung für Verlauf/Anzeige (sprachunabhängig gespeichert) */
    fun toMsg(): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(com.sync2pc.app.R.string.err_friendly_login_paused, host)
}

class SmbEncryptionUnavailableException(
    val host: String, val afterLogin: Boolean = false, cause: Throwable? = null,
) : Exception(cause) {

    @get:androidx.annotation.StringRes
    val messageId: Int
        get() = if (afterLogin) com.sync2pc.app.R.string.smb_err_encryption_not_established
        else com.sync2pc.app.R.string.smb_err_encryption_required

    override val message: String get() = com.sync2pc.app.l10n.str(messageId, host)

    /** Kennung für Verlauf/Anzeige (sprachunabhängig gespeichert) */
    fun toMsg(): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(messageId, host)
}

/** Ergebnis der Aushandlung, das je Host (und Verschlüsselungsmodus) einmal je Lauf gemerkt wird */
internal class PcNeg(val guid: String?, val encryption: Boolean)

interface PcTransport<S> {
    /** TCP und SMB-Aushandlung, keine Anmeldung */
    fun connect(host: String): PcLink<S>
}

/** Von diesem Lauf bereits gesehene Kennungen je Host (nur im Speicher, F5): Aushandeln je Host einmal, Entscheidung je Profil */
class PcSeen {
    // Schlüssel enthält den Verschlüsselungsmodus: die Verfügbarkeit hängt von der Verbindungskonfiguration ab
    // (z. B. meldet ein Profil mit "Aus" keine Verschlüsselung an, SMB 3.0/3.0.2 gilt dann als "nicht verfügbar")
    private val seen = HashMap<String, Result<PcNeg>>()
    private fun key(host: String, mode: SmbEncryption) = PcIdentity.normalizeHost(host) + "|" + mode.name
    internal fun get(host: String, mode: SmbEncryption): Result<PcNeg>? = seen[key(host, mode)]
    internal fun put(host: String, mode: SmbEncryption, r: Result<PcNeg>) { seen[key(host, mode)] = r }

    private val names = HashMap<String, Result<PcNameAnswer>>()
    internal fun names(host: String, mode: SmbEncryption): Result<PcNameAnswer>? = names[key(host, mode)]
    internal fun putNames(host: String, mode: SmbEncryption, r: Result<PcNameAnswer>) { names[key(host, mode)] = r }
}

/** Ergebnis der Namensabfrage: wurde die Challenge erreicht, mit welchen Namen, und meldet sie Windows */
internal class PcNameAnswer(val reached: Boolean, val names: PcNames?, val windows: Boolean)

/** Zu lernende Kennung: Profil, Host (klein), Kennung, Modus, der beim Schreiben noch in der Datenbank stehen muss */
class PcLearn(val id: Long, val host: String, val guid: String, val mode: String, val names: PcNames? = null)

/** Vom Benutzer bestätigtes Neuvertrauen: Host (klein), alte und neue Kennung, Namen aus derselben Anmeldung */
data class PcTrust(val host: String, val oldGuid: String, val newGuid: String, val names: PcNames?)

/**
 * Rückfrage «Anderem PC vertrauen?»; true = vertrauen. [loginSent] (SYNC-20261127-659): Die Anmeldung wurde in diesem Zugriff
 * schon an den PC gesendet (ungeschützte Sitzung verworfen oder Signier-Rückfall); der Dialog darf dann nicht zusagen,
 * dass erst nach dem Vertrauen gesendet wird.
 */
typealias PcTrustAsk = (host: String, oldGuid: String, newGuid: String, loginSent: Boolean) -> Boolean

/** Kennung und Namen eines Hosts (stille Erneuerung bzw. Namen nachlernen) */
data class PcRenew(val host: String, val guid: String, val names: PcNames)

/** Zwischenstand: Verbindung (offen, solange nicht geschlossen), Entscheidung, ggf. Sitzung und Lern-/Vertrauensauftrag */
class PcChecked<S>(val decision: PcDecision) {
    var link: PcLink<S>? = null
    var session: S? = null

    /** Nach erfolgreicher Anmeldung zu lernen: Profil-ID, Host (klein), Kennung */
    var learn: PcLearn? = null

    /** Nach erfolgreicher Anmeldung neu zu vertrauen (ausdrücklich bestätigt) */
    var trust: PcTrust? = null

    /** Gleicher Rechnername, neue Kennung (SYNC-20261126-627): still erneuern */
    var renew: PcRenew? = null

    /** Bekannte Kennung, Namen fehlen oder haben sich geändert: nachlernen */
    var namesUpdate: PcRenew? = null

    fun close() {
        try { link?.close() } catch (ignored: Exception) {}
        link = null
    }
}

object PcLogin {

    /** Stand für die Entscheidung: wirksamer Modus, gespeicherte Kennung (nach V7), in der Datenbank?, Datenbank-Modus */
    class Ident(
        val mode: PcCheckMode, val guid: String, val guidHost: String,
        val inDb: Boolean, val id: Long, val dbMode: PcCheckMode, val dbHost: String = "",
        /** Gespeicherte Rechnernamen; leer, wenn keine gültige Kennung zählt */
        val name: String = "", val dnsName: String = "",
    ) {
        fun namesMatch(seen: PcNames?): Boolean = seen != null && PcIdentity.namesMatch(name, dnsName, seen.netBios, seen.dns)

        /** Gehört [host] zum in der Datenbank gespeicherten Pfad des Profils? */
        fun sameHost(host: String): Boolean = dbHost.isNotBlank() && PcIdentity.normalizeHost(dbHost) == PcIdentity.normalizeHost(host)
    }

    /**
     * Aktueller Stand: Profil per ID neu aus der Datenbank (Kennung und Host kommen von dort). Modus = der strengere von Kopie
     * und Datenbank; eine bei WIFI gelernte Kennung gilt bei GUID/BOTH als leer (V7). Nicht gespeichert (id 0 / nicht in der
     * Datenbank): Werte der Kopie, ohne Lernen. Ohne [store] bei gespeichertem Profil: Fehler (sicherer Ausfall).
     */
    fun currentIdentity(p: Profile, store: PcStore?): Ident {
        val copyMode = PcCheckMode.parse(p.pcCheck)
        fun unsaved() = Ident(copyMode, p.pcGuid, p.pcGuidHost, false, 0L, copyMode, name = p.pcName, dnsName = p.pcDnsName)
        if (p.id == 0L) return unsaved()
        val s = store ?: throw IllegalStateException("PcStore not initialised")
        val db = s.profile(p.id) ?: return unsaved()
        val dbMode = PcCheckMode.parse(db.pcCheck)
        val mode = PcIdentity.effectiveMode(dbMode, copyMode)
        val (guid, guidHost) = PcIdentity.trustedStored(dbMode, mode, db.pcGuid, db.pcGuidHost)
        val trusted = guid.isNotBlank()
        return Ident(mode, guid, guidHost, true, db.id, dbMode, SmbTarget.hostOf(db.smbPath).orEmpty(),
            name = if (trusted) db.pcName else "", dnsName = if (trusted) db.pcDnsName else "")
    }

    private fun <S> negotiate(transport: PcTransport<S>, host: String): Pair<PcLink<S>, PcNeg> {
        val link = transport.connect(host)
        return try {
            link to PcNeg(
                PcIdentity.normalize(try { link.serverGuid() } catch (e: Exception) { null }),
                encryptionOk(link),
            )
        } catch (e: Exception) {
            link.close(); throw e
        }
    }

    /** Verschlüsselung verfügbar? Jeder Fehler beim Abfragen zählt als "nicht verfügbar" (sicherer Ausfall) */
    private fun <S> encryptionOk(link: PcLink<S>): Boolean = try { link.encryptionAvailable() } catch (e: Exception) { false }

    /**
     * Rückfrage über mehrere Verbindungsversuche eines Zugriffs (SYNC-20261122-558): dieselbe Frage wird nur einmal gestellt.
     * [sentBefore] true: ein früherer Versuch hat die Anmeldung schon gesendet (SYNC-20261127-659, Signier-Rückfall).
     */
    fun askOnce(ask: PcTrustAsk, sentBefore: () -> Boolean): PcTrustAsk {
        val answers = HashMap<String, Boolean>()
        return { h, o, n, sent -> answers.getOrPut("$h|$o|$n") { ask(h, o, n, sent || sentBefore()) } }
    }

    /**
     * Der EINZIGE Weg zu einem Server. [authenticate] false: nur aushandeln und entscheiden (Verbindung wird geschlossen);
     * mit [seenCache] wird je Host nur einmal ausgehandelt. [learn] true: eine unbekannte Kennung darf nach erfolgreicher
     * Anmeldung gelernt werden (nur Speichern und Verbindung testen, V4); bei WIFI lernt der Weg still wie bisher.
     * [onChangedGuid]: nur bei [PcAccess.SETUP] und abweichender Kennung. Ablauf (-055 Punkt 3): aushandeln, Kennung lesen,
     * Verbindung schliessen, fragen, neu verbinden, die gesehene Kennung muss GENAU der bestätigten entsprechen, erst dann
     * anmelden; Übernahme erst nach erfolgreicher Anmeldung. Wirft [PcIdentityException], ohne Zugangsdaten zu senden.
     * Rechnername (SYNC-20261126-627, [PcDecision.CHECK_NAME]: Kennung anders, Name gespeichert, alle Zugriffsarten): der
     * Prüfpunkt [PcNameGate] lässt die Anmeldeantwort nur entstehen, wenn der Name gleich ist, die Challenge Windows meldet
     * (SYNC-20261126-639 B1) und der Versuch die Signierung verlangt; die Anmeldung gilt nur, wenn die Sitzung nachweislich
     * signiert oder verschlüsselt ist (B2). Dann wird die Kennung in [commit] still erneuert. Sonst gilt dasselbe wie bei
     * CHANGED (Rückfrage nur unter SETUP).
     * Verschlüsselung ([Profile.encryption], SYNC-20261111-144): bei REQUIRED wird vor der Anmeldung geprüft, ob sie verfügbar ist,
     * und danach, ob die Sitzung verschlüsselt ist; sonst [SmbEncryptionUnavailableException] (vor der Anmeldung ohne Zugangsdaten).
     * Pause nach einer Fehlanmeldung ([pause], SYNC-20261120-517, nur wenn [authenticate]): ein automatischer Zugriff ([PcAccess.AUTO])
     * für einen PC und ein Konto mit laufender Pause wirft [SmbLoginPausedException], bevor verbunden wird. Jede vom Server abgelehnte
     * Anmeldung (auch von Hand) setzt den Zeitpunkt neu, jede gelungene hebt die Pause auf; vom Benutzer ausgelöste Zugriffe
     * ([PcAccess.USER], [PcAccess.SETUP]) versuchen es immer sofort.
     */
    fun <S> connect(
        profile: Profile, host: String, transport: PcTransport<S>, store: PcStore?, access: PcAccess,
        learn: Boolean, learnNetOk: Boolean,
        onChangedGuid: PcTrustAsk?,
        authenticate: Boolean, seenCache: PcSeen? = null, pause: LoginPause? = null,
    ): PcChecked<S> {
        var link: PcLink<S>? = null
        val pauseKey = if (pause != null && authenticate) LoginPauseRule.keyOf(profile) else null
        if (pause != null && pauseKey != null && !pause.mayAttempt(pauseKey, access)) throw SmbLoginPausedException(host)
        try {
            val encMode = profile.encryption()
            val cached = if (!authenticate) seenCache?.get(host, encMode) else null
            val seen: String?
            val encAvailable: Boolean
            if (cached != null) {
                val n = cached.getOrThrow()
                seen = n.guid; encAvailable = n.encryption
            } else {
                val (l, n) = try {
                    negotiate(transport, host)
                } catch (e: Exception) {
                    if (!authenticate) seenCache?.put(host, encMode, Result.failure(e)) // auch Fehler je Host nur einmal erfragen
                    throw e
                }
                link = l; seen = n.guid; encAvailable = n.encryption
                if (!authenticate) seenCache?.put(host, encMode, Result.success(n))
            }
            val cur = currentIdentity(profile, store)
            val decision = PcIdentity.decide(cur.mode, cur.guid, cur.guidHost, host, seen, access, learnNetOk, cur.name)
            if (!authenticate) {
                // Vorab-Prüfung: bei abweichender Kennung nur den Namen erfragen (ohne Zugangsdaten, SYNC-20261126-627)
                // Ohne Benutzername verlangt LeoSync nie Signierung, die stille Übernahme ist also nie möglich (-639 B2). Schon
                // hier «abgewiesen», sonst räumte jeder automatische Lauf die Meldung ab und meldete danach neu
                val checked = if (decision == PcDecision.CHECK_NAME && !SigningPolicy.requireSigning(profile.smbUser)) {
                    PcDecision.CHANGED
                } else if (decision == PcDecision.CHECK_NAME) {
                    val open = link
                    link = null // checkName schliesst die Verbindung selbst
                    checkName(cur, host, encMode, open, transport, seenCache)
                } else decision
                link?.close(); link = null
                // «Erforderlich» ohne Verschlüsselung am PC -> Abbruch (die Kennungs-Entscheidung hat Vorrang)
                if (encMode == SmbEncryption.REQUIRED && checked.mayAuthenticate && !encAvailable)
                    throw SmbEncryptionUnavailableException(host)
                return PcChecked(checked)
            }
            val c = PcChecked<S>(decision)
            c.link = link
            val h = PcIdentity.normalizeHost(host)
            val old = PcIdentity.storedFor(cur.guid, cur.guidHost, host)
            // Darf der Benutzer hier einer anderen Kennung neu vertrauen? (nur Profil-Editor, gespeicherter Host des Profils)
            val mayAsk = access == PcAccess.SETUP && cur.inDb && cur.sameHost(host) && old != null && seen != null && onChangedGuid != null
            var confirmed = false
            // SYNC-20261127-652: Anmeldung schon gesendet (Sitzung danach als ungeschützt verworfen)? Gilt für alle Abbrüche danach
            var loginSent = false

            // Rückfrage «Anderem PC vertrauen?»: ohne offene, nicht angemeldete Verbindung (Windows kann sie trennen); danach neu
            // aushandeln, die Kennung muss GENAU der bestätigten entsprechen
            fun confirm() {
                link?.close(); link = null; c.link = null
                if (!onChangedGuid!!(h, old!!, seen!!, loginSent)) throw PcIdentityException(PcDecision.CHANGED, host, loginSent)
                val (l2, n2) = negotiate(transport, host)
                link = l2; c.link = l2
                if (n2.guid != seen) throw PcIdentityException(PcDecision.CHANGED, host, loginSent) // nicht die bestätigte Kennung
                confirmed = true
            }

            // Ein Anmeldeversuch am aktuellen Link; [gate] entscheidet zwischen Challenge und Antwort
            fun attempt(gate: PcNameGate): S {
                val active = link!!
                // «Erforderlich»: Pflichtprüfung VOR der Anmeldung (am aktuell gültigen Link, also auch nach neuer Aushandlung)
                if (encMode == SmbEncryption.REQUIRED && !encryptionOk(active)) throw SmbEncryptionUnavailableException(host)
                return try {
                    active.authenticate(gate)
                } catch (e: Exception) {
                    if (gate.rejected) throw PcIdentityException(PcDecision.CHANGED, host) // keine Antwort gesendet, kein Fehlversuch
                    // Vom Server abgelehnt (nicht Netz, Verschlüsselung, Signierung, unlesbares Passwort): Zeitpunkt des Fehlversuchs merken
                    if (pause != null && pauseKey != null && LoginPauseRule.isServerRejection(e)) pause.recordFailure(pauseKey)
                    throw e
                }
            }

            when (decision) {
                PcDecision.ALLOW, PcDecision.ALLOW_AND_LEARN, PcDecision.CHECK_NAME -> {}
                PcDecision.CHANGED -> if (mayAsk) confirm() else throw PcIdentityException(decision, host)
                PcDecision.UNKNOWN, PcDecision.NO_ID, PcDecision.WRONG_NET -> throw PcIdentityException(decision, host)
            }
            val checkingName = decision == PcDecision.CHECK_NAME
            // Stille Übernahme nur in einem Versuch mit Signierpflicht (B2): sonst entsteht unter «Namen prüfen» keine Antwort
            val signing = checkingName && link!!.signingRequested()
            var gate = PcNameGate(requireWindows = checkingName) { names -> !checkingName || (signing && cur.namesMatch(names)) }
            var unsecured = false // Anmeldung gelungen, Sitzung aber weder nachweislich signiert noch verschlüsselt
            val session = try {
                val s = attempt(gate)
                // Zweite Sicherung: ohne Zustimmung des Prüfpunkts gilt unter «Namen prüfen» keine Sitzung
                if (checkingName && !gate.approved) throw PcIdentityException(PcDecision.CHANGED, host)
                if (checkingName && !(try { link!!.sessionSecured(s) } catch (e: Exception) { false })) {
                    unsecured = true
                    loginSent = true
                    throw PcIdentityException(PcDecision.CHANGED, host, loginSent) // die Verbindung wird geschlossen, keine Erneuerung
                }
                s
            } catch (e: PcIdentityException) {
                if (!(checkingName && (gate.rejected || unsecured) && mayAsk)) throw e
                confirm() // keine stille Übernahme möglich: wie bisher ausdrücklich nachfragen
                gate = PcNameGate { true }
                attempt(gate)
            }
            // Anmeldung gelungen: die Pause für diesen PC und dieses Konto ist aufgehoben (auch wenn die Prüfung unten noch scheitert)
            if (pause != null && pauseKey != null) pause.clear(pauseKey)
            val active = link!!
            // ... und danach: die Sitzung muss wirklich verschlüsselt sein, sonst abbrechen (der Catch-Block schliesst die Verbindung)
            if (encMode == SmbEncryption.REQUIRED && !(try { active.sessionEncrypted(session) } catch (e: Exception) { false }))
                throw SmbEncryptionUnavailableException(host, afterLogin = true)
            c.session = session

            // Aufträge für [commit] (erst nach connectShare bzw. Freigabenliste)
            val names = gate.seen
            when {
                confirmed -> c.trust = PcTrust(h, old!!, seen!!, names)
                checkingName -> if (cur.inDb && cur.sameHost(host) && seen != null && names != null) c.renew = PcRenew(h, seen, names)
                // Lernen nur, wenn der Modus in der Datenbank dem wirksamen entspricht (kein Lernen für einen noch ungespeicherten
                // Moduswechsel, V7) und nur auf ausdrückliche Anforderung (V4); bei WIFI wie bisher still und nur, wenn der Host der
                // Verbindung dem gespeicherten Host des Profils entspricht (Editor mit ungespeichertem Hostwechsel lernt nicht, M1);
                // das DAO prüft den Modus zusätzlich beim Schreiben (L1)
                decision == PcDecision.ALLOW_AND_LEARN ->
                    if (cur.inDb && seen != null && cur.dbMode == cur.mode && cur.sameHost(host) && (learn || cur.mode == PcCheckMode.WIFI))
                        c.learn = PcLearn(cur.id, h, seen, cur.dbMode.name, names)
                // Kennung bestätigt den PC: Namen nachlernen bzw. nach einer Umbenennung aktualisieren (schafft kein neues Vertrauen)
                decision == PcDecision.ALLOW ->
                    if (cur.inDb && seen != null && old == seen && cur.sameHost(host) && names != null &&
                        (cur.name != names.netBios || cur.dnsName != names.dns)
                    ) c.namesUpdate = PcRenew(h, seen, names)
            }
            return c
        } catch (e: Exception) {
            try { link?.close() } catch (ignored: Exception) {}
            throw e
        }
    }

    /**
     * Namensabfrage für die Vorab-Prüfung: erster Anmeldeschritt ohne Benutzerdaten, Challenge lesen, abbrechen. Ergebnis
     * ALLOW oder CHANGED, je Host einmal je Lauf. Netzfehler werden geworfen; erreicht der Austausch die Challenge aus einem
     * anderen Grund nicht, zählt das Profil als lauffähig: bindend ist ohnehin die Prüfung im Anmeldeaustausch. Schliesst [open].
     */
    private fun <S> checkName(
        cur: Ident, host: String, encMode: SmbEncryption, open: PcLink<S>?, transport: PcTransport<S>, seenCache: PcSeen?,
    ): PcDecision {
        val known = seenCache?.names(host, encMode)
        val answer = if (known != null) {
            open?.close()
            known.getOrThrow()
        } else {
            try {
                val link = open ?: transport.connect(host)
                val gate = PcNameGate { false }
                try {
                    link.queryNames(gate)
                } catch (e: Exception) {
                    if (!gate.reached && com.sync2pc.app.sync.isNetworkError(e)) throw e
                } finally {
                    link.close()
                }
                PcNameAnswer(gate.reached, gate.seen, gate.windows).also { seenCache?.putNames(host, encMode, Result.success(it)) }
            } catch (e: Exception) {
                seenCache?.putNames(host, encMode, Result.failure(e)) // auch Fehler je Host nur einmal abwarten
                throw e
            }
        }
        if (!answer.reached) return PcDecision.ALLOW
        return if (answer.windows && cur.namesMatch(answer.names)) PcDecision.ALLOW else PcDecision.CHANGED
    }
    /**
     * Lernen/Neuvertrauen NACH erfolgreicher Anmeldung (und connectShare bzw. Freigabenliste). Nie still überschreiben: Lernen nur bei leerer
     * Kennung; Neuvertrauen nur nach ausdrücklicher Bestätigung (SETUP) und gilt für alle Profile desselben Hosts mit gespeicherter
     * Kennung (SYNC-20261121-538). Ein Fehler hier darf die Sitzung nicht beenden.
     */
    fun <S> commit(c: PcChecked<S>, store: PcStore?) {
        val s = store ?: return
        try {
            c.learn?.let { s.learn(it.id, it.host, it.guid, it.mode, it.names) }
            // SYNC-20261121-538: 0 geänderte Zeilen = die Bestätigung hat nichts gespeichert (die Rückfrage käme erneut) -> protokollieren
            c.trust?.let { (host, old, new, names) -> if (s.trust(host, old, new, names) == 0) warn("trust: no profile updated for $host") }
            // Still: kein Dialog, keine Meldung, kein Verlaufseintrag (nur Diagnose im Speicher des PcStore)
            c.renew?.let { if (s.renew(it.host, it.guid, it.names) == 0) warn("renew: no profile updated") }
            c.namesUpdate?.let { s.updateNames(it.host, it.guid, it.names) }
        } catch (e: Exception) {
            // Ein Fehler beim Speichern beendet die Sitzung nicht, bleibt aber nicht unsichtbar (sonst fragt der nächste Test erneut)
            warn("commit failed: ${e.javaClass.simpleName}", e)
        }
    }

    private fun warn(msg: String, e: Throwable? = null) {
        try { android.util.Log.w("PcLogin", msg, e) } catch (ignored: Throwable) { /* JVM-Test ohne Android */ }
    }
}

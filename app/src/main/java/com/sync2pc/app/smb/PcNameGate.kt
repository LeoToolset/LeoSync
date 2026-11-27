package com.sync2pc.app.smb

import com.hierynomus.ntlm.av.AvId
import com.hierynomus.ntlm.av.AvPair
import com.hierynomus.ntlm.messages.NtlmChallenge
import com.hierynomus.protocol.commons.Factory
import com.hierynomus.protocol.commons.buffer.Buffer
import com.hierynomus.protocol.commons.buffer.Endian
import com.hierynomus.smbj.auth.AuthenticateResponse
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.auth.Authenticator
import com.hierynomus.smbj.auth.NtlmAuthenticator
import com.hierynomus.smbj.connection.ConnectionContext
import com.hierynomus.spnego.NegTokenTarg
import com.sync2pc.app.sync.PcNames

/**
 * Prüfpunkt im Anmeldeaustausch (SYNC-20261126-627): liegt zwischen der Challenge des PCs und der Anmeldeantwort. Je
 * Anmeldeversuch ein neuer Prüfpunkt. [accept] entscheidet anhand der Rechnernamen (null = nicht lesbar), ob die Antwort
 * erzeugt und gesendet werden darf.
 */
class PcNameGate(
    /** Zustimmung nur, wenn die Challenge Windows meldet (stille Übernahme der Kennung, SYNC-20261126-639 B1) */
    private val requireWindows: Boolean = false,
    private val accept: (PcNames?) -> Boolean,
) {
    /** Die Challenge wurde erreicht (die Regel wurde gefragt) */
    var reached = false
        private set

    /** Die Regel hat zugestimmt. Ohne Zustimmung darf eine Sitzung unter «Namen prüfen» nie gelten. */
    var approved = false
        private set

    /** Die Regel hat abgelehnt: die Anmeldeantwort wurde NICHT erzeugt */
    val rejected: Boolean get() = reached && !approved

    /** Namen aus der Challenge, null wenn nicht lesbar */
    var seen: PcNames? = null
        private set

    /** Meldet die Challenge Windows? ([pcIsWindows]) */
    var windows = false
        private set

    fun onChallenge(names: PcNames?, windows: Boolean = false): Boolean {
        reached = true
        seen = names
        this.windows = windows
        approved = (!requireWindows || windows) && try { accept(names) } catch (e: Exception) { false }
        return approved
    }
}

/** Abbruch zwischen Challenge und Antwort. Der Text darf kein Wort zur Signierung enthalten (Erkennung in [SmbSession]). */
class PcNameRejectedException : java.io.IOException("PC name check refused the login")

/** Der Prüfpunkt des laufenden Versuchs je Verbindung; leer = es wird nie eine Anmeldeantwort erzeugt */
class PcGateSlot {
    @Volatile var gate: PcNameGate? = null
}

/** Rechnernamen aus dem zweiten Anmeldetoken (SPNEGO mit NTLM-Challenge); null bei jedem Fehler */
internal fun pcNamesFromToken(token: ByteArray): PcNames? = try {
    val challenge = NtlmChallenge()
    challenge.read(Buffer.PlainBuffer(NegTokenTarg().read(token).responseToken, Endian.LE))
    val info = challenge.targetInfo
    fun text(id: AvId): String? = info?.getAvPair<AvPair<*>>(id)?.value as? String
    PcNames.of(text(AvId.MsvAvNbComputerName), text(AvId.MsvAvDnsComputerName))
} catch (e: Exception) { null }

/** Meldet die Challenge im zweiten Anmeldetoken Windows? false bei jedem Fehler */
internal fun pcWindowsFromToken(token: ByteArray): Boolean = try {
    pcIsWindows(NegTokenTarg().read(token).responseToken)
} catch (e: Exception) { false }

private const val NTLM_VERSION_FLAG = 0x02000000L
private const val NTLM_VERSION_OFFSET = 48
private const val NTLM_HEADER_WITH_VERSION = 56L
private const val WINDOWS_MIN_MAJOR = 10

/**
 * «Windows» nach dem Versionsfeld der NTLM-CHALLENGE_MESSAGE (MS-NLMP 2.2.1.2 und 2.2.2.10, SYNC-20261126-639 B1):
 * Hauptversion ab 10 und Build ungleich 0. Samba meldet fest 6.1 Build 0. Fehlt das Feld (Flag nicht gesetzt, Nachricht zu
 * kurz oder Nutzdaten beginnen im Bereich des Feldes) oder ist es nicht lesbar: kein Windows. Der Build ist nicht der des
 * Betriebssystems, deshalb nie auf einen bestimmten Wert prüfen. Eigene Auswertung, weil smbj 0.14.0 Hauptversion und Build
 * zwar liest, aber nicht herausgibt. Kein Schutz gegen gezielte Angreifer (fälschbar).
 */
internal fun pcIsWindows(message: ByteArray?): Boolean {
    if (message == null || message.size < NTLM_HEADER_WITH_VERSION) return false
    fun le(at: Int, bytes: Int): Long = (0 until bytes).fold(0L) { v, i -> v or ((message[at + i].toLong() and 0xFF) shl (8 * i)) }
    if (String(message, 0, 8, Charsets.US_ASCII) != "NTLMSSP\u0000" || le(8, 4) != 2L) return false
    if (le(20, 4) and NTLM_VERSION_FLAG == 0L) return false
    // Zielname (Länge 12, Offset 16) und Zielinformationen (Länge 40, Offset 44) dürfen nicht im Versionsfeld liegen
    if (listOf(12 to 16, 40 to 44).any { (len, off) -> le(len, 2) > 0 && le(off, 4) < NTLM_HEADER_WITH_VERSION }) return false
    val major = le(NTLM_VERSION_OFFSET, 1)
    val build = le(NTLM_VERSION_OFFSET + 2, 2)
    return major >= WINDOWS_MIN_MAJOR && build != 0L
}

/**
 * [NtlmAuthenticator] mit Prüfpunkt. Bewusst eine Unterklasse: smbj schaltet die NTLM-Versiegelung nur für Instanzen von
 * [NtlmAuthenticator] zu. Schritt 1 (erste Nachricht) enthält weder Benutzer- noch Domänen- oder Gerätenamen: smbj würde
 * sonst die Domäne mitsenden, deshalb ohne sie. Schritt 2 fragt den Prüfpunkt, BEVOR die Antwort erzeugt wird.
 */
internal class GatedNtlmAuthenticator(private val slot: PcGateSlot) : NtlmAuthenticator() {
    private var step = 0
    private var gate: PcNameGate? = null

    override fun authenticate(
        context: AuthenticationContext, gssToken: ByteArray?, connectionContext: ConnectionContext?,
    ): AuthenticateResponse? {
        step++
        if (step == 1) {
            gate = slot.gate ?: throw PcNameRejectedException()
            return super.authenticate(AuthenticationContext(context.username, context.password, null), gssToken, connectionContext)
        }
        val g = gate ?: throw PcNameRejectedException()
        if (step == 2) {
            val names = gssToken?.let { pcNamesFromToken(it) }
            val windows = gssToken != null && pcWindowsFromToken(gssToken)
            if (!g.onChallenge(names, windows)) throw PcNameRejectedException()
        } else if (!g.approved) {
            throw PcNameRejectedException()
        }
        return super.authenticate(context, gssToken, connectionContext)
    }

    /** Einziger angebotener Anmeldeweg (wie der smbj-Standard unter Android: nur NTLM) */
    class Provider(private val slot: PcGateSlot) : Factory.Named<Authenticator> {
        override fun getName(): String = NtlmAuthenticator.Factory().name
        override fun create(): Authenticator = GatedNtlmAuthenticator(slot)
    }
}

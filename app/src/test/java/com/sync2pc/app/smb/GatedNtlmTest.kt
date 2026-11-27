package com.sync2pc.app.smb

import com.hierynomus.protocol.commons.buffer.Buffer
import com.hierynomus.protocol.commons.buffer.Endian
import com.hierynomus.smbj.auth.AuthenticateResponse
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.spnego.NegTokenTarg
import com.sync2pc.app.data.SmbEncryption
import com.sync2pc.app.sync.PcNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream

/** Der echte smbj-Anmeldeweg mit Prüfpunkt (SYNC-20261126-627), mit nachgebauter NTLM-Challenge */
class GatedNtlmTest {
    private val user = "geheimnutzer"
    private val domain = "geheimdomaene"
    private val context = AuthenticationContext(user, "pw-123".toCharArray(), domain)

    private fun le(vararg values: Pair<Long, Int>) = ByteArrayOutputStream().apply {
        for ((v, bytes) in values) for (i in 0 until bytes) write((v shr (8 * i)).toInt() and 0xFF)
    }.toByteArray()

    private fun avPair(id: Int, text: String) = text.toByteArray(Charsets.UTF_16LE).let { le(id.toLong() to 2, it.size.toLong() to 2) + it }

    /** SPNEGO-Antwort mit NTLM-Nachricht 2 (CHALLENGE_MESSAGE, MS-NLMP 2.2.1.2) */
    private fun challengeToken(netBios: String?, dns: String?, version: Long = 0x0F00000000000A00L, versionFlag: Boolean = true): ByteArray {
        val target = "ZIEL".toByteArray(Charsets.UTF_16LE)
        var info = ByteArray(0)
        netBios?.let { info += avPair(1, it) }
        info += avPair(2, "ARBEITSGRUPPE")
        dns?.let { info += avPair(3, it) }
        info += le(0L to 4)
        val flags = 0x00000001L or 0x4L or 0x10L or 0x200L or 0x8000L or 0x80000L or 0x800000L or
            (if (versionFlag) 0x02000000L else 0L) or 0x20000000L or 0x40000000L or 0x80000000L
        val payload = 56L
        val message = "NTLMSSP\u0000".toByteArray(Charsets.US_ASCII) + le(
            2L to 4, target.size.toLong() to 2, target.size.toLong() to 2, payload to 4, flags to 4,
            0x1122334455667788L to 8, 0L to 8,
            info.size.toLong() to 2, info.size.toLong() to 2, (payload + target.size) to 4, version to 8,
        ) + target + info
        val wrapped = NegTokenTarg().apply { responseToken = message }
        val buffer = Buffer.PlainBuffer(Endian.LE)
        wrapped.write(buffer)
        return buffer.compactData
    }

    private fun bytesOf(r: AuthenticateResponse): ByteArray {
        val buffer = Buffer.PlainBuffer(Endian.LE)
        r.negToken.write(buffer)
        return buffer.compactData
    }

    private fun ByteArray.contains(text: String): Boolean {
        val all = String(this, Charsets.ISO_8859_1).lowercase()
        return listOf(Charsets.US_ASCII, Charsets.UTF_16LE)
            .any { all.contains(String(text.toByteArray(it), Charsets.ISO_8859_1).lowercase()) }
    }

    private fun authenticator(slot: PcGateSlot) =
        GatedNtlmAuthenticator(slot).also { it.init(smbConfigFor(SmbEncryption.OFF, 5, gate = slot)) }

    @Test fun namesAreReadFromTheChallenge() {
        assertEquals(PcNames("WOHNZIMMER", "wohnzimmer.local"), pcNamesFromToken(challengeToken("WOHNZIMMER", "wohnzimmer.local")))
        assertEquals(PcNames("NAS", ""), pcNamesFromToken(challengeToken("NAS", null)))
        assertNull(pcNamesFromToken(challengeToken(null, "x.local")))
        assertNull(pcNamesFromToken(byteArrayOf(1, 2, 3)))
    }

    @Test fun firstMessageContainsNoUserDomainOrWorkstation() {
        val slot = PcGateSlot().apply { gate = PcNameGate { true } }
        val first = bytesOf(authenticator(slot).authenticate(context, ByteArray(0), null)!!)
        assertFalse("Benutzername in der ersten Nachricht", first.contains(user))
        assertFalse("Domäne in der ersten Nachricht", first.contains(domain))
        assertTrue(smbConfigFor(SmbEncryption.OFF, 5).ntlmConfig.workstationName.isNullOrBlank())
    }

    /** Versionsfeld als 8 Byte, little endian: Hauptversion, Nebenversion, Build, 3 Byte reserviert, NTLM-Revision 15 */
    private fun version(major: Int, minor: Int, build: Int) =
        major.toLong() or (minor.toLong() shl 8) or (build.toLong() shl 16) or (0x0FL shl 56)

    private val windows11 = version(10, 0, 26100)
    private val samba = version(6, 1, 0)

    @Test fun windowsOnlyFromMajorTenWithABuild() {
        fun windows(v: Long, flag: Boolean = true) = pcWindowsFromToken(challengeToken("PC", "pc.local", v, flag))
        assertTrue(windows(windows11))
        assertTrue(windows(version(11, 0, 1)))
        assertFalse("Samba", windows(samba))
        assertFalse("Hauptversion unter 10", windows(version(6, 3, 9600)))
        assertFalse("Build 0", windows(version(10, 0, 0)))
        assertFalse("Feld nur aus Nullen", windows(0L))
        assertFalse("Flag fehlt", windows(windows11, flag = false))
        assertFalse(pcWindowsFromToken(byteArrayOf(1, 2, 3)))
        assertFalse(pcIsWindows(null))
        assertFalse(pcIsWindows(ByteArray(55)))
        assertFalse(pcIsWindows(ByteArray(64)))
    }

    /** Ohne das Flag in der ersten Nachricht liefert Windows kein Versionsfeld (MS-NLMP): smbj muss es anfordern */
    @Test fun firstMessageRequestsTheVersionField() {
        val slot = PcGateSlot().apply { gate = PcNameGate { true } }
        val first = bytesOf(authenticator(slot).authenticate(context, ByteArray(0), null)!!)
        val at = String(first, Charsets.ISO_8859_1).indexOf("NTLMSSP\u0000")
        assertTrue(at >= 0)
        val flags = (0 until 4).fold(0L) { v, i -> v or ((first[at + 12 + i].toLong() and 0xFF) shl (8 * i)) }
        assertTrue("NTLMSSP_NEGOTIATE_VERSION", flags and 0x02000000L != 0L)
    }

    @Test fun silentRenewalGateRefusesANonWindowsChallenge() {
        for ((v, ok) in listOf(windows11 to true, samba to false)) {
            val gate = PcNameGate(requireWindows = true) { true }
            val auth = authenticator(PcGateSlot().apply { this.gate = gate })
            auth.authenticate(context, ByteArray(0), null)
            val answered = try {
                auth.authenticate(context, challengeToken("PC", "pc.local", v), null) != null
            } catch (e: PcNameRejectedException) { false }
            assertEquals(ok, answered)
            assertEquals(ok, gate.windows)
        }
    }

    @Test fun refusedChallengeProducesNoResponse() {
        var asked: PcNames? = null
        val gate = PcNameGate { asked = it; false }
        val auth = authenticator(PcGateSlot().apply { this.gate = gate })
        auth.authenticate(context, ByteArray(0), null)
        try {
            auth.authenticate(context, challengeToken("FREMD", "fremd.local"), null)
            fail("PcNameRejectedException erwartet")
        } catch (e: PcNameRejectedException) { }
        assertEquals(PcNames("FREMD", "fremd.local"), asked)
        assertTrue(gate.rejected)
        // auch ein weiterer Schritt liefert nichts
        try { auth.authenticate(context, challengeToken("FREMD", "fremd.local"), null); fail() } catch (e: PcNameRejectedException) { }
    }

    @Test fun approvedChallengeProducesTheResponseWithUserAndDomain() {
        val gate = PcNameGate { it?.netBios == "WOHNZIMMER" }
        val auth = authenticator(PcGateSlot().apply { this.gate = gate })
        auth.authenticate(context, ByteArray(0), null)
        val second = auth.authenticate(context, challengeToken("WOHNZIMMER", "wohnzimmer.local"), null)
        assertNotNull(second)
        assertTrue(gate.approved)
        assertTrue(bytesOf(second!!).contains(user))
        assertTrue(bytesOf(second).contains(domain))
    }

    @Test fun withoutAGateNothingIsSent() {
        try {
            authenticator(PcGateSlot()).authenticate(context, ByteArray(0), null)
            fail("PcNameRejectedException erwartet")
        } catch (e: PcNameRejectedException) { }
    }

    @Test fun everyConfigOffersOnlyTheGatedAuthenticator() {
        for (enc in SmbEncryption.values()) {
            val config = smbConfigFor(enc, 30, 30, true, signingRequired = true)
            // DFS bleibt aus: eine Weiterleitung würde mit denselben Zugangsdaten auf einem anderen Server anmelden
            assertFalse(config.isDfsEnabled)
            val offered = config.supportedAuthenticators
            assertEquals(1, offered.size)
            assertTrue(offered[0] is GatedNtlmAuthenticator.Provider)
            assertTrue(offered[0].create() is GatedNtlmAuthenticator)
            assertTrue("NTLM-Versiegelung bleibt", offered[0].create() is com.hierynomus.smbj.auth.NtlmAuthenticator)
        }
    }
}

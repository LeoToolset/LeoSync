package com.sync2pc.app

import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.SmbEncryption
import com.sync2pc.app.smb.PcLink
import com.sync2pc.app.smb.PcLogin
import com.sync2pc.app.smb.PcSeen
import com.sync2pc.app.smb.PcStore
import com.sync2pc.app.smb.PcTransport
import com.sync2pc.app.smb.SigningPolicy
import com.sync2pc.app.smb.SmbSigningRejectedException
import com.sync2pc.app.smb.SmbSigningUnsupportedException
import com.sync2pc.app.sync.LoginPause
import com.sync2pc.app.sync.LoginPauseKv
import com.sync2pc.app.sync.LoginPauseRule
import com.sync2pc.app.sync.PcAccess
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * SYNC-20261122-558 (R-SMB2, R-SMB3): Signierung ab der ersten Verbindung verlangen, mit einem einzigen Rückfall solange kein Merker
 * gesetzt ist; mit Merker nie (fail closed); der gescheiterte Versuch zählt nicht als Fehlanmeldung (LoginPause).
 */
class SigningFallbackTest {

    private fun unsupported() = SmbSigningUnsupportedException(IOException("Message signing is required, but no signing key is negotiated"))

    // ---- Verlangen: nur mit Benutzername ----
    @Test fun signingIsRequestedOnlyWithAUserName() {
        assertTrue(SigningPolicy.requireSigning("Anna"))
        assertFalse(SigningPolicy.requireSigning(""))
        assertFalse(SigningPolicy.requireSigning("   "))
    }

    // ---- Rückfall ----
    @Test fun withoutRememberFallsBackExactlyOnceAndReturnsTheSecondResult() {
        val attempts = ArrayList<Boolean>()
        var fallbacks = 0
        val r = SigningPolicy.openWithFallback(remembered = false, requested = true,
            attempt = { req -> attempts += req; if (req) throw unsupported() else "unsigned-session" },
            onFallback = { fallbacks++ })
        assertEquals("unsigned-session", r)
        assertEquals(listOf(true, false), attempts)
        assertEquals(1, fallbacks)
    }

    /** SYNC-20261127-652: der erste Versuch hat angemeldet; lehnt der Rückfall den PC ab, vermerkt die Meldung das */
    @Test fun identityRejectionAfterFallbackKnowsThatSignInWasSent() {
        try {
            SigningPolicy.openWithFallback(false, true, { req ->
                if (req) throw unsupported()
                throw com.sync2pc.app.sync.PcIdentityException(com.sync2pc.app.sync.PcDecision.CHANGED, "pc")
            }, {})
            fail("PcIdentityException erwartet")
        } catch (e: com.sync2pc.app.sync.PcIdentityException) {
            assertTrue(e.afterLogin)
            assertEquals(com.sync2pc.app.sync.PcDecision.CHANGED, e.decision)
            assertEquals("pc", e.host)
        }
    }

    @Test fun firstAttemptSucceedingNeverFallsBack() {
        val attempts = ArrayList<Boolean>()
        var fallbacks = 0
        val r = SigningPolicy.openWithFallback(false, true, { req -> attempts += req; "signed" }, { fallbacks++ })
        assertEquals("signed", r)
        assertEquals(listOf(true), attempts)
        assertEquals(0, fallbacks)
    }

    // ---- Mit Merker kein Rückfall (fail closed) ----
    @Test fun withRememberedSigningNeverFallsBack() {
        val attempts = ArrayList<Boolean>()
        var fallbacks = 0
        try {
            SigningPolicy.openWithFallback(remembered = true, requested = true,
                attempt = { req -> attempts += req; throw SmbSigningRejectedException(IOException("sign")) },
                onFallback = { fallbacks++ })
            fail("Ablehnung erwartet")
        } catch (e: SmbSigningRejectedException) { /* ok */ }
        assertEquals(listOf(true), attempts)
        assertEquals(0, fallbacks)
        // auch wenn (zufällig) die Unsupported-Variante geworfen würde: mit Merker nie
        assertFalse(SigningPolicy.mayFallBack(remembered = true, requested = true, e = unsupported()))
    }

    @Test fun onlyTheLoginFailureTriggersTheFallback() {
        // Ablehnung nach der Anmeldung (Guard) ist die Basisklasse: kein Rückfall
        assertFalse(SigningPolicy.mayFallBack(false, true, SmbSigningRejectedException()))
        assertFalse(SigningPolicy.mayFallBack(false, true, IOException("sign")))
        assertTrue(SigningPolicy.mayFallBack(false, true, unsupported()))
        // nicht verlangt (Gastzugang ohne Benutzername): nie
        assertFalse(SigningPolicy.mayFallBack(false, false, unsupported()))
        var tries = 0
        try {
            SigningPolicy.openWithFallback(false, true, { tries++; throw IOException("Netz weg") }, {})
            fail()
        } catch (e: IOException) { /* ok */ }
        assertEquals(1, tries)
    }

    @Test fun failingSecondAttemptPropagatesAfterExactlyTwoTries() {
        var tries = 0
        try {
            SigningPolicy.openWithFallback(false, true, { tries++; throw unsupported() }, {})
            fail()
        } catch (e: SmbSigningUnsupportedException) { /* ok */ }
        assertEquals(2, tries)
    }

    @Test fun unsupportedIsStillASigningRejectionForErrorTexts() {
        // Errors.kt prüft auf die Basisklasse: der Text «Signierung» bleibt für beide
        assertTrue(unsupported() is SmbSigningRejectedException)
    }

    @Test fun signingWordMatchesWholeWordsOnly() {
        val w = com.sync2pc.app.smb.SmbSession.SIGNING_WORD
        assertTrue(w.containsMatchIn("Message signing is required, but no signing key is negotiated"))
        assertTrue(w.containsMatchIn("Packet signature verification failed"))
        assertTrue(w.containsMatchIn("unsigned reply is not signed"))
        assertFalse("Benutzername design", w.containsMatchIn("Authentication failed for 'design'"))
        assertFalse(w.containsMatchIn("Authentication failed for 'assign' on consignor"))
    }

    // ---- SYNC-20261122-561: Server signiert die Anmeldung nicht ----
    @Test fun unsignedLoginResponseWhenSigningExpectedIsDetected() {
        assertTrue(SigningPolicy.serverNotSigning(true, false, encrypted = false, guest = false, anonymous = false))
        // signiert, Antwort nicht gesehen, Signierung nicht erwartet, verschlüsselt, Gast oder anonym: kein Verstoss
        assertFalse(SigningPolicy.serverNotSigning(true, true, false, false, false))
        assertFalse(SigningPolicy.serverNotSigning(true, null, false, false, false))
        assertFalse(SigningPolicy.serverNotSigning(false, false, false, false, false))
        assertFalse(SigningPolicy.serverNotSigning(true, false, true, false, false))
        assertFalse(SigningPolicy.serverNotSigning(true, false, false, true, false))
        assertFalse(SigningPolicy.serverNotSigning(true, false, false, false, true))
    }

    @Test fun unsignedLoginWithoutMarkerFallsBackWithMarkerFailsClosed() {
        // ohne Merker: Unsupported -> genau ein Rückfall ohne Signierpflicht
        val attempts = mutableListOf<Boolean>()
        val r = SigningPolicy.openWithFallback(false, true, { req -> attempts += req; if (req) throw SmbSigningUnsupportedException() else "ok" }, {})
        assertEquals("ok", r)
        assertEquals(listOf(true, false), attempts)
        // mit Merker: Rejected, kein Rückfall
        assertFalse(SigningPolicy.mayFallBack(true, true, SmbSigningRejectedException()))
    }

    // ---- Merken ----
    @Test fun rememberAfterASignedLoginIndependentOfWhoAskedForIt() {
        // session.isSigningRequired ist auch dann wahr, wenn nur LeoSync die Signierung verlangt hat (smbj: Server ODER Client)
        assertTrue(SigningPolicy.shouldRemember(SmbEncryption.PREFERRED, false, false, false, true))
        assertTrue(SigningPolicy.shouldRemember(SmbEncryption.OFF, false, false, false, true))
        // verschlüsselt, Gast, anonym, Stufe «Erforderlich» oder nicht signiert (Rückfall): nie
        assertFalse(SigningPolicy.shouldRemember(SmbEncryption.PREFERRED, true, false, false, true))
        assertFalse(SigningPolicy.shouldRemember(SmbEncryption.PREFERRED, false, true, false, true))
        assertFalse(SigningPolicy.shouldRemember(SmbEncryption.PREFERRED, false, false, true, true))
        assertFalse(SigningPolicy.shouldRemember(SmbEncryption.REQUIRED, false, false, false, true))
        assertFalse(SigningPolicy.shouldRemember(SmbEncryption.PREFERRED, false, false, false, false))
    }

    // ---- LoginPause: ein an der Signierung gescheiterter Versuch ist keine Fehlanmeldung ----
    private class MapKv : LoginPauseKv {
        val m = HashMap<String, Long>()
        override fun get(key: String): Long? = m[key]
        override fun put(key: String, value: Long) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
        override fun keys(): Set<String> = m.keys.toSet()
    }

    private val a = "11111111-2222-3333-4444-555555555555"
    private val host = "192.168.1.20"

    private class FakeTransport(val guid: String, val authError: Exception?) : PcTransport<String> {
        var auths = 0
        override fun connect(host: String): PcLink<String> = object : PcLink<String> {
            override fun serverGuid(): String? = guid
            override fun encryptionAvailable(): Boolean = true
            override fun authenticate(gate: com.sync2pc.app.smb.PcNameGate): String { gate.onChallenge(null); auths++; authError?.let { throw it }; return "session" }
            override fun sessionEncrypted(session: String): Boolean = false
            override fun close() {}
        }
    }

    private class FakeStore(val p: Profile) : PcStore {
        override fun profile(id: Long): Profile? = p
        override fun learn(id: Long, host: String, guid: String, mode: String, names: com.sync2pc.app.sync.PcNames?): Int = 1
        override fun trust(host: String, oldGuid: String, newGuid: String, names: com.sync2pc.app.sync.PcNames?): Int = 1
        override fun renew(host: String, newGuid: String, names: com.sync2pc.app.sync.PcNames): Int = 1
        override fun updateNames(host: String, guid: String, names: com.sync2pc.app.sync.PcNames): Int = 1
    }

    @Test fun signingFailureDoesNotStartTheLoginPause() {
        val pause = LoginPause(MapKv()) { 5_000_000_000_000L }
        val p = Profile(id = 1, smbPath = "\\\\$host\\Fotos", smbUser = "Anna", pcCheck = "GUID", pcGuid = a, pcGuidHost = host)
        val t = FakeTransport(a, unsupported())
        try {
            PcLogin.connect(p, host, t, FakeStore(p), PcAccess.AUTO, false, true, null, true, PcSeen(), pause)
            fail("Signier-Ausnahme erwartet")
        } catch (e: SmbSigningUnsupportedException) { /* ok */ }
        assertFalse("keine Fehlanmeldung", LoginPauseRule.isServerRejection(unsupported()))
        // der nächste automatische Zugriff (z. B. der Rückfall-Versuch) darf sofort anmelden
        val ok = PcLogin.connect(p, host, FakeTransport(a, null), FakeStore(p), PcAccess.AUTO, false, true, null, true, PcSeen(), pause)
        assertEquals("session", ok.session)
    }
}

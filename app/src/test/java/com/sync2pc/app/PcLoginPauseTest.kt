package com.sync2pc.app

import com.sync2pc.app.data.Profile
import com.sync2pc.app.smb.PcLink
import com.sync2pc.app.smb.PcLogin
import com.sync2pc.app.smb.PcSeen
import com.sync2pc.app.smb.PcStore
import com.sync2pc.app.smb.PcTransport
import com.sync2pc.app.smb.SmbGuestSessionException
import com.sync2pc.app.smb.SmbLoginPausedException
import com.sync2pc.app.sync.LoginPause
import com.sync2pc.app.sync.LoginPauseKv
import com.sync2pc.app.sync.LoginPauseRule
import com.sync2pc.app.sync.PcAccess
import com.sync2pc.app.sync.PcDecision
import com.sync2pc.app.sync.PcIdentityException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Pause nach einer Fehlanmeldung an der zentralen Stelle ([PcLogin.connect], SYNC-20261120-517): automatische Zugriffe senden nach einer
 * abgelehnten Anmeldung keine Zugangsdaten und verbinden nicht einmal; vom Benutzer ausgelöste immer; nur vom Server abgelehnte
 * Anmeldungen lösen aus; Erfolg hebt auf.
 */
class PcLoginPauseTest {

    private val a = "11111111-2222-3333-4444-555555555555"
    private val host = "192.168.1.20"
    private val h = 3600_000L
    private var now = 5_000_000_000_000L

    private class MapKv : LoginPauseKv {
        val m = HashMap<String, Long>()
        override fun get(key: String): Long? = m[key]
        override fun put(key: String, value: Long) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
        override fun keys(): Set<String> = m.keys.toSet()
    }

    private val pause = LoginPause(MapKv()) { now }

    /** Verbindung, deren Anmeldung das gesetzte Ergebnis liefert (null = gelingt) */
    private class FakeTransport(val guid: String?, var authError: Exception? = null) : PcTransport<String> {
        var connects = 0
        var auths = 0
        override fun connect(host: String): PcLink<String> {
            connects++
            return object : PcLink<String> {
                override fun serverGuid(): String? = guid
                override fun encryptionAvailable(): Boolean = true
                override fun authenticate(gate: com.sync2pc.app.smb.PcNameGate): String { gate.onChallenge(null); auths++; authError?.let { throw it }; return "session" }
                override fun sessionEncrypted(session: String): Boolean = true
                override fun close() {}
            }
        }
    }

    private class FakeStore(var db: Profile?) : PcStore {
        override fun profile(id: Long): Profile? = db
        override fun learn(id: Long, host: String, guid: String, mode: String, names: com.sync2pc.app.sync.PcNames?): Int = 1
        override fun trust(host: String, oldGuid: String, newGuid: String, names: com.sync2pc.app.sync.PcNames?): Int = 1
        override fun renew(host: String, newGuid: String, names: com.sync2pc.app.sync.PcNames): Int = 1
        override fun updateNames(host: String, guid: String, names: com.sync2pc.app.sync.PcNames): Int = 1
    }

    private fun profile(id: Long = 1, user: String = "Anna", share: String = "Fotos") =
        Profile(id = id, smbPath = "\\\\$host\\$share", smbUser = user, pcCheck = "GUID", pcGuid = a, pcGuidHost = host)

    private fun connect(
        p: Profile, t: PcTransport<String>, access: PcAccess, authenticate: Boolean = true, withPause: Boolean = true,
        store: PcStore? = FakeStore(p),
    ) = PcLogin.connect(p, host, t, store, access, false, true, null, authenticate, PcSeen(), if (withPause) pause else null)

    private fun rejected() = IOException("STATUS_LOGON_FAILURE")

    private fun expectPaused(block: () -> Unit) {
        try { block(); fail("SmbLoginPausedException erwartet") } catch (e: SmbLoginPausedException) { assertEquals(host, e.host) }
    }

    @Test fun automaticAccessAfterAFailedLoginSendsNothingAndDoesNotEvenConnect() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail("Fehlanmeldung erwartet") } catch (e: IOException) {}
        assertEquals(1, t.auths)
        val connects = t.connects
        expectPaused { connect(p, t, PcAccess.AUTO) }
        assertEquals("keine weitere Anmeldung", 1, t.auths)
        assertEquals("nicht einmal verbunden", connects, t.connects)
    }

    @Test fun otherProfilesOfTheSameAccountAreBlockedToo() {
        val t = FakeTransport(a, rejected())
        try { connect(profile(1, share = "Fotos"), t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        expectPaused { connect(profile(2, share = "Dokumente"), t, PcAccess.AUTO) }
        assertEquals(1, t.auths)
    }

    @Test fun anotherAccountIsNotBlocked() {
        val t = FakeTransport(a, rejected())
        try { connect(profile(1, user = "Anna"), t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        t.authError = null
        val c = connect(profile(2, user = "Ben"), t, PcAccess.AUTO)
        assertEquals("session", c.session)
        assertEquals(2, t.auths)
    }

    @Test fun userAccessTriesImmediatelyAndAFailureSetsTheTimeAnew() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        val key = LoginPauseRule.keyOf(p)
        val first = pause.last(key)
        now += 10 * h
        try { connect(p, t, PcAccess.USER); fail() } catch (e: IOException) {}
        assertEquals("von Hand versucht", 2, t.auths)
        assertEquals(now, pause.last(key))
        assertTrue(first != pause.last(key))
        now += 20 * h
        expectPaused { connect(p, t, PcAccess.AUTO) }
    }

    @Test fun setupAccessIsNeverBlockedAndRecordsToo() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        try { connect(p, t, PcAccess.SETUP); fail() } catch (e: IOException) {}
        assertEquals(2, t.auths)
    }

    @Test fun successLiftsThePause() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        t.authError = null
        assertEquals("session", connect(p, t, PcAccess.USER).session)
        assertNull(pause.last(LoginPauseRule.keyOf(p)))
        assertEquals("session", connect(p, t, PcAccess.AUTO).session)
    }

    @Test fun oneAutomaticAttemptAfter24HoursThenPausedAgain() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        now += 24 * h - 1
        expectPaused { connect(p, t, PcAccess.AUTO) }
        now += 1
        try { connect(p, t, PcAccess.AUTO); fail("ein Versuch nach 24 Stunden") } catch (e: IOException) {}
        assertEquals(2, t.auths)
        expectPaused { connect(p, t, PcAccess.AUTO) }
    }

    @Test fun clockSetBackCountsAsExpired() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        now -= 48 * h
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        assertEquals(2, t.auths)
    }

    @Test fun rejectedGuestSessionPausesToo() {
        val t = FakeTransport(a, SmbGuestSessionException())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: SmbGuestSessionException) {}
        expectPaused { connect(p, t, PcAccess.AUTO) }
    }

    @Test fun networkErrorsDoNotPause() {
        val t = FakeTransport(a, SocketTimeoutException("timeout"))
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: SocketTimeoutException) {}
        assertNull(pause.last(LoginPauseRule.keyOf(p)))
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: SocketTimeoutException) {}
        assertEquals(2, t.auths)
    }

    @Test fun otherServerErrorsDoNotPause() {
        val t = FakeTransport(a, IOException("STATUS_ACCESS_DENIED"))
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        assertNull(pause.last(LoginPauseRule.keyOf(p)))
    }

    @Test fun unrecognisedPcSendsNothingAndDoesNotPause() {
        val t = FakeTransport("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee")
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: PcIdentityException) { assertEquals(PcDecision.CHANGED, e.decision) }
        assertEquals(0, t.auths)
        assertNull(pause.last(LoginPauseRule.keyOf(p)))
    }

    @Test fun negotiationOnlyCheckIsNotBlockedByThePause() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        try { connect(p, t, PcAccess.AUTO); fail() } catch (e: IOException) {}
        val c = connect(p, t, PcAccess.AUTO, authenticate = false)
        assertEquals(PcDecision.ALLOW, c.decision)
        assertEquals("keine Zugangsdaten gesendet", 1, t.auths)
    }

    @Test fun withoutPauseNothingChanges() {
        val t = FakeTransport(a, rejected())
        val p = profile()
        repeat(3) { try { connect(p, t, PcAccess.AUTO, withPause = false); fail() } catch (e: IOException) {} }
        assertEquals(3, t.auths)
        assertFalse(pause.isPaused(LoginPauseRule.keyOf(p)))
    }
}

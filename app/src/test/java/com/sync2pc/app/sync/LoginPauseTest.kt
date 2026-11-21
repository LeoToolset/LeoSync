package com.sync2pc.app.sync

import com.sync2pc.app.data.CredentialUnreadableException
import com.sync2pc.app.data.Profile
import com.sync2pc.app.smb.SmbEncryptionUnavailableException
import com.sync2pc.app.smb.SmbGuestSessionException
import com.sync2pc.app.smb.SmbLoginPausedException
import com.sync2pc.app.smb.SmbSigningRejectedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.SocketTimeoutException

/**
 * Pause nach einer Fehlanmeldung (SYNC-20261120-517): reine Regel ([LoginPauseRule]), Zustand ([LoginPause] mit Fake-Speicher und
 * eigener Uhr), Schlüsselbildung wie die Meldungsgruppe und Erkennung der abgelehnten Anmeldung.
 */
class LoginPauseTest {

    private val h = 3600_000L
    private val day = 24 * h

    private class MapKv : LoginPauseKv {
        val m = HashMap<String, Long>()
        override fun get(key: String): Long? = m[key]
        override fun put(key: String, value: Long) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
        override fun keys(): Set<String> = m.keys.toSet()
    }

    private var now = 1_000_000_000_000L
    private val kv = MapKv()
    private val pause = LoginPause(kv) { now }

    private fun profile(id: Long = 1, path: String = "\\\\192.168.1.20\\Fotos", user: String = "Anna", domain: String = "", guid: String = "") =
        Profile(id = id, smbPath = path, smbUser = user, smbDomain = domain, pcGuid = guid)

    private val key = LoginPauseRule.keyOf(profile())

    // ---- Regel (rein) -----------------------------------------------------------------------

    @Test fun noFailureNoPause() {
        assertFalse(LoginPauseRule.paused(null, now))
    }

    @Test fun pausedUntilExactly24Hours() {
        val last = now
        assertTrue("gleich nach dem Fehlversuch", LoginPauseRule.paused(last, last))
        assertTrue("1 ms vor Ablauf", LoginPauseRule.paused(last, last + day - 1))
        assertFalse("genau 24 Stunden: abgelaufen", LoginPauseRule.paused(last, last + day))
        assertFalse("danach", LoginPauseRule.paused(last, last + day + 1))
    }

    @Test fun clockSetBackCountsAsExpired() {
        assertFalse(LoginPauseRule.paused(now + 5 * h, now))
        assertFalse(LoginPauseRule.paused(now + 1, now))
    }

    @Test fun userAccessAlwaysTriesImmediately() {
        assertTrue(LoginPauseRule.mayAttempt(automatic = false, last = now, now = now))
        assertFalse(LoginPauseRule.mayAttempt(automatic = true, last = now, now = now))
        assertTrue(LoginPauseRule.mayAttempt(automatic = true, last = null, now = now))
        assertTrue(LoginPauseRule.mayAttempt(automatic = true, last = now - day, now = now))
    }

    @Test fun onlyBackgroundAccessIsAutomatic() {
        assertTrue(LoginPauseRule.isAutomatic(PcAccess.AUTO))
        assertFalse(LoginPauseRule.isAutomatic(PcAccess.USER))
        assertFalse(LoginPauseRule.isAutomatic(PcAccess.SETUP))
    }

    // ---- Zustand ----------------------------------------------------------------------------

    @Test fun failurePausesAutomaticOnlyAndExpiresAfter24Hours() {
        assertTrue(pause.mayAttempt(key, PcAccess.AUTO))
        pause.recordFailure(key)
        assertTrue(pause.isPaused(key))
        assertFalse(pause.mayAttempt(key, PcAccess.AUTO))
        assertTrue("von Hand immer sofort", pause.mayAttempt(key, PcAccess.USER))
        assertTrue(pause.mayAttempt(key, PcAccess.SETUP))
        now += day - 1
        assertFalse(pause.mayAttempt(key, PcAccess.AUTO))
        now += 1
        assertTrue("nach 24 Stunden genau ein automatischer Versuch", pause.mayAttempt(key, PcAccess.AUTO))
    }

    @Test fun failedRetryAfter24HoursPausesAgainFor24Hours() {
        pause.recordFailure(key)
        now += day
        assertTrue(pause.mayAttempt(key, PcAccess.AUTO))
        pause.recordFailure(key) // der Versuch scheitert
        assertFalse(pause.mayAttempt(key, PcAccess.AUTO))
        now += day - 1
        assertFalse(pause.mayAttempt(key, PcAccess.AUTO))
        now += 1
        assertTrue(pause.mayAttempt(key, PcAccess.AUTO))
    }

    @Test fun successLiftsThePause() {
        pause.recordFailure(key)
        pause.clear(key)
        assertFalse(pause.isPaused(key))
        assertNull(pause.last(key))
        assertTrue(pause.mayAttempt(key, PcAccess.AUTO))
    }

    @Test fun savingCredentialsLiftsThePauseOnlyForThisAccount() {
        val other = LoginPauseRule.keyOf(profile(user = "Ben"))
        pause.recordFailure(key); pause.recordFailure(other)
        pause.clear(key)
        assertFalse(pause.isPaused(key))
        assertTrue(pause.isPaused(other))
    }

    @Test fun failureByHandSetsTheTimeAnew() {
        pause.recordFailure(key)
        val first = pause.last(key)
        now += 10 * h
        assertTrue(pause.mayAttempt(key, PcAccess.USER)) // von Hand versucht
        pause.recordFailure(key)                         // und scheitert
        assertEquals(now, pause.last(key))
        assertNotEquals(first, pause.last(key))
        now += 20 * h // 30 Stunden nach dem ersten, aber nur 20 nach dem neuen Fehlversuch
        assertFalse(pause.mayAttempt(key, PcAccess.AUTO))
    }

    @Test fun clockSetBackDoesNotPauseForever() {
        pause.recordFailure(key)
        now -= 3 * day
        assertFalse(pause.isPaused(key))
        assertTrue(pause.mayAttempt(key, PcAccess.AUTO))
    }

    @Test fun pruneRemovesEntriesWithoutProfileAndExpiredOnes() {
        val gone = LoginPauseRule.keyOf(profile(user = "Weg"))
        val old = LoginPauseRule.keyOf(profile(user = "Alt"))
        pause.recordFailure(old)
        now += day + 1
        pause.recordFailure(key); pause.recordFailure(gone)
        pause.prune(setOf(key, old))
        assertTrue(pause.isPaused(key))
        assertNull("kein Profil mehr", pause.last(gone))
        assertNull("abgelaufen", pause.last(old))
    }

    @Test fun storedKeyDoesNotContainTheUserName() {
        pause.recordFailure(key)
        assertEquals(1, kv.m.size)
        val stored = kv.m.keys.single()
        assertFalse(stored.contains("anna", ignoreCase = true))
        assertFalse(stored.contains("192.168"))
    }

    // ---- Schlüssel wie die Meldungsgruppe ---------------------------------------------------

    @Test fun keyIsTheGroupKeyOfTheLoginProblem() {
        for (p in listOf(profile(), profile(guid = "AAAA-BBBB"), profile(user = " Anna ", domain = "WORK"), profile(path = "smb://NAS/Share/x"))) {
            val problem = ProblemFactory.of(p, ProblemKind.LOGIN)
            assertEquals(ProblemGrouping.keyOf(problem), LoginPauseRule.keyOf(p))
        }
    }

    @Test fun sameAccountOnSamePcSharesOneKeyAcrossProfilesAndShares() {
        val a = profile(id = 1, path = "\\\\192.168.1.20\\Fotos")
        val b = profile(id = 2, path = "\\\\192.168.1.20\\Dokumente\\Ordner")
        val c = profile(id = 3, path = "\\\\192.168.1.20\\Fotos", user = "ANNA ")
        assertEquals(LoginPauseRule.keyOf(a), LoginPauseRule.keyOf(b))
        assertEquals(LoginPauseRule.keyOf(a), LoginPauseRule.keyOf(c))
    }

    @Test fun otherAccountOrPcOrDomainIsAnotherKey() {
        val base = LoginPauseRule.keyOf(profile())
        assertNotEquals(base, LoginPauseRule.keyOf(profile(user = "Ben")))
        assertNotEquals(base, LoginPauseRule.keyOf(profile(domain = "WORK")))
        assertNotEquals(base, LoginPauseRule.keyOf(profile(path = "\\\\192.168.1.21\\Fotos")))
        assertNotEquals(base, LoginPauseRule.keyOf(profile(guid = "aaaa")))
    }

    @Test fun storedPcIdentityWinsOverHostLikeInTheGroup() {
        val a = profile(path = "\\\\192.168.1.20\\Fotos", guid = "ABCD")
        val b = profile(path = "\\\\pc-anna\\Fotos", guid = "abcd")
        assertEquals(LoginPauseRule.keyOf(a), LoginPauseRule.keyOf(b))
    }

    // ---- Auslöser: nur vom Server abgelehnte Anmeldung ----------------------------------------

    @Test fun serverRejectionsTriggerThePause() {
        for (s in listOf("STATUS_LOGON_FAILURE", "STATUS_WRONG_PASSWORD", "STATUS_ACCOUNT_RESTRICTION",
            "STATUS_ACCOUNT_LOCKED_OUT", "STATUS_PASSWORD_EXPIRED", "STATUS_ACCOUNT_DISABLED")) {
            assertTrue(s, LoginPauseRule.isServerRejection(IOException(s)))
            assertTrue("$s als Ursache", LoginPauseRule.isServerRejection(IOException("x", RuntimeException(s))))
        }
    }

    @Test fun rejectedGuestSessionTriggersThePause() {
        assertTrue(LoginPauseRule.isServerRejection(SmbGuestSessionException()))
    }

    @Test fun otherFailuresNeverTriggerThePause() {
        assertFalse(LoginPauseRule.isServerRejection(SocketTimeoutException("timeout")))
        assertFalse(LoginPauseRule.isServerRejection(java.net.UnknownHostException("pc")))
        assertFalse(LoginPauseRule.isServerRejection(IOException("STATUS_ACCESS_DENIED")))
        assertFalse(LoginPauseRule.isServerRejection(IOException("STATUS_BAD_NETWORK_NAME")))
        assertFalse(LoginPauseRule.isServerRejection(PcIdentityException(PcDecision.UNKNOWN, "pc")))
        assertFalse(LoginPauseRule.isServerRejection(SmbEncryptionUnavailableException("pc")))
        assertFalse(LoginPauseRule.isServerRejection(SmbSigningRejectedException()))
        assertFalse(LoginPauseRule.isServerRejection(CredentialUnreadableException()))
        assertFalse(LoginPauseRule.isServerRejection(IllegalStateException("kaputt")))
    }

    @Test fun thePauseItselfIsNeverATrigger() {
        assertFalse(LoginPauseRule.isServerRejection(SmbLoginPausedException("pc")))
        assertFalse(LoginPauseRule.isServerRejection(RuntimeException("x", SmbLoginPausedException("pc"))))
    }

    @Test fun pausedExceptionIsNoNetworkError() {
        assertFalse(isNetworkError(SmbLoginPausedException("pc")))
    }

    // ---- Meldungen ---------------------------------------------------------------------------

    @Test fun notifyOnlyAtTheFirstFailureOfAnAutomaticRun() {
        assertTrue(LoginPauseRule.shouldNotify(manual = false, previous = null))
        assertTrue(LoginPauseRule.shouldNotify(manual = false, previous = ProblemKind.PARTIAL))
        assertFalse(LoginPauseRule.shouldNotify(manual = false, previous = ProblemKind.LOGIN))
        assertFalse(LoginPauseRule.shouldNotify(manual = false, previous = ProblemKind.GUEST))
        assertTrue("von Hand immer", LoginPauseRule.shouldNotify(manual = true, previous = ProblemKind.LOGIN))
    }

    @Test fun skippedProfileKeepsOrGetsTheLoginMessage() {
        val p = profile(id = 2, path = "\\\\192.168.1.20\\Dokumente")
        val login = ProblemFactory.of(p, ProblemKind.LOGIN)
        assertNull("bestehende Meldung bleibt", LoginPauseRule.skippedKind(p, login, emptyList()))
        assertNull(LoginPauseRule.skippedKind(p, ProblemFactory.of(p, ProblemKind.GUEST), emptyList()))
        assertEquals(ProblemKind.LOGIN, LoginPauseRule.skippedKind(p, null, emptyList()))
        assertEquals(ProblemKind.LOGIN, LoginPauseRule.skippedKind(p, ProblemFactory.of(p, ProblemKind.PARTIAL), emptyList()))
        assertEquals(ProblemKind.LOGIN, LoginPauseRule.skippedKind(p, ProblemFactory.of(p, ProblemKind.PC_UNREACHABLE), emptyList()))
    }

    @Test fun skippedProfileAdoptsTheKindOfTheSameAccount() {
        val first = profile(id = 1)
        val second = profile(id = 2, path = "\\\\192.168.1.20\\Dokumente")
        val otherAccount = profile(id = 3, user = "Ben")
        assertEquals(ProblemKind.GUEST,
            LoginPauseRule.skippedKind(second, null, listOf(ProblemFactory.of(first, ProblemKind.GUEST))))
        assertEquals(ProblemKind.LOGIN,
            LoginPauseRule.skippedKind(second, null, listOf(ProblemFactory.of(otherAccount, ProblemKind.GUEST))))
    }
}

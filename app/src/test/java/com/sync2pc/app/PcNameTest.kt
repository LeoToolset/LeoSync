package com.sync2pc.app

import com.sync2pc.app.R
import com.sync2pc.app.data.Profile
import com.sync2pc.app.smb.PcLink
import com.sync2pc.app.smb.PcLogin
import com.sync2pc.app.smb.PcNameGate
import com.sync2pc.app.smb.PcNameRejectedException
import com.sync2pc.app.smb.PcSeen
import com.sync2pc.app.smb.PcStore
import com.sync2pc.app.smb.PcTransport
import com.sync2pc.app.sync.LoginPause
import com.sync2pc.app.sync.PcAccess
import com.sync2pc.app.sync.PcCheckMode
import com.sync2pc.app.sync.PcDecision
import com.sync2pc.app.sync.PcFinder
import com.sync2pc.app.sync.PcIdentity
import com.sync2pc.app.sync.PcIdentityException
import com.sync2pc.app.sync.PcNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Rechnername als zweites Merkmal (SYNC-20261126-627): Regel, Abbruch vor der Anmeldeantwort, stille Erneuerung, Suche */
class PcNameTest {

    private val a = "11111111-2222-3333-4444-555555555555"
    private val b = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
    private val host = "192.168.1.20"
    private val pc = PcNames("WOHNZIMMER", "wohnzimmer.local")
    private val other = PcNames("FREMD", "fremd.local")

    @Test fun decisionTable() {
        fun d(seen: String?, name: String, access: PcAccess, stored: String = a) =
            PcIdentity.decide(PcCheckMode.GUID, stored, host, host, seen, access, true, name)
        for (access in PcAccess.values()) {
            assertEquals(PcDecision.ALLOW, d(a, "", access))
            assertEquals(PcDecision.ALLOW, d(a, "X", access))
            assertEquals(PcDecision.CHECK_NAME, d(b, "X", access))
            assertEquals(PcDecision.CHANGED, d(b, "", access))
            assertEquals(PcDecision.NO_ID, d(null, "X", access))
        }
        assertEquals(PcDecision.UNKNOWN, d(b, "X", PcAccess.AUTO, stored = ""))
        assertFalse(PcDecision.CHECK_NAME.mayAuthenticate)
    }

    @Test fun namesMatchOnlyWithStoredNameAndEqualDns() {
        assertTrue(PcIdentity.namesMatch("WOHNZIMMER", "Wohnzimmer.local", "wohnzimmer", "wohnzimmer.LOCAL"))
        assertTrue(PcIdentity.namesMatch("NAS", "", "nas", ""))
        assertFalse(PcIdentity.namesMatch("", "", "", ""))
        assertFalse(PcIdentity.namesMatch("NAS", "", "NAS", "nas.fritz.box"))
        assertFalse(PcIdentity.namesMatch("NAS", "nas.local", "NAS", ""))
        assertFalse(PcIdentity.namesMatch("NAS", "nas.local", "NAS2", "nas.local"))
        assertNull(PcNames.of("  ", "x.local"))
        assertNull(PcNames.of("a\u0001b", ""))
        assertEquals(PcNames("A", ""), PcNames.of(" A\u0000", null))
    }

    // ---- Anmeldeablauf mit Fake-Verbindung -------------------------------------------------------

    private val log = ArrayList<String>()

    /** [names] = Namen in der Challenge; [reach] false: die Challenge wird nie erreicht */
    private inner class Transport(
        var guid: String, var names: PcNames?, var reach: Boolean = true, var authError: Exception? = null,
        var queryError: Exception? = null,
        /** Versionsfeld der Challenge meldet Windows / Versuch mit Signierpflicht / Sitzung signiert oder verschlüsselt */
        var windows: Boolean = true, var signing: Boolean = true, var secured: Boolean = true,
    ) : PcTransport<String> {
        var connects = 0
        override fun connect(host: String): PcLink<String> {
            val n = ++connects
            return object : PcLink<String> {
                override fun serverGuid() = guid
                override fun encryptionAvailable() = true
                override fun authenticate(gate: PcNameGate): String {
                    if (reach && !gate.onChallenge(names, windows)) throw RuntimeException(PcNameRejectedException())
                    log += "antwort#$n" // hier würde die Anmeldeantwort gesendet
                    authError?.let { throw it }
                    return "session"
                }
                override fun queryNames(gate: PcNameGate) {
                    log += "abfrage#$n"
                    queryError?.let { throw it }
                    if (!reach) return
                    if (!gate.onChallenge(names, windows)) throw RuntimeException(PcNameRejectedException())
                    log += "antwort#$n"
                }
                override fun sessionEncrypted(session: String) = true
                override fun signingRequested() = signing
                override fun sessionSecured(session: String) = secured
                override fun close() { log += "close#$n" }
            }
        }
    }

    private inner class Store(var db: Profile) : PcStore {
        val calls = ArrayList<String>()
        override fun profile(id: Long) = db
        override fun learn(id: Long, host: String, guid: String, mode: String, names: PcNames?): Int { calls += "learn $guid ${names?.netBios}"; return 1 }
        override fun trust(host: String, oldGuid: String, newGuid: String, names: PcNames?): Int { calls += "trust $newGuid ${names?.netBios}"; return 1 }
        override fun renew(host: String, newGuid: String, names: PcNames): Int { calls += "renew $newGuid ${names.netBios}"; return 1 }
        override fun updateNames(host: String, guid: String, names: PcNames): Int { calls += "names $guid ${names.netBios}"; return 1 }
    }

    private fun profile(names: PcNames? = pc, guid: String = a) = Profile(
        id = 1, smbPath = "\\\\$host\\Fotos", smbUser = "u", pcCheck = "GUID", pcGuid = guid, pcGuidHost = host,
        pcName = names?.netBios.orEmpty(), pcDnsName = names?.dns.orEmpty(),
    )

    private fun run(
        t: Transport, s: Store, access: PcAccess = PcAccess.AUTO, authenticate: Boolean = true, seen: PcSeen? = null,
        ask: ((String, String, String) -> Boolean)? = null, pause: LoginPause? = null, p: Profile = s.db,
        askedSent: MutableList<Boolean> = mutableListOf(),
    ) = PcLogin.connect(
        p, host, t, s, access, false, true,
        ask?.let { f -> { h: String, o: String, n: String, sent: Boolean -> askedSent += sent; f(h, o, n) } },
        authenticate, seen, pause,
    )

    private fun rejected(block: () -> Unit) {
        try { block(); fail("PcIdentityException erwartet") } catch (e: PcIdentityException) { assertEquals(PcDecision.CHANGED, e.decision) }
        assertFalse("Anmeldeantwort gesendet: $log", log.any { it.startsWith("antwort") })
    }

    @Test fun sameNameNewIdSignsInAndRenewsOnlyAtCommit() {
        for (access in PcAccess.values()) {
            val s = Store(profile())
            var asked = false
            val c = run(Transport(b, PcNames("wohnzimmer", "WOHNZIMMER.local")), s, access, ask = { _, _, _ -> asked = true; true })
            assertEquals("session", c.session)
            assertFalse("keine Rückfrage", asked)
            assertTrue("vor commit nichts gespeichert", s.calls.isEmpty())
            PcLogin.commit(c, s)
            assertEquals(listOf("renew $b wohnzimmer"), s.calls)
        }
    }

    @Test fun otherOrMissingNameNeverSendsTheResponse() {
        for (names in listOf(other, null, PcNames(pc.netBios, ""))) for (access in listOf(PcAccess.AUTO, PcAccess.USER, PcAccess.SETUP)) {
            log.clear()
            val s = Store(profile())
            rejected { run(Transport(b, names), s, access) }
            assertTrue(log.contains("close#1"))
            assertTrue(s.calls.isEmpty())
        }
    }

    // ---- SYNC-20261126-639: nur Windows, nur signierte oder verschlüsselte Sitzung ------------------

    @Test fun notWindowsNeverSendsTheResponse() {
        for (access in PcAccess.values()) {
            log.clear()
            val s = Store(profile())
            rejected { run(Transport(b, pc, windows = false), s, access) }
            assertTrue(s.calls.isEmpty())
        }
    }

    @Test fun fallbackWithoutSigningNeverRenewsAndSendsNothing() {
        for (access in PcAccess.values()) {
            log.clear()
            val s = Store(profile())
            rejected { run(Transport(b, pc, signing = false), s, access) }
            assertTrue(s.calls.isEmpty())
        }
    }

    @Test fun unsignedAndUnencryptedSessionIsClosedWithoutRenewal() {
        for (access in PcAccess.values()) {
            log.clear()
            val s = Store(profile())
            try {
                run(Transport(b, pc, secured = false), s, access)
                fail("PcIdentityException erwartet")
            } catch (e: PcIdentityException) { assertEquals(PcDecision.CHANGED, e.decision) }
            assertEquals(listOf("antwort#1", "close#1"), log)
            assertTrue(s.calls.isEmpty())
        }
    }

    /** SYNC-20261127-652: Wurde schon angemeldet, behauptet die Meldung nicht «nichts gesendet» */
    @Test fun onlyAnAlreadySentSignInChangesTheMessage() {
        fun failure(t: Transport, access: PcAccess, ask: ((String, String, String) -> Boolean)? = null): PcIdentityException = try {
            run(t, Store(profile()), access, ask = ask); throw AssertionError("PcIdentityException erwartet")
        } catch (e: PcIdentityException) { e }

        val unsecured = failure(Transport(b, pc, secured = false), PcAccess.AUTO)
        assertTrue(unsecured.afterLogin)
        assertEquals(R.string.smb_err_pc_changed_unprotected, unsecured.messageId)
        // Rückfrage im Profil-Editor abgelehnt: die Anmeldung war trotzdem schon gesendet
        assertTrue(failure(Transport(b, pc, secured = false), PcAccess.SETUP) { _, _, _ -> false }.afterLogin)
        // Abweisung vor der Anmeldeantwort: bisherige Meldung
        for (t in listOf(Transport(b, other), Transport(b, pc, windows = false), Transport(b, pc, signing = false))) {
            val before = failure(t, PcAccess.AUTO)
            assertFalse(before.afterLogin)
            assertEquals(R.string.smb_err_pc_changed, before.messageId)
        }
    }

    /** Profil-Editor: statt stiller Übernahme die ausdrückliche Rückfrage; erst die Bestätigung speichert */
    @Test fun setupAsksWhenSilentRenewalIsNotAllowed() {
        for (t in listOf(Transport(b, pc, windows = false), Transport(b, pc, signing = false), Transport(b, pc, secured = false))) {
            log.clear()
            val s = Store(profile())
            var asked = 0
            val c = run(t, s, PcAccess.SETUP, ask = { _, _, _ -> asked++; true })
            assertEquals(1, asked)
            PcLogin.commit(c, s)
            assertEquals(listOf("trust $b WOHNZIMMER"), s.calls)
        }
    }

    /** SYNC-20261127-659: Der Dialog sagt nur dann «schon gesendet», wenn die Anmeldeantwort wirklich draussen ist */
    @Test fun questionKnowsWhetherTheSignInWasAlreadySent() {
        for ((t, expected) in listOf(
            Transport(b, pc, windows = false) to false, Transport(b, pc, signing = false) to false,
            Transport(b, other) to false, Transport(b, pc, secured = false) to true,
        )) {
            val sent = mutableListOf<Boolean>()
            run(t, Store(profile()), PcAccess.SETUP, ask = { _, _, _ -> true }, askedSent = sent)
            assertEquals(listOf(expected), sent)
        }
    }

    /** Signier-Rückfall: Der erste Versuch hat gesendet; die Rückfrage im zweiten erfährt das und kommt nur einmal */
    @Test fun fallbackQuestionReportsTheEarlierSignInAndIsAskedOnce() {
        for (earlier in listOf(false, true)) {
            var fellBack = false
            val seen = mutableListOf<Boolean>()
            val ask = PcLogin.askOnce({ _, _, _, sent -> seen += sent; true }) { fellBack }
            fellBack = earlier
            assertTrue(ask(host, a, b, false))
            assertTrue(ask(host, a, b, false))
            assertEquals(listOf(earlier), seen)
        }
    }

    /** Dieselbe Kennung: kein neues Vertrauen nötig, Gerätetyp und Signierung ändern nichts */
    @Test fun knownIdStaysAllowedForEveryDevice() {
        val s = Store(profile())
        val c = run(Transport(a, pc, windows = false, signing = false, secured = false), s)
        assertEquals("session", c.session)
    }

    @Test fun precheckNotWindowsIsChangedEvenWithEqualName() {
        assertEquals(PcDecision.CHANGED, run(Transport(b, pc, windows = false), Store(profile()), authenticate = false).decision)
        assertFalse(log.any { it.startsWith("antwort") })
    }

    @Test fun precheckWithoutUserNameIsChangedWithoutAskingTheName() {
        val s = Store(profile().copy(smbUser = ""))
        assertEquals(PcDecision.CHANGED, run(Transport(b, pc), s, authenticate = false).decision)
        assertTrue(log.none { it.startsWith("abfrage") || it.startsWith("antwort") })
    }

    @Test fun sessionWithoutPassingTheGateIsRefused() {
        val s = Store(profile())
        try {
            run(Transport(b, pc, reach = false), s)
            fail("PcIdentityException erwartet")
        } catch (e: PcIdentityException) { assertEquals(PcDecision.CHANGED, e.decision) }
        assertTrue(log.contains("close#1"))
        assertTrue(s.calls.isEmpty())
    }

    @Test fun failedLoginRenewsNothing() {
        val s = Store(profile())
        try { run(Transport(b, pc, authError = java.io.IOException("abgelehnt")), s); fail() } catch (e: java.io.IOException) { }
        assertTrue(s.calls.isEmpty())
    }

    @Test fun rejectionDoesNotStartTheLoginPause() {
        val kv = object : com.sync2pc.app.sync.LoginPauseKv {
            val map = HashMap<String, Long>()
            override fun get(key: String): Long? = map[key]
            override fun put(key: String, value: Long) { map[key] = value }
            override fun remove(key: String) { map.remove(key) }
            override fun keys(): Set<String> = map.keys.toSet()
        }
        val pause = LoginPause(kv) { 5_000_000_000_000L }
        rejected { run(Transport(b, other), Store(profile()), pause = pause) }
        assertTrue(kv.map.isEmpty())
    }

    @Test fun setupAsksOnlyWhenTheNameDiffersToo() {
        val s = Store(profile())
        var asked = 0
        val t = Transport(b, other)
        val c = run(t, s, PcAccess.SETUP, ask = { _, o, n -> asked++; assertEquals(a, o); assertEquals(b, n); true })
        assertEquals(1, asked)
        assertEquals(2, t.connects)
        assertEquals("Antwort erst nach der Bestätigung", listOf("close#1", "antwort#2"), log)
        PcLogin.commit(c, s)
        assertEquals(listOf("trust $b FREMD"), s.calls)
        log.clear()
        rejected { run(Transport(b, other), Store(profile()), PcAccess.SETUP, ask = { _, _, _ -> false }) }
    }

    @Test fun withoutStoredNameBehavesAsBefore() {
        rejected { run(Transport(b, pc), Store(profile(names = null))) }
        assertTrue(log.none { it.startsWith("abfrage") })
    }

    @Test fun namesAreLearnedOrUpdatedWhenTheIdMatches() {
        for ((stored, expected) in listOf(null to listOf("names $a WOHNZIMMER"), other to listOf("names $a WOHNZIMMER"), pc to emptyList())) {
            val s = Store(profile(names = stored))
            PcLogin.commit(run(Transport(a, pc), s), s)
            assertEquals(expected, s.calls)
        }
        // Namen nicht lesbar: anmelden wie bisher, nichts überschreiben
        val s = Store(profile())
        val c = run(Transport(a, null), s)
        assertEquals("session", c.session)
        PcLogin.commit(c, s)
        assertTrue(s.calls.isEmpty())
    }

    @Test fun firstLearningStoresTheNamesWithTheId() {
        val s = Store(profile(names = null, guid = ""))
        val c = PcLogin.connect(s.db, host, Transport(a, pc), s, PcAccess.SETUP, true, true, null, true)
        assertTrue(s.calls.isEmpty())
        PcLogin.commit(c, s)
        assertEquals(listOf("learn $a WOHNZIMMER"), s.calls)
    }

    @Test fun requiredEncryptionStillBlocksBeforeTheResponse() {
        val s = Store(profile().copy(smbEncryption = com.sync2pc.app.data.SmbEncryption.REQUIRED.name))
        val inner = Transport(b, pc)
        val noEncryption = object : PcTransport<String> {
            override fun connect(host: String): PcLink<String> {
                val l = inner.connect(host)
                return object : PcLink<String> by l { override fun encryptionAvailable() = false }
            }
        }
        for (authenticate in listOf(true, false)) {
            try {
                PcLogin.connect(s.db, host, noEncryption, s, PcAccess.AUTO, false, true, null, authenticate)
                fail("SmbEncryptionUnavailableException erwartet")
            } catch (e: com.sync2pc.app.smb.SmbEncryptionUnavailableException) { }
        }
        assertFalse(log.any { it.startsWith("antwort") })
        assertTrue(s.calls.isEmpty())
    }

    @Test fun precheckWithReadableChallengeButWithoutNameIsChanged() {
        assertEquals(PcDecision.CHANGED, run(Transport(b, null), Store(profile()), authenticate = false).decision)
    }

    @Test fun unsavedHostChangeNeverRenews() {
        val s = Store(profile().copy(smbPath = "\\\\10.0.0.9\\Fotos"))
        val c = run(Transport(b, pc), s, PcAccess.SETUP, p = profile())
        PcLogin.commit(c, s)
        assertTrue(s.calls.isEmpty())
    }

    // ---- Vorab-Prüfung ----------------------------------------------------------------------------

    @Test fun precheckAsksTheNameWithoutSigningInAndOncePerHost() {
        val s = Store(profile())
        val t = Transport(b, pc)
        val seen = PcSeen()
        assertEquals(PcDecision.ALLOW, run(t, s, authenticate = false, seen = seen).decision)
        assertEquals(PcDecision.ALLOW, run(t, s, authenticate = false, seen = seen).decision)
        assertEquals(1, log.count { it.startsWith("abfrage") })
        assertEquals(1, t.connects)
        assertFalse(log.any { it.startsWith("antwort") })
        // anderes Profil mit anderem gespeicherten Namen am selben Host: aus dem Zwischenspeicher, eigene Entscheidung
        s.db = profile(names = other)
        assertEquals(PcDecision.CHANGED, run(t, s, authenticate = false, seen = seen).decision)
        assertEquals(1, log.count { it.startsWith("abfrage") })
        assertTrue(s.calls.isEmpty())
    }

    @Test fun precheckForeignNameIsChanged() {
        assertEquals(PcDecision.CHANGED, run(Transport(b, other), Store(profile()), authenticate = false).decision)
        assertTrue(log.contains("close#1"))
    }

    @Test fun precheckNetworkErrorIsThrownOtherFailureLeavesItToTheLogin() {
        try {
            run(Transport(b, pc, queryError = java.net.SocketTimeoutException("aus")), Store(profile()), authenticate = false)
            fail("Netzfehler erwartet")
        } catch (e: java.net.SocketTimeoutException) { }
        log.clear()
        val c = run(Transport(b, pc, queryError = IllegalStateException("nicht möglich")), Store(profile()), authenticate = false)
        assertEquals(PcDecision.ALLOW, c.decision)
        assertTrue(log.contains("close#1"))
    }

    @Test fun precheckNetworkErrorOfTheNameQueryIsAwaitedOncePerHost() {
        val t = Transport(b, pc, queryError = java.net.SocketTimeoutException("aus"))
        val seen = PcSeen()
        repeat(2) {
            try { run(t, Store(profile()), authenticate = false, seen = seen); fail() } catch (e: java.net.SocketTimeoutException) { }
        }
        assertEquals(1, log.count { it.startsWith("abfrage") })
        assertEquals(1, t.connects)
    }

    // ---- «PC neu suchen» -----------------------------------------------------------------------------

    @Test fun rediscoverAcceptsTheNameButOnlyOneHit() {
        fun found(h: String, guid: String?, names: PcNames?, windows: Boolean = true) = PcFinder.Found(h, guid, null, names, windows)
        // Treffer über den Namen nur bei Windows, Treffer über die Kennung für alle Geräte
        assertTrue(PcFinder.decideRediscover(listOf(found("10.0.0.7", b, pc, windows = false)), a, "10.0.0.5", pc) is PcFinder.Rediscover.None)
        assertTrue(PcFinder.decideRediscover(listOf(found("10.0.0.7", a, pc, windows = false)), a, "10.0.0.5", pc) is PcFinder.Rediscover.Moved)
        val one = PcFinder.decideRediscover(listOf(found("10.0.0.7", b, pc), found("10.0.0.8", b, other)), a, "10.0.0.5", pc)
        assertEquals("10.0.0.7", (one as PcFinder.Rediscover.Moved).found.host)
        val two = PcFinder.decideRediscover(listOf(found("10.0.0.7", a, null), found("10.0.0.8", b, pc)), a, "10.0.0.5", pc)
        assertTrue(two is PcFinder.Rediscover.Multiple)
        assertTrue(PcFinder.decideRediscover(listOf(found("10.0.0.7", b, pc)), a, "10.0.0.5", null) is PcFinder.Rediscover.None)
        // ohne lesbare Kennung nie (Anmeldung wäre nicht möglich)
        assertTrue(PcFinder.decideRediscover(listOf(found("10.0.0.7", null, pc)), a, "10.0.0.5", pc) is PcFinder.Rediscover.None)
        assertNotNull(one)
    }
}

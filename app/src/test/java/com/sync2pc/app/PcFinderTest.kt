package com.sync2pc.app

import com.sync2pc.app.data.Profile
import com.sync2pc.app.sync.PcFinder
import com.sync2pc.app.sync.PcFinder.Found
import com.sync2pc.app.sync.PcFinder.Rediscover
import com.sync2pc.app.sync.PcMove
import com.sync2pc.app.sync.ProblemKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/** SYNC-20261125-580: Kandidatenbildung, Suchablauf, Entscheidung «neu suchen» und Hostwechsel der Profile (ohne Android, ohne Netz). */
class PcFinderTest {
    // ---- Kandidaten ----
    @Test fun candidatesOfSlash24SkipOwnAddressNetworkAndBroadcast() {
        val c = PcFinder.candidates("192.168.1.20", 24)
        assertEquals(253, c.size)
        assertFalse("192.168.1.20" in c); assertFalse("192.168.1.0" in c); assertFalse("192.168.1.255" in c)
        assertEquals("192.168.1.1", c.first()); assertEquals("192.168.1.254", c.last())
    }

    @Test fun smallNetworkUsesOnlyItsHosts() {
        assertEquals(listOf("10.0.0.1", "10.0.0.2"), PcFinder.candidates("10.0.0.3", 29).filter { it in listOf("10.0.0.1", "10.0.0.2") })
        val c = PcFinder.candidates("10.0.0.130", 25)
        assertEquals("10.0.0.129", c.first()); assertEquals("10.0.0.254", c.last()); assertEquals(125, c.size)
        assertEquals(1, PcFinder.candidates("10.0.0.1", 30).size) // zwei Geräteadressen, eine ist die eigene
    }

    @Test fun largerNetworkIsLimitedToSlash24AroundOwnAddress() {
        for (prefix in listOf(16, 20, 23, 8)) {
            val c = PcFinder.candidates("172.16.5.77", prefix)
            assertTrue(c.size <= PcFinder.MAX_CANDIDATES)
            assertTrue(c.all { it.startsWith("172.16.5.") })
            assertFalse("172.16.5.77" in c)
        }
    }

    @Test fun invalidInputGivesNoCandidates() {
        assertTrue(PcFinder.candidates("abc", 24).isEmpty())
        assertTrue(PcFinder.candidates("192.168.1.300", 24).isEmpty())
        assertTrue(PcFinder.candidates("192.168.1.1", 31).isEmpty())
        assertTrue(PcFinder.candidates("192.168.1.1", 0).isEmpty())
        assertTrue(PcFinder.candidates("fe80::1", 64).isEmpty())
    }

    // ---- Suchablauf ----
    @Test fun scanCollectsHitsSortedByAddressAndReportsProgress() = runBlocking {
        val progress = AtomicInteger()
        val r = PcFinder.scan(listOf("10.0.0.9", "10.0.0.2", "10.0.0.5"), onProgress = { _, _ -> progress.incrementAndGet() }) { h ->
            if (h == "10.0.0.5") null else Found(h, "g-$h", null)
        }
        assertEquals(listOf("10.0.0.2", "10.0.0.9"), r.found.map { it.host })
        assertEquals(3, progress.get()); assertFalse(r.denied)
    }

    // SYNC-20261128-725: Windows zuoberst, innerhalb beider Gruppen nach Adresse (numerisch)
    @Test fun scanPutsWindowsDevicesFirstAndSortsEachGroupByAddress() = runBlocking {
        val windows = setOf("10.0.0.20", "10.0.0.100")
        val r = PcFinder.scan(listOf("10.0.0.100", "10.0.0.30", "10.0.0.20", "10.0.0.4")) { h -> Found(h, null, null, windows = h in windows) }
        assertEquals(listOf("10.0.0.20", "10.0.0.100", "10.0.0.4", "10.0.0.30"), r.found.map { it.host })
    }

    @Test fun displayNamePrefersResolvedNameThenComputerNameFromChallenge() {
        val names = com.sync2pc.app.sync.PcNames("DESKTOP-1", "desktop-1.local")
        assertEquals("pc.fritz.box", PcFinder.displayName(Found("10.0.0.2", null, "pc.fritz.box", names)))
        assertEquals("DESKTOP-1", PcFinder.displayName(Found("10.0.0.2", null, null, names)))
        assertNull(PcFinder.displayName(Found("10.0.0.2", null, null)))
    }

    @Test fun scanLimitsConcurrency() = runBlocking {
        val now = AtomicInteger(); val peak = AtomicInteger()
        PcFinder.scan((1..40).map { "10.0.0.$it" }, concurrency = 5) {
            val n = now.incrementAndGet(); peak.updateAndGet { p -> maxOf(p, n) }
            delay(5); now.decrementAndGet(); null
        }
        assertTrue("peak=${peak.get()}", peak.get() <= 5)
    }

    @Test fun scanFlagsDeniedAccessAndKeepsOtherHits() = runBlocking {
        val r = PcFinder.scan(listOf("10.0.0.1", "10.0.0.2")) { h ->
            if (h == "10.0.0.1") throw java.net.SocketException("socket failed: EPERM (Operation not permitted)") else Found(h, null, "x")
        }
        assertTrue(r.denied); assertEquals(listOf("10.0.0.2"), r.found.map { it.host })
    }

    @Test fun otherProbeErrorsAreNoHitAndNotDenied() = runBlocking {
        val r = PcFinder.scan(listOf("10.0.0.1")) { throw java.io.IOException("timeout") }
        assertFalse(r.denied); assertTrue(r.found.isEmpty())
    }

    @Test fun scanIsCancellable() = runBlocking {
        val started = AtomicInteger()
        val job = async { PcFinder.scan((1..20).map { "10.0.0.$it" }, concurrency = 4) { started.incrementAndGet(); awaitCancellation() } }
        delay(50)
        job.cancel()
        var cancelled = false
        try { job.await() } catch (e: CancellationException) { cancelled = true }
        assertTrue(cancelled)
        assertTrue(started.get() <= 4) // nach dem Abbruch beginnt nichts Neues
    }

    @Test fun permissionDeniedIsRecognised() {
        assertTrue(PcFinder.isPermissionDenied(SecurityException("x")))
        assertTrue(PcFinder.isPermissionDenied(java.io.IOException("w", java.net.SocketException("EPERM"))))
        assertFalse(PcFinder.isPermissionDenied(java.net.ConnectException("Connection refused")))
    }

    // ---- «PC neu suchen» ----
    private val guid = "11111111-2222-3333-4444-555555555555"

    @Test fun rediscoverOffersOnlyExactGuidMatch() {
        val found = listOf(Found("10.0.0.7", "99999999-2222-3333-4444-555555555555", "NAS"), Found("10.0.0.9", guid.uppercase(), "PC"))
        val d = PcFinder.decideRediscover(found, guid, "10.0.0.5")
        assertTrue(d is Rediscover.Moved); assertEquals("10.0.0.9", (d as Rediscover.Moved).found.host); assertEquals("10.0.0.5", d.oldHost)
    }

    @Test fun rediscoverNoneMultipleUnchanged() {
        assertTrue(PcFinder.decideRediscover(listOf(Found("10.0.0.7", "other", null), Found("10.0.0.8", null, null)), guid, "10.0.0.5") is Rediscover.None)
        assertTrue(PcFinder.decideRediscover(emptyList(), guid, "10.0.0.5") is Rediscover.None)
        val two = PcFinder.decideRediscover(listOf(Found("10.0.0.7", guid, null), Found("10.0.0.8", guid, null)), guid, "10.0.0.5")
        assertTrue(two is Rediscover.Multiple); assertEquals(2, (two as Rediscover.Multiple).hosts.size)
        assertTrue(PcFinder.decideRediscover(listOf(Found("10.0.0.5", guid, null)), guid, "10.0.0.5") is Rediscover.Unchanged)
    }

    @Test fun rediscoverWithoutStoredGuidOffersNothing() {
        assertTrue(PcFinder.decideRediscover(listOf(Found("10.0.0.7", guid, null)), "", "10.0.0.5") is Rediscover.None)
    }

    // ---- Hostwechsel der Profile ----
    private fun prof(id: Long, path: String, g: String = guid, gHost: String = "10.0.0.5") =
        Profile(id = id, name = "P$id", smbPath = path, pcGuid = g, pcGuidHost = gHost)

    @Test fun replaceHostKeepsShareAndStyle() {
        assertEquals("\\\\10.0.0.9\\Fotos\\2026", PcMove.replaceHost("\\\\10.0.0.5\\Fotos\\2026", "10.0.0.9"))
        assertEquals("//10.0.0.9/Fotos", PcMove.replaceHost("//10.0.0.5/Fotos", "10.0.0.9"))
        assertEquals("smb://10.0.0.9/Fotos", PcMove.replaceHost("smb://10.0.0.5/Fotos", "10.0.0.9"))
        assertEquals("\\\\10.0.0.9", PcMove.replaceHost("\\\\10.0.0.5", "10.0.0.9"))
    }

    @Test fun planMovesAllProfilesOfSameHostAndGuid() {
        val all = listOf(prof(1, "\\\\10.0.0.5\\Fotos"), prof(2, "\\\\10.0.0.5\\Dok"), prof(3, "\\\\10.0.0.6\\Fotos", gHost = "10.0.0.6"),
            prof(4, "\\\\10.0.0.5\\X", g = "00000000-0000-0000-0000-00000000abcd"))
        val ch = PcMove.plan(all, "10.0.0.5", guid, "10.0.0.9")
        assertEquals(listOf(1L, 2L), ch.map { it.before.id })
        assertTrue(ch.all { it.after.pcGuidHost == "10.0.0.9" && it.after.pcGuid == guid })
        assertEquals("\\\\10.0.0.9\\Fotos", ch[0].after.smbPath)
        // andere Felder bleiben unverändert (Verschlüsselungsstufe, Ordnerstruktur, Zugangsdaten)
        assertEquals(ch[0].before.copy(smbPath = ch[0].after.smbPath, pcGuidHost = "10.0.0.9"), ch[0].after)
    }

    @Test fun planIgnoresGuidLearnedForAnotherHostAndInvalidInput() {
        val p = prof(1, "\\\\10.0.0.5\\Fotos", gHost = "10.0.0.77")
        assertTrue(PcMove.plan(listOf(p), "10.0.0.5", guid, "10.0.0.9").isEmpty())
        assertTrue(PcMove.plan(listOf(prof(1, "\\\\10.0.0.5\\F")), "10.0.0.5", "", "10.0.0.9").isEmpty())
        assertTrue(PcMove.plan(listOf(prof(1, "\\\\10.0.0.5\\F")), "10.0.0.5", guid, "10.0.0.5").isEmpty())
        assertTrue(PcMove.plan(listOf(prof(1, "\\\\10.0.0.5\\F")), "10.0.0.5", guid, " ").isEmpty())
        assertNull(null)
    }

    @Test fun hostComparisonIgnoresCase() {
        val p = prof(1, "\\\\MeinPC\\Fotos", gHost = "meinpc")
        assertEquals(1, PcMove.plan(listOf(p), "MEINPC", guid, "10.0.0.9").size)
    }

    // SYNC-20261126-620: gemeinsamer Zustand nur entfernen, wenn ausschliesslich geänderte Profile betroffen sind
    @Test fun sharedStateOnlyClearedWhenNoOtherProfileAffected() {
        assertEquals(emptySet<Long>(), PcMove.stillAffected(setOf(1L), setOf(1L, 2L)))
        assertEquals(emptySet<Long>(), PcMove.stillAffected(setOf(1L, 2L), setOf(1L, 2L)))
        assertEquals(setOf(3L), PcMove.stillAffected(setOf(1L, 3L), setOf(1L, 2L)))
        assertNull(PcMove.stillAffected(emptySet(), setOf(1L))) // unbekannt oder gemischter Grund: bleibt
    }

    // SYNC-20261126-622: zwei betroffene PCs nacheinander übernehmen, erst A (Profil 1), dann B (Profil 2)
    @Test fun sharedStateClearedAfterBothPcsMovedOneAfterTheOther() {
        val afterA = PcMove.stillAffected(setOf(1L, 2L), setOf(1L))
        assertEquals(setOf(2L), afterA)
        assertEquals(emptySet<Long>(), PcMove.stillAffected(afterA!!, setOf(2L)))
        // dieselbe PC-Übernahme erneut oder ein unbeteiligtes Profil ändert nichts
        assertEquals(setOf(2L), PcMove.stillAffected(afterA, setOf(1L, 9L)))
    }

    @Test fun onlyPcMessagesAreObsoleteAfterMove() {
        assertEquals(setOf(ProblemKind.PC_UNREACHABLE, ProblemKind.PC_UNRECOGNISED), PcMove.OBSOLETE_PROBLEMS)
    }
}

package com.sync2pc.app

import com.sync2pc.app.data.RunStatus
import com.sync2pc.app.mirror.ContentCompare
import com.sync2pc.app.mirror.ContentCompare.Verdict
import com.sync2pc.app.mirror.HashAbortedException
import com.sync2pc.app.sync.PartialHash
import com.sync2pc.app.sync.SyncDecisions
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.SocketException

/**
 * SYNC-20261122-555: Testlücken auf datenverlustkritischen Pfaden.
 * Schon abgedeckt und hier nicht wiederholt: 33-MB-Änderung zwischen den Stichproben und Abbruch des Hash-Lesens
 * (DataIntegrityTest R-I3), PausePolicy (PausePolicyTest), WLAN-Drosselung (SyncDecisionsTest), alle vier Fälle von
 * OldFileRecovery (WorkerOutcomeDecisionsTest).
 */
class BackgroundChainTest {
    private val mb = 1024 * 1024
    private fun reader(x: ByteArray): (Long, Int) -> ByteArray = { off, len -> x.copyOfRange(off.toInt(), off.toInt() + len) }

    // ---- Punkt 1: Dreiwege-Ergebnis des Vergleichs (gleich / ungleich / abgebrochen) ----
    @Test fun verdictSameAndDifferentForLargeInPlaceChange() {
        val size = 33L * mb
        assertTrue(size > PartialHash.FULL_LIMIT)
        val a = ByteArray(size.toInt()) { (it % 251).toByte() }
        val b = a.copyOf().also { it[700_000] = (it[700_000] + 1).toByte() } // zwischen den Stichproben, gleiche Grösse
        assertEquals(Verdict.DIFFERENT, ContentCompare.verdict(size, size,
            { PartialHash.comparison(size, reader(a)) }, { PartialHash.comparison(size, reader(b)) }))
        assertEquals(Verdict.SAME, ContentCompare.verdict(size, size,
            { PartialHash.comparison(size, reader(a)) }, { PartialHash.comparison(size, reader(a.copyOf())) }))
    }

    @Test fun abortedComparisonIsNeitherSameNorDifferent() {
        val size = 40L * mb
        var blocks = 0
        val read: (Long, Int) -> ByteArray = { _, len -> ByteArray(len).also { blocks++ } }
        // WLAN weg nach drei Blöcken auf der Handy-Seite
        val v = ContentCompare.verdict(size, size,
            { PartialHash.comparison(size, read, check = { if (blocks >= 3) throw HashAbortedException() }) },
            { "egal" })
        assertEquals(Verdict.ABORTED, v)
        // ... auch auf der PC-Seite
        val v2 = ContentCompare.verdict(size, size, { "x" }, { throw HashAbortedException() })
        assertEquals(Verdict.ABORTED, v2)
    }

    @Test fun verdictKeepsOtherFailuresSafe() {
        assertEquals(Verdict.DIFFERENT, ContentCompare.verdict(10, 11, { "a" }, { "a" }))                 // Grösse verschieden
        assertEquals(Verdict.DIFFERENT, ContentCompare.verdict(5, 5, { throw java.io.IOException("x") }, { "x" })) // Lesefehler: sicher «nicht gleich»
        try { ContentCompare.verdict(5, 5, { "x" }, { throw CancellationException("weg") }); fail() } catch (e: CancellationException) { /* ok */ }
        try { ContentCompare.verdict(5, 5, { "x" }, { throw SocketException("weg") }); fail() } catch (e: SocketException) { /* ok */ }
    }

    // ---- Punkt 2: RunStatus gegen die Texte in der Datenbank (D41) ----
    @Test fun runStatusTextsAreTheStoredTexts() {
        assertEquals("RUNNING", RunStatus.RUNNING)
        assertEquals("OK", RunStatus.OK)
        assertEquals("PARTIAL", RunStatus.PARTIAL)
        assertEquals("FAILED", RunStatus.FAILED)
        assertEquals("CANCELLED", RunStatus.CANCELLED)
        assertEquals("INTERRUPTED", RunStatus.INTERRUPTED)
        assertEquals("WAITING", RunStatus.WAITING)
        val all = listOf(RunStatus.RUNNING, RunStatus.OK, RunStatus.PARTIAL, RunStatus.FAILED, RunStatus.CANCELLED, RunStatus.INTERRUPTED, RunStatus.WAITING)
        assertEquals(all.size, all.toSet().size)
    }

    // ---- Punkt 3: Hintergrundkette, reine Entscheidungen von Receiver ----
    @Test fun wifiReceiverStartsOnlyWithAutoSyncAndNotManualOnly() {
        assertTrue(SyncDecisions.wifiReceiverMayStart(autoSyncOnWifi = true, manualOnly = false))
        assertFalse(SyncDecisions.wifiReceiverMayStart(autoSyncOnWifi = false, manualOnly = false))
        assertFalse(SyncDecisions.wifiReceiverMayStart(autoSyncOnWifi = true, manualOnly = true))
        assertFalse(SyncDecisions.wifiReceiverMayStart(autoSyncOnWifi = false, manualOnly = true))
    }

    @Test fun bootReceiverHandlesOnlyTheTwoSystemBroadcasts() {
        assertTrue(SyncDecisions.isBootAction("android.intent.action.BOOT_COMPLETED"))
        assertTrue(SyncDecisions.isBootAction("android.intent.action.MY_PACKAGE_REPLACED"))
        assertFalse(SyncDecisions.isBootAction(null))
        assertFalse(SyncDecisions.isBootAction(""))
        assertFalse(SyncDecisions.isBootAction("android.intent.action.PACKAGE_REPLACED")) // fremde Pakete: nie
        assertFalse(SyncDecisions.isBootAction("com.evil.FAKE_BOOT"))
    }
}

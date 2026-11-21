package com.sync2pc.app

import com.sync2pc.app.sync.DeferredKind
import com.sync2pc.app.sync.DeferredStore
import com.sync2pc.app.sync.ExclusiveRun
import com.sync2pc.app.sync.SyncGate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** SYNC-20261120-501: Profil löschen, Zurücksetzen und Import «Ersetzen» laufen nie neben einem Sync und halten die Sperre. */
class ExclusiveRunTest {
    private class FakeStore : DeferredStore {
        var kind: DeferredKind? = null
        override fun read() = kind
        override fun write(kind: DeferredKind?): Boolean { this.kind = kind; return true }
    }

    @Test fun runningSyncRejectsAndDoesNotExecute() = runBlocking {
        val gate = SyncGate(FakeStore())
        assertTrue(gate.tryAcquireOrDefer(manual = false)) // Lauf aktiv
        var executed = false
        val out = ExclusiveRun.run(gate, { }) { executed = true }
        assertTrue(out is ExclusiveRun.Outcome.Busy)
        assertFalse(executed)
        assertTrue("Sperre des Laufs bleibt unberührt", gate.isRunning)
    }

    @Test fun holdsGateWhileRunningAndReleasesAfterwards() = runBlocking {
        val gate = SyncGate(FakeStore())
        var heldInside = false
        val out = ExclusiveRun.run(gate, { }) { heldInside = gate.isRunning; 42 }
        assertTrue(heldInside)
        assertEquals(42, (out as ExclusiveRun.Outcome.Done).value)
        assertFalse(gate.isRunning)
    }

    @Test fun startDuringOperationIsDeferredAndFollowedUpOnce() = runBlocking {
        val gate = SyncGate(FakeStore())
        val followed = ArrayList<DeferredKind>()
        ExclusiveRun.run(gate, { followed += it }) {
            assertFalse("kein neuer Lauf während des Vorgangs", gate.tryAcquireOrDefer(manual = true))
        }
        assertEquals(listOf(DeferredKind.MANUAL), followed)
        assertFalse(gate.isRunning)
        assertNull(gate.claimIfIdle())
    }

    @Test fun failureStillReleasesGateAndIsRethrown() = runBlocking {
        val gate = SyncGate(FakeStore())
        try {
            ExclusiveRun.run(gate, { }) { throw IllegalStateException("boom") }
            fail("Ausnahme erwartet")
        } catch (e: IllegalStateException) {
            assertEquals("boom", e.message)
        }
        assertFalse(gate.isRunning)
    }

    @Test fun failedFollowUpRestoresDeferredMarker() = runBlocking {
        val gate = SyncGate(FakeStore())
        try {
            ExclusiveRun.run(gate, { throw RuntimeException("enqueue") }) { gate.tryAcquireOrDefer(manual = false) }
            fail("Ausnahme erwartet")
        } catch (e: RuntimeException) { /* erwartet */ }
        assertEquals(DeferredKind.AUTO, gate.claimIfIdle())
    }
}

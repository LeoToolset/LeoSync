package com.sync2pc.app.sync

import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMB2MessageCommandCode
import com.hierynomus.mssmb2.SMBApiException
import com.sync2pc.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261127-649: fehlendes Schreibrecht hält den Lauf nur an, wenn es am Zielordner selbst fehlt */
class PcWriteGateTest {
    private fun smb(status: NtStatus) = smb(status.value)
    private fun smb(status: Long) = SMBApiException(status, SMB2MessageCommandCode.SMB2_CREATE, "Create failed", null)
    private val denied = smb(NtStatus.STATUS_ACCESS_DENIED)

    @Test fun haltsOnlyWhenTargetFolderIsNotWritable() {
        assertTrue(PcWriteGate().mustHalt(denied) { false })
        assertFalse("nur Unterordner betroffen", PcWriteGate().mustHalt(denied) { true })
        assertFalse("Prüfung unklar", PcWriteGate().mustHalt(denied) { null })
    }

    @Test fun otherErrorsNeverProbe() {
        for (e in listOf(smb(NtStatus.STATUS_DISK_FULL), java.io.IOException("STATUS_ACCESS_DENIED"), java.net.SocketException("weg"))) {
            assertFalse(PcWriteGate().mustHalt(e) { throw AssertionError("keine Prüfung") })
        }
    }

    @Test fun writeProtectedDiskAndWrappedCauseCount() {
        assertTrue(isWriteDenied(smb(STATUS_MEDIA_WRITE_PROTECTED)))
        assertTrue(isWriteDenied(java.io.IOException("außen", denied)))
    }

    @Test fun probesOncePerRunAndKeepsTheResult() {
        val gate = PcWriteGate()
        var probes = 0
        repeat(3) { assertFalse(gate.mustHalt(denied) { probes++; true }) }
        assertEquals(1, probes)
        val halting = PcWriteGate()
        probes = 0
        repeat(3) { assertTrue(halting.mustHalt(denied) { probes++; false }) }
        assertEquals(1, probes)
    }

    @Test fun failedProbeIsRetriedAndNeverHalts() {
        val gate = PcWriteGate()
        assertFalse(gate.mustHalt(denied) { throw java.net.SocketException("Verbindung weg") })
        assertTrue(gate.mustHalt(denied) { false })
    }

    @Test fun haltIsNoNetworkErrorAndHasItsOwnMessage() {
        assertFalse(isNetworkError(PcWriteDeniedException()))
        assertEquals(R.string.err_pc_write_denied, friendlyErrorId(PcWriteDeniedException()))
        assertEquals(R.string.err_pc_write_denied_after_changes, friendlyErrorId(PcWriteDeniedException(afterChanges = true)))
        assertEquals(ProblemKind.WRITE_DENIED, ProblemKinds.fromKeys(setOf("err_pc_write_denied")))
        assertEquals(ProblemKind.WRITE_DENIED, ProblemKinds.fromKeys(setOf("err_pc_write_denied_after_changes")))
    }

    @Test fun neverHaltsAfterASuccessfulWrite() {
        val gate = PcWriteGate()
        gate.writeSucceeded()
        assertFalse(gate.mustHalt(denied) { throw AssertionError("keine Prüfung") })
        val later = PcWriteGate()
        assertTrue(later.mustHalt(denied) { false })
        later.writeSucceeded()
        assertFalse(later.mustHalt(denied) { false })
    }

    @Test fun syncStateComesBackOnlyWhenThePcRefusedTheWrite() = kotlinx.coroutines.runBlocking {
        var restored = 0
        for ((error, expected) in listOf(denied to 1, java.net.SocketException("weg") to 0)) {
            restored = 0
            val thrown = try { restoreIfRefused({ throw error }, { restored++ }); null } catch (e: Exception) { e }
            assertTrue(thrown === error)
            assertEquals(expected, restored)
        }
        restored = 0
        restoreIfRefused({}, { restored++ })
        assertEquals(0, restored)
    }

    /** SYNC-20261127-656: Der Halt eines Arbeiters bricht den laufenden «Download» eines anderen nicht ab */
    @Test fun haltLetsRunningTransfersFinishAndStartsNoNewOnes() = kotlinx.coroutines.runBlocking {
        val queue = java.util.concurrent.ConcurrentLinkedQueue(listOf("download", "upload-abgewiesen", "spaeter"))
        val stop = java.util.concurrent.atomic.AtomicBoolean(false)
        val downloadRunning = kotlinx.coroutines.CompletableDeferred<Unit>()
        val log = java.util.Collections.synchronizedList(ArrayList<String>())
        val thrown = try {
            runWorkersFinishingOnHalt(2, stop) {
                while (!stop.get()) {
                    when (val job = queue.poll() ?: break) {
                        "download" -> {
                            log += "alte Fassung im Papierkorb"
                            downloadRunning.complete(Unit)
                            while (!stop.get()) kotlinx.coroutines.delay(5)
                            kotlinx.coroutines.delay(20) // weiterer Haltepunkt nach dem Halt: hier träfe ein Abbruch
                            log += "neue Fassung da"
                        }
                        "upload-abgewiesen" -> { downloadRunning.await(); throw PcWriteDeniedException() }
                        else -> log += "begonnen: $job"
                    }
                }
            }
            null
        } catch (e: PcWriteDeniedException) { e }
        assertTrue("der Halt geht nach den Arbeitern weiter", thrown != null)
        assertEquals(listOf("alte Fassung im Papierkorb", "neue Fassung da"), log.toList())
        assertEquals(listOf("spaeter"), queue.toList())
    }

    @Test fun otherErrorsStillCancelTheOtherWorkers() = kotlinx.coroutines.runBlocking {
        val first = java.util.concurrent.atomic.AtomicBoolean(true)
        var finished = false
        val thrown = try {
            runWorkersFinishingOnHalt(2, java.util.concurrent.atomic.AtomicBoolean(false)) {
                if (first.getAndSet(false)) { kotlinx.coroutines.delay(10_000); finished = true }
                else throw java.net.SocketException("weg")
            }
            null
        } catch (e: java.net.SocketException) { e }
        assertTrue(thrown != null)
        assertFalse(finished)
    }

    @Test fun haltIsNoRejectedSignIn() {
        assertFalse(LoginPauseRule.isServerRejection(PcWriteDeniedException()))
    }
}

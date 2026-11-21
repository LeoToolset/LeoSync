package com.sync2pc.app

import com.sync2pc.app.sync.SyncDecisions
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261121-544: «PC nicht erreichbar» nur melden, wenn das erlaubte Netz da ist oder der Benutzer selbst gestartet hat */
class PcUnreachableReportTest {
    @Test fun manualStartAlwaysReports() {
        assertTrue(SyncDecisions.reportPcUnreachable(manual = true, networkAllowed = false))
        assertTrue(SyncDecisions.reportPcUnreachable(manual = true, networkAllowed = true))
    }

    @Test fun automaticRunWithNetworkReports() {
        assertTrue(SyncDecisions.reportPcUnreachable(manual = false, networkAllowed = true))
    }

    @Test fun automaticRunWithoutNetworkWaitsQuietly() {
        assertFalse(SyncDecisions.reportPcUnreachable(manual = false, networkAllowed = false))
    }

    /** Ohne erlaubtes Netz (WLAN aus) setzt der Lauf «Fortsetzen beim Verbinden» statt eines Timers (bestehende Regel, hier abgesichert) */
    @Test fun lostNetworkResumesOnWifiInsteadOfTimer() {
        assertTrue(SyncDecisions.unreachableAction(true, manual = false, midRun = false) { false } == SyncDecisions.UnreachableAction.RESUME_ON_WIFI)
        assertTrue(SyncDecisions.unreachableAction(true, manual = false, midRun = false) { true } == SyncDecisions.UnreachableAction.RETRY_TIMER)
    }
}

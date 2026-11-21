package com.sync2pc.app

import com.sync2pc.app.sync.ForegroundCheck
import com.sync2pc.app.ui.BatteryTip
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261116-434: Tipp-Karte erscheint nach «Nicht jetzt» höchstens einmal erneut, nämlich nach einem Lauf ohne Vordergrund */
class BatteryTipTest {
    @Test fun neverSkippedShows() {
        assertTrue(BatteryTip.shouldShow(needsBase = true, batteryUnrestricted = false, skipped = false))
    }

    @Test fun skippedOnceWithoutEventStaysHidden() {
        assertFalse(BatteryTip.shouldShow(true, false, skipped = true, eventAfterSkip = false))
    }

    @Test fun skippedOnceWithEventShowsAgain() {
        assertTrue(BatteryTip.shouldShow(true, false, skipped = true, eventAfterSkip = true))
    }

    @Test fun skippedTwiceStaysHiddenEvenWithEvent() {
        assertFalse(BatteryTip.shouldShow(true, false, skipped = true, eventAfterSkip = true, finalSkipped = true))
    }

    @Test fun exceptionSetNeverShows() {
        assertFalse(BatteryTip.shouldShow(true, true, skipped = false))
        assertFalse(BatteryTip.shouldShow(true, true, skipped = true, eventAfterSkip = true))
    }

    // SYNC-20261121-545: Hersteller-Akkuverwaltung (OnePlus) setzt isIgnoringBatteryOptimizations nicht zwingend
    @Test fun systemStandardAnswerAloneCounts() {
        assertTrue(BatteryTip.effective(ignoring = true, bucket = null, confirmed = false))
    }

    @Test fun exemptBucketCountsEvenWithoutStandardAnswer() {
        assertTrue(BatteryTip.effective(ignoring = false, bucket = BatteryTip.BUCKET_EXEMPT, confirmed = false))
        assertFalse(BatteryTip.effective(ignoring = false, bucket = 10, confirmed = false)) // aktiv, aber nicht ausgenommen
        assertFalse(BatteryTip.effective(ignoring = false, bucket = 45, confirmed = false)) // eingeschränkt
    }

    @Test fun userConfirmationClosesTheTipAndNothingElseDoes() {
        assertFalse(BatteryTip.effective(ignoring = false, bucket = null, confirmed = false))
        assertTrue(BatteryTip.effective(ignoring = false, bucket = null, confirmed = true))
        assertFalse(BatteryTip.shouldShow(true, batteryUnrestricted = BatteryTip.effective(false, null, true), skipped = false))
    }

    @Test fun eventCountsOnlyAfterFirstSkip() {
        assertFalse(BatteryTip.eventAfterSkip(skippedAt = 0, noForegroundAt = 500))   // nie zurückgestellt
        assertFalse(BatteryTip.eventAfterSkip(skippedAt = 1000, noForegroundAt = 500)) // Ereignis davor
        assertFalse(BatteryTip.eventAfterSkip(skippedAt = 1000, noForegroundAt = 0))
        assertTrue(BatteryTip.eventAfterSkip(skippedAt = 1000, noForegroundAt = 1500))
    }

    @Test fun foregroundDetectedOnlyForRunningForegroundService() {
        val wm = "androidx.work.impl.foreground.SystemForegroundService"
        assertTrue(ForegroundCheck.anyForeground(listOf(wm to true)))
        assertFalse(ForegroundCheck.anyForeground(listOf(wm to false)))
        assertFalse(ForegroundCheck.anyForeground(listOf("com.sync2pc.app.sync.PauseService" to true)))
        assertFalse(ForegroundCheck.anyForeground(emptyList()))
    }
}

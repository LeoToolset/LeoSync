package com.sync2pc.app

import com.sync2pc.app.ui.WideLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261120-533: Breitenregeln für grosse Bildschirme (Fenstergrössenklassen) */
class WideLayoutTest {
    @Test fun phonesStayPortraitTabletsRotate() {
        assertFalse(WideLayout.allowRotation(360))
        assertFalse(WideLayout.allowRotation(599))
        assertTrue(WideLayout.allowRotation(600))
        assertTrue(WideLayout.allowRotation(800))
    }

    @Test fun compactAndMediumStaySingleColumn() {
        assertFalse(WideLayout.twoColumns(360f, 1f))
        assertFalse(WideLayout.twoColumns(600f, 1f))
        assertFalse(WideLayout.twoColumns(839f, 1f))
    }

    @Test fun expandedIsTwoColumnsAtNormalFont() {
        assertTrue(WideLayout.twoColumns(840f, 1f))
        assertTrue(WideLayout.twoColumns(960f, 1f))
        assertTrue(WideLayout.twoColumns(1280f, 1f))
    }

    @Test fun columnWidthIsCappedAndBothColumnsStayWithinLimit() {
        assertEquals(392f, WideLayout.columnWidthDp(840f), 0.01f)
        assertEquals(560f, WideLayout.columnWidthDp(1920f), 0.01f)
        val total = 2 * WideLayout.columnWidthDp(3000f) + WideLayout.GAP_DP
        assertTrue(total <= WideLayout.BOTH_MAX_DP)
    }

    @Test fun largeFontFallsBackToSingleColumn() {
        assertFalse(WideLayout.twoColumns(840f, 1.3f))   // 392 / 1.3 = 301 < 360
        assertTrue(WideLayout.twoColumns(1280f, 1.3f))   // 560 / 1.3 = 430
        assertFalse(WideLayout.twoColumns(1280f, 2.0f))  // 560 / 2.0 = 280 < 360
        assertFalse(WideLayout.twoColumns(2560f, 2.0f))
    }

    @Test fun smallFontScaleIsNotBelowOne() {
        assertEquals(WideLayout.twoColumns(960f, 1f), WideLayout.twoColumns(960f, 0.85f))
    }
}

package com.sync2pc.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Regel für den wirksamen Farbmodus (SYNC-20261120-478): SYSTEM nur ab Android 12 (SDK 31), sonst LEOSYNC. */
class ColorModeTest {

    @Test
    fun systemOnlyFromSdk31() {
        assertEquals(ColorMode.SYSTEM, ColorMode.effective("SYSTEM", 31))
        assertEquals(ColorMode.SYSTEM, ColorMode.effective("SYSTEM", 34))
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("SYSTEM", 30))
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("SYSTEM", 29))
    }

    @Test
    fun leosyncAlwaysLeosync() {
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("LEOSYNC", 30))
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("LEOSYNC", 34))
    }

    @Test
    fun unknownOrEmptyIsLeosync() {
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective(null, 34))
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("", 34))
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("system", 34))
        assertEquals(ColorMode.LEOSYNC, ColorMode.effective("DYNAMIC", 34))
    }
}

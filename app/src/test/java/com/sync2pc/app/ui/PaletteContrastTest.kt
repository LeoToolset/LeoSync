package com.sync2pc.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Kontraste der festen LeoSync-Palette (SYNC-20261120-478), reine WCAG-2.x-Formel auf den Palette-Konstanten.
 * Text-Paare mindestens 4,5:1, Nicht-Text mindestens 3:1, je hell und dunkel. Fällt ein Paar durch, wird die Palette nicht
 * hier angepasst, sondern der UX-Specialist informiert.
 */
class PaletteContrastTest {

    private fun lin(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }

    private fun ratio(a: Long, b: Long): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun check(mode: String, name: String, fg: Long, bg: Long, min: Double, fails: MutableList<String>) {
        val r = ratio(fg, bg)
        if (r < min) fails += "$mode $name: %.2f:1 (min %.1f)".format(r, min)
    }

    private fun checkScheme(mode: String, p: LeoSyncPalette.Scheme): List<String> {
        val f = mutableListOf<String>()
        // Text 4,5:1
        check(mode, "onPrimary/primary", p.onPrimary, p.primary, 4.5, f)
        check(mode, "onSurface/surface", p.onSurface, p.surface, 4.5, f)
        check(mode, "onSurfaceVariant/surfaceContainer", p.onSurfaceVariant, p.surfaceContainer, 4.5, f)
        check(mode, "onSurface/surfaceContainer", p.onSurface, p.surfaceContainer, 4.5, f)
        check(mode, "warning/surface", p.warning, p.surface, 4.5, f)
        check(mode, "warning/surfaceContainer", p.warning, p.surfaceContainer, 4.5, f)
        check(mode, "warning/hintContainer(tertiaryContainer)", p.warning, p.tertiaryContainer, 4.5, f)
        check(mode, "warning/warnContainer", p.warning, p.warnContainer, 4.5, f)
        check(mode, "onWarnContainer/warnContainer", p.onWarnContainer, p.warnContainer, 4.5, f)
        check(mode, "onTertiaryContainer/tertiaryContainer", p.onTertiaryContainer, p.tertiaryContainer, 4.5, f)
        check(mode, "success/surface", p.success, p.surface, 4.5, f)
        check(mode, "error/surface", p.error, p.surface, 4.5, f)
        check(mode, "error/surfaceContainer", p.error, p.surfaceContainer, 4.5, f)
        check(mode, "onTertiary/tertiary", p.onTertiary, p.tertiary, 4.5, f)
        check(mode, "onErrorContainer/errorContainer", p.onErrorContainer, p.errorContainer, 4.5, f)
        check(mode, "onPrimaryContainer/primaryContainer", p.onPrimaryContainer, p.primaryContainer, 4.5, f)
        check(mode, "onSecondaryContainer/secondaryContainer", p.onSecondaryContainer, p.secondaryContainer, 4.5, f)
        check(mode, "inverseOnSurface/inverseSurface", p.inverseOnSurface, p.inverseSurface, 4.5, f)
        check(mode, "inversePrimary/inverseSurface (Snackbar-Aktion)", p.inversePrimary, p.inverseSurface, 4.5, f)
        // Nicht-Text 3:1
        check(mode, "outline/surface", p.outline, p.surface, 3.0, f)
        return f
    }

    @Test
    fun lightPalette() {
        val fails = checkScheme("hell", LeoSyncPalette.Light)
        assertTrue("Kontrast zu schwach: $fails", fails.isEmpty())
    }

    @Test
    fun darkPalette() {
        val fails = checkScheme("dunkel", LeoSyncPalette.Dark)
        assertTrue("Kontrast zu schwach: $fails", fails.isEmpty())
    }

    @Test
    fun syncButtonFixed() {
        val f = mutableListOf<String>()
        check("fest", "onSyncButton/syncButton", LeoSyncPalette.ON_SYNC_BUTTON, LeoSyncPalette.SYNC_BUTTON, 4.5, f)
        assertTrue("Kontrast zu schwach: $f", f.isEmpty())
    }

    @Test
    fun actionCardDark() {
        val f = mutableListOf<String>()
        check("dunkel", "onActionCardDark/actionCardDark", LeoSyncPalette.ON_ACTION_CARD_DARK, LeoSyncPalette.ACTION_CARD_DARK, 4.5, f)
        assertTrue("Kontrast zu schwach: $f", f.isEmpty())
        assertTrue("ActionCard muss sich von secondaryContainer unterscheiden",
            LeoSyncPalette.ACTION_CARD_DARK != LeoSyncPalette.Dark.secondaryContainer)
    }

    @Test
    fun formulaSanity() {
        assertEquals(21.0, ratio(0xFF000000, 0xFFFFFFFF), 0.01)
        assertEquals(1.0, ratio(0xFF777777, 0xFF777777), 0.001)
    }

    @Test
    fun surfaceTintIsTransparent() {
        // UX -479 (2): kein tonaler Einfärbeeffekt der Karten
        assertEquals(0L, LeoSyncPalette.Light.surfaceTint)
        assertEquals(0L, LeoSyncPalette.Dark.surfaceTint)
    }

    @Test
    fun inversePrimaryDarkCorrected() {
        // UX -479 (1)
        assertEquals(0xFF0F4FA3, LeoSyncPalette.Dark.inversePrimary)
    }
}

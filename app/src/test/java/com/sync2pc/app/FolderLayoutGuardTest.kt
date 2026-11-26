package com.sync2pc.app

import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.data.FolderLayoutGuard
import com.sync2pc.app.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regel hinter SyncDao.updateProfile (SYNC-20261109-083): Ordnerstruktur nach dem ersten Sync nie überschreiben. */
class FolderLayoutGuardTest {
    private val stored = Profile(id = 1, name = "Fotos")
    private fun incoming(code: String) = stored.copy(name = "Umbenannt", folderLayout = code)

    @Test fun lockedProfileKeepsStoredLayoutButOtherFieldsAreSaved() {
        val w = FolderLayoutGuard.apply(incoming("COUNTRY_FOLDER"), stored, locked = true)
        assertEquals("MONTH_SUFFIX", w.folderLayout)
        assertEquals("Umbenannt", w.name)
        assertFalse(FolderLayoutGuard.changed(w, stored))
    }

    @Test fun lockedProfileWithOtherStoredLayoutKeepsIt() {
        val s = stored.copy(folderLayout = "COUNTRY_SUBFOLDER")
        assertEquals("COUNTRY_SUBFOLDER", FolderLayoutGuard.apply(incoming("MONTH_SUFFIX"), s, locked = true).folderLayout)
    }

    @Test fun unlockedProfileMayChangeLayoutAndDropsOpenDecisions() {
        val w = FolderLayoutGuard.apply(incoming("COUNTRY_SUBFOLDER"), stored, locked = false)
        assertEquals(FolderLayout.COUNTRY_SUBFOLDER, w.layout())
        assertTrue(FolderLayoutGuard.changed(w, stored))
    }

    @Test fun unchangedLayoutDoesNotDropDecisions() {
        val inc = incoming("MONTH_SUFFIX")
        val w = FolderLayoutGuard.apply(inc, stored, locked = false)
        assertSame(inc, w)
        assertFalse(FolderLayoutGuard.changed(w, stored))
    }

    @Test fun unknownIncomingCodeIsNormalisedNeverWrittenToDb() {
        assertEquals("MONTH_SUFFIX", FolderLayoutGuard.apply(incoming("XYZ"), stored, locked = false).folderLayout)
    }

    @Test fun enumCodesAreStableAndParseIsStrict() {
        assertEquals(listOf("MONTH_SUFFIX", "COUNTRY_FOLDER", "COUNTRY_SUBFOLDER",
            "MONTH_ONLY", "YEAR_ONLY", "YEAR_COUNTRY_SUFFIX", "YEAR_COUNTRY_SUBFOLDER", "FLAT"), FolderLayout.entries.map { it.code })
        assertEquals(FolderLayout.MONTH_SUFFIX, FolderLayout.of("unbekannt"))
        assertEquals(FolderLayout.MONTH_SUFFIX, FolderLayout.of(null))
        assertNull(FolderLayout.parse("unbekannt"))
        assertEquals(FolderLayout.COUNTRY_FOLDER, FolderLayout.parse("COUNTRY_FOLDER"))
        assertEquals(FolderLayout.MONTH_SUFFIX, Profile().layout())
    }

    // SYNC-20261117-454 (Entscheid 3): Sperre gilt für alle Codes, auch für den Länder-Schalter (Teil des Codes)
    @Test fun lockAppliesToNewCodesAndCountrySwitch() {
        for (s in FolderLayout.entries) for (i in FolderLayout.entries) {
            val w = FolderLayoutGuard.apply(incoming(i.code), stored.copy(folderLayout = s.code), locked = true)
            assertEquals("$s <- $i", s.code, w.folderLayout)
        }
        // Schalter aus bei gesperrtem V1 (MONTH_ONLY) wird nicht übernommen
        assertEquals("MONTH_SUFFIX", FolderLayoutGuard.apply(incoming("MONTH_ONLY"), stored, locked = true).folderLayout)
        // ungesperrt: neuer Code wird übernommen
        assertEquals(FolderLayout.FLAT, FolderLayoutGuard.apply(incoming("FLAT"), stored, locked = false).layout())
    }

    // ---- SYNC-20261125-583: Zusatzschalter sind wie die Struktur gesperrt ----
    @Test fun lockedProfileKeepsStoredSplitSwitches() {
        val s = stored.copy(splitByType = true)
        val w = FolderLayoutGuard.apply(stored.copy(name = "X", splitByType = false, splitBySource = true), s, locked = true)
        assertTrue(w.splitByType); assertFalse(w.splitBySource)
        assertFalse(FolderLayoutGuard.changed(w, s))
    }

    @Test fun unlockedProfileMayChangeSwitchesAndDropsDecisions() {
        val w = FolderLayoutGuard.apply(stored.copy(splitBySource = true), stored, locked = false)
        assertTrue(w.splitBySource)
        assertTrue(FolderLayoutGuard.changed(w, stored))
    }

    @Test fun flatLayoutAlwaysWritesSwitchesOff() {
        val w = FolderLayoutGuard.apply(stored.copy(folderLayout = "FLAT", splitByType = true, splitBySource = true), stored, locked = false)
        assertFalse(w.splitByType); assertFalse(w.splitBySource)
    }

    @Test fun bothSwitchesOffIsTheOldBehaviour() {
        val inc = stored.copy(name = "N")
        assertSame(inc, FolderLayoutGuard.apply(inc, stored, locked = false))
        assertEquals(0, inc.extraDepth())
    }

    @Test fun extraDepthCountsActiveSwitchesAndIgnoresFlat() {
        assertEquals(1, stored.copy(splitByType = true).extraDepth())
        assertEquals(2, stored.copy(splitByType = true, splitBySource = true).extraDepth())
        assertEquals(0, stored.copy(folderLayout = "FLAT", splitByType = true, splitBySource = true).extraDepth())
    }
}

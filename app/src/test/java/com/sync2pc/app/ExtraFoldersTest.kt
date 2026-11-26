package com.sync2pc.app

import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.sync.ExtraFolders
import com.sync2pc.app.sync.MonthFolderSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261125-583: Pfadbildung der Zusatzebenen (Quelle, Typ) ohne Android. */
class ExtraFoldersTest {
    private val folders = listOf("DCIM/Camera", "Pictures/WhatsApp Images")

    @Test fun pathBothSwitchesOffEqualsStructure() {
        assertEquals("2026\\06 - Ägypten", ExtraFolders.path("2026\\06 - Ägypten", null, null))
        assertEquals("", ExtraFolders.path("", null, null))
    }

    @Test fun pathSourceThenType() {
        assertEquals("2026\\06\\Camera", ExtraFolders.path("2026\\06", "Camera", null))
        assertEquals("2026\\06\\Videos", ExtraFolders.path("2026\\06", null, "Videos"))
        assertEquals("2026\\06\\Camera\\Videos", ExtraFolders.path("2026\\06", "Camera", "Videos"))
        assertEquals("2026\\Italien\\WhatsApp\\Fotos", ExtraFolders.path("2026\\Italien", "WhatsApp", "Fotos"))
        assertEquals("2026", ExtraFolders.path("2026"))
    }

    @Test fun sourceOfPicksFolderAndSubfolders() {
        assertEquals("DCIM/Camera", ExtraFolders.sourceOf("DCIM/Camera/", folders))
        assertEquals("DCIM/Camera", ExtraFolders.sourceOf("dcim/camera/2026/", folders))
        assertEquals("Pictures/WhatsApp Images", ExtraFolders.sourceOf("Pictures/WhatsApp Images/Sent/", folders))
        assertNull(ExtraFolders.sourceOf("DCIM/Other/", folders))
        // Namensanfang ist kein Unterordner
        assertNull(ExtraFolders.sourceOf("DCIM/Camera2/", folders))
    }

    @Test fun sourceOfPrefersLongestMatch() {
        val f = listOf("Pictures", "Pictures/WhatsApp")
        assertEquals("Pictures/WhatsApp", ExtraFolders.sourceOf("Pictures/WhatsApp/x/", f))
        assertEquals("Pictures", ExtraFolders.sourceOf("Pictures/Other/", f))
    }

    @Test fun sourceNamesAreLastSegments() {
        val n = ExtraFolders.sourceNames(folders)
        assertEquals("Camera", n["DCIM/Camera"])
        assertEquals("WhatsApp Images", n["Pictures/WhatsApp Images"])
    }

    @Test fun sameLastNameAppendsParentAndStaysUnique() {
        val f = listOf("DCIM/Camera", "Pictures/Camera", "Android/media/x/Media", "Backup/x/Media")
        val n = ExtraFolders.sourceNames(f)
        assertEquals("Camera (DCIM)", n["DCIM/Camera"])
        assertEquals("Camera (Pictures)", n["Pictures/Camera"])
        assertEquals(4, n.values.map { it.lowercase() }.toSet().size)
        // gleicher Name und gleicher Elternname: nummeriert
        val g = ExtraFolders.sourceNames(listOf("A/x/Media", "B/x/Media"))
        assertEquals(2, g.values.toSet().size)
    }

    @Test fun invalidCharactersAreReplaced() {
        assertEquals("a_b", ExtraFolders.sourceNames(listOf("DCIM/a:b"))["DCIM/a:b"])
    }

    @Test fun liveVideoFollowsImage() {
        assertTrue(ExtraFolders.isVideoFolder(isVideo = true, hasImagePartner = false))
        assertFalse(ExtraFolders.isVideoFolder(isVideo = true, hasImagePartner = true))
        assertFalse(ExtraFolders.isVideoFolder(isVideo = false, hasImagePartner = false))
    }

    @Test fun typeAliasesKeepDefaultFirstAndAcceptOtherLanguage() {
        assertEquals(listOf("Fotos", "Photos"), ExtraFolders.typeAliases(false, "Fotos"))
        assertEquals(listOf("Photos", "Fotos"), ExtraFolders.typeAliases(false, "Photos"))
        assertEquals(listOf("Videos"), ExtraFolders.typeAliases(true, "Videos"))
    }

    @Test fun stripExtrasRemovesLastDirs() {
        assertEquals("B\\2026\\06\\a.jpg", ExtraFolders.stripExtras("B\\2026\\06\\Camera\\Videos\\a.jpg", 2))
        assertEquals("B\\2026\\06\\a.jpg", ExtraFolders.stripExtras("B\\2026\\06\\Camera\\a.jpg", 1))
        assertEquals("B\\2026\\06\\a.jpg", ExtraFolders.stripExtras("B\\2026\\06\\a.jpg", 0))
        assertNull(ExtraFolders.stripExtras("a\\b.jpg", 1))
    }

    @Test fun strippedPathLocatesLikeBefore() {
        // V1 mit Zusatzebenen: nach dem Abziehen findet locate Jahr und Monatsordner wie ohne Schalter
        val stripped = ExtraFolders.stripExtras("Fotos\\2026\\06 - Ägypten\\Camera\\Videos\\a.jpg", 2)!!
        val loc = MonthFolderSearch.locate(stripped)!!
        assertEquals("Fotos\\2026", loc.yearPath)
        assertEquals(6, MonthFolderSearch.monthOfLocation(loc, FolderLayout.MONTH_SUFFIX))
    }
}

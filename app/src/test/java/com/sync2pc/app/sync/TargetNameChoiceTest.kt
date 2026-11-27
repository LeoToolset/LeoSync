package com.sync2pc.app.sync

import com.sync2pc.app.FakeShare
import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.smb.RemoteEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261127-656 (aus 585): Namenskollision beim Fotoabgleich gegen eine Fake-Freigabe; Suche mit Zusatzebenen */
class TargetNameChoiceTest {
    private val size = 500L

    private fun choose(share: FakeShare, reserved: Set<String> = emptySet(), hash: String = "H", siblings: List<String> = emptyList()) =
        TargetNameChoice.choose(
            share, share.path("2026", "06"), siblings.asSequence().map { share.path(*it.split('\\').toTypedArray()) },
            "a.jpg", size,
            listing = { dir -> share.listDir(dir).filter { !it.isDirectory }.associateBy<RemoteEntry, String> { it.name.lowercase() } },
            isReserved = { it in reserved }, localHash = { hash },
        )

    @Test fun freeNameIsUsedAsItIs() {
        val c = choose(FakeShare("Fotos"))
        assertNull(c.presentPath)
        assertEquals("a.jpg", c.candidate)
    }

    @Test fun otherContentUnderTheSameNameGetsTheNextFreeName() {
        val share = FakeShare("Fotos").add("2026\\06\\a.jpg", size, "ANDERS").add("2026\\06\\a_2.jpg", size + 1, "H")
        val c = choose(share)
        assertNull(c.presentPath)
        assertEquals("a_3.jpg", c.candidate)
    }

    @Test fun identicalFileUnderANumberedNameCountsAsPresent() {
        val share = FakeShare("Fotos").add("2026\\06\\a.jpg", size, "ANDERS").add("2026\\06\\a_2.jpg", size, "H")
        assertEquals(share.path("2026", "06", "a_2.jpg"), choose(share).presentPath)
    }

    @Test fun nameReservedByAParallelTransferIsSkippedWithoutComparing() {
        val share = FakeShare("Fotos").add("2026\\06\\a.jpg", size, "H")
        val c = choose(share, reserved = setOf("a.jpg"))
        assertNull(c.presentPath)
        assertEquals("a_2.jpg", c.candidate)
        assertEquals(0, share.hashReads)
    }

    @Test fun duplicateInASiblingFolderCountsAsPresentOnlyWithSameContent() {
        val share = FakeShare("Fotos").add("2026\\06 - Ägypten\\a_2.jpg", size, "H")
        assertEquals(share.path("2026", "06 - Ägypten", "a_2.jpg"), choose(share, siblings = listOf("2026\\06 - Ägypten")).presentPath)
        val other = FakeShare("Fotos").add("2026\\06 - Ägypten\\a.jpg", size, "ANDERS")
        assertNull(choose(other, siblings = listOf("2026\\06 - Ägypten")).presentPath)
    }

    // ---- «Speicher freigeben» mit Zusatzebenen: dieselbe Reihenfolge wie in SpaceFreer.verify (Pfad, sonst Suche) ----
    private fun onPc(share: FakeShare, stored: String, depth: Int, hash: String? = "H"): Boolean {
        val finder = RemoteFinder(share)
        return finder.existsAtPath(stored, size) { hash } ||
            finder.existsElsewhere(stored, size, FolderLayout.MONTH_SUFFIX, 6, depth) { hash }
    }

    @Test fun releaseWithTwoExtraLevelsNeedsPathOrIdenticalCopyWithinTheDepth() {
        val stored = "Fotos\\2026\\06\\Camera\\Fotos\\a.jpg"
        assertTrue(onPc(FakeShare("Fotos").add("2026\\06\\Camera\\Fotos\\a.jpg", size, "H"), stored, 2))
        assertTrue("verschoben in anderen Quell- und Typordner",
            onPc(FakeShare("Fotos").add("2026\\06 - Italien\\WhatsApp\\Videos\\a.jpg", size, "H"), stored, 2))
        // Die Suche prüft auch die Länder-Unterordner anderer Strukturen, reicht also eine Ebene weiter als die Schalter
        assertFalse("tiefer als Länderebene plus Schalter",
            onPc(FakeShare("Fotos").add("2026\\06\\WhatsApp\\Videos\\alt\\tiefer\\a.jpg", size, "H"), stored, 2))
        assertFalse(onPc(FakeShare("Fotos").add("2026\\06\\WhatsApp\\Videos\\a.jpg", size, "ANDERS"), stored, 2))
        assertFalse("am gespeicherten Pfad ersetzt",
            onPc(FakeShare("Fotos").add("2026\\06\\Camera\\Fotos\\a.jpg", size, "ANDERS"), stored, 2))
        assertFalse("Handy-Datei nicht lesbar",
            onPc(FakeShare("Fotos").add("2026\\06\\Camera\\Fotos\\a.jpg", size, "H"), stored, 2, hash = null))
    }
}

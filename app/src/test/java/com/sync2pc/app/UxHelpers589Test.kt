package com.sync2pc.app

import com.sync2pc.app.data.Profile
import com.sync2pc.app.sync.PcFinder
import com.sync2pc.app.sync.PcMove
import com.sync2pc.app.sync.PreviewEntry
import com.sync2pc.app.ui.LayoutExample
import com.sync2pc.app.ui.TransferSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** SYNC-20261126-589: Beispielpfade, Datenmenge der Simulation, Angebot «PC neu suchen» und Ausschluss der Handy-Adressen */
class UxHelpers589Test {
    @Test fun exampleCombinesStructureAndSwitches() {
        val ex = "Beispiel: 2026\\06 - Ägypten\\IMG_1.jpg"
        assertEquals(listOf(ex), LayoutExample.lines(ex, null, null, null))
        assertEquals(
            listOf("Beispiel: 2026\\06 - Ägypten\\Camera\\Fotos\\IMG_1.jpg", "…\\Camera\\Videos\\VID_1.mp4"),
            LayoutExample.lines(ex, "Camera", "Fotos", "Videos"),
        )
        assertEquals(listOf("Ohne Land: 2026\\06\\Camera\\IMG_1.jpg"), LayoutExample.lines("Ohne Land: 2026\\06\\IMG_1.jpg", "Camera", null, null))
        assertEquals("…\\Videos\\VID_1.mp4", LayoutExample.lines(ex, null, "Fotos", "Videos")[1])
    }

    @Test fun transferSizeSumsAndMarksUnknownSizes() {
        val a = PreviewEntry("2026", "a.jpg", false, 100)
        val b = PreviewEntry("2026", "b.mp4", false, 50, video = true)
        assertEquals(TransferSize.Sum(150, false), TransferSize.of(listOf(a, b)))
        assertEquals(TransferSize.Sum(100, true), TransferSize.of(listOf(a, PreviewEntry("2026", "c.jpg", false))))
        assertEquals(TransferSize.Sum(100, true), TransferSize.of(listOf(a, PreviewEntry("2026", "d.jpg", false, 0))))
        assertEquals(TransferSize.Sum(0, false), TransferSize.of(emptyList()))
    }

    @Test fun searchOnlyForIpAddressWithLearnedGuid() {
        val guid = "11111111-2222-3333-4444-555555555555"
        fun p(path: String, host: String, g: String = guid) = Profile(name = "p", smbPath = path, pcGuid = g, pcGuidHost = host)
        assertEquals(guid, PcMove.searchGuid(p("\\\\10.0.0.5\\Fotos", "10.0.0.5")))
        assertNull(PcMove.searchGuid(p("\\\\meinpc\\Fotos", "meinpc")))
        assertNull(PcMove.searchGuid(p("\\\\10.0.0.5\\Fotos", "10.0.0.7")))
        assertNull(PcMove.searchGuid(p("\\\\10.0.0.5\\Fotos", "10.0.0.5", "")))
        assertNull(PcMove.searchGuid(p("", "")))
    }

    @Test fun searchSkipsEveryOwnAddress() {
        assertEquals(listOf("10.0.2.2"), PcFinder.without(listOf("10.0.2.2", "10.0.2.15", "10.0.2.16"), setOf("10.0.2.15", "10.0.2.16", "127.0.0.1")))
    }
}

package com.sync2pc.app

import com.sync2pc.app.media.MediaKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261125-576: zwei Fotos mit gleichem Ordner und Namen dürfen sich im Sync-Stand nicht überschreiben. */
class MediaKeysTest {
    @Test fun noCollisionKeepsEveryKey() {
        assertTrue(MediaKeys.tagsFor(listOf(1L to "DCIM/Camera/a.jpg", 2L to "DCIM/Camera/b.jpg")).isEmpty())
        assertEquals("DCIM/Camera/a.jpg", MediaKeys.keyOf("DCIM/Camera/", "a.jpg", ""))
    }

    @Test fun smallestIdKeepsLegacyKeyOthersGetOwnKey() {
        val tags = MediaKeys.tagsFor(listOf(7L to "P/WA/x.jpg", 3L to "P/WA/x.jpg", 9L to "P/WA/x.jpg", 4L to "P/WA/y.jpg"))
        assertEquals(setOf(7L, 9L), tags.keys)
        val keys = listOf(3L to "", 7L to tags[7L]!!, 9L to tags[9L]!!).map { MediaKeys.keyOf("P/WA/", "x.jpg", it.second) }
        assertEquals(3, keys.toSet().size)
        assertEquals("P/WA/x.jpg", keys[0])
    }

    @Test fun tagStaysStableAndKeepsExtension() {
        val k = MediaKeys.keyOf("P/", "IMG-1.WA0001.jpg", "~42")
        assertEquals("P/IMG-1.WA0001~42.jpg", k)
        assertNotEquals("P/IMG-1.WA0001.jpg", k)
        assertEquals("P/noext~5", MediaKeys.keyOf("P/", "noext", "~5"))
        // dieselbe Eingabe ergibt denselben Zusatz (stabil über Läufe)
        val e = listOf(5L to "a/b.jpg", 8L to "a/b.jpg")
        assertEquals(MediaKeys.tagsFor(e), MediaKeys.tagsFor(e.reversed()))
    }
}

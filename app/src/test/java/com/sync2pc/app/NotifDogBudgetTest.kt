package com.sync2pc.app

import java.io.DataInputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bildspeicher der Fortschritts-Benachrichtigung unter der Grenze von Android (SYNC-20261126-612) */
class NotifDogBudgetTest {
    private val res = File("src/main/res")

    /** config_notificationStripRemoteViewSizeBytes (Android SDK 36/37) */
    private val stripLimit = 5_000_000L

    /** Platz für alles Übrige in der Benachrichtigung; auf Android 17 gemessen: 86 436 Byte */
    private val reserve = 150_000L

    private fun decodedBytes(png: File): Long = DataInputStream(png.inputStream()).use {
        it.skipBytes(16) // PNG-Signatur und Kopf von IHDR
        4L * it.readInt() * it.readInt()
    }

    @Test fun flipperImagesStayBelowTheLimit() {
        val xml = File(res, "layout/notif_dog_flipper.xml").readText()
        val names = Regex("android:src=\"@drawable/(\\w+)\"").findAll(xml).map { it.groupValues[1] }.toList()
        assertEquals(16, names.size)
        assertTrue("nur verkleinerte Kopien", names.all { it.startsWith("notif_dog_") })
        val total = names.sumOf { decodedBytes(File(res, "drawable-nodpi/$it.png")) }
        assertTrue("$total Byte", total + reserve <= stripLimit)
    }
}

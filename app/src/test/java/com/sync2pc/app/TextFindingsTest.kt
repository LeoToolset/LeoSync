package com.sync2pc.app

import com.sync2pc.app.data.SkipText
import com.sync2pc.app.l10n.Msg
import com.sync2pc.app.l10n.Texts
import com.sync2pc.app.sync.LocalFolderException
import com.sync2pc.app.sync.friendlyError
import com.sync2pc.app.sync.shortError
import com.sync2pc.app.sync.shortErrorMsg
import com.sync2pc.app.sync.userError
import com.sync2pc.app.sync.userErrorMsg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** SYNC-20261128-710: Sprachwechsel beim Überspring-Grund, Meldung ohne Klassennamen, nie «Sync» allein */
class TextFindingsTest {
    /** Führt [block] mit einer zweiten «Sprache» aus: jeder Text erscheint als «xx:Name Argumente» */
    private fun <T> inOtherLanguage(block: () -> T): T {
        val before = Texts.get()
        Texts.resolver = object : Texts.Resolver by before {
            override fun stringByName(name: String, args: Array<out Any>): String = "xx:$name ${args.joinToString()}".trim()
        }
        return try { block() } finally { Texts.resolver = before }
    }

    @Test fun skipReasonFollowsTheLanguage() {
        val reason = Msg.join(" · ", listOf(
            Msg.of(R.string.skip_pc_unreachable, "Dokumente, Projekte"),
            Msg.of(R.string.skip_login_paused, "Fotos"),
        ))
        val code = reason.toCode()
        val stored = reason.text()

        assertEquals(stored, SkipText.show(code, stored))
        assertEquals(
            "xx:skip_pc_unreachable Dokumente, Projekte · xx:skip_login_paused Fotos",
            inOtherLanguage { SkipText.show(code, stored) },
        )
        // Ergänzen eines bestehenden Grunds behält die Kennungen
        assertEquals(setOf("skip_pc_unreachable", "skip_login_paused"), SkipText.read(code, stored)!!.keys())
    }

    @Test fun skipReasonWithoutCodeStaysAsStored() {
        assertEquals("PC not reachable: Fotos", SkipText.show(null, "PC not reachable: Fotos"))
        assertEquals("PC not reachable: Fotos", SkipText.read(null, "PC not reachable: Fotos")!!.text())
        assertEquals("", SkipText.show(null, ""))
        assertNull(SkipText.read(null, ""))
    }

    @Test fun lostPhoneFolderShowsNoClassNameAndKeepsItsKey() {
        for (id in listOf(R.string.err_local_access_lost, R.string.eng_local_missing)) {
            val e = LocalFolderException(id)
            val expected = Msg.of(id).text()
            for (error in listOf<Throwable>(e, RuntimeException("Hülle", e))) {
                assertEquals(expected, userError(error))
                assertEquals(expected, friendlyError(error))
                assertEquals(expected, shortError(error))
                assertEquals(expected, userErrorMsg(error).text())
                assertEquals(expected, shortErrorMsg(error).text())
                assertEquals(Msg.of(id).toCode(), userErrorMsg(error).toCode())
                assertEquals(Msg.of(id).toCode(), shortErrorMsg(error).toCode())
            }
            assertFalse(userError(e).contains("Exception"))
        }
    }

    @Test fun germanTextsNeverUseSyncAlone() {
        val alone = Regex("(^|[^A-Za-z])Sync($|[^A-Za-z0-9])")
        val comments = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        val files = File("src/main/res/values-de").listFiles { f -> f.name.startsWith("strings") }!!
        assertTrue(files.isNotEmpty())
        for (f in files) {
            val hits = f.readText(Charsets.UTF_8).replace(comments, "").lines().filter { alone.containsMatchIn(it) }
            assertEquals(f.name, emptyList<String>(), hits)
        }
    }
}

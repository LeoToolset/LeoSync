package com.sync2pc.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** SYNC-20261128-714: keine veralteten Parameter der randlosen Anzeige in den Themes (Hinweis der Play Console) */
class EdgeToEdgeThemeTest {
    private val outdated = listOf(
        "android:statusBarColor", "android:navigationBarColor", "android:navigationBarDividerColor",
        "android:windowTranslucentStatus", "android:windowTranslucentNavigation", "android:windowOptOutEdgeToEdgeEnforcement",
    )

    @Test fun themesSetNoSystemBarColors() {
        val files = File("src/main/res").listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!
            .flatMap { dir -> dir.listFiles { f -> f.name.endsWith(".xml") }!!.toList() }
        assertTrue(files.any { it.name == "themes.xml" })
        val comments = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)
        for (f in files) {
            val text = f.readText(Charsets.UTF_8).replace(comments, "")
            assertEquals(f.path, emptyList<String>(), outdated.filter { "\"$it\"" in text })
        }
    }
}

package com.sync2pc.app.sync

import com.sync2pc.app.data.RunStatus
import com.sync2pc.app.data.SyncRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Umfang der letzten Synchronisierung (SYNC-20261126-618): «gesichert», X, Y und der eigene Speicher */
class LastSyncTest {
    private class Kv : ProblemKv {
        val map = HashMap<String, String>()
        override fun all(): Map<String, String> = map.toMap()
        override fun put(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private fun run(status: String = RunStatus.OK, failed: Int = 0, deferred: Int = 0, waiting: Int = 0, dry: Boolean = false, end: Long? = 5) =
        SyncRun(profileId = 1, profileName = "A", trigger = "", dryRun = dry, startedAt = 1, finishedAt = end,
            status = status, failed = failed, deferred = deferred, waiting = waiting)

    private fun c(id: Long, name: String, awaiting: Boolean = false) = LastSyncRules.Candidate(id, name, awaiting)
    private val three = listOf(c(1, "Fotos"), c(2, "Dokumente"), c(3, "Musik"))

    @Test fun securedNeedsCleanCompleteRealRun() {
        assertTrue(LastSyncRules.secured(run(), blocked = false)) // «nichts zu tun» ist ein solcher Lauf
        assertFalse(LastSyncRules.secured(run(), blocked = true))
        assertFalse(LastSyncRules.secured(run(status = RunStatus.PARTIAL), false))
        assertFalse(LastSyncRules.secured(run(status = RunStatus.FAILED), false))
        assertFalse(LastSyncRules.secured(run(failed = 1), false))
        assertFalse(LastSyncRules.secured(run(deferred = 1), false))
        assertFalse(LastSyncRules.secured(run(waiting = 1), false))
        assertFalse(LastSyncRules.secured(run(dry = true), false))
        assertFalse(LastSyncRules.secured(run(end = null), false))
    }

    @Test fun scopeAll() {
        val s = LastSyncRules.summary(three, setOf(1, 2, 3), 10)!!
        assertEquals(SyncScope.All, s.scope)
        assertTrue(s.missing.isEmpty())
    }

    @Test fun scopePartNamesTheMissingProfile() {
        val s = LastSyncRules.summary(three, setOf(1, 3), 10)!!
        assertEquals(SyncScope.Part(2, 3), s.scope)
        assertEquals(listOf("Dokumente"), s.missing)
    }

    @Test fun scopeSingleNameAlsoWithOnlyOneProfile() {
        val s = LastSyncRules.summary(three, setOf(2), 10)!!
        assertEquals(SyncScope.One("Dokumente"), s.scope)
        assertEquals(listOf("Fotos", "Musik"), s.missing)
        val alone = LastSyncRules.summary(listOf(c(1, " Fotos ")), setOf(1), 10)!!
        assertEquals(SyncScope.One("Fotos"), alone.scope)
        assertTrue(alone.missing.isEmpty())
    }

    @Test fun nothingSecuredChangesNothing() {
        assertNull(LastSyncRules.summary(three, emptySet(), 10))
    }

    @Test fun profileBeforeFirstManualStartCountsOnlyWhenSecured() {
        val list = listOf(c(1, "Fotos"), c(2, "Dokumente"), c(3, "Neu", awaiting = true))
        assertEquals(SyncScope.All, LastSyncRules.summary(list, setOf(1, 2), 10)!!.scope)
        val withNew = LastSyncRules.summary(list, setOf(1, 3), 10)!!
        assertEquals(SyncScope.Part(2, 3), withNew.scope)
        assertEquals(listOf("Dokumente"), withNew.missing)
    }

    @Test fun missingHintShortensFromThreeNames() {
        assertEquals("a" to 0, missingNames(listOf("a")))
        assertEquals("a, b" to 0, missingNames(listOf("a", "b")))
        assertEquals("a, b" to 1, missingNames(listOf("a", "b", "c")))
        assertEquals("a, b" to 2, missingNames(listOf("a", "b", "c", "d")))
    }

    @Test fun namesAreShortenedOneByOneOnlyWhenNeeded() {
        val long = listOf("Urlaubsfotos Italien 2026", "Dokumente vom Arbeitsplatz")
        assertEquals(long, fitMissingNames(long) { true })
        // so lang wie möglich, beide Anfänge bleiben
        val fitted = fitMissingNames(long) { n -> n.sumOf { it.length } <= 24 }
        assertEquals(listOf("Urlaubsfoto…", "Dokumente v…"), fitted)
        // kurze Namen bleiben ganz, nur der lange wird gekürzt
        assertEquals(listOf("Musik", "Urlaubsfotos…"), fitMissingNames(listOf("Musik", long[0])) { n -> n.sumOf { it.length } <= 18 })
        // passt gar nichts: kürzeste Form mit erkennbarem Anfang
        assertEquals(listOf("Url…", "Dok…"), fitMissingNames(long) { false })
    }

    @Test fun shorteningNeverSplitsCharacterPairsOrEndsWithSpace() {
        assertEquals("ab🐶…", shortenName("ab🐶cd", 3))
        assertEquals("Foto…", shortenName("Foto Alben", 5))
        assertEquals("Foto", shortenName("Foto", 4))
    }

    @Test fun storeKeepsRunStateAndProfileTimes() {
        val store = LastSyncStore(Kv())
        assertNull(store.last())
        val s = LastSyncRules.summary(three, setOf(1), 10)!!
        store.record(1, 10, s)
        assertEquals(s, store.last())
        assertEquals(10L, store.profileTime(1))
        assertNull(store.profileTime(2))
        store.forget(1)
        assertNull(store.profileTime(1))
        assertEquals(s, store.last()) // Namen und Zahlen: Stand zur Laufzeit
    }

    @Test fun seedingRunsOnceWithUnknownScopeAndNeverOverwritesNewer() {
        val kv = Kv()
        val store = LastSyncStore(kv)
        store.record(1, 100, LastSync(100, 1, 1, "A"))
        store.seed(mapOf(1L to 50L, 2L to 60L), 60)
        assertEquals(100L, store.profileTime(1))
        assertEquals(60L, store.profileTime(2))
        assertEquals(100L, store.last()!!.time)
        store.seed(mapOf(3L to 500L), 500) // zweiter Aufruf wirkt nicht
        assertNull(store.profileTime(3))

        val fresh = LastSyncStore(Kv())
        fresh.seed(mapOf(1L to 50L), 50)
        assertEquals(SyncScope.Unknown, fresh.last()!!.scope)
        assertTrue(fresh.last()!!.missing.isEmpty())
    }
}

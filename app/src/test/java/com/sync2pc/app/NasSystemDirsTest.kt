package com.sync2pc.app

import com.sync2pc.app.data.MirrorState
import com.sync2pc.app.data.SyncDirection
import com.sync2pc.app.l10n.Msg
import com.sync2pc.app.data.text
import com.sync2pc.app.mirror.FileFilter
import com.sync2pc.app.mirror.MirrorEngine
import com.sync2pc.app.mirror.MirrorPlanner
import com.sync2pc.app.mirror.NasSystemDirs
import com.sync2pc.app.mirror.PlanKind
import com.sync2pc.app.mirror.TargetFolderGate
import com.sync2pc.app.smb.SmbFolderDeniedException
import com.sync2pc.app.sync.ProblemKind
import com.sync2pc.app.sync.ProblemKinds
import com.sync2pc.app.sync.isNetworkError
import com.sync2pc.app.sync.shortErrorMsg
import com.sync2pc.app.sync.userErrorMsg
import com.sync2pc.app.ui.errorAdviceRes
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261127-678: Systemordner von NAS und Windows (Ordner-Profil, Fotobremse) und Meldung bei gesperrtem Ordner */
class NasSystemDirsTest {
    private val topLevel = listOf(
        ".recycle", "#recycle", "@Recycle", "#snapshot", "@Recently-Snapshot", "\$RECYCLE.BIN", "System Volume Information",
    )
    private val anyDepth = listOf("@eaDir", ".@__thumb")

    private fun denied() = java.io.IOException("STATUS_ACCESS_DENIED (0xc0000022): Create failed")

    /** SYNC-20261127-689: Der angezeigte Ordner kann Sync-Ordner werden; die Auswahl blendet in jeder Tiefe gleich aus */
    @Test fun pickerOffersNoSystemFoldersAtAnyDepth() {
        val dirs = (topLevel + anyDepth + listOf(".LeoSyncTrash", ".Sync2PC-Papierkorb", "zeta", "Alpha", ".hidden"))
            .map { com.sync2pc.app.smb.RemoteEntry(it, 0L, true) }
        val file = com.sync2pc.app.smb.RemoteEntry("a.txt", 1L, false)

        assertEquals(listOf(".hidden", "Alpha", "zeta"), com.sync2pc.app.ui.pickerFolderNames(dirs + file))
    }

    /** SYNC-20261127-698: «Neuer Ordner» weist dieselben Namen ab, die die Auswahl ausblendet */
    @Test fun hiddenNamesCannotBeCreated() {
        for (n in topLevel + anyDepth + listOf(".LeoSyncTrash", ".leosynctrash", ".Sync2PC-Papierkorb")) {
            assertTrue(n, com.sync2pc.app.ui.reservedFolderName(n))
            assertTrue(n, com.sync2pc.app.ui.reservedFolderName(n.uppercase()))
        }
        for (n in listOf("Normal", ".hidden", "recycle", "LeoSync", "@eaDir2")) {
            assertFalse(n, com.sync2pc.app.ui.reservedFolderName(n))
        }
    }

    @Test fun topLevelNamesAreExcludedOnlyAtTheTop() {
        for (n in topLevel) {
            assertTrue(n, NasSystemDirs.isSystemDir(n))
            assertTrue(n, NasSystemDirs.isSystemDir(n.uppercase() + "/user"))
            assertTrue(n, NasSystemDirs.inSystemDir("$n/user/a.txt"))
            assertFalse(n, NasSystemDirs.isSystemDir("Docs/$n"))
            assertFalse(n, NasSystemDirs.inSystemDir("Docs/$n/a.txt"))
            assertFalse("Datei namens $n", NasSystemDirs.inSystemDir(n))
        }
    }

    @Test fun metadataFoldersAreExcludedAtAnyDepth() {
        for (n in anyDepth) {
            assertTrue(NasSystemDirs.isSystemDir(n))
            assertTrue(NasSystemDirs.isSystemDir("Docs\\2026\\$n"))
            assertTrue(NasSystemDirs.inSystemDir("Docs/$n/a.jpg/thumb.jpg"))
            assertFalse(NasSystemDirs.inSystemDir("Docs/$n"))
            assertFalse(NasSystemDirs.isSystemDir("Docs/my$n"))
        }
    }

    @Test fun filterRejectsThemEvenAgainstAnIncludePattern() {
        val all = FileFilter("*.txt", "")
        assertFalse(all.accepts("#recycle/a.txt"))
        assertFalse(all.accepts("Docs/@eaDir/a.txt"))
        assertTrue(all.accepts("Docs/#recycle/a.txt"))
        assertTrue(all.accepts("a.txt"))
    }

    /** Die gesperrten Ordner werden nie geöffnet: der Lauf bricht nicht ab */
    @Test fun walkNeverOpensSystemFolders() {
        val share = FakeShare("Ziel").add("a.txt").add(".recycle\\other\\x.txt").add("Docs\\@eaDir\\t.jpg").add("Docs\\b.txt")
        share.onList = { if (".recycle" in it || "@eaDir" in it) throw denied() }
        val files = share.listRecursive(share.path()) { MirrorEngine.isSkippedDir(it) }.keys
        assertEquals(setOf("a.txt", "Docs/b.txt"), files)
    }

    /** Andere gesperrte Ordner brechen weiterhin ab (nie ein Teilergebnis) und werden genannt */
    @Test fun otherDeniedFolderStillAbortsAndIsNamed() {
        val share = FakeShare("Ziel").add("a.txt").add("Docs\\Privat\\x.txt")
        share.onList = { if (it.endsWith("Privat")) throw denied() }
        val e = runCatching { share.listRecursive(share.path()) { MirrorEngine.isSkippedDir(it) } }.exceptionOrNull()
        assertTrue("$e", e is SmbFolderDeniedException)
        assertEquals("Ziel\\Docs\\Privat", (e as SmbFolderDeniedException).folder)
        assertFalse(isNetworkError(e))
        val msg = userErrorMsg(e)
        assertTrue(msg.text(), "Docs\\Privat" in msg.text())
        assertEquals(msg.text(), Msg.fromJson(msg.toCode())?.text())
        assertEquals(msg.text(), shortErrorMsg(e).text())
        assertEquals(ProblemKind.ACCESS_DENIED, ProblemKinds.fromKeys(Msg.keys(msg.toCode())!!))
        val run = Msg.of(R.string.eng_run_failed, shortErrorMsg(e))
        assertNull(errorAdviceRes(run.text()))
    }

    @Test fun deniedRootAndOtherErrorsStayUnchanged() {
        val share = FakeShare("Ziel").add("Docs\\x.txt")
        val root = denied()
        share.onList = { if (it == "Ziel") throw root }
        assertTrue(runCatching { share.listRecursive(share.path()) { false } }.exceptionOrNull() === root)
        val net = java.net.SocketTimeoutException("timeout")
        share.onList = { if (it.endsWith("Docs")) throw net }
        assertTrue(runCatching { share.listRecursive(share.path()) { false } }.exceptionOrNull() === net)
    }

    /** Datenverlust: früher abgeglichene Einträge fehlen in beiden Listen, der Planer vergisst nur den Sync-Stand */
    @Test fun formerlySyncedEntriesOnlyDropTheSyncState() = runBlocking {
        val rel = "#recycle/user/a.txt"
        val filter = FileFilter("", "")
        assertFalse(filter.accepts(rel))
        val st = MirrorState(1, rel.lowercase(), 100, 5, 100, 5, 5)
        for (dir in SyncDirection.values()) for (propagate in listOf(true, false)) {
            val d = MirrorPlanner.decide(null, null, st, dir, propagate, false, true) { false }
            assertEquals(PlanKind.DROP, d?.kind)
        }
    }

    /** Review: alte Einträge aus Systemordnern dürfen die Löschbremse nicht abschwächen */
    @Test fun oldSystemEntriesDoNotWeakenTheDeleteBrake() {
        val states = ((1..10).map { "docs/$it.txt" } + (1..20).map { "docs/sub/@eadir/$it.jpg" } +
            (1..500).map { "#recycle/u/$it.txt" } + (1..90).map { "other/$it.txt" }).associateWith { it }
        val basis = NasSystemDirs.guardBasis(states)
        assertEquals(100, basis.size)
        val trash = (1..10).map { "docs/$it.txt" }
        assertNull(com.sync2pc.app.mirror.GuardPolicy.vanishedFolder(trash, states.keys))
        assertEquals("docs", com.sync2pc.app.mirror.GuardPolicy.vanishedFolder(trash, basis.keys)?.lowercase())
        assertTrue(com.sync2pc.app.mirror.GuardPolicy.massDelete(60, basis.size, 50))
        assertFalse(com.sync2pc.app.mirror.GuardPolicy.massDelete(60, states.size, 50))
    }

    @Test fun photoBrakeDoesNotCountSystemFolders() {
        val share = FakeShare("Ziel").addDir("")
        for (n in topLevel + anyDepth) share.add("$n\\user\\a.txt")
        share.add("@LeoSync-Bin\\2026-11-27\\a.jpg")
        assertFalse(TargetFolderGate.hasContent(share))
        assertTrue(TargetFolderGate.mustHalt(hasBackups = true, hasContent = false, accepted = false))
        share.add("2026\\a.jpg")
        assertTrue(TargetFolderGate.hasContent(share))
        // Eine Datei mit gleichem Namen ist Inhalt
        assertTrue(TargetFolderGate.hasContent(FakeShare("Ziel").add("@eaDir")))
    }
}

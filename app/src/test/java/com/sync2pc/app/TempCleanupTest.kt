package com.sync2pc.app

import com.sync2pc.app.data.RunStatus
import com.sync2pc.app.mirror.IdentityCleanup
import com.sync2pc.app.mirror.TempCleanup
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261120-475: Entscheidungstabelle der Teildatei-Bereinigung und Bereinigung des Identitätsspeichers nach Laufstatus */
class TempCleanupTest {
    private val now = 100L * 24 * 3_600_000
    private val old = now - TempCleanup.MIN_AGE_MS - 1
    private val noPlan = emptySet<String>()

    private fun may(
        path: String = "Docs/a.pdf.s2ptmp", modified: Long = old, planned: Set<String> = noPlan,
        status: String = RunStatus.OK, dryRun: Boolean = false,
    ) = TempCleanup.mayDelete(path, modified, planned, now, status, dryRun)

    // ---- Suffix ----
    @Test fun suffixMustBeExactAndCaseInsensitive() {
        assertTrue(may("Docs/a.pdf.s2ptmp"))
        assertTrue(may("Docs/a.pdf.S2PTMP"))
        assertFalse("anderes Suffix", may("Docs/a.pdf.s2pold"))
        assertFalse("Suffix nicht am Ende", may("Docs/a.s2ptmp.pdf"))
        assertFalse("Teilname", may("Docs/a.pdf.s2ptmpx"))
        assertFalse("gewöhnliche Datei", may("Docs/a.pdf"))
        assertFalse("nur das Suffix als Name", may("Docs/.s2ptmp"))
    }

    // SYNC-20261122-559: neue und alte Endung werden aufgeräumt, die alte Endung wird nie vergeben
    @Test fun newAndLegacySuffixAreBothSweptButOldVersionFilesAreNot() {
        assertTrue(may("Docs/a.pdf.leotmp"))
        assertTrue(may("Docs/a.pdf.LEOTMP"))
        assertTrue(may("Docs/a.pdf.s2ptmp"))
        assertFalse("alte Version ist keine Teildatei", may("Docs/a.pdf.leoold"))
        assertFalse("nur das neue Suffix als Name", may("Docs/.leotmp"))
        assertFalse("Teilname", may("Docs/a.pdf.leotmpx"))
        assertTrue(may("Docs/a.pdf.leotmp", planned = setOf(TempCleanup.norm("docs/b.pdf"))))
        assertFalse("Ziel geplant, neue Endung", may("Docs/A.pdf.leotmp", planned = setOf(TempCleanup.norm("docs/a.pdf"))))
        assertFalse("Ziel geplant, alte Endung", may("Docs/A.pdf.s2ptmp", planned = setOf(TempCleanup.norm("docs/a.pdf"))))
        assertEquals("docs/a.pdf", TempCleanup.baseKey("Docs/A.pdf.leotmp"))
        assertEquals("docs/a.pdf", TempCleanup.baseKey("Docs/A.pdf.s2ptmp"))
        assertTrue(TempCleanup.isTempName("x.leotmp") && TempCleanup.isTempName("x.s2ptmp") && !TempCleanup.isTempName("x.leoold"))
    }

    // ---- Papierkorb ----
    @Test fun neverInsideTrash() {
        assertFalse(may("@LeoSync-Bin/2026-11-02/a.txt.s2ptmp"))
        assertFalse(may("Docs/.LeoSync-Bin/2026-11-02/a.txt.s2ptmp"))
        assertFalse(may("Docs\\.LeoSync-Papierkorb\\x\\a.txt.s2ptmp"))
        assertFalse(may(".Sync2PC-Papierkorb/a.txt.s2ptmp"))
        assertTrue("nur ganze Segmente zählen", may("x@LeoSync-Bin/a.txt.s2ptmp"))
    }

    // ---- geplant ----
    @Test fun neverWhenTargetIsPlannedInThisRun() {
        assertFalse(may("Docs/A.pdf.s2ptmp", planned = setOf(TempCleanup.norm("docs/a.pdf"))))
        assertFalse("Fotoprofil mit Backslash", may("2026\\06\\IMG.jpg.s2ptmp", planned = setOf(TempCleanup.norm("2026\\06\\img.jpg"))))
        assertTrue("anderer Pfad geplant", may("Docs/a.pdf.s2ptmp", planned = setOf(TempCleanup.norm("docs/b.pdf"))))
        assertTrue("gleicher Name in anderem Ordner", may("Docs/a.pdf.s2ptmp", planned = setOf(TempCleanup.norm("other/a.pdf"))))
    }

    // ---- Alter ----
    @Test fun onlyWhenOlderThanSevenDays() {
        assertTrue(may(modified = now - TempCleanup.MIN_AGE_MS - 1))
        assertFalse("genau 7 Tage", may(modified = now - TempCleanup.MIN_AGE_MS))
        assertFalse("gestern", may(modified = now - 24L * 3_600_000))
        assertFalse("gerade eben geschrieben (fortsetzbar)", may(modified = now))
    }

    @Test fun unknownOrOddTimeIsNeverDeleted() {
        assertFalse("Zeit 0 = unbekannt", may(modified = 0))
        assertFalse("negativ", may(modified = -5))
        assertFalse("in der Zukunft", may(modified = now + 10 * TempCleanup.MIN_AGE_MS))
    }

    // ---- Lauf ----
    @Test fun onlyRealRunsWithOkOrPartial() {
        assertTrue(may(status = RunStatus.OK))
        assertTrue(may(status = RunStatus.PARTIAL))
        assertFalse("dryRun", may(dryRun = true))
        assertFalse(may(status = RunStatus.INTERRUPTED))
        assertFalse(may(status = RunStatus.CANCELLED))
        assertFalse(may(status = RunStatus.FAILED))
        assertFalse(may(status = RunStatus.RUNNING))
        assertFalse(may(status = RunStatus.WAITING))
    }

    // ---- Ablauf (sweep) ----
    private fun cand(path: String, modified: Long = old) = TempCleanup.Cand(path, path, modified, path)

    @Test fun sweepDeletesOnlyEligibleAndRevalidatesFreshTime() = runBlocking {
        val deleted = ArrayList<String>()
        val removed = TempCleanup.sweep(
            listOf(cand("a.txt.s2ptmp"), cand("b.txt.s2ptmp"), cand("c.txt.s2ptmp"), cand("d.txt.s2ptmp"), cand("e.txt")),
            planned = setOf(TempCleanup.norm("b.txt")), now = now, status = RunStatus.OK, dryRun = false,
            // c: inzwischen frisch beschrieben, d: inzwischen verschwunden
            revalidate = { p -> when (p) { "c.txt.s2ptmp" -> now - 1000; "d.txt.s2ptmp" -> null; else -> old } },
            delete = { deleted += it }, failed = { _, _ -> },
        )
        assertEquals(listOf("a.txt.s2ptmp"), deleted)
        assertEquals(listOf("a.txt.s2ptmp"), removed.map { it.shown })
    }

    @Test fun sweepDeletesNothingWhenRunIsNotEligible() = runBlocking {
        for (st in listOf(RunStatus.INTERRUPTED, RunStatus.CANCELLED, RunStatus.FAILED)) {
            val deleted = ArrayList<String>()
            TempCleanup.sweep(listOf(cand("a.txt.s2ptmp")), noPlan, now, st, false, { old }, { deleted += it }, { _, _ -> })
            assertTrue(st, deleted.isEmpty())
        }
        val deleted = ArrayList<String>()
        TempCleanup.sweep(listOf(cand("a.txt.s2ptmp")), noPlan, now, RunStatus.OK, true, { old }, { deleted += it }, { _, _ -> })
        assertTrue("dryRun", deleted.isEmpty())
    }

    @Test fun sweepErrorIsOnlyReportedAndDoesNotStopTheLoop() = runBlocking {
        val deleted = ArrayList<String>()
        val errors = ArrayList<String>()
        val removed = TempCleanup.sweep(
            listOf(cand("a.txt.s2ptmp"), cand("b.txt.s2ptmp")), noPlan, now, RunStatus.OK, false,
            revalidate = { old },
            delete = { if (it.startsWith("a")) throw java.io.IOException("gesperrt") else deleted += it },
            failed = { c, _ -> errors += c.shown },
        )
        assertEquals(listOf("a.txt.s2ptmp"), errors)
        assertEquals(listOf("b.txt.s2ptmp"), deleted)
        assertEquals(1, removed.size)
    }

    // ---- download_identity nach Laufstatus ----
    private val keys = listOf("1|docs/a.pdf", "1|docs/b.pdf", "1|c.txt", "12|docs/a.pdf", "2|x", "fremd")

    @Test fun identityKeepsPlannedAndOtherProfilesAndDropsRest() {
        val stale = IdentityCleanup.staleKeys(keys, 1, setOf("docs/a.pdf"), RunStatus.OK, false)
        assertEquals(setOf("1|docs/b.pdf", "1|c.txt"), stale.toSet())
    }

    @Test fun identityProfile1NeverTouchesProfile12() {
        val stale = IdentityCleanup.staleKeys(keys, 1, emptySet(), RunStatus.PARTIAL, false)
        assertEquals(setOf("1|docs/a.pdf", "1|docs/b.pdf", "1|c.txt"), stale.toSet())
        val stale12 = IdentityCleanup.staleKeys(keys, 12, emptySet(), RunStatus.OK, false)
        assertEquals(listOf("12|docs/a.pdf"), stale12)
    }

    /** upload_identity (-498): gleiche Abgrenzung; Schlüssel = Profil und Zielpfad klein (Ordner-Profil "/", Fotoprofil "\") */
    @Test fun uploadIdentityProfile1NeverTouchesProfile12() {
        val upKeys = listOf("1|docs/a.pdf", "1|dcim\\2024\\10\\img.jpg", "12|docs/a.pdf", "12|dcim\\2024\\10\\img.jpg", "2|x")
        val stale1 = IdentityCleanup.staleKeys(upKeys, 1, setOf("docs/a.pdf"), RunStatus.OK, false)
        assertEquals(listOf("1|dcim\\2024\\10\\img.jpg"), stale1)
        val stale12 = IdentityCleanup.staleKeys(upKeys, 12, emptySet(), RunStatus.PARTIAL, false)
        assertEquals(setOf("12|docs/a.pdf", "12|dcim\\2024\\10\\img.jpg"), stale12.toSet())
        assertEquals(
            listOf("1|docs/a.pdf", "1|dcim\\2024\\10\\img.jpg"),
            com.sync2pc.app.data.ProfileKeys.ownedIdentityKeys(upKeys, 1))
    }

    @Test fun identityOnlyAfterRealOkOrPartialRun() {
        for (st in listOf(RunStatus.INTERRUPTED, RunStatus.CANCELLED, RunStatus.FAILED))
            assertTrue(st, IdentityCleanup.staleKeys(keys, 1, emptySet(), st, false).isEmpty())
        assertTrue("dryRun", IdentityCleanup.staleKeys(keys, 1, emptySet(), RunStatus.OK, true).isEmpty())
        assertTrue(IdentityCleanup.staleKeys(keys, 1, emptySet(), RunStatus.PARTIAL, false).isNotEmpty())
    }
}

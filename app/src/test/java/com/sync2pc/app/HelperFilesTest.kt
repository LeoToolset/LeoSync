package com.sync2pc.app

import com.sync2pc.app.backup.BackupCodec
import com.sync2pc.app.mirror.FileFilter
import com.sync2pc.app.mirror.HelperFiles
import com.sync2pc.app.mirror.OldFileRecovery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261122-559: Endungen der Hilfsdateien (.leotmp/.leoold, alt .s2ptmp/.s2pold) und Dateiname der Sicherung */
class HelperFilesTest {
    @Test fun newSuffixesAreTheNamesOnlyUsedForNewFiles() {
        assertEquals(".leotmp", HelperFiles.TEMP)
        assertEquals(".leoold", HelperFiles.OLD)
        assertEquals(".s2ptmp", HelperFiles.LEGACY_TEMP)
        assertEquals(".s2pold", HelperFiles.LEGACY_OLD)
    }

    @Test fun bothGenerationsAreRecognisedIgnoringCase() {
        for (n in listOf("a.txt.leotmp", "a.txt.LeoTmp", "a.txt.s2ptmp", "A.TXT.S2PTMP")) assertTrue(n, HelperFiles.isTemp(n))
        for (n in listOf("a.txt.leoold", "a.txt.LEOOLD", "a.txt.s2pold")) assertTrue(n, HelperFiles.isOld(n))
        assertFalse(HelperFiles.isTemp("a.txt.leoold"))
        assertFalse(HelperFiles.isOld("a.txt.leotmp"))
        assertFalse(HelperFiles.isTemp("a.txt"))
        assertFalse(HelperFiles.isTemp("a.leotmp.txt"))
    }

    @Test fun stripKeepsTheBaseNameAndLeavesOthersAlone() {
        assertEquals("a.txt", HelperFiles.stripTemp("a.txt.leotmp"))
        assertEquals("a.txt", HelperFiles.stripTemp("a.txt.s2ptmp"))
        assertEquals("a.txt", HelperFiles.stripOld("a.txt.leoold"))
        assertEquals("a.txt", HelperFiles.stripOld("a.txt.s2pold"))
        assertEquals("a.txt", HelperFiles.stripTemp("a.txt"))
        assertEquals("a.txt.leoold", HelperFiles.stripTemp("a.txt.leoold"))
        assertNull(HelperFiles.tempSuffixOf("a.txt"))
    }

    @Test fun bareSuffixIsNoHelperFile() {
        assertTrue(HelperFiles.isBareSuffix(".leotmp"))
        assertTrue(HelperFiles.isBareSuffix(".s2pold"))
        assertFalse(HelperFiles.isBareSuffix("a.leotmp"))
        assertFalse(HelperFiles.isBareSuffix("a.txt"))
    }

    // 1b: alle vier Endungen sind aus dem Abgleich ausgeschlossen, auch bei Filter mit eigenen Regeln
    @Test fun filterExcludesAllFourSuffixes() {
        val f = FileFilter("", "")
        for (e in listOf(".leotmp", ".leoold", ".s2ptmp", ".s2pold")) assertFalse(e, f.accepts("Docs/a.pdf$e"))
        assertTrue(f.accepts("Docs/a.pdf"))
    }

    // 1c: Wiederanlauf identisch für alte und neue Endung; «Basisdatei fehlt» heisst: alte Version ist die gültige Datei
    @Test fun recoveryDecisionDoesNotDependOnTheSuffixGeneration() {
        assertEquals(OldFileRecovery.Action.RENAME_BACK, OldFileRecovery.decide(baseExists = false, recover = true))
        assertEquals(OldFileRecovery.Action.TRASH_OLD, OldFileRecovery.decide(baseExists = true, recover = true))
        assertEquals(OldFileRecovery.Action.LIST_AS_BASE, OldFileRecovery.decide(baseExists = false, recover = false))
        assertEquals(OldFileRecovery.Action.IGNORE, OldFileRecovery.decide(baseExists = true, recover = false))
        // nie eine Aktion, die endgültig löscht
        assertEquals(setOf("TRASH_OLD", "IGNORE", "RENAME_BACK", "LIST_AS_BASE"), OldFileRecovery.Action.entries.map { it.name }.toSet())
    }

    // Teil 2: Sicherungsdatei
    @Test fun backupFileNameEndsWithLeoAndKeepsDateFormat() {
        assertEquals(".leo", BackupCodec.FILE_EXTENSION)
        assertEquals("LeoSync-Sicherung_2026-11-22.leo", BackupCodec.fileName("LeoSync-Sicherung", "2026-11-22"))
        assertEquals("LeoSync-Backup_2026-11-22.leo", BackupCodec.fileName("LeoSync-Backup", "2026-11-22"))
        assertFalse(BackupCodec.fileName("LeoSync-Backup", "2026-11-22").endsWith(".json"))
    }
}

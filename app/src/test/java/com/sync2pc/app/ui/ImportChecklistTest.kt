package com.sync2pc.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nächster Schritt der Import-Checkliste (SYNC-20261115-353) */
class ImportChecklistTest {
    /** SYNC-20261128-720: neu angelegte Profile warten auch auf den ersten Start, sind aber kein Import */
    @Test fun onlyImportedWaitingProfilesAreListed() {
        val awaiting = setOf(1L, 2L)
        val createdHere = setOf(2L)
        assertTrue("importiert, wartet", inImportChecklist(1L, awaiting, createdHere))
        assertFalse("im Assistenten angelegt", inImportChecklist(2L, awaiting, createdHere))
        assertFalse("schon einmal gelaufen", inImportChecklist(3L, awaiting, createdHere))
        assertTrue("Eintrag aus früherer Version ohne Merker", inImportChecklist(2L, awaiting, emptySet()))
    }

    @Test fun lostFolderComesFirst() {
        assertEquals(ChecklistStep.FOLDER, nextChecklistStep(folderAccessLost = true, pcKnown = false))
        assertEquals(ChecklistStep.FOLDER, nextChecklistStep(folderAccessLost = true, pcKnown = true))
    }

    @Test fun unknownPcNeedsConnectionTest() {
        assertEquals(ChecklistStep.TEST, nextChecklistStep(folderAccessLost = false, pcKnown = false))
    }

    @Test fun otherwiseStartFirstSync() {
        assertEquals(ChecklistStep.SYNC, nextChecklistStep(folderAccessLost = false, pcKnown = true))
    }
}
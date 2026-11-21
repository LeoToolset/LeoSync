package com.sync2pc.app

import com.sync2pc.app.mirror.ClaimEnd
import com.sync2pc.app.mirror.ConflictClaim
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261120-499: Konfliktentscheidung erst vor der Übertragung beanspruchen, ohne Erfolg wieder eintragen */
class ConflictClaimTest {
    @Test fun onlySuccessfulTransferKeepsTheClaim() {
        assertFalse(ConflictClaim.mustRestore(ClaimEnd.DONE))
    }

    @Test fun everyOtherEndRestoresTheDecision() {
        assertTrue("zurückgestellt (Datei während des Laufs geändert)", ConflictClaim.mustRestore(ClaimEnd.DEFERRED))
        assertTrue("Dateifehler", ConflictClaim.mustRestore(ClaimEnd.FAILED))
        assertTrue("Laufabbruch (Netz weg, Abbruch)", ConflictClaim.mustRestore(ClaimEnd.INTERRUPTED))
    }

    @Test fun everyEnumValueIsCovered() {
        // Neuer Endzustand: bewusst entscheiden, ob er die Entscheidung behält (nur DONE darf das)
        for (e in ClaimEnd.values()) assertTrue(e.name, ConflictClaim.mustRestore(e) == (e != ClaimEnd.DONE))
    }

    @Test fun claimsOnlyConflictActionsAndOnlyOnce() {
        assertTrue(ConflictClaim.mustClaim(hasConflictDecision = true, alreadyClaimed = false))
        assertFalse("Wiederholung nach Verbindungsabbruch beansprucht nicht erneut", ConflictClaim.mustClaim(true, alreadyClaimed = true))
        assertFalse("gewöhnliche Aktion", ConflictClaim.mustClaim(hasConflictDecision = false, alreadyClaimed = false))
    }

    @Test fun undoneDecisionIsNotExecuted() {
        assertTrue(ConflictClaim.mayExecute(1))
        assertFalse("Benutzer hat «Rückgängig» gedrückt (0 Zeilen)", ConflictClaim.mayExecute(0))
    }
}
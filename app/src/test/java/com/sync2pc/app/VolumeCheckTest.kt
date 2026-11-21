package com.sync2pc.app

import com.sync2pc.app.mirror.Guard
import com.sync2pc.app.mirror.GuardKind
import com.sync2pc.app.mirror.VolumeCheck
import com.sync2pc.app.mirror.VolumeCheck.Action
import com.sync2pc.app.mirror.VolumeStamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** B12 (SYNC-20261114-341, Variante B): Kennzeichen des Laufwerks = Erstellungszeit des Freigabe-Stamms */
class VolumeCheckTest {
    private val fp = VolumeStamp.fingerprint("\\\\NAS\\Daten", "")
    private val t = 1_700_000_000L

    @Test fun firstTimeRemembersSilently() {
        assertEquals(Action.REMEMBER, VolumeCheck.decide(null, null, fp, t))
    }

    @Test fun sameStampProceeds() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, fp, t))
    }

    @Test fun differentStampHalts() {
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, fp, t + 5))
    }

    @Test fun pathOrShareChangeRemembersAgainInsteadOfHalting() {
        val other = VolumeStamp.fingerprint("\\\\NAS\\Andere", "")
        assertEquals(Action.REMEMBER, VolumeCheck.decide(fp, t, other, t + 999))
    }

    @Test fun noStatementNeverBlocksNorRemembers() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(null, null, fp, null))
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, fp, null))
    }

    @Test fun unusableStampsAreNoStatement() {
        assertNull(VolumeStamp.fromMillis(null))
        assertNull(VolumeStamp.fromMillis(0))
        assertNull("Windows-Nullzeit 1601", VolumeStamp.fromMillis(-11_644_473_600_000L))
        assertNull("vor 1980", VolumeStamp.fromMillis(100_000L))
        assertEquals(1_700_000_000L, VolumeStamp.fromMillis(1_700_000_000_999L))
    }

    @Test fun fingerprintIgnoresCaseAndSlashesAndSeparatesPaths() {
        assertEquals(VolumeStamp.fingerprint("\\\\NAS\\Daten", "Fotos/"), VolumeStamp.fingerprint("\\\\nas\\daten ", "\\fotos"))
        assertNotEquals(VolumeStamp.fingerprint("\\\\nas\\daten", "a"), VolumeStamp.fingerprint("\\\\nas\\daten", "b"))
    }

    // --- SYNC-20261120-522: zweites Kennzeichen (Datenträger-Kennung) ---
    private val id1 = "1a2b3c4d/1700000000"
    private val id2 = "99999999/1700000000"

    @Test fun updateAddsIdSilentlyWhenOnlyOldStampWasStored() {
        assertEquals(Action.REMEMBER, VolumeCheck.decide(fp, t, null, fp, t, id1))
    }

    @Test fun bothSameProceeds() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, id1, fp, t, id1))
    }

    @Test fun oldStampSameButIdDiffersHalts() {
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, id1, fp, t, id2))
    }

    // SYNC-20261121-543: gleiche Seriennummer = dasselbe Laufwerk, auch wenn Stamm- oder Datenträgerzeit abweichen (Samba/NAS: Zeit des Verzeichnisses)
    @Test fun sameSerialIgnoresChangedStampAndVolumeTime() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, id1, fp, t + 5, id1))
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, id1, fp, t + 5, "1a2b3c4d/1799999999"))
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, "b:1a2b3c4d/1700000000", fp, t + 9, "b:1a2b3c4d/1700000777"))
    }

    @Test fun differentSerialHaltsEvenWithSameTimes() {
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, id1, fp, t, id2))
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, "b:1a2b3c4d/1", fp, t, "b:99999999/1"))
    }

    @Test fun serialOfReadsPlainAndLevelIds() {
        assertEquals("1a2b3c4d", VolumeStamp.serialOf("1a2b3c4d/1700000000"))
        assertEquals("1a2b3c4d", VolumeStamp.serialOf("b:1a2b3c4d/1700000000"))
        assertNull(VolumeStamp.serialOf(""))
        assertNull(VolumeStamp.serialOf("garbage"))
        assertNull(VolumeStamp.serialOf("r:/123"))
    }

    @Test fun withoutReadableSerialTimeComparisonStillApplies() {
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, null, fp, t + 5, id1))   // nur Stamm gemerkt, kein Seriennummer-Vergleich möglich
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, "garbage", fp, t, "other"))
    }

    @Test fun idUnreadableFallsBackToStampOnly() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, id1, fp, t, null))
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, id1, fp, t + 5, null))
    }

    @Test fun updateDoesNotHaltWhenOnlyOldStampStoredAndStampDiffersIsStillOldBehaviour() {
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, null, fp, t + 5, id1))
    }

    @Test fun stampUnreadableIdDecides() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, id1, fp, null, id1))
        assertEquals(Action.HALT, VolumeCheck.decide(fp, t, id1, fp, null, id2))
    }

    @Test fun bothUnreadableNeverBlocksNorRemembers() {
        assertEquals(Action.PROCEED, VolumeCheck.decide(fp, t, id1, fp, null, null))
        assertEquals(Action.PROCEED, VolumeCheck.decide(null, null, null, fp, null, null))
    }

    @Test fun fingerprintChangeRemembersAgain() {
        val other = VolumeStamp.fingerprint("\\\\NAS\\Andere", "")
        assertEquals(Action.REMEMBER, VolumeCheck.decide(fp, t, id1, other, t + 9, id2))
    }

    @Test fun firstTimeWithIdOnlyRemembers() {
        assertEquals(Action.REMEMBER, VolumeCheck.decide(null, null, null, fp, null, id1))
    }

    @Test fun volumeIdUnusableValuesAreNoStatement() {
        assertNull("Seriennummer 0", VolumeStamp.volumeId(0, 1_700_000_000_000L))
        assertNull("Zeit fehlend", VolumeStamp.volumeId(5, null))
        assertNull("Zeit vor 1980", VolumeStamp.volumeId(5, 100_000L))
        assertEquals("0000002a/1700000000", VolumeStamp.volumeId(42, 1_700_000_000_999L))
        assertEquals("ffffffff/1700000000", VolumeStamp.volumeId(-1, 1_700_000_000_000L))
    }

    // SYNC-20261120-531: Ebene der Abfrage (Stamm/Basisordner) darf keinen Falschalarm auslösen
    @Test fun levelIdsOnlyComparableOnSameLevel() {
        val root = VolumeStamp.withLevel("abcdefaa/1795199344", fromBase = false)
        val base = VolumeStamp.withLevel("abcdefaa/1795199999", fromBase = true)
        assertEquals("r:abcdefaa/1795199344", root)
        assertEquals("b:abcdefaa/1795199999", base)
        assertEquals(true, VolumeStamp.sameLevel(root, root))
        assertEquals(false, VolumeStamp.sameLevel(root, base))
        assertEquals(false, VolumeStamp.sameLevel("abcdefaa/1795199344", base)) // alte Kennung ohne Ebene (0.24.8)
        assertEquals(false, VolumeStamp.sameLevel("", ""))
    }

    @Test fun differentLevelCountsAsNotStoredAndRemembersInsteadOfHalting() {
        // Engine setzt die gemerkte Kennung bei anderer Ebene auf null: gleiche Stamm-Zeit -> nur neu merken, nie HALT
        assertEquals(Action.REMEMBER, VolumeCheck.decide(fp, t, null, fp, t, VolumeStamp.withLevel("abcdefaa/1795199999", true)))
    }

    @Test fun guardKindIsStorable() {
        assertEquals(GuardKind.VOLUME_CHANGED, GuardKind.valueOf(Guard(1, GuardKind.VOLUME_CHANGED).kind.name))
    }
}
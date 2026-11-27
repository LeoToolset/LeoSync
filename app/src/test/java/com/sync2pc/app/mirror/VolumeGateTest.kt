package com.sync2pc.app.mirror

import com.sync2pc.app.data.Profile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Gemeinsame Laufwerksprüfung beim Öffnen (SYNC-20261126-639 Teil C), für Foto- und Ordner-Profile gleich */
class VolumeGateTest {

    private class Memory : VolumeMemory {
        var guard: Guard? = null
        var stamp: Pair<String, Long>? = null
        var id: Pair<String, String>? = null
        var accept = false
        val notes = ArrayList<String>()
        override fun get(profileId: Long) = guard
        override fun set(g: Guard) { guard = g }
        override fun volume(profileId: Long) = stamp
        override fun volumeId(profileId: Long) = id
        override fun rememberVolume(profileId: Long, fingerprint: String, stamp: Long?, id: String?, replace: Boolean) {
            if (stamp != null) this.stamp = fingerprint to stamp else if (replace) this.stamp = null
            if (id != null) this.id = fingerprint to id else if (replace) this.id = null
        }
        override fun noteVolumeCheck(profileId: Long, line: String) { notes += line }
        var halted: SeenVolume? = null
        override fun noteHaltedVolume(profileId: Long, seen: SeenVolume) { halted = seen }
        override fun haltedVolume(profileId: Long) = halted
        override fun clearHaltedVolume(profileId: Long) { halted = null }
        override fun acceptVolumeOnce(profileId: Long) { accept = true }
        override fun takeVolumeAccept(profileId: Long) = accept.also { accept = false }
    }

    private val profile = Profile(id = 7, name = "Fotos", smbPath = "\\\\pc\\Fotos")
    private val old = "b:11111111/1700000000"
    private val other = "b:22222222/1700000000"

    private fun check(
        m: Memory, id: String?, dryRun: Boolean = false, stamp: Long? = 1_700_000_000L, p: Profile = profile,
        root: () -> String? = { null },
    ) = VolumeGate.check(m, p, dryRun, { stamp }, { id }, root)

    private fun halts(block: () -> Unit) {
        try { block(); fail("VolumeChangedException erwartet") } catch (e: VolumeChangedException) {
            assertEquals(GuardKind.VOLUME_CHANGED, e.guard.kind)
            assertEquals(7L, e.guard.profileId)
        }
    }

    @Test fun firstTimeRemembersThenSameProceeds() {
        val m = Memory()
        check(m, old)
        assertEquals(old, m.id?.second)
        check(m, old)
        assertNull(m.guard)
    }

    @Test fun otherDriveHaltsSetsTheGuardAndKeepsTheRememberedValue() {
        val m = Memory()
        check(m, old)
        halts { check(m, other) }
        assertEquals(GuardKind.VOLUME_CHANGED, m.guard?.kind)
        assertEquals(old, m.id?.second)
    }

    @Test fun openDecisionBlocksEveryRealPathWithoutAsking() {
        val m = Memory()
        m.guard = Guard(7, GuardKind.VOLUME_CHANGED)
        halts { VolumeGate.check(m, profile, false, { fail("nicht lesen"); null }, { null }, { null }) }
    }

    @Test fun otherGuardKindsDoNotBlockHere() {
        val m = Memory()
        m.guard = Guard(7, GuardKind.MASS_DELETE)
        check(m, old)
    }

    @Test fun unreadableNeverBlocksAndRemembersNothing() {
        val m = Memory()
        check(m, null, stamp = null)
        assertNull(m.id)
        check(m, old)
        check(m, null, stamp = null)
        assertNull(m.guard)
    }

    @Test fun simulationOnlyReports() {
        val m = Memory()
        check(m, old, dryRun = true)
        assertNull(m.id)
        assertTrue(m.notes.isEmpty())
        check(m, old)
        m.accept = true
        halts { check(m, other, dryRun = true) }
        assertNull(m.guard)
        assertTrue("Antwort nicht verbraucht", m.accept)
    }

    @Test fun acceptTakesTheNewDriveExactlyOnce() {
        val m = Memory()
        check(m, old)
        m.accept = true
        check(m, other)
        assertEquals(other, m.id?.second)
        halts { check(m, old) }
    }

    @Test fun acceptIsKeptWhileNothingIsReadable() {
        val m = Memory()
        check(m, old)
        m.accept = true
        check(m, null, stamp = null)
        assertTrue(m.accept)
    }

    /** «weiter» gilt nur für das gesehene Laufwerk, auch wenn danach lange keine Verbindung zustande kommt */
    @Test fun continueBindsToTheSeenDriveSoAThirdDriveHaltsAgain() {
        val m = Memory()
        check(m, old)
        halts { check(m, other) }
        VolumeGate.accept(m, 7)
        m.guard = null // MirrorGuard.resolve räumt die Frage danach ab
        assertEquals(other, m.id?.second)
        assertTrue("kein offenes Merkzeichen", !m.accept)
        halts { check(m, "b:33333333/1700000000") }
        m.guard = null
        check(m, other)
    }

    /** Offene Frage aus einer früheren Version (ohne gesehene Kennzeichen): wie bisher einmal übernehmen */
    @Test fun continueWithoutSeenValuesFallsBackToTheOneTimeAccept() {
        val m = Memory()
        VolumeGate.accept(m, 7)
        assertTrue(m.accept)
    }

    @Test fun simulationHaltStoresNothingForContinue() {
        val m = Memory()
        check(m, old)
        halts { check(m, other, dryRun = true) }
        assertNull(m.halted)
    }

    @Test fun openQuestionAlsoBlocksQueuingWithoutConnection() {
        val m = Memory()
        VolumeGate.requireNoOpenQuestion(m, profile)
        m.guard = Guard(7, GuardKind.VOLUME_CHANGED)
        halts { VolumeGate.requireNoOpenQuestion(m, profile) }
    }

    @Test fun pathChangeIsRememberedAnewAndUnsavedProfileIsSkipped() {
        val m = Memory()
        check(m, old)
        check(m, other, p = profile.copy(smbPath = "\\\\pc\\Neu"))
        assertNull(m.guard)
        VolumeGate.check(m, profile.copy(id = 0), false, { fail("nicht lesen"); null }, { null }, { null })
    }

    // ---- SYNC-20261126-644: Vergleich je Ebene (Tabelle der Vorgabe) ---------------------------------

    private val baseA = "b:aaaaaaaa/1700000000"
    private val baseB = "b:bbbbbbbb/1700000000"
    private val rootA = "r:aaaaaaaa/1600000000"
    private val rootB = "r:bbbbbbbb/1600000000"
    private val noRoot: () -> String? = { fail("Stamm nicht lesen"); null }

    private fun remembered(id: String, stamp: Long? = null) = Memory().also { check(it, id, stamp = stamp) }

    @Test fun baseToBase() {
        val m = remembered(baseA)
        check(m, "b:aaaaaaaa/1699999999", root = noRoot)
        halts { check(m, baseB, root = noRoot) }
    }

    /** Zielordner fehlt: nur die Seriennummer zählt, die Zeit nie; die b-Kennung bleibt gemerkt */
    @Test fun baseRememberedFolderMissingSameSerialProceedsAndKeepsTheBaseValue() {
        val m = remembered(baseA)
        check(m, rootA, root = noRoot)
        assertEquals(baseA, m.id?.second)
        // auch mit neu zu merkendem Stamm-Zeitstempel bleibt die b-Kennung
        check(m, rootA, stamp = 1_700_000_000L, root = noRoot)
        assertEquals(baseA, m.id?.second)
        assertEquals(1_700_000_000L, m.stamp?.second)
        // gleiche Seriennummer, abweichende Stamm-Zeit: die Seriennummer entscheidet
        check(m, rootA, stamp = 1_700_000_500L, root = noRoot)
        assertNull(m.guard)
    }

    @Test fun baseRememberedFolderMissingOtherSerialHaltsAndContinueRemembersTheRootLevel() {
        val m = remembered(baseA)
        halts { check(m, rootB, stamp = null, root = noRoot) }
        assertEquals(baseA, m.id?.second)
        VolumeGate.accept(m, 7)
        m.guard = null
        assertEquals(rootB, m.id?.second)
        check(m, rootB, stamp = null, root = noRoot)
    }

    @Test fun baseRememberedNothingReadableNeverBlocks() {
        val m = remembered(baseA)
        check(m, null, stamp = null, root = noRoot)
        assertEquals(baseA, m.id?.second)
    }

    @Test fun rootToRoot() {
        val m = remembered(rootA)
        check(m, rootA, root = noRoot)
        halts { check(m, rootB, root = noRoot) }
    }

    /** Eingehängter Datenträger: Stamm unverändert, Zielordner neu auf anderer Seriennummer = keine Rückfrage */
    @Test fun rootRememberedFolderNowExistsComparesRootFirstThenRemembersBase() {
        val m = remembered(rootA)
        check(m, baseB, root = { rootA })
        assertNull(m.guard)
        assertEquals(baseB, m.id?.second)
    }

    @Test fun rootRememberedFolderNowExistsOnOtherDriveHaltsAndContinueRemembersTheBaseLevel() {
        val m = remembered(rootA)
        halts { check(m, baseB, root = { rootB }) }
        assertEquals(rootA, m.id?.second)
        VolumeGate.accept(m, 7)
        m.guard = null
        assertEquals(baseB, m.id?.second)
    }

    /** Nie blockieren, aber ungeprüft nichts Neues merken: der nächste Zugriff vergleicht */
    @Test fun rootUnreadableProceedsAndKeepsTheRootValue() {
        val m = remembered(rootA)
        check(m, baseB, root = { null })
        assertEquals(rootA, m.id?.second)
        halts { check(m, baseB, root = { rootB }) }
    }

    @Test fun rootNotReadNeverRemembersTheBaseValue() {
        assertEquals(VolumeLevels(null, null, keepStored = true), VolumeLevels.of(rootA, baseB, null, false))
    }

    @Test fun networkErrorInsideATransportExceptionIsPassedOn() {
        val wrapped = RuntimeException(com.hierynomus.protocol.transport.TransportException("weg"))
        try { com.sync2pc.app.smb.volumeQuery<String> { throw wrapped }; fail("Netzfehler erwartet") }
        catch (e: RuntimeException) { assertTrue(e === wrapped) }
    }

    @Test fun timeIsNeverComparedAcrossLevels() {
        assertEquals(VolumeLevels(null, null, keepStored = true), VolumeLevels.of(baseA, "r:kaputt", null, false))
        val equalSerial = VolumeLevels.of(baseA, rootA, null, false)
        assertEquals(equalSerial.stored, equalSerial.now)
    }

    @Test fun networkErrorDuringTheQueryAbortsInsteadOfProceeding() {
        val m = remembered(rootA)
        m.accept = true
        try {
            check(m, baseB, root = { throw java.net.SocketTimeoutException("weg") })
            fail("Netzfehler erwartet")
        } catch (e: java.net.SocketTimeoutException) { }
        assertEquals(rootA, m.id?.second)
        assertTrue("Antwort nicht verbraucht", m.accept)
    }

    @Test fun volumeQueryPassesNetworkErrorsOnAndTreatsOtherAnswersAsUnreadable() {
        try {
            com.sync2pc.app.smb.volumeQuery<String> { throw java.net.SocketException("weg") }
            fail("Netzfehler erwartet")
        } catch (e: java.net.SocketException) { }
        assertNull(com.sync2pc.app.smb.volumeQuery<String> { throw IllegalStateException("nicht unterstützt") })
    }
}

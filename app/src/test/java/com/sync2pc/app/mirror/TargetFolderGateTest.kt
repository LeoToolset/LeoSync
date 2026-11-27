package com.sync2pc.app.mirror

import com.sync2pc.app.FakeShare
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.ProfileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Schutzbremse «PC-Ordner nicht gefunden» für Fotoprofile (SYNC-20261126-644) */
class TargetFolderGateTest {

    private class Memory : TargetMemory {
        var guard: Guard? = null
        var accepted: String? = null
        override fun get(profileId: Long) = guard
        override fun set(g: Guard) { guard = g }
        override fun emptyTargetAccepted(profileId: Long) = accepted
        override fun acceptEmptyTarget(profileId: Long, fingerprint: String) { accepted = fingerprint }
        override fun clearEmptyTarget(profileId: Long) { accepted = null }
    }

    private val profile = Profile(id = 3, name = "Fotos", profileType = ProfileType.PHOTOS.name, smbPath = "\\\\pc\\Fotos")
    private val fingerprint = VolumeStamp.fingerprint(profile.smbPath, profile.remoteSubfolder)

    private fun check(m: Memory, backups: Boolean, content: Boolean, dryRun: Boolean = false, p: Profile = profile) =
        TargetFolderGate.check(m, p, dryRun, { backups }, { content })

    private fun halts(block: () -> Unit) {
        try { block(); fail("TargetMissingException erwartet") } catch (e: TargetMissingException) {
            assertEquals(GuardKind.REMOTE_MISSING, e.guard.kind)
        }
    }

    @Test fun rule() {
        assertTrue(TargetFolderGate.mustHalt(hasBackups = true, hasContent = false, accepted = false))
        assertFalse(TargetFolderGate.mustHalt(hasBackups = false, hasContent = false, accepted = false))
        assertFalse(TargetFolderGate.mustHalt(hasBackups = true, hasContent = true, accepted = false))
        assertFalse(TargetFolderGate.mustHalt(hasBackups = true, hasContent = false, accepted = true))
    }

    @Test fun missingOrEmptyAfterABackupHaltsAndSetsTheGuard() {
        val m = Memory()
        halts { check(m, backups = true, content = false) }
        assertEquals(GuardKind.REMOTE_MISSING, m.guard?.kind)
    }

    @Test fun firstBackupAndFilledFolderProceed() {
        val m = Memory()
        check(m, backups = false, content = false)
        check(m, backups = true, content = true)
        assertNull(m.guard)
    }

    @Test fun openDecisionBlocksEveryRealPath() {
        val m = Memory()
        m.guard = Guard(3, GuardKind.REMOTE_MISSING)
        halts { check(m, backups = true, content = true) }
    }

    @Test fun folderIsRightHoldsUntilTheFolderHasContentAgain() {
        val m = Memory()
        m.accepted = fingerprint
        check(m, backups = true, content = false)
        check(m, backups = true, content = false)
        assertEquals(fingerprint, m.accepted)
        check(m, backups = true, content = true)
        assertNull("wieder scharf", m.accepted)
        halts { check(m, backups = true, content = false) }
    }

    /** Der Lauf verbindet vor dem Upload und danach nicht mehr: schon die erste Sicherung macht die Bremse wieder scharf */
    @Test fun firstBackupAfterFolderIsRightReArmsWithoutAnotherCheck() {
        val m = Memory()
        m.accepted = fingerprint
        check(m, backups = true, content = false)
        TargetFolderGate.backupArrived(m, 3)
        halts { check(m, backups = true, content = false) }
    }

    @Test fun openVolumeQuestionIsNotOverwritten() {
        val m = Memory()
        val racing = object : TargetMemory by m {
            override fun get(profileId: Long) = Guard(3, GuardKind.VOLUME_CHANGED)
        }
        halts { TargetFolderGate.check(racing, profile, false, { true }, { false }) }
        assertNull(m.guard)
    }

    @Test fun acceptDoesNotCountForAnotherTarget() {
        val m = Memory()
        m.accepted = fingerprint
        halts { check(m, backups = true, content = false, p = profile.copy(remoteSubfolder = "Neu")) }
    }

    @Test fun simulationOnlyReports() {
        val m = Memory()
        halts { check(m, backups = true, content = false, dryRun = true) }
        assertNull(m.guard)
        m.accepted = fingerprint
        check(m, backups = true, content = true, dryRun = true)
        assertEquals(fingerprint, m.accepted)
    }

    @Test fun mirrorProfilesKeepTheirOwnRule() {
        val m = Memory()
        TargetFolderGate.check(m, profile.copy(profileType = ProfileType.MIRROR.name), false, { fail("nicht lesen"); true }, { false })
        assertNull(m.guard)
    }

    @Test fun contentIgnoresOnlyTheAppsOwnFolders() {
        assertFalse("Ordner fehlt", TargetFolderGate.hasContent(FakeShare("Ziel")))
        assertFalse("nur Papierkörbe", TargetFolderGate.hasContent(
            FakeShare("Ziel").addDir(MirrorEngine.TRASH_DIRS.first()).addDir(MirrorEngine.TRASH_DIRS.last())))
        assertTrue(TargetFolderGate.hasContent(FakeShare("Ziel").addDir("2026")))
        assertTrue(TargetFolderGate.hasContent(FakeShare("Ziel").add("a.jpg")))
        assertFalse("leerer Freigabe-Stamm", TargetFolderGate.hasContent(FakeShare("")))
        assertTrue(TargetFolderGate.hasContent(FakeShare("").add("a.jpg")))
    }
}

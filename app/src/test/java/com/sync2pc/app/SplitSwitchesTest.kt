package com.sync2pc.app

import com.sync2pc.app.backup.BackupCodec
import com.sync2pc.app.backup.BackupContent
import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.ProfileOverlap
import com.sync2pc.app.data.ProfileOverlap.Kind
import com.sync2pc.app.sync.RemoteFinder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261125-583: Zusatzschalter «Fotos und Videos trennen» / «Nach Quelle trennen» (Überschneidung, Sicherung, Suche auf dem PC). */
class SplitSwitchesTest {
    private val size = 500L
    private fun photos(id: Long, path: String, folders: String) = Profile(id = id, name = "P$id", smbPath = path, sourceFolders = folders)
    private val target = "\\\\192.0.2.3\\Fotos"
    private val existing = photos(1, target, "DCIM/Camera/")

    // ---- ProfileOverlap ----
    @Test fun sameTargetOtherSwitchesIsBlocked() {
        val a = photos(0, target, "Pictures/WhatsApp/").copy(splitByType = true)
        assertEquals(Kind.BLOCKED, ProfileOverlap.check(a, listOf(existing))?.kind)
        val b = photos(0, target, "Pictures/WhatsApp/").copy(splitBySource = true)
        assertEquals(Kind.BLOCKED, ProfileOverlap.check(b, listOf(existing))?.kind)
    }

    @Test fun sameTargetSameSwitchesIsNotBlocked() {
        val other = existing.copy(splitByType = true, splitBySource = true)
        val p = photos(0, target, "Pictures/WhatsApp/").copy(splitByType = true, splitBySource = true)
        val hit = ProfileOverlap.check(p, listOf(other))
        assertTrue(hit == null || hit.kind != Kind.BLOCKED)
    }

    @Test fun switchesInFlatProfilesDoNotCountForOverlap() {
        val flat = FolderLayout.FLAT.code
        val other = existing.copy(folderLayout = flat)
        val p = photos(0, target, "Pictures/WhatsApp/").copy(folderLayout = flat, splitByType = true)
        val hit = ProfileOverlap.check(p, listOf(other))
        assertTrue(hit == null || hit.kind != Kind.BLOCKED)
    }

    // ---- Sicherung ----
    private fun content(p: Profile) = BackupContent(
        appVersion = "0.26.0", createdAt = 1_700_000_000_000, settings = emptyMap(), profiles = listOf(p),
        passwords = emptyMap(), mappings = emptyList(), synced = emptyList(), mirrorStates = emptyList(),
    )

    @Test fun switchesSurviveBackupRoundTrip() {
        val p = Profile(id = 7, name = "Fotos", smbPath = target, sourceFolders = "DCIM/Camera/", splitByType = true, splitBySource = true)
        val json = BackupCodec.encode(content(p), exportPassword = null, iterations = 1_000)
        val back = BackupCodec.parse(json, null).content.profiles.single()
        assertTrue(back.splitByType); assertTrue(back.splitBySource)
    }

    @Test fun backupWithoutTheFieldsMeansBothOff() {
        val p = Profile(id = 7, name = "Fotos", smbPath = target, sourceFolders = "DCIM/Camera/")
        val json = BackupCodec.encode(content(p), exportPassword = null, iterations = 1_000)
        // wie eine Sicherung einer älteren Version: die Felder fehlen
        val old = json.replace("\"splitByType\"", "\"xByType\"").replace("\"splitBySource\"", "\"xBySource\"")
        val back = BackupCodec.parse(old, null).content.profiles.single()
        assertFalse(back.splitByType); assertFalse(back.splitBySource)
    }

    // ---- Suche auf dem PC ("Speicher freigeben") ----
    private fun elsewhere(share: FakeShare, stored: String, layout: FolderLayout, depth: Int, hash: String = "H") =
        RemoteFinder(share).existsElsewhere(stored, size, layout, null, depth) { hash }

    @Test fun foundInOtherSourceFolderOfRenamedMonthFolder() {
        val share = FakeShare("Fotos").add("2026\\06 - Ägypten\\WhatsApp\\a.jpg", size, "H")
        assertTrue(elsewhere(share, "Fotos\\2026\\06\\Camera\\a.jpg", FolderLayout.MONTH_SUFFIX, 1))
    }

    @Test fun twoLevelsFoundUnderOtherTypeFolder() {
        val share = FakeShare("Fotos").add("2026\\06\\Camera\\Videos\\a.jpg", size, "H")
        assertTrue(elsewhere(share, "Fotos\\2026\\06\\Camera\\Fotos\\a.jpg", FolderLayout.MONTH_SUFFIX, 2))
    }

    @Test fun otherContentIsNotFound() {
        val share = FakeShare("Fotos").add("2026\\06\\WhatsApp\\a.jpg", size, "ANDERS")
        assertFalse(elsewhere(share, "Fotos\\2026\\06\\Camera\\a.jpg", FolderLayout.MONTH_SUFFIX, 1))
    }

    @Test fun ownFolderIsSkipped() {
        val share = FakeShare("Fotos").add("2026\\06\\Camera\\a.jpg", size + 1, "H")
        assertFalse(elsewhere(share, "Fotos\\2026\\06\\Camera\\a.jpg", FolderLayout.MONTH_SUFFIX, 1))
        assertEquals(0, share.hashReads)
    }

    @Test fun withoutEnoughLevelsMeansNotFound() {
        val share = FakeShare("Fotos").add("2026\\06 - X\\a.jpg", size, "H")
        // gespeicherter Pfad hat keine Zusatzebene, obwohl das Profil eine verlangt: sicher «nicht gefunden»
        assertFalse(elsewhere(share, "2026\\a.jpg", FolderLayout.MONTH_SUFFIX, 1))
    }

    @Test fun zeroDepthBehavesAsBefore() {
        val share = FakeShare("Fotos").add("2026\\06 - Ägypten\\a.jpg", size, "H")
        assertTrue(elsewhere(share, "Fotos\\2026\\06\\a.jpg", FolderLayout.MONTH_SUFFIX, 0))
        assertNull(null)
    }

    @Test fun yearFamilyFindsInOtherSubfolderDepth() {
        val share = FakeShare("Fotos").add("2026 Urlaub\\WhatsApp\\a.jpg", size, "H")
        assertTrue(elsewhere(share, "Fotos\\2026\\Camera\\a.jpg", FolderLayout.YEAR_ONLY, 1))
    }
}

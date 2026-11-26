package com.sync2pc.app.sync

import android.Manifest
import com.sync2pc.app.sync.MediaAccess.StaleLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SYNC-20261120-497: Medienzugriff als gemeinsame Vorbedingung. Ohne vollen Zugriff darf ein Fotolauf nicht als «nichts zu tun» enden,
 * die Erinnerung nicht schweigen und die Löschlogik keine Datei für «gelöscht» halten.
 */
class MediaAccessTest {
    private val images = Manifest.permission.READ_MEDIA_IMAGES
    private val video = Manifest.permission.READ_MEDIA_VIDEO
    private val selected = Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    private val readStorage = Manifest.permission.READ_EXTERNAL_STORAGE
    private val writeStorage = Manifest.permission.WRITE_EXTERNAL_STORAGE

    // ---- Zugriffsstufe ------------------------------------------------------------------------------

    @Test fun fullOnApi33PlusNeedsImagesAndVideo() {
        assertEquals(MediaAccessLevel.FULL, MediaAccess.levelOf(33, setOf(images, video)))
        assertEquals(MediaAccessLevel.FULL, MediaAccess.levelOf(36, setOf(images, video, selected)))
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(33, setOf(images)))
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(33, setOf(video)))
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(33, emptySet()))
    }

    @Test fun selectedPhotosOnApi34PlusIsPartialNeverFull() {
        assertEquals(MediaAccessLevel.PARTIAL, MediaAccess.levelOf(34, setOf(selected)))
        assertEquals(MediaAccessLevel.PARTIAL, MediaAccess.levelOf(36, setOf(selected)))
        // Teilzugriff ist nie ausreichend
        assertTrue(MediaAccess.levelOf(34, setOf(selected)) != MediaAccessLevel.FULL)
    }

    @Test fun selectedPhotosPermissionIsIgnoredBeforeApi34() {
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(33, setOf(selected)))
    }

    @Test fun legacyStorageRules() {
        // Android 10 braucht Lesen und Schreiben, Android 11 bis 12 nur Lesen
        assertEquals(MediaAccessLevel.FULL, MediaAccess.levelOf(29, setOf(readStorage, writeStorage)))
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(29, setOf(readStorage)))
        assertEquals(MediaAccessLevel.FULL, MediaAccess.levelOf(30, setOf(readStorage)))
        assertEquals(MediaAccessLevel.FULL, MediaAccess.levelOf(32, setOf(readStorage)))
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(32, emptySet()))
        // Medienrechte der API 33 zählen unter API 32 nicht
        assertEquals(MediaAccessLevel.NONE, MediaAccess.levelOf(32, setOf(images, video)))
    }

    @Test fun requiredListMatchesTheSetupCard() {
        assertEquals(listOf(images, video), MediaAccess.requiredFor(34))
        assertEquals(listOf(readStorage), MediaAccess.requiredFor(31))
        assertEquals(listOf(readStorage, writeStorage), MediaAccess.requiredFor(29))
    }

    // ---- Lauf-Vorbedingung: Fehlerkennung ----------------------------------------------------------------

    @Test fun runPreconditionYieldsErrorOnlyWithoutFullAccess() {
        assertNull(MediaAccess.errorKey(MediaAccessLevel.FULL))
        assertEquals("err_media_access_none", MediaAccess.errorKey(MediaAccessLevel.NONE))
        assertEquals("err_media_access_partial", MediaAccess.errorKey(MediaAccessLevel.PARTIAL))
    }

    @Test fun bothErrorsAreAProblemOfKindMediaAccess() {
        for (key in listOf(MediaAccess.KEY_NONE, MediaAccess.KEY_PARTIAL)) {
            assertEquals(ProblemKind.MEDIA_ACCESS, ProblemKinds.fromKeys(setOf(key)))
        }
        // Eine bekannte andere Ursache wird nicht überdeckt
        assertEquals(ProblemKind.LOGIN, ProblemKinds.fromKeys(setOf("err_friendly_login")))
    }

    @Test fun mediaAccessProblemIsAHardErrorOnThisDeviceWithGrantAction() {
        val k = ProblemKind.MEDIA_ACCESS
        assertTrue(k.isError)
        assertEquals(ProblemScope.DEVICE, k.scope)
        assertTrue(ProblemAction.OPEN_APP_SETTINGS in k.actions)
        assertTrue(ProblemAction.RETRY in k.actions)
    }

    @Test fun problemSurvivesStorageRoundTrip() {
        val p = Problem(7, ProblemKind.MEDIA_ACCESS, detail = "{x}")
        assertEquals(p, Problem.decode(7, p.encode()))
    }

    // ---- Benachrichtigung: einmal, kein Dauerlärm -------------------------------------------------------

    @Test fun automaticRunNotifiesOnlyWhenTheStateIsNew() {
        assertTrue(MediaAccess.shouldNotify(manual = false, previous = null))
        assertTrue(MediaAccess.shouldNotify(manual = false, previous = ProblemKind.PC_UNREACHABLE))
        assertFalse(MediaAccess.shouldNotify(manual = false, previous = ProblemKind.MEDIA_ACCESS))
    }

    @Test fun manualRunAlwaysNotifies() {
        assertTrue(MediaAccess.shouldNotify(manual = true, previous = ProblemKind.MEDIA_ACCESS))
        assertTrue(MediaAccess.shouldNotify(manual = true, previous = null))
    }

    // ---- Erinnerung «lange nicht gesichert» ------------------------------------------------------------------

    @Test fun staleLineWithoutAccessIsAlwaysEmitted() {
        // «0 wartende Dateien» darf ohne Zugriff nicht überspringen
        assertEquals(StaleLine.NO_ACCESS, MediaAccess.staleLine(MediaAccessLevel.NONE, 0))
        assertEquals(StaleLine.NO_ACCESS, MediaAccess.staleLine(MediaAccessLevel.PARTIAL, 0))
        assertEquals(StaleLine.NO_ACCESS, MediaAccess.staleLine(MediaAccessLevel.NONE, 12))
    }

    @Test fun staleLineWithAccessKeepsTheOldBehaviour() {
        assertEquals(StaleLine.SKIP, MediaAccess.staleLine(MediaAccessLevel.FULL, 0))
        assertEquals(StaleLine.PENDING, MediaAccess.staleLine(MediaAccessLevel.FULL, 3))
    }

    // ---- Löschlogik: Status unverändert ohne Zugriff ----------------------------------------------------------

    @Test fun emptyAnswerWithoutAccessIsUnknownNotGone() {
        // Heute (vor SYNC-20261120-497) lieferte das «Gone» und setzte den Löschstatus auf DONE
        assertEquals(PhoneNow.Unknown, MediaAccess.phoneNowOf(fullAccess = false, queried = true, row = null))
    }

    @Test fun emptyAnswerWithFullAccessIsGone() {
        assertEquals(PhoneNow.Gone, MediaAccess.phoneNowOf(fullAccess = true, queried = true, row = null))
    }

    @Test fun existingRowIsPresentAndNoCursorIsUnknown() {
        assertEquals(PhoneNow.Present(100, 1000), MediaAccess.phoneNowOf(fullAccess = true, queried = true, row = 100L to 1000L))
        assertEquals(PhoneNow.Unknown, MediaAccess.phoneNowOf(fullAccess = true, queried = false, row = null))
    }

    // ---- SYNC-20261125-572: überholte Laufmeldung ----------------------------------------------------------------

    @Test fun staleRunMessageHiddenOnceAccessIsFull() {
        assertTrue(MediaAccess.runMessageObsolete(setOf(MediaAccess.KEY_PARTIAL), MediaAccessLevel.FULL))
        assertTrue(MediaAccess.runMessageObsolete(setOf(MediaAccess.KEY_NONE), MediaAccessLevel.FULL))
    }

    @Test fun runMessageStaysWithoutFullAccessOrForOtherMessages() {
        assertFalse(MediaAccess.runMessageObsolete(setOf(MediaAccess.KEY_PARTIAL), MediaAccessLevel.PARTIAL))
        assertFalse(MediaAccess.runMessageObsolete(setOf(MediaAccess.KEY_PARTIAL), MediaAccessLevel.NONE))
        assertFalse(MediaAccess.runMessageObsolete(setOf("err_friendly_unreachable"), MediaAccessLevel.FULL))
        assertFalse(MediaAccess.runMessageObsolete(null, MediaAccessLevel.FULL))
    }
}

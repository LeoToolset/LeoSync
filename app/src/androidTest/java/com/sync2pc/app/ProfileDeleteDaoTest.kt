package com.sync2pc.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.MirrorConflict
import com.sync2pc.app.data.SyncedFile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SYNC-20261120-501: `deleteProfileCompletely` und `resetSyncState` gegen eine In-Memory-Room-Datenbank (Vorbild ConflictDaoTest).
 * Nur Profil 1 wird berührt, Profil 2 bleibt unverändert. Läuft auf Gerät/Emulator (`connectedDebugAndroidTest`).
 */
@RunWith(AndroidJUnit4::class)
class ProfileDeleteDaoTest {
    private lateinit var db: AppDatabase

    @Before fun open() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun close() { db.close() }

    private fun synced(profile: Long, key: String = "DCIM/a.jpg") =
        SyncedFile(profile, key, "content://x/1", 123, 456, "abc", "Fotos\\a.jpg", 789, true)

    private fun conflict(profile: Long) = MirrorConflict(profile, "a.txt", 1, 2, 3, 4, 5, null)

    @Test fun resetSyncStateClearsOnlyThatProfilesState() = runBlocking {
        val dao = db.dao()
        dao.upsertSyncedAll(listOf(synced(1), synced(2)))
        dao.upsertConflict(conflict(1)); dao.upsertConflict(conflict(2))
        dao.resetSyncState(1)
        assertTrue(dao.allSynced().none { it.profileId == 1L })
        assertEquals(1, dao.allSynced().count { it.profileId == 2L })
        assertTrue(dao.conflicts(1).isEmpty())
        assertEquals(1, dao.conflicts(2).size)
    }

    @Test fun deleteProfileCompletelyRemovesAllRowsOfThatProfile() = runBlocking {
        val dao = db.dao()
        dao.upsertSyncedAll(listOf(synced(1), synced(2)))
        dao.upsertConflict(conflict(1)); dao.upsertConflict(conflict(2))
        dao.deleteProfileCompletely(1)
        assertTrue(dao.allSynced().none { it.profileId == 1L })
        assertTrue(dao.conflicts(1).isEmpty())
        assertEquals(1, dao.allSynced().count { it.profileId == 2L })
        assertEquals(1, dao.conflicts(2).size)
    }
}

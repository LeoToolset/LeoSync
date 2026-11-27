package com.sync2pc.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.Profile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * [com.sync2pc.app.data.SyncDao.moveHost] («PC neu suchen», SYNC-20261125-580/-587) gegen eine echte In-Memory-Room-Datenbank:
 * alle passenden Profile wechseln gemeinsam oder keines (eine Transaktion). Läuft auf Gerät/Emulator (`gradlew connectedDebugAndroidTest`).
 */
@RunWith(AndroidJUnit4::class)
class MoveHostDaoTest {
    private lateinit var db: AppDatabase
    private val guid = "11111111-2222-3333-4444-555555555555"

    @Before fun open() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun close() { db.close() }

    private fun insert(name: String, path: String, gHost: String = "10.0.0.5"): Long = runBlocking {
        db.dao().insertProfile(Profile(name = name, smbPath = path, pcGuid = guid, pcGuidHost = gHost))
    }

    private fun get(id: Long): Profile = runBlocking { db.dao().profile(id)!! }

    @Test fun movesAllProfilesOfThePcAndNoOther() = runBlocking {
        val a = insert("a", "\\\\10.0.0.5\\Fotos"); val b = insert("b", "\\\\10.0.0.5\\Dok")
        val other = insert("c", "\\\\10.0.0.6\\Fotos", "10.0.0.6")
        assertEquals(2, db.dao().moveHost("10.0.0.5", guid, "10.0.0.9").size)
        assertEquals("\\\\10.0.0.9\\Fotos" to "10.0.0.9", get(a).let { it.smbPath to it.pcGuidHost })
        assertEquals("\\\\10.0.0.9\\Dok" to "10.0.0.9", get(b).let { it.smbPath to it.pcGuidHost })
        assertEquals("\\\\10.0.0.6\\Fotos" to "10.0.0.6", get(other).let { it.smbPath to it.pcGuidHost })
    }

    /** SYNC-20261126-627: die Rechnernamen wandern unverändert mit */
    @Test fun keepsPcNames() = runBlocking {
        val id = db.dao().insertProfile(
            Profile(name = "n", smbPath = "\\\\10.0.0.5\\Fotos", pcGuid = guid, pcGuidHost = "10.0.0.5", pcName = "PC-LEO", pcDnsName = "pc-leo.local")
        )
        assertEquals(1, db.dao().moveHost("10.0.0.5", guid, "10.0.0.9").size)
        assertEquals("PC-LEO" to "pc-leo.local", get(id).let { it.pcName to it.pcDnsName })
    }

    /** Scheitert das Schreiben beim zweiten Profil, bleibt auch das erste unverändert */
    @Test fun failureRollsBackAllProfiles() = runBlocking {
        val a = insert("a", "\\\\10.0.0.5\\Fotos"); val b = insert("b", "\\\\10.0.0.5\\Dok")
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER block_second BEFORE UPDATE ON profiles WHEN OLD.id = $b BEGIN SELECT RAISE(ABORT, 'blocked'); END"
        )
        assertTrue(runCatching { db.dao().moveHost("10.0.0.5", guid, "10.0.0.9") }.isFailure)
        assertEquals("\\\\10.0.0.5\\Fotos" to "10.0.0.5", get(a).let { it.smbPath to it.pcGuidHost })
        assertEquals("\\\\10.0.0.5\\Dok" to "10.0.0.5", get(b).let { it.smbPath to it.pcGuidHost })
    }
}

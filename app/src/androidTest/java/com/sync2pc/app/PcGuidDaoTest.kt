package com.sync2pc.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.Profile
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * SQL der PC-Kennung gegen eine echte In-Memory-Room-Datenbank (SYNC-20261109-055 T2): Lernen nur bei leerer Kennung bzw. anderem
 * Host (nie still überschreiben), Neuvertrauen nur für denselben Host mit der alten Kennung, Löschen betrifft nur das Profil.
 * Läuft auf Gerät/Emulator (`gradlew connectedDebugAndroidTest`).
 */
@RunWith(AndroidJUnit4::class)
class PcGuidDaoTest {
    private lateinit var db: AppDatabase
    private val a = "11111111-2222-3333-4444-555555555555"
    private val b = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"
    private val host = "192.168.1.20"

    @Before fun open() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun close() { db.close() }

    private fun insert(guid: String = "", guidHost: String = "", mode: String = "GUID", name: String = "", dns: String = ""): Long = runBlocking {
        db.dao().insertProfile(Profile(name = "p", pcCheck = mode, pcGuid = guid, pcGuidHost = guidHost, pcName = name, pcDnsName = dns))
    }

    private fun names(id: Long): Pair<String, String> = get(id).let { it.pcName to it.pcDnsName }

    private fun get(id: Long): Profile = runBlocking { db.dao().profile(id)!! }

    @Test fun learnFillsEmptyIdOnce_neverOverwritesSameHost() = runBlocking {
        val id = insert()
        assertEquals(1, db.dao().learnPcGuid(id, host, a, "GUID", "PC-A", "pc-a.local"))
        assertEquals(a to host, get(id).let { it.pcGuid to it.pcGuidHost })
        assertEquals("PC-A" to "pc-a.local", names(id))
        // andere Kennung für denselben Host: nie still überschreiben
        assertEquals(0, db.dao().learnPcGuid(id, host, b, "GUID", "PC-B", "pc-b.local"))
        assertEquals(a, get(id).pcGuid)
        assertEquals("PC-A" to "pc-a.local", names(id))
    }

    @Test fun learnIfEmptySetsNamesAndNeverOverwrites() = runBlocking {
        val id = insert()
        assertEquals(1, db.dao().learnPcGuidIfEmpty(id, host, a, "PC-A", ""))
        assertEquals(0, db.dao().learnPcGuidIfEmpty(id, host, b, "PC-B", "pc-b.local"))
        assertEquals(a, get(id).pcGuid)
        assertEquals("PC-A" to "", names(id))
    }

    /** SYNC-20261126-627: nur gleicher Host und gleiche Kennung; unveränderte Namen zählen nicht */
    @Test fun updatePcNamesOnlyForSameHostAndId() = runBlocking {
        val same = insert(a, host); val otherId = insert(b, host); val otherHost = insert(a, "192.168.1.99")
        val upper = insert(a.uppercase(), host); val empty = insert()
        assertEquals(2, db.dao().updatePcNames(host, a, "PC-A", "pc-a.local"))
        assertEquals("PC-A" to "pc-a.local", names(same))
        assertEquals("PC-A" to "pc-a.local", names(upper))
        for (id in listOf(otherId, otherHost, empty)) assertEquals("" to "", names(id))
        assertEquals(a to host, get(same).let { it.pcGuid to it.pcGuidHost })
        assertEquals(0, db.dao().updatePcNames(host, a, "PC-A", "pc-a.local"))
        assertEquals("nur der DNS-Name weicht ab", 2, db.dao().updatePcNames(host, a, "PC-A", ""))
    }

    /** SYNC-20261126-627: stille Erneuerung nur bei passenden gespeicherten Namen (ohne Gross-/Kleinschreibung) */
    @Test fun renewByNameOnlyForMatchingNamesOfTheSameHost() = runBlocking {
        val match = insert(a, host, name = "PC-A", dns = "pc-a.local")
        val otherCase = insert(a, host.uppercase(), name = "pc-a", dns = "PC-A.LOCAL")
        val otherName = insert(a, host, name = "PC-B", dns = "pc-a.local")
        val otherDns = insert(a, host, name = "PC-A", dns = "pc-a.example")
        val noName = insert(a, host)
        val otherHost = insert(a, "192.168.1.99", name = "PC-A", dns = "pc-a.local")
        val empty = insert(guidHost = host, name = "PC-A", dns = "pc-a.local")
        val current = insert(b, host, name = "PC-A", dns = "pc-a.local")
        assertEquals(2, db.dao().renewPcGuidByName(host, b, "PC-A", "pc-a.local"))
        for (id in listOf(match, otherCase)) {
            assertEquals(b, get(id).pcGuid)
            assertEquals("PC-A" to "pc-a.local", names(id))
        }
        for (id in listOf(otherName, otherDns, noName, otherHost)) assertEquals(a, get(id).pcGuid)
        assertEquals("PC-B" to "pc-a.local", names(otherName))
        assertEquals("leer bleibt leer", "", get(empty).pcGuid)
        assertEquals(b, get(current).pcGuid)
        assertEquals("zweiter Aufruf ändert nichts", 0, db.dao().renewPcGuidByName(host, b, "PC-A", "pc-a.local"))
    }

    @Test fun learnReplacesIdOfAnotherHostOnly() = runBlocking {
        val id = insert(a, "192.168.1.99")
        assertEquals(1, db.dao().learnPcGuid(id, host, b, "GUID", "PC-B", ""))
        assertEquals(b to host, get(id).let { it.pcGuid to it.pcGuidHost })
        assertEquals("PC-B" to "", names(id))
    }

    /** L1: Modus in der Datenbank hat inzwischen gewechselt: nicht still lernen */
    @Test fun learnRequiresUnchangedMode() = runBlocking {
        val id = insert(mode = "GUID")
        assertEquals(0, db.dao().learnPcGuid(id, host, a, "WIFI", "PC-A", ""))
        assertEquals("", get(id).pcGuid)
    }

    @Test fun learnTouchesOnlyTheGivenProfile() = runBlocking {
        val id1 = insert(); val id2 = insert()
        db.dao().learnPcGuid(id1, host, a, "GUID", "PC-A", "")
        assertEquals("", get(id2).pcGuid)
    }

    /** SYNC-20261121-538: einmal bestätigen genügt je PC: alle Profile desselben Hosts mit gespeicherter, abweichender Kennung */
    @Test fun trustNewGuidForAllProfilesOfTheSameHostWithAStoredId() = runBlocking {
        val new = "cccccccc-dddd-eeee-ffff-000000000001"
        val same1 = insert(a, host); val same2 = insert(a, host)
        val otherId = insert(b, host)
        val upper = insert(a, host.uppercase())
        val otherHost = insert(a, "192.168.1.99")
        val empty = insert()
        val n = db.dao().trustNewPcGuid(host, new, "PC-N", "pc-n.local")
        assertEquals(4, n)
        assertEquals("PC-N" to "pc-n.local", names(same1))
        assertEquals("anderer Host behält seine Namen", "" to "", names(otherHost))
        assertEquals("" to "", names(empty))
        assertEquals(new, get(same1).pcGuid)
        assertEquals(new, get(same2).pcGuid)
        assertEquals("andere alte Kennung desselben Hosts wird mit übernommen", new, get(otherId).pcGuid)
        assertEquals("Schreibweise des Hosts egal", new, get(upper).pcGuid)
        assertEquals("anderer Host bleibt", a, get(otherHost).pcGuid)
        assertEquals("leer bleibt leer", "", get(empty).pcGuid)
        assertEquals("zweiter Aufruf ändert nichts", 0, db.dao().trustNewPcGuid(host, new, "PC-N", "pc-n.local"))
    }

    @Test fun clearOnlyAffectsTheGivenProfile() = runBlocking {
        val id1 = insert(a, host, name = "PC-A", dns = "pc-a.local"); val id2 = insert(a, host, name = "PC-A", dns = "pc-a.local")
        assertEquals(1, db.dao().clearPcGuid(id1))
        assertEquals("" to "", get(id1).let { it.pcGuid to it.pcGuidHost })
        assertEquals("" to "", names(id1))
        assertEquals("PC-A" to "pc-a.local", names(id2))
        assertEquals(a to host, get(id2).let { it.pcGuid to it.pcGuidHost })
    }
}

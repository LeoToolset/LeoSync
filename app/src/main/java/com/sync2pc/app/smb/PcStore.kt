package com.sync2pc.app.smb

import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.SyncDao
import kotlinx.coroutines.runBlocking

/**
 * Zugriff von [SmbSession] auf den aktuellen Stand der PC-Kennung in der Datenbank (SYNC-20261109-047).
 * Die Methoden blockieren und dürfen nur auf Hintergrund-Threads laufen (wie jeder SMB-Zugriff).
 */
interface PcStore {
    /** Aktuelles Profil per ID, null wenn nicht (mehr) gespeichert */
    fun profile(id: Long): Profile?

    /** Lernt die Kennung nur, wenn noch keine gespeichert ist und der Modus in der Datenbank noch [mode] ist; Rückgabe: geänderte Zeilen */
    fun learn(id: Long, host: String, guid: String, mode: String): Int

    /**
     * Neu vertrauen (nach ausdrücklicher Bestätigung) für alle Profile desselben Hosts mit gespeicherter, abweichender Kennung
     * (SYNC-20261121-538: einmal je PC); [oldGuid] ist die Kennung des geprüften Profils (Protokoll/Tests). Rückgabe: geänderte Zeilen
     */
    fun trust(host: String, oldGuid: String, newGuid: String): Int
}

/** Room-Umsetzung; wird in [com.sync2pc.app.App] gesetzt */
class RoomPcStore(private val dao: SyncDao) : PcStore {
    override fun profile(id: Long): Profile? = runBlocking { dao.profile(id) }
    /**
     * Lernt die Kennung für das Profil und, einmal je PC (SYNC-20261120-515), für alle anderen Profile mit demselben Host und
     * leerer Kennung ([PcLearnPeers.ids]). Nur nach erfolgreichem Lernen des Profils selbst (ausdrückliches Lernen im Profil-Editor,
     * [PcLogin.commit] nur mit gesetztem Lernauftrag, den USER und AUTO nie erhalten); nie überschreiben, nie ein anderer Host.
     */
    override fun learn(id: Long, host: String, guid: String, mode: String): Int = runBlocking {
        val n = dao.learnPcGuid(id, host, guid, mode)
        if (n > 0) for (peer in PcLearnPeers.ids(dao.profiles(), id, host)) dao.learnPcGuidIfEmpty(peer, host, guid)
        n
    }
    override fun trust(host: String, oldGuid: String, newGuid: String): Int =
        runBlocking { dao.trustNewPcGuid(host.trim().lowercase(), newGuid) }
}

/** Reine Regel zu «Bestätigung einmal je PC»: welche anderen Profile erhalten die gerade gelernte Kennung mit? */
object PcLearnPeers {
    /** Profile ausser [sourceId], deren Host im Pfad [host] entspricht (normalisiert) und deren Kennung noch leer ist */
    fun ids(profiles: List<Profile>, sourceId: Long, host: String): List<Long> {
        val h = com.sync2pc.app.sync.PcIdentity.normalizeHost(host)
        if (h.isEmpty()) return emptyList()
        return profiles.filter { p ->
            p.id != sourceId && p.pcGuid.isBlank() &&
                SmbTarget.hostOf(p.smbPath)?.let { com.sync2pc.app.sync.PcIdentity.normalizeHost(it) } == h
        }.map { it.id }
    }
}
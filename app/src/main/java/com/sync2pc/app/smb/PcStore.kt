package com.sync2pc.app.smb

import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.SyncDao
import com.sync2pc.app.sync.PcNames
import kotlinx.coroutines.runBlocking

/**
 * Zugriff von [SmbSession] auf den aktuellen Stand der PC-Kennung in der Datenbank (SYNC-20261109-047).
 * Die Methoden blockieren und dürfen nur auf Hintergrund-Threads laufen (wie jeder SMB-Zugriff).
 */
interface PcStore {
    /** Aktuelles Profil per ID, null wenn nicht (mehr) gespeichert */
    fun profile(id: Long): Profile?

    /** Lernt Kennung und Namen nur, wenn noch keine Kennung gespeichert ist und der Modus in der Datenbank noch [mode] ist; Rückgabe: geänderte Zeilen */
    fun learn(id: Long, host: String, guid: String, mode: String, names: PcNames?): Int

    /**
     * Neu vertrauen (nach ausdrücklicher Bestätigung) für alle Profile desselben Hosts mit gespeicherter, abweichender Kennung
     * (SYNC-20261121-538: einmal je PC); [oldGuid] ist die Kennung des geprüften Profils (Protokoll/Tests). Rückgabe: geänderte Zeilen
     */
    fun trust(host: String, oldGuid: String, newGuid: String, names: PcNames?): Int

    /**
     * Stille Erneuerung (SYNC-20261126-627), nur nach Anmeldung mit passendem Rechnernamen: neue Kennung für die Profile desselben
     * Hosts mit demselben gespeicherten Namen. Rückgabe: geänderte Zeilen
     */
    fun renew(host: String, newGuid: String, names: PcNames): Int

    /** Namen nachlernen bzw. aktualisieren für die Profile dieses Hosts mit genau dieser Kennung; Rückgabe: geänderte Zeilen */
    fun updateNames(host: String, guid: String, names: PcNames): Int
}

/** Room-Umsetzung; wird in [com.sync2pc.app.App] gesetzt */
class RoomPcStore(private val dao: SyncDao, private val renewLog: (profiles: Int) -> Unit = {}) : PcStore {
    override fun profile(id: Long): Profile? = runBlocking { dao.profile(id) }
    /**
     * Lernt die Kennung für das Profil und, einmal je PC (SYNC-20261120-515), für alle anderen Profile mit demselben Host und
     * leerer Kennung ([PcLearnPeers.ids]). Nur nach erfolgreichem Lernen des Profils selbst (ausdrückliches Lernen im Profil-Editor,
     * [PcLogin.commit] nur mit gesetztem Lernauftrag, den USER und AUTO nie erhalten); nie überschreiben, nie ein anderer Host.
     */
    override fun learn(id: Long, host: String, guid: String, mode: String, names: PcNames?): Int = runBlocking {
        val name = names?.netBios.orEmpty()
        val dns = names?.dns.orEmpty()
        val n = dao.learnPcGuid(id, host, guid, mode, name, dns)
        if (n > 0) for (peer in PcLearnPeers.ids(dao.profiles(), id, host)) dao.learnPcGuidIfEmpty(peer, host, guid, name, dns)
        n
    }
    override fun trust(host: String, oldGuid: String, newGuid: String, names: PcNames?): Int =
        runBlocking { dao.trustNewPcGuid(host.trim().lowercase(), newGuid, names?.netBios.orEmpty(), names?.dns.orEmpty()) }

    override fun renew(host: String, newGuid: String, names: PcNames): Int = runBlocking {
        val n = dao.renewPcGuidByName(host.trim().lowercase(), newGuid, names.netBios, names.dns)
        if (n > 0) onRenewed(n)
        n
    }

    override fun updateNames(host: String, guid: String, names: PcNames): Int =
        runBlocking { dao.updatePcNames(host.trim().lowercase(), guid, names.netBios, names.dns) }

    /** Einzige Spur der stillen Erneuerung: nur Diagnose, ohne Host, Kennung und Namen (DEC-203) */
    private fun onRenewed(count: Int) {
        try {
            android.util.Log.i("PcLogin", "pc id renewed by computer name, profiles=$count")
            renewLog(count)
        } catch (ignored: Throwable) { /* die Diagnose beendet nie eine Sitzung */ }
    }
}

/** Merker für den Diagnose-Export (SYNC-20261126-627): wie oft und wann zuletzt eine PC-Kennung still erneuert wurde */
object PcRenewNote {
    private const val PREFS = "pc_renew"
    private fun prefs(ctx: android.content.Context) = ctx.applicationContext.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)

    fun record(ctx: android.content.Context, profiles: Int) {
        val p = prefs(ctx)
        p.edit().putInt("count", p.getInt("count", 0) + 1).putLong("time", System.currentTimeMillis()).putInt("profiles", profiles).apply()
    }

    /** Text für die Diagnose (ohne personenbezogene Angaben), «-» ohne Erneuerung */
    fun describe(ctx: android.content.Context): String {
        val p = prefs(ctx)
        val count = p.getInt("count", 0)
        if (count == 0) return "-"
        val time = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.ROOT).format(java.util.Date(p.getLong("time", 0L)))
        return "${count}x, zuletzt $time (${p.getInt("profiles", 0)} Profile)"
    }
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
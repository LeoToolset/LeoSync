package com.sync2pc.app.sync

import android.content.Context
import com.sync2pc.app.data.RunStatus
import com.sync2pc.app.data.SyncRun
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * «Letzte Synchronisierung» mit Umfang und «Zuletzt gesichert» je Profil (SYNC-20261126-618, Design 615). Der Stand liegt bewusst
 * ausserhalb der Datenbank: er überdauert «Verlauf leeren» und die Bereinigung der Läufe nach 90 Tagen. Er gehört zu diesem Gerät
 * (nicht in Export oder App-Sicherung). Es zählen nur Läufe des [SyncWorker].
 */
object LastSyncRules {
    /** Ein Profil, das beim Lauf aktiv, vollständig eingerichtet und nicht zur Löschung vorgemerkt war; [awaiting] = noch nie von Hand gestartet */
    data class Candidate(val id: Long, val name: String, val awaiting: Boolean = false)

    /** Gesichert: OK ohne Fehler, ohne nachfolgende oder wartende Dateien, kein Vorschau-Lauf; «nichts zu tun» zählt */
    fun secured(r: SyncRun, blocked: Boolean): Boolean =
        !blocked && !r.dryRun && r.status == RunStatus.OK && r.failed == 0 && r.deferred == 0 && r.waiting == 0 && r.finishedAt != null

    /**
     * Stand eines Laufs nach den bisher gesicherten Profilen [securedIds]; null = noch keines (Zeit und Umfang bleiben unverändert).
     * [time] = Ende des letzten gesicherten Profils. Noch nie von Hand gestartete Profile zählen nur, wenn sie gesichert wurden.
     */
    fun summary(candidates: List<Candidate>, securedIds: Set<Long>, time: Long): LastSync? {
        val counted = candidates.filter { !it.awaiting || it.id in securedIds }
        val (done, missing) = counted.partition { it.id in securedIds }
        if (done.isEmpty()) return null
        return LastSync(time, done.size, counted.size, if (done.size == 1) done[0].name.trim() else "", missing.map { it.name.trim() })
    }
}

/** Anzeige des Umfangs */
sealed class SyncScope {
    /** Aus alten Läufen übernommen: Umfang nicht bekannt, Zeile ohne Klammer */
    object Unknown : SyncScope()
    object All : SyncScope()
    data class One(val name: String) : SyncScope()
    data class Part(val done: Int, val total: Int) : SyncScope()
}

/** Stand des letzten Laufs mit mindestens einem gesicherten Profil; [total] = 0: Umfang unbekannt */
data class LastSync(val time: Long, val done: Int = 0, val total: Int = 0, val singleName: String = "", val missing: List<String> = emptyList()) {
    val scope: SyncScope get() = when {
        total <= 0 || done <= 0 -> SyncScope.Unknown
        done == 1 -> SyncScope.One(singleName)
        done >= total -> SyncScope.All
        else -> SyncScope.Part(done, total)
    }

    fun encode(): String = (listOf(time.toString(), done.toString(), total.toString(), singleName) + missing)
        .joinToString(SEP) { it.replace(SEP, " ") }

    companion object {
        private const val SEP = "\u001F"

        fun decode(s: String): LastSync? {
            val f = s.split(SEP)
            if (f.size < 4) return null
            return LastSync(f[0].toLongOrNull() ?: return null, f[1].toIntOrNull() ?: 0, f[2].toIntOrNull() ?: 0, f[3], f.drop(4))
        }
    }
}

/** Hinweis «Dabei nicht gesichert»: bis zwei Namen alle, ab drei die ersten zwei und die Zahl der weiteren */
fun missingNames(missing: List<String>): Pair<String, Int> =
    if (missing.size <= 2) missing.joinToString(", ") to 0 else missing.take(2).joinToString(", ") to missing.size - 2

/** So viele Zeichen eines gekürzten Namens bleiben mindestens stehen (erkennbarer Anfang) */
private const val MIN_NAME_CHARS = 3

/** Kürzt auf höchstens [max] Zeichen plus Auslassung (nie mitten in einem Ersatzzeichenpaar); kürzere Namen bleiben unverändert */
fun shortenName(name: String, max: Int): String =
    if (name.codePointCount(0, name.length) <= max) name
    else name.substring(0, name.offsetByCodePoints(0, max)).trimEnd() + "…"

/**
 * Namen im Hinweis einzeln kürzen (SYNC-20261126-630), damit Zusatz und «N weitere» immer sichtbar bleiben: unverändert, wenn
 * [fits]; sonst mit der grössten gemeinsamen Höchstlänge, die passt (lange Namen zuerst, kurze bleiben ganz). Passt selbst die
 * kleinste nicht, gilt die kleinste.
 */
fun fitMissingNames(names: List<String>, fits: (List<String>) -> Boolean): List<String> {
    if (fits(names)) return names
    var best = names.map { shortenName(it, MIN_NAME_CHARS) }
    var low = MIN_NAME_CHARS + 1
    var high = (names.maxOfOrNull { it.codePointCount(0, it.length) } ?: 0) - 1
    while (low <= high) {
        val mid = (low + high) / 2
        val candidate = names.map { shortenName(it, mid) }
        if (fits(candidate)) { best = candidate; low = mid + 1 } else high = mid - 1
    }
    return best
}

/** Speicher (SharedPreferences «last_sync», in Tests eine Map über [ProblemKv]); jedes Schreiben sofort (Prozessende mitten im Lauf) */
class LastSyncStore(private val kv: ProblemKv) {
    constructor(context: Context) : this(PrefsLastSyncKv(context))

    fun last(): LastSync? = kv.all()[KEY_LAST]?.let { LastSync.decode(it) }

    fun profileTime(profileId: Long): Long? = kv.all()[PROFILE + profileId]?.toLongOrNull()

    /** Ein Profil wurde gesichert: seine Zeit und der Stand des Laufs bis hierher */
    fun record(profileId: Long, time: Long, run: LastSync?) {
        synchronized(LOCK) {
            kv.put(PROFILE + profileId, time.toString())
            if (run != null) kv.put(KEY_LAST, run.encode())
        }
        changed()
    }

    fun forget(profileId: Long) {
        synchronized(LOCK) { kv.remove(PROFILE + profileId) }
        changed()
    }

    val isSeeded: Boolean get() = kv.all()[KEY_SEEDED] != null

    /**
     * Einmalige Übernahme nach dem Update aus vorhandenen Läufen: [perProfile] = Ende des letzten gesicherten Laufs je Profil,
     * [lastTime] = spätestes davon überhaupt. Der Umfang bleibt unbekannt; neuere Werte werden nie überschrieben.
     */
    fun seed(perProfile: Map<Long, Long>, lastTime: Long?) {
        synchronized(LOCK) {
            if (isSeeded) return
            for ((id, t) in perProfile) if ((profileTime(id) ?: 0) < t) kv.put(PROFILE + id, t.toString())
            if (lastTime != null && (last()?.time ?: 0) < lastTime) kv.put(KEY_LAST, LastSync(lastTime).encode())
            kv.put(KEY_SEEDED, "1")
        }
        changed()
    }

    companion object {
        private const val KEY_LAST = "last"
        private const val KEY_SEEDED = "seeded"
        private const val PROFILE = "p"
        private val LOCK = Any()
        private val version = MutableStateFlow(0)

        /** Zählt bei jeder Änderung hoch (Startseite liest dann neu) */
        val changes: StateFlow<Int> get() = version

        private fun changed() { version.value = version.value + 1 }

        /** Vor dem ersten Lauf (Bereinigung alter Läufe) und beim App-Start aufrufen; wirkt nur einmal */
        suspend fun seedFromRuns(context: Context, dao: com.sync2pc.app.data.SyncDao) {
            val store = LastSyncStore(context)
            if (store.isSeeded) return
            val all = dao.securedRunTimes()
            val existing = dao.profiles().map { it.id }.toSet()
            store.seed(all.filter { it.profileId in existing }.associate { it.profileId to it.time }, all.maxOfOrNull { it.time })
        }
    }
}

private class PrefsLastSyncKv(context: Context) : ProblemKv {
    private val prefs = context.applicationContext.getSharedPreferences("last_sync", Context.MODE_PRIVATE)
    override fun all(): Map<String, String> = prefs.all.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    override fun put(key: String, value: String) { prefs.edit().putString(key, value).commit() }
    override fun remove(key: String) { prefs.edit().remove(key).commit() }
}

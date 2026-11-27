package com.sync2pc.app.mirror

import android.content.Context
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.MirrorState
import com.sync2pc.app.sync.SyncScheduler
import kotlinx.coroutines.flow.update
import kotlin.random.Random

/**
 * Schutzbremse des Ordner-Syncs (0.4.1): Ein Lauf hält an und wartet auf den Benutzer, wenn
 *  - der Basisordner auf dem PC oder dem Handy fehlt bzw. leer ist, obwohl schon synchronisiert wurde,
 *  - mehr als 20 % der synchronisierten Dateien in den Papierkorb kämen,
 *  - nach einem Ordnerwechsel die Stichprobe nicht passt ("Ist das wirklich der richtige Ordner?"),
 *  - hinter der Freigabe ein anderes Laufwerk liegt (Erstellungszeit des Freigabe-Stamms weicht ab, B12),
 *  - ungewöhnlich viele bereits synchronisierte Dateien durch geänderte Versionen ersetzt würden (MASS_CHANGE, SYNC-20261120-505).
 */
enum class GuardKind { REMOTE_MISSING, LOCAL_MISSING, MASS_DELETE, CHECK_FOLDER, VOLUME_CHANGED, MASS_CHANGE }

/** Seite, auf der die ersetzenden (geänderten) Dateien liegen: PHONE = Handy-Dateien ersetzen PC-Dateien (Upload), PC = Download */
enum class ChangeSide { PHONE, PC, BOTH }

/**
 * Offene Entscheidung eines Profils. [count]/[total] nur bei MASS_DELETE und MASS_CHANGE; [folder] = ganzer Unterordner,
 * der verschwinden würde (0.4.2), leer = viele Löschungen insgesamt. Bei MASS_CHANGE trägt [folder] stattdessen
 * "<ChangeSide>,<1|0>" (Seite der Änderungen, 1 = die ersetzten Versionen kommen in den Papierkorb); so bleibt das
 * gespeicherte Format unverändert (kein neues Feld, [GuardStore.get] bleibt kompatibel).
 */
data class Guard(val profileId: Long, val kind: GuardKind, val count: Int = 0, val total: Int = 0, val folder: String = "") {
    /** Nur MASS_CHANGE: Seite der geänderten Dateien (ohne gültige Angabe BOTH) */
    val changeSide: ChangeSide
        get() = try { ChangeSide.valueOf(folder.substringBefore(',')) } catch (e: Exception) { ChangeSide.BOTH }

    /** Nur MASS_CHANGE: kommen die ersetzten Versionen in den Papierkorb? (ohne gültige Angabe false = vorsichtige Richtung) */
    val changeTrashed: Boolean get() = folder.substringAfter(',', "0") == "1"

    companion object {
        fun massChange(profileId: Long, count: Int, total: Int, side: ChangeSide, trashed: Boolean) =
            Guard(profileId, GuardKind.MASS_CHANGE, count, total, "${side.name},${if (trashed) 1 else 0}")
    }
}

/** Seite eines Ordner-Profils */
enum class Side { LOCAL, REMOTE }

/** Reine Regeln (ohne Android, getestet in MirrorGuardTest) */
object GuardPolicy {
    /** Ab diesem Anteil (in Prozent) gelöschter Dateien hält der Lauf an */
    const val MASS_DELETE_PERCENT = 20
    /** Anzahl Dateien der Stichprobe */
    const val SAMPLE_FILES = 20
    /** Höchstens so viele Ordner der obersten Ebene prüfen */
    const val SAMPLE_DIRS = 20
    /** So viele Dateien der Stichprobe müssen gleich gross sein (der Rest darf inzwischen geändert sein) */
    const val SAMPLE_SIZE_PERCENT = 80

    /** Kleine Ordner (höchstens so viele synchronisierte Dateien): nur fragen, wenn alles gelöscht würde (0.4.2) */
    const val SMALL_FOLDER_FILES = 5
    /** Ab so vielen Löschungen auf einmal immer nachfragen, egal wie gross das Profil ist (0.4.2) */
    const val MAX_DELETE_FILES = 100

    /**
     * Anhalten wegen vieler Löschungen? Mehr als [percent] % (Standard 20, pro Profil einstellbar) der bisher
     * synchronisierten Dateien kämen in den Papierkorb. Kleine Ordner (≤ 5 Dateien): nur, wenn alle Dateien
     * gelöscht würden – sonst fragte schon jede einzelne Löschung.
     */
    fun massDelete(toTrash: Int, synced: Int, percent: Int = MASS_DELETE_PERCENT): Boolean {
        if (synced <= 0 || toTrash <= 0) return false
        if (toTrash >= MAX_DELETE_FILES) return true
        if (synced <= SMALL_FOLDER_FILES) return toTrash >= synced
        return toTrash * 100 > synced * percent.coerceIn(1, 100)
    }

    /**
     * Ist diese Aktion eine «Ersetzung» für die Massenänderung (SYNC-20261120-505)? Nur eine Übertragung (UPLOAD/DOWNLOAD), die nicht
     * aus einer vom Benutzer entschiedenen Konfliktzeile stammt ([decided]), für deren Pfad ein Sync-Stand besteht ([hasState]) und
     * deren Zieldatei beim Einlesen vorhanden war ([targetExists]). Neue Dateien, RECORD/DROP, Löschungen und KEEP_BOTH zählen nie.
     */
    fun isReplacement(transfer: Boolean, decided: Boolean, hasState: Boolean, targetExists: Boolean): Boolean =
        transfer && !decided && hasState && targetExists

    /**
     * Anhalten wegen vieler ersetzter Dateien? Gleiche Schwellen wie [massDelete]: ab 100 Ersetzungen immer; bei höchstens 5
     * synchronisierten Dateien nur, wenn alle ersetzt würden; sonst mehr als [percent] % der synchronisierten Dateien.
     * Unabhängig vom Versionsschutz (der Papierkorb verfällt nach der Papierkorb-Frist).
     */
    fun massChange(replaced: Int, synced: Int, percent: Int = MASS_DELETE_PERCENT): Boolean = massDelete(replaced, synced, percent)

    /** Seite der Änderungen: [uploads] = Handy-Dateien ersetzen PC-Dateien, [downloads] = umgekehrt */
    fun changeSide(uploads: Int, downloads: Int): ChangeSide = when {
        downloads == 0 -> ChangeSide.PHONE
        uploads == 0 -> ChangeSide.PC
        else -> ChangeSide.BOTH
    }

    /**
     * Würde ein ganzer Unterordner mit mehr als 5 Dateien verschwinden (alle seine synchronisierten Dateien kämen in
     * den Papierkorb)? Liefert den obersten solchen Ordner in Originalschreibweise, sonst null.
     * [trashed] = relative Pfade der Löschungen (Originalschreibweise), [synced] = Schlüssel aus mirror_state.
     */
    fun vanishedFolder(trashed: Collection<String>, synced: Collection<String>): String? {
        if (trashed.isEmpty()) return null
        fun dirsOf(path: String): List<String> {
            val parts = path.split('/').dropLast(1)
            return parts.indices.map { i -> parts.subList(0, i + 1).joinToString("/") }
        }
        val syncedCount = HashMap<String, Int>()
        for (k in synced) for (d in dirsOf(k.lowercase())) syncedCount[d] = (syncedCount[d] ?: 0) + 1
        val trashCount = HashMap<String, Int>()
        val original = HashMap<String, String>()
        for (t in trashed) for (d in dirsOf(t)) {
            val key = d.lowercase()
            trashCount[key] = (trashCount[key] ?: 0) + 1
            original.putIfAbsent(key, d)
        }
        return trashCount.entries
            .filter { (d, n) -> n > SMALL_FOLDER_FILES && n >= (syncedCount[d] ?: Int.MAX_VALUE) }
            .minWithOrNull(compareBy<Map.Entry<String, Int>>({ it.key.count { c -> c == '/' } }, { it.key }))
            ?.let { original[it.key] }
    }

    /** Zufällige Stichprobe der bisher synchronisierten Dateien */
    fun sample(states: List<MirrorState>, n: Int = SAMPLE_FILES, random: Random = Random.Default): List<MirrorState> =
        if (states.size <= n) states else states.shuffled(random).take(n)

    /** Ordner der obersten Ebene (Kleinbuchstaben), die laut Sync-Status existieren müssten */
    fun topDirs(keys: Collection<String>, max: Int = SAMPLE_DIRS): List<String> =
        keys.filter { '/' in it }.map { it.substringBefore('/').lowercase() }.distinct().sorted().take(max)

    /**
     * Passt der Ordner zum Sync-Status? Alle Dateien der Stichprobe und alle Ordner müssen vorhanden sein,
     * mindestens 80 % der Dateien gleich gross. [size] liefert die Grösse einer Datei (null = fehlt),
     * [dirExists] prüft einen Ordner. Pfade sind die Schlüssel aus mirror_state (Kleinbuchstaben).
     */
    fun matches(
        sample: List<MirrorState>, dirs: List<String>, side: Side,
        size: (String) -> Long?, dirExists: (String) -> Boolean,
    ): Boolean {
        if (dirs.any { !dirExists(it) }) return false
        var sameSize = 0
        for (st in sample) {
            val s = size(st.relPath) ?: return false
            if (s == (if (side == Side.LOCAL) st.localSize else st.remoteSize)) sameSize++
        }
        return sample.isEmpty() || sameSize * 100 >= sample.size * SAMPLE_SIZE_PERCENT
    }
}

/**
 * Kennzeichen des Laufwerks (B12, SYNC-20261114-341): Erstellungszeit des Freigabe-Stamms. Reine Regeln ohne Android/SMB
 * (getestet in VolumeCheckTest). Ohne Aussage wird nie blockiert und nichts gemerkt (kein Fehlalarm).
 */
object VolumeStamp {
    /** Millisekunden -> Sekunden; null bei fehlend, 0 oder vor 1980 (Null-Zeit der Windows-Epoche 1601 bzw. unbrauchbar) */
    fun fromMillis(ms: Long?): Long? {
        if (ms == null) return null
        val s = ms / 1000
        return if (s < 315_532_800L) null else s // 1980-01-01
    }

    /**
     * Zweites Kennzeichen (SYNC-20261120-522): "Seriennummer(hex)/Erstellungszeit(Sekunden)" des Datenträgers. Null bei Seriennummer 0
     * oder unbrauchbarer Zeit (fehlend, vor 1980) = keine Aussage.
     */
    fun volumeId(serial: Int, createdMillis: Long?): String? {
        val sec = fromMillis(createdMillis) ?: return null
        if (serial == 0) return null
        return "%08x/%d".format(serial, sec)
    }

    /** Ebene der Abfrage voranstellen (SYNC-20261120-531): "b:" = Basisordner, "r:" = Freigabe-Stamm */
    fun withLevel(id: String, fromBase: Boolean): String = (if (fromBase) "b:" else "r:") + id

    /** Seriennummer (hex) einer Kennung "[b:|r:]Seriennummer/Zeit"; null bei unlesbarer Form */
    fun serialOf(id: String): String? {
        val body = if (id.length > 2 && id[1] == ':') id.substring(2) else id
        return body.substringBefore('/', "").takeIf { it.isNotEmpty() && body.contains('/') }
    }

    /** Nur Kennungen derselben Ebene sind vergleichbar; alte Kennungen ohne Ebene (0.24.8) nie (werden still neu gemerkt) */
    fun sameLevel(a: String, b: String): Boolean = a.length > 2 && b.length > 2 && a[1] == ':' && b[1] == ':' && a[0] == b[0]

    /** Kennung am Zielordner («b:») bzw. am Freigabe-Stamm («r:») */
    fun isBase(id: String): Boolean = id.startsWith("b:")
    fun isRoot(id: String): Boolean = id.startsWith("r:")

    /** Fingerabdruck Pfad|Freigabe|Unterordner: ein Wechsel setzt den gemerkten Wert zurueck (still neu merken) */
    fun fingerprint(smbPath: String, remoteSubfolder: String): String =
        smbPath.trim().lowercase() + "|" + remoteSubfolder.trim('\\', '/').lowercase()
}

/**
 * Welche Datenträger-Kennungen werden verglichen (SYNC-20261126-644, Vorgabe Architecture)? Rein, getestet in VolumeGateTest.
 * [stored]/[now] = vergleichbares Paar derselben Ebene für [VolumeCheck.decide] (null = nichts Vergleichbares);
 * [otherSerial] = die Seriennummern über die Ebenen sind verschieden (anhalten); [keepStored] = die gemerkte Kennung des
 * Zielordners bleibt; [rememberNew] = bei Gleichheit die neue Kennung des Zielordners merken.
 */
data class VolumeLevels(
    val stored: String?, val now: String?,
    val otherSerial: Boolean = false, val keepStored: Boolean = false, val rememberNew: Boolean = false,
) {
    companion object {
        fun of(stored: String?, now: String?, rootNow: String?, rootRead: Boolean): VolumeLevels = when {
            stored == null || now == null -> VolumeLevels(null, now)
            VolumeStamp.sameLevel(stored, now) -> VolumeLevels(stored, now)
            // Gemerkt «b:», der Zielordner fehlt: nur die Seriennummer vergleichen, nie die Zeit
            VolumeStamp.isBase(stored) && VolumeStamp.isRoot(now) -> {
                val a = VolumeStamp.serialOf(stored)
                val b = VolumeStamp.serialOf(now)
                when {
                    a == null || b == null -> VolumeLevels(null, null, keepStored = true)
                    a != b -> VolumeLevels(null, null, otherSerial = true, keepStored = true)
                    else -> VolumeLevels(stored, stored, keepStored = true)
                }
            }
            // Gemerkt «r:», der Zielordner existiert jetzt: zuerst Stamm mit Stamm, erst bei Gleichheit die b-Kennung merken.
            // Ohne gelesene Stamm-Kennung nie blockieren, aber die gemerkte Kennung behalten: der nächste Zugriff vergleicht
            VolumeStamp.isRoot(stored) && VolumeStamp.isBase(now) ->
                if (rootRead && rootNow != null) VolumeLevels(stored, rootNow, rememberNew = true)
                else VolumeLevels(null, null, keepStored = true)
            // Alte Kennung ohne Ebene (0.24.8): nie vergleichbar, still neu merken
            else -> VolumeLevels(null, now)
        }
    }
}

object VolumeCheck {
    enum class Action { PROCEED, REMEMBER, HALT }

    /**
     * [storedFingerprint]/[storedStamp]: gemerkt (null = noch nichts); [fingerprint]/[stamp]: jetzt. Keine Aussage (stamp null) ->
     * weiter, nichts merken. Erstes Mal oder anderer Fingerabdruck (Pfad-/Freigabewechsel) -> still merken. Gleich -> weiter.
     * Abweichend -> anhalten.
     */
    fun decide(storedFingerprint: String?, storedStamp: Long?, fingerprint: String, stamp: Long?): Action = when {
        stamp == null -> Action.PROCEED
        storedFingerprint == null || storedStamp == null || storedFingerprint != fingerprint -> Action.REMEMBER
        storedStamp == stamp -> Action.PROCEED
        else -> Action.HALT
    }

    /**
     * Regel mit zwei Kennzeichen (SYNC-20261120-522): Stamm-Erstellungszeit ([stamp]) und Datenträger-Kennung ([id]). [storedFingerprint]
     * gilt für beide gemerkten Werte; ein anderer Fingerabdruck macht sie unvergleichbar. Ein Kennzeichen ist nur vergleichbar, wenn es
     * gemerkt UND jetzt lesbar ist. Mindestens eines vergleichbar und abweichend -> HALT. Sonst REMEMBER, wenn etwas neu zu merken ist
     * (erstes Mal, anderer Fingerabdruck, oder ein jetzt lesbares Kennzeichen war noch nicht gemerkt, z. B. neu nach einem Update),
     * sonst PROCEED. Ohne lesbares Kennzeichen immer PROCEED.
     */
    fun decide(
        storedFingerprint: String?, storedStamp: Long?, storedId: String?, fingerprint: String, stamp: Long?, id: String?,
    ): Action {
        if (stamp == null && id == null) return Action.PROCEED
        val sameFp = storedFingerprint != null && storedFingerprint == fingerprint
        val cmpStamp = if (sameFp) storedStamp else null
        val cmpId = if (sameFp) storedId else null
        // SYNC-20261121-543 (Freigabe Inhaber): Viele Server (Samba/NAS ohne Erstellungszeit) liefern als Erstellungszeit die Zeit des
        // Verzeichnisses; sie ändert sich bei jedem Upload in den Stamm (Falschalarm nach jedem Upload). Ist die Seriennummer des
        // Datenträgers gemerkt UND jetzt lesbar, entscheidet allein sie (gleich = dasselbe Laufwerk, auch bei abweichender Zeit;
        // verschieden = anderes Laufwerk). Nur ohne lesbare Seriennummer gilt der Zeitvergleich wie bisher.
        val storedSerial = cmpId?.let { VolumeStamp.serialOf(it) }
        val nowSerial = id?.let { VolumeStamp.serialOf(it) }
        if (storedSerial != null && nowSerial != null) {
            if (storedSerial != nowSerial) return Action.HALT
        } else if ((cmpStamp != null && stamp != null && cmpStamp != stamp) || (cmpId != null && id != null && cmpId != id)) return Action.HALT
        val missing = !sameFp || (stamp != null && cmpStamp == null) || (id != null && cmpId == null)
        return if (missing) Action.REMEMBER else Action.PROCEED
    }
}

/** Offene Entscheidungen und einmalige Freigaben je Profil (SharedPreferences, keine DB-Migration nötig) */
/**
 * Zähler der gesetzten und aufgehobenen Schutzbremsen im Prozess (SYNC-20261127-651). Die Startseite liest die Sperren neu,
 * sobald er sich ändert: So erscheint die Karte auf jedem Weg, auch ohne Lauf (z. B. Prüfung vor der Löschbestätigung).
 */
object GuardChanges {
    private val _count = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val count: kotlinx.coroutines.flow.StateFlow<Long> = _count
    internal fun signal() { _count.update { it + 1 } }
}

class GuardStore(context: Context) : VolumeMemory, TargetMemory {
    private val prefs = context.applicationContext.getSharedPreferences("guard", Context.MODE_PRIVATE)

    override fun get(profileId: Long): Guard? {
        val v = prefs.getString("block_$profileId", null) ?: return null
        // Ordnername zuletzt: darf selbst ";" enthalten
        val parts = v.split(';', limit = 4)
        val kind = try { GuardKind.valueOf(parts[0]) } catch (e: Exception) { return null }
        return Guard(
            profileId, kind, parts.getOrNull(1)?.toIntOrNull() ?: 0, parts.getOrNull(2)?.toIntOrNull() ?: 0,
            parts.getOrNull(3) ?: "",
        )
    }

    fun all(): List<Guard> = prefs.all.keys.filter { it.startsWith("block_") }
        .mapNotNull { it.removePrefix("block_").toLongOrNull()?.let(::get) }

    fun blockedIds(): Set<Long> = all().map { it.profileId }.toSet()

    override fun set(g: Guard) {
        prefs.edit().putString("block_${g.profileId}", "${g.kind.name};${g.count};${g.total};${g.folder}").commit()
        GuardChanges.signal()
    }

    fun clear(profileId: Long) {
        prefs.edit().remove("block_$profileId").commit()
        GuardChanges.signal()
    }

    /** Gemerktes Laufwerkskennzeichen (B12): Fingerabdruck und Zeit; null = noch nichts. Nicht in der Sicherung (ein neues Geraet lernt neu). */
    override fun volume(profileId: Long): Pair<String, Long>? {
        val v = prefs.getString("volume_$profileId", null) ?: return null
        val i = v.lastIndexOf(';')
        if (i <= 0) return null
        return v.substring(0, i) to (v.substring(i + 1).toLongOrNull() ?: return null)
    }

    /** Gemerkte Datenträger-Kennung (SYNC-20261120-522): Fingerabdruck und Kennung; null = noch nichts. Nicht in der Sicherung. */
    override fun volumeId(profileId: Long): Pair<String, String>? {
        val v = prefs.getString("volumeId_$profileId", null) ?: return null
        val i = v.lastIndexOf(';')
        if (i <= 0 || i == v.length - 1) return null
        return v.substring(0, i) to v.substring(i + 1)
    }

    /**
     * Beide Kennzeichen merken (mit commit). Nicht lesbare ([stamp]/[id] null) werden nicht überschrieben, ausser bei [replace]
     * (Antwort «übernehmen»): dann werden sie entfernt, damit kein veralteter Wert des alten Laufwerks einen Fehlalarm auslöst.
     */
    override fun rememberVolume(profileId: Long, fingerprint: String, stamp: Long?, id: String?, replace: Boolean) {
        val e = prefs.edit()
        if (stamp != null) e.putString("volume_$profileId", "$fingerprint;$stamp") else if (replace) e.remove("volume_$profileId")
        if (id != null) e.putString("volumeId_$profileId", "$fingerprint;$id") else if (replace) e.remove("volumeId_$profileId")
        e.commit()
    }

    /**
     * Diagnose (SYNC-20261121-543): die letzten drei Laufwerks-Prüfungen je Profil, eine Zeile je Prüfung, neueste zuletzt:
     * "Zeit|Entscheidung|angenommen|Stamm gemerkt|Stamm jetzt|Kennung gemerkt|Kennung jetzt" (leere Felder = nicht lesbar/nichts gemerkt).
     * Nur Zahlen und Kennungen, keine Namen; die Diagnose-Ausgabe maskiert sie. Nicht in der Sicherung.
     */
    override fun noteVolumeCheck(profileId: Long, line: String) {
        val old = prefs.getString("volumeNote_$profileId", null)?.split('\n').orEmpty().filter { it.isNotBlank() }
        // -639: jetzt prüft jede Verbindung. Gleicher Befund wie zuletzt (ohne Zeit) ersetzt die letzte Zeile, sonst
        // verdrängten parallele Verbindungen die Vorgeschichte
        val kept = if (old.lastOrNull()?.substringAfter('|') == line.substringAfter('|')) old.dropLast(1) else old
        prefs.edit().putString("volumeNote_$profileId", (kept + line).takeLast(3).joinToString("\n")).commit()
    }

    /** Gesehenes Laufwerk zur offenen Frage: "Stamm;Kennung;Fingerabdruck" (Fingerabdruck zuletzt, er darf ";" enthalten) */
    override fun noteHaltedVolume(profileId: Long, seen: SeenVolume) {
        prefs.edit().putString("volumeSeen_$profileId", "${seen.stamp ?: ""};${seen.id.orEmpty()};${seen.fingerprint}").commit()
    }

    override fun haltedVolume(profileId: Long): SeenVolume? {
        val parts = prefs.getString("volumeSeen_$profileId", null)?.split(';', limit = 3) ?: return null
        if (parts.size != 3) return null
        val stamp = parts[0].toLongOrNull()
        val id = parts[1].ifEmpty { null }
        return if (stamp == null && id == null) null else SeenVolume(parts[2], stamp, id)
    }

    override fun clearHaltedVolume(profileId: Long) { prefs.edit().remove("volumeSeen_$profileId").commit() }

    /** «Ordner ist richtig, weiter» (Fotoprofile, -644): gilt für dieses Ziel, bis der Ordner wieder Inhalt hat */
    override fun emptyTargetAccepted(profileId: Long): String? = prefs.getString("emptyOk_$profileId", null)
    override fun acceptEmptyTarget(profileId: Long, fingerprint: String) { prefs.edit().putString("emptyOk_$profileId", fingerprint).commit() }
    override fun clearEmptyTarget(profileId: Long) { prefs.edit().remove("emptyOk_$profileId").commit() }

    /** Fotoprofil nach «Erneut prüfen» (-644): Der nächste Lauf verbindet auch ohne neue Dateien, damit wirklich geprüft wird */
    fun requestTargetRecheck(profileId: Long) { prefs.edit().putBoolean("recheck_$profileId", true).commit() }
    fun targetRecheckPending(profileId: Long): Boolean = prefs.getBoolean("recheck_$profileId", false)
    fun clearTargetRecheck(profileId: Long) { prefs.edit().remove("recheck_$profileId").commit() }

    fun volumeNotes(profileId: Long): List<String> =
        prefs.getString("volumeNote_$profileId", null)?.split('\n').orEmpty().filter { it.isNotBlank() }

    /** «Ist das richtige Laufwerk – weiter»: der naechste Lauf uebernimmt das neue Kennzeichen (einmal) */
    override fun acceptVolumeOnce(profileId: Long) { prefs.edit().putBoolean("volumeAccept_$profileId", true).commit() }
    override fun takeVolumeAccept(profileId: Long): Boolean = takeFlag("volumeAccept_$profileId")

    /** Alles zu einem Profil vergessen (Profil gelöscht, Sync-Status zurückgesetzt) */
    fun forget(profileId: Long) {
        prefs.edit().remove("block_$profileId").remove("check_$profileId")
            .remove("allowDelete_$profileId").remove("allowChange_$profileId").remove("keepFiles_$profileId").remove("volume_$profileId").remove("volumeId_$profileId").remove("volumeAccept_$profileId").remove("volumeNote_$profileId").remove("volumeSeen_$profileId").remove("emptyOk_$profileId").remove("recheck_$profileId").apply()
        GuardChanges.signal()
    }

    /** Nach einem Ordnerwechsel: Seiten, deren Stichprobe beim nächsten Lauf noch aussteht */
    fun pendingCheck(profileId: Long): Set<Side> =
        (prefs.getString("check_$profileId", "") ?: "").split(',').mapNotNull {
            try { Side.valueOf(it) } catch (e: Exception) { null }
        }.toSet()

    fun setPendingCheck(profileId: Long, sides: Set<Side>) {
        if (sides.isEmpty()) prefs.edit().remove("check_$profileId").commit()
        else prefs.edit().putString("check_$profileId", sides.joinToString(",") { it.name }).commit()
    }

    /** "Trotzdem löschen": Die Schutzbremse für viele Löschungen greift beim nächsten Lauf einmal nicht */
    fun allowDeleteOnce(profileId: Long) { prefs.edit().putBoolean("allowDelete_$profileId", true).apply() }
    fun takeAllowDelete(profileId: Long): Boolean = takeFlag("allowDelete_$profileId")

    /**
     * "Trotzdem übertragen" (MASS_CHANGE, SYNC-20261120-505): Die Schutzbremse für viele ersetzte Dateien greift beim nächsten Lauf
     * einmal nicht. Sofort dauerhaft (commit), nicht apply: Prozessende direkt nach der Antwort darf die Freigabe nicht verlieren,
     * und [takeAllowChange] verbraucht sie ebenfalls dauerhaft.
     */
    fun allowChangeOnce(profileId: Long) { prefs.edit().putBoolean("allowChange_$profileId", true).commit() }
    fun takeAllowChange(profileId: Long): Boolean = takeFlag("allowChange_$profileId")

    /** "Nicht löschen": Der nächste Lauf übernimmt keine Löschungen, sondern stellt wieder her bzw. behält */
    fun keepFilesOnce(profileId: Long) { prefs.edit().putBoolean("keepFiles_$profileId", true).apply() }
    fun takeKeepFiles(profileId: Long): Boolean = takeFlag("keepFiles_$profileId")

    private fun takeFlag(key: String): Boolean {
        val v = prefs.getBoolean(key, false)
        if (v) prefs.edit().remove(key).commit() // sofort dauerhaft: Prozessende nach dem Verbrauch darf die Freigabe nicht erneut gelten lassen (R-S1, -334)
        return v
    }
}

/**
 * Stichprobe direkt beim Speichern eines Profils mit gewechseltem Ordner (0.4.1): prüft etwa 20 Dateien und
 * die obersten Ordner aus dem Sync-Stand, ohne die ganzen Ordner einzulesen.
 */
object FolderCheck {
    enum class Result { OK, MISMATCH, UNAVAILABLE }

    suspend fun check(context: Context, profile: com.sync2pc.app.data.Profile, sides: Set<Side>): Result =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            // SYNC-20261127-678: ohne alte Einträge aus Systemordnern
            val states = AppDatabase.get(context).dao().mirrorStates(profile.id)
                .filter { !NasSystemDirs.inSystemDir(it.relPath) }
            if (states.isEmpty() || sides.isEmpty()) return@withContext Result.OK
            val sample = GuardPolicy.sample(states)
            val dirs = GuardPolicy.topDirs(states.map { it.relPath })
            try {
                if (Side.LOCAL in sides) {
                    val uri = android.net.Uri.parse(profile.localTreeUri)
                    if (!LocalTree.hasPermission(context, uri)) return@withContext Result.UNAVAILABLE
                    val tree = LocalTree(context, uri)
                    if (tree.stat(tree.rootDocId) == null) return@withContext Result.MISMATCH
                    val ok = GuardPolicy.matches(sample, dirs, Side.LOCAL, { tree.find(it)?.size }, { tree.findDir(it) != null })
                    if (!ok) return@withContext Result.MISMATCH
                }
                if (Side.REMOTE in sides) {
                    val host = com.sync2pc.app.smb.SmbTarget.parse(profile.smbPath)?.host
                        ?: return@withContext Result.UNAVAILABLE
                    if (!com.sync2pc.app.smb.SmbSession.isReachable(host)) return@withContext Result.UNAVAILABLE
                    val ok = com.sync2pc.app.smb.SmbSession.open(profile, com.sync2pc.app.sync.PcAccess.USER).use { s ->
                        val base = s.path()
                        s.dirExists(base) && GuardPolicy.matches(
                            sample, dirs, Side.REMOTE,
                            { s.stat(s.path(it.replace('/', '\\')))?.size },
                            { s.dirExists(s.path(it.replace('/', '\\'))) },
                        )
                    }
                    if (!ok) return@withContext Result.MISMATCH
                }
                Result.OK
            } catch (e: Exception) {
                // PC nicht erreichbar, Anmeldung fehlgeschlagen … -> der nächste Lauf prüft
                Result.UNAVAILABLE
            }
        }
}

/** Antworten des Benutzers auf eine offene Entscheidung */
object MirrorGuard {
    enum class Choice {
        /** Viele Löschungen: wie geplant ausführen */
        DELETE_ANYWAY,
        /** Viele Löschungen: nicht übernehmen, Dateien behalten bzw. wiederherstellen */
        KEEP_FILES,
        /** Ordner-Warnung: Ordner trotzdem übernehmen (Sync-Status bleibt) */
        ACCEPT_FOLDER,
        /** Als neuen Ordner behandeln bzw. neu anlegen: Sync-Status zurücksetzen, Erstabgleich ohne Löschen */
        RESET_AS_NEW,
        /** Anderes Laufwerk (B12): ist das richtige, weiter. Neues Kennzeichen uebernehmen, der naechste Lauf prueft den PC-Ordner gegen den Sync-Stand */
        ACCEPT_VOLUME,
        /** Viele ersetzte Dateien (MASS_CHANGE): einmal wie geplant übertragen */
        CHANGE_ANYWAY,
        /** Fotoprofil, PC-Ordner fehlt oder ist leer (-644): «Ordner ist richtig, weiter». Der Sync-Stand bleibt */
        FOLDER_IS_RIGHT,
    }

    suspend fun resolve(context: Context, profileId: Long, choice: Choice) {
        val store = GuardStore(context)
        when (choice) {
            Choice.DELETE_ANYWAY -> store.allowDeleteOnce(profileId)
            Choice.KEEP_FILES -> store.keepFilesOnce(profileId)
            Choice.CHANGE_ANYWAY -> store.allowChangeOnce(profileId)
            Choice.ACCEPT_FOLDER -> {
                store.setPendingCheck(profileId, emptySet())
                if (store.get(profileId)?.kind == GuardKind.REMOTE_MISSING) store.requestTargetRecheck(profileId)
            }
            Choice.FOLDER_IS_RIGHT -> AppDatabase.get(context).dao().profile(profileId)?.let {
                store.acceptEmptyTarget(profileId, VolumeStamp.fingerprint(it.smbPath, it.remoteSubfolder))
            }
            Choice.ACCEPT_VOLUME -> {
                VolumeGate.accept(store, profileId)
                store.setPendingCheck(profileId, setOf(Side.REMOTE))
            }
            Choice.RESET_AS_NEW -> {
                val dao = AppDatabase.get(context).dao()
                dao.clearMirrorState(profileId); dao.clearConflicts(profileId)
                store.setPendingCheck(profileId, emptySet())
            }
        }
        store.clear(profileId)
        SyncScheduler.enqueueManual(context)
    }

    /** Text der Warnung (Startseite und Benachrichtigung) */
    fun title(g: Guard): String = titleMsg(g).text()

    /** Wie [title], als Kennung für den Verlauf (0.12.0) */
    fun titleMsg(g: Guard): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(
        when (g.kind) {
            GuardKind.REMOTE_MISSING -> com.sync2pc.app.R.string.guard_title_remote
            GuardKind.LOCAL_MISSING -> com.sync2pc.app.R.string.guard_title_local
            GuardKind.MASS_DELETE -> com.sync2pc.app.R.string.guard_title_mass
            GuardKind.CHECK_FOLDER -> com.sync2pc.app.R.string.profile_folder_warning_title
            GuardKind.VOLUME_CHANGED -> com.sync2pc.app.R.string.guard_title_volume
            GuardKind.MASS_CHANGE -> com.sync2pc.app.R.string.guard_title_change
        }
    )

    /**
     * Speichern eines Profils mit gewechseltem Ordner abschliessen: [result] der Stichprobe bzw. die
     * Entscheidung des Benutzers. Eine offene Schutzbremse des Profils ist damit erledigt.
     */
    suspend fun afterFolderChange(context: Context, profileId: Long, sides: Set<Side>, resetState: Boolean, checked: Boolean) {
        val store = GuardStore(context)
        if (resetState) {
            val dao = AppDatabase.get(context).dao()
            dao.clearMirrorState(profileId); dao.clearConflicts(profileId)
        }
        // Nicht geprüft (PC nicht erreichbar) -> Stichprobe beim nächsten Lauf
        store.setPendingCheck(profileId, if (resetState || checked) emptySet() else sides)
        store.clear(profileId)
    }

    fun text(g: Guard, profileName: String): String = when (g.kind) {
        GuardKind.REMOTE_MISSING -> com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.guard_text_remote, profileName)
        GuardKind.LOCAL_MISSING -> com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.guard_text_local, profileName)
        GuardKind.MASS_DELETE -> if (g.folder.isNotEmpty())
            com.sync2pc.app.l10n.plural(com.sync2pc.app.R.plurals.guard_text_folder, g.count, profileName, g.folder, g.count)
        else com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.guard_text_mass, profileName, g.count, g.total)
        GuardKind.CHECK_FOLDER -> com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.guard_text_check, profileName)
        GuardKind.VOLUME_CHANGED -> com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.guard_text_volume, profileName)
        GuardKind.MASS_CHANGE -> com.sync2pc.app.l10n.str(
            com.sync2pc.app.R.string.guard_text_change, profileName, g.count, g.total, sideText(g.changeSide),
            com.sync2pc.app.l10n.str(
                if (g.changeTrashed) com.sync2pc.app.R.string.guard_versions_trash else com.sync2pc.app.R.string.guard_versions_gone))
    }

    /** Kurzer Text der Seite der Änderungen (Handy / PC / Handy und PC) */
    fun sideText(side: ChangeSide): String = sideMsg(side).text()

    /** Wie [sideText], als Kennung für Meldungen (Simulation) */
    fun sideMsg(side: ChangeSide): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(
        when (side) {
            ChangeSide.PHONE -> com.sync2pc.app.R.string.guard_side_phone
            ChangeSide.PC -> com.sync2pc.app.R.string.guard_side_pc
            ChangeSide.BOTH -> com.sync2pc.app.R.string.guard_side_both
        })
}

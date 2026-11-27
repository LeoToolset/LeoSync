package com.sync2pc.app.sync

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.sync2pc.app.R
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.DeleteMode
import com.sync2pc.app.data.DeleteState
import com.sync2pc.app.data.LogEntry
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.RunStatus
import com.sync2pc.app.data.SyncDao
import com.sync2pc.app.data.SyncRun
import com.sync2pc.app.data.SyncedFile
import com.sync2pc.app.l10n.Msg
import com.sync2pc.app.mirror.ShareHaltException
import com.sync2pc.app.mirror.VolumeGate
import com.sync2pc.app.smb.RemoteFiles
import com.sync2pc.app.smb.SmbSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Aktueller Stand einer Datei auf dem Handy (MediaStore) */
internal sealed class PhoneNow {
    data class Present(val size: Long, val modifiedSec: Long) : PhoneNow()
    /** Die Datei gibt es nicht mehr */
    object Gone : PhoneNow()
    /** Nicht feststellbar (Fehler): nie als Freigabe zu werten */
    object Unknown : PhoneNow()
}

/** Warum angehalten: Meldung [textId] mit dem Profilnamen */
data class HaltNote(@androidx.annotation.StringRes val textId: Int, val profileName: String)

/** Ergebnis der Prüfung der PC-Kopien einer Datei vor dem Löschen (SYNC-20261111-142, R-I1) */
internal sealed class CopyVerdict {
    /** Auf dem PC liegt für jedes nötige Profil eine Kopie mit gleicher Grösse und gleichem Teil-Hash */
    object Ok : CopyVerdict()
    /** Die Kopie fehlt oder weicht ab (nur für diese Profile eindeutig festgestellt) -> Original bleiben, erneut sichern */
    class Missing(val profileIds: List<Long>) : CopyVerdict()
    /** PC nicht erreichbar oder nicht prüfbar -> nichts löschen, vorgemerkt lassen */
    object Unreachable : CopyVerdict()
    /** Unter der Adresse antwortet ein anderer oder noch nicht erkannter PC (keine Anmeldung) -> nichts löschen */
    class Rejected(val message: String) : CopyVerdict()
    /**
     * Der Einstieg zur Freigabe hat angehalten (anderes Laufwerk SYNC-20261126-639, Zielordner fehlt -644) -> nichts löschen,
     * nichts zurücksetzen
     */
    class Halted(val halt: HaltNote) : CopyVerdict()
    /** Die Datei auf dem Handy ist nicht lesbar -> nichts löschen, nichts zurücksetzen */
    object PhoneUnreadable : CopyVerdict()
}

/**
 * Löschen/Papierkorb nach verifiziertem Upload.
 * Eine Datei wird erst freigegeben, wenn ALLE aktiven Profile, die ihren Ordner sichern,
 * sie verifiziert übertragen haben UND die Kopie auf dem PC zum Löschzeitpunkt noch vorhanden und gleich ist
 * (SYNC-20261111-142, R-I1: gleiche Grösse und gleicher Teil-Hash wie die aktuelle Handy-Datei, Prüfung über
 * [RemoteFinder] wie bei "Speicher freigeben"). Ist der PC nicht erreichbar, wird nichts gelöscht.
 * Android 10: direktes Löschen. Android 11+: Sammel-Bestätigung durch den Benutzer (Systemdialog).
 */
object DeletionManager {

    // Endungslisten: nur Rückfall, wenn die Medienadresse der Zeile keinen Typ verrät (SYNC-20261120-507)
    private val videoExt = setOf("mp4", "mov", "3gp", "3g2", "mkv", "webm", "avi", "m4v", "mts", "m2ts")
    private val imageExt = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng", "avif")

    /** Medientyp einer Datei, soweit sicher bekannt */
    internal enum class MediaKind { IMAGE, VIDEO, UNKNOWN }

    /**
     * Medientyp aus der gespeicherten Medienadresse ([SyncedFile.mediaUri]): SyncEngine schreibt die Adresse nach dem Typ, den
     * MediaScanner (MediaStore MEDIA_TYPE) verwendet hat, z. B. "content://media/external_primary/video/media/123" (Pfadteil
     * "video") bzw. ".../images/media/123". Leer, nicht auswertbar oder ein anderer Pfadteil ("files", importierte Zeilen) -> null.
     * Reine Textauswertung ohne Android.
     */
    internal fun kindFromMediaUri(mediaUri: String): MediaKind? {
        val s = mediaUri.trim().substringBefore('?').substringBefore('#')
        val prefix = "content://media/"
        if (!s.startsWith(prefix, ignoreCase = true)) return null
        // [Volumen, Typ, "media", ID]
        return when (s.substring(prefix.length).split('/').getOrNull(1)?.lowercase()) {
            "video" -> MediaKind.VIDEO
            "images" -> MediaKind.IMAGE
            else -> null
        }
    }

    /**
     * Medientyp für die Löschfreigabe: erst die Medienadresse, sonst die Endung (Rückfall). Eine unbekannte Endung bleibt
     * [MediaKind.UNKNOWN] und wird in [covers] vorsichtig behandelt (eher als sicherndes Profil werten = nicht freigeben).
     */
    internal fun mediaKind(sourceKey: String, mediaUri: String): MediaKind {
        kindFromMediaUri(mediaUri)?.let { return it }
        val ext = sourceKey.substringAfterLast('.', "").lowercase()
        return when (ext) {
            in videoExt -> MediaKind.VIDEO
            in imageExt -> MediaKind.IMAGE
            else -> MediaKind.UNKNOWN
        }
    }

    /** Medienadresse für den Typ: die erste Zeile (irgendeines Profils) mit auswertbarer Adresse, sonst [fallback] */
    internal fun typeUriOf(all: List<SyncedFile>, fallback: String): String =
        all.map { it.mediaUri }.firstOrNull { kindFromMediaUri(it) != null } ?: fallback

    /**
     * Würde das Profil [p] die Datei [sourceKey] sichern, so wie der Fotolauf es tut (SYNC-20261120-507)? Nur dann ist es ein
     * «sicherndes Profil», das vor der Freigabe des Originals die Datei verifiziert gesichert haben muss. Wie der Lauf:
     * Medientyp nach [mediaKind] (Typschalter des Profils), Ordner (mit/ohne Unterordner) und
     * [FileFilter] (Ein- und Ausschlussmuster auf RELATIVE_PATH + DISPLAY_NAME = [sourceKey]). Bei unbekanntem Typ gilt das Profil
     * als sichernd, sobald es Bilder oder Videos einschliesst (sichere Richtung: eher nicht freigeben).
     */
    internal fun covers(p: Profile, sourceKey: String, mediaUri: String): Boolean {
        when (mediaKind(sourceKey, mediaUri)) {
            MediaKind.VIDEO -> if (!p.includeVideos) return false
            MediaKind.IMAGE -> if (!p.includeImages) return false
            MediaKind.UNKNOWN -> if (!p.includeVideos && !p.includeImages) return false
        }
        if (!com.sync2pc.app.mirror.FileFilter(p.includePatterns, p.excludePatterns).accepts(sourceKey)) return false
        val rel = sourceKey.substringBeforeLast('/') + "/"
        return p.folders().any { f ->
            val norm = if (f.endsWith("/")) f else "$f/"
            // Ohne Beachtung der Gross-/Kleinschreibung wie die Ordnerabfrage des Scans (LIKE, SYNC-20261120-507 Review)
            if (p.includeSubfolders) rel.startsWith(norm, ignoreCase = true) else rel.equals(norm, ignoreCase = true)
        }
    }

    // ---- Reine Entscheidungslogik (ohne Android, in Tests geprüft) ---------------------------------

    /**
     * Profile, die die AKTUELLE Datei verifiziert gesichert haben: Eine Zeile zählt nur, wenn ihre Grösse und ihr
     * Änderungsdatum zur Datei auf dem Handy passen (R-I1: ein nach der Sicherung geändertes Foto ist nicht gesichert).
     */
    internal fun syncedBy(all: List<SyncedFile>, now: PhoneNow.Present): Set<Long> =
        all.filter { it.verified && SpaceFreer.rowMatches(it, now.size, now.modifiedSec) }.map { it.profileId }.toSet()

    /**
     * Prüft die PC-Kopien für die Zeilen [rows] (je gesicherndes Profil eine). [phoneHash] liefert den Teil-Hash der
     * aktuellen Handy-Datei (null = nicht lesbar), [remoteOf] die Verbindung zum PC des Profils (wirft bei Fehlern).
     * Sicherer Ausfall: Nur eine eindeutige Antwort "fehlt/weicht ab" ergibt [CopyVerdict.Missing]; jede Unsicherheit
     * (Netz, Zugriff, Erkennung des PCs) bedeutet "nichts löschen" ohne die Zeilen zurückzusetzen.
     */
    internal fun verifyCopies(
        rows: List<SyncedFile>,
        phoneHash: () -> String?,
        remoteOf: (Long) -> RemoteFiles,
    ): CopyVerdict {
        if (rows.isEmpty()) return CopyVerdict.Unreachable // nichts prüfbar -> nie löschen
        val hash = phoneHash() ?: return CopyVerdict.PhoneUnreadable
        val missing = ArrayList<Long>()
        for (row in rows) {
            try {
                val remote = remoteOf(row.profileId)
                if (!RemoteFinder(remote).existsAtPath(row.remotePath, row.size) { hash }) missing += row.profileId
            } catch (e: CancellationException) {
                throw e
            } catch (e: ShareHaltException) {
                // Auch wenn für eine frühere Zeile «fehlt» feststand: nichts zurücksetzen (-639)
                return CopyVerdict.Halted(HaltNote(e.textId, e.profileName))
            } catch (e: PcIdentityException) {
                return CopyVerdict.Rejected(e.message)
            } catch (e: Exception) {
                return CopyVerdict.Unreachable
            }
        }
        return if (missing.isEmpty()) CopyVerdict.Ok else CopyVerdict.Missing(missing)
    }

    // ---- Android: Zustand der Datei und Verbindungen -------------------------------------------------

    /** Aktuelle Grösse und Änderungsdatum (Sekunden) der Datei; [PhoneNow.Unknown] bei Fehlern */
    private fun phoneNow(context: Context, mediaUri: String): PhoneNow = try {
        var queried = false
        val row = context.contentResolver.query(
            Uri.parse(mediaUri), arrayOf(MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_MODIFIED), null, null, null
        )?.use { c ->
            queried = true
            if (c.moveToFirst()) c.getLong(0) to c.getLong(1) else null
        }
        // SYNC-20261120-497: ohne vollen Medienzugriff ist eine leere Antwort kein «Datei weg» (Zugriff nach dem Start entzogen)
        MediaAccess.phoneNowOf(row != null || MediaAccess.isFull(context), queried, row)
    } catch (e: Exception) { PhoneNow.Unknown }

    /** Verbindungen zu den PCs der Profile, je Profil höchstens einmal geöffnet; ein Fehler gilt für den ganzen Lauf */
    private class PcSessions(
        private val context: Context, private val profiles: Map<Long, Profile>, private val access: PcAccess,
    ) : AutoCloseable {
        private val open = HashMap<Long, SmbSession>()
        private val failed = HashMap<Long, Exception>()

        fun remoteOf(profileId: Long): RemoteFiles {
            failed[profileId]?.let { throw it }
            open[profileId]?.let { s -> if (s.isAlive()) return s else { try { s.close() } catch (ignored: Exception) {}; open.remove(profileId) } }
            val profile = profiles[profileId] ?: throw IllegalStateException("Profil $profileId fehlt")
            return try {
                VolumeGate.openChecked(context, profile, access).also { open[profileId] = it }
            } catch (e: Exception) {
                failed[profileId] = e
                throw e
            }
        }

        override fun close() { for (s in open.values) try { s.close() } catch (ignored: Exception) {} }
    }

    /** Sammelt die Ergebnisse der PC-Prüfung eines Durchlaufs */
    private class Tally {
        var unreachable = false
        var rejected: String? = null
        /** Ein Profil, dessen Zugang angehalten hat */
        var halted: HaltNote? = null
        var reset = 0
    }

    // ---- Android 10: direkt löschen; Android 11+: für den Systemdialog vormerken ------------------------

    /** Prüft Dateien mit Status WANTED. Liefert Anzahl neu zur Bestätigung freigegebener Dateien. */
    suspend fun sweep(context: Context, access: PcAccess = PcAccess.AUTO, log: suspend (Msg) -> Unit): Int {
        // SYNC-20261120-497: ohne vollen Medienzugriff (keiner oder nur ausgewählte Fotos) nichts tun und keinen Löschstatus ändern:
        // der MediaStore zeigt dann vorhandene Dateien nicht, sie sähen wie «gelöscht» aus (Status DONE)
        if (!MediaAccess.isFull(context)) return 0
        val dao = AppDatabase.get(context).dao()
        // Nur Bildordner-Profile sichern über den MediaStore (Ordner-Profile löschen nie nach dem Sync)
        val profiles = dao.profiles().filter { it.enabled && it.type() == com.sync2pc.app.data.ProfileType.PHOTOS }
        val wanted = dao.byDeleteState(DeleteState.WANTED).groupBy { it.sourceKey }
        var queued = 0
        val tally = Tally()
        PcSessions(context, profiles.associateBy { it.id }, access).use { pc ->
            for ((key, rows) in wanted) {
                val row = rows.first()
                // Aktueller Stand der Datei: nicht feststellbar -> nicht anfassen; weg -> nichts zu löschen
                val now = when (val n = phoneNow(context, row.mediaUri)) {
                    is PhoneNow.Present -> n
                    PhoneNow.Gone -> { dao.setDeleteStateForKey(key, DeleteState.DONE); continue }
                    PhoneNow.Unknown -> continue
                }
                val all = dao.syncedAllProfiles(key)
                val syncedBy = syncedBy(all, now)
                val typeUri = typeUriOf(all, row.mediaUri)
                val covering = profiles.filter { covers(it, key, typeUri) }
                if (!covering.all { it.id in syncedBy }) continue
                // Papierkorb gewinnt, wenn irgendein Profil nur Papierkorb wünscht
                val modes = covering.map { it.delete() }.filter { it != DeleteMode.KEEP }
                if (modes.isEmpty()) continue
                val trash = modes.contains(DeleteMode.TRASH)
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                    // Android 10: direkt löschen (Legacy-Storage), aber erst nach der Prüfung der PC-Kopien
                    val coveringIds = covering.map { it.id }.toSet()
                    val toCheck = all.filter { it.profileId in coveringIds && it.profileId in syncedBy }
                    val phone = Uri.parse(row.mediaUri)
                    val verdict = verifyCopies(toCheck, { SpaceFreer.localHash(context, phone, now.size) }) { pc.remoteOf(it) }
                    if (!applyVerdict(dao, key, verdict, tally, log)) continue
                    try {
                        context.contentResolver.delete(phone, null, null)
                        dao.setDeleteStateForKey(key, DeleteState.DONE)
                        log(Msg.of(R.string.delete_log_done, key))
                    } catch (e: Exception) {
                        log(Msg.of(R.string.delete_log_failed, key, e.message ?: ""))
                    }
                } else {
                    dao.setDeleteStateForKey(key, if (trash) DeleteState.QUEUED_TRASH else DeleteState.QUEUED_DELETE)
                    queued++
                }
            }
        }
        summarize(tally, log)
        return queued
    }

    /**
     * Wertet das Ergebnis der PC-Prüfung aus. true = Original darf gelöscht werden. Sonst bleibt es auf dem Handy:
     * bei [CopyVerdict.Missing] werden die betroffenen Zeilen entfernt (die Datei gilt beim nächsten Lauf wieder als
     * neu und wird erneut gesichert) und der Löschstatus zurückgesetzt, mit Eintrag im Verlauf.
     */
    private suspend fun applyVerdict(
        dao: SyncDao, key: String, verdict: CopyVerdict, tally: Tally, log: suspend (Msg) -> Unit,
    ): Boolean {
        when (verdict) {
            CopyVerdict.Ok -> return true
            is CopyVerdict.Missing -> {
                for (id in verdict.profileIds) dao.deleteSynced(id, key)
                dao.setDeleteStateForKey(key, DeleteState.NONE)
                tally.reset++
                log(Msg.of(R.string.delete_log_pc_missing, key))
            }
            CopyVerdict.Unreachable -> tally.unreachable = true
            is CopyVerdict.Rejected -> tally.rejected = verdict.message
            is CopyVerdict.Halted -> tally.halted = verdict.halt
            CopyVerdict.PhoneUnreadable -> log(Msg.of(R.string.delete_log_phone_unreadable, key))
        }
        return false
    }

    /** Eine Zeile je Durchlauf, wenn der PC nicht erreichbar oder nicht erkannt war */
    private suspend fun summarize(tally: Tally, log: suspend (Msg) -> Unit) {
        if (tally.unreachable) log(Msg.of(R.string.delete_pc_unreachable))
        tally.rejected?.let { log(Msg.of(R.string.delete_pc_rejected, it)) }
        tally.halted?.let { log(Msg.of(it.textId, it.profileName)) }
    }

    /**
     * Ergebnis von [buildRequests]: [batches] für den Systemdialog; [unreachable]/[rejectedMessage] = die PC-Prüfung
     * war für mindestens eine Datei nicht möglich (diese bleibt vorgemerkt, nichts gelöscht); [reset] = Dateien, deren
     * PC-Kopie fehlte oder abwich (bleiben auf dem Handy, werden erneut gesichert).
     */
    data class Outcome(
        val batches: List<Batch>,
        val unreachable: Boolean = false,
        val rejectedMessage: String? = null,
        val reset: Int = 0,
        /** Ein Profil, dessen Zugang angehalten hat, sonst null */
        val halted: HaltNote? = null,
    )

    data class Batch(val trash: Boolean, val keys: List<String>, val intent: PendingIntent)

    /**
     * Android 11+: Erzeugt Systemdialog-Anfragen (max. 500 Dateien je Anfrage). Vor dem Dialog wird jede Datei
     * geprüft (R-I1, SYNC-20261111-142): Handy-Datei seit der Sicherung unverändert, PC-Kopie vorhanden und gleich.
     * Netzwerkzugriffe: nur aufrufen aus einem Hintergrund-Thread (MainActivity: Dispatchers.IO).
     */
    suspend fun buildRequests(context: Context): Outcome = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext Outcome(emptyList())
        // SYNC-20261120-497: ohne vollen Medienzugriff nichts tun, vorgemerkte Löschungen und ihr Status bleiben unverändert
        if (!MediaAccess.isFull(context)) return@withContext Outcome(emptyList())
        val dao = AppDatabase.get(context).dao()
        val profiles = dao.profiles().filter { it.enabled && it.type() == com.sync2pc.app.data.ProfileType.PHOTOS }
        val rows = dao.queuedDeletes().distinctBy { it.sourceKey }
        val valid = ArrayList<SyncedFile>()
        val tally = Tally()
        val history = HistoryNotes(dao, profiles.associateBy { it.id })
        PcSessions(context, profiles.associateBy { it.id }, PcAccess.USER).use { pc ->
            for (r in rows) {
                val key = r.sourceKey
                val now = when (val n = phoneNow(context, r.mediaUri)) {
                    is PhoneNow.Present -> n
                    PhoneNow.Gone -> { dao.setDeleteStateForKey(key, DeleteState.DONE); continue }
                    PhoneNow.Unknown -> continue // nicht feststellbar: vorgemerkt lassen, nichts löschen
                }
                val all = dao.syncedAllProfiles(key)
                val syncedBy = syncedBy(all, now)
                val typeUri = typeUriOf(all, r.mediaUri)
                val covering = profiles.filter { covers(it, key, typeUri) }
                // Seit der Sicherung geändert oder nicht mehr von allen sichernden Profilen gesichert -> nicht löschen
                if (covering.isEmpty() || !covering.all { it.id in syncedBy }) {
                    dao.setDeleteStateForKey(key, DeleteState.DONE); continue
                }
                val coveringIds = covering.map { it.id }.toSet()
                val toCheck = all.filter { it.profileId in coveringIds && it.profileId in syncedBy }
                val phone = Uri.parse(r.mediaUri)
                val verdict = verifyCopies(toCheck, { SpaceFreer.localHash(context, phone, now.size) }) { pc.remoteOf(it) }
                val ok = applyVerdict(dao, key, verdict, tally) { history.note(r.profileId, it) }
                if (ok) valid += r
            }
        }
        history.finish(tally)
        val result = ArrayList<Batch>()
        for ((trash, list) in valid.groupBy { it.deleteState == DeleteState.QUEUED_TRASH }) {
            for (chunk in list.chunked(500)) {
                val uris = chunk.map { Uri.parse(it.mediaUri) }
                val pi = if (trash) MediaStore.createTrashRequest(context.contentResolver, uris, true)
                else MediaStore.createDeleteRequest(context.contentResolver, uris)
                result += Batch(trash, chunk.map { it.sourceKey }, pi)
            }
        }
        Outcome(result, tally.unreachable, tally.rejected, tally.reset, tally.halted)
    }

    /**
     * Verlaufseintrag für die Prüfung ausserhalb eines Sync-Laufs (Systemdialog-Weg): Ein Lauf "manuell" mit den Zeilen
     * zu zurückgesetzten Dateien und zur Meldung "PC nicht erreichbar". Wird nur angelegt, wenn es etwas zu melden gibt.
     */
    private class HistoryNotes(private val dao: SyncDao, private val profiles: Map<Long, Profile>) {
        private val lines = ArrayList<Pair<String, Msg>>()
        private var firstProfile: Long? = null

        fun note(profileId: Long, msg: Msg) {
            if (firstProfile == null) firstProfile = profileId
            lines += "W" to msg
        }

        suspend fun finish(tally: Tally) {
            if (tally.unreachable) lines += "W" to Msg.of(R.string.delete_pc_unreachable)
            tally.rejected?.let { lines += "W" to Msg.of(R.string.delete_pc_rejected, it) }
            tally.halted?.let { lines += "W" to Msg.of(it.textId, it.profileName) }
            if (lines.isEmpty()) return
            val pid = firstProfile ?: profiles.keys.firstOrNull() ?: 0L
            val trigger = Msg.of(R.string.trigger_manual)
            val summary = lines.first().second
            val now = System.currentTimeMillis()
            val runId = dao.insertRun(
                SyncRun(
                    profileId = pid, profileName = profiles[pid]?.name ?: "", trigger = trigger.text(),
                    triggerCode = trigger.toCode(), dryRun = false, startedAt = now, finishedAt = now,
                    status = RunStatus.PARTIAL, message = summary.text(), messageCode = summary.toCode(),
                )
            )
            for ((level, m) in lines) {
                dao.insertLog(LogEntry(runId = runId, time = now, level = level, message = m.text(), code = m.toCode()))
            }
        }
    }

    suspend fun markDone(context: Context, keys: List<String>) {
        val dao = AppDatabase.get(context).dao()
        for (k in keys) dao.setDeleteStateForKey(k, DeleteState.DONE)
    }
}

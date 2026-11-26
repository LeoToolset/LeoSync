package com.sync2pc.app.mirror

import com.sync2pc.app.data.ProfileKeys
import com.sync2pc.app.data.RunStatus
import com.sync2pc.app.smb.SmbSession
import kotlinx.coroutines.CancellationException

/**
 * Reine Entscheidung, ob eine verwaiste Teildatei ("<name>.leotmp", früher ".s2ptmp") gelöscht werden darf (SYNC-20261120-475), nach dem Muster
 * von [OldFileRecovery]; ohne Android (getestet in TempCleanupTest). Grundsatz: **eine fortsetzbare Teildatei darf nie gelöscht
 * werden.** Gelöscht wird nur, wenn ALLE Bedingungen gelten:
 *  1. Name endet (ohne Gross-/Kleinschreibung) auf [SmbSession.TEMP_SUFFIX] oder die alte Endung [SmbSession.LEGACY_TEMP_SUFFIX];
 *  2. nicht in einem Papierkorb ([MirrorEngine.isInTrash]);
 *  3. die Zieldatei (Basisname ohne Suffix) ist in diesem Lauf nicht als Übertragung in die betroffene Richtung geplant bzw.
 *     reserviert (sonst setzt der Lauf sie evtl. gerade fort);
 *  4. die Änderungszeit ist bekannt (> 0), nicht in der Zukunft und älter als [MIN_AGE_MS];
 *  5. der Lauf ist echt (kein dryRun) und endete mit OK oder PARTIAL (nicht INTERRUPTED/CANCELLED/FAILED).
 * Das Suffix vergibt nur LeoSync; Teildateien zählen weder zur Schutzbremse noch als Löschung im Sinne von «Löschungen übernehmen».
 */
object TempCleanup {
    /** Mindestalter einer Teildatei (7 Tage): länger liegt keine Fortsetzung mehr an */
    const val MIN_AGE_MS = 7L * 24 * 3_600_000

    /** Ab so vielen Löschungen je Seite genügt eine Sammelzeile im Verlauf */
    const val SUMMARY_FROM = 6

    /** Teildatei, neue oder alte Endung (SYNC-20261122-559): beide werden aufgeräumt, nur die neue je fortgesetzt */
    fun isTempName(name: String): Boolean = HelperFiles.isTemp(name)

    /** Vergleichsform eines Pfads: Trenner "/", Kleinbuchstaben (Handy- und PC-Pfade, Fotoprofil mit "\") */
    fun norm(path: String): String = path.replace('\\', '/').lowercase()

    /** Vergleichsform des Pfads der Zieldatei hinter einer Teildatei (Suffix entfernt) */
    fun baseKey(tempPath: String): String = norm(HelperFiles.stripTemp(tempPath))

    /** Darf der Lauf überhaupt aufräumen? Nur echt und mit Status OK oder PARTIAL */
    fun runEligible(status: String, dryRun: Boolean): Boolean =
        !dryRun && (status == RunStatus.OK || status == RunStatus.PARTIAL)

    /** Ist die Teildatei alt genug? Zeit 0 (= unbekannt), negativ oder in der Zukunft: nie */
    fun oldEnough(modified: Long, now: Long): Boolean = modified > 0 && modified <= now && now - modified > MIN_AGE_MS

    /**
     * @param tempPath Pfad der Teildatei (relativ; Trenner "/" oder "\")
     * @param modified Änderungszeit der Teildatei in ms (0 = unbekannt)
     * @param planned Vergleichsformen ([norm]) der Zieldateien, die dieser Lauf in die betroffene Richtung überträgt bzw. reserviert hat
     */
    fun mayDelete(tempPath: String, modified: Long, planned: Set<String>, now: Long, status: String, dryRun: Boolean): Boolean {
        if (!runEligible(status, dryRun)) return false
        val name = tempPath.substringAfterLast('/').substringAfterLast('\\')
        if (!isTempName(name) || HelperFiles.isBareSuffix(name)) return false
        if (MirrorEngine.isInTrash(norm(tempPath))) return false
        if (baseKey(tempPath) in planned) return false
        return oldEnough(modified, now)
    }

    /** Eine Teildatei als Kandidat: [shown] = Anzeigepfad der Teildatei, [tempPath] zur Entscheidung, [ref] für die Seite */
    class Cand<T>(val shown: String, val tempPath: String, val modified: Long, val ref: T)

    /**
     * Prüft alle Kandidaten und löscht die zulässigen. Vor dem Löschen wird die Änderungszeit **neu** gelesen ([revalidate]:
     * null = Datei inzwischen weg, nichts zu tun) und die Entscheidung mit dem frischen Wert wiederholt: So wird keine Teildatei
     * gelöscht, in die dieser Lauf inzwischen geschrieben hat. Ein Fehler bei einer Datei ([delete] oder [revalidate] wirft)
     * wird nur gemeldet ([failed]) und beendet weder die Schleife noch den Lauf. Liefert die gelöschten Kandidaten.
     */
    suspend fun <T> sweep(
        candidates: List<Cand<T>>, planned: Set<String>, now: Long, status: String, dryRun: Boolean,
        revalidate: suspend (T) -> Long?, delete: suspend (T) -> Unit, failed: suspend (Cand<T>, Exception) -> Unit,
    ): List<Cand<T>> {
        val removed = ArrayList<Cand<T>>()
        for (c in candidates) {
            if (!mayDelete(c.tempPath, c.modified, planned, now, status, dryRun)) continue
            try {
                val fresh = revalidate(c.ref) ?: continue
                if (!mayDelete(c.tempPath, fresh, planned, now, status, dryRun)) continue
                delete(c.ref)
                removed += c
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(c, e)
            }
        }
        return removed
    }
}

/**
 * Bereinigung des Identitätsspeichers [DownloadIdentities] innerhalb eines Profils am Ende eines Ordner-Laufs
 * (SYNC-20261120-475, Teil 1b); rein, ohne Android (getestet in TempCleanupTest). Entfernt werden die Einträge dieses Profils,
 * deren Pfad in diesem Lauf nicht als Download geplant war. Geplante, aber gescheiterte Downloads behalten ihren Eintrag
 * (Fortsetzen bleibt möglich). Nur nach einem echten Lauf mit Status OK oder PARTIAL.
 */
object IdentityCleanup {
    /**
     * @param allKeys alle Schlüssel des Speichers (auch anderer Profile)
     * @param planned relative Pfade in Kleinbuchstaben, die der Lauf als DOWNLOAD/KEEP_BOTH geplant hat (oder die noch
     *   offene Wiederherstellungen betreffen)
     */
    fun staleKeys(allKeys: Collection<String>, profileId: Long, planned: Set<String>, status: String, dryRun: Boolean): List<String> {
        if (!TempCleanup.runEligible(status, dryRun)) return emptyList()
        val prefix = ProfileKeys.identityPrefix(profileId)
        return allKeys.filter { it.startsWith(prefix) && it.substring(prefix.length) !in planned }
    }
}

package com.sync2pc.app.ui

import android.content.Context
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.GlobalSettings
import com.sync2pc.app.data.ProfileState
import com.sync2pc.app.sync.ExclusiveRun
import com.sync2pc.app.sync.SyncScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Profil löschen mit "Rückgängig" (0.11.0). Das Profil wird zuerst nur vorgemerkt (ausgeblendet, keine
 * Synchronisierung) und erst endgültig gelöscht, wenn der Hinweis auf der Startseite abläuft – spätestens nach
 * [FALLBACK_MS]. Wird die App vorher beendet, bleibt das Profil erhalten (sichere Richtung).
 */
object PendingProfileDelete {
    data class Pending(val id: Long, val name: String)

    const val FALLBACK_MS = 15_000L
    val pending = MutableStateFlow<Pending?>(null)

    /** Endgültiges Löschen aufgeschoben, weil ein Sync läuft (SYNC-20261120-501): bleibt ausgeblendet, kein neuer Lauf nimmt es auf */
    val deferred = MutableStateFlow<Set<Long>>(emptySet())
    private const val RETRY_MS = 3_000L

    /** Alle ausgeblendeten Profile: in der Rückgängig-Frist oder mit aufgeschobenem Löschen */
    fun hiddenIds(): Set<Long> = deferred.value + setOfNotNull(pending.value?.id)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    fun request(ctx: Context, id: Long, name: String) {
        val app = ctx.applicationContext
        // Ein anderes vorgemerktes Profil zuerst endgültig löschen
        pending.value?.takeIf { it.id != id }?.let { old -> job?.cancel(); scope.launch { delete(app, old.id) } }
        pending.value = Pending(id, name)
        job?.cancel()
        job = scope.launch { delay(FALLBACK_MS); commit(app) }
    }

    fun undo() {
        job?.cancel(); job = null
        pending.value = null
    }

    /** Hinweis abgelaufen bzw. weggewischt: jetzt endgültig löschen */
    fun commit(ctx: Context) {
        val p = pending.value ?: return
        job?.cancel(); job = null
        pending.value = null
        scope.launch { delete(ctx.applicationContext, p.id) }
    }

    /** Profil samt Sync-Stand und Vormerkungen löschen (bis 0.10.x direkt in ProfileScreen) */
    suspend fun delete(ctx: Context, profileId: Long): Unit = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        val dao = AppDatabase.get(app).dao()
        // SYNC-20261120-501: nie neben einem laufenden Sync und ohne dass währenddessen ein neuer Lauf startet (Sperre gehalten)
        val outcome = ExclusiveRun.run(SyncScheduler.gate(app), { SyncScheduler.enqueueDeferred(app, it) }) {
            // Alle DB-Schritte in EINER Transaktion; die Merker erst danach
            dao.deleteProfileCompletely(profileId)
            // Alle profilbezogenen Merker ausserhalb der DB (SYNC-20261120-475): eine zentrale Liste
            ProfileState.forgetAll(app, profileId)
            GlobalSettings(app).setAwaitingFirstStart(profileId, false)
        }
        when (outcome) {
            is ExclusiveRun.Outcome.Busy -> {
                // Lauf aktiv: Profil bleibt ausgeblendet und vorgemerkt, endgültig gelöscht wird nach dem Lauf
                deferred.value = deferred.value + profileId
                scope.launch { delay(RETRY_MS); delete(app, profileId) }
            }
            is ExclusiveRun.Outcome.Done -> {
                deferred.value = deferred.value - profileId
                SyncScheduler.updateRemotePoll(app, dao.profiles())
            }
        }
    }
}

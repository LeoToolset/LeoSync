package com.sync2pc.app.sync

import androidx.work.NetworkType
import androidx.work.WorkInfo
import com.sync2pc.app.R

/**
 * Markiert einen Unterbruch höchstens einmal je Lauf (SYNC-20261116-425): der frühe Aufruf direkt nach dem Stopp und der Aufruf im
 * Abschluss dürfen keinen zweiten Fortsetzen-Auftrag und keinen zweiten Dienststart auslösen.
 */
class InterruptMarker {
    private val done = java.util.concurrent.atomic.AtomicBoolean(false)

    /** true = [action] wurde jetzt ausgeführt; false = schon markiert */
    fun mark(action: () -> Unit): Boolean {
        if (!done.compareAndSet(false, true)) return false
        action()
        return true
    }

    val marked: Boolean get() = done.get()
}

/**
 * Reine Entscheidungen aus SyncWorker, WifiNetworkReceiver und SyncScheduler (SYNC-20261111-163, Stufe 1).
 * Verhaltensgleich ausgelagert, damit sie ohne Android-Laufzeit testbar sind; die Aufrufer behalten ihre Logik.
 */
object SyncDecisions {
    /**
     * Nach einem Android-Stopp (z. B. WLAN weg) beim Wiederverbinden fortsetzen? «Abbrechen» durch die App/den Benutzer
     * ([WorkInfo.STOP_REASON_CANCELLED_BY_APP]) ist kein Unterbruch, ebenso ein manueller Lauf.
     */
    fun resumeAfterStop(isStopped: Boolean, stopReason: Int, manual: Boolean): Boolean =
        isStopped && stopReason != WorkInfo.STOP_REASON_CANCELLED_BY_APP && !manual

    /**
     * Früh nach dem Stopp markieren (SYNC-20261116-425): WorkManager bricht die Coroutine ab und setzt den Stoppgrund erst danach.
     * Der frühe Aufruf wartet darum höchstens [maxMs], bis `isStopped` wahr ist; ohne Stopp (normales Ende) nie markieren.
     */
    fun stopReasonPending(isStopped: Boolean, waitedMs: Long, maxMs: Long): Boolean = !isStopped && waitedMs < maxMs

    /**
     * SYNC-20261116-434: Zeigt «Pausiert» «wartet auf WLAN»? Nicht, wenn Android den Lauf wegen des Zeitlimits gestoppt hat und das
     * erlaubte Netz noch da ist: dann setzt der Fortsetzen-Auftrag sofort fort («Wird fortgesetzt …»), es wird auf nichts gewartet.
     */
    fun pausedWaitsForWifi(stopReason: Int, networkAllowed: Boolean): Boolean =
        !(stopReason == WorkInfo.STOP_REASON_TIMEOUT && networkAllowed)

    /** Text für den Verlauf: [res] mit optionalem Zahlenargument [arg] (Stoppgrund) */
    data class InterruptText(val res: Int, val arg: Int? = null)

    /** Warum Android den Lauf gestoppt hat; null = nicht gestoppt oder «Abbrechen» durch den Benutzer (echter Abbruch) */
    fun interruptText(isStopped: Boolean, stopReason: Int): InterruptText? {
        if (!isStopped) return null
        return when (stopReason) {
            WorkInfo.STOP_REASON_CANCELLED_BY_APP -> null
            WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY -> InterruptText(R.string.stop_wifi)
            WorkInfo.STOP_REASON_CONSTRAINT_CHARGING -> InterruptText(R.string.stop_charger)
            WorkInfo.STOP_REASON_TIMEOUT -> InterruptText(R.string.stop_timeout)
            WorkInfo.STOP_REASON_QUOTA, WorkInfo.STOP_REASON_APP_STANDBY,
            WorkInfo.STOP_REASON_BACKGROUND_RESTRICTION, WorkInfo.STOP_REASON_DEVICE_STATE,
            WorkInfo.STOP_REASON_SYSTEM_PROCESSING -> InterruptText(R.string.stop_system, stopReason)
            else -> InterruptText(R.string.stop_android, stopReason)
        }
    }

    /** Mindestabstand zwischen zwei WLAN-Auslösern (gegen Mehrfach-Events) */
    const val WIFI_THROTTLE_MS = 60_000L

    /** WLAN-Auslöser verwerfen? Nie nach einem unterbrochenen Sync ([resumeOnWifi]: sofort fortsetzen) */
    fun wifiTriggerThrottled(resumeOnWifi: Boolean, now: Long, lastTriggerAt: Long): Boolean =
        !resumeOnWifi && now - lastTriggerAt < WIFI_THROTTLE_MS

    /** Darf der WLAN-Receiver überhaupt einen Lauf einreihen? Nicht bei «nur manuell» (für immer pausiert) und nicht ohne Auto-Sync im WLAN (SYNC-20261122-555) */
    fun wifiReceiverMayStart(autoSyncOnWifi: Boolean, manualOnly: Boolean): Boolean = autoSyncOnWifi && !manualOnly

    /** Der Neustart-Receiver verarbeitet nur diese zwei System-Broadcasts (R-BG8); alles andere sofort verlassen */
    fun isBootAction(action: String?): Boolean =
        action == android.content.Intent.ACTION_BOOT_COMPLETED || action == android.content.Intent.ACTION_MY_PACKAGE_REPLACED

    /**
     * SYNC-20261111-207 (B1): Scheitert work() UND der Abschluss, bleibt die Ursache aus work() erhalten; die zweite Ausnahme
     * wird nur angehängt. Scheitert nur der Abschluss, ist sie selbst die Ursache. Ergebnis: die zu werfende Ausnahme.
     */
    fun mergeFailures(workFailure: Throwable?, finishFailure: Throwable): Throwable {
        if (workFailure == null) return finishFailure
        workFailure.addSuppressed(finishFailure)
        return workFailure
    }

    /** Abschluss-Meldung eines Laufs (B4): Hartfehler vor Unterbruch mitten im Lauf (still) vor Übertragungsmeldung */
    enum class SummaryKind { NONE, FAILED, TRANSFERRED }

    fun summaryKind(hardFailure: Boolean, interruptedMidRun: Boolean, uploaded: Int, failed: Int): SummaryKind = when {
        hardFailure -> SummaryKind.FAILED
        interruptedMidRun -> SummaryKind.NONE
        uploaded > 0 || failed > 0 -> SummaryKind.TRANSFERRED
        else -> SummaryKind.NONE
    }

    /** «Lange nicht gesichert»-Erinnerung erledigt? Nur nach einem sauberen Lauf ohne nicht erreichbare/abgewiesene Profile */
    fun staleResolved(hardFailure: Boolean, interruptedMidRun: Boolean, unreachableEmpty: Boolean, rejectedEmpty: Boolean): Boolean =
        !hardFailure && !interruptedMidRun && unreachableEmpty && rejectedEmpty

    /** Was nach nicht erreichbaren Profilen geschieht (B4, [SyncWorker.handleUnreachable]) */
    enum class UnreachableAction {
        /** nichts wartet mehr: Wartezeit aufheben */
        CLEAR_WAIT,
        /** manueller Start: nur Hinweis, kein Timer */
        NOTIFY_ONLY,
        /** noch im Ziel-WLAN: Timer für die erneute Prüfung */
        RETRY_TIMER,
        /** WLAN verloren: kein Timer, beim nächsten Verbinden fortsetzen */
        RESUME_ON_WIFI,
    }

    /** [stillOnTargetWifi] wird nur ausgewertet, wenn die Entscheidung davon abhängt (Netzabfrage vermeiden) */
    fun unreachableAction(
        anyWaiting: Boolean, manual: Boolean, midRun: Boolean, stillOnTargetWifi: () -> Boolean,
    ): UnreachableAction = when {
        !anyWaiting -> UnreachableAction.CLEAR_WAIT
        manual && !midRun -> UnreachableAction.NOTIFY_ONLY
        stillOnTargetWifi() -> UnreachableAction.RETRY_TIMER
        else -> UnreachableAction.RESUME_ON_WIFI
    }

    /**
     * SYNC-20261121-544: «PC nicht erreichbar» melden (Meldungskarte, Überspring-Grund)? Immer bei manuellem Start. Ein automatischer Lauf,
     * dessen erlaubtes Netz inzwischen weg ist ([networkAllowed] false, z. B. WLAN gerade ausgeschaltet), wartet still auf das WLAN
     * («Pausiert», Fortsetzen beim Verbinden): dort wäre die Meldung irreführend, der PC ist nur wegen des fehlenden Netzes nicht erreichbar.
     */
    fun reportPcUnreachable(manual: Boolean, networkAllowed: Boolean): Boolean = manual || networkAllowed

    /** Auftragsbeschreibung des automatischen Starts: Netztyp, Laden, Expedited (nur ohne Lade-Bedingung erlaubt) */
    data class AutoSpec(val network: NetworkType, val requiresCharging: Boolean, val expedited: Boolean)

    fun autoSpec(syncOffWifi: Boolean, onlyWhileCharging: Boolean): AutoSpec = AutoSpec(
        network = if (syncOffWifi) NetworkType.CONNECTED else NetworkType.UNMETERED,
        requiresCharging = onlyWhileCharging,
        expedited = !onlyWhileCharging,
    )
}
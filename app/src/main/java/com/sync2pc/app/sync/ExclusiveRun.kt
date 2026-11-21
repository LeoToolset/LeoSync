package com.sync2pc.app.sync

/**
 * Entscheidungslogik für Vorgänge, die den Sync-Stand eines Profils entfernen oder ersetzen (SYNC-20261120-501):
 * Profil endgültig löschen, «Sync-Stand zurücksetzen», Import «Ersetzen». Sie laufen nie neben einem Sync-Lauf und lassen
 * währenddessen keinen neuen Lauf zu: Die Sperre [SyncGate] wird für die Dauer des Vorgangs gehalten. Rein, ohne Android.
 *
 * Läuft ein Lauf ([Outcome.Busy]), wird der Vorgang NICHT ausgeführt (der Aufrufer lehnt ab bzw. schiebt auf). Ein Start,
 * der während des Vorgangs eintraf, wurde vom [SyncGate] vorgemerkt und wird nach der Freigabe genau einmal nachgeholt.
 */
object ExclusiveRun {
    sealed class Outcome<out T> {
        /** Ein Lauf war aktiv: [block] wurde nicht ausgeführt */
        object Busy : Outcome<Nothing>()
        class Done<T>(val value: T) : Outcome<T>()
    }

    suspend fun <T> run(gate: SyncGate, followUp: (DeferredKind) -> Unit, block: suspend () -> T): Outcome<T> {
        if (!gate.tryAcquire()) return Outcome.Busy
        var failure: Throwable? = null
        var value: T? = null
        try { value = block() } catch (t: Throwable) { failure = t }
        val kind = gate.release()
        if (kind != null) {
            try { followUp(kind) } catch (t: Throwable) { gate.restore(kind); if (failure == null) failure = t }
        }
        failure?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return Outcome.Done(value as T)
    }
}

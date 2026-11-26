package com.sync2pc.app.ui

import com.sync2pc.app.sync.PreviewEntry

/** Summe der Datenmenge der Simulation (SYNC-20261126-589 D2), reine Logik */
internal object TransferSize {
    /** [incomplete] = mindestens eine Grösse ist unbekannt (Anzeige «mindestens …») */
    data class Sum(val bytes: Long, val incomplete: Boolean)

    fun of(entries: List<PreviewEntry>): Sum =
        Sum(entries.sumOf { (it.size ?: 0L).coerceAtLeast(0L) }, entries.any { (it.size ?: 0L) <= 0L })
}

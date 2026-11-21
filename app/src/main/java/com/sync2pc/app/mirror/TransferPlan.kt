package com.sync2pc.app.mirror

/** Regeln für die Übertragungen des Ordner-Syncs (0.3.0), ohne Android-Abhängigkeit. */
object TransferPlan {

    /** Kleine Dateien zuerst: schneller Fortschritt, bei einem Abbruch sind möglichst viele Dateien fertig */
    fun <T> smallFirst(items: List<T>, size: (T) -> Long): List<T> = items.sortedBy(size)
}

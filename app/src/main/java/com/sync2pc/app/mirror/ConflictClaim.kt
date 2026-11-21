package com.sync2pc.app.mirror

/** Wie die Übertragung einer Datei mit beanspruchter Konfliktentscheidung geendet hat */
enum class ClaimEnd {
    /** Übertragung vollständig ausgeführt */
    DONE,

    /** Zurückgestellt (Datei während des Laufs geändert): nichts übertragen, der nächste Lauf entscheidet */
    DEFERRED,

    /** Dateifehler (kein Netzwerkfehler) */
    FAILED,

    /** Laufabbruch: Netz weg, Abbruch durch den Benutzer oder das System (Ausnahme verlässt die Übertragung) */
    INTERRUPTED,
}

/**
 * Entscheidung zur Konfliktentscheidung des Benutzers während der Übertragung (SYNC-20261120-499).
 *
 * Die Konfliktzeile wird je Datei erst unmittelbar vor ihrer Übertragung beansprucht (atomar, nur mit der erwarteten
 * Entscheidung: «Rückgängig» wirkt bis dahin). Endet die Übertragung nicht mit Erfolg, wird dieselbe Zeile wieder
 * eingetragen, damit der nächste Lauf die Entscheidung ausführt, statt den Benutzer erneut zu fragen.
 */
object ConflictClaim {
    /** Wieder eintragen? Nur wenn die Übertragung nicht vollständig ausgeführt wurde. */
    fun mustRestore(end: ClaimEnd): Boolean = end != ClaimEnd.DONE

    /**
     * Beanspruchen? Nur beim ersten Versuch einer Datei, für Aktionen aus einer Konfliktentscheidung und nie, wenn die
     * Zeile schon beansprucht ist (Wiederholung nach Verbindungsabbruch im selben Lauf).
     */
    fun mustClaim(hasConflictDecision: Boolean, alreadyClaimed: Boolean): Boolean = hasConflictDecision && !alreadyClaimed

    /** Beanspruchen ergab [changedRows] Zeilen: 0 = Benutzer hat inzwischen rückgängig gemacht, Aktion nicht ausführen */
    fun mayExecute(changedRows: Int): Boolean = changedRows > 0
}
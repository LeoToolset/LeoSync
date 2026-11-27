package com.sync2pc.app.mirror

/**
 * Systemordner von NAS und Windows (SYNC-20261127-678, Benutzerfreigabe 2026-11-27): Papierkörbe, Schnappschüsse und
 * Verwaltungsdaten. Sie werden auf **beiden** Seiten nie gelesen und nie synchronisiert und zählen bei der Fotobremse
 * nicht als Inhalt. Oft darf der Benutzer sie nicht lesen; dann bräche sonst der ganze Lauf ab.
 *
 * Datenverlust: Der Ausschluss muss für Handy und PC gleich gelten. Ein früher abgeglichener Eintrag fehlt dann in beiden
 * Listen, und der Planer vergisst nur den Sync-Stand (DROP). Gälte er nur für eine Seite, sähe es wie eine Löschung aus.
 * Einzige Definition der Namen; Vergleich ohne Gross-/Kleinschreibung.
 */
object NasSystemDirs {
    /** Nur in der obersten Ebene des Sync-Ordners: dort legt der Server sie an, tiefer ist es ein Ordner des Benutzers */
    private val TOP_LEVEL = listOf(
        ".recycle", "#recycle", "@Recycle", "#snapshot", "@Recently-Snapshot", "\$RECYCLE.BIN", "System Volume Information",
    )

    /** In jeder Tiefe: Verwaltungsdaten, die das NAS neben die Dateien legt */
    private val ANY_DEPTH = listOf("@eaDir", ".@__thumb")

    private fun split(path: String): List<String> = path.split('/', '\\').filter { it.isNotEmpty() }

    private fun excluded(folders: List<String>): Boolean =
        folders.withIndex().any { (depth, name) ->
            ANY_DEPTH.any { it.equals(name, ignoreCase = true) } ||
                depth == 0 && TOP_LEVEL.any { it.equals(name, ignoreCase = true) }
        }

    /** Ist der Ordner [relDir] (relativ zum Sync-Ordner) ein Systemordner oder liegt er in einem? */
    fun isSystemDir(relDir: String): Boolean = excluded(split(relDir))

    /**
     * Sync-Stand für Schutzbremsen und Ordner-Stichprobe: ohne Einträge in Systemordnern. Früher abgeglichene stehen bis zum
     * ersten erfolgreichen DROP noch darin; sie würden die Anteile verwässern (Löschbremse schwächer) und in der Stichprobe
     * als fehlend gelten. Die Planung selbst nutzt weiter den ganzen Stand, damit sie vergessen werden.
     */
    fun <T> guardBasis(states: Map<String, T>): Map<String, T> = states.filterKeys { !inSystemDir(it) }

    /** Liegt die Datei [relFile] in einem Systemordner? Der Dateiname selbst zählt nicht */
    fun inSystemDir(relFile: String): Boolean = excluded(split(relFile).dropLast(1))
}

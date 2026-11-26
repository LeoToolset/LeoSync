package com.sync2pc.app.mirror

import com.sync2pc.app.smb.SmbSession

/**
 * Namen der Hilfsdateien von LeoSync (SYNC-20261122-559), rein und ohne Android (getestet in HelperFilesTest).
 *
 * Neue Dateien tragen `.leotmp` (Teildatei einer Übertragung, Handy und PC) und `.leoold` (alte Version beim Ersetzen auf dem
 * Handy). Die Endungen `.s2ptmp` und `.s2pold` stammen vom alten Namen Sync2PC; sie werden nie mehr vergeben, aber dauerhaft
 * erkannt (Filter, Wiederanlauf, Aufräumen, Papierkorb-Ansicht), damit liegengebliebene Hilfsdateien einer älteren Version nie
 * als normale Dateien synchronisiert werden und keine alte Version verloren geht.
 */
object HelperFiles {
    /** Teildatei: nur diese Endung wird vergeben und fortgesetzt */
    const val TEMP = SmbSession.TEMP_SUFFIX
    const val LEGACY_TEMP = SmbSession.LEGACY_TEMP_SUFFIX

    /** Alte Version beim Ersetzen auf dem Handy: nur diese Endung wird vergeben */
    const val OLD = OLD_SUFFIX
    const val LEGACY_OLD = LEGACY_OLD_SUFFIX

    private val TEMPS = listOf(TEMP, LEGACY_TEMP)
    private val OLDS = listOf(OLD, LEGACY_OLD)

    /** Endet der Name (ohne Gross-/Kleinschreibung) auf eine Teildatei-Endung, neu oder alt? */
    fun isTemp(name: String): Boolean = tempSuffixOf(name) != null

    /** Endet der Name auf eine Endung der alten Version, neu oder alt? */
    fun isOld(name: String): Boolean = oldSuffixOf(name) != null

    /** Die Teildatei-Endung des Namens (in der Schreibweise der Konstante) oder null */
    fun tempSuffixOf(name: String): String? = TEMPS.firstOrNull { name.endsWith(it, ignoreCase = true) }

    /** Die Endung der alten Version (in der Schreibweise der Konstante) oder null */
    fun oldSuffixOf(name: String): String? = OLDS.firstOrNull { name.endsWith(it, ignoreCase = true) }

    /** Name ohne Teildatei-Endung; ohne Endung unverändert */
    fun stripTemp(name: String): String = tempSuffixOf(name)?.let { name.dropLast(it.length) } ?: name

    /** Name ohne Endung der alten Version; ohne Endung unverändert */
    fun stripOld(name: String): String = oldSuffixOf(name)?.let { name.dropLast(it.length) } ?: name

    /** Ist der Name nur die Endung selbst (kein Basisname)? Dann ist es keine Hilfsdatei von LeoSync */
    fun isBareSuffix(name: String): Boolean = (tempSuffixOf(name) ?: oldSuffixOf(name))?.let { name.length <= it.length } ?: false
}

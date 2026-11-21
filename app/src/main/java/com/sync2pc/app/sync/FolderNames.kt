package com.sync2pc.app.sync

/** Regeln für Ordner- und Dateinamen auf dem Share. */
object FolderNames {
    /** Erste alleinstehende zweistellige Monatszahl 01–12 im Ordnernamen */
    private val monthRegex = Regex("""(?<!\d)(0[1-9]|1[0-2])(?!\d)""")
    private val invalidChars = Regex("""[\\/:*?"<>|\u0000-\u001F]""")

    /** Monat aus einem (evtl. vom Benutzer umbenannten) Ordnernamen, z. B. "06 - Ägypten Hurghada" -> 6 */
    fun monthOf(folderName: String): Int? =
        monthRegex.find(folderName)?.groupValues?.get(1)?.toInt()

    /** "06" bzw. "06 - Ägypten" */
    fun defaultName(month: Int, countryName: String?): String {
        val m = "%02d".format(month)
        return if (countryName.isNullOrBlank()) m else sanitize("$m - $countryName")
    }

    /** Ist das ein unveränderter, von der App erzeugter Name ("06" oder "06 - <Land>")? */
    fun isGeneratedName(folderName: String, countryNames: Set<String>): Boolean {
        if (folderName.length == 2 && monthOf(folderName) != null) return true
        val m = Regex("""^(0[1-9]|1[0-2]) - (.+)$""").find(folderName) ?: return false
        val country = m.groupValues[2]
        return countryNames.any { sanitize(it).equals(country, ignoreCase = true) }
    }

    /** Vierstellige Jahreszahl am Anfang des Ordnernamens ("2026", "2026 - Ägypten", "2026 Urlaub"); "20261" -> null */
    private val yearRegex = Regex("""^(\d{4})(?!\d)""")

    fun yearOf(folderName: String): Int? = yearRegex.find(folderName)?.groupValues?.get(1)?.toInt()

    /** Jahres-Codes (SYNC-20261117-454): "2026" bzw. "2026 - Ägypten" */
    fun defaultYearName(year: Int, countryName: String?): String {
        val y = year.toString()
        return if (countryName.isNullOrBlank()) y else sanitize("$y - $countryName")
    }

    /** Unveränderter, von der App erzeugter Jahresname ("2026" oder "2026 - <Land in einer beliebigen Sprache>")? */
    fun isGeneratedYearName(folderName: String, countryNames: Set<String>): Boolean {
        if (folderName.length == 4 && yearOf(folderName) != null) return true
        val m = Regex("""^(\d{4}) - (.+)$""").find(folderName) ?: return false
        return isCountryName(m.groupValues[2], countryNames)
    }

    /** Standard-Landesname (beliebige Sprache, bereinigt, ohne Gross-/Kleinschreibung)? */
    fun isCountryName(folderName: String, countryNames: Set<String>): Boolean =
        countryNames.any { sanitize(it).equals(folderName, ignoreCase = true) }

    /** Für Windows ungültige Zeichen ersetzen */
    fun sanitize(name: String): String =
        name.replace(invalidChars, "_").trim().trimEnd('.', ' ').ifEmpty { "_" }

    /** Relativer Ordnerpfad unter dem Jahr: Trenner `\` oder `/`, jedes Segment einzeln bereinigt, leere Segmente entfallen */
    fun sanitizePath(path: String): String =
        path.split('\\', '/').map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\\") { sanitize(it) }

    /**
     * Prüft die Eingabe einer Ordnerentscheidung (SYNC-20261109-084): genau [segments] Segmente, kein "." / "..",
     * keine leeren Segmente, im letzten Segment (Monatsordner) die Monatszahl [month]. Monat 0 (Jahres-Codes,
     * SYNC-20261117-454): Pfad unter der Basis, das erste Segment muss mit der Jahreszahl [year] beginnen.
     * Ergebnis = bereinigter relativer Pfad oder null.
     */
    fun validateDecisionPath(input: String, month: Int, segments: Int, year: Int = 0): String? =
        if (decisionPathProblem(input, month, segments, year) == null) cleanDecisionPath(input) else null

    /** Grund, warum [validateDecisionPath] eine Eingabe ablehnt (SYNC-20261109-089); Reihenfolge der Prüfung = Reihenfolge hier */
    enum class DecisionPathProblem { SEGMENTS, EMPTY_OR_DOTS, MONTH, YEAR }

    /** null = Eingabe gültig */
    fun decisionPathProblem(input: String, month: Int, segments: Int, year: Int = 0): DecisionPathProblem? {
        val parts = input.split('\\', '/').map { it.trim() }
        if (parts.size != segments) return DecisionPathProblem.SEGMENTS
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) return DecisionPathProblem.EMPTY_OR_DOTS
        if (month == 0) return if (yearOf(sanitize(parts.first())) != year) DecisionPathProblem.YEAR else null
        if (monthOf(sanitize(parts.last())) != month) return DecisionPathProblem.MONTH
        return null
    }

    private fun cleanDecisionPath(input: String): String =
        input.split('\\', '/').map { sanitize(it.trim()) }.joinToString("\\")

    /** Konfliktname: n=2 -> "bild_2.jpg", n=3 -> "bild_3.jpg" */
    fun conflictName(fileName: String, n: Int): String {
        val dot = fileName.lastIndexOf('.')
        return if (dot <= 0) "${fileName}_$n"
        else fileName.substring(0, dot) + "_" + n + fileName.substring(dot)
    }

    /**
     * Gleicher Dateiname, auch mit Konflikt-Zusatz: "bild.jpg" passt zu "bild.jpg", "BILD.JPG", "bild_2.jpg", "bild_17.jpg".
     */
    fun sameBaseName(existing: String, original: String): Boolean {
        if (existing.equals(original, ignoreCase = true)) return true
        val dot = original.lastIndexOf('.')
        val base = if (dot > 0) original.substring(0, dot) else original
        val ext = if (dot > 0) original.substring(dot) else ""
        val rx = Regex("^" + Regex.escape(base) + "_\\d+" + Regex.escape(ext) + "$", RegexOption.IGNORE_CASE)
        return rx.matches(existing)
    }

    /** Land-Teil eines Gruppenschlüssels ("2026/06/EG" -> "EG"); null = "-" (ohne Land) */
    fun countryOfGroupKey(groupKey: String): String? =
        groupKey.split('/', limit = 3).getOrNull(2)?.takeIf { it != "-" && it.isNotBlank() }

    /** Monat eines Gruppenschlüssels ("2026/06/EG" -> 6, Jahres-Codes "2026/00/-" -> 0); null = unlesbar */
    fun monthOfGroupKey(groupKey: String): Int? = groupKey.split('/').getOrNull(1)?.toIntOrNull()

    /** Gruppenschlüssel für Ordner-Zuordnungen: "2026/06/EG" oder "2026/06/-"; Jahres-Codes mit Monat 0: "2026/00/EG" */
    fun groupKey(year: Int, month: Int, countryKey: String?): String =
        "%04d/%02d/%s".format(year, month, countryKey?.ifBlank { null } ?: "-")
}

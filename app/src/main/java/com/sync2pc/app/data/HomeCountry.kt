package com.sync2pc.app.data

import java.text.Normalizer

/**
 * Reine Regeln zum Heimatland (SYNC-20261120-481, Konzept -476). Ohne Android, getestet in HomeCountryTest.
 *
 * Drei Zustände von `GlobalSettings.homeCountryIso`:
 * - `null` = nicht festgelegt (Schlüssel fehlt; Neuinstallation bis zur ersten Wahl),
 * - `""` = «Kein Heimatland» ([NONE]): jedes Land mit Ortsangabe bekommt einen Ordner, auch das eigene,
 * - `"XX"` = Land (genau zwei Buchstaben A–Z, gross).
 */
object HomeCountry {
    /** «Kein Heimatland» */
    const val NONE = ""

    private val CODE = Regex("^[A-Z]{2}$")

    /** Prüfregel: null = ungültig/nicht festgelegt, `""` bleibt `""`, sonst ein Code aus zwei Buchstaben (Grossschreibung) */
    fun normalize(raw: String?): String? {
        if (raw == null) return null
        if (raw.isEmpty()) return NONE
        val code = raw.trim().uppercase()
        return code.takeIf { CODE.matches(it) }
    }

    /**
     * Migration beim App-Start: eine bestehende Installation (Einstellung `notifySummary` vorhanden), die das Heimatland nie
     * gesetzt hat, behält Schweiz ("CH"). Neuinstallation: nichts schreiben (null).
     */
    fun migrate(hasHome: Boolean, hasNotifySummary: Boolean): String? =
        if (!hasHome && hasNotifySummary) "CH" else null

    /**
     * Wert aus einer Sicherung: fehlend oder falscher Typ/ungültig = null (Einstellung bleibt unverändert).
     * [known] = Kürzel der geladenen Länderliste (null/leer = nicht prüfbar): ein Code ausserhalb davon ist ungültig,
     * "" («Kein Heimatland») bleibt immer gültig (SYNC-20261120-494).
     */
    fun importValue(raw: Any?, known: Set<String>? = null): String? =
        (raw as? String)?.let(::normalize)?.takeIf { it.isEmpty() || known.isNullOrEmpty() || it in known }

    /** Gilt das Land des Fotos als Heimat? Bei «Kein Heimatland» und «nicht festgelegt» nie; ein Foto ohne Land ebenso nicht. */
    fun isHome(countryIso: String?, home: String?): Boolean =
        !countryIso.isNullOrEmpty() && !home.isNullOrEmpty() && countryIso.equals(home, ignoreCase = true)

    /** Engine: «nicht festgelegt» verhält sich wie «Kein Heimatland» */
    fun effective(home: String?): String = home ?: NONE

    /** Verlaufswarnung je Lauf: Struktur mit Land, aber kein Heimatland festgelegt */
    fun needsWarning(withCountry: Boolean, home: String?): Boolean = withCountry && home == null

    /** Bestätigungsdialog: nur bei geändertem Wert (nicht beim ersten Festlegen) und vorhandenem Fotoprofil mit Länderstruktur */
    fun needsConfirm(old: String?, new: String, hasCountryPhotoProfile: Boolean): Boolean =
        old != null && old != new && hasCountryPhotoProfile

    enum class Change { COUNTRY_TO_COUNTRY, COUNTRY_TO_NONE, NONE_TO_COUNTRY }

    /** Fall des Bestätigungstexts (a) bis (c); [old] muss festgelegt sein */
    fun changeOf(old: String, new: String): Change = when {
        new.isEmpty() -> Change.COUNTRY_TO_NONE
        old.isEmpty() -> Change.NONE_TO_COUNTRY
        else -> Change.COUNTRY_TO_COUNTRY
    }

    /** Diagnose (fester deutscher Text wie der übrige Bericht) */
    fun diagValue(home: String?): String = when (home) {
        null -> "nicht festgelegt"
        NONE -> "keines (jedes Land bekommt einen Ordner)"
        else -> home
    }

    /** Suchtext der Auswahl: ohne Beachtung von Gross-/Kleinschreibung und Akzenten */
    fun fold(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

    fun matches(name: String, query: String): Boolean {
        val q = fold(query)
        return q.isEmpty() || fold(name).contains(q)
    }
}

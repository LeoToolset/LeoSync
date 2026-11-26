package com.sync2pc.app.sync

import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.data.FolderMapping
import com.sync2pc.app.data.SyncDao
import com.sync2pc.app.smb.RemoteDirs

/** Gespeicherte Ordner-Entscheidungen (in Tests durch ein Fake ersetzbar; Produktion: [SyncDao]) */
interface MappingStore {
    suspend fun mapping(profileId: Long, groupKey: String): FolderMapping?
    suspend fun upsertMapping(m: FolderMapping)
    suspend fun deleteMapping(profileId: Long, groupKey: String)

    companion object {
        fun of(dao: SyncDao): MappingStore = object : MappingStore {
            override suspend fun mapping(profileId: Long, groupKey: String) = dao.mapping(profileId, groupKey)
            override suspend fun upsertMapping(m: FolderMapping) = dao.upsertMapping(m)
            override suspend fun deleteMapping(profileId: Long, groupKey: String) = dao.deleteMapping(profileId, groupKey)
        }
    }
}

/**
 * Bestimmt den Zielordner (relativer Pfad unterhalb der **Basis**, SYNC-20261117-454) – unter Berücksichtigung von
 * Ordnern, die der Benutzer umbenannt hat. Je nach [layout] (SYNC-20261109-084, Konzept -450):
 *  - V1 `MONTH_SUFFIX`: `Jahr\MM` bzw. `Jahr\MM - Land` (DEC-016, unverändert); `MONTH_ONLY` = V1 ohne Land
 *  - V2 `COUNTRY_FOLDER`: `Jahr\Land\MM` (ohne Land: `Jahr\MM`); Länderordner nur am Standardnamen erkannt
 *  - V3 `COUNTRY_SUBFOLDER`: `Jahr\MM\Land` (ohne Land: `Jahr\MM`); Gruppe (Rückfrage) je Monat, nicht je Land
 *  - `YEAR_ONLY`: `Jahr`; `YEAR_COUNTRY_SUFFIX`: `Jahr` bzw. `Jahr - Land`; `YEAR_COUNTRY_SUBFOLDER`: `Jahr` bzw. `Jahr\Land`
 *  - `FLAT`: nicht hier, sondern [flatFolder] (keine Analyse, keine Rückfrage)
 *
 * Monats-Codes, Monatsordner (der Jahresordner heisst immer `Jahr`):
 *  1. Gespeicherte Benutzer-Entscheidung für die Gruppe (Jahr, Monat, Land), relativ zum Jahr
 *  2. Standardname ("06" / "06 - Ägypten") existiert bereits -> verwenden
 *  3. Es gibt umbenannte Ordner mit gleicher Monatszahl -> Benutzer fragen
 *  4. Sonst Standardname neu anlegen
 * Jahres-Codes (Entscheid 4B): dieselben Schritte für den obersten Ordner (Gruppe mit Monat 0, Kandidaten = Ordner in
 * der Basis, die mit der Jahreszahl beginnen und kein Standardname sind) und bei `YEAR_COUNTRY_SUBFOLDER` zusätzlich
 * für den Länderunterordner (Kandidaten = Unterordner des Jahresordners ohne Standard-Landesnamen). Entscheidungen
 * der Jahres-Codes sind relativ zur Basis gespeichert.
 */
class TargetResolver(
    /** Liefert eine lebende Verbindung (baut sie bei Bedarf neu auf) oder null = offline (Vorschau) */
    private val smbProvider: () -> RemoteDirs?,
    private val mappings: MappingStore,
    private val profileId: Long,
    private val countryNames: Set<String>,
    private val dryRun: Boolean,
    private val offline: Boolean,
    /** Alle Namen eines Landes (alle Sprachen) zum Länderkürzel – findet Standardordner nach einem Sprachwechsel */
    private val namesOfCountry: (String) -> Collection<String> = { emptyList() },
    private val layout: FolderLayout = FolderLayout.MONTH_SUFFIX,
) {
    sealed class Resolution {
        /** [path] = Zielordner relativ zur Basis (`\`), z. B. "2026\06 - Ägypten", "2026\Ägypten\06", "2026 - Ägypten" */
        data class Folder(val path: String) : Resolution()
        /**
         * [defaultName] und [candidates]: relative Pfade unterhalb des Jahres (Monats-Codes) bzw. unterhalb der Basis
         * (Jahres-Codes, Gruppenschlüssel mit Monat 0) – so wie sie gespeichert und in der Ordnerauswahl gezeigt werden.
         */
        data class Ask(val groupKey: String, val defaultName: String, val candidates: List<String>) : Resolution()
    }

    /** Relativer Pfad unter der Basis (klein, "" = Basis) -> Unterordner-Namen */
    private val dirCache = HashMap<String, MutableList<String>>()
    private val monthCache = HashMap<Long, List<String>>()
    private val yearCache = HashMap<Int, List<String>>()

    private fun join(parent: String, name: String) = when {
        parent.isEmpty() -> name
        name.isEmpty() -> parent
        else -> "$parent\\$name"
    }

    private fun foldersIn(parent: String): MutableList<String> =
        dirCache.getOrPut(parent.lowercase()) {
            val s = if (offline) null else smbProvider()
            s?.listDir(s.path(*parent.split('\\').toTypedArray()))
                ?.filter { it.isDirectory }?.map { it.name }?.toMutableList()
                ?: mutableListOf()
        }

    private fun findExisting(parent: String, name: String): String? =
        foldersIn(parent).firstOrNull { it.equals(name, ignoreCase = true) }

    /** Vorhandener Pfad unter der Basis (jedes Segment ohne Gross-/Kleinschreibung gesucht) in der vorhandenen Schreibweise, sonst null */
    private fun findExistingPath(relPath: String): String? {
        var cur = ""
        for (seg in relPath.split('\\')) {
            cur = join(cur, findExisting(cur, seg) ?: return null)
        }
        return cur
    }

    /**
     * Alle Ordner des Monats im Jahr (für die Duplikatsuche, vorlagenunabhängig, siehe [MonthFolderSearch.related]).
     * Pfade relativ zur Basis ("2026\06 - Ägypten"); gecacht, bis [folderCreated] etwas Neues meldet.
     */
    fun monthFolders(year: Int, month: Int): List<String> =
        monthCache.getOrPut(year * 100L + month) {
            val y = year.toString()
            MonthFolderSearch.related(month) { foldersIn(join(y, it)) }.map { join(y, it) }
        }

    /** Alle Ordner des Jahres für die Jahres-Codes ([MonthFolderSearch.yearRelated]), Pfade relativ zur Basis; gecacht */
    fun yearFolders(year: Int): List<String> =
        yearCache.getOrPut(year) { MonthFolderSearch.yearRelated(year) { foldersIn(it) } }

    /**
     * Andere Ordner, in denen die Datei schon liegen könnte (Duplikatsuche, Konzept -450 Punkt 6), ohne [target]:
     * Monats-Codes = Ordner desselben Monats, Jahres-Codes = Jahresvarianten, FLAT = keine.
     */
    fun siblingFolders(year: Int, month: Int, target: String, extraDepth: Int = 0, fullTarget: String = target): List<String> {
        val related = when (layout.decisionLevel) {
            FolderLayout.DecisionLevel.MONTH -> monthFolders(year, month)
            FolderLayout.DecisionLevel.YEAR -> yearFolders(year)
            FolderLayout.DecisionLevel.NONE -> emptyList()
        }
        if (extraDepth <= 0) return related.filter { !it.equals(target, ignoreCase = true) }
        // SYNC-20261125-583: mit Zusatzebenen zählen auch die Unterordner der Ordner (so tief wie Schalter aktiv sind), samt dem Ordner
        // der Struktur selbst (andere Quelle oder anderer Typ darunter); nur der volle Zielordner dieser Datei entfällt
        val out = LinkedHashMap<String, String>()
        fun add(p: String) { out.putIfAbsent(p.lowercase(), p) }
        fun expand(dir: String, depth: Int) {
            add(dir)
            if (depth <= 0) return
            for (sub in foldersIn(dir)) expand(join(dir, sub), depth - 1)
        }
        for (r in related) expand(r, extraDepth)
        if (layout.decisionLevel != FolderLayout.DecisionLevel.NONE) expand(target, extraDepth)
        return out.values.filter { !it.equals(fullTarget, ignoreCase = true) }
    }

    /**
     * Zusatzebenen unter dem Ordner der Struktur (SYNC-20261125-583), zuerst Quelle, dann Typ. Ein vorhandener Ordner mit anderer
     * Schreibweise (Gross-/Kleinschreibung, Typname einer anderen App-Sprache) wird weiterverwendet, sonst gilt [source] bzw.
     * der erste Name in [typeNames] (App-Sprache). Beide null = Ordner der Struktur unverändert.
     */
    fun withExtras(structure: String, source: String?, typeNames: List<String>?): String {
        var cur = structure
        if (source != null) cur = join(cur, findExisting(cur, source) ?: source)
        if (typeNames != null && typeNames.isNotEmpty()) {
            val existing = foldersIn(cur).firstOrNull { f -> typeNames.any { it.equals(f, ignoreCase = true) } }
            cur = join(cur, existing ?: typeNames.first())
        }
        return cur
    }

    /** Der Ordner (Pfad relativ zur Basis) gilt ab jetzt als vorhanden (wird vom Worker angelegt) */
    fun folderCreated(path: String) {
        var parent = ""
        var added = false
        for (seg in path.split('\\')) {
            if (seg.isEmpty()) continue
            val list = foldersIn(parent)
            if (list.none { it.equals(seg, ignoreCase = true) }) { list.add(seg); added = true }
            parent = join(parent, seg)
        }
        if (added) { monthCache.clear(); yearCache.clear() }
    }

    suspend fun resolve(year: Int, month: Int, countryKey: String?, countryName: String?): Resolution {
        // Codes ohne Land: Land immer ignorieren (Heimat und unbekannt sowieso ohne Land)
        val withCountry = layout.withCountry && countryKey != null && countryName != null
        val ck = if (withCountry) countryKey else null
        val cn = if (withCountry) countryName else null
        return when (layout.family) {
            FolderLayout.Family.MONTH -> resolveMonthFamily(year, month, ck, cn)
            FolderLayout.Family.YEAR -> resolveYearFamily(year, ck, cn)
            FolderLayout.Family.FLAT -> error("FLAT: Ziel aus dem Quellpfad (flatFolder), keine Zielbestimmung")
        }
    }

    // ---- Monats-Codes (V1-V3, MONTH_ONLY): unverändert, nur Basis-relativ ---------------------------
    private suspend fun resolveMonthFamily(year: Int, month: Int, ck: String?, cn: String?): Resolution {
        val y = year.toString()
        // V3: eine Gruppe je Monat (nicht je Land)
        val groupKey = FolderNames.groupKey(year, month, if (layout == FolderLayout.COUNTRY_SUBFOLDER) null else ck)
        // Gespeichert relativ zum Jahr (bestehende Zuordnungen bleiben gültig): höchstens 2 Segmente
        val monthRes: Resolution = mappingOf(y, groupKey) { it.size <= 2 } ?: when (layout) {
            FolderLayout.COUNTRY_FOLDER -> {
                val parent = if (ck != null && cn != null) countryFolderIn(y, ck, cn) else ""
                resolveMonthIn(y, parent, month, null, null, groupKey, suffix = false)
            }
            FolderLayout.COUNTRY_SUBFOLDER -> resolveMonthIn(y, "", month, null, null, groupKey, suffix = false)
            else -> resolveMonthIn(y, "", month, ck, cn, groupKey, suffix = true) // V1, MONTH_ONLY (ohne Land)
        }
        if (layout != FolderLayout.COUNTRY_SUBFOLDER || ck == null || cn == null || monthRes !is Resolution.Folder) return monthRes
        return Resolution.Folder(join(monthRes.path, countryFolderIn(monthRes.path, ck, cn)))
    }

    /** Schritte 2-4 für den Monatsordner im Ordner [root]\[parent]; [suffix] = V1 ("MM - Land"); Ask relativ zu [root] */
    private fun resolveMonthIn(
        root: String, parent: String, month: Int, countryKey: String?, countryName: String?, groupKey: String, suffix: Boolean,
    ): Resolution {
        val dir = join(root, parent)
        val default = FolderNames.defaultName(month, if (suffix) countryName else null)
        // 2. Standardname vorhanden
        findExisting(dir, default)?.let { return Resolution.Folder(join(dir, it)) }
        // 2b. Standardname in einer anderen Sprache (z. B. "06 - Ägypten" nach dem Wechsel auf Englisch, 0.8.0)
        if (suffix && countryKey != null && countryName != null) for (alt in namesOfCountry(countryKey)) {
            findExisting(dir, FolderNames.defaultName(month, alt))?.let { return Resolution.Folder(join(dir, it)) }
        }
        // 3. Umbenannte Ordner mit gleicher Monatszahl (V2/V3: alles ausser "MM" gilt als umbenannt)
        val generated = if (suffix) countryNames else emptySet()
        val candidates = foldersIn(dir).filter {
            FolderNames.monthOf(it) == month && !FolderNames.isGeneratedName(it, generated)
        }
        if (candidates.isNotEmpty()) {
            return Resolution.Ask(groupKey, join(parent, default), candidates.sorted().map { join(parent, it) })
        }
        // 4. Neu anlegen
        return Resolution.Folder(join(dir, default))
    }

    // ---- Jahres-Codes (Entscheid 4B) -------------------------------------------------------------
    private suspend fun resolveYearFamily(year: Int, ck: String?, cn: String?): Resolution {
        if (layout != FolderLayout.YEAR_COUNTRY_SUBFOLDER) {
            // YEAR_ONLY / YEAR_COUNTRY_SUFFIX: ein Ordner in der Basis, Gruppe Jahr + Land
            val groupKey = FolderNames.groupKey(year, 0, ck)
            return mappingOf("", groupKey) { it.size == 1 && FolderNames.yearOf(it[0]) == year }
                ?: resolveTop(year, ck, cn, groupKey)
        }
        // YEAR_COUNTRY_SUBFOLDER: zuerst der Jahresordner (Gruppe nur Jahr), danach der Länderunterordner
        val yearKey = FolderNames.groupKey(year, 0, null)
        val top = mappingOf("", yearKey) { it.size == 1 && FolderNames.yearOf(it[0]) == year }
            ?: resolveTop(year, null, null, yearKey)
        if (top !is Resolution.Folder || ck == null || cn == null) return top
        val groupKey = FolderNames.groupKey(year, 0, ck)
        return mappingOf("", groupKey) { it.size == 2 && FolderNames.yearOf(it[0]) == year }
            ?: resolveCountrySub(top.path, ck, cn, groupKey)
    }

    /** Oberster Ordner der Jahres-Codes: "2026" bzw. "2026 - Ägypten" (Standardname auch in anderer Sprache) */
    private fun resolveTop(year: Int, ck: String?, cn: String?, groupKey: String): Resolution {
        val default = FolderNames.defaultYearName(year, cn)
        findExisting("", default)?.let { return Resolution.Folder(it) }
        if (ck != null && cn != null) for (alt in namesOfCountry(ck)) {
            findExisting("", FolderNames.defaultYearName(year, alt))?.let { return Resolution.Folder(it) }
        }
        val candidates = foldersIn("").filter {
            FolderNames.yearOf(it) == year && !FolderNames.isGeneratedYearName(it, countryNames)
        }
        if (candidates.isNotEmpty()) return Resolution.Ask(groupKey, default, candidates.sorted())
        return Resolution.Folder(default)
    }

    /** Länderunterordner im Jahresordner [top]: Standardname (beliebige Sprache), sonst Rückfrage bei umbenannten Unterordnern */
    private fun resolveCountrySub(top: String, ck: String, cn: String, groupKey: String): Resolution {
        val own = FolderNames.sanitize(cn)
        findExisting(top, own)?.let { return Resolution.Folder(join(top, it)) }
        for (alt in namesOfCountry(ck)) findExisting(top, FolderNames.sanitize(alt))?.let { return Resolution.Folder(join(top, it)) }
        val candidates = foldersIn(top).filter { !FolderNames.isCountryName(it, countryNames) }
        if (candidates.isNotEmpty()) return Resolution.Ask(groupKey, join(top, own), candidates.sorted().map { join(top, it) })
        return Resolution.Folder(join(top, own))
    }

    // ---- gemeinsam ----------------------------------------------------------------------------
    /**
     * Schritt 1: gespeicherte Benutzer-Entscheidung, relativ zu [root] ("2026" für Monats-Codes, "" = Basis für
     * Jahres-Codes); null = keine (gültige) vorhanden. [valid] prüft die bereinigten Segmente (Segmentgrenze).
     */
    private suspend fun mappingOf(root: String, groupKey: String, valid: (List<String>) -> Boolean): Resolution.Folder? {
        val stored = mappings.mapping(profileId, groupKey) ?: return null
        // Pfad beim Lesen bereinigen (Sicherung/DB): kein "..", Segmentgrenze je Code; sonst Zuordnung ignorieren
        val safe = FolderNames.sanitizePath(stored.folderName)
        if (safe.isEmpty() || !valid(safe.split('\\'))) return null
        val m = if (safe == stored.folderName) stored else stored.copy(folderName = safe)
        val full = join(root, m.folderName)
        val existing = findExistingPath(full)
        if (existing != null) {
            if (!m.seen && !dryRun) mappings.upsertMapping(m.copy(seen = true))
            return Resolution.Folder(existing)
        }
        if (!m.seen || offline) {
            // Neu gewählter Name, existiert noch nicht -> wird angelegt
            if (!dryRun) mappings.upsertMapping(m.copy(seen = true))
            return Resolution.Folder(full)
        }
        // Ordner wurde seither umbenannt/gelöscht -> neu entscheiden
        if (!dryRun) mappings.deleteMapping(profileId, groupKey)
        return null
    }

    /** Länderordner im Ordner [parent] (relativ zur Basis): vorhandener Standardname in einer beliebigen App-Sprache, sonst der Name der App-Sprache */
    private fun countryFolderIn(parent: String, countryKey: String, countryName: String): String {
        val own = FolderNames.sanitize(countryName)
        findExisting(parent, own)?.let { return it }
        for (alt in namesOfCountry(countryKey)) findExisting(parent, FolderNames.sanitize(alt))?.let { return it }
        return own
    }

    companion object {
        /** Gespeicherte Zuordnung: relativer Pfad (Monats-Codes unter dem Jahr, Jahres-Codes unter der Basis), jedes Segment bereinigt */
        fun mapping(profileId: Long, groupKey: String, folder: String) =
            FolderMapping(profileId, groupKey, FolderNames.sanitizePath(folder).ifEmpty { "_" }, seen = false)

        /**
         * Anzahl Segmente einer Ordnerentscheidung je Vorlage: V2 mit Land = Länderordner + Monatsordner (2),
         * `YEAR_COUNTRY_SUBFOLDER` mit Land = Jahresordner + Länderordner (2), sonst ein Ordner (1; V3: Länderunterordner
         * kommt automatisch dazu).
         */
        fun decisionSegments(layout: FolderLayout, groupKey: String): Int {
            val country = FolderNames.countryOfGroupKey(groupKey) != null
            return if (country && (layout == FolderLayout.COUNTRY_FOLDER || layout == FolderLayout.YEAR_COUNTRY_SUBFOLDER)) 2 else 1
        }

        /**
         * FLAT (Konzept -450 Punkt 4): Zielordner = MediaStore-RELATIVE_PATH ab Speicherwurzel ("DCIM/Camera/" ->
         * "DCIM\Camera"), jedes Segment mit [FolderNames.sanitize]; "" = direkt in der Basis.
         */
        fun flatFolder(relativePath: String): String = FolderNames.sanitizePath(relativePath)
    }
}

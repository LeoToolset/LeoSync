package com.sync2pc.app.sync

/**
 * Zusatzebenen unter dem Ordner der Ordnerstruktur eines Fotoprofils (SYNC-20261125-583): zuerst der Quellordner, dann der Typ
 * («Fotos»/«Videos»). Reine Logik ohne Android und ohne Netzwerk. Mit beiden Schaltern aus ändert sich nichts.
 */
object ExtraFolders {
    /** Namen des Typordners in beiden App-Sprachen: ein vorhandener Ordner mit einem dieser Namen wird weiterverwendet (wie Länderordner, DEC-161) */
    val PHOTO_NAMES = listOf("Fotos", "Photos")
    val VIDEO_NAMES = listOf("Videos")

    /** Normalisierte Form eines Quellordners des Profils: Kleinbuchstaben, `/` als Trenner, mit abschliessendem `/` */
    private fun norm(folder: String) = folder.trim().replace('\\', '/').trim('/').lowercase() + "/"

    /**
     * Quellordner des Profils (`sourceFolders`), unter dem [relativePath] der Datei liegt: der längste passende (Unterordner einer Quelle
     * zählen zur Quelle). null = keiner passt.
     */
    fun sourceOf(relativePath: String, folders: List<String>): String? {
        val rp = relativePath.replace('\\', '/').lowercase().let { if (it.endsWith("/") || it.isEmpty()) it else "$it/" }
        return folders.filter { f -> val n = norm(f); n != "/" && rp.startsWith(n) }.maxByOrNull { norm(it).length }
    }

    /**
     * Anzeigenamen der Quellen: letztes Segment des Ordners (bereinigt). Haben zwei Quellen des Profils denselben Namen, wird der
     * übergeordnete Ordner angehängt («Media (WhatsApp)»); bleibt es gleich, werden die Namen nummeriert. Schlüssel = Eintrag aus [folders].
     */
    fun sourceNames(folders: List<String>): Map<String, String> {
        fun segs(f: String) = f.trim().replace('\\', '/').split('/').filter { it.isNotBlank() }
        val last = folders.associateWith { f -> FolderNames.sanitize(segs(f).lastOrNull() ?: f) }
        val result = LinkedHashMap<String, String>()
        val groups = last.entries.groupBy({ it.value.lowercase() }, { it.key })
        for ((f, name) in last) {
            val same = groups[name.lowercase()].orEmpty()
            if (same.size < 2) { result[f] = name; continue }
            val parent = segs(f).dropLast(1).lastOrNull()
            result[f] = if (parent != null) FolderNames.sanitize("$name ($parent)") else name
        }
        // Immer noch gleiche Namen (gleicher Elternname): nummerieren, damit zwei Quellen nie denselben Ordner teilen
        val seen = HashMap<String, Int>()
        for ((f, n) in result.entries.toList()) {
            val c = (seen[n.lowercase()] ?: 0) + 1
            seen[n.lowercase()] = c
            if (c > 1) result[f] = "$n $c"
        }
        return result
    }

    /** Alle Namen des Typordners: der Standardname der App-Sprache zuerst, dann die bekannten Schreibweisen */
    fun typeAliases(video: Boolean, defaultName: String): List<String> =
        (listOf(defaultName) + if (video) VIDEO_NAMES else PHOTO_NAMES).distinctBy { it.lowercase() }

    /**
     * Ob die Datei im Typordner «Videos» liegt: ein Video, das zu einem Bild gehört (Live-Foto, DEC-026), folgt dem Bild und liegt
     * im Typordner «Fotos».
     */
    fun isVideoFolder(isVideo: Boolean, hasImagePartner: Boolean): Boolean = isVideo && !hasImagePartner

    /** Pfad aus dem Ordner der Struktur und den (schon aufgelösten) Zusatzsegmenten; `\` als Trenner, leere Segmente entfallen */
    fun path(structure: String, vararg extras: String?): String =
        (listOf(structure) + extras.filterNotNull()).filter { it.isNotEmpty() }.joinToString("\\")

    /**
     * Pfad ohne die letzten [depth] Ordner vor dem Dateinamen (Zusatzebenen abziehen). null = der Pfad hat nicht genug Ebenen
     * (dann gilt «nicht gefunden»).
     */
    fun stripExtras(remotePath: String, depth: Int): String? {
        if (depth == 0) return remotePath
        val segs = remotePath.split('\\')
        if (segs.size < depth + 2) return null
        return (segs.dropLast(1 + depth) + segs.last()).joinToString("\\")
    }
}

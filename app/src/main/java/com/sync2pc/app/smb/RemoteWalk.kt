package com.sync2pc.app.smb

/**
 * Ein Unterordner der Freigabe darf nicht gelesen werden (SYNC-20261127-678). Der Lauf bricht weiterhin ab (ein
 * unlesbarer Ordner darf nie als leer gelten, sonst sähe sein Inhalt gelöscht aus); die Meldung nennt den Ordner.
 * [folder] = Pfad ab der Freigabe, mit «\» wie unter Windows (eindeutig auch, wenn ab einem Papierkorbordner gelesen wird).
 */
class SmbFolderDeniedException(val folder: String, cause: Throwable) : java.io.IOException(cause) {
    override val message: String
        get() = com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.err_friendly_access_folder, folder)

    /** Kennung für Verlauf/Anzeige (sprachunabhängig gespeichert) */
    fun toMsg(): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(com.sync2pc.app.R.string.err_friendly_access_folder, folder)
}

/**
 * Alle Dateien unterhalb von [basePath] (rekursiv), Schlüssel = relativer Pfad mit "/". [skipDir] erhält den relativen
 * Ordnerpfad und kann ganze Zweige auslassen; sie werden dann nie geöffnet. [listDir] erhält den Pfad der Freigabe.
 * Jeder Fehler bricht den Durchlauf ab (nie ein Teilergebnis).
 */
internal fun walkRemote(
    basePath: String,
    skipDir: (String) -> Boolean,
    listDir: (String) -> List<RemoteEntry>,
): Map<String, RemoteEntry> {
    val out = LinkedHashMap<String, RemoteEntry>()
    fun walk(rel: String) {
        val full = if (rel.isEmpty()) basePath else (if (basePath.isEmpty()) rel.replace('/', '\\') else basePath + "\\" + rel.replace('/', '\\'))
        val entries = try {
            listDir(full)
        } catch (e: Exception) {
            // Nur Unterordner: Ist der eingelesene Ordner selbst gesperrt, bleibt die allgemeine Meldung
            if (rel.isNotEmpty() && isAccessDenied(e)) throw SmbFolderDeniedException(full, e)
            throw e
        }
        for (e in entries) {
            val childRel = if (rel.isEmpty()) e.name else "$rel/${e.name}"
            if (e.isDirectory) { if (!skipDir(childRel)) walk(childRel) }
            else out[childRel] = e
        }
    }
    walk("")
    return out
}

private fun isAccessDenied(e: Throwable): Boolean =
    com.sync2pc.app.sync.friendlyErrorId(e) == com.sync2pc.app.R.string.err_friendly_access

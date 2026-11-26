package com.sync2pc.app.mirror

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.webkit.MimeTypeMap
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

data class LocalEntry(
    val docId: String,
    val name: String,
    val size: Long,
    val modified: Long,
    val isDir: Boolean,
)

/**
 * Zugriff auf einen vom Benutzer freigegebenen Handy-Ordner (Storage Access Framework).
 * Nötig für beliebige Dateitypen (PDF, Dokumente …), die der MediaStore ab Android 11 nicht liefert.
 * Pfade sind relativ zum freigegebenen Ordner, Trenner "/".
 */
class LocalTree(private val context: Context, val treeUri: Uri) : LocalFiles {
    private val resolver = context.contentResolver
    val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)

    /** relativer Ordnerpfad (Kleinbuchstaben) -> Dokument-ID (parallele Übertragungen -> threadsicher) */
    private val dirIds = java.util.concurrent.ConcurrentHashMap<String, String>().apply { put("", rootDocId) }

    companion object {
        const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

        /** Ist die dauerhafte Lese-/Schreibberechtigung für den Ordner noch vorhanden? */
        fun hasPermission(context: Context, uri: Uri): Boolean =
            context.contentResolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission && it.isWritePermission }

        /**
         * Anzeige: "primary:Documents/Scans" -> "Documents/Scans" (SD-Karte: "SD-Karte: …").
         * Über "Downloads" gewählte Ordner liefern "raw:/storage/emulated/0/Download/Test" -> "Download/Test".
         */
        fun label(uri: Uri): String = try {
            val id = DocumentsContract.getTreeDocumentId(uri)
            val vol = id.substringBefore(':')
            val path = id.substringAfter(':', "")
            when {
                vol == "primary" -> path.ifEmpty { com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.free_main_folder) }
                vol == "raw" || path.startsWith("/storage/") -> rawPathLabel(path)
                uri.authority == "com.android.providers.downloads.documents" -> "Download" + (if (path.isNotEmpty()) "/$path" else "")
                else -> com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_sd_card) + ": " + path.ifEmpty { com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.free_main_folder) }
            }
        } catch (e: Exception) { uri.toString() }

        /**
         * Wie [label], löst aber Ordner des Download-Anbieters mit Nummern-Kennung ("msf:12") über den Anzeigenamen auf
         * (SYNC-20261110-114 P3: sonst "Download/12" statt "Download/Testsync"). Fällt bei Fehlern auf [label] zurück.
         */
        fun label(context: Context, uri: Uri): String {
            try {
                if (uri.authority == "com.android.providers.downloads.documents") {
                    val id = DocumentsContract.getTreeDocumentId(uri)
                    if (!id.startsWith("raw:") && !id.startsWith("/storage/")) {
                        // -122 Punkt 3: ganzer Pfad (Download/Testsync/unter) über die Elternkette, sonst nur der Ordnername
                        downloadPathLabel(context, uri, id)?.let { return it }
                        // SYNC-20261111-176 R3: Kette nicht lieferbar -> vollständiger Pfad aus der MediaStore-Ablage (API 29+),
                        // sonst fehlen Zwischenordner («Download/unter» statt «Download/Testsync/unter»)
                        mediaStorePathLabel(context, id)?.let { return it }
                        val doc = DocumentsContract.buildDocumentUriUsingTree(uri, id)
                        context.contentResolver.query(
                            doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
                        )?.use { c ->
                            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() }?.let { return "Download/$it" }
                        }
                    }
                }
            } catch (e: Exception) { /* Anzeige-Fallback unten */ }
            // SYNC-20261111-239 Punkt 6: nie eine reine Kennung zeigen («Download/690»); Pfad des Profils wird nicht gespeichert
            if (uri.authority == "com.android.providers.downloads.documents") {
                val id = try { DocumentsContract.getTreeDocumentId(uri) } catch (e: Exception) { "" }
                if (id.isNotEmpty() && !id.startsWith("raw:") && !id.startsWith("/storage/"))
                    return com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_unknown_folder)
            }
            return label(uri)
        }

        /**
         * Pfad eines Download-Ordners mit Nummern-Kennung («msf:12», «msd:12») aus der MediaStore-Ablage: RELATIVE_PATH
         * («Download/Testsync/») plus Anzeigename. null = nicht ermittelbar (vor Android 10, Eintrag fehlt).
         */
        internal fun mediaStorePathLabel(context: Context, docId: String): String? = try {
            val num = docId.substringAfter(':', "").toLongOrNull()
            if (num == null || android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) null else {
                val base = if (docId.startsWith("msd:")) android.provider.MediaStore.Downloads.getContentUri("external")
                    else android.provider.MediaStore.Files.getContentUri("external")
                context.contentResolver.query(
                    android.content.ContentUris.withAppendedId(base, num),
                    arrayOf(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.provider.MediaStore.MediaColumns.DISPLAY_NAME),
                    null, null, null,
                )?.use { c ->
                    if (!c.moveToFirst()) null else {
                        val rel = c.getString(0)?.trim('/').orEmpty()
                        val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: return@use null
                        if (rel.isEmpty()) name else "$rel/$name"
                    }
                }?.takeIf { it.startsWith("Download") }
            }
        } catch (e: Exception) { null }

        /**
         * Pfad eines Ordners des Download-Anbieters von der Wurzel aus (ab Android 8 über `findDocumentPath`). Das erste Element der
         * Kette ist die Wurzel «Downloads» und entfällt. null = nicht ermittelbar (Anbieter liefert keine Kette, Name fehlt).
         */
        internal fun downloadPathLabel(context: Context, treeUri: Uri, docId: String): String? = try {
            val docUri = DocumentsContract.buildDocumentUri(treeUri.authority, docId)
            val ids = DocumentsContract.findDocumentPath(context.contentResolver, docUri)?.path
            if (ids == null || ids.size < 2) null else {
                val names = ids.drop(1).map { id ->
                    context.contentResolver.query(
                        DocumentsContract.buildDocumentUri(treeUri.authority, id),
                        arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null,
                    )?.use { c -> if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null } ?: return null
                }
                "Download/" + names.joinToString("/")
            }
        } catch (e: Exception) { null }

        /**
         * Kanonische Form eines Handy-Ordners für die Überschneidungsprüfung (SYNC-20261111-152): erst rein über den URI-Text
         * ([com.sync2pc.app.data.ProfileOverlap.canonicalTree]), sonst für Ordner des Download-Anbieters mit Nummern-Kennung
         * (`msd:12`) über die Elternkette ([downloadPathLabel], Wurzel «Download» = `primary:download`). null = nicht abbildbar
         * (dann gilt der Textvergleich der URI, es entsteht keine falsche Warnung). Greift auf den ContentResolver zu: nicht im UI-Thread.
         */
        fun canonical(context: Context, uriText: String): String? {
            com.sync2pc.app.data.ProfileOverlap.canonicalTree(uriText)?.let { return it }
            return try {
                val uri = Uri.parse(uriText)
                if (uri.authority != "com.android.providers.downloads.documents") return null
                val id = DocumentsContract.getTreeDocumentId(uri)
                if (id.startsWith("raw:") || id.startsWith("/storage/")) return null
                downloadPathLabel(context, uri, id)?.let { "primary:" + it.lowercase() }
            } catch (e: Exception) { null }
        }

        /** "/storage/emulated/0/Download/Test" -> "Download/Test","/storage/1234-ABCD/DCIM" -> "SD-Karte: DCIM" */
        fun rawPathLabel(path: String): String {
            val internal = Regex("""^/storage/emulated/\d+/?""")
            if (internal.containsMatchIn(path)) return path.replace(internal, "").trimEnd('/').ifEmpty { com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.free_main_folder) }
            val sd = Regex("""^/storage/[^/]+/?""")
            return com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_sd_card) + ": " + path.replace(sd, "").trimEnd('/').ifEmpty { com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.free_main_folder) }
        }

        /**
         * SYNC-20261115-419: Der ExternalStorageProvider meldet für ".trashed-<ts>-<name>" (Papierkorb der Galerie) als Anzeigenamen
         * nur "<name>", die Dokument-ID trägt den echten Dateinamen. Für diese Dateien den echten Namen verwenden, sonst greift
         * [FileFilter] (".trashed-*") nie. Andere Dateien und fremde Provider (undurchsichtige IDs) bleiben unverändert.
         */
        fun realName(docId: String?, displayName: String): String {
            val tail = docId?.substringAfterLast('/')?.substringAfterLast(':') ?: return displayName
            return if (tail.startsWith(".trashed-", ignoreCase = true) && tail != displayName) tail else displayName
        }

        /**
         * Freier Platz in Byte auf dem Laufwerk des Ordners [treeUri] (SYNC-20261120-508). null = nicht bestimmbar (anderer Anbieter,
         * Nummern-Kennung, Datenträger nicht eingehängt, Android 10 ohne Pfad des Wechseldatenträgers, jeder Fehler): der Aufrufer
         * setzt dann kein Budget an, es entscheidet der Schreibfehler der einzelnen Datei. Wirft nie. Nicht im UI-Thread nötig, aber
         * ein Dateisystemzugriff.
         */
        @Suppress("DEPRECATION")
        fun freeBytes(context: Context, treeUri: Uri): Long? = try {
            when (val t = TreeStorage.of(DocumentsContract.getTreeDocumentId(treeUri), treeUri.authority)) {
                TreeStorage.Target.Internal -> android.os.StatFs(android.os.Environment.getExternalStorageDirectory().path).availableBytes
                is TreeStorage.Target.Path -> android.os.StatFs(t.path).availableBytes
                is TreeStorage.Target.Volume ->
                    // StorageVolume.getDirectory() gibt es erst ab Android 11 (API 30); Android 10: kein Pfad -> kein Budget
                    if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) null
                    else {
                        val sm = context.getSystemService(android.os.storage.StorageManager::class.java)
                        val vol = sm?.storageVolumes?.firstOrNull {
                            TreeStorage.sameVolume(t.uuid, it.uuid) && it.state == android.os.Environment.MEDIA_MOUNTED
                        }
                        vol?.directory?.let { android.os.StatFs(it.path).availableBytes }
                    }
                TreeStorage.Target.Unknown -> null
            }
        } catch (e: Exception) { null }
    }

    private fun docUri(docId: String): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)

    private val projection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED,
    )

    /**
     * Inhalt eines Ordners. Liefert Android keine Antwort (Abfrage = null), ist das ein Fehler und nicht
     * "leer" – sonst sähe ein Lauf alle Dateien als gelöscht an (0.4.1).
     */
    fun children(docId: String): List<LocalEntry> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val out = ArrayList<LocalEntry>()
        val cursor = resolver.query(uri, projection, null, null, null)
            ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_unreadable))
        cursor.use { c ->
            while (c.moveToNext()) {
                val mime = c.getString(2) ?: ""
                out += LocalEntry(
                    docId = c.getString(0),
                    name = realName(c.getString(0), c.getString(1) ?: continue),
                    size = if (c.isNull(3)) 0 else c.getLong(3),
                    modified = if (c.isNull(4)) 0 else c.getLong(4),
                    isDir = mime == Document.MIME_TYPE_DIR,
                )
            }
        }
        return out
    }

    /**
     * Alle Dateien rekursiv, Schlüssel = relativer Pfad. [skipDir] lässt Zweige aus.
     * Liegengebliebene "<name>.leoold" bzw. "<name>.s2pold" (Abbruch beim Ersetzen, siehe [replaceWith]):
     * fehlt "<name>", ist sie die gültige Datei -> mit [recover] zurückbenennen; sonst ist sie überholt
     * -> mit [recover] und [trashDate] in den Papierkorb verschieben (R-I7, SYNC-20261122-554; nie endgültig löschen: sie kann die
     * einzige Kopie einer gültigen alten Version sein). Scheitert das Verschieben oder fehlt [trashDate], bleibt sie liegen
     * (Hinweis über [oldFileNotes]). Ohne [recover] (Simulation) wird nichts verändert.
     */
    fun listRecursive(skipDir: (String) -> Boolean = { false }, recover: Boolean = false, trashDate: String? = null): Map<String, LocalEntry> {
        val out = LinkedHashMap<String, LocalEntry>()
        val stamps = LinkedHashMap<String, Long>()
        oldFileNotes.clear()
        fun walk(rel: String, docId: String) {
            val all = children(docId)
            val names = all.filter { !it.isDir }.map { it.name.lowercase() }.toSet()
            for (e in all) {
                val childRel = if (rel.isEmpty()) e.name else "$rel/${e.name}"
                if (e.isDir) {
                    dirIds[childRel.lowercase()] = e.docId
                    if (!skipDir(childRel)) { stamps[e.docId] = e.modified; walk(childRel, e.docId) }
                } else if (HelperFiles.isOld(e.name) && !HelperFiles.isBareSuffix(e.name)) {
                    val base = HelperFiles.stripOld(e.name)
                    val baseRel = if (rel.isEmpty()) base else "$rel/$base"
                    when (OldFileRecovery.decide(base.lowercase() in names, recover)) {
                        OldFileRecovery.Action.TRASH_OLD -> if (trashDate != null) {
                            try {
                                oldFileNotes += OldFileNote(baseRel, moveToTrashNamed(baseRel, e, trashDate, base))
                            } catch (ex: Exception) {
                                oldFileNotes += OldFileNote(baseRel, null) // bleibt liegen, wird nie gelöscht
                            }
                        }
                        OldFileRecovery.Action.IGNORE -> {}
                        OldFileRecovery.Action.RENAME_BACK -> {
                            // zwei Hilfsdateien zum selben Namen (.leoold und .s2pold): scheitert das Umbenennen, bleibt die Datei liegen
                            try {
                                val id = rename(e.docId, base)
                                out[baseRel] = stat(id) ?: e.copy(docId = id, name = base)
                            } catch (ex: Exception) {
                                oldFileNotes += OldFileNote(baseRel, null)
                            }
                        }
                        OldFileRecovery.Action.LIST_AS_BASE -> out[baseRel] = e.copy(name = base)
                    }
                } else out[childRel] = e
            }
        }
        // Stempel der Wurzel VOR dem Einlesen, damit eine Änderung dazwischen nicht übersehen wird
        stamps[rootDocId] = try { stat(rootDocId)?.modified ?: 0L } catch (e: Exception) { 0L }
        walk("", rootDocId)
        listingStamps = stamps
        return out
    }

    /** Was [listRecursive] mit überholten alten Versionen getan hat (SYNC-20261122-554); der Aufrufer meldet es im Verlauf */
    class OldFileNote(val rel: String, val trashPath: String?)
    val oldFileNotes = ArrayList<OldFileNote>()

    /** Ordner-Stempel (ID -> letzte Änderung) beim letzten [listRecursive]; Grundlage von [FolderChange] (SYNC-20261111-213) */
    @Volatile var listingStamps: Map<String, Long> = emptyMap()
        private set

    /** Hat sich ein Ordner seit dem letzten Einlesen verändert? [ownWrites] siehe [FolderChange.changed]; Fehler = keine Aussage */
    fun changedSinceListing(ownWrites: Boolean): Boolean = try {
        FolderChange.changed(listingStamps, ownWrites) { id -> stat(id)?.takeIf { it.isDir }?.modified }
    } catch (e: Exception) { false }

    /** Datei unter einem relativen Pfad suchen (Gross-/Kleinschreibung egal), null = nicht vorhanden */
    override fun find(relPath: String): LocalEntry? {
        val parentRel = relPath.substringBeforeLast('/', "")
        val name = relPath.substringAfterLast('/')
        val parentId = findDir(parentRel) ?: return null
        return children(parentId).firstOrNull { !it.isDir && it.name.equals(name, ignoreCase = true) }
    }

    /** Dokument-ID eines Ordners (ohne ihn anzulegen), null = nicht vorhanden */
    fun findDir(relDir: String): String? {
        if (relDir.isEmpty()) return rootDocId
        dirIds[relDir.lowercase()]?.let { return it }
        var id = rootDocId
        for (part in relDir.split('/')) {
            id = children(id).firstOrNull { it.isDir && it.name.equals(part, ignoreCase = true) }?.docId ?: return null
        }
        dirIds[relDir.lowercase()] = id
        return id
    }

    /**
     * Vollständiger Inhalts-Hash für den Ordner-Vergleich (siehe [com.sync2pc.app.sync.PartialHash.comparison]):
     * ganze Datei, auch über 32 MB. [check] bricht per Exception ab, [onBytes] meldet den Fortschritt.
     */
    fun contentHash(docId: String, size: Long, check: () -> Unit = {}, onBytes: (Long) -> Unit = {}): String =
        (openInput(docId) as ParcelFileDescriptor.AutoCloseInputStream).use { ins ->
            com.sync2pc.app.sync.PartialHash.comparison(size, { off, len ->
                val bb = java.nio.ByteBuffer.allocate(len)
                var pos = off
                while (bb.hasRemaining()) {
                    val n = ins.channel.read(bb, pos)
                    if (n < 0) break
                    pos += n
                }
                if (bb.position() == len) bb.array() else bb.array().copyOf(bb.position())
            }, check, onBytes)
        }

    override fun stat(docId: String): LocalEntry? =
        resolver.query(docUri(docId), projection, null, null, null)?.use { c ->
            if (!c.moveToFirst()) null
            else LocalEntry(
                c.getString(0), c.getString(1) ?: "",
                if (c.isNull(3)) 0 else c.getLong(3),
                if (c.isNull(4)) 0 else c.getLong(4),
                c.getString(2) == Document.MIME_TYPE_DIR,
            )
        }

    /**
     * Ordner (inkl. Zwischenebenen) anlegen, liefert die Dokument-ID.
     * Synchronized: Legen zwei Übertragungen gleichzeitig denselben Ordner an, entstünde sonst "Ordner (1)".
     */
    @Synchronized
    fun ensureDir(relDir: String): String {
        if (relDir.isEmpty()) return rootDocId
        dirIds[relDir.lowercase()]?.let { return it }
        val parentRel = relDir.substringBeforeLast('/', "")
        val name = relDir.substringAfterLast('/')
        val parentId = ensureDir(parentRel)
        val existing = children(parentId).firstOrNull { it.isDir && it.name.equals(name, ignoreCase = true) }
        val id = existing?.docId ?: dirByPath(parentId, name) ?: run {
            val uri = DocumentsContract.createDocument(resolver, docUri(parentId), Document.MIME_TYPE_DIR, name)
                ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_mkdir, relDir))
            // Der Anbieter darf den Namen eigenmächtig ändern («Ordner (1)»), wenn es ihn schon gibt, er aber nicht aufgelistet
            // wurde (SYNC-20261115-374): das Duplikat entfernen (nur wenn leer) und melden, nie ein «(N)»-Ordner behalten
            val actual = try { stat(DocumentsContract.getDocumentId(uri))?.name } catch (e: Exception) { null }
            if (ProviderNames.renamed(name, actual)) {
                try { if (rawChildCount(DocumentsContract.getDocumentId(uri)) == 0) DocumentsContract.deleteDocument(resolver, uri) } catch (ignored: Exception) {}
                throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_name_taken, relDir))
            }
            DocumentsContract.getDocumentId(uri)
        }
        dirIds[relDir.lowercase()] = id
        return id
    }

    /**
     * Ordner direkt über seine Dokument-ID suchen, wenn der Anbieter pfadbasierte IDs hat (`primary:`, `raw:`) und die
     * Auflistung ihn nicht zeigt (SYNC-20261115-374). null = keine pfadbasierte ID oder kein solcher Ordner.
     */
    private fun dirByPath(parentId: String, name: String): String? {
        val id = ProviderNames.childIdByPath(parentId, name) ?: return null
        return try { stat(id)?.takeIf { it.isDir && it.name.equals(name, ignoreCase = true) }?.docId } catch (e: Exception) { null }
    }

    fun openInput(docId: String, offset: Long = 0): InputStream {
        val pfd = resolver.openFileDescriptor(docUri(docId), "r") ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_read))
        val ins = ParcelFileDescriptor.AutoCloseInputStream(pfd)
        if (offset > 0) ins.channel.position(offset)
        return ins
    }

    /** Liest Bytes an einer Position (für den Teil-Hash) */
    fun readAt(docId: String, offset: Long, length: Int): ByteArray =
        (openInput(docId) as ParcelFileDescriptor.AutoCloseInputStream).use { ins ->
            val bb = java.nio.ByteBuffer.allocate(length)
            var pos = offset
            while (bb.hasRemaining()) {
                val n = ins.channel.read(bb, pos)
                if (n < 0) break
                pos += n
            }
            if (bb.position() == length) bb.array() else bb.array().copyOf(bb.position())
        }

    /**
     * Schreibt eine Datei sicher: zuerst "<name>.s2ptmp", dann Ersetzen der alten Datei und Umbenennen.
     * [write] erhält den Ausgabestrom. Liefert die Dokument-ID der fertigen Datei.
     */
    fun writeFile(relPath: String, write: (OutputStream) -> Unit): String {
        val parentRel = relPath.substringBeforeLast('/', "")
        val name = relPath.substringAfterLast('/')
        val parentId = ensureDir(parentRel)
        val siblings = children(parentId)
        siblings.firstOrNull { !it.isDir && it.name == name + TEMP }?.let { delete(it.docId) }
        val tmpUri = DocumentsContract.createDocument(resolver, docUri(parentId), "application/octet-stream", name + TEMP)
            ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_create, relPath))
        try {
            (resolver.openOutputStream(tmpUri, "w") ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_write))).use(write)
        } catch (e: Exception) {
            try { DocumentsContract.deleteDocument(resolver, tmpUri) } catch (ignored: Exception) {}
            throw e
        }
        return replaceWith(tmpUri, siblings, name, relPath)
    }

    /**
     * Ersetzt "<name>" durch die fertige Temp-Datei, ohne dass die alte Version vorher verloren geht (0.4.1):
     * alte Datei -> "<name>.s2pold", Temp -> "<name>", erst danach "<name>.s2pold" löschen.
     * Scheitert das Umbenennen der Temp-Datei, wird die alte Version zurückbenannt. Bricht die App mittendrin ab,
     * räumt der nächste Lauf auf ([listRecursive] mit recover = true).
     */
    private fun replaceWith(tmpUri: Uri, siblings: List<LocalEntry>, name: String, relPath: String): String {
        val old = siblings.firstOrNull { !it.isDir && it.name.equals(name, ignoreCase = true) }
        var backupId: String? = null
        if (old != null) {
            // Eine noch liegende alte Version (Aufräumen am Laufanfang scheiterte) nie löschen: in den Papierkorb; gelingt das nicht,
            // wird nicht ersetzt (SYNC-20261122-554, Ausnahme wirft)
            siblings.firstOrNull { !it.isDir && it.name.equals(name + OLD, ignoreCase = true) }?.let {
                moveToTrashNamed(relPath, it, java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.GERMANY).format(java.util.Date()), name)
            }
            backupId = rename(old.docId, name + OLD)
        }
        val finalUri = try {
            DocumentsContract.renameDocument(resolver, tmpUri, name)
                ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_rename, relPath))
        } catch (e: Exception) {
            // Alte Version wiederherstellen; die Temp-Datei bleibt liegen (wird nie synchronisiert)
            backupId?.let { try { rename(it, name) } catch (ignored: Exception) {} }
            throw e
        }
        // Der Anbieter darf den Namen eigenmächtig ändern («name (1).ext»), wenn es ihn auf dem Datenträger schon gibt, er
        // aber nicht aufgelistet wurde (z. B. nicht im MediaStore indiziert). Dieses Duplikat würde beim nächsten Lauf
        // hochgeladen: eigene frische Kopie entfernen, alte Version zurück, Fehler melden (SYNC-20261111-203).
        val actual = try {
            resolver.query(finalUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) { null }
        if (ProviderNames.renamed(name, actual)) {
            try { DocumentsContract.deleteDocument(resolver, finalUri) } catch (ignored: Exception) {}
            backupId?.let { try { rename(it, name) } catch (ignored: Exception) {} }
            throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_name_taken, relPath))
        }
        backupId?.let { try { delete(it) } catch (ignored: Exception) {} }
        return DocumentsContract.getDocumentId(finalUri)
    }

    /**
     * Wie [writeFile], aber ein abgebrochener Download wird fortgesetzt (SYNC-20261114-333): Eine vorhandene "<name>.s2ptmp"
     * wird nur weitergeschrieben, wenn [mayResume] es für ihre Grösse erlaubt (gespeicherte Identität der PC-Datei, kein
     * Uhrenvergleich). [onFresh] läuft vor jedem Neubeginn (Identität der PC-Datei speichern), [verify] auf der fertigen
     * Temp-Datei vor dem Umbenennen (Teil-Hash gegen die PC-Datei; false = verwerfen). [write] erhält den Ausgabestrom und die
     * Startposition. Liefert Dokument-ID der fertigen Datei und die Startposition (0 = neu). Die Temp-Datei bleibt bei einem
     * Abbruch liegen (wird nie synchronisiert, siehe FileFilter).
     * [expectedLocal] = die Handy-Datei beim Einlesen (null = es gab keine, auch nach dem eigenen Papierkorb-Verschieben). Ist sie
     * kurz vor dem Ersetzen (Liste neu gelesen) nicht mehr so -> [ChangedDuringRunException], Temp-Datei bleibt liegen.
     */
    fun writeFileResumable(
        relPath: String, expectedSize: Long,
        expectedLocal: LocalEntry?,
        mayResume: (tmpSize: Long) -> Boolean,
        onFresh: () -> Unit,
        verify: ((tmpDocId: String, resumed: Boolean) -> Boolean)?,
        write: (OutputStream, Long) -> Unit,
    ): Pair<String, Long> {
        val parentRel = relPath.substringBeforeLast('/', "")
        val name = relPath.substringAfterLast('/')
        val parentId = ensureDir(parentRel)
        val siblings = children(parentId)
        fun existing(list: List<LocalEntry>) = list.firstOrNull { !it.isDir && it.name.equals(name, ignoreCase = true) }
        fun targetOk(list: List<LocalEntry>): Boolean =
            TransferIntegrity.targetUnchanged(expectedLocal?.let { TransferIntegrity.stampOf(it) }, existing(list)?.let { TransferIntegrity.stampOf(it) })
        if (!targetOk(siblings)) throw ChangedDuringRunException()
        var offset = 0L
        var tmpUri: Uri? = null
        val tmp = siblings.firstOrNull { !it.isDir && it.name == name + TEMP }
        if (tmp != null) {
            if (mayResume(tmp.size)) {
                offset = tmp.size
                tmpUri = docUri(tmp.docId)
            } else {
                delete(tmp.docId)
            }
        }
        var out: OutputStream? = null
        if (tmpUri != null) {
            // "wa" = anhängen; unterstützt der Anbieter das nicht, neu beginnen
            out = try { resolver.openOutputStream(tmpUri, "wa") } catch (e: Exception) { null }
            if (out == null) { try { DocumentsContract.deleteDocument(resolver, tmpUri) } catch (ignored: Exception) {}; tmpUri = null; offset = 0 }
        }
        if (tmpUri == null) {
            // Identität der PC-Datei dauerhaft merken, BEVOR die Temp-Datei entsteht (sonst gäbe es eine Temp-Datei ohne Eintrag)
            onFresh()
            tmpUri = DocumentsContract.createDocument(resolver, docUri(parentId), "application/octet-stream", name + TEMP)
                ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_create, relPath))
            out = resolver.openOutputStream(tmpUri, "w") ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_write))
        }
        val uri = tmpUri
        try {
            out!!.use { write(it, offset) }
        } catch (e: com.sync2pc.app.smb.DownloadSizeException) {
            // Grösse stimmt nicht (Datei geändert, kein Fortschritt): Temp-Datei verwerfen, nächstes Mal neu (wie der Grössencheck unten)
            try { DocumentsContract.deleteDocument(resolver, uri) } catch (ignored: Exception) {}
            throw e
        }
        // Grösse prüfen: Hat der Anbieter "anhängen" ignoriert, stimmt sie nicht -> verwerfen, nächstes Mal neu
        val tmpId = DocumentsContract.getDocumentId(uri)
        val written = stat(tmpId)?.size ?: -1
        if (written != expectedSize) {
            try { DocumentsContract.deleteDocument(resolver, uri) } catch (ignored: Exception) {}
            throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_size, written, expectedSize))
        }
        // Teil-Hash der Temp-Datei gegen die PC-Datei, vor dem Ersetzen (R-T1/R-T2): Mischdatei oder beschädigte Übertragung
        if (verify != null && !verify(tmpId, offset > 0)) {
            try { DocumentsContract.deleteDocument(resolver, uri) } catch (ignored: Exception) {}
            throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.smb_err_resume))
        }
        // Liste unmittelbar vor dem Ersetzen neu lesen: die Handy-Datei darf sich seit dem Einlesen nicht geändert haben (R-I5)
        val fresh = children(parentId)
        if (!targetOk(fresh)) throw ChangedDuringRunException()
        return replaceWith(uri, fresh, name, relPath) to offset
    }
    fun rename(docId: String, newName: String): String {
        val uri = DocumentsContract.renameDocument(resolver, docUri(docId), newName)
            ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_rename_short))
        return DocumentsContract.getDocumentId(uri)
    }

    fun delete(docId: String) {
        DocumentsContract.deleteDocument(resolver, docUri(docId))
    }

    /**
     * Benennt eine Datei oder einen Ordner um und/oder verschiebt ihn nach [toRel] (SYNC-20261114-340), **nie durch Kopieren**.
     * null = der Anbieter kann es nicht; dann ist alles wie vorher (eine schon erfolgte Umbenennung wird zurückgenommen).
     * Liefert die neue Dokument-ID.
     */
    fun relocate(fromRel: String, docId: String, toRel: String): String? {
        val oldName = fromRel.substringAfterLast('/')
        val newName = toRel.substringAfterLast('/')
        val sourceParent = ensureDir(fromRel.substringBeforeLast('/', ""))
        val targetParent = ensureDir(toRel.substringBeforeLast('/', ""))
        var id = docId
        if (oldName != newName) id = renameOrNull(id, newName) ?: return null
        if (sourceParent != targetParent) {
            val moved = moveOrNull(id, sourceParent, targetParent)
            if (moved == null) {
                if (oldName != newName) try { renameOrNull(id, oldName) } catch (ignored: Exception) {}
                return null
            }
            id = moved
        }
        return id
    }

    /**
     * Wie [rename], liefert aber null statt einer Ausnahme, wenn der Anbieter nicht umbenennen kann (nur für die
     * [TrashMigration]: dort heisst "geht nicht" = nichts tun, Altname bleibt lesbar).
     */
    fun renameOrNull(docId: String, newName: String): String? = try {
        DocumentsContract.renameDocument(resolver, docUri(docId), newName)?.let { DocumentsContract.getDocumentId(it) }
    } catch (e: UnsupportedOperationException) { null }

    /**
     * Verschiebt ein Dokument von einem Ordner in einen anderen, **ohne Rückfall auf Kopieren und Löschen**; null, wenn der
     * Anbieter nicht verschieben kann (nur für die [TrashMigration]).
     */
    fun moveOrNull(docId: String, fromParentId: String, toParentId: String): String? = try {
        DocumentsContract.moveDocument(resolver, docUri(docId), docUri(fromParentId), docUri(toParentId))
            ?.let { DocumentsContract.getDocumentId(it) }
    } catch (e: UnsupportedOperationException) { null }

    /**
     * Verschiebt eine Datei in "<Ordner>/@LeoSync-Bin/<Datum>/<relPath>". Gibt es den Namen dort schon,
     * bekommt sie die Uhrzeit angehängt ("a (14-32-05).txt", 0.7.0). Liefert den Pfad im Papierkorb.
     */
    override fun moveToTrash(relPath: String, entry: LocalEntry, dateFolder: String): String =
        moveToTrashNamed(relPath, entry, dateFolder, entry.name)

    /**
     * Wie [moveToTrash], aber die Datei bekommt im Papierkorb den Namen [wantedName] (bei Kollision mit Uhrzeit), auch wenn sie
     * jetzt anders heisst: so landet eine liegengebliebene "<name>.leoold" unter ihrem Basisnamen im Papierkorb.
     */
    private fun moveToTrashNamed(relPath: String, entry: LocalEntry, dateFolder: String, wantedName: String): String {
        val parentRel = relPath.substringBeforeLast('/', "")
        val sourceParent = ensureDir(parentRel)
        // `.nomedia` vor der ersten Datei im Papierkorb (nie ein Fehler, höchstens kein Marker)
        ensureTrashNoMedia(create = true)
        val trashDir = listOf(MirrorEngine.TRASH_DIR, dateFolder, parentRel).filter { it.isNotEmpty() }.joinToString("/")
        val targetParent = ensureDir(trashDir)
        val existing = children(targetParent).map { it.name.lowercase() }.toSet()
        val name = TrashIndex.uniqueTrashName(wantedName, TrashIndex.timeNow()) { it.lowercase() in existing }
        var docId = entry.docId
        // Gewünschter Name = jetziger Name: wie bisher am Quellort umbenennen (Kollision im Papierkorb). Anderer Name (alte Version
        // "<name>.leoold" unter ihrem Basisnamen): erst verschieben, dann im Papierkorb umbenennen, denn am Quellort gibt es den
        // Basisnamen schon.
        val renamedHere = name != entry.name && wantedName == entry.name
        if (renamedHere) docId = rename(docId, name)
        var shownName = name
        try {
            val moved = DocumentsContract.moveDocument(resolver, docUri(docId), docUri(sourceParent), docUri(targetParent))
                ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_move))
            if (wantedName != entry.name) {
                // Misslingt das Umbenennen, liegt die Datei unter ihrem alten Namen im Papierkorb (nie verloren, aber in der
                // Papierkorb-Ansicht verborgen wegen der Endung): der gemeldete Pfad nennt den wirklichen Namen
                try { rename(DocumentsContract.getDocumentId(moved), name) } catch (ignored: Exception) { shownName = entry.name }
            }
        } catch (e: Exception) {
            // Anbieter kann nicht verschieben -> kopieren + löschen. Das Original wird erst gelöscht, wenn die Kopie existiert und
            // genau so gross ist (R-I7, -333); sonst Kopie entfernen und die Umbenennung am Quellort zurücknehmen.
            val target = "$trashDir/$name"
            try {
                copyChecked(target, docId, entry.size)
            } catch (copyError: Exception) {
                if (renamedHere) try { rename(docId, entry.name) } catch (ignored: Exception) {}
                throw copyError
            }
            delete(docId)
        }
        return "$trashDir/$shownName"
    }

    /**
     * Kopiert [sourceDocId] nach [toRel] und prüft die Kopie (R-I7, -333): sie muss existieren und genau [expectedSize] Byte haben.
     * Sonst wird die Kopie entfernt und eine Ausnahme geworfen; das Original bleibt unberührt. Liefert die Dokument-ID der Kopie.
     */
    private fun copyChecked(toRel: String, sourceDocId: String, expectedSize: Long): String {
        val id = writeFile(toRel) { out -> openInput(sourceDocId).use { it.copyTo(out, 1 shl 16) } }
        val size = try { stat(id)?.size } catch (e: Exception) { null }
        if (!TransferIntegrity.copyIsComplete(size, expectedSize)) {
            try { delete(id) } catch (ignored: Exception) {}
            throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_size, size ?: -1L, expectedSize))
        }
        return id
    }

    private val noMediaDone = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Legt im Handy-Papierkorb `@LeoSync-Bin` die Marker-Datei `.nomedia` (0 Byte) an, damit die Galerie die Papierkorb-Bilder
     * nicht zeigt (SYNC-20261112-249). Höchstens einmal je [LocalTree] (= je Lauf). [create]: den Papierkorb-Ordner anlegen, falls
     * er fehlt (vor dem ersten Verschieben); sonst nur, wenn er existiert (Reparatur älterer Papierkörbe). Nicht bei Ordnern des
     * Download-Anbieters ([TrashNoMedia.applies]). **Wirft nie** (Anbieter lehnt ab, Cloud-/SD-Anbieter): kein Fehler des Laufs.
     */
    @Synchronized
    fun ensureTrashNoMedia(create: Boolean) {
        if (noMediaDone.get() || !TrashNoMedia.applies(rootDocId)) return
        try {
            val trashId = if (create) ensureDir(MirrorEngine.TRASH_DIR) else findDir(MirrorEngine.TRASH_DIR) ?: return
            if (children(trashId).any { TrashNoMedia.isMarker(it.name) }) { noMediaDone.set(true); return }
            val uri = DocumentsContract.createDocument(resolver, docUri(trashId), "application/octet-stream", MirrorEngine.NOMEDIA)
            if (uri != null) {
                // Hat der Anbieter den Namen geändert («.nomedia (1)», «.nomedia.bin»): wieder entfernen, kein Marker
                val actual = try { stat(DocumentsContract.getDocumentId(uri))?.name } catch (e: Exception) { null }
                if (actual != null && !TrashNoMedia.isMarker(actual)) {
                    try { DocumentsContract.deleteDocument(resolver, uri) } catch (ignored: Exception) {}
                } else scanTrashForGallery()
            }
            noMediaDone.set(true)
        } catch (e: Exception) {
            noMediaDone.set(true) // nur ein Versuch je Lauf
            android.util.Log.i("LocalTree", "Papierkorb: .nomedia nicht angelegt: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Nach dem (nachträglichen) Anlegen der `.nomedia` den Papierkorb gezielt scannen lassen: Android 10 behielt bereits
     * indexierte Papierkorb-Bilder im MediaStore, bis das System neu scannte (SYNC-20261112-283). Nur für den internen
     * Speicher («primary:»); sonst gibt es keinen Dateipfad. Nie ein Fehler, höchstens bleiben die Bilder bis zum Systemscan sichtbar.
     */
    private fun scanTrashForGallery() {
        try {
            if (!rootDocId.startsWith("primary:")) return
            @Suppress("DEPRECATION")
            val base = android.os.Environment.getExternalStorageDirectory().path
            val sub = rootDocId.substringAfter(':').trim('/')
            val dir = listOf(base, sub, MirrorEngine.TRASH_DIR).filter { it.isNotEmpty() }.joinToString("/")
            android.media.MediaScannerConnection.scanFile(context, arrayOf("$dir/${MirrorEngine.NOMEDIA}", dir), null, null)
        } catch (e: Exception) {
            android.util.Log.i("LocalTree", "Papierkorb: Galerie-Scan nicht ausgelöst: ${e.javaClass.simpleName}")
        }
    }

    /** Löscht die Marker-Datei `.nomedia` direkt im Ordner [rel], falls vorhanden (nur für die [TrashMigration]) */
    fun deleteNoMedia(rel: String) {
        val id = findDir(rel) ?: return
        children(id).firstOrNull { !it.isDir && TrashNoMedia.isMarker(it.name) }?.let { delete(it.docId) }
    }

    /** Alle Dateien im Papierkorb (neuer und alter Name) als Einträge für die Wiederherstellung (0.5.0) */
    fun listTrash(): List<TrashEntry> {
        val out = ArrayList<TrashEntry>()
        fun walk(rel: String, docId: String) {
            val all = children(docId)
            val names = all.filter { !it.isDir }.map { it.name.lowercase() }.toSet()
            for (e in all) {
                val r = "$rel/${e.name}"
                if (e.isDir) walk(r, e.docId)
                else if (!HelperFiles.isTemp(e.name) && !HelperFiles.isOld(e.name))
                    TrashIndex.entry(Side.LOCAL, r, e.size, e.modified, names)?.let { out += it }
            }
        }
        children(rootDocId).filter {
            it.isDir && MirrorEngine.isTrashDir(it.name)
        }.forEach { walk(it.name, it.docId) }
        return out
    }

    /**
     * Verschiebt eine Datei von [fromRel] nach [toRel] (Wiederherstellen aus dem Papierkorb, 0.5.0) und benennt sie
     * dabei um. Kann der Anbieter nicht verschieben: kopieren + löschen. Liefert die Dokument-ID am neuen Ort.
     */
    override fun moveFile(fromRel: String, entry: LocalEntry, toRel: String): String {
        val sourceParent = ensureDir(fromRel.substringBeforeLast('/', ""))
        val targetParent = ensureDir(toRel.substringBeforeLast('/', ""))
        val name = toRel.substringAfterLast('/')
        val moved = try {
            DocumentsContract.moveDocument(resolver, docUri(entry.docId), docUri(sourceParent), docUri(targetParent))
                ?.let { DocumentsContract.getDocumentId(it) }
        } catch (e: Exception) { null }
        if (moved == null) {
            val id = copyChecked(toRel, entry.docId, entry.size)
            delete(entry.docId)
            return id
        }
        return if (entry.name != name) rename(moved, name) else moved
    }

    /**
     * Vorgemerktes "Papierkorb leeren" im Lauf (0.6.0): Datumsordner löschen, die [rule] trifft; ALL löscht die ganzen
     * Papierkorb-Ordner (samt `.nomedia`, die vor dem nächsten Verschieben neu angelegt wird). Das «Aufräumen» der Papierkorb-Ansicht
     * ([TrashCleaner]) löscht dagegen nur Datumsordner und Dateien über [deleteTrashDir]/[deleteTrashFile]: der Papierkorb-Ordner
     * bleibt mit seiner `.nomedia` bestehen. Liefert die Anzahl gelöschter Ordner.
     */
    fun purgeTrash(rule: PurgeRule, keep: Set<String> = emptySet()): Int {
        var n = 0
        val trashDirs = children(rootDocId).filter {
            it.isDir && MirrorEngine.isTrashDir(it.name)
        }
        for (t in trashDirs) {
            val keepHere = keep.filter { it.startsWith(t.name.lowercase() + "/") }
            if (rule.mode == PurgeRule.Mode.ALL && keepHere.isEmpty()) {
                delete(t.docId); n++
                // Ordner samt `.nomedia` weg: das nächste Verschieben im selben Lauf legt beides neu an (SYNC-20261112-249)
                if (t.name.equals(MirrorEngine.TRASH_DIR, ignoreCase = true)) noMediaDone.set(false)
            }
            else for (d in children(t.docId)) {
                if (!d.isDir || !rule.matches(d.name)) continue
                val prefix = "${t.name}/${d.name}/".lowercase()
                // Vorgemerkte Wiederherstellungen darin (0.7.0) -> nur die übrigen Dateien löschen
                if (keepHere.none { it.startsWith(prefix) }) { delete(d.docId); n++ }
                else n += deleteExcept(d.docId, "${t.name}/${d.name}", keep)
            }
            forgetDirs(t.name)
        }
        return n
    }

    /** Alle Dateien unterhalb löschen ausser [keep] (Pfade in Kleinbuchstaben). Liefert die Anzahl gelöschter Dateien */
    private fun deleteExcept(docId: String, rel: String, keep: Set<String>): Int {
        var n = 0
        for (e in children(docId)) {
            val r = "$rel/${e.name}"
            if (e.isDir) n += deleteExcept(e.docId, r, keep)
            else if (r.lowercase() !in keep) { delete(e.docId); n++ }
        }
        return n
    }

    /** Einen ganzen Datumsordner im Papierkorb ("<Papierkorb>/<Datum>") löschen (0.11.10). false = nicht vorhanden */
    fun deleteTrashDir(relDir: String): Boolean {
        if (relDir.isEmpty()) return false
        forgetDirs(relDir)
        val id = findDir(relDir) ?: return false
        delete(id)
        forgetDirs(relDir)
        return true
    }

    /** Eine einzelne Datei im Papierkorb endgültig löschen. false = nicht (mehr) vorhanden */
    /**
     * Nur lesend: Dokument-Adresse und MIME-Typ einer Datei im Papierkorb zum Öffnen mit einer anderen App
     * (SYNC-20261112-292). Ändert nichts; null = Datei nicht (mehr) vorhanden. Typ aus der Endung, sonst allgemein.
     */
    fun trashFileForOpen(trashPath: String): Pair<Uri, String>? {
        val e = find(trashPath) ?: return null
        val ext = e.name.substringAfterLast('.', "").lowercase()
        val mime = if (ext.isEmpty()) null else MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        return DocumentsContract.buildDocumentUriUsingTree(treeUri, e.docId) to (mime ?: "*/*")
    }

    fun deleteTrashFile(trashPath: String): Boolean {
        val e = find(trashPath) ?: return false
        delete(e.docId)
        return true
    }

    /**
     * Anzahl aller Einträge eines Ordners, auch solcher ohne Anzeigenamen (die [children] überspringt). Nur für die
     * Leer-Prüfung vor dem Löschen (0.11.9): Antwortet Android nicht, ist das ein Fehler und nicht "leer".
     */
    private fun rawChildCount(docId: String): Int {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val cursor = resolver.query(uri, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?: throw IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_unreadable))
        return cursor.use { it.count }
    }

    /**
     * Ordner löschen, aber nur wenn er tatsächlich leer ist (0.11.8). Unmittelbar vorher neu einlesen, da
     * "deleteDocument" auf Ordnern bei vielen Anbietern rekursiv löscht. Das Profil-Wurzel ("") wird nie gelöscht.
     * false = nicht vorhanden oder nicht leer.
     */
    fun deleteDirIfEmpty(relDir: String): Boolean {
        if (relDir.isEmpty()) return false
        forgetDirs(relDir) // keine veraltete Kennung verwenden
        val id = findDir(relDir) ?: return false
        if (rawChildCount(id) != 0) return false
        delete(id)
        forgetDirs(relDir)
        return true
    }

    /** Gemerkte Ordner-IDs unterhalb von [relDir] verwerfen (nach dem Löschen sonst veraltet) */
    internal fun forgetDirs(relDir: String) {
        val k = relDir.lowercase()
        dirIds.keys.removeIf { it == k || it.startsWith("$k/") }
    }

    private val TEMP = com.sync2pc.app.smb.SmbSession.TEMP_SUFFIX
    private val OLD = OLD_SUFFIX
}

/** Reine Regeln zu Namen und IDs des Dokumentanbieters (SYNC-20261115-374, JVM-getestet) */
object ProviderNames {
    /** Hat der Anbieter den verlangten Namen geändert («name (1).ext»)? Unbekannter Name = nein */
    fun renamed(requested: String, actual: String?): Boolean = actual != null && !actual.equals(requested, ignoreCase = true)

    /**
     * Dokument-ID eines Kindes bei pfadbasierten IDs (`primary:Download/A` -> `primary:Download/A/name`, `raw:/…`); null bei
     * Nummern-IDs (`msd:12`, `msf:12`), die keinen Pfad enthalten.
     */
    fun childIdByPath(parentId: String, name: String): String? {
        val colon = parentId.indexOf(':')
        if (colon <= 0 || name.isEmpty()) return null
        val rest = parentId.substring(colon + 1)
        if (rest.isNotEmpty() && rest.all { it.isDigit() }) return null
        return if (rest.isEmpty() || parentId.endsWith("/")) parentId + name else "$parentId/$name"
    }
}

/**
 * Laufwerk eines gewählten Handy-Ordners (SYNC-20261120-508), reine Zuordnung aus der Ordnerkennung
 * (`DocumentsContract.getTreeDocumentId`) und der Anbieter-Adresse; JVM-getestet. Grundlage des Speicherbudgets im Ordner-Sync:
 * der freie Platz wird auf dem Laufwerk gemessen, auf dem der Ordner liegt.
 */
object TreeStorage {
    /** Anbieter für `primary:` und Wechseldatenträger (`XXXX-XXXX:`) */
    const val EXTERNAL_STORAGE_AUTHORITY = "com.android.externalstorage.documents"

    sealed class Target {
        /** Interner Speicher (wie bisher `Environment.getExternalStorageDirectory`) */
        object Internal : Target()
        /** Wechseldatenträger mit dieser Datenträger-Kennung (z. B. «1234-ABCD») */
        data class Volume(val uuid: String) : Target()
        /** Direkter Dateipfad (`raw:/storage/…`) */
        data class Path(val path: String) : Target()
        /** Nicht bestimmbar (anderer Anbieter, Nummern-Kennung, unbekanntes Präfix): kein Budget */
        object Unknown : Target()
    }

    /** Anbieter-Kennungen, die keine Datenträger-Kennung sind */
    private val NOT_A_VOLUME = setOf("primary", "home", "raw", "msf", "msd", "image", "video", "audio", "document")

    fun of(treeDocId: String?, authority: String?): Target {
        val id = treeDocId?.trim().orEmpty()
        if (id.isEmpty()) return Target.Unknown
        // Direkter Pfad: «raw:/storage/…» (Download-Anbieter) oder ein blosser «/storage/…»
        val rawPath = when {
            id.startsWith("raw:") -> id.removePrefix("raw:")
            id.startsWith("/") -> id
            else -> null
        }
        if (rawPath != null) {
            if (!rawPath.startsWith("/")) return Target.Unknown
            val p = rawPath.trimEnd('/').ifEmpty { return Target.Unknown }
            // Interner Speicher: gleiche Messung wie bisher
            if (Regex("""^/storage/emulated/\d+(/.*)?$""").matches(p) || p == "/sdcard" || p.startsWith("/sdcard/")) return Target.Internal
            return Target.Path(p)
        }
        // Alle übrigen Kennungen nur beim Anbieter für den externen Speicher auswerten
        if (authority != EXTERNAL_STORAGE_AUTHORITY) return Target.Unknown
        val colon = id.indexOf(':')
        if (colon <= 0) return Target.Unknown
        val vol = id.substring(0, colon)
        return when {
            vol == "primary" -> Target.Internal
            vol.lowercase() in NOT_A_VOLUME -> Target.Unknown
            vol.all { it.isDigit() } -> Target.Unknown
            else -> Target.Volume(vol)
        }
    }

    /** Gehört der Datenträger mit [volumeUuid] (null beim internen Speicher) zur Kennung [treeUuid] des Ordners? Gross-/Kleinschreibung egal */
    fun sameVolume(treeUuid: String, volumeUuid: String?): Boolean =
        volumeUuid != null && treeUuid.isNotEmpty() && volumeUuid.equals(treeUuid, ignoreCase = true)
}

/** Alte Version während des Ersetzens auf dem Handy (0.4.1), wird nie synchronisiert; seit SYNC-20261122-559 ".leoold" */
const val OLD_SUFFIX = ".leoold"

/** Alte Endung der alten Version (vorher ".s2pold"): wird nie mehr vergeben, aber dauerhaft erkannt */
const val LEGACY_OLD_SUFFIX = ".s2pold"

/**
 * Wiederanlauf nach Abbruch beim Ersetzen (P5, SYNC-20261111-207): Was geschieht mit einer liegengebliebenen "<name>.leoold"
 * (oder alt "<name>.s2pold")? Existiert "<name>", ist die alte Version überholt: sie kommt in den Papierkorb, wird nie endgültig
 * gelöscht (R-I7, SYNC-20261122-554); fehlt "<name>", ist sie die gültige Datei (zurückbenennen).
 * Ohne [recover] (Simulation) wird nichts verändert; eine verwaiste alte Version zählt dann unter ihrem Namen.
 */
object OldFileRecovery {
    enum class Action { TRASH_OLD, IGNORE, RENAME_BACK, LIST_AS_BASE }

    fun decide(baseExists: Boolean, recover: Boolean): Action = when {
        baseExists -> if (recover) Action.TRASH_OLD else Action.IGNORE
        else -> if (recover) Action.RENAME_BACK else Action.LIST_AS_BASE
    }
}

/** Zieldatei wurde seit dem Einlesen geändert bzw. ist neu entstanden -> nicht überschreiben (0.4.1) */
class ChangedDuringRunException : IOException(com.sync2pc.app.l10n.str(com.sync2pc.app.R.string.tree_err_changed))

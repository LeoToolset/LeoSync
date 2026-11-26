package com.sync2pc.app.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    /** z. B. "DCIM/Camera/" (immer mit abschliessendem /) */
    val relativePath: String,
    val size: Long,
    val dateModifiedSec: Long,
    val dateAddedSec: Long,
    val isVideo: Boolean,
    val mime: String?,
    /**
     * Zusatz im Schlüssel, wenn mehrere Dateien desselben Scans Ordner und Namen teilen (SYNC-20261125-576, [MediaScanner.disambiguate]);
     * leer = Schlüssel wie bisher. Steht vor der Endung, damit die Dateityp-Erkennung am Schlüssel unverändert bleibt.
     */
    val keyTag: String = "",
) {
    val sourceKey: String get() = MediaKeys.keyOf(relativePath, displayName, keyTag)
    val baseName: String get() = displayName.substringBeforeLast('.')
}

/** Reine Schlüsselbildung des Sync-Stands für Fotos (ohne Android testbar, SYNC-20261125-576) */
object MediaKeys {
    /** Schlüssel = Ordner + Name; ein Zusatz [tag] steht vor der Endung (Dateityp-Erkennung am Schlüssel bleibt gleich) */
    fun keyOf(relativePath: String, displayName: String, tag: String): String {
        if (tag.isEmpty()) return relativePath + displayName
        val dot = displayName.lastIndexOf('.')
        return if (dot < 0) relativePath + displayName + tag
        else relativePath + displayName.substring(0, dot) + tag + displayName.substring(dot)
    }

    /** Zusätze je ID für Dateien, deren [Ordner+Name] mehrfach vorkommt; die kleinste ID je Gruppe behält den Schlüssel (kein Eintrag) */
    fun tagsFor(entries: List<Pair<Long, String>>): Map<Long, String> {
        val groups = entries.groupBy({ it.second }, { it.first })
        if (groups.size == entries.size) return emptyMap()
        val out = HashMap<Long, String>()
        for (ids in groups.values) if (ids.size > 1) ids.sorted().drop(1).forEach { out[it] = "~$it" }
        return out
    }
}

/** Liest Fotos/Videos über den MediaStore (schnell, keine Dateisystem-Traversierung). */
object MediaScanner {
    private const val TYPE_IMAGE = MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE
    private const val TYPE_VIDEO = MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO

    private val filesUri: Uri get() = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

    private fun escapeLike(s: String) =
        s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private fun typeSelection(images: Boolean, videos: Boolean): String? {
        val types = buildList { if (images) add(TYPE_IMAGE); if (videos) add(TYPE_VIDEO) }
        if (types.isEmpty()) return null
        return "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (${types.joinToString(",")})"
    }

    fun scan(
        context: Context,
        folders: List<String>,
        includeSubfolders: Boolean,
        images: Boolean,
        videos: Boolean,
    ): List<MediaItem> {
        if (folders.isEmpty()) return emptyList()
        val typeSel = typeSelection(images, videos) ?: return emptyList()
        val args = ArrayList<String>()
        val folderSel = folders.joinToString(" OR ", "(", ")") { f ->
            val norm = if (f.endsWith("/")) f else "$f/"
            if (includeSubfolders) {
                args += escapeLike(norm) + "%"
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? ESCAPE '\\'"
            } else {
                args += norm
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
            }
        }
        // IS_TRASHED gibt es erst ab Android 11 (API 30); minSdk ist 29
        val trashedSel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            " AND ${MediaStore.MediaColumns.IS_TRASHED} = 0" else ""
        val selection = "$typeSel AND $folderSel AND ${MediaStore.MediaColumns.IS_PENDING} = 0$trashedSel"
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.VOLUME_NAME,
        )
        val result = ArrayList<MediaItem>()
        context.contentResolver.query(
            filesUri, projection, selection, args.toTypedArray(),
            "${MediaStore.MediaColumns.DATE_ADDED} ASC"
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val iType = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val iPath = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
            val iSize = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val iMod = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            val iAdd = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val iMime = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
            val iVol = c.getColumnIndexOrThrow(MediaStore.MediaColumns.VOLUME_NAME)
            while (c.moveToNext()) {
                val name = c.getString(iName) ?: continue
                val size = c.getLong(iSize)
                if (size <= 0) continue
                // Dateien im Papierkorb (@LeoSync-Bin usw.) an beliebiger Stelle des Pfads nie sichern (SYNC-20261112-249)
                if (com.sync2pc.app.mirror.MirrorEngine.isInTrash(c.getString(iPath) ?: "")) continue
                val id = c.getLong(iId)
                val isVideo = c.getInt(iType) == TYPE_VIDEO
                val volume = c.getString(iVol) ?: MediaStore.VOLUME_EXTERNAL_PRIMARY
                val base = if (isVideo) MediaStore.Video.Media.getContentUri(volume)
                else MediaStore.Images.Media.getContentUri(volume)
                result += MediaItem(
                    id = id,
                    uri = ContentUris.withAppendedId(base, id),
                    displayName = name,
                    relativePath = c.getString(iPath) ?: "",
                    size = size,
                    dateModifiedSec = c.getLong(iMod),
                    dateAddedSec = c.getLong(iAdd),
                    isVideo = isVideo,
                    mime = c.getString(iMime),
                )
            }
        }
        return disambiguate(result)
    }

    /**
     * SYNC-20261125-576: Der Sync-Stand ist nach [MediaItem.sourceKey] (Ordner + Name) geschlüsselt. Teilen zwei Dateien eines Scans beide
     * (z. B. zwei Einträge desselben WhatsApp-Namens, die der MediaStore getrennt führt), überschrieben sie sich gegenseitig im Stand:
     * die eine galt bei jedem Lauf als «neu» und wurde nie als gesichert geführt. Die Datei mit der kleinsten ID behält den bisherigen
     * Schlüssel (bestehender Stand bleibt gültig), jede weitere bekommt einen eigenen, stabilen Zusatz aus ihrer ID. Ohne Kollision
     * bleibt alles unverändert (Reihenfolge und Schlüssel).
     */
    fun disambiguate(items: List<MediaItem>): List<MediaItem> {
        val tags = MediaKeys.tagsFor(items.map { it.id to it.relativePath + it.displayName })
        if (tags.isEmpty()) return items
        return items.map { i -> tags[i.id]?.let { i.copy(keyTag = it) } ?: i }
    }

    /** Wurden seit dem Zeitpunkt (Sekunden) neue Fotos/Videos hinzugefügt? */
    fun hasAddedSince(context: Context, sinceSec: Long): Boolean =
        context.contentResolver.query(
            filesUri, arrayOf(MediaStore.Files.FileColumns._ID),
            "${typeSelection(true, true)} AND ${MediaStore.MediaColumns.DATE_ADDED} > ?",
            arrayOf(sinceSec.toString()), null
        )?.use { it.count > 0 } ?: false
}

package com.sync2pc.app.ui

/**
 * Beispielpfade der Karte «Ordnerstruktur» mit den Zusatzebenen (SYNC-20261126-589 C2). Reine Textlogik: die Ebenen (Quelle, dann Typ)
 * kommen wie beim echten Anlegen vor den Dateinamen. Ohne Zusatzebenen bleibt der Beispieltext unverändert.
 */
internal object LayoutExample {
    private const val VIDEO_FILE = "VID_1.mp4"

    /** Fügt [source] und [type] (null = Ebene fehlt) vor dem Dateinamen von [example] ein */
    fun withExtras(example: String, source: String?, type: String?): String {
        val extras = listOfNotNull(source, type)
        val cut = example.lastIndexOf('\\')
        if (extras.isEmpty() || cut < 0) return example
        return example.substring(0, cut + 1) + extras.joinToString("") { "$it\\" } + example.substring(cut + 1)
    }

    /** Zeilen des Beispiels; bei Typ-Trennung ([videos] gesetzt) folgt eine zweite Zeile mit dem Video: «…\Camera\Videos\VID_1.mp4» */
    fun lines(example: String, source: String?, photos: String?, videos: String?): List<String> {
        val first = withExtras(example, source, photos)
        if (videos == null) return listOf(first)
        return listOf(first, "…\\" + (listOfNotNull(source, videos) + VIDEO_FILE).joinToString("\\"))
    }
}

package com.sync2pc.app.sync

import com.sync2pc.app.smb.RemoteEntry
import com.sync2pc.app.smb.RemoteFiles

/**
 * Wahl des Zielnamens einer Fotodatei (aus [SyncEngine] herausgelöst, damit sie ohne Gerät prüfbar ist, SYNC-20261127-656):
 * Liegt dieselbe Datei schon dort, oder unter welchem freien Namen wird sie hochgeladen? Liest nur; Reservieren, Anlegen
 * und die Sperre über parallele Übertragungen bleiben beim Aufrufer.
 */
internal object TargetNameChoice {

    /** [presentPath] gesetzt: dieselbe Datei liegt schon dort; sonst ist [candidate] der freie Zielname im Zielordner */
    class Choice(val presentPath: String?, val candidate: String)

    /**
     * [listing] liefert die Dateien eines Ordners (Schlüssel = Name in Kleinbuchstaben), [isReserved] fragt, ob ein anderer
     * Auftrag des Laufs den Namen (Kleinbuchstaben) im Zielordner schon belegt hat, [localHash] ist der Teil-Hash der
     * Handy-Datei (wird nur bei gleicher Grösse gebraucht).
     */
    fun choose(
        remote: RemoteFiles, folderPath: String, siblingPaths: Sequence<String>, name: String, size: Long,
        listing: (String) -> Map<String, RemoteEntry>, isReserved: (String) -> Boolean, localHash: () -> String,
    ): Choice {
        val own = listing(folderPath)
        var n = 1
        var c = name
        while (true) {
            val key = c.lowercase()
            if (!isReserved(key)) {
                val e = own[key] ?: break
                val path = if (folderPath.isEmpty()) e.name else "$folderPath\\${e.name}"
                if (e.size == size && remote.partialHash(path, e.size) == localHash()) return Choice(path, c)
            }
            n++
            c = FolderNames.conflictName(name, n)
        }
        // Duplikatsuche in den anderen Ordnern desselben Monats bzw. Jahres (z. B. von Hand von "10" nach
        // "10 - Ägypten" verschoben): gleicher Name (auch bild_2 …), gleiche Grösse, gleiche Prüfsumme; FLAT: keine
        for (sibling in siblingPaths) {
            for (e in listing(sibling).values) {
                if (e.size != size || !FolderNames.sameBaseName(e.name, name)) continue
                if (remote.partialHash("$sibling\\${e.name}", e.size) == localHash()) return Choice("$sibling\\${e.name}", c)
            }
        }
        return Choice(null, c)
    }
}

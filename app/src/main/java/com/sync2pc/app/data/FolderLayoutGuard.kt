package com.sync2pc.app.data

/**
 * Regel für die Ordnerstruktur eines Profils (SYNC-20261109-083), als reine Logik ohne Datenbank (per Unit-Test prüfbar).
 * Die DAO ([SyncDao.updateProfile]) wendet sie innerhalb einer Transaktion an.
 */
object FolderLayoutGuard {
    /**
     * Zu schreibende Zeile: Ist die Struktur gesperrt ([locked] = Profil hat Sync-Stand), kommt sie immer aus [stored].
     * Sonst wird der neue Code übernommen, ein unbekannter Code wird auf einen gültigen normalisiert
     * (nie ein ungültiger Wert in der DB).
     */
    fun apply(incoming: Profile, stored: Profile, locked: Boolean): Profile {
        val layout = if (locked) stored.layout() else incoming.layout()
        // SYNC-20261125-583: die Zusatzschalter sind wie die Struktur gesperrt; «Struktur beibehalten» kennt sie nicht (immer aus)
        val flat = layout == FolderLayout.FLAT
        val byType = !flat && (if (locked) stored.splitByType else incoming.splitByType)
        val bySource = !flat && (if (locked) stored.splitBySource else incoming.splitBySource)
        return if (incoming.folderLayout == layout.code && incoming.splitByType == byType && incoming.splitBySource == bySource) incoming
        else incoming.copy(folderLayout = layout.code, splitByType = byType, splitBySource = bySource)
    }

    /** Wechselt die Vorlage gegenüber der gespeicherten Zeile? (dann gehören offene Ordner-Rückfragen zur alten Vorlage) */
    fun changed(toWrite: Profile, stored: Profile): Boolean = toWrite.layout() != stored.layout() ||
        toWrite.splitByType != stored.splitByType || toWrite.splitBySource != stored.splitBySource
}

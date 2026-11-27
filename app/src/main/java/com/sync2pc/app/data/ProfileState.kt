package com.sync2pc.app.data

import android.content.Context

/**
 * Schlüsselabgrenzung der profilbezogenen Merker in gemeinsam genutzten SharedPreferences (SYNC-20261120-475); rein, ohne
 * Android (getestet in ProfileKeysTest). Der Vergleich ist exakt: Der Trenner ("|" bzw. "_") gehört zum Präfix, damit Profil 1
 * nie Einträge von Profil 12 trifft.
 */
object ProfileKeys {
    /** `download_identity` und `upload_identity`: "<id>|<Pfad klein>" (siehe TransferIntegrity.identityKey) */
    fun identityPrefix(profileId: Long): String = "$profileId|"

    /** `mirror_hints`: "renameOff|<id>|<Baum-URI>" und "zerotime|<id>|<Baum-URI>" */
    fun hintPrefixes(profileId: Long): List<String> = listOf("renameOff|$profileId|", "zerotime|$profileId|")

    /** `trashname` (PcTrashNameMemory): ganzer Schlüssel "pc_rejects_<id>" */
    fun trashNameKey(profileId: Long): String = "pc_rejects_$profileId"

    fun ownedIdentityKeys(all: Collection<String>, profileId: Long): List<String> {
        val p = identityPrefix(profileId)
        return all.filter { it.startsWith(p) }
    }

    fun ownedHintKeys(all: Collection<String>, profileId: Long): List<String> {
        val ps = hintPrefixes(profileId)
        return all.filter { k -> ps.any { k.startsWith(it) } }
    }
}

/**
 * Zentrale Bereinigung ALLER profilbezogenen Merker ausserhalb der Datenbank (SYNC-20261120-475, Teil 1a). Profil löschen
 * ([com.sync2pc.app.ui.PendingProfileDelete]) und Import «Ersetzen» ([com.sync2pc.app.backup.BackupManager]) rufen nur noch
 * diese Funktion auf, damit keine zweite Liste gepflegt werden muss. Reihenfolge bleibt: erst die DB-Zeilen (beim Aufrufer),
 * dann die Merker. Jeder Schritt ist einzeln abgesichert: ein Fehler bei einem Merker verhindert die übrigen nicht.
 */
object ProfileState {
    fun forgetAll(ctx: Context, profileId: Long) {
        val steps: List<() -> Unit> = listOf(
            { com.sync2pc.app.mirror.GuardStore(ctx).forget(profileId) },
            { com.sync2pc.app.sync.ProblemStore(ctx).clear(profileId) },
            { com.sync2pc.app.sync.LastSyncStore(ctx).forget(profileId) }, // «Zuletzt gesichert» (SYNC-20261126-618)
            { com.sync2pc.app.smb.EncryptionAuto.forget(ctx, profileId) }, // ruft SigningStatus.forget
            { com.sync2pc.app.smb.EncryptionStatus.forget(profileId) },
            { com.sync2pc.app.sync.KnownNetStore.forget(ctx, profileId) },
            { com.sync2pc.app.mirror.PurgeStore(ctx).forget(profileId) },
            { com.sync2pc.app.mirror.RestoreFailures(ctx).forget(profileId) },
            { com.sync2pc.app.mirror.DownloadIdentities(ctx).removeAll(profileId) },
            { com.sync2pc.app.mirror.UploadIdentities(ctx).removeAll(profileId) },
            { removeKeys(ctx, "mirror_hints") { ProfileKeys.ownedHintKeys(it, profileId) } },
            { com.sync2pc.app.mirror.PcTrashNameMemory(ctx).forget(profileId) },
        )
        for (step in steps) {
            try { step() } catch (e: Exception) { android.util.Log.w("ProfileState", "Merker nicht entfernt", e) }
        }
    }

    private fun removeKeys(ctx: Context, prefsName: String, select: (Collection<String>) -> List<String>) {
        val prefs = ctx.applicationContext.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val keys = select(prefs.all.keys)
        if (keys.isEmpty()) return
        val ed = prefs.edit()
        keys.forEach { ed.remove(it) }
        ed.commit()
    }
}

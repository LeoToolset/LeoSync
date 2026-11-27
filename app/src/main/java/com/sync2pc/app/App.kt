package com.sync2pc.app

import android.app.Application
import android.content.res.Configuration
import com.sync2pc.app.diag.CrashReporter
import com.sync2pc.app.l10n.Texts
import com.sync2pc.app.sync.Notifications
import com.sync2pc.app.sync.SyncScheduler
import kotlinx.coroutines.launch

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Als Erstes, damit auch Abstürze beim Start festgehalten werden
        CrashReporter.install(this)
        // Vor allem anderen, das Einstellungen schreibt (erkennt so Neuinstallationen)
        com.sync2pc.app.data.GlobalSettings(this).applyInstallDefaults()
        Texts.init(this)
        com.sync2pc.app.ui.ColorModeState.load(this)
        com.sync2pc.app.smb.EncryptionStatus.init(this)
        com.sync2pc.app.smb.SigningStatus.init(this)
        // PC-Kennung: SmbSession liest/lernt den aktuellen DB-Stand (SYNC-20261109-047); Room öffnet die DB erst beim ersten Zugriff
        com.sync2pc.app.smb.SmbSession.pcStore =
            com.sync2pc.app.smb.RoomPcStore(com.sync2pc.app.data.AppDatabase.get(this).dao()) { n -> com.sync2pc.app.smb.PcRenewNote.record(this, n) }
        // Pause nach einer Fehlanmeldung (SYNC-20261120-517): zentral vor dem Senden der Zugangsdaten
        com.sync2pc.app.smb.SmbSession.loginPause = com.sync2pc.app.sync.LoginPause(com.sync2pc.app.sync.PrefsLoginPauseKv(this))
        Notifications.createChannels(this)
        clearLegacyWifiNames()
        seedLastSync()
        SyncScheduler.setupAll(this)
    }

    /** «Letzte Synchronisierung» einmalig aus vorhandenen Läufen übernehmen (SYNC-20261126-618), vor «Verlauf leeren» und Bereinigung */
    private fun seedLastSync() {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                com.sync2pc.app.sync.LastSyncStore.seedFromRuns(this@App, com.sync2pc.app.data.AppDatabase.get(this@App).dao())
            } catch (e: Exception) {
                android.util.Log.w("App", "Letzte Synchronisierung nicht übernommen, nächster Start versucht es erneut", e)
            }
        }
    }

    /** Altfeld WLAN-Namen (seit 0.19.0 ohne Funktion) einmalig leeren (SYNC-20261120-503); der Merker wird erst nach Erfolg gesetzt */
    private fun clearLegacyWifiNames() {
        val gs = com.sync2pc.app.data.GlobalSettings(this)
        if (gs.wifiSsidsCleared) return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            try {
                com.sync2pc.app.data.AppDatabase.get(this@App).dao().clearWifiSsids()
                gs.wifiSsidsCleared = true
            } catch (e: Exception) {
                android.util.Log.w("App", "WLAN-Namen nicht geleert, nächster Start versucht es erneut", e)
            }
        }
    }

    /** Sprachwechsel (System oder App-Sprache ab Android 13): Texte und Kanalnamen neu laden */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Texts.init(this)
        Notifications.createChannels(this)
    }
}

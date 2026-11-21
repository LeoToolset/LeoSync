package com.sync2pc.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.sync2pc.app.sync.MediaAccess
import com.sync2pc.app.sync.MediaAccessLevel

/**
 * Welche Berechtigungen gerade gebraucht werden (0.11.0: erst bei Bedarf fragen).
 * [media] = Fotos-Profil, [base] = Benachrichtigungen + Akku (sobald es Profile gibt).
 * Seit 0.19.0 (SYNC-20261115-351) keine Standort-Berechtigung mehr: die PC-Erkennung braucht keinen WLAN-Namen.
 * Standort in Fotos (ACCESS_MEDIA_LOCATION) gehört nicht zur Einrichtungskarte, er wird erst bei der Wahl der Länderordner erfragt (SYNC-20261115-354).
 */
data class PermNeeds(val media: Boolean, val base: Boolean) {
    companion object {
        val ALL = PermNeeds(media = true, base = true)
        fun of(profiles: List<com.sync2pc.app.data.Profile>) = PermNeeds(
            media = profiles.any { it.type() == com.sync2pc.app.data.ProfileType.PHOTOS },
            base = profiles.isNotEmpty(),
        )
    }
}

/** Fehlt etwas, das [needs] verlangt? */
fun PermStatus.missing(needs: PermNeeds): Boolean =
    (needs.media && !media) ||
        (needs.base && !notifications)

/**
 * Akku-Tipp (SYNC-20261115-382): nur ein Hinweis, keine Pflicht. Die rote Karte «Einrichtung unvollständig» erscheint nur bei
 * fehlenden Pflichtpunkten (Medien, Benachrichtigungen); die fehlende Akku-Ausnahme zeigt die neutrale Tipp-Karte, bis der Benutzer
 * sie mit «Nicht jetzt» zurückstellt (dauerhaft je Installation, kein Zeitablauf). Ist die Ausnahme gesetzt, wird der Merker
 * gelöscht, damit die Karte bei erneutem Fehlen wieder erscheint.
 */
object BatteryTip {
    private const val PREFS = "battery_tip"
    private const val KEY = "skipped"
    /** SYNC-20261116-434: Zeitpunkt der ersten Zurückstellung, des letzten Laufs ohne Vordergrund, endgültige Zurückstellung */
    private const val KEY_SKIPPED_AT = "skippedAt"
    private const val KEY_NO_FG_AT = "noForegroundAt"
    private const val KEY_FINAL = "finalSkipped"

    /**
     * Reine Entscheidung (getestet in BatteryTipTest): Tipp-Karte zeigen? Nie zurückgestellt: ja. Zurückgestellt: nur einmal erneut,
     * wenn danach ein Lauf ohne Vordergrund erkannt wurde ([eventAfterSkip]); nach der zweiten Zurückstellung ([finalSkipped]) nie mehr.
     */
    fun shouldShow(
        needsBase: Boolean, batteryUnrestricted: Boolean, skipped: Boolean,
        eventAfterSkip: Boolean = false, finalSkipped: Boolean = false,
    ): Boolean = needsBase && !batteryUnrestricted && (!skipped || (eventAfterSkip && !finalSkipped))

    /** Standby-Bucket «ausgenommen» (STANDBY_BUCKET_EXEMPT, nicht öffentlich): das System behandelt die App wie freigestellt */
    const val BUCKET_EXEMPT = 5

    /**
     * SYNC-20261121-545: Gilt die Akku-Einstellung als erledigt? Die Standardabfrage ([ignoring], isIgnoringBatteryOptimizations) kennt
     * die eigene Akkuverwaltung mancher Hersteller (z. B. OnePlus «Hintergrundaktivität erlauben») nicht; zusätzlich zählt der Bucket
     * «ausgenommen» ([bucket], null = unbekannt) und die ehrliche Bestätigung des Benutzers ([confirmed], «Habe ich eingestellt»).
     */
    fun effective(ignoring: Boolean, bucket: Int?, confirmed: Boolean): Boolean = ignoring || bucket == BUCKET_EXEMPT || confirmed

    /** Lauf ohne Vordergrund nach der ersten Zurückstellung? (Zeitstempel; 0 = nie) */
    fun eventAfterSkip(skippedAt: Long, noForegroundAt: Long): Boolean = skippedAt > 0 && noForegroundAt > skippedAt

    /**
     * SYNC-20261116-445: Öffnet den Ort der Akku-Einstellung von LeoSync. Zuerst die App-Info (führt auf allen Handys, auch mit
     * eigener Akkuverwaltung der Hersteller, zur App-Akkuseite; keine Berechtigung nötig, Play-konform). Rückfall auf die allgemeine
     * Liste der Akkuoptimierung; nie ein Absturz. Gemeinsam für Tipp-Karte, Tipp-Seite und Einstellungen.
     */
    fun openSettings(ctx: Context) {
        try {
            ctx.startActivity(
                android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            try {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (ignored: Exception) {}
        }
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun skipped(ctx: Context): Boolean = try { prefs(ctx).getBoolean(KEY, false) } catch (e: Exception) { false }

    private fun eventAfterSkip(ctx: Context): Boolean = try {
        eventAfterSkip(prefs(ctx).getLong(KEY_SKIPPED_AT, 0), prefs(ctx).getLong(KEY_NO_FG_AT, 0))
    } catch (e: Exception) { false }

    /** «Nicht jetzt»: das erste Mal zurückstellen, bei der einmaligen Wiederholung (nach einem Lauf ohne Vordergrund) endgültig */
    fun skip(ctx: Context) {
        try {
            val e = prefs(ctx).edit()
            if (skipped(ctx) && eventAfterSkip(ctx)) e.putBoolean(KEY_FINAL, true)
            else e.putBoolean(KEY, true).putLong(KEY_SKIPPED_AT, System.currentTimeMillis())
            e.apply()
        } catch (ignored: Exception) {}
    }

    /** Ein Lauf ist ohne Vordergrund gelaufen (aus dem SyncWorker): Zeitpunkt merken; eine Bestätigung «habe ich eingestellt» gilt dann nicht mehr */
    fun noteRanWithoutForeground(ctx: Context) {
        try { prefs(ctx).edit().putLong(KEY_NO_FG_AT, System.currentTimeMillis()).apply() } catch (ignored: Exception) {}
        unconfirm(ctx)
    }

    /**
     * SYNC-20261121-545: «Habe ich eingestellt» (ehrliche Bestätigung, wenn das System die Ausnahme nicht meldet, z. B. OnePlus).
     * Eigene Datei, damit das Löschen der Tipp-Merker sie nicht mitnimmt. Fällt zurück, sobald wieder ein Lauf ohne Vordergrund
     * erkannt wird ([noteRanWithoutForeground]): dann wirkt die Einstellung offenbar nicht.
     */
    private fun confirmPrefs(ctx: Context) = ctx.getSharedPreferences("battery_confirmed", Context.MODE_PRIVATE)
    fun confirmed(ctx: Context): Boolean = try { confirmPrefs(ctx).getBoolean("confirmed", false) } catch (e: Exception) { false }
    fun confirm(ctx: Context) { try { confirmPrefs(ctx).edit().putBoolean("confirmed", true).commit() } catch (ignored: Exception) {} }
    private fun unconfirm(ctx: Context) { try { confirmPrefs(ctx).edit().remove("confirmed").commit() } catch (ignored: Exception) {} }

    /** Karte erscheint zum zweiten Mal wegen eines Laufs ohne Vordergrund: Zusatz zum Grund zeigen */
    fun showsReason(ctx: Context): Boolean = skipped(ctx) && eventAfterSkip(ctx)

    /** Zeigt die Tipp-Karte? Löscht dabei die Merker, sobald die Ausnahme gesetzt ist */
    fun visible(ctx: Context, perms: PermStatus, needs: PermNeeds): Boolean {
        // SYNC-20261121-545: die Bestätigung wird hier frisch gelesen (die Berechtigungsübersicht aktualisiert sich nicht bei jedem Antippen)
        val ok = perms.batteryUnrestricted || confirmed(ctx)
        if (ok && (skipped(ctx) || prefs(ctx).contains(KEY_NO_FG_AT))) try { prefs(ctx).edit().clear().apply() } catch (ignored: Exception) {}
        val finalSkipped = try { prefs(ctx).getBoolean(KEY_FINAL, false) } catch (e: Exception) { false }
        return shouldShow(needs.base, ok, skipped(ctx), eventAfterSkip(ctx), finalSkipped)
    }
}

/** Überblick über alle Berechtigungen, die die App für den Hintergrund-Sync braucht. */
data class PermStatus(
    /** Voller Medienzugriff (alle Fotos und Videos); Teilzugriff zählt nicht (SYNC-20261120-497) */
    val media: Boolean,
    val mediaLocation: Boolean,
    val notifications: Boolean,
    val batteryUnrestricted: Boolean,
    /** Android 14+: nur ausgewählte Fotos und Videos freigegeben (dann ist [media] false) */
    val mediaPartial: Boolean = false,
) {
    companion object {
        /** Berechtigungen für den vollen Medienzugriff (Quelle: [MediaAccess.requiredFor], gemeinsam mit dem Hintergrundlauf) */
        val mediaPermissions: Array<String>
            get() = MediaAccess.requiredFor(Build.VERSION.SDK_INT).toTypedArray()

        private fun granted(ctx: Context, p: String) =
            ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

        fun read(ctx: Context): PermStatus = MediaAccess.level(ctx).let { access -> PermStatus(
            media = access == MediaAccessLevel.FULL,
            mediaPartial = access == MediaAccessLevel.PARTIAL,
            mediaLocation = granted(ctx, Manifest.permission.ACCESS_MEDIA_LOCATION),
            notifications = Build.VERSION.SDK_INT < 33 || granted(ctx, Manifest.permission.POST_NOTIFICATIONS),
            // SYNC-20261121-545: Standardabfrage, Standby-Bucket «ausgenommen» oder Bestätigung des Benutzers (Hersteller-Akkuverwaltung)
            batteryUnrestricted = BatteryTip.effective(
                ignoring = ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true,
                bucket = standbyBucket(ctx),
                confirmed = BatteryTip.confirmed(ctx),
            ),
        ) }

        /** Standby-Bucket der eigenen App (ab Android 9, ohne Berechtigung); null = unbekannt */
        private fun standbyBucket(ctx: Context): Int? = try {
            if (Build.VERSION.SDK_INT >= 28) ctx.getSystemService(android.app.usage.UsageStatsManager::class.java)?.appStandbyBucket else null
        } catch (e: Exception) { null }
    }
}

/**
 * Hinweis «Berechtigungen behalten» (SYNC-20261120-497, Punkt 7): Ab Android 11 setzt das System Laufzeitberechtigungen von Apps zurück,
 * die lange nicht geöffnet wurden (Hibernation/Auto-Reset); ein Hintergrunddienst zählt nicht als Benutzung. Folge: das Fotoprofil
 * verliert still den Medienzugriff. Nur ein Tipp (Muster [BatteryTip]): Er erscheint, solange die Einschränkung für LeoSync aktiv ist und
 * ein Fotoprofil existiert; «Nicht jetzt» stellt ihn dauerhaft zurück. Status und Sprung in die Systemeinstellung über androidx.core
 * ([PackageManagerCompat], [IntentCompat], seit core 1.9).
 */
object UnusedAppTip {
    private const val PREFS = "unused_app_tip"
    private const val KEY = "skipped"

    /** Reine Entscheidung (UnusedAppTipTest): Ist die automatische Berechtigungs-Rücksetzung für die App aktiv? Fehler und «nicht verfügbar» zählen nicht */
    fun isRestricting(status: Int): Boolean =
        status == androidx.core.content.UnusedAppRestrictionsConstants.API_30_BACKPORT ||
            status == androidx.core.content.UnusedAppRestrictionsConstants.API_30 ||
            status == androidx.core.content.UnusedAppRestrictionsConstants.API_31

    /** Reine Entscheidung: Tipp zeigen? Nur mit Fotoprofil, aktiver Einschränkung und ohne Zurückstellung */
    fun shouldShow(needsMedia: Boolean, restricting: Boolean, skipped: Boolean): Boolean = needsMedia && restricting && !skipped

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun skipped(ctx: Context): Boolean = try { prefs(ctx).getBoolean(KEY, false) } catch (e: Exception) { false }

    fun skip(ctx: Context) { try { prefs(ctx).edit().putBoolean(KEY, true).apply() } catch (ignored: Exception) {} }

    /** Fragt den Status asynchron ab ([onResult] im Hauptthread, true = Einschränkung aktiv); jeder Fehler ergibt false */
    fun query(ctx: Context, onResult: (Boolean) -> Unit) {
        try {
            val future = androidx.core.content.PackageManagerCompat.getUnusedAppRestrictionsStatus(ctx)
            future.addListener({
                onResult(try { isRestricting(future.get()) } catch (e: Exception) { false })
            }, ContextCompat.getMainExecutor(ctx))
        } catch (e: Exception) { onResult(false) }
    }

    /** Öffnet die Systemeinstellung «Berechtigungen entfernen, wenn App nicht verwendet wird»; Rückfall: App-Info (nie ein Absturz) */
    fun openSettings(ctx: Context) {
        try {
            ctx.startActivity(
                androidx.core.content.IntentCompat.createManageUnusedAppRestrictionsIntent(ctx, ctx.packageName)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            BatteryTip.openSettings(ctx)
        }
    }
}

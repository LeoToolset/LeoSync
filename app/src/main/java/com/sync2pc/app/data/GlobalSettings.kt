package com.sync2pc.app.data

import android.content.Context
import android.content.SharedPreferences
import com.sync2pc.app.sync.FolderCheck

/** Profilübergreifende Einstellungen. */
/**
 * Grund eines ausgelassenen Laufs: gespeichert als fertiger Text und als Kennung (SYNC-20261128-710), damit die Statuskarte
 * einem Sprachwechsel folgt. Ohne lesbare Kennung (Eintrag einer früheren Version) gilt der gespeicherte Text.
 */
object SkipText {
    fun show(code: String?, stored: String): String =
        if (stored.isBlank()) "" else com.sync2pc.app.l10n.Msg.render(code, stored)

    fun read(code: String?, stored: String): com.sync2pc.app.l10n.Msg? =
        if (stored.isBlank()) null else com.sync2pc.app.l10n.Msg.fromJson(code) ?: com.sync2pc.app.l10n.Msg.lit(stored)
}

class GlobalSettings(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("global", Context.MODE_PRIVATE)

    /** Automatisch synchronisieren, sobald ein Heim-WLAN verbunden wird */
    var autoSyncOnWifi: Boolean
        get() = prefs.getBoolean("autoSyncOnWifi", true)
        set(v) = prefs.edit().putBoolean("autoSyncOnWifi", v).apply()

    /** Neue Fotos/Videos sofort hochladen (wenn im Heim-WLAN) */
    var syncOnNewMedia: Boolean
        get() = prefs.getBoolean("syncOnNewMedia", true)
        set(v) = prefs.edit().putBoolean("syncOnNewMedia", v).apply()

    /** Automatische Syncs nur beim Laden (manueller Sync ignoriert das) */
    /** 0.11.5 (DEC-126): automatisch auch über mobile Daten bzw. VPN synchronisieren (Standard: aus) */
    var syncOffWifi: Boolean
        get() = prefs.getBoolean("syncOffWifi", false)
        set(v) = prefs.edit().putBoolean("syncOffWifi", v).apply()

    var onlyWhileCharging: Boolean
        get() = prefs.getBoolean("onlyWhileCharging", false)
        set(v) = prefs.edit().putBoolean("onlyWhileCharging", v).apply()

    /** Dateien erst übertragen, wenn sie mindestens so alt sind (Minuten) */
    var minFileAgeMinutes: Int
        get() = prefs.getInt("minFileAgeMinutes", 5)
        set(v) = prefs.edit().putInt("minFileAgeMinutes", v.coerceIn(0, 24 * 60)).apply()

    /**
     * Heimatland (SYNC-20261120-481, [HomeCountry]): Fotos von dort bekommen keinen Länderordner.
     * null = nicht festgelegt (Schlüssel fehlt), "" = «Kein Heimatland», "XX" = Land. Der Setter nimmt nur "" oder einen
     * gültigen Code an (sonst ignoriert) und schreibt sofort mit `commit()`.
     */
    var homeCountryIso: String?
        get() = HomeCountry.normalize(prefs.getString("homeCountryIso", null))
        set(v) { HomeCountry.normalize(v)?.let { prefs.edit().putString("homeCountryIso", it).commit() } }

    /**
     * Farbmodus (SYNC-20261120-478): "LEOSYNC" (Standard, feste Markenpalette) oder "SYSTEM" (dynamische Farben ab Android 12).
     * Geräte-Darstellung wie die Sprache: nicht in [exportable], nicht in der Sicherung.
     */
    var colorMode: String
        get() = prefs.getString("colorMode", "LEOSYNC") ?: "LEOSYNC"
        set(v) = prefs.edit().putString("colorMode", v).apply()

    /** Anzahl gleichzeitiger Übertragungen (je eine eigene SMB-Verbindung) */
    var parallelUploads: Int
        get() = prefs.getInt("parallelUploads", 3).coerceIn(1, 4)
        set(v) = prefs.edit().putInt("parallelUploads", v.coerceIn(1, 4)).apply()

    /**
     * Standards für Neuinstallationen (0.11.0), einmal beim App-Start: "Meldung nach jeder Synchronisierung"
     * ist bei neuen Installationen aus. Wer die App schon nutzt (Einstellungen vorhanden), behält "an".
     */
    fun applyInstallDefaults() {
        // Heimatland (SYNC-20261120-481): bestehende Installation ohne gesetzten Wert behält Schweiz; Migration VOR der Rückkehr unten
        HomeCountry.migrate(prefs.contains("homeCountryIso"), prefs.contains("notifySummary"))
            ?.let { prefs.edit().putString("homeCountryIso", it).commit() }
        if (prefs.contains("notifySummary")) return
        prefs.edit().putBoolean("notifySummary", prefs.all.isNotEmpty()).apply()
    }

    /** Altfeld WLAN-Namen (profiles.wifiSsids) schon einmalig geleert? (SYNC-20261120-503; kein Schemawechsel, Merker statt Migration) */
    var wifiSsidsCleared: Boolean
        get() = prefs.getBoolean("wifiSsidsCleared", false)
        set(v) = prefs.edit().putBoolean("wifiSsidsCleared", v).apply()

    /** Tipp "Herunterziehen startet eine Synchronisierung" schon gezeigt/benutzt? (0.11.0) */
    var pullTipDone: Boolean
        get() = prefs.getBoolean("pullTipDone", false)
        set(v) = prefs.edit().putBoolean("pullTipDone", v).apply()

    // ---- Benachrichtigungen (0.4.0) ---------------------------------------------
    /** Meldung nach jedem erfolgreichen Sync ("3 Dateien übertragen") */
    var notifySummary: Boolean
        get() = prefs.getBoolean("notifySummary", true)
        set(v) = prefs.edit().putBoolean("notifySummary", v).apply()

    /** Hinweise: Ordnerauswahl, Konflikte, Dateien entfernen, Fehler (alles auch auf der Startseite sichtbar) */
    var notifyHints: Boolean
        get() = prefs.getBoolean("notifyHints", true)
        set(v) = prefs.edit().putBoolean("notifyHints", v).apply()

    /** Share war nicht erreichbar: vor diesem Zeitpunkt (ms) keine automatische Prüfung; 0 = kein Warten */
    var shareRetryAt: Long
        get() = prefs.getLong("shareRetryAt", 0)
        set(v) = prefs.edit().putLong("shareRetryAt", v).apply()

    /** Namen der Profile, deren Share zuletzt nicht erreichbar war (für die Anzeige) */
    var shareUnreachable: String
        get() = prefs.getString("shareUnreachable", "") ?: ""
        set(v) = prefs.edit().putString("shareUnreachable", v).apply()

    /** Sync wurde durch WLAN-Verlust unterbrochen -> beim nächsten Verbinden sofort fortsetzen (ohne Drosselung) */
    var resumeOnWifi: Boolean
        get() = prefs.getBoolean("resumeOnWifi", false)
        set(v) = prefs.edit().putBoolean("resumeOnWifi", v)
            .putLong("resumeSince", if (v) (prefs.getLong("resumeSince", 0).takeIf { it > 0 } ?: System.currentTimeMillis()) else 0)
            // SYNC-20261116-425: sofort und sicher auf den Datenträger (commit): nach einem Stopp kann der Prozess gleich eingefroren
            // oder beendet werden, ein asynchrones apply() ginge dann verloren
            .commit().let { }

    /** Seit wann ein unterbrochener Sync auf das WLAN wartet (0 = nicht) */
    val resumeSince: Long get() = prefs.getLong("resumeSince", 0)

    /**
     * Vorgemerkter Nachlauf (R-N1, SYNC-20261111-143): "" = keiner, "auto" oder "manual". Ein Start, der während eines
     * laufenden Syncs kam, wird nach dessen Ende nachgeholt. Mit `commit()` (nicht `apply()`): muss einen Prozess-Kill
     * kurz nach der Anforderung überleben (vgl. R-S1). Nicht Teil der exportierbaren Einstellungen.
     */
    val deferredStart: String
        get() = prefs.getString("deferredStart", "") ?: ""

    /** Speichert den Nachlauf-Merker synchron; false = nicht gespeichert (SYNC-20261111-172) */
    fun writeDeferredStart(v: String): Boolean = prefs.edit().putString("deferredStart", v).commit()

    /**
     * «Auf Änderungen prüfen» der Ordner-Profile, global (SYNC-20261113-306), Minuten im Bereich [NumberInput.POLL_MINUTES].
     * Eigener Schlüssel. Ungesetzt ([folderCheckIsSet] false, erster Start nach dem Update): bis der Startwert aus den Profilen
     * gesetzt ist, gilt der früher abgeleitete Wert (kürzestes Intervall der aktiven Ordner-Profile, nur gelesen), sonst 60.
     */
    var folderCheckMinutes: Int
        get() = FolderCheck.clamp(prefs.getInt("folderCheckMinutes", prefs.getInt("remotePollMinutes", 0).takeIf { it > 0 } ?: FolderCheck.DEFAULT_MINUTES))
        set(v) = prefs.edit().putInt("folderCheckMinutes", FolderCheck.clamp(v)).apply()

    /** Wurde das globale Prüfintervall schon einmal gesetzt (oder aus einer Sicherung übernommen)? */
    val folderCheckIsSet: Boolean get() = prefs.contains("folderCheckMinutes")

    /** Vergisst den Wert samt dem früher abgeleiteten: der Startwert wird neu aus den Profilen bestimmt (Sicherung ohne Wert) */
    fun clearFolderCheck() { prefs.edit().remove("folderCheckMinutes").remove("remotePollMinutes").apply() }

    /**
     * Gibt es mindestens ein aktives Ordner-Profil? (Von der Profilverwaltung nachgeführt.) Ungesetzt (erster Start nach dem
     * Update): wie früher aus dem abgeleiteten Wert (grösser 0 = es gab aktive Ordner-Profile).
     */
    var folderProfilesActive: Boolean
        get() = if (prefs.contains("folderProfilesActive")) prefs.getBoolean("folderProfilesActive", false)
        else prefs.getInt("remotePollMinutes", 0) > 0
        set(v) = prefs.edit().putBoolean("folderProfilesActive", v).apply()

    /** Warum der letzte automatische Start nicht synchronisiert hat (leer = alles ok) */
    val lastSkipInfo: String get() = SkipText.show(prefs.getString("lastSkipCode", null), prefs.getString("lastSkipInfo", "") ?: "")

    /** Derselbe Grund als Meldung, um ihn zu ergänzen; null = kein Grund */
    val lastSkipMsg: com.sync2pc.app.l10n.Msg? get() = SkipText.read(prefs.getString("lastSkipCode", null), prefs.getString("lastSkipInfo", "") ?: "")
    val lastSkipAt: Long get() = prefs.getLong("lastSkipAt", 0)

    /** Der letzte Grund stammt von einem manuellen Start (SYNC-20261111-188 B1: «Automatischer Start übersprungen» wäre falsch) */
    val lastSkipManual: Boolean get() = prefs.getBoolean("lastSkipManual", false)

    /**
     * [pcIds] = Profile, die der Grund betrifft, aber nur wenn er ausschliesslich «PC nicht erreichbar» bzw. «PC nicht erkannt» nennt
     * (SYNC-20261126-620); leer = anderer oder gemischter Grund, «PC neu suchen» lässt ihn stehen.
     */
    fun noteSkip(info: com.sync2pc.app.l10n.Msg?, manual: Boolean = false, pcIds: Set<Long> = emptySet()) {
        prefs.edit().putString("lastSkipInfo", info?.text().orEmpty()).putString("lastSkipCode", info?.toCode())
            .putLong("lastSkipAt", System.currentTimeMillis())
            .putBoolean("lastSkipManual", manual).putString("lastSkipPcIds", pcIds.joinToString(","))
            .remove("clearedByPcMove").apply()
    }

    /** Profile hinter [shareUnreachable]; gilt nur zusammen mit einem gesetzten [shareRetryAt] */
    var shareUnreachableIds: Set<Long>
        get() = idSet("shareUnreachableIds")
        set(v) = prefs.edit().putString("shareUnreachableIds", v.joinToString(",")).apply()

    /**
     * «PC neu suchen» hat den Zustand eines ausgelassenen Laufs entfernt: bis zum nächsten Lauf, der einen Grund schreibt oder aufhebt,
     * behauptet die Statuskarte nicht «Alles gesichert».
     */
    val clearedByPcMove: Boolean get() = prefs.getBoolean("clearedByPcMove", false)

    /**
     * Nach der neuen PC-Adresse: die geänderten Profile aus Wartezustand und Überspring-Grund streichen; betrifft einer davon danach kein
     * Profil mehr, entfällt er. Solange andere betroffen sind, bleiben Anzeige und Text stehen.
     * Die Planung der automatischen Läufe bleibt unverändert. [removedProblem] = es wurde eine gespeicherte Meldung entfernt.
     */
    fun clearAfterPcMove(changed: Set<Long>, removedProblem: Boolean) {
        var cleared = removedProblem
        if (shareRetryAt > 0) com.sync2pc.app.sync.PcMove.stillAffected(shareUnreachableIds, changed)?.let { rest ->
            shareUnreachableIds = rest
            if (rest.isEmpty()) { shareRetryAt = 0; shareUnreachable = ""; cleared = true }
        }
        if (lastSkipInfo.isNotBlank()) com.sync2pc.app.sync.PcMove.stillAffected(idSet("lastSkipPcIds"), changed)?.let { rest ->
            if (rest.isEmpty()) {
                prefs.edit().remove("lastSkipInfo").remove("lastSkipCode").remove("lastSkipPcIds").apply()
                cleared = true
            } else prefs.edit().putString("lastSkipPcIds", rest.joinToString(",")).apply()
        }
        if (cleared) prefs.edit().putBoolean("clearedByPcMove", true).apply()
    }

    private fun idSet(key: String): Set<Long> =
        (prefs.getString(key, "") ?: "").split(',').mapNotNull { it.toLongOrNull() }.toSet()

    // ---- PC nicht erkannt: Benachrichtigung einmal je Profil, bis geklärt (SYNC-20261109-047) ----
    fun pcNotified(profileId: Long): Boolean =
        (prefs.getStringSet("pcNotified", emptySet()) ?: emptySet()).contains(profileId.toString())

    fun setPcNotified(profileId: Long, notified: Boolean) {
        val cur = (prefs.getStringSet("pcNotified", emptySet()) ?: emptySet()).toMutableSet()
        if (!(if (notified) cur.add(profileId.toString()) else cur.remove(profileId.toString()))) return
        prefs.edit().putStringSet("pcNotified", cur).apply()
    }

    /** Zeitpunkt der letzten Planung eines Folgelaufs nach übersprungenen Dateien (SYNC-20261111-173), 0 = nie */
    var lastSkipFollowUpAt: Long
        get() = prefs.getLong("lastSkipFollowUpAt", 0)
        set(v) = prefs.edit().putLong("lastSkipFollowUpAt", v).apply()

    /** Bis wann kein Folgelauf allein wegen «Ordner verändert» geplant wird (nach einem leeren Folgelauf), 0 = keine Sperre (SYNC-20261114-334) */
    var folderFollowUpIdleUntil: Long
        get() = prefs.getLong("folderFollowUpIdleUntil", 0)
        set(v) = prefs.edit().putLong("folderFollowUpIdleUntil", v).apply()

    // ---- «Verschlüsselung nicht verfügbar»: Fehlermeldung je Profil nur einmal, bis ein Lauf gelingt (SYNC-20261111-172) ----
    fun encNotified(profileId: Long): Boolean =
        (prefs.getStringSet("encNotified", emptySet()) ?: emptySet()).contains(profileId.toString())

    fun setEncNotified(profileId: Long, notified: Boolean) {
        val cur = (prefs.getStringSet("encNotified", emptySet()) ?: emptySet()).toMutableSet()
        if (!(if (notified) cur.add(profileId.toString()) else cur.remove(profileId.toString()))) return
        prefs.edit().putStringSet("encNotified", cur).apply()
    }

    // ---- Neue Profile warten auf den ersten manuellen Start (0.3.6) ------------------
    /** IDs neu angelegter Profile, für die noch kein manueller Sync lief -> keine automatischen Syncs */
    fun awaitingFirstStart(): Set<Long> =
        (prefs.getStringSet("awaitingFirstStart", emptySet()) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()

    /**
     * [createdHere] = im Assistenten neu angelegt, nicht importiert (SYNC-20261128-720). Ändert nur, ob das Profil in der
     * Checkliste «Nach dem Import» steht; das Warten auf den ersten Start gilt für beide gleich.
     */
    fun setAwaitingFirstStart(profileId: Long, waiting: Boolean, createdHere: Boolean = false) {
        val cur = awaitingFirstStart().toMutableSet()
        if (waiting) cur += profileId else cur -= profileId
        val own = createdHereAwaiting().toMutableSet()
        if (waiting && createdHere) own += profileId else own -= profileId
        prefs.edit().putStringSet("awaitingFirstStart", cur.map { it.toString() }.toSet())
            .putStringSet("awaitingFirstStartCreated", own.map { it.toString() }.toSet()).apply()
    }

    /** Wartende Profile, die auf diesem Handy neu angelegt wurden (Einträge aus früheren Versionen fehlen hier) */
    fun createdHereAwaiting(): Set<Long> =
        prefs.getStringSet("awaitingFirstStartCreated", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** Simulation: Standard-Anzahl Dateien (0 = alle) */
    var previewLimit: Int
        get() = prefs.getInt("previewLimit", 100).coerceIn(0, 100_000)
        set(v) = prefs.edit().putInt("previewLimit", v.coerceIn(0, 100_000)).apply()

    /** Verlauf-Filter (0.3.5): nur Läufe mit Fehler / nur Läufe mit Übertragungen; beide aus = alles */
    var logFilterErrors: Boolean
        get() = prefs.getBoolean("logFilterErrors", false)
        set(v) = prefs.edit().putBoolean("logFilterErrors", v).apply()
    var logFilterTransfers: Boolean
        get() = prefs.getBoolean("logFilterTransfers", false)
        set(v) = prefs.edit().putBoolean("logFilterTransfers", v).apply()

    // ---- Pause durch den Benutzer (seit 0.3.1) ---------------------------------------
    /** Bis zu diesem Zeitpunkt (ms) keine automatischen Syncs; 0 = nicht pausiert */
    var pausedUntil: Long
        get() = prefs.getLong("pausedUntil", 0)
        set(v) = prefs.edit().putLong("pausedUntil", v).apply()

    fun isPaused(now: Long = System.currentTimeMillis()): Boolean = pausedUntil > now || manualOnly

    /**
     * "Für immer pausiert" (0.3.5): keine Hintergrund-Syncs mehr (WLAN, neue Fotos, Sicherheitsnetz,
     * Ordner-Prüfung, Erinnerung). Nur noch "Synchronisieren" – das hebt diesen Modus NICHT auf.
     */
    var manualOnly: Boolean
        get() = prefs.getBoolean("manualOnly", false)
        set(v) = prefs.edit().putBoolean("manualOnly", v).apply()

    // ---- Erinnerung "lange nicht gesichert" (seit 0.2.0) -------------------------
    var staleWarnEnabled: Boolean
        get() = prefs.getBoolean("staleWarnEnabled", true)
        set(v) = prefs.edit().putBoolean("staleWarnEnabled", v).apply()

    /** Nach so vielen Tagen ohne erfolgreiche Sicherung erinnern */
    var staleWarnDays: Int
        get() = prefs.getInt("staleWarnDays", 7).coerceIn(1, 365)
        set(v) = prefs.edit().putInt("staleWarnDays", v.coerceIn(1, 365)).apply()

    /** Zeitpunkt der letzten Erinnerung (0 = keine offen) */
    var lastStaleWarnAt: Long
        get() = prefs.getLong("lastStaleWarnAt", 0)
        set(v) = prefs.edit().putLong("lastStaleWarnAt", v).apply()

    /** Erste Prüfung überhaupt – Ersatz für "letzter Sync", wenn es noch keinen Lauf gibt */
    fun staleBaseline(): Long {
        val v = prefs.getLong("staleBaseline", 0)
        if (v > 0) return v
        val now = System.currentTimeMillis()
        prefs.edit().putLong("staleBaseline", now).apply()
        return now
    }

    // ---- Speicher freigeben (seit 0.2.0) -----------------------------------------
    var freeSpaceMonths: Int
        get() = prefs.getInt("freeSpaceMonths", 12).coerceIn(1, 240)
        set(v) = prefs.edit().putInt("freeSpaceMonths", v.coerceIn(1, 240)).apply()

    var freeSpaceKeepFavorites: Boolean
        get() = prefs.getBoolean("freeSpaceKeepFavorites", true)
        set(v) = prefs.edit().putBoolean("freeSpaceKeepFavorites", v).apply()

    // ---- Sicherung: welche Einstellungen exportiert werden --------------------------
    /** Exportierbare Einstellungen (Geräte-ID, Zeitstempel und Zwischenstände bewusst nicht) */
    fun exportable(): Map<String, Any> = linkedMapOf<String, Any>(
        "autoSyncOnWifi" to autoSyncOnWifi, "syncOnNewMedia" to syncOnNewMedia,
        "onlyWhileCharging" to onlyWhileCharging, "minFileAgeMinutes" to minFileAgeMinutes,
        "syncOffWifi" to syncOffWifi, "folderCheckMinutes" to folderCheckMinutes,
        "parallelUploads" to parallelUploads,
        "notifySummary" to notifySummary, "notifyHints" to notifyHints,
        "staleWarnEnabled" to staleWarnEnabled, "staleWarnDays" to staleWarnDays,
        "freeSpaceMonths" to freeSpaceMonths, "freeSpaceKeepFavorites" to freeSpaceKeepFavorites,
    ).also { m ->
        // Heimatland nur bei festgelegtem Wert; "" = «Kein Heimatland» ausdrücklich (SYNC-20261120-481)
        homeCountryIso?.let { m["homeCountryIso"] = it }
    }

    /** Übernimmt Einstellungen aus einer Sicherung; unbekannte oder falsch typisierte Werte werden ignoriert */
    fun importFrom(map: Map<String, Any>) {
        fun b(k: String, set: (Boolean) -> Unit) { (map[k] as? Boolean)?.let(set) }
        fun i(k: String, set: (Int) -> Unit) { (map[k] as? Number)?.toInt()?.let(set) }
        fun s(k: String, set: (String) -> Unit) { (map[k] as? String)?.let(set) }
        b("autoSyncOnWifi") { autoSyncOnWifi = it }; b("syncOnNewMedia") { syncOnNewMedia = it }
        b("onlyWhileCharging") { onlyWhileCharging = it }; i("minFileAgeMinutes") { minFileAgeMinutes = it }
        b("syncOffWifi") { syncOffWifi = it }; i("folderCheckMinutes") { folderCheckMinutes = it }
        // Heimatland: fehlend = unverändert; "" = «Kein Heimatland»; gültiger Code = übernehmen; ungültig = ignorieren
        // Code ausserhalb der Länderliste (z. B. «XX») = ungültig (SYNC-20261120-494); ohne Länderdaten nur die Formprüfung
        val knownIsos = try {
            com.sync2pc.app.geo.CountryLookup.get(appContext).takeIf { it.isAvailable }?.allCountries()?.map { it.iso }?.toSet()
        } catch (e: Exception) { null }
        HomeCountry.importValue(map["homeCountryIso"], knownIsos)?.let { homeCountryIso = it }; i("parallelUploads") { parallelUploads = it }
        // Schlüssel des früheren Selbst-Updates (autoUpdateCheck, notifyUpdate, updateRepo) werden beim Import ignoriert (0.19.0)
        b("notifySummary") { notifySummary = it }; b("notifyHints") { notifyHints = it }
        b("staleWarnEnabled") { staleWarnEnabled = it }; i("staleWarnDays") { staleWarnDays = it }
        i("freeSpaceMonths") { freeSpaceMonths = it }; b("freeSpaceKeepFavorites") { freeSpaceKeepFavorites = it }
    }

    /** Zufällige, dauerhafte Geräte-ID für Diagnose und Logs (keine Hardware-Kennung) */
    val deviceId: String
        get() = prefs.getString("deviceId", null) ?: java.util.UUID.randomUUID().toString()
            .replace("-", "").take(12).uppercase()
            .also { prefs.edit().putString("deviceId", it).apply() }

    var lastWifiTriggerAt: Long
        get() = prefs.getLong("lastWifiTriggerAt", 0)
        set(v) = prefs.edit().putLong("lastWifiTriggerAt", v).apply()
}

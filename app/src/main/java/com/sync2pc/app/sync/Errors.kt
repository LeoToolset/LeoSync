package com.sync2pc.app.sync

/**
 * Netzwerk-/Verbindungsfehler erkennen (WLAN weg, PC im Ruhezustand, Leerlauf-Trennung durch Windows …).
 * Solche Fehler sind erwartbar: Sie unterbrechen den Lauf, zählen aber nicht als Datei-Fehler.
 */
fun isNetworkError(e: Throwable): Boolean {
    // PC nicht sicher erkannt (SYNC-20261109-047): nie ein Netzwerkfehler, auch nicht als Ursache in der Kette.
    // Zuerst prüfen, damit eine umhüllende Netzwerk-Exception sie nicht überdeckt.
    // Ebenso "Verschlüsselung erforderlich, aber nicht verfügbar" (SYNC-20261111-144): Wiederholen ändert nichts
    if (generateSequence(e) { x -> x.cause?.takeIf { it !== x } }.take(9)
            .any { it is PcIdentityException || it is com.sync2pc.app.smb.SmbEncryptionUnavailableException || isProtectionRejection(it) }) return false
    var t: Throwable? = e
    var depth = 0
    while (t != null && depth < 8) {
        if (t is java.net.SocketException || t is java.net.SocketTimeoutException ||
            t is java.net.UnknownHostException || t is java.io.EOFException ||
            t.javaClass.name.contains("TransportException") ||
            // smbj: Verbindung/Share bereits geschlossen
            t.message?.contains("already been closed", ignoreCase = true) == true ||
            t.message?.contains("not connected", ignoreCase = true) == true
        ) return true
        t = t.cause; depth++
    }
    return false
}

/**
 * Der Handy-Ordner eines Profils ist nicht mehr zugänglich bzw. nicht vorhanden (SYNC-20261128-710). Eigener Typ, damit
 * Anzeige und Verlauf den Text ohne Klassennamen zeigen und seine Kennung speichern (zieht nach einem Sprachwechsel mit).
 */
class LocalFolderException(val textId: Int) : java.io.IOException() {
    override val message: String get() = com.sync2pc.app.l10n.str(textId)
    fun toMsg(): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(textId)
}

/** Eintrag war beim Scan regulär, ist aber inzwischen pending/trashed (z. B. Umbenennung durch System-UI). */
class LocalItemNotReadyException(message: String, cause: Throwable) : java.io.IOException(message, cause)

/** Fehler des MediaProviders "Only owner is able to interact with pending/trashed item" (Android 10+) */
fun isPendingOrTrashed(e: Throwable): Boolean =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9).any {
        it is LocalItemNotReadyException ||
            (it is IllegalStateException && it.message?.contains("pending/trashed", ignoreCase = true) == true)
    }

/**
 * Verständliche Meldung mit nächstem Schritt für häufige Fehler (0.11.0), sonst null.
 * Der technische Text ([shortError]) bleibt im Verlauf (aufklappen) und in der Diagnose.
 */
fun friendlyError(e: Throwable): String? =
    pcIdentityOf(e)?.message ?: encryptionOf(e)?.message ?: pausedOf(e)?.message ?: folderDeniedOf(e)?.message ?: localFolderOf(e)?.message
        ?: friendlyErrorId(e)?.let { com.sync2pc.app.l10n.str(it) }

/** Als Kennung (Verlauf, 0.12.0): verständlicher Text in der aktiven Sprache, sonst der technische Text wörtlich */
fun userErrorMsg(e: Throwable): com.sync2pc.app.l10n.Msg =
    pcIdentityOf(e)?.toMsg()
        ?: encryptionOf(e)?.toMsg()
        ?: pausedOf(e)?.toMsg()
        ?: folderDeniedOf(e)?.toMsg()
        ?: localFolderOf(e)?.toMsg()
        ?: friendlyErrorId(e)?.let { com.sync2pc.app.l10n.Msg.of(it) } ?: com.sync2pc.app.l10n.Msg.lit(shortError(e))

/** "PC nicht sicher erkannt" (Text mit Host als Argument, deshalb ausserhalb von [friendlyErrorId]) */
private fun pcIdentityOf(e: Throwable): PcIdentityException? =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9).firstOrNull { it is PcIdentityException } as? PcIdentityException

/** «Anmeldung pausiert nach einem Fehlversuch» (SYNC-20261120-517; Text mit Host als Argument) */
private fun pausedOf(e: Throwable): com.sync2pc.app.smb.SmbLoginPausedException? =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
        .firstOrNull { it is com.sync2pc.app.smb.SmbLoginPausedException } as? com.sync2pc.app.smb.SmbLoginPausedException

/** «Kein Zugriff auf den Ordner …» beim Einlesen der Freigabe (SYNC-20261127-678; Text mit Ordner als Argument) */
private fun folderDeniedOf(e: Throwable): com.sync2pc.app.smb.SmbFolderDeniedException? =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
        .firstOrNull { it is com.sync2pc.app.smb.SmbFolderDeniedException } as? com.sync2pc.app.smb.SmbFolderDeniedException

private fun localFolderOf(e: Throwable): LocalFolderException? =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
        .firstOrNull { it is LocalFolderException } as? LocalFolderException

/** Ist die Ursache «Verschlüsselung erforderlich, aber nicht verfügbar»? (SYNC-20261111-172) */
fun isEncryptionUnavailable(e: Throwable): Boolean =
    encryptionOf(e) != null || generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9).any { isProtectionRejection(it) }

/** Klartext-Antwort in verschlüsselter Sitzung oder fehlende Signierung abgewiesen (SYNC-20261115-365): nie ein Netzwerkfehler */
private fun isProtectionRejection(t: Throwable): Boolean =
    t is com.sync2pc.app.smb.SmbPlaintextRejectedException || t is com.sync2pc.app.smb.SmbSigningRejectedException

/** "Verschlüsselung erforderlich, aber nicht verfügbar" (Text mit Host als Argument, SYNC-20261111-144) */
private fun encryptionOf(e: Throwable): com.sync2pc.app.smb.SmbEncryptionUnavailableException? =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
        .firstOrNull { it is com.sync2pc.app.smb.SmbEncryptionUnavailableException } as? com.sync2pc.app.smb.SmbEncryptionUnavailableException

internal fun friendlyErrorId(e: Throwable): Int? {
    val chain = generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9).toList()
    val text = chain.joinToString(" | ") { "${it.javaClass.name} ${it.message.orEmpty()}" }
    fun has(vararg keys: String) = keys.any { text.contains(it, ignoreCase = true) }
    val id = when {
        chain.any { it is PcWriteDeniedException && !it.afterChanges } -> com.sync2pc.app.R.string.err_pc_write_denied
        chain.any { it is PcWriteDeniedException } -> com.sync2pc.app.R.string.err_pc_write_denied_after_changes
        has("STATUS_LOGON_FAILURE", "STATUS_WRONG_PASSWORD", "STATUS_ACCOUNT_RESTRICTION",
            "STATUS_ACCOUNT_LOCKED_OUT", "STATUS_PASSWORD_EXPIRED", "STATUS_ACCOUNT_DISABLED") ->
            com.sync2pc.app.R.string.err_friendly_login
        has("STATUS_BAD_NETWORK_NAME") -> com.sync2pc.app.R.string.err_friendly_share_missing
        has("STATUS_OBJECT_NAME_NOT_FOUND", "STATUS_OBJECT_PATH_NOT_FOUND") -> com.sync2pc.app.R.string.err_friendly_folder_missing
        chain.any { it is com.sync2pc.app.smb.SmbPlaintextRejectedException } -> com.sync2pc.app.R.string.err_friendly_plaintext
        chain.any { it is com.sync2pc.app.smb.SmbSigningRejectedException } -> com.sync2pc.app.R.string.err_friendly_signing
        chain.any { it is com.sync2pc.app.data.CredentialUnreadableException } -> com.sync2pc.app.R.string.err_friendly_credential_unreadable
        chain.any { it is com.sync2pc.app.data.CredentialUnavailableException } -> com.sync2pc.app.R.string.err_friendly_credential_unavailable
        chain.any { it is com.sync2pc.app.smb.SmbGuestSessionException } -> com.sync2pc.app.R.string.err_friendly_guest_session
        chain.any { it is com.sync2pc.app.smb.SmbShareAccessDeniedException } -> com.sync2pc.app.R.string.err_friendly_access_unencrypted
        has("STATUS_ACCESS_DENIED") -> com.sync2pc.app.R.string.err_friendly_access
        has("STATUS_DISK_FULL") -> com.sync2pc.app.R.string.err_friendly_pc_full
        has("ENOSPC", "No space left") -> com.sync2pc.app.R.string.err_friendly_phone_full
        chain.any { it is java.net.UnknownHostException } -> com.sync2pc.app.R.string.err_friendly_unknown_host
        chain.any { it is java.net.ConnectException || it is java.net.NoRouteToHostException ||
            it is java.net.SocketTimeoutException } ||
            has("ECONNREFUSED", "EHOSTUNREACH", "ENETUNREACH", "ETIMEDOUT") -> com.sync2pc.app.R.string.err_friendly_unreachable
        else -> return null
    }
    return id
}

/** Für Anzeigen (Statuskachel, Verlauf-Karte): verständlich, wenn bekannt, sonst technisch */
fun userError(e: Throwable): String = friendlyError(e) ?: shortError(e)

/**
 * Fehlertext für eine einzelne Datei im Verlauf (SYNC-20261122-564): bei «Speicher am PC voll» (STATUS_DISK_FULL) und «keine
 * Schreibrechte» (STATUS_ACCESS_DENIED) der verständliche Text, erkannt am SMB-Status der Kette (smbj nennt ihn nicht im Meldungstext,
 * dort steht nur «Write failed» bzw. «Create failed»); sonst wie [shortError].
 */
fun fileErrorMsg(e: Throwable): com.sync2pc.app.l10n.Msg {
    val id = fileErrorId(e)
    return if (id != null) com.sync2pc.app.l10n.Msg.of(id) else com.sync2pc.app.l10n.Msg.lit(shortError(e))
}

/** Kennung des verständlichen Texts (SYNC-20261122-568: als Msg-Kennung, damit der Verlauf nach Sprachwechsel mitzieht); null = technisch */
internal fun fileErrorId(e: Throwable): Int? {
    val status = generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
        .filterIsInstance<com.hierynomus.mssmb2.SMBApiException>().firstOrNull()?.statusCode
    val id = when {
        status == com.hierynomus.mserref.NtStatus.STATUS_DISK_FULL.value -> com.sync2pc.app.R.string.err_friendly_pc_full
        status == com.hierynomus.mserref.NtStatus.STATUS_ACCESS_DENIED.value -> com.sync2pc.app.R.string.err_friendly_write_denied
        else -> friendlyErrorId(e)?.takeIf { it == com.sync2pc.app.R.string.err_friendly_pc_full || it == com.sync2pc.app.R.string.err_friendly_access }
            ?.let { if (it == com.sync2pc.app.R.string.err_friendly_access) com.sync2pc.app.R.string.err_friendly_write_denied else it }
    }
    return id
}

/**
 * [shortError] für den Verlauf (SYNC-20261127-660): Stammt der Text aus den Sprachdateien, wird seine Kennung gespeichert, damit
 * er nach einem Sprachwechsel mitzieht; sonst der technische Text wörtlich. Nie [shortError] als Argument einer Meldung
 * verwenden, wenn die Ausnahme einen übersetzten Text tragen kann.
 */
fun shortErrorMsg(e: Throwable): com.sync2pc.app.l10n.Msg {
    encryptionOf(e)?.let { return it.toMsg() }
    if (e is com.sync2pc.app.mirror.ShareHaltException) return com.sync2pc.app.l10n.Msg.of(e.textId, e.profileName)
    if (e is PcWriteDeniedException) return e.toMsg()
    return pcIdentityOf(e)?.toMsg() ?: pausedOf(e)?.toMsg() ?: folderDeniedOf(e)?.toMsg() ?: localFolderOf(e)?.toMsg()
        ?: com.sync2pc.app.l10n.Msg.lit(shortError(e))
}

/** Kurze, lesbare Fehlermeldung: innerste Ursache statt der ganzen Kette */
fun shortError(e: Throwable): String {
    // Nie als rohe Ausnahme anzeigen (SYNC-20261111-144): auch die technische Kurzform ist der verständliche Text
    encryptionOf(e)?.let { return it.message }
    localFolderOf(e)?.let { return it.message }
    if (e is com.sync2pc.app.mirror.ShareHaltException || e is PcWriteDeniedException) return e.message.orEmpty()
    var root: Throwable = e
    var depth = 0
    while (root.cause != null && root.cause !== root && depth < 8) { root = root.cause!!; depth++ }
    val msg = root.message?.substringAfterLast(": ")?.takeIf { it.isNotBlank() } ?: root.message
    return root.javaClass.simpleName + (if (!msg.isNullOrBlank()) ": $msg" else "")
}

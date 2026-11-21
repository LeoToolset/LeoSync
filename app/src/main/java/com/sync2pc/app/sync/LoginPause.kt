package com.sync2pc.app.sync

import android.content.Context
import com.sync2pc.app.data.Profile
import java.security.MessageDigest

/**
 * Pause nach einer Fehlanmeldung (SYNC-20261120-517): Nach einer vom Server abgelehnten Anmeldung sendet kein automatischer Weg mehr
 * Zugangsdaten für denselben PC und dasselbe Konto, bis 24 Stunden vergangen sind, eine Anmeldung gelingt oder der Benutzer die Daten
 * eines Profils speichert (Schutz vor Kontosperre am PC und IP-Sperre am NAS). Dieser Teil ist rein (JVM-getestet).
 */
object LoginPauseRule {
    /** So lange pausiert nach dem letzten Fehlversuch; danach genau ein automatischer Versuch */
    const val PAUSE_MS = 24L * 3600_000L

    /**
     * Gilt die Pause? [last] = Zeitpunkt des letzten Fehlversuchs (null = keiner). Genau 24 Stunden danach ist die Pause abgelaufen.
     * Liegt [last] in der Zukunft (Uhr zurückgestellt), gilt die Pause als abgelaufen (sonst bliebe sie unbegrenzt).
     */
    fun paused(last: Long?, now: Long): Boolean = last != null && now >= last && now - last < PAUSE_MS

    /** Darf ein Zugriff Zugangsdaten senden? Nur automatische Zugriffe unterliegen der Pause; vom Benutzer ausgelöste immer sofort */
    fun mayAttempt(automatic: Boolean, last: Long?, now: Long): Boolean = !automatic || !paused(last, now)

    /** Hintergrundzugriff? (USER und SETUP sind vom Benutzer ausgelöst) */
    fun isAutomatic(access: PcAccess): Boolean = access == PcAccess.AUTO

    /**
     * Schlüssel «PC und Konto»: derselbe wie die Gruppierung der Meldung «Anmeldung fehlgeschlagen» ([ProblemGrouping.keyOf] mit
     * [ProblemKind.LOGIN]: PC-Schlüssel aus gespeicherter Kennung, sonst Host, plus Benutzer und Domäne).
     */
    fun keyOf(p: Profile): String = ProblemGrouping.keyOf(ProblemFactory.of(p, ProblemKind.LOGIN))

    /** Arten, die zu einer abgelehnten Anmeldung gehören */
    private val LOGIN_KINDS = setOf(ProblemKind.LOGIN, ProblemKind.GUEST)

    /**
     * Hat der Server die Anmeldung abgelehnt? Nur STATUS_LOGON_FAILURE, WRONG_PASSWORD, ACCOUNT_RESTRICTION, ACCOUNT_LOCKED_OUT,
     * PASSWORD_EXPIRED, ACCOUNT_DISABLED (die Fälle der Meldung «Anmeldung fehlgeschlagen») und die abgelehnte Gastsitzung (der Server
     * hat die gesendeten Zugangsdaten nicht als das Konto angenommen). Nie bei Netzwerkfehlern, «PC nicht erkannt», Verschlüsselung,
     * Signierung, nicht lesbarem Passwort oder der Pause selbst.
     */
    fun isServerRejection(e: Throwable): Boolean {
        if (generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9)
                .any { it is com.sync2pc.app.smb.SmbLoginPausedException }) return false
        val id = friendlyErrorId(e)
        return id == com.sync2pc.app.R.string.err_friendly_login || id == com.sync2pc.app.R.string.err_friendly_guest_session
    }

    /**
     * Benachrichtigen? Ein manueller Lauf meldet immer; automatische Läufe nur beim Wechsel in diesen Zustand, solange für das Profil
     * nicht schon eine Anmeldemeldung ([previous] = Art der gespeicherten Meldung vor dem Lauf) offen ist.
     */
    fun shouldNotify(manual: Boolean, previous: ProblemKind?): Boolean = manual || previous !in LOGIN_KINDS

    /**
     * Art der Meldung für ein übersprungenes Profil: null = bestehende Anmeldemeldung behalten; sonst die Art, die ein anderes Profil
     * desselben PCs und Kontos schon hat (LOGIN oder GUEST), im Zweifel LOGIN.
     */
    fun skippedKind(p: Profile, existing: Problem?, all: List<Problem>): ProblemKind? {
        if (existing != null && existing.kind in LOGIN_KINDS) return null
        val mine = ProblemFactory.of(p, ProblemKind.LOGIN)
        val sibling = all.firstOrNull { o ->
            o.profileId != p.id && o.kind in LOGIN_KINDS && o.pcKey == mine.pcKey &&
                o.user.trim().lowercase() == mine.user.trim().lowercase() && o.domain.trim().lowercase() == mine.domain.trim().lowercase()
        }
        return sibling?.kind ?: ProblemKind.LOGIN
    }
}

/** Speicher der Zeitpunkte (SharedPreferences, in Tests eine Map) */
interface LoginPauseKv {
    fun get(key: String): Long?
    fun put(key: String, value: Long)
    fun remove(key: String)
    fun keys(): Set<String>
}

/** SharedPreferences «login_pause»; mit commit() geschrieben, nicht in der App-Sicherung (`allowBackup=false`), kein Datenbankschema */
class PrefsLoginPauseKv(context: Context) : LoginPauseKv {
    private val prefs = context.applicationContext.getSharedPreferences("login_pause", Context.MODE_PRIVATE)
    override fun get(key: String): Long? = try { if (prefs.contains(key)) prefs.getLong(key, 0L) else null } catch (e: ClassCastException) { null }
    override fun put(key: String, value: Long) { prefs.edit().putLong(key, value).commit() }
    override fun remove(key: String) { prefs.edit().remove(key).commit() }
    override fun keys(): Set<String> = prefs.all.keys.toSet()
}

/**
 * Zustand der Pause je Schlüssel «PC und Konto» ([LoginPauseRule.keyOf]): der Zeitpunkt des letzten Fehlversuchs. Der Schlüssel enthält
 * den Benutzernamen und wird deshalb nur als SHA-256 gespeichert. Eine Instanz je Prozess ([com.sync2pc.app.smb.SmbSession.loginPause]).
 */
class LoginPause(private val kv: LoginPauseKv, private val clock: () -> Long = { System.currentTimeMillis() }) {

    private fun sk(key: String): String =
        "k" + MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    /** Zeitpunkt des letzten Fehlversuchs, null = keiner */
    @Synchronized fun last(key: String): Long? = kv.get(sk(key))

    /** Gilt die Pause jetzt? */
    @Synchronized fun isPaused(key: String): Boolean = LoginPauseRule.paused(kv.get(sk(key)), clock())

    /** Darf dieser Zugriff Zugangsdaten senden? */
    @Synchronized fun mayAttempt(key: String, access: PcAccess): Boolean =
        LoginPauseRule.mayAttempt(LoginPauseRule.isAutomatic(access), kv.get(sk(key)), clock())

    /** Fehlanmeldung (auch von Hand): Zeitpunkt neu setzen */
    @Synchronized fun recordFailure(key: String) { kv.put(sk(key), clock()) }

    /** Erfolgreiche Anmeldung oder gespeicherte Zugangsdaten: Pause aufheben */
    @Synchronized fun clear(key: String) { if (kv.get(sk(key)) != null) kv.remove(sk(key)) }

    /** Einträge ohne zugehöriges Profil und abgelaufene Einträge entfernen ([validKeys] = Schlüssel aller vorhandenen Profile) */
    @Synchronized fun prune(validKeys: Set<String>) {
        val valid = validKeys.map { sk(it) }.toSet()
        val now = clock()
        for (k in kv.keys()) if (k !in valid || !LoginPauseRule.paused(kv.get(k), now)) kv.remove(k)
    }
}

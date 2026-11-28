package com.sync2pc.app.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.sync2pc.app.smb.SmbSession
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * PC-Suche im Heimnetz (SYNC-20261125-580). Nur auf Antippen, nur im WLAN, nie im Hintergrund, Ergebnis wird nicht gespeichert.
 * Gesucht wird über Port 445 (Windows ist ohne Zusatzsoftware nicht per mDNS als SMB-Dienst sichtbar) in höchstens 254 Adressen des
 * eigenen Netzes; je Treffer wird ausgehandelt (PC-Kennung) und die erste Anmeldenachricht ohne Benutzer-, Domänen- und Gerätenamen
 * gesendet (Rechnernamen und Windows-Merkmal aus der Challenge, SYNC-20261128-725), nie eine Anmeldung: vor der Auswahl des Benutzers
 * werden keine Zugangsdaten gesendet. Die Kandidatenbildung und der Ablauf ([candidates], [scan]) sind rein und mit austauschbarem
 * Prüfer testbar.
 */
object PcFinder {
    /** Obergrenze der geprüften Adressen */
    const val MAX_CANDIDATES = 254
    /** Zeitlimit für den Verbindungsaufbau auf Port 445 je Adresse (Millisekunden) */
    const val CONNECT_TIMEOUT_MS = 700
    /** Zeitlimit der Rückwärtsauflösung des Namens (Millisekunden) */
    const val NAME_TIMEOUT_MS = 1_500L
    /** Gleichzeitig geprüfte Adressen */
    const val CONCURRENCY = 32

    /** Adresse und Präfixlänge des aktiven WLANs */
    data class LocalNet(val address: String, val prefix: Int)

    /**
     * Ein Gerät mit offenem SMB-Port, das auf die Aushandlung antwortet; [guid] = normalisierte PC-Kennung (null = nicht lesbar),
     * [name] = Anzeigename aus der Rückwärtsauflösung (null, wenn nicht auflösbar), [names] = Rechnernamen aus der Anmelde-Challenge,
     * [windows] = die Challenge meldet Windows
     */
    data class Found(val host: String, val guid: String?, val name: String?, val names: PcNames? = null, val windows: Boolean = false)

    /** Ergebnis einer Suche; [denied] = der Zugriff aufs lokale Netz wurde vom System verweigert (fehlende Heimnetz-Berechtigung) */
    data class Scan(val found: List<Found>, val denied: Boolean, val checked: Int)

    /** Ergebnis der Suche samt Zustand des Netzes */
    sealed class Outcome {
        /** Kein WLAN (mobile Daten, VPN ohne WLAN, nichts) */
        data object NoWifi : Outcome()
        /** Das System verweigert den Zugriff aufs lokale Netz (targetSdk 37: Heimnetz-Berechtigung) */
        data object NoPermission : Outcome()
        data class Done(val found: List<Found>) : Outcome()
    }

    // ---- Kandidaten (rein) ----------------------------------------------------------------------------------------

    private fun parseV4(s: String): Long? {
        val p = s.trim().split('.')
        if (p.size != 4) return null
        var v = 0L
        for (x in p) {
            val n = x.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            v = (v shl 8) or n.toLong()
        }
        return v
    }

    private fun formatV4(v: Long): String = "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"

    /**
     * Adressen, die geprüft werden: alle Geräteadressen des Netzes ([ownAddress]/[prefix]) ausser der eigenen, höchstens
     * [MAX_CANDIDATES]. Ist das Netz grösser (Präfix unter 24), nur der /24-Bereich um die eigene Adresse. Ungültige Eingaben und
     * Netze ohne Geräteadressen (Präfix 31 oder mehr, 0) ergeben eine leere Liste.
     */
    fun candidates(ownAddress: String, prefix: Int): List<String> {
        val own = parseV4(ownAddress) ?: return emptyList()
        if (prefix !in 1..30) return emptyList()
        val effective = if (prefix < 24) 24 else prefix
        val mask = (0xFFFFFFFFL shl (32 - effective)) and 0xFFFFFFFFL
        val network = own and mask
        val broadcast = network or (mask.inv() and 0xFFFFFFFFL)
        val out = ArrayList<String>()
        var a = network + 1
        while (a < broadcast && out.size < MAX_CANDIDATES) {
            if (a != own) out += formatV4(a)
            a++
        }
        return out
    }

    /** [candidates] ohne die Adressen in [own] (eigene Adressen des Handys) */
    fun without(candidates: List<String>, own: Set<String>): List<String> = candidates.filter { it !in own }

    /** Alle IPv4-Adressen aller Netzschnittstellen des Handys; nicht lesbar = leer */
    private fun deviceAddresses(): Set<String> = try {
        java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<java.net.Inet4Address>()
            .mapNotNull { it.hostAddress }.toSet()
    } catch (e: Exception) {
        emptySet()
    }

    /** Sortierschlüssel einer IPv4-Adresse (numerisch); Nicht-Adressen kommen zuletzt */
    private fun order(host: String): Long = parseV4(host) ?: Long.MAX_VALUE

    /**
     * Anzeigename eines Treffers: der rückwärts aufgelöste Name, sonst der Rechnername aus der Challenge (SYNC-20261128-725),
     * sonst null. Nur für die Anzeige: fälschbar und ohne Einfluss auf die Wiedererkennung.
     */
    fun displayName(found: Found): String? = found.name ?: found.names?.netBios

    // ---- Ablauf (rein, mit austauschbarem Prüfer) --------------------------------------------------------------------

    /** Zeigt der Fehler, dass das System den Zugriff aufs lokale Netz verweigert? (Berechtigung fehlt: EPERM bzw. SecurityException) */
    fun isPermissionDenied(e: Throwable): Boolean =
        generateSequence(e) { it.cause?.takeIf { c -> c !== it } }.take(6).any {
            it is SecurityException || it.message.orEmpty().let { m -> m.contains("EPERM") || m.contains("Operation not permitted", ignoreCase = true) }
        }

    /**
     * Prüft alle [candidates] mit [probe] (null = kein SMB-Gerät), begrenzt gleichzeitig ([concurrency]), abbrechbar (Abbruch der
     * Coroutine bricht die Suche ab, es bleibt nichts zurück). [onProgress] erhält (geprüft, gesamt). Eine verweigernde Prüfung
     * ([isPermissionDenied]) setzt [Scan.denied] und zählt als kein Treffer. Treffer mit Windows-Merkmal zuerst, innerhalb beider
     * Gruppen nach Adresse sortiert (SYNC-20261128-725).
     */
    suspend fun scan(
        candidates: List<String>,
        concurrency: Int = CONCURRENCY,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        probe: suspend (String) -> Found?,
    ): Scan = coroutineScope {
        val gate = Semaphore(concurrency.coerceAtLeast(1))
        val denied = AtomicBoolean(false)
        val done = AtomicInteger()
        val jobs = candidates.map { host ->
            async {
                val r = gate.withPermit {
                    try {
                        probe(host)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (isPermissionDenied(e)) denied.set(true)
                        null
                    }
                }
                onProgress(done.incrementAndGet(), candidates.size)
                r
            }
        }
        val found = jobs.mapNotNull { it.await() }.sortedWith(compareBy<Found> { !it.windows }.thenBy { order(it.host) })
        Scan(found, denied.get(), done.get())
    }

    // ---- Netz und echter Prüfer (Android) --------------------------------------------------------------------------

    /** Adresse und Präfix des aktiven Netzes, nur wenn es ein WLAN ist (kein Mobilfunk, kein VPN); sonst null */
    fun localNet(context: Context): LocalNet? {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val net = cm.activeNetwork ?: return null
        val caps = cm.getNetworkCapabilities(net) ?: return null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return null
        val lp = cm.getLinkProperties(net) ?: return null
        val a = lp.linkAddresses.firstOrNull { it.address is java.net.Inet4Address } ?: return null
        return LocalNet(a.address.hostAddress ?: return null, a.prefixLength)
    }

    /**
     * Prüft eine Adresse: Port 445 mit kurzem Zeitlimit, dann aushandeln und die erste Anmeldenachricht ohne Benutzerdaten
     * (keine Anmeldung, keine Zugangsdaten). Ein Name wird, soweit ermittelbar, rückwärts aufgelöst (mit Zeitlimit), sonst null.
     * Verweigert das System den Zugriff, wird der Fehler weitergegeben.
     */
    suspend fun probe(host: String): Found? = withContext(Dispatchers.IO) {
        val reachable = try {
            java.net.Socket().use { it.connect(java.net.InetSocketAddress(host, 445), CONNECT_TIMEOUT_MS) }
            true
        } catch (e: Exception) {
            if (isPermissionDenied(e)) throw e
            false
        }
        if (!reachable) return@withContext null
        val neg = SmbSession.probePc(host) ?: return@withContext null
        val name = withTimeoutOrNull(NAME_TIMEOUT_MS) {
            try { java.net.InetAddress.getByName(host).canonicalHostName.takeIf { it.isNotBlank() && it != host } } catch (e: Exception) { null }
        }
        Found(host, neg.guid, name, neg.names, neg.windows)
    }

    /** Sucht im WLAN des Handys. Nur auf Antippen aufrufen. */
    suspend fun search(context: Context, onProgress: (Int, Int) -> Unit = { _, _ -> }): Outcome {
        val net = localNet(context) ?: return Outcome.NoWifi
        // SYNC-20261126-589 B5: nicht nur die WLAN-Adresse, alle Adressen des Handys auslassen (weitere Schnittstellen antworten sonst als «PC»)
        val result = scan(without(candidates(net.address, net.prefix), deviceAddresses()), onProgress = onProgress) { probe(it) }
        return if (result.denied && result.found.isEmpty()) Outcome.NoPermission else Outcome.Done(result.found)
    }

    // ---- «PC neu suchen» nach IP-Wechsel (rein) -----------------------------------------------------------------------

    /** Entscheidung nach der Suche für ein Profil mit gelernter PC-Kennung */
    sealed class Rediscover {
        /** Kein Gerät mit dieser Kennung gefunden: Meldung, keine Änderung */
        data object None : Rediscover()
        /** Mehr als ein Gerät mit dieser Kennung: Meldung, keine Änderung */
        data class Multiple(val hosts: List<String>) : Rediscover()
        /** Das Gerät antwortet noch unter der gespeicherten Adresse: nichts zu ändern */
        data class Unchanged(val host: String) : Rediscover()
        /** Genau ein Gerät mit der gespeicherten Kennung unter einer anderen Adresse: nach Bestätigung übernehmen */
        data class Moved(val oldHost: String, val found: Found) : Rediscover()
    }

    /**
     * Angeboten wird nur ein Treffer, dessen Kennung der gespeicherten entspricht (SYNC-20261125-580, 2b) oder der bei anderer
     * (lesbarer) Kennung denselben Rechnernamen nennt (SYNC-20261126-627, [savedNames]) und Windows meldet (SYNC-20261126-639);
     * immer nur bei genau einem Treffer.
     */
    fun decideRediscover(found: List<Found>, savedGuid: String, savedHost: String, savedNames: PcNames? = null): Rediscover {
        val guid = PcIdentity.normalize(savedGuid) ?: return Rediscover.None
        val hits = found.filter { f ->
            val seen = PcIdentity.normalize(f.guid) ?: return@filter false
            seen == guid || (savedNames != null && f.windows && f.names != null &&
                PcIdentity.namesMatch(savedNames.netBios, savedNames.dns, f.names.netBios, f.names.dns))
        }
        return when {
            hits.isEmpty() -> Rediscover.None
            hits.size > 1 -> Rediscover.Multiple(hits.map { it.host })
            PcIdentity.normalizeHost(hits[0].host) == PcIdentity.normalizeHost(savedHost) -> Rediscover.Unchanged(hits[0].host)
            else -> Rediscover.Moved(savedHost, hits[0])
        }
    }
}

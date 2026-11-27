package com.sync2pc.app.sync

import com.sync2pc.app.data.Profile
import com.sync2pc.app.smb.SmbTarget

/**
 * Host-Wechsel nach «PC neu suchen» (SYNC-20261125-580, Teil 2c): Host im Ziel (`smbPath`) und `pcGuidHost` aller Profile mit gleichem
 * altem Host und gleicher gelernter Kennung auf die neue Adresse setzen (wie beim Neuvertrauen in DEC-204 Punkt 3). Rein, ohne Datenbank;
 * die DAO schreibt das Ergebnis in einer Transaktion. Danach gilt die normale Prüfung in `open`: die Kennung muss an der neuen Adresse stimmen.
 */
object PcMove {
    /** Ein Profil vor und nach dem Wechsel */
    data class Change(val before: Profile, val after: Profile)

    /** Meldungen, die nach dem Wechsel für die geänderten Profile erledigt sind (SYNC-20261126-620); alle anderen bleiben */
    val OBSOLETE_PROBLEMS = setOf(ProblemKind.PC_UNREACHABLE, ProblemKind.PC_UNRECOGNISED)

    /**
     * Profile, die ein gemeinsamer Zustand (Wartezustand, Überspring-Grund der Statuskarte) nach dem Wechsel noch betrifft. Leer = er
     * entfällt; sonst bleibt er, und nur diese Profile werden weiter vermerkt, damit er auch nach nacheinander übernommenen PCs entfällt
     * (SYNC-20261126-622). null = nicht bekannt, welche Profile er betrifft ([affected] leer): er bleibt unverändert.
     */
    fun stillAffected(affected: Set<Long>, changed: Set<Long>): Set<Long>? = if (affected.isEmpty()) null else affected - changed

    /**
     * Kennung, mit der «PC neu suchen» für dieses Profil angeboten wird: nur wenn der Host eine IPv4-Adresse ist (ein Hostname bliebe bei
     * DHCP gültig und würde sonst durch eine Adresse ersetzt) und eine Kennung für genau diesen Host gelernt ist; sonst null
     */
    fun searchGuid(p: Profile): String? {
        val host = SmbTarget.hostOf(p.smbPath) ?: return null
        if (!IPV4.matches(host)) return null
        return PcIdentity.storedFor(p.pcGuid, p.pcGuidHost, host)
    }

    private val IPV4 = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    /** Ersetzt nur den Host (erstes Segment) im Zielpfad, Schreibweise des Rests und führende Trenner/Präfix «smb:» bleiben */
    fun replaceHost(smbPath: String, newHost: String): String {
        val m = Regex("""^(\s*(?:smb:)?[\\/]*)([^\\/]+)(.*)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).matchEntire(smbPath)
            ?: return smbPath
        return m.groupValues[1] + newHost.trim() + m.groupValues[3]
    }

    /**
     * Profile, die der Wechsel betrifft: Fotos- und Ordner-Profile mit Host [oldHost] und gelernter Kennung [guid] für genau diesen Host
     * ([PcIdentity.storedFor]). Eine Kennung, die zu einem anderen Host gelernt wurde, zählt nicht. Leere Liste, wenn die Eingaben ungültig sind.
     */
    fun plan(profiles: List<Profile>, oldHost: String, guid: String, newHost: String): List<Change> {
        val g = PcIdentity.normalize(guid) ?: return emptyList()
        if (newHost.isBlank() || PcIdentity.normalizeHost(oldHost) == PcIdentity.normalizeHost(newHost)) return emptyList()
        return profiles.mapNotNull { p ->
            val host = SmbTarget.hostOf(p.smbPath) ?: return@mapNotNull null
            if (PcIdentity.normalizeHost(host) != PcIdentity.normalizeHost(oldHost)) return@mapNotNull null
            if (PcIdentity.storedFor(p.pcGuid, p.pcGuidHost, oldHost) != g) return@mapNotNull null
            Change(p, p.copy(smbPath = replaceHost(p.smbPath, newHost), pcGuidHost = PcIdentity.normalizeHost(newHost)))
        }
    }
}

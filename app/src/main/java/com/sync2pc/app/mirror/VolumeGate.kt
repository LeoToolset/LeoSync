package com.sync2pc.app.mirror

import android.content.Context
import com.sync2pc.app.data.Profile
import com.sync2pc.app.smb.SmbSession
import com.sync2pc.app.sync.PcAccess

/** Gemerkte Laufwerks-Kennzeichen und offene Entscheidung je Profil ([GuardStore]; in Tests ein Fake) */
interface VolumeMemory {
    fun get(profileId: Long): Guard?
    fun set(g: Guard)
    fun volume(profileId: Long): Pair<String, Long>?
    fun volumeId(profileId: Long): Pair<String, String>?
    fun rememberVolume(profileId: Long, fingerprint: String, stamp: Long?, id: String?, replace: Boolean = false)
    fun noteVolumeCheck(profileId: Long, line: String)
    /** Das Laufwerk, wegen dem angehalten wurde: nur dieses gilt nach «weiter» als bestätigt */
    fun noteHaltedVolume(profileId: Long, seen: SeenVolume)
    fun haltedVolume(profileId: Long): SeenVolume?
    fun clearHaltedVolume(profileId: Long)
    fun acceptVolumeOnce(profileId: Long)
    fun takeVolumeAccept(profileId: Long): Boolean
}

/** Beim Anhalten gesehene Kennzeichen; [stamp]/[id] null = nicht lesbar */
data class SeenVolume(val fingerprint: String, val stamp: Long?, val id: String?)

/**
 * Der Einstieg zur Freigabe hat angehalten bzw. dazu ist noch eine Entscheidung offen. Bewusst keine [java.io.IOException]
 * und kein Netzwerkfehler: Wiederholen ändert nichts, nur der Benutzer. [textId] = Meldung ausserhalb eines Laufs (mit
 * dem Profilnamen).
 */
open class ShareHaltException(val guard: Guard, val profileName: String, @androidx.annotation.StringRes val textId: Int) : Exception() {
    override val message: String get() = com.sync2pc.app.l10n.str(textId, profileName)
}

/** Hinter der Freigabe liegt ein anderes Laufwerk (B12) */
class VolumeChangedException(guard: Guard, profileName: String) :
    ShareHaltException(guard, profileName, com.sync2pc.app.R.string.vol_stopped)

/**
 * Laufwerksprüfung B12 (SYNC-20261114-341) für beide Profiltypen und alle Wege mit Dateioperationen oder Löschfreigaben
 * (SYNC-20261126-639 Teil C). Die Regel selbst steht in [VolumeCheck.decide].
 */
object VolumeGate {
    /** Lesen, Entscheiden und Merken dürfen sich bei parallelen Verbindungen nicht überschneiden (einmalige Antwort «übernehmen») */
    private val lock = Any()

    /**
     * Der Einstieg für jeden Weg mit Dateioperationen: Sitzung öffnen, Laufwerk prüfen und danach bei Fotoprofilen den
     * Zielordner ([TargetFolderGate]). Hält eine Prüfung an, wird die Sitzung geschlossen und [ShareHaltException] geworfen.
     * Ein Netzfehler während der Prüfungen geht nach aussen (Verbindungsfehler). Ohne Prüfung bleibt [SmbSession.open] nur für
     * Wege ohne Dateioperation (Profil-Editor, Prüfverbindungen; Aufzählung im Test VolumeGatePathsTest).
     */
    fun openChecked(context: Context, profile: Profile, access: PcAccess, dryRun: Boolean = false): SmbSession {
        val session = SmbSession.open(profile, access)
        try {
            val memory = GuardStore(context)
            check(memory, profile, dryRun, { session.volumeStamp() }, { session.volumeId() }, { session.rootVolumeId() })
            TargetFolderGate.check(memory, profile, dryRun,
                hasBackups = { com.sync2pc.app.data.AppDatabase.get(context).dao().verifiedCountBlocking(profile.id) > 0 },
                hasContent = { TargetFolderGate.hasContent(session) })
        } catch (e: Throwable) {
            try { session.close() } catch (ignored: Exception) {}
            throw e
        }
        return session
    }

    /**
     * Antwort «Ist das richtige Laufwerk – weiter»: Übernommen wird sofort genau das Laufwerk, wegen dem angehalten wurde. Ein
     * später antwortendes drittes Laufwerk hält wieder an, auch wenn bis dahin keine Verbindung zustande kam (Fotoprofil ohne
     * neue Dateien). Nur ohne gespeicherte Kennzeichen (offene Frage aus 0.29.1 oder älter) übernimmt wie bisher einmal die
     * nächste Prüfung.
     */
    internal fun accept(memory: VolumeMemory, profileId: Long) {
        synchronized(lock) {
            val seen = memory.haltedVolume(profileId)
            if (seen == null) memory.acceptVolumeOnce(profileId)
            else {
                memory.rememberVolume(profileId, seen.fingerprint, seen.stamp, seen.id, replace = true)
                memory.clearHaltedVolume(profileId)
            }
        }
    }

    /** Wirft, solange die Frage «Anderes Laufwerk» offen ist: dann wird auch bei nicht erreichbarem PC nichts vorgemerkt */
    internal fun requireNoOpenQuestion(memory: VolumeMemory, profile: Profile) {
        if (memory.get(profile.id)?.kind == GuardKind.VOLUME_CHANGED)
            throw VolumeChangedException(Guard(profile.id, GuardKind.VOLUME_CHANGED), profile.name)
    }

    /**
     * Erstes Mal still merken, gleich = weiter, ohne lesbares Kennzeichen nie blockieren, abweichend = anhalten
     * (Schutzbremse [GuardKind.VOLUME_CHANGED]). [dryRun] (Simulation) meldet nur und schreibt nichts. Solange die Entscheidung
     * offen ist, bleibt jeder echte Weg angehalten, auch wenn inzwischen wieder das alte Laufwerk antwortet.
     */
    internal fun check(
        memory: VolumeMemory, profile: Profile, dryRun: Boolean, readStamp: () -> Long?, readId: () -> String?,
        /** Kennung am Freigabe-Stamm («r:»); nur gelesen, wenn «r:» gemerkt ist und der Zielordner inzwischen existiert */
        readRootId: () -> String?,
    ) {
        if (profile.id == 0L) return
        fun halt(): Nothing = throw VolumeChangedException(Guard(profile.id, GuardKind.VOLUME_CHANGED), profile.name)
        fun pending() = !dryRun && memory.get(profile.id)?.kind == GuardKind.VOLUME_CHANGED
        if (pending()) halt()
        val stamp = readStamp()
        val volId = readId() // SYNC-20261120-522: Seriennummer/Erstellungszeit des Datenträgers
        val fp = VolumeStamp.fingerprint(profile.smbPath, profile.remoteSubfolder)
        // Netzzugriff ausserhalb der Sperre: gemerkt «r:», jetzt «b:» -> zuerst Stamm mit Stamm vergleichen (SYNC-20261126-644)
        val rootNeeded = volId != null && VolumeStamp.isBase(volId) &&
            memory.volumeId(profile.id)?.let { it.first == fp && VolumeStamp.isRoot(it.second) } == true
        val rootId = if (rootNeeded) readRootId() else null
        synchronized(lock) {
            if (pending()) halt()
            val stored = memory.volume(profile.id)
            val storedId = memory.volumeId(profile.id)
            val stampStored = stored?.takeIf { it.first == fp }?.second
            val sameFpId = storedId?.takeIf { it.first == fp }?.second
            // Der gemerkte Wert wird immer mit dem aktuellen Wert derselben Ebene verglichen; die Zeit nie über die Ebenen
            val levels = VolumeLevels.of(sameFpId, volId, rootId, rootNeeded)
            val accept = !dryRun && memory.takeVolumeAccept(profile.id)
            val canAccept = accept && (stamp != null || volId != null)
            // Antwort «übernehmen» nicht verlieren, wenn jetzt kein Kennzeichen lesbar ist (sonst zweite Bestätigung nötig)
            if (accept && !canAccept) memory.acceptVolumeOnce(profile.id)
            val decided = if (levels.otherSerial) VolumeCheck.Action.HALT else VolumeCheck.decide(
                if (stampStored != null || levels.stored != null) fp else (stored?.first ?: storedId?.first),
                stampStored, levels.stored, fp, stamp, levels.now)
            val action = when {
                canAccept -> VolumeCheck.Action.REMEMBER
                // Gleich auf der Stamm-Ebene: jetzt die Kennung des Zielordners merken
                decided == VolumeCheck.Action.PROCEED && levels.rememberNew -> VolumeCheck.Action.REMEMBER
                else -> decided
            }
            // Zielordner fehlt, gemerkt ist seine Kennung: sie bleibt bestehen
            val idToRemember = if (levels.keepStored && !canAccept) null else volId
            // SYNC-20261121-543: Diagnose, warum die Rückfrage wiederkehrt (gemerkt gegen jetzt, je Prüfung; die Simulation schreibt nichts)
            if (!dryRun) memory.noteVolumeCheck(profile.id,
                "${System.currentTimeMillis()}|${action.name}|${if (canAccept) "ja" else "nein"}|${stampStored ?: ""}|${stamp ?: ""}|${sameFpId ?: ""}|${(if (rootNeeded) rootId else volId) ?: ""}")
            when (action) {
                VolumeCheck.Action.HALT -> {
                    if (!dryRun) {
                        memory.noteHaltedVolume(profile.id, SeenVolume(fp, stamp, volId))
                        memory.set(Guard(profile.id, GuardKind.VOLUME_CHANGED))
                    }
                    halt()
                }
                VolumeCheck.Action.REMEMBER -> if (!dryRun && (stamp != null || idToRemember != null))
                    memory.rememberVolume(profile.id, fp, stamp, idToRemember, replace = canAccept)
                VolumeCheck.Action.PROCEED -> {}
            }
        }
    }
}

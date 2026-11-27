package com.sync2pc.app.mirror

import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.ProfileType
import com.sync2pc.app.smb.RemoteStore

/** Zusätzlicher Merker zur Schutzbremse «PC-Ordner nicht gefunden» bei Fotoprofilen ([GuardStore]; in Tests ein Fake) */
interface TargetMemory {
    fun get(profileId: Long): Guard?
    fun set(g: Guard)
    /** Fingerabdruck des Ziels, für das «Ordner ist richtig, weiter» gilt; null = nicht beantwortet */
    fun emptyTargetAccepted(profileId: Long): String?
    fun acceptEmptyTarget(profileId: Long, fingerprint: String)
    fun clearEmptyTarget(profileId: Long)
}

/** Der Zielordner eines Fotoprofils fehlt oder ist leer, obwohl schon gesichert wurde (SYNC-20261126-644) */
class TargetMissingException(guard: Guard, profileName: String) :
    ShareHaltException(guard, profileName, com.sync2pc.app.R.string.folder_stopped)

/**
 * Schutzbremse «PC-Ordner nicht gefunden» für Fotoprofile (SYNC-20261126-644): Ist z. B. das Laufwerk mit dem Zielordner
 * nicht angeschlossen, darf nicht an seiner Stelle neu angelegt und gesichert werden, und eine fehlende Kopie darf nicht als
 * «Kopie fehlt» gelten. Hält an, wenn schon gesichert wurde und der Zielordner fehlt oder nichts ausser den eigenen Ordnern
 * der App enthält (auch ein leerer Einhängepunkt). Läuft im Einstieg [VolumeGate.openChecked] nach der Laufwerksprüfung.
 * Ordner-Profile haben ihre eigene Regel in [MirrorEngine].
 */
object TargetFolderGate {

    /** Reine Regel: anhalten? */
    fun mustHalt(hasBackups: Boolean, hasContent: Boolean, accepted: Boolean): Boolean = hasBackups && !hasContent && !accepted

    /**
     * Eine Datei wurde im Ziel gesichert (hochgeladen oder dort bestätigt vorhanden): Der Ordner hat nachweislich wieder
     * Inhalt, «Ordner ist richtig, weiter» ist erledigt. Nötig, weil ein Lauf seine Verbindungen vor dem ersten Upload
     * öffnet und danach oft keine Prüfung mehr folgt.
     */
    fun backupArrived(memory: TargetMemory, profileId: Long) {
        if (memory.emptyTargetAccepted(profileId) != null) memory.clearEmptyTarget(profileId)
    }

    /** Enthält der Zielordner etwas ausser den Papierkorb-Ordnern der App und Systemordnern ([NasSystemDirs])? Fehlt er: nein */
    fun hasContent(store: RemoteStore): Boolean {
        val base = store.path()
        return store.dirExists(base) && store.listDir(base).any { e ->
            !(e.isDirectory && MirrorEngine.isSkippedDir(e.name))
        }
    }

    fun check(memory: TargetMemory, profile: Profile, dryRun: Boolean, hasBackups: () -> Boolean, hasContent: () -> Boolean) {
        if (profile.id == 0L || profile.type() != ProfileType.PHOTOS) return
        fun halt(): Nothing = throw TargetMissingException(Guard(profile.id, GuardKind.REMOTE_MISSING), profile.name)
        // Solange die Entscheidung offen ist, ruht das Profil auf allen echten Wegen
        if (!dryRun && memory.get(profile.id)?.kind == GuardKind.REMOTE_MISSING) halt()
        val backups = hasBackups()
        val fingerprint = VolumeStamp.fingerprint(profile.smbPath, profile.remoteSubfolder)
        val accepted = memory.emptyTargetAccepted(profile.id) == fingerprint
        if (!backups && !accepted) return
        if (hasContent()) {
            // Der Ordner hat wieder Inhalt: die Bremse ist wieder scharf
            if (accepted && !dryRun) memory.clearEmptyTarget(profile.id)
            return
        }
        if (mustHalt(backups, hasContent = false, accepted = accepted)) {
            // Eine inzwischen offene Frage «Anderes Laufwerk» (parallele Verbindung) geht vor und wird nicht überschrieben
            if (!dryRun && memory.get(profile.id)?.kind != GuardKind.VOLUME_CHANGED)
                memory.set(Guard(profile.id, GuardKind.REMOTE_MISSING))
            halt()
        }
    }
}

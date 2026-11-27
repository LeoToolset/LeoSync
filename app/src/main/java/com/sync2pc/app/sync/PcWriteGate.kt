package com.sync2pc.app.sync

import com.hierynomus.mserref.NtStatus
import com.hierynomus.mssmb2.SMBApiException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Fehlendes Schreibrecht auf dem PC (SYNC-20261127-649). Fehlt es am Zielordner selbst, scheiterte sonst jede Datei einzeln:
 * Der Lauf hält dann mit EINER Meldung an. Bewusst keine [java.io.IOException] und kein Netzwerkfehler: Wiederholen ändert
 * nichts. [afterChanges]: In diesem Lauf wurde vorher schon etwas in den Papierkorb verschoben; die Meldung darf dann nicht
 * «Nichts wurde gelöscht» behaupten.
 */
class PcWriteDeniedException(val afterChanges: Boolean = false) : Exception() {
    @get:androidx.annotation.StringRes
    val messageId: Int
        get() = if (afterChanges) com.sync2pc.app.R.string.err_pc_write_denied_after_changes
        else com.sync2pc.app.R.string.err_pc_write_denied

    override val message: String get() = com.sync2pc.app.l10n.str(messageId)

    fun toMsg(): com.sync2pc.app.l10n.Msg = com.sync2pc.app.l10n.Msg.of(messageId)
}

/** NTSTATUS 0xC00000A2 (schreibgeschützter Datenträger); smbj führt ihn nicht in [NtStatus] */
internal const val STATUS_MEDIA_WRITE_PROTECTED = 0xC00000A2L

/** Hat der PC einen schreibenden Zugriff abgewiesen (Rechte oder schreibgeschützter Datenträger)? Auch als Ursache in der Kette. */
fun isWriteDenied(e: Throwable): Boolean =
    generateSequence(e) { t -> t.cause?.takeIf { it !== t } }.take(9).filterIsInstance<SMBApiException>().any {
        it.statusCode == NtStatus.STATUS_ACCESS_DENIED.value || it.statusCode == STATUS_MEDIA_WRITE_PROTECTED
    }

/**
 * Führt einen Schreibzugriff aus, vor dem der Sync-Stand schon vergessen wurde. Weist der PC ihn ab ([isWriteDenied], es ist
 * dort also nichts geschehen), stellt [restore] den Stand wieder her; bei jedem anderen Fehler bleibt er vergessen (sichere
 * Richtung: die Datei gilt als neu). Der Fehler geht immer weiter.
 */
suspend fun <T> restoreIfRefused(write: suspend () -> T, restore: suspend () -> Unit): T {
    return try {
        write()
    } catch (e: Exception) {
        if (isWriteDenied(e)) restore()
        throw e
    }
}

/**
 * Parallele Übertragungen mit Halt ohne Abbruch (SYNC-20261127-656): Wirft ein Arbeiter [PcWriteDeniedException], werden die
 * übrigen NICHT abgebrochen. Sie führen ihre laufende Datei zu Ende und beginnen wegen [stop] keine neue; erst dann geht der
 * Halt weiter. Ein Abbruch träfe sonst z. B. einen Download, dessen alte Handy-Fassung schon im Papierkorb liegt. Jeder
 * andere Fehler bricht wie bisher alle ab.
 */
suspend fun runWorkersFinishingOnHalt(count: Int, stop: AtomicBoolean, worker: suspend () -> Unit) {
    val halt = AtomicReference<PcWriteDeniedException?>(null)
    coroutineScope {
        repeat(count) {
            launch {
                try {
                    worker()
                } catch (e: PcWriteDeniedException) {
                    stop.set(true)
                    halt.compareAndSet(null, e)
                }
            }
        }
    }
    halt.get()?.let { throw it }
}

/**
 * Entscheidet je Lauf, ob ein abgewiesener Schreibzugriff den Lauf anhält: nur wenn die Prüfung des Zielordners eindeutig
 * «kein Schreibrecht» ergibt. Betrifft die Abweisung nur einzelne Dateien oder Unterordner, oder ist die Prüfung unklar,
 * läuft der Lauf wie bisher je Datei weiter. Das erste Ergebnis gilt für den ganzen Lauf; scheitert die Prüfung selbst
 * (Verbindung weg), wird beim nächsten abgewiesenen Zugriff erneut geprüft. Ändert nichts auf PC oder Handy.
 */
class PcWriteGate {
    private var checked = false
    private var denied = false
    private var wrote = false

    /** In diesem Lauf ist ein Schreibzugriff auf den PC gelungen: Das Konto darf schreiben, Abweisungen betreffen nur Teile */
    @Synchronized
    fun writeSucceeded() { wrote = true }

    /** [probe] = Schreibrecht des Zielordners: true vorhanden, false fehlt, null unklar */
    @Synchronized
    fun mustHalt(error: Throwable, probe: () -> Boolean?): Boolean {
        if (wrote || !isWriteDenied(error)) return false
        if (!checked) {
            val result = try { probe() } catch (e: Exception) { return false }
            checked = true
            denied = result == false
        }
        return denied
    }
}

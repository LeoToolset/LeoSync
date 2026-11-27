package com.sync2pc.app.mirror

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * SYNC-20261126-639 Teil C: Zählt die Wege auf, die eine PC-Sitzung öffnen. Jeder Weg mit Dateioperationen oder
 * Löschfreigaben geht über [VolumeGate.openChecked]. Ein neuer direkter Aufruf von `SmbSession.open` lässt diesen Test
 * scheitern: dann entweder `openChecked` verwenden oder den Weg hier mit Begründung (ohne Dateioperation) aufnehmen.
 */
class VolumeGatePathsTest {

    private val root = File("src/main/java/com/sync2pc/app")

    private fun calls(pattern: Regex): Map<String, Int> {
        assertTrue("Quellordner nicht gefunden: ${root.absolutePath}", root.isDirectory)
        return root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .associate { f -> f.name to f.readLines().sumOf { line -> if (line.trim().startsWith("*")) 0 else pattern.findAll(line).count() } }
            .filterValues { it > 0 }
    }

    @Test fun directOpenOnlyForPathsWithoutFileOperations() {
        assertEquals(
            mapOf(
                "VolumeGate.kt" to 1, // der geprüfte Einstieg selbst
                "MirrorGuard.kt" to 1, // Ordner-Stichprobe beim Speichern im Profil-Editor, nur lesend
                "PcLearner.kt" to 1, // PC-Kennung lernen, nur verbinden
                "SyncEngine.kt" to 1, // Prüfverbindung für den Verschlüsselungsstatus, nur verbinden
                "ProfileParts.kt" to 2, // Ordnerauswahl im Profil-Editor (SETUP)
            ),
            calls(Regex("""SmbSession\.open\(""")),
        )
    }

    @Test fun allFilePathsUseTheCheckedOpen() {
        assertEquals(
            mapOf(
                "MirrorEngine.kt" to 2,
                "SyncEngine.kt" to 5, // inkl. Prüfung nach «Erneut prüfen» ohne neue Dateien
                "DeletionManager.kt" to 1, // sweep und buildRequests
                "SpaceFreer.kt" to 1,
                "FolderFreer.kt" to 1,
                "RestoreManager.kt" to 1,
                "TrashCleaner.kt" to 1,
            ),
            calls(Regex("""VolumeGate\.openChecked\(""")),
        )
    }
}

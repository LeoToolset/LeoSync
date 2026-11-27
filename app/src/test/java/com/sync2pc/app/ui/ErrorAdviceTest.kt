package com.sync2pc.app.ui

import com.sync2pc.app.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** SYNC-20261122-564: Handlungsempfehlung im Verlauf unterscheidet «Speicher am PC voll» und «keine Schreibrechte» (DE und EN) */
class ErrorAdviceTest {
    @Test fun pcFullIsRecognisedInBothLanguages() {
        assertEquals(R.string.log_advice_pc_full, errorAdviceRes("✗ a.jpg: Auf dem PC ist kein Speicherplatz mehr frei."))
        assertEquals(R.string.log_advice_pc_full, errorAdviceRes("✗ a.jpg: The PC has no free storage left."))
    }

    @Test fun writeDeniedIsRecognisedInBothLanguages() {
        assertEquals(R.string.log_advice_write_denied, errorAdviceRes("✗ a.jpg: Keine Schreibrechte auf der Freigabe am PC. Erlaube dem Benutzer dort das Schreiben."))
        assertEquals(R.string.log_advice_write_denied, errorAdviceRes("✗ a.jpg: No write permission on the PC share. Allow the user to write there."))
    }

    /** SYNC-20261127-649: neuer Dateitext und die Meldung des Halts, wie sie in den Sprachdateien stehen */
    @Test fun currentWriteDeniedTextsFromTheResourceFilesAreRecognised() {
        for (dir in listOf("values", "values-de")) {
            fun text(name: String) = Regex("<string name=\"$name\">(.*?)</string>")
                .find(java.io.File("src/main/res/$dir/strings_engine.xml").readText())!!.groupValues[1]
            assertEquals(dir, R.string.log_advice_write_denied, errorAdviceRes("✗ a.jpg: " + text("err_friendly_write_denied")))
            for (halt in listOf("err_pc_write_denied", "err_pc_write_denied_after_changes"))
                assertEquals("$dir $halt", R.string.log_advice_write_halted, errorAdviceRes("Run failed: " + text(halt)))
        }
    }

    // SYNC-20261122-568: die Zeile je Datei ist eine Kennung (übersetzbar), kein fester Text
    @Test fun fileErrorIsAResourceIdNotAFixedText() {
        assertEquals(R.string.err_friendly_pc_full, com.sync2pc.app.sync.fileErrorId(java.io.IOException("STATUS_DISK_FULL")))
        assertEquals(R.string.err_friendly_write_denied, com.sync2pc.app.sync.fileErrorId(java.io.IOException("STATUS_ACCESS_DENIED")))
        assertEquals(null, com.sync2pc.app.sync.fileErrorId(IllegalStateException("unbekannt")))
    }

    @Test fun signingTextGetsItsOwnAdvice() {
        assertEquals(R.string.log_advice_signing, errorAdviceRes("Der PC signiert seine Antworten nicht mehr, früher tat er es."))
        assertEquals(R.string.log_advice_signing, errorAdviceRes("The PC no longer signs its replies, although it used to."))
    }

    @Test fun realSigningExceptionLineGetsSigningAdviceNotConnection() {
        assertEquals(R.string.log_advice_signing, errorAdviceRes("Run failed: SmbSigningRejectedException: Unsigned reply in signed SMB session rejected"))
    }

    /** SYNC-20261127-666: Bei PC-Identitätsfehlern steht kein Rat unter der Meldung (Texte aus den Sprachdateien) */
    @Test fun pcIdentityErrorsGetNoAdvice() {
        for (dir in listOf("values", "values-de")) {
            val xml = java.io.File("src/main/res/$dir/strings_engine.xml").readText()
            for (name in listOf("smb_err_pc_changed", "smb_err_pc_changed_unprotected", "smb_err_pc_unknown", "smb_err_pc_no_id")) {
                val text = Regex("<string name=\"$name\">(.*?)</string>").find(xml)!!.groupValues[1].replace("%1\$s", "pc")
                assertEquals("$dir $name", null, errorAdviceRes("Run failed: $text"))
            }
        }
    }

    @Test fun otherTextsKeepTheirAdvice() {
        assertEquals(R.string.log_advice_connection, errorAdviceRes("SocketTimeoutException: timeout"))
    }
}

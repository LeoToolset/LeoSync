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

    @Test fun otherTextsKeepTheirAdvice() {
        assertEquals(R.string.log_advice_connection, errorAdviceRes("SocketTimeoutException: timeout"))
    }
}

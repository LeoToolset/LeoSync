package com.sync2pc.app

import android.util.Base64
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sync2pc.app.data.CredentialCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * `CredentialCrypto` gegen den echten Android-Keystore (SYNC-20261111-163, S5, teilweise): Rundlauf und Verhalten bei
 * unbrauchbarem Chiffretext. Läuft nur auf Emulator/Gerät (`gradlew.bat connectedDebugAndroidTest`, QA).
 *
 * «Schlüssel im Keystore gelöscht» (R-SMB5, SYNC-20261111-207): Der Test nutzt einen eigenen Schlüsselnamen
 * (`CredentialCrypto.alias`) und löscht nur diesen Testschlüssel; der echte Schlüssel `sync2pc_credentials` und damit die
 * gespeicherten Passwörter der App bleiben unberührt.
 */
@RunWith(AndroidJUnit4::class)
class CredentialCryptoInstrumentedTest {

    /** Klartext oder "" (wenn nicht lesbar/nicht verfügbar): ersetzt die entfernte alte decrypt-Fassung */
    private fun dec(enc: String): String = (CredentialCrypto.decryptResult(enc) as? com.sync2pc.app.data.DecryptResult.Ok)?.plain.orEmpty()

    @Test
    fun roundTripReturnsOriginal() {
        val enc = CredentialCrypto.encrypt("qa-test-1 äöü")
        assertNotEquals("qa-test-1 äöü", enc)
        assertEquals("qa-test-1 äöü", dec(enc))
    }

    @Test
    fun emptyStaysEmpty() {
        assertEquals("", CredentialCrypto.encrypt(""))
        assertEquals("", dec(""))
    }

    @Test
    fun encryptingTwiceGivesDifferentCiphertexts() {
        assertNotEquals(CredentialCrypto.encrypt("x"), CredentialCrypto.encrypt("x"))
    }

    @Test
    fun garbageDecryptsToEmptyInsteadOfCrashing() {
        assertEquals("", dec("kein base64 !!"))
        assertEquals("", dec(Base64.encodeToString(ByteArray(5), Base64.NO_WRAP))) // kürzer als der IV
        assertEquals("", dec(Base64.encodeToString(ByteArray(40), Base64.NO_WRAP))) // Tag stimmt nicht
    }

    @Test
    fun deletedKeyMakesOldCiphertextUnreadableButEncryptingStillWorks() {
        val testAlias = "sync2pc_credentials_test_" + System.nanoTime()
        val original = CredentialCrypto.alias
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        try {
            CredentialCrypto.alias = testAlias
            val enc = CredentialCrypto.encrypt("geheim")
            assertEquals("geheim", dec(enc))
            assertTrue(ks.containsAlias(testAlias))

            ks.deleteEntry(testAlias) // simuliert: Schlüssel weg (Geräte-Reset, Sperrbildschirm-Wechsel …)
            assertEquals("", dec(enc)) // kein Absturz, Passwort nicht mehr lesbar

            // Neu verschlüsseln legt einen neuen Schlüssel an und funktioniert wieder
            val enc2 = CredentialCrypto.encrypt("neu")
            assertEquals("neu", dec(enc2))
            assertEquals("", dec(enc)) // das alte bleibt unlesbar
        } finally {
            CredentialCrypto.alias = original
            try { ks.deleteEntry(testAlias) } catch (ignored: Exception) {}
        }
    }

    @Test
    fun realKeyIsNotTouchedByTests() {
        assertEquals("sync2pc_credentials", CredentialCrypto.alias)
    }

    @Test
    fun tamperedCiphertextDecryptsToEmpty() {
        val bytes = Base64.decode(CredentialCrypto.encrypt("geheim"), Base64.NO_WRAP)
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        assertEquals("", dec(Base64.encodeToString(bytes, Base64.NO_WRAP)))
    }

    /** SYNC-20261114-334 (1): decryptResult unterscheidet «nicht lesbar» und erzeugt nie einen neuen Schlüssel */
    @Test
    fun decryptResultReportsUnreadableAndNeverCreatesAKey() {
        val testAlias = "sync2pc_credentials_test_" + System.nanoTime()
        val original = CredentialCrypto.alias
        val ks = java.security.KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        try {
            CredentialCrypto.alias = testAlias
            val enc = CredentialCrypto.encrypt("geheim")
            assertEquals(com.sync2pc.app.data.DecryptResult.Ok("geheim"), CredentialCrypto.decryptResult(enc))
            assertEquals(com.sync2pc.app.data.DecryptResult.Ok(""), CredentialCrypto.decryptResult(""))
            // verfälschter Chiffretext (Tag stimmt nicht) und zu kurzer Wert
            assertEquals(com.sync2pc.app.data.DecryptResult.Unreadable, CredentialCrypto.decryptResult(Base64.encodeToString(ByteArray(40), Base64.NO_WRAP)))
            assertEquals(com.sync2pc.app.data.DecryptResult.Unreadable, CredentialCrypto.decryptResult(Base64.encodeToString(ByteArray(5), Base64.NO_WRAP)))
            assertEquals(com.sync2pc.app.data.DecryptResult.Unreadable, CredentialCrypto.decryptResult("kein base64 !!"))
            // Schlüssel gelöscht: nicht lesbar, und es entsteht KEIN neuer Schlüssel
            ks.deleteEntry(testAlias)
            assertEquals(com.sync2pc.app.data.DecryptResult.Unreadable, CredentialCrypto.decryptResult(enc))
            assertTrue(!ks.containsAlias(testAlias))
        } finally {
            CredentialCrypto.alias = original
            try { ks.deleteEntry(testAlias) } catch (ignored: Exception) {}
        }
    }
}
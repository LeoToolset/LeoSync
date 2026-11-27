package com.sync2pc.app

import com.sync2pc.app.backup.ImportTrust
import com.sync2pc.app.data.Profile
import com.sync2pc.app.smb.PcLearnPeers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** SYNC-20261120-515: PC-Kennung aus dem Import nur bei bestätigter Datei; Mit-Lernen einmal je PC */
class ImportTrustTest {
    private val guid = "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
    private fun p(id: Long = 1, path: String = "\\\\192.0.2.3\\Fotos", user: String = "leo", domain: String = "", g: String = guid, gh: String = "192.0.2.3") =
        Profile(id = id, name = "P$id", smbPath = path, smbUser = user, smbDomain = domain, pcCheck = "GUID", pcGuid = g, pcGuidHost = gh)

    @Test fun verifiedFileKeepsPcId() {
        val r = ImportTrust.applyPcTrust(p(), verified = true)
        assertEquals(guid, r.pcGuid); assertEquals("192.0.2.3", r.pcGuidHost)
    }

    @Test fun unverifiedFileClearsPcIdAndHostButNothingElse() {
        val o = p(domain = "HOME")
        val r = ImportTrust.applyPcTrust(o, verified = false)
        assertEquals("", r.pcGuid); assertEquals("", r.pcGuidHost)
        assertEquals(o.copy(pcGuid = "", pcGuidHost = ""), r)   // pcCheck, Ziel, Benutzer, alles übrige bleibt
        assertEquals("GUID", r.pcCheck)
        assertEquals(o.smbPath, r.smbPath); assertEquals(o.smbUser, r.smbUser); assertEquals(o.id, r.id)
    }

    // SYNC-20261126-627: Rechnernamen folgen dem Vertrauen in die Kennung
    @Test fun pcNamesAreKeptOnlyFromVerifiedFile() {
        val o = p().copy(pcName = "PC-LEO", pcDnsName = "pc-leo.fritz.box")
        assertEquals(o, ImportTrust.applyPcTrust(o, verified = true))
        val r = ImportTrust.applyPcTrust(o, verified = false)
        assertEquals("", r.pcName); assertEquals("", r.pcDnsName)
        assertEquals(o.copy(pcGuid = "", pcGuidHost = "", pcName = "", pcDnsName = ""), r)
    }

    @Test fun pcKnownOnlyWithIdForTheHostOfThePath() {
        assertTrue(ImportTrust.pcKnown(p()))
        assertFalse(ImportTrust.pcKnown(p(g = "", gh = "")))
        assertFalse(ImportTrust.pcKnown(p(gh = "198.51.100.9")))        // Kennung gehört zu einem anderen Host
        assertFalse(ImportTrust.pcKnown(p(path = "")))
        assertTrue(ImportTrust.pcKnown(p(path = "smb://192.0.2.3/Fotos")))
    }

    @Test fun confirmListCoversTargetsWithoutKnownPc() {
        assertFalse(ImportTrust.needsPcConfirm(ImportTrust.applyPcTrust(p(), true)))
        assertTrue(ImportTrust.needsPcConfirm(ImportTrust.applyPcTrust(p(), false)))
        assertFalse(ImportTrust.needsPcConfirm(ImportTrust.applyPcTrust(p(path = ""), false)))   // kein Ziel, nichts zu bestätigen
    }

    @Test fun passwordLineOnlyForKnownPc() {
        val known = ImportTrust.applyPcTrust(p(), true)
        val unknown = ImportTrust.applyPcTrust(p(), false)
        assertTrue(ImportTrust.needsPasswordOnly(known, passwordMissing = true))
        assertFalse(ImportTrust.needsPasswordOnly(known, passwordMissing = false))
        assertFalse(ImportTrust.needsPasswordOnly(unknown, passwordMissing = true))   // steht unter «PC bestätigen»
        assertFalse(ImportTrust.needsPasswordOnly(known.copy(smbUser = ""), passwordMissing = true))
    }

    @Test fun targetAndUserTexts() {
        assertEquals("\\\\192.0.2.3\\Fotos", ImportTrust.target(p()))
        assertEquals("\\\\192.0.2.3\\Fotos", ImportTrust.target(p(path = "smb://192.0.2.3/Fotos/Unter")))
        assertEquals("\\\\nas", ImportTrust.target(p(path = "\\\\nas")))
        assertEquals("", ImportTrust.target(p(path = "")))
        assertEquals("leo", ImportTrust.user(p()))
        assertEquals("HOME\\leo", ImportTrust.user(p(domain = "HOME")))
        assertEquals("", ImportTrust.user(p(user = "", domain = "HOME")))
    }

    // ---- Mit-Lernen einmal je PC ----
    @Test fun peersAreSameHostProfilesWithEmptyIdOnly() {
        val src = p(id = 1, g = "", gh = "")
        val same = p(id = 2, path = "\\\\192.0.2.3\\Daten", g = "", gh = "")
        val sameCase = p(id = 3, path = "\\\\NAS\\a", g = "", gh = "").let { it }
        val other = p(id = 4, path = "\\\\198.51.100.9\\Fotos", g = "", gh = "")
        val hasId = p(id = 5, path = "\\\\192.0.2.3\\X")                       // hat schon eine Kennung: nie überschreiben
        val noPath = p(id = 6, path = "", g = "", gh = "")
        val upper = p(id = 7, path = "smb://192.0.2.3/Y", g = "", gh = "")
        val ids = PcLearnPeers.ids(listOf(src, same, sameCase, other, hasId, noPath, upper), sourceId = 1, host = "192.0.2.3")
        assertEquals(listOf(2L, 7L), ids)
        assertEquals(listOf(3L), PcLearnPeers.ids(listOf(src, sameCase), 1, "nas"))      // Host normalisiert (Gross-/Kleinschreibung)
        assertEquals(emptyList<Long>(), PcLearnPeers.ids(listOf(src, same), 1, ""))
    }
}
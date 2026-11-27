package com.sync2pc.app

import com.sync2pc.app.backup.BackupCodec
import com.sync2pc.app.backup.BackupContent
import com.sync2pc.app.backup.BackupException
import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.data.FolderMapping
import com.sync2pc.app.data.MirrorState
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.SyncedFile
import com.sync2pc.app.sync.SpaceFreer
import com.sync2pc.app.sync.StaleCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupCodecTest {
    private val fast = 1_000 // wenige PBKDF2-Runden, damit der Test schnell ist

    private fun content() = BackupContent(
        appVersion = "0.2.0", createdAt = 1_700_000_000_000,
        settings = mapOf("homeCountryIso" to "CH", "parallelUploads" to 3, "staleWarnEnabled" to true),
        profiles = listOf(
            Profile(id = 7, name = "Fotos", smbPath = "\\\\192.0.2.3\\Fotos", smbUser = "leo",
                smbPasswordEnc = "wird-nie-exportiert", sourceFolders = "DCIM/Camera/", trashRetentionDays = 14),
        ),
        passwords = mapOf(7L to "geheim123"),
        mappings = listOf(FolderMapping(7, "2026/10/EG", "10 - Ägypten", seen = true)),
        synced = listOf(SyncedFile(7, "DCIM/Camera/a.jpg", "content://x/1", 123, 456, "abc", "Fotos\\2026\\10\\a.jpg", 789, true)),
        mirrorStates = listOf(MirrorState(7, "doc.pdf", 1, 2, 3, 4, 5)),
    )

    @Test fun roundTripWithoutPassword() {
        val json = BackupCodec.encode(content(), exportPassword = null, iterations = fast)
        assertFalse(json.contains("geheim123"))
        assertFalse(json.contains("wird-nie-exportiert"))
        val p = BackupCodec.parse(json, null)
        assertFalse(p.encrypted)
        assertNull(p.passwordOk)
        assertTrue(p.content.passwords.isEmpty())
        val prof = p.content.profiles.single()
        assertEquals("Fotos", prof.name)
        assertEquals(14, prof.trashRetentionDays)
        assertEquals("", prof.smbPasswordEnc)
        assertEquals(content().mappings, p.content.mappings)
        assertEquals(content().synced, p.content.synced)
        assertEquals(content().mirrorStates, p.content.mirrorStates)
        assertEquals("CH", p.content.settings["homeCountryIso"])
        assertEquals(3, (p.content.settings["parallelUploads"] as Number).toInt())
    }

    @Test fun passwordsAreEncryptedAndRestored() {
        val json = BackupCodec.encode(content(), exportPassword = "Export!", iterations = fast)
        assertFalse(json.contains("geheim123"))
        val ok = BackupCodec.parse(json, "Export!")
        assertTrue(ok.encrypted)
        assertEquals(true, ok.passwordOk)
        assertEquals("geheim123", ok.content.passwords[7L])
    }

    @Test fun wrongOrMissingPasswordStillImportsProfiles() {
        val json = BackupCodec.encode(content(), exportPassword = "Export!", iterations = fast)
        for (pw in listOf("falsch", null)) {
            val p = BackupCodec.parse(json, pw)
            assertEquals(false, p.passwordOk)
            assertTrue(p.content.passwords.isEmpty())
            assertEquals(1, p.content.profiles.size)
        }
    }

    // ---- Format 2 (SYNC-20261120-506): Prüfsumme über den ganzen Inhalt ----
    private val guid = "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
    private fun protectedJson(): String {
        val p = content().profiles.single().copy(pcGuid = guid, pcGuidHost = "192.0.2.3")
        return BackupCodec.encode(content().copy(profiles = listOf(p)), "Export!", fast)
    }

    /** Ändert die gespeicherte Zeichenkette «payload» (der übrige Aufbau bleibt), ohne den Inhalt neu zu erzeugen */
    private fun withPayloadReplaced(json: String, from: String, to: String): String {
        val o = org.json.JSONObject(json)
        val payload = o.getString("payload")
        assertTrue(payload.contains(from))
        o.put("payload", payload.replace(from, to))
        return o.toString()
    }

    private fun assertRejected(json: String, pw: String?) {
        try { BackupCodec.parse(json, pw); fail("erwartet: BackupException") } catch (e: BackupException) { /* ok */ }
    }

    @Test fun format2RoundTripWithPassword() {
        val json = protectedJson()
        val o = org.json.JSONObject(json)
        assertEquals(2, o.getInt("version"))
        assertTrue(o.has("payload") && o.has("crypto") && o.has("mac"))
        assertFalse(json.contains("geheim123"))
        val p = BackupCodec.parse(json, "Export!")
        assertTrue(p.encrypted)
        assertEquals(true, p.passwordOk)
        assertEquals("geheim123", p.content.passwords[7L])
        val prof = p.content.profiles.single()
        assertEquals("\\\\192.0.2.3\\Fotos", prof.smbPath)
        assertEquals(guid, prof.pcGuid)
        assertEquals(content().mappings, p.content.mappings)
        assertEquals(content().synced, p.content.synced)
        assertEquals(content().mirrorStates, p.content.mirrorStates)
        assertEquals("CH", p.content.settings["homeCountryIso"])
        assertEquals("0.2.0", p.content.appVersion)
    }

    @Test fun format2WithoutPasswordIsPlainAndReadable() {
        val json = BackupCodec.encode(content(), null, fast)
        val o = org.json.JSONObject(json)
        assertEquals(2, o.getInt("version"))
        assertFalse(o.has("mac") || o.has("crypto"))
        assertEquals("Fotos", BackupCodec.parse(json, null).content.profiles.single().name)
    }

    @Test fun tamperedTargetPathIsRejectedWithRightPassword() {
        assertRejected(withPayloadReplaced(protectedJson(), "192.0.2.3", "198.51.100.9"), "Export!")
    }

    @Test fun tamperedPcIdIsRejectedWithRightPassword() {
        assertRejected(withPayloadReplaced(protectedJson(), guid, "11111111-4f89-11d3-9a0c-0305e82c3301"), "Export!")
    }

    @Test fun removedChecksumIsRejectedWithRightPassword() {
        val o = org.json.JSONObject(protectedJson()); o.remove("mac")
        assertRejected(o.toString(), "Export!")
        val o2 = org.json.JSONObject(protectedJson()); o2.remove("mac"); o2.remove("payload")
        assertRejected(o2.toString(), "Export!")
    }

    @Test fun wrongChecksumIsRejectedWithRightPassword() {
        val o = org.json.JSONObject(protectedJson())
        o.put("mac", java.util.Base64.getEncoder().encodeToString(ByteArray(32)))
        assertRejected(o.toString(), "Export!")
        o.put("mac", "kein base64 !!")
        assertRejected(o.toString(), "Export!")
    }

    @Test fun tamperedFileWithWrongOrNoPasswordStillBehavesLikeUnprotected() {
        val t = withPayloadReplaced(protectedJson(), "192.0.2.3", "198.51.100.9")
        for (pw in listOf("falsch", null)) {
            val p = BackupCodec.parse(t, pw)
            assertEquals(false, p.passwordOk)
            assertTrue(p.content.passwords.isEmpty())
            assertEquals(1, p.content.profiles.size)
        }
    }

    @Test fun downgradeToFormat1YieldsNoPasswords() {
        val o = org.json.JSONObject(protectedJson())
        val body = org.json.JSONObject(o.getString("payload"))
        o.remove("payload"); o.remove("mac"); o.put("version", 1)
        body.keys().forEach { k -> o.put(k, body.get(k)) }
        val p = BackupCodec.parse(o.toString(), "Export!") // Prüfwert und Passwörter sind an Format 2 gebunden (AAD)
        assertTrue(p.content.passwords.isEmpty())
        assertEquals(false, p.passwordOk)
        assertEquals(1, p.content.profiles.size)
    }

    @Test fun format1FileStaysReadableWithPasswords() {
        val salt = ByteArray(16) { it.toByte() }
        val k = BackupCodec.deriveKey("Export!", salt, fast)
        val b64 = java.util.Base64.getEncoder()
        val json = org.json.JSONObject().apply {
            put("format", "leosync-backup"); put("version", 1); put("app", "0.9.0")
            put("crypto", org.json.JSONObject().apply {
                put("kdf", "PBKDF2WithHmacSHA256"); put("iterations", fast); put("salt", b64.encodeToString(salt))
                put("check", BackupCodec.encrypt(k, "LeoSync"))
            })
            put("profiles", org.json.JSONArray().put(org.json.JSONObject().apply {
                put("id", 7); put("name", "Alt"); put("password", BackupCodec.encrypt(k, "altpw"))
            }))
        }.toString()
        val p = BackupCodec.parse(json, "Export!")
        assertEquals(true, p.passwordOk)
        assertEquals("altpw", p.content.passwords[7L])
        assertEquals(false, BackupCodec.parse(json, "falsch").passwordOk)
    }

    @Test fun flatContentWithCopiedCryptoIsRejectedWithRightPassword() {   // Review 506, Testluecke 1
        val o = org.json.JSONObject(protectedJson())
        val body = org.json.JSONObject(o.getString("payload"))
        o.remove("payload"); o.remove("mac")
        body.keys().forEach { k -> o.put(k, body.get(k)) }
        assertRejected(o.toString(), "Export!")
    }

    @Test fun cryptoRemovedGivesNoPasswordsAndNoForeignPayloadProfiles() {   // Review 506, Testluecke 2
        val o = org.json.JSONObject(protectedJson()); o.remove("crypto")
        val p = BackupCodec.parse(o.toString(), "Export!")
        assertTrue(p.content.passwords.isEmpty())
        assertTrue(p.content.profiles.isEmpty())
    }

    @Test fun missingOrBrokenCryptoFieldsAreBackupExceptions() {   // Review 506, LOW-2
        for (field in listOf("iterations", "salt", "check")) {
            val o = org.json.JSONObject(protectedJson()); o.getJSONObject("crypto").remove(field)
            assertRejected(o.toString(), "Export!")
        }
        val o = org.json.JSONObject(protectedJson()); o.getJSONObject("crypto").put("salt", "kein base64 !!")
        assertRejected(o.toString(), "Export!")
    }

    @Test fun iterationsAboveLimitAreRejected() {
        val o = org.json.JSONObject(protectedJson())
        o.getJSONObject("crypto").put("iterations", BackupCodec.MAX_ITERATIONS + 1)
        assertRejected(o.toString(), "Export!")
        assertRejected(o.toString(), null) // auch ohne Passwort: keine präparierte Datei annehmen
        o.getJSONObject("crypto").put("iterations", 0)
        assertRejected(o.toString(), "Export!")
    }

    @Test fun iterationLimitIsOneMillion() {   // SYNC-20261120-515
        assertEquals(1_000_000, BackupCodec.MAX_ITERATIONS)
        val o = org.json.JSONObject(protectedJson())
        o.getJSONObject("crypto").put("iterations", 1_000_001)
        assertRejected(o.toString(), null)
        o.getJSONObject("crypto").put("iterations", 5_000_000) // früherer Grenzwert: jetzt abgelehnt
        assertRejected(o.toString(), null)
        o.getJSONObject("crypto").put("iterations", 1_000_000) // Grenze selbst gilt (ohne Passwort wird nichts abgeleitet)
        assertEquals(false, BackupCodec.parse(o.toString(), null).passwordOk)
    }

    // ---- «bestätigt» (SYNC-20261120-515): nur Format 2 + richtiger Schlüssel + geprüfte Prüfsumme ----
    @Test fun verifiedOnlyForFormat2WithRightPassword() {
        val json = protectedJson()
        val ok = BackupCodec.parse(json, "Export!")
        assertTrue(ok.verified); assertEquals(2, ok.formatVersion)
        assertFalse(BackupCodec.parse(json, "falsch").verified)
        assertFalse(BackupCodec.parse(json, null).verified)
        assertFalse(BackupCodec.parse(json, "").verified)
    }

    @Test fun flatFormat2FileIsNotVerified() {
        val p = BackupCodec.parse(BackupCodec.encode(content(), null, fast), null)
        assertFalse(p.verified)
        assertNull(p.passwordOk)
        // auch mit einem Export-Passwort angegeben: nichts zu prüfen, nicht bestätigt
        assertFalse(BackupCodec.parse(BackupCodec.encode(content(), null, fast), "Export!").verified)
    }

    @Test fun format2WithoutCryptoIsNotVerifiedEvenWithPassword() {
        val o = org.json.JSONObject(protectedJson()); o.remove("crypto")
        assertFalse(BackupCodec.parse(o.toString(), "Export!").verified)
    }

    @Test fun format1WithRightPasswordIsNotVerified() {
        val salt = ByteArray(16) { it.toByte() }
        val k = BackupCodec.deriveKey("Export!", salt, fast)
        val b64 = java.util.Base64.getEncoder()
        val json = org.json.JSONObject().apply {
            put("format", "leosync-backup"); put("version", 1); put("app", "0.9.0")
            put("crypto", org.json.JSONObject().apply {
                put("kdf", "PBKDF2WithHmacSHA256"); put("iterations", fast); put("salt", b64.encodeToString(salt))
                put("check", BackupCodec.encrypt(k, "LeoSync"))
            })
            put("profiles", org.json.JSONArray().put(org.json.JSONObject().apply {
                put("id", 7); put("name", "Alt"); put("password", BackupCodec.encrypt(k, "altpw"))
            }))
        }.toString()
        val p = BackupCodec.parse(json, "Export!")
        assertEquals(true, p.passwordOk)      // Passwort richtig und übernommen ...
        assertEquals("altpw", p.content.passwords[7L])
        assertFalse(p.verified)               // ... aber nicht bestätigt: keine Prüfsumme
        assertEquals(1, p.formatVersion)
    }

    @Test fun downgradeToFormat1IsNotVerified() {
        val o = org.json.JSONObject(protectedJson())
        val body = org.json.JSONObject(o.getString("payload"))
        o.remove("payload"); o.remove("mac"); o.put("version", 1)
        body.keys().forEach { k -> o.put(k, body.get(k)) }
        assertFalse(BackupCodec.parse(o.toString(), "Export!").verified)
    }

    @Test fun verifiedRuleIsExplicit() {
        assertTrue(BackupCodec.verifiedFile(2, hasKey = true, macChecked = true))
        assertFalse(BackupCodec.verifiedFile(1, hasKey = true, macChecked = true))
        assertFalse(BackupCodec.verifiedFile(2, hasKey = false, macChecked = true))
        assertFalse(BackupCodec.verifiedFile(2, hasKey = true, macChecked = false))
    }

    @Test fun offWifiSwitchRoundTripsAsBoolean() {
        val c = content().copy(settings = mapOf("syncOffWifi" to true))
        val p = BackupCodec.parse(BackupCodec.encode(c, exportPassword = null, iterations = fast), null)
        assertEquals(true, p.content.settings["syncOffWifi"])
        val off = content().copy(settings = mapOf("syncOffWifi" to false))
        assertEquals(false, BackupCodec.parse(BackupCodec.encode(off, null, fast), null).content.settings["syncOffWifi"])
    }

    // SYNC-20261120-481: Heimatland «Kein Heimatland» ("") bleibt in der Sicherung erhalten; fehlender Schlüssel bleibt fehlend
    @Test fun homeCountryNoneRoundTripsAndAbsentStaysAbsent() {
        val none = BackupCodec.parse(BackupCodec.encode(content().copy(settings = mapOf("homeCountryIso" to "")), null, fast), null)
        assertEquals("", none.content.settings["homeCountryIso"])
        assertEquals("", com.sync2pc.app.data.HomeCountry.importValue(none.content.settings["homeCountryIso"]))
        val unset = BackupCodec.parse(BackupCodec.encode(content().copy(settings = mapOf("parallelUploads" to 2)), null, fast), null)
        assertFalse(unset.content.settings.containsKey("homeCountryIso"))
        assertNull(com.sync2pc.app.data.HomeCountry.importValue(unset.content.settings["homeCountryIso"]))
    }

    @Test fun backupWithoutOffWifiKeyLeavesItAbsent() {
        // Ältere Sicherung ohne den Schlüssel: kein Wert -> GlobalSettings.importFrom ändert die Einstellung nicht
        val p = BackupCodec.parse(BackupCodec.encode(content(), exportPassword = null, iterations = fast), null)
        assertFalse(p.content.settings.containsKey("syncOffWifi"))
    }

    @Test fun olderBackupGetsDefaults() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[{"id":1,"name":"Alt","smbPath":"\\\\pc\\x"}]}"""
        val p = BackupCodec.parse(json, null).content.profiles.single()
        assertEquals("Alt", p.name)
        assertEquals(Profile().trashRetentionDays, p.trashRetentionDays)
        assertEquals(Profile().profileType, p.profileType)
    }

    @Test fun pcRecognitionRoundTrips() {
        val g = "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
        val c = content().copy(profiles = listOf(content().profiles.single().copy(pcCheck = "BOTH", pcGuid = g, pcGuidHost = "192.0.2.3")))
        val p = BackupCodec.parse(BackupCodec.encode(c, exportPassword = null, iterations = fast), null).content.profiles.single()
        // seit 0.19.0 (SYNC-20261115-351): WIFI/BOTH aus der Sicherung werden als GUID gespeichert, die bekannte PC-Kennung bleibt
        assertEquals("GUID", p.pcCheck)
        assertEquals(g, p.pcGuid)
        assertEquals("192.0.2.3", p.pcGuidHost)
    }

    // SYNC-20261126-627: Rechnernamen zur PC-Kennung
    @Test fun pcNamesRoundTripAndFormatStaysVersion2() {
        val p = content().profiles.single().copy(pcGuid = guid, pcGuidHost = "192.0.2.3", pcName = "PC-LEO", pcDnsName = "pc-leo.fritz.box")
        for (pw in listOf(null, "Export!")) {
            val json = BackupCodec.encode(content().copy(profiles = listOf(p)), pw, fast)
            assertEquals(2, org.json.JSONObject(json).getInt("version"))
            val r = BackupCodec.parse(json, pw).content.profiles.single()
            assertEquals("PC-LEO", r.pcName)
            assertEquals("pc-leo.fritz.box", r.pcDnsName)
        }
    }

    @Test fun missingPcNamesAreEmptyAndPresentOnesAreTrimmed() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[
            {"id":1,"name":"Alt"},{"id":2,"name":"Neu","pcName":" PC-LEO ","pcDnsName":" pc-leo.fritz.box "},
            {"id":3,"name":"Null","pcName":null,"pcDnsName":null}]}"""
        val p = BackupCodec.parse(json, null).content.profiles
        assertEquals(listOf("", "PC-LEO", ""), p.map { it.pcName })
        assertEquals(listOf("", "pc-leo.fritz.box", ""), p.map { it.pcDnsName })
    }

    @Test fun olderBackupWithoutPcRecognitionIsGuidWithoutKnownId() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[{"id":1,"name":"Alt","smbPath":"\\\\pc\\x"}]}"""
        val p = BackupCodec.parse(json, null).content.profiles.single()
        assertEquals("GUID", p.pcCheck) // wartet auf «Verbindung testen», bis eine PC-Kennung bekannt ist
        assertEquals("", p.pcGuid)
        assertEquals("", p.pcGuidHost)
    }

    @Test fun wifiNamesAndWifiModesFromOldBackupsAreIgnored() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[{"id":1,"name":"Alt","pcCheck":"WIFI","wifiSsids":"Heim\nHeim 5G"}]}"""
        val p = BackupCodec.parse(json, null).content.profiles.single()
        assertEquals("GUID", p.pcCheck)
        assertEquals("", p.wifiSsids)
    }

    @Test fun exportDoesNotWriteWifiNames() {
        val c = content()
        val json = BackupCodec.encode(c.copy(profiles = c.profiles.map { it.copy(wifiSsids = "Heim") }), exportPassword = null, iterations = fast)
        assertFalse(json.contains("wifiSsids"))
        assertFalse(json.contains("Heim"))
    }

    @Test fun pcRecognitionIsNormalisedOnImport() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[{"id":1,"name":"X","pcCheck":"guid","pcGuid":"{3F2504E0-4F89-11D3-9A0C-0305E82C3301}","pcGuidHost":" PC-Leo "}]}"""
        val p = BackupCodec.parse(json, null).content.profiles.single()
        assertEquals("GUID", p.pcCheck)
        assertEquals("3f2504e0-4f89-11d3-9a0c-0305e82c3301", p.pcGuid)
        assertEquals("pc-leo", p.pcGuidHost)
        // unbekannter Modus und Null-Kennung: GUID bzw. leer
        val bad = """{"format":"leosync-backup","version":1,"profiles":[{"id":1,"name":"X","pcCheck":"XYZ","pcGuid":"00000000-0000-0000-0000-000000000000"}]}"""
        val b = BackupCodec.parse(bad, null).content.profiles.single()
        assertEquals("GUID", b.pcCheck)
        assertEquals("", b.pcGuid)
    }

    @Test fun folderLayoutRoundTrips() {
        for (l in FolderLayout.entries) {
            val c = content().copy(profiles = listOf(content().profiles.single().copy(folderLayout = l.code)))
            val json = BackupCodec.encode(c, exportPassword = null, iterations = fast)
            assertTrue(json.contains("\"folderLayout\":\"${l.code}\""))
            val parsed = BackupCodec.parse(json, null).content
            assertEquals(l.code, parsed.profiles.single().folderLayout)
            assertTrue(parsed.rejectedProfiles.isEmpty())
        }
    }

    @Test fun olderBackupWithoutFolderLayoutIsMonthSuffix() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[{"id":1,"name":"Alt","smbPath":"\\\\pc\\x"}]}"""
        val c = BackupCodec.parse(json, null).content
        assertEquals("MONTH_SUFFIX", c.profiles.single().folderLayout)
        assertTrue(c.rejectedProfiles.isEmpty())
    }

    @Test fun unknownFolderLayoutProfileIsRejectedNotSilentlyV1() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[
            {"id":1,"name":"Neu","folderLayout":"YEAR_MONTH_DAY"},{"id":2,"name":"Ok","folderLayout":"COUNTRY_SUBFOLDER"},
            {"id":3,"name":"Leer","folderLayout":""}]}"""
        val c = BackupCodec.parse(json, null).content
        assertEquals(listOf("Ok"), c.profiles.map { it.name })
        assertEquals("COUNTRY_SUBFOLDER", c.profiles.single().folderLayout)
        assertEquals(listOf("Neu (YEAR_MONTH_DAY)", "Leer ()"), c.rejectedProfiles)
    }

    // SYNC-20261117-454: die neuen Codes sind seit 0.21.0 bekannt und werden gelesen (ältere Apps weisen sie ab)
    @Test fun newFolderLayoutCodesAreAccepted() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[
            {"id":1,"name":"A","folderLayout":"YEAR_ONLY"},{"id":2,"name":"B","folderLayout":"FLAT"},
            {"id":3,"name":"C","folderLayout":"MONTH_ONLY"},{"id":4,"name":"D","folderLayout":"YEAR_COUNTRY_SUFFIX"},
            {"id":5,"name":"E","folderLayout":"YEAR_COUNTRY_SUBFOLDER"}]}"""
        val c = BackupCodec.parse(json, null).content
        assertEquals(listOf("YEAR_ONLY", "FLAT", "MONTH_ONLY", "YEAR_COUNTRY_SUFFIX", "YEAR_COUNTRY_SUBFOLDER"),
            c.profiles.map { it.folderLayout })
        assertTrue(c.rejectedProfiles.isEmpty())
    }

    @Test fun smbEncryptionRoundTrips() {
        for (e in com.sync2pc.app.data.SmbEncryption.entries) {
            val c = content().copy(profiles = listOf(content().profiles.single().copy(smbEncryption = e.name)))
            val json = BackupCodec.encode(c, exportPassword = null, iterations = fast)
            assertTrue(json.contains("\"smbEncryption\":\"${e.name}\""))
            assertEquals(e.name, BackupCodec.parse(json, null).content.profiles.single().smbEncryption)
        }
    }

    @Test fun olderSmbEncryptionIsPreferredAndUnknownIsRequired() {
        val json = """{"format":"leosync-backup","version":1,"profiles":[
            {"id":1,"name":"Alt"},{"id":2,"name":"Neu","smbEncryption":"ULTRA"},{"id":3,"name":"Leer","smbEncryption":""},
            {"id":4,"name":"Req","smbEncryption":"REQUIRED"}]}"""
        val p = BackupCodec.parse(json, null).content.profiles
        assertEquals(listOf("PREFERRED", "REQUIRED", "PREFERRED", "REQUIRED"), p.map { it.smbEncryption }) // ULTRA (unbekannt) = REQUIRED
    }

    @Test fun rejectsForeignAndFutureFiles() {
        for (json in listOf("kein json", """{"format":"etwas"}""", """{"format":"leosync-backup","version":99}""")) {
            try { BackupCodec.parse(json, null); fail("erwartet: Fehler für $json") } catch (e: BackupException) { /* ok */ }
        }
    }

    @Test fun staleReminderRepeatsEveryThreeDays() {
        val day = 24L * 3600 * 1000
        val now = 100 * day
        assertTrue(StaleCheck.shouldNotify(now, 0))
        assertFalse(StaleCheck.shouldNotify(now, now - 2 * day))
        assertTrue(StaleCheck.shouldNotify(now, now - 3 * day))
    }

    @Test fun livePhotoPairsStayTogether() {
        data class F(val name: String, val group: String, val ok: Boolean)
        val files = listOf(F("a.jpg", "a", true), F("a.mp4", "a", false), F("b.jpg", "b", true), F("c.jpg", "c", true), F("c.mp4", "c", true))
        val kept = SpaceFreer.wholeGroups(files, { it.group }) { it.ok }.map { it.name }.toSet()
        assertEquals(setOf("b.jpg", "c.jpg", "c.mp4"), kept)
    }
}

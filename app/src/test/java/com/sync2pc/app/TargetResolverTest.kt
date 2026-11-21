package com.sync2pc.app

import com.sync2pc.app.data.FolderLayout
import com.sync2pc.app.data.FolderMapping
import com.sync2pc.app.sync.FolderNames
import com.sync2pc.app.sync.TargetResolver
import com.sync2pc.app.sync.TargetResolver.Resolution
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Zielordner je Ordnervorlage mit Fake-Freigabe (SYNC-20261109-084) */
class TargetResolverTest {
    private val names = mapOf("EG" to listOf("Ägypten", "Egypt"), "IT" to listOf("Italien", "Italy"))
    private val allNames = names.values.flatten().toSet()

    private fun resolver(
        share: FakeShare, layout: FolderLayout, mappings: FakeMappings = FakeMappings(),
        offline: Boolean = false, dryRun: Boolean = false,
    ) = TargetResolver(
        { share }, mappings, 1L, allNames, dryRun, offline,
        namesOfCountry = { names[it] ?: emptyList() }, layout = layout,
    )

    private fun TargetResolver.eg(month: Int = 6) = runBlocking { resolve(2026, month, "EG", "Ägypten") }
    private fun TargetResolver.home(month: Int = 6) = runBlocking { resolve(2026, month, null, null) }
    /** Pfad relativ zur Basis (SYNC-20261117-454) */
    private fun path(r: Resolution) = (r as Resolution.Folder).path
    /** Monats-Codes: Pfad unter dem Jahresordner "2026" (prüft, dass er dort liegt) */
    private fun folder(r: Resolution): String {
        val p = path(r)
        assertTrue(p, p.startsWith("2026\\"))
        return p.removePrefix("2026\\")
    }

    // ---- V1: unverändert --------------------------------------------------------------
    @Test fun v1_newFolders() {
        val r = resolver(FakeShare("Fotos"), FolderLayout.MONTH_SUFFIX)
        assertEquals("06 - Ägypten", folder(r.eg()))
        assertEquals("06", folder(r.home()))
    }

    @Test fun v1_existingStandardNameAlsoInOtherLanguage() {
        val share = FakeShare("Fotos").addDir("2026\\06 - Egypt")
        assertEquals("06 - Egypt", folder(resolver(share, FolderLayout.MONTH_SUFFIX).eg()))
    }

    @Test fun v1_renamedFolderAsksOncePerGroup() {
        val share = FakeShare("Fotos").addDir("2026\\06 Urlaub").addDir("2026\\06")
        val res = resolver(share, FolderLayout.MONTH_SUFFIX).eg() as Resolution.Ask
        assertEquals("2026/06/EG", res.groupKey)
        assertEquals("06 - Ägypten", res.defaultName)
        assertEquals(listOf("06 Urlaub"), res.candidates)   // "06" gilt als von der App erzeugt
    }

    @Test fun v1_mappingWithOnePathSegmentStaysValid() {
        val share = FakeShare("Fotos").addDir("2026\\06 Urlaub")
        val maps = FakeMappings()
        maps.map["1|2026/06/EG"] = FolderMapping(1L, "2026/06/EG", "06 Urlaub", seen = false)
        assertEquals("06 Urlaub", folder(resolver(share, FolderLayout.MONTH_SUFFIX, maps).eg()))
        assertTrue(maps.map["1|2026/06/EG"]!!.seen)
    }

    // ---- V2: Land\MM -----------------------------------------------------------------
    @Test fun v2_withCountryNewFolder() {
        assertEquals("Ägypten\\06", folder(resolver(FakeShare("Fotos"), FolderLayout.COUNTRY_FOLDER).eg()))
    }

    @Test fun v2_homeCountryOrNoGpsIsPlainMonth() {
        assertEquals("06", folder(resolver(FakeShare("Fotos"), FolderLayout.COUNTRY_FOLDER).home()))
    }

    @Test fun v2_countryFolderInOtherLanguageIsReused() {
        val share = FakeShare("Fotos").addDir("2026\\Egypt\\06")
        assertEquals("Egypt\\06", folder(resolver(share, FolderLayout.COUNTRY_FOLDER).eg()))
    }

    @Test fun v2_countryFolderCaseInsensitive() {
        val share = FakeShare("Fotos").addDir("2026\\ägypten")
        assertEquals("ägypten\\06", folder(resolver(share, FolderLayout.COUNTRY_FOLDER).eg()))
    }

    @Test fun v2_renamedMonthFolderInCountryFolderAsks() {
        val share = FakeShare("Fotos").addDir("2026\\Ägypten\\06 Hurghada")
        val res = resolver(share, FolderLayout.COUNTRY_FOLDER).eg() as Resolution.Ask
        assertEquals("2026/06/EG", res.groupKey)
        assertEquals("Ägypten\\06", res.defaultName)
        assertEquals(listOf("Ägypten\\06 Hurghada"), res.candidates)
    }

    @Test fun v2_renamedCountryFolderIsNotRecognisedAndNeverAsks() {
        val share = FakeShare("Fotos").addDir("2026\\Mein Aegypten\\06")
        assertEquals("Ägypten\\06", folder(resolver(share, FolderLayout.COUNTRY_FOLDER).eg()))
    }

    @Test fun v2_monthFolderInOtherCountryFolderDoesNotAsk() {
        val share = FakeShare("Fotos").addDir("2026\\Italien\\06 Rom")
        assertEquals("Ägypten\\06", folder(resolver(share, FolderLayout.COUNTRY_FOLDER).eg()))
    }

    @Test fun v2_homePhotosAskForRenamedMonthFolderInYear() {
        val share = FakeShare("Fotos").addDir("2026\\06 Sommer").addDir("2026\\Ägypten\\06")
        val res = resolver(share, FolderLayout.COUNTRY_FOLDER).home() as Resolution.Ask
        assertEquals("2026/06/-", res.groupKey)
        assertEquals(listOf("06 Sommer"), res.candidates)
    }

    @Test fun v2_mappingWithTwoSegments() {
        val share = FakeShare("Fotos").addDir("2026\\Ägypten\\06 Hurghada")
        val maps = FakeMappings()
        maps.map["1|2026/06/EG"] = TargetResolver.mapping(1L, "2026/06/EG", "Ägypten\\06 Hurghada")
        assertEquals("Ägypten\\06 Hurghada", folder(resolver(share, FolderLayout.COUNTRY_FOLDER, maps).eg()))
    }

    // ---- V3: MM\Land -----------------------------------------------------------------
    @Test fun v3_withCountryNewFolder() {
        assertEquals("06\\Ägypten", folder(resolver(FakeShare("Fotos"), FolderLayout.COUNTRY_SUBFOLDER).eg()))
    }

    @Test fun v3_homeCountryDirectlyInMonthFolder() {
        assertEquals("06", folder(resolver(FakeShare("Fotos"), FolderLayout.COUNTRY_SUBFOLDER).home()))
    }

    @Test fun v3_existingSubfolderInOtherLanguage() {
        val share = FakeShare("Fotos").addDir("2026\\06\\Egypt")
        assertEquals("06\\Egypt", folder(resolver(share, FolderLayout.COUNTRY_SUBFOLDER).eg()))
    }

    @Test fun v3_oneGroupPerMonthForAllCountries() {
        val share = FakeShare("Fotos").addDir("2026\\06 Reise")
        val r = resolver(share, FolderLayout.COUNTRY_SUBFOLDER)
        val a = r.eg() as Resolution.Ask
        val b = runBlocking { r.resolve(2026, 6, "IT", "Italien") } as Resolution.Ask
        val c = r.home() as Resolution.Ask
        assertEquals("2026/06/-", a.groupKey)
        assertEquals(a.groupKey, b.groupKey)
        assertEquals(a.groupKey, c.groupKey)
        assertEquals("06", a.defaultName)
        assertEquals(listOf("06 Reise"), a.candidates)
    }

    @Test fun v3_mappingAddsCountrySubfolder() {
        val share = FakeShare("Fotos").addDir("2026\\06 Reise")
        val maps = FakeMappings()
        maps.map["1|2026/06/-"] = TargetResolver.mapping(1L, "2026/06/-", "06 Reise")
        val r = resolver(share, FolderLayout.COUNTRY_SUBFOLDER, maps)
        assertEquals("06 Reise\\Ägypten", folder(r.eg()))
        assertEquals("06 Reise", folder(r.home()))
    }

    // ---- Mapping / Rückfall bei verschwundenem Ordner ---------------------------------
    @Test fun mappingSanitizesEverySegment() {
        assertEquals("Ä_gypten\\06 a_b", TargetResolver.mapping(1, "k", "Ä:gypten/06 a|b").folderName)
        assertEquals("_\\06", TargetResolver.mapping(1, "k", "..\\06").folderName)
        assertEquals("06", TargetResolver.mapping(1, "k", "06").folderName)
    }

    @Test fun vanishedMappedFolderIsDecidedAgain() {
        val share = FakeShare("Fotos")
        val maps = FakeMappings()
        maps.map["1|2026/06/EG"] = FolderMapping(1L, "2026/06/EG", "Ägypten\\06 Reise", seen = true)
        assertEquals("Ägypten\\06", folder(resolver(share, FolderLayout.COUNTRY_FOLDER, maps).eg()))
        assertNull(maps.map["1|2026/06/EG"])
    }

    @Test fun dryRunDoesNotWriteMappings() {
        val share = FakeShare("Fotos").addDir("2026\\06 Urlaub")
        val maps = FakeMappings()
        maps.map["1|2026/06/-"] = FolderMapping(1L, "2026/06/-", "06 Urlaub", seen = false)
        resolver(share, FolderLayout.MONTH_SUFFIX, maps, dryRun = true).home()
        assertFalse(maps.map["1|2026/06/-"]!!.seen)
    }

    // ---- Live-Foto-Video: gleiche Eingaben (Partnerdatum/-land) -> gleicher Pfad -----------
    @Test fun livePhotoVideoLandsInSameFolderInEveryLayout() {
        // SyncEngine.plan: das Video nutzt Datum und Land des Bildes (mediaInfo(partner ?: item)) -> identischer
        // resolve-Aufruf wie für das Bild; der Zielpfad hängt nur von (Jahr, Monat, Land) ab.
        // FLAT: kein resolve, das Video bleibt in seinem eigenen Quellordner (flatFolder)
        for (layout in FolderLayout.entries.filter { it != FolderLayout.FLAT }) {
            val share = FakeShare("Fotos").addDir("2026\\Egypt\\06").addDir("2026\\06\\Egypt")
            val r = resolver(share, layout)
            val image = path(runBlocking { r.resolve(2026, 6, "EG", "Ägypten") })
            val video = path(runBlocking { r.resolve(2026, 6, "EG", "Ägypten") })
            assertEquals(layout.name, image, video)
        }
    }

    // ---- Duplikatsuche: Ordner des Monats (a/b/c) ----------------------------------------
    @Test fun monthFolders_a_b_c() {
        val share = FakeShare("Fotos")
            .addDir("2026\\06")                 // (a)
            .addDir("2026\\06 - Ägypten")       // (a)
            .addDir("2026\\06\\Ägypten")        // (b) V3
            .addDir("2026\\Italien\\06")        // (c) V2
            .addDir("2026\\Italien\\07")        // anderer Monat
            .addDir("2026\\07\\Ägypten")        // anderer Monat
            .addDir("2026\\05 Mai\\06")         // Ordner mit anderer Monatszahl: nicht durchsucht
        val found = resolver(share, FolderLayout.MONTH_SUFFIX).monthFolders(2026, 6).toSet()
        assertEquals(setOf("2026\\06", "2026\\06 - Ägypten", "2026\\06\\Ägypten", "2026\\Italien\\06"), found)
    }

    @Test fun monthFolders_sameResultForEveryLayout() {
        val share = FakeShare("Fotos").addDir("2026\\06").addDir("2026\\Italien\\06")
        val expected = resolver(share, FolderLayout.MONTH_SUFFIX).monthFolders(2026, 6).toSet()
        for (l in FolderLayout.entries) assertEquals(expected, resolver(share, l).monthFolders(2026, 6).toSet())
    }

    @Test fun monthFolders_followFolderCreatedAndAreCached() {
        val share = FakeShare("Fotos").addDir("2026\\06")
        val r = resolver(share, FolderLayout.COUNTRY_FOLDER)
        assertEquals(listOf("2026\\06"), r.monthFolders(2026, 6))
        r.folderCreated("2026\\Ägypten\\06")
        assertEquals(setOf("2026\\06", "2026\\Ägypten\\06"), r.monthFolders(2026, 6).toSet())
        r.folderCreated("2026\\06\\Ägypten")
        assertTrue("2026\\06\\Ägypten" in r.monthFolders(2026, 6))
    }

    @Test fun offlineListsNothing() {
        val share = FakeShare("Fotos").addDir("2026\\06 Urlaub")
        val r = resolver(share, FolderLayout.MONTH_SUFFIX, offline = true)
        assertEquals("06", folder(r.home()))
        assertTrue(r.monthFolders(2026, 6).isEmpty())
    }

    @Test fun decisionSegmentsPerLayout() {
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.MONTH_SUFFIX, "2026/06/EG"))
        assertEquals(2, TargetResolver.decisionSegments(FolderLayout.COUNTRY_FOLDER, "2026/06/EG"))
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.COUNTRY_FOLDER, "2026/06/-"))
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.COUNTRY_SUBFOLDER, "2026/06/-"))
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.MONTH_ONLY, "2026/06/-"))
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.YEAR_ONLY, "2026/00/-"))
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.YEAR_COUNTRY_SUFFIX, "2026/00/EG"))
        assertEquals(1, TargetResolver.decisionSegments(FolderLayout.YEAR_COUNTRY_SUBFOLDER, "2026/00/-"))
        assertEquals(2, TargetResolver.decisionSegments(FolderLayout.YEAR_COUNTRY_SUBFOLDER, "2026/00/EG"))
        assertNotNull(FolderNames.countryOfGroupKey("2026/06/EG"))
    }

    // ==== SYNC-20261117-454: MONTH_ONLY, Jahres-Codes, FLAT ==================================

    // ---- MONTH_ONLY = V1 ohne Land --------------------------------------------------------
    @Test fun monthOnly_ignoresCountry() {
        val r = resolver(FakeShare("Fotos"), FolderLayout.MONTH_ONLY)
        assertEquals("2026\\06", path(r.eg()))
        assertEquals("2026\\06", path(r.home()))
    }

    @Test fun monthOnly_renamedFolderAsksWithoutCountryGroup() {
        val share = FakeShare("Fotos").addDir("2026\\06 Urlaub").addDir("2026\\06 - Ägypten")
        val res = resolver(share, FolderLayout.MONTH_ONLY).eg() as Resolution.Ask
        assertEquals("2026/06/-", res.groupKey)
        assertEquals("06", res.defaultName)
        assertEquals(listOf("06 Urlaub"), res.candidates)   // "06 - Ägypten" ist ein Standardname
    }

    // ---- YEAR_ONLY ---------------------------------------------------------------------------
    @Test fun yearOnly_newAndExisting() {
        assertEquals("2026", path(resolver(FakeShare("Fotos"), FolderLayout.YEAR_ONLY).eg()))
        val share = FakeShare("Fotos").addDir("2026")
        assertEquals("2026", path(resolver(share, FolderLayout.YEAR_ONLY).home()))
    }

    @Test fun yearOnly_renamedYearFolderAsks() {
        val share = FakeShare("Fotos").addDir("2026 Familie").addDir("2026 - Italien").addDir("2025 Ferien").addDir("20261")
        val res = resolver(share, FolderLayout.YEAR_ONLY).eg() as Resolution.Ask
        assertEquals("2026/00/-", res.groupKey)
        assertEquals("2026", res.defaultName)
        // "2026 - Italien" = Standardname, "2025 …" anderes Jahr, "20261" keine Jahreszahl
        assertEquals(listOf("2026 Familie"), res.candidates)
    }

    @Test fun yearOnly_standardNameExistsNoQuestion() {
        val share = FakeShare("Fotos").addDir("2026").addDir("2026 Familie")
        assertEquals("2026", path(resolver(share, FolderLayout.YEAR_ONLY).home()))
    }

    @Test fun yearOnly_storedDecisionIsUsedAndMarkedSeen() {
        val share = FakeShare("Fotos").addDir("2026 Familie")
        val maps = FakeMappings()
        maps.map["1|2026/00/-"] = TargetResolver.mapping(1L, "2026/00/-", "2026 Familie")
        assertEquals("2026 Familie", path(resolver(share, FolderLayout.YEAR_ONLY, maps).eg()))
        assertTrue(maps.map["1|2026/00/-"]!!.seen)
    }

    @Test fun yearCodes_invalidStoredDecisionIsIgnored() {
        val share = FakeShare("Fotos").addDir("Privat")
        val maps = FakeMappings()
        // erstes Segment ohne Jahreszahl bzw. falsche Segmentzahl -> ignoriert, Standardname
        maps.map["1|2026/00/-"] = FolderMapping(1L, "2026/00/-", "Privat", seen = true)
        maps.map["1|2026/00/EG"] = FolderMapping(1L, "2026/00/EG", "2026\\Kairo", seen = false)
        assertEquals("2026", path(resolver(share, FolderLayout.YEAR_ONLY, maps).home()))
        assertEquals("2026 - Ägypten", path(resolver(share, FolderLayout.YEAR_COUNTRY_SUFFIX, maps).eg()))
    }

    // ---- YEAR_COUNTRY_SUFFIX: Jahr[ - Land] ----------------------------------------------------
    @Test fun yearSuffix_withCountryAndHome() {
        val r = resolver(FakeShare("Fotos"), FolderLayout.YEAR_COUNTRY_SUFFIX)
        assertEquals("2026 - Ägypten", path(r.eg()))
        assertEquals("2026", path(r.home()))
    }

    @Test fun yearSuffix_standardNameInOtherLanguageIsReused() {
        val share = FakeShare("Fotos").addDir("2026 - Egypt")
        assertEquals("2026 - Egypt", path(resolver(share, FolderLayout.YEAR_COUNTRY_SUFFIX).eg()))
    }

    @Test fun yearSuffix_renamedFolderAsksPerYearAndCountry() {
        val share = FakeShare("Fotos").addDir("2026").addDir("2026 Ägypten Hurghada").addDir("2026 - Italy")
        val r = resolver(share, FolderLayout.YEAR_COUNTRY_SUFFIX)
        val res = r.eg() as Resolution.Ask
        assertEquals("2026/00/EG", res.groupKey)
        assertEquals("2026 - Ägypten", res.defaultName)
        assertEquals(listOf("2026 Ägypten Hurghada"), res.candidates)
        // Heimat: Standardname "2026" vorhanden -> keine Rückfrage
        assertEquals("2026", path(r.home()))
    }

    @Test fun yearSuffix_storedDecisionUsed() {
        val share = FakeShare("Fotos").addDir("2026 Ägypten Hurghada")
        val maps = FakeMappings()
        maps.map["1|2026/00/EG"] = TargetResolver.mapping(1L, "2026/00/EG", "2026 Ägypten Hurghada")
        assertEquals("2026 Ägypten Hurghada", path(resolver(share, FolderLayout.YEAR_COUNTRY_SUFFIX, maps).eg()))
    }

    @Test fun yearSuffix_vanishedDecisionIsAskedAgain() {
        val share = FakeShare("Fotos").addDir("2026 Reise")
        val maps = FakeMappings()
        maps.map["1|2026/00/EG"] = FolderMapping(1L, "2026/00/EG", "2026 Kairo", seen = true)
        val res = resolver(share, FolderLayout.YEAR_COUNTRY_SUFFIX, maps).eg() as Resolution.Ask
        assertEquals(listOf("2026 Reise"), res.candidates)
        assertNull(maps.map["1|2026/00/EG"])
    }

    // ---- YEAR_COUNTRY_SUBFOLDER: Jahr\[Land] ---------------------------------------------------
    @Test fun yearSubfolder_withCountryAndHome() {
        val r = resolver(FakeShare("Fotos"), FolderLayout.YEAR_COUNTRY_SUBFOLDER)
        assertEquals("2026\\Ägypten", path(r.eg()))
        assertEquals("2026", path(r.home()))
    }

    @Test fun yearSubfolder_countryInOtherLanguageIsReused() {
        val share = FakeShare("Fotos").addDir("2026\\Egypt")
        assertEquals("2026\\Egypt", path(resolver(share, FolderLayout.YEAR_COUNTRY_SUBFOLDER).eg()))
    }

    @Test fun yearSubfolder_renamedCountrySubfolderAsks() {
        val share = FakeShare("Fotos").addDir("2026\\Italien").addDir("2026\\Reise Kairo")
        val r = resolver(share, FolderLayout.YEAR_COUNTRY_SUBFOLDER)
        val res = r.eg() as Resolution.Ask
        assertEquals("2026/00/EG", res.groupKey)
        assertEquals("2026\\Ägypten", res.defaultName)
        assertEquals(listOf("2026\\Reise Kairo"), res.candidates)   // "Italien" = Standard-Landesname
        // ohne Land: direkt im Jahresordner, keine Rückfrage
        assertEquals("2026", path(r.home()))
    }

    @Test fun yearSubfolder_missingYearFolderAsksTopLevelFirst() {
        val share = FakeShare("Fotos").addDir("2026 Fotos\\Ägypten")
        val r = resolver(share, FolderLayout.YEAR_COUNTRY_SUBFOLDER)
        val a = r.eg() as Resolution.Ask
        val b = r.home() as Resolution.Ask
        assertEquals("2026/00/-", a.groupKey)            // eine Gruppe je Jahr, mit und ohne Land
        assertEquals(a.groupKey, b.groupKey)
        assertEquals("2026", a.defaultName)
        assertEquals(listOf("2026 Fotos"), a.candidates)
    }

    @Test fun yearSubfolder_afterYearDecisionCountryFolderFollowsAutomatically() {
        val share = FakeShare("Fotos").addDir("2026 Fotos\\Egypt")
        val maps = FakeMappings()
        maps.map["1|2026/00/-"] = TargetResolver.mapping(1L, "2026/00/-", "2026 Fotos")
        val r = resolver(share, FolderLayout.YEAR_COUNTRY_SUBFOLDER, maps)
        assertEquals("2026 Fotos\\Egypt", path(r.eg()))
        assertEquals("2026 Fotos", path(r.home()))
    }

    @Test fun yearSubfolder_storedCountryDecisionWithTwoSegments() {
        val share = FakeShare("Fotos").addDir("2026\\Reise Kairo")
        val maps = FakeMappings()
        maps.map["1|2026/00/EG"] = TargetResolver.mapping(1L, "2026/00/EG", "2026\\Reise Kairo")
        assertEquals("2026\\Reise Kairo", path(resolver(share, FolderLayout.YEAR_COUNTRY_SUBFOLDER, maps).eg()))
    }

    // ---- Duplikatsuche Jahres-Codes: Jahresvarianten --------------------------------------------
    @Test fun siblingFolders_perFamily() {
        val share = FakeShare("Fotos")
            .addDir("2026").addDir("2026 - Ägypten").addDir("2026\\Italien").addDir("2026\\06")
            .addDir("2025").addDir("Privat")
        val year = resolver(share, FolderLayout.YEAR_COUNTRY_SUFFIX).siblingFolders(2026, 6, "2026 - Ägypten").toSet()
        assertEquals(setOf("2026", "2026\\Italien", "2026\\06"), year)
        val month = resolver(share, FolderLayout.MONTH_SUFFIX).siblingFolders(2026, 6, "2026\\06 - Ägypten").toSet()
        assertEquals(setOf("2026\\06"), month)
        assertTrue(resolver(share, FolderLayout.FLAT).siblingFolders(2026, 6, "DCIM\\Camera").isEmpty())
    }

    // ---- FLAT: Gerätestruktur -------------------------------------------------------------------
    @Test fun flat_pathFromRelativePath() {
        assertEquals("DCIM\\Camera", TargetResolver.flatFolder("DCIM/Camera/"))
        assertEquals("Pictures\\Screenshots", TargetResolver.flatFolder("Pictures/Screenshots/"))
        assertEquals("Android\\media\\com.whatsapp\\WhatsApp\\Media\\WhatsApp Images",
            TargetResolver.flatFolder("Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/"))
        assertEquals("", TargetResolver.flatFolder(""))
    }

    @Test fun flat_everySegmentSanitized() {
        assertEquals("DCIM\\a_b\\c_", TargetResolver.flatFolder("DCIM/a:b/c?/"))
        assertEquals("_\\x", TargetResolver.flatFolder("../x/"))
        assertEquals("Foto\\Ordner", TargetResolver.flatFolder("Foto. /Ordner /"))
    }

    @Test fun flat_sameNameInTwoSourceFoldersStaysSeparate() {
        // gleicher Dateiname aus zwei Quellordnern -> zwei verschiedene Zielordner (keine Kollision)
        assertTrue(TargetResolver.flatFolder("DCIM/Camera/") != TargetResolver.flatFolder("Pictures/Camera/"))
    }

    @Test fun flat_isNotResolved() {
        try { runBlocking { resolver(FakeShare("Fotos"), FolderLayout.FLAT).resolve(2026, 6, null, null) }; org.junit.Assert.fail() }
        catch (e: IllegalStateException) { /* erwartet: FLAT nutzt flatFolder */ }
    }

    // ---- Schalter «Nach Land sortieren» <-> Code -----------------------------------------------
    @Test fun countrySwitch_mapsBetweenCodes() {
        // aus
        assertEquals(FolderLayout.MONTH_ONLY, FolderLayout.MONTH_SUFFIX.switchCountry(false))
        assertEquals(FolderLayout.MONTH_ONLY, FolderLayout.COUNTRY_FOLDER.switchCountry(false))
        assertEquals(FolderLayout.MONTH_ONLY, FolderLayout.COUNTRY_SUBFOLDER.switchCountry(false))
        assertEquals(FolderLayout.YEAR_ONLY, FolderLayout.YEAR_COUNTRY_SUFFIX.switchCountry(false))
        assertEquals(FolderLayout.YEAR_ONLY, FolderLayout.YEAR_COUNTRY_SUBFOLDER.switchCountry(false))
        // an: Standard der Familie, sonst frühere Wahl
        assertEquals(FolderLayout.MONTH_SUFFIX, FolderLayout.MONTH_ONLY.switchCountry(true))
        assertEquals(FolderLayout.YEAR_COUNTRY_SUFFIX, FolderLayout.YEAR_ONLY.switchCountry(true))
        assertEquals(FolderLayout.COUNTRY_FOLDER, FolderLayout.MONTH_ONLY.switchCountry(true, FolderLayout.COUNTRY_FOLDER))
        assertEquals(FolderLayout.YEAR_COUNTRY_SUBFOLDER, FolderLayout.YEAR_ONLY.switchCountry(true, FolderLayout.YEAR_COUNTRY_SUBFOLDER))
        // frühere Wahl einer anderen Familie gilt nicht
        assertEquals(FolderLayout.MONTH_SUFFIX, FolderLayout.MONTH_ONLY.switchCountry(true, FolderLayout.YEAR_COUNTRY_SUBFOLDER))
        // unverändert: gleiche Stellung, FLAT
        assertEquals(FolderLayout.COUNTRY_FOLDER, FolderLayout.COUNTRY_FOLDER.switchCountry(true))
        assertEquals(FolderLayout.FLAT, FolderLayout.FLAT.switchCountry(false))
        assertEquals(FolderLayout.FLAT, FolderLayout.FLAT.switchCountry(true))
    }

    @Test fun choices_noDuplicatePathsAndSwitchConsistent() {
        val on = FolderLayout.choices(true)
        val off = FolderLayout.choices(false)
        assertEquals(6, on.size)
        assertEquals(3, off.size)
        assertEquals(FolderLayout.entries.size, (on + off).toSet().size)   // jeder Code genau einmal erreichbar (FLAT in beiden)
        assertTrue(on.filter { it != FolderLayout.FLAT }.all { it.withCountry })
        assertTrue(off.none { it.withCountry })
    }

    @Test fun codeProperties() {
        assertFalse(FolderLayout.FLAT.analysesDate)
        assertTrue(FolderLayout.entries.filter { it != FolderLayout.FLAT }.all { it.analysesDate })
        assertEquals(FolderLayout.DecisionLevel.YEAR, FolderLayout.YEAR_COUNTRY_SUBFOLDER.decisionLevel)
        assertEquals(FolderLayout.DecisionLevel.MONTH, FolderLayout.MONTH_ONLY.decisionLevel)
        assertEquals(FolderLayout.DecisionLevel.NONE, FolderLayout.FLAT.decisionLevel)
        // Standort-Abfrage nur bei Codes mit Land, V1 bleibt ausgenommen
        assertEquals(setOf(FolderLayout.COUNTRY_FOLDER, FolderLayout.COUNTRY_SUBFOLDER,
            FolderLayout.YEAR_COUNTRY_SUFFIX, FolderLayout.YEAR_COUNTRY_SUBFOLDER),
            FolderLayout.entries.filter { it.asksLocation }.toSet())
        // Codes nie ändern
        for (l in FolderLayout.entries) assertEquals(l.name, l.code)
    }

    // ---- Eingabe-Prüfung «Eigener Name» bei Monat 0 ------------------------------------------
    @Test fun decisionPath_wholeYear() {
        assertEquals("2026 Familie", FolderNames.validateDecisionPath("2026 Familie", 0, 1, 2026))
        assertNull(FolderNames.validateDecisionPath("Familie 2026", 0, 1, 2026))
        assertNull(FolderNames.validateDecisionPath("2025 Familie", 0, 1, 2026))
        assertEquals("2026\\Kairo", FolderNames.validateDecisionPath("2026/Kairo", 0, 2, 2026))
        assertEquals(FolderNames.DecisionPathProblem.YEAR, FolderNames.decisionPathProblem("x", 0, 1, 2026))
        assertEquals(FolderNames.DecisionPathProblem.SEGMENTS, FolderNames.decisionPathProblem("2026", 0, 2, 2026))
        // Monats-Codes unverändert
        assertEquals("06 Urlaub", FolderNames.validateDecisionPath("06 Urlaub", 6, 1))
        assertEquals(0, FolderNames.monthOfGroupKey("2026/00/EG"))
        assertEquals(6, FolderNames.monthOfGroupKey("2026/06/-"))
    }
}

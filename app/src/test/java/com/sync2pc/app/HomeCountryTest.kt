package com.sync2pc.app

import com.sync2pc.app.data.HomeCountry
import com.sync2pc.app.geo.Country
import com.sync2pc.app.geo.CountryLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** SYNC-20261120-481: Heimatland mit drei Zuständen (null = nicht festgelegt, "" = Kein Heimatland, "XX" = Land) */
class HomeCountryTest {

    @Test fun normalizeAcceptsOnlyEmptyOrTwoLetterCodes() {
        assertNull(HomeCountry.normalize(null))
        assertEquals("", HomeCountry.normalize(""))
        assertEquals("CH", HomeCountry.normalize("CH"))
        assertEquals("DE", HomeCountry.normalize("de"))
        assertEquals("DE", HomeCountry.normalize(" de "))
        for (bad in listOf(" ", "C", "CHE", "C1", "1A", "Ä1", "ÄÖ", "C H", "--")) assertNull("ungültig: '$bad'", HomeCountry.normalize(bad))
    }

    @Test fun migrationKeepsSwitzerlandOnlyForExistingInstallations() {
        assertEquals("CH", HomeCountry.migrate(hasHome = false, hasNotifySummary = true)) // Update von 0.21.x ohne gesetzten Wert
        assertNull(HomeCountry.migrate(hasHome = false, hasNotifySummary = false)) // Neuinstallation: nicht festgelegt
        assertNull(HomeCountry.migrate(hasHome = true, hasNotifySummary = true)) // gesetzter Wert bleibt (wird nicht überschrieben)
        assertNull(HomeCountry.migrate(hasHome = true, hasNotifySummary = false))
    }

    @Test fun importValueCoversTheFourCases() {
        assertNull(HomeCountry.importValue(null)) // fehlend: unverändert
        assertEquals("", HomeCountry.importValue("")) // «Kein Heimatland»
        assertEquals("CH", HomeCountry.importValue("CH")) // alte Sicherung
        assertNull(HomeCountry.importValue("XYZ")) // ungültig: ignorieren
        assertNull(HomeCountry.importValue(5)) // falscher Typ: ignorieren
    }

    @Test fun importValueRejectsCodesOutsideTheCountryList() {   // SYNC-20261120-494
        val known = setOf("CH", "DE")
        assertEquals("CH", HomeCountry.importValue("CH", known))
        assertNull(HomeCountry.importValue("XX", known))           // formal gültig, aber kein Land der Liste: ignorieren
        assertEquals("", HomeCountry.importValue("", known))       // «Kein Heimatland» bleibt gültig
        assertEquals("XX", HomeCountry.importValue("XX", null))    // Länderdaten fehlen: nur Formprüfung
        assertEquals("XX", HomeCountry.importValue("XX", emptySet()))
        assertNull(HomeCountry.importValue(5, known))
    }

    @Test fun engineTreatsUnsetLikeNoHomeCountry() {
        assertEquals("", HomeCountry.effective(null))
        assertEquals("", HomeCountry.effective(""))
        assertEquals("CH", HomeCountry.effective("CH"))
        // nie ein Land als Heimat bei "" (auch nicht bei Land ohne Kürzel)
        assertFalse(HomeCountry.isHome("CH", ""))
        assertFalse(HomeCountry.isHome("", ""))
        assertFalse(HomeCountry.isHome(null, ""))
        assertFalse(HomeCountry.isHome("CH", null))
        assertTrue(HomeCountry.isHome("ch", "CH"))
        assertFalse(HomeCountry.isHome("DE", "CH"))
        assertFalse(HomeCountry.isHome(null, "CH"))
    }

    @Test fun warningOnlyForCountryLayoutsWithoutHome() {
        assertTrue(HomeCountry.needsWarning(withCountry = true, home = null))
        assertFalse(HomeCountry.needsWarning(withCountry = true, home = ""))
        assertFalse(HomeCountry.needsWarning(withCountry = true, home = "CH"))
        assertFalse(HomeCountry.needsWarning(withCountry = false, home = null))
    }

    @Test fun confirmationOnlyOnChangeWithCountryProfile() {
        assertFalse(HomeCountry.needsConfirm(null, "CH", true)) // erstes Festlegen
        assertFalse(HomeCountry.needsConfirm("CH", "CH", true)) // unverändert
        assertFalse(HomeCountry.needsConfirm("CH", "DE", false)) // kein Fotoprofil mit Länderstruktur
        assertTrue(HomeCountry.needsConfirm("CH", "DE", true))
        assertTrue(HomeCountry.needsConfirm("CH", "", true))
        assertTrue(HomeCountry.needsConfirm("", "CH", true))
    }

    @Test fun changeCases() {
        assertEquals(HomeCountry.Change.COUNTRY_TO_COUNTRY, HomeCountry.changeOf("CH", "DE"))
        assertEquals(HomeCountry.Change.COUNTRY_TO_NONE, HomeCountry.changeOf("CH", ""))
        assertEquals(HomeCountry.Change.NONE_TO_COUNTRY, HomeCountry.changeOf("", "DE"))
    }

    @Test fun diagnosticsValue() {
        assertEquals("nicht festgelegt", HomeCountry.diagValue(null))
        assertEquals("CH", HomeCountry.diagValue("CH"))
        assertTrue(HomeCountry.diagValue("").startsWith("keines"))
    }

    @Test fun searchIgnoresCaseAndAccents() {
        assertTrue(HomeCountry.matches("Österreich", "oster"))
        assertTrue(HomeCountry.matches("Österreich", "ÖSTER"))
        assertTrue(HomeCountry.matches("Côte d’Ivoire", "cote"))
        assertTrue(HomeCountry.matches("Schweiz", ""))
        assertFalse(HomeCountry.matches("Schweiz", "xyz"))
    }

    @Test fun countryListIsSortedByNameInAppLanguage() {
        val list = CountryLookup.sortedEntries(
            listOf(
                Country("CH", mapOf("de" to "Schweiz", "en" to "Switzerland")),
                Country("AT", mapOf("de" to "Österreich", "en" to "Austria")),
                Country("DE", mapOf("de" to "Deutschland", "en" to "Germany")),
                Country("", mapOf("en" to "Ohne Kürzel")), // ohne Kürzel: nicht wählbar
                Country("FR", mapOf("en" to "France")), // kein deutscher Name: Rückfall Englisch
            ),
            "de", Locale.GERMAN,
        )
        assertEquals(listOf("DE", "FR", "AT", "CH"), list.map { it.iso })
        assertEquals("Österreich", list.first { it.iso == "AT" }.name)
        assertEquals(listOf("AT", "FR", "DE", "CH"), CountryLookup.sortedEntries(
            listOf(Country("CH", mapOf("en" to "Switzerland")), Country("AT", mapOf("en" to "Austria")),
                Country("DE", mapOf("en" to "Germany")), Country("FR", mapOf("en" to "France"))),
            "en", Locale.ENGLISH).map { it.iso })
    }
}

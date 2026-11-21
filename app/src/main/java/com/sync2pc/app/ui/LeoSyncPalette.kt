package com.sync2pc.app.ui

/**
 * Feste LeoSync-Farbpalette (SYNC-20261120-478, Design SYNC-20261120-471 Variante A mit den UX-Korrekturen aus -479).
 * Reine ARGB-Long-Konstanten ohne Compose-Abhängigkeit, damit [PaletteContrastTest] die Kontraste ohne Android nachrechnen kann.
 * Die Rollen entsprechen den Material-3-ColorScheme-Rollen; Zusatzfarben (Warnung, Erfolg, Hund) stehen unten.
 */
object LeoSyncPalette {

    /** Eine Seite (hell oder dunkel) der Palette */
    class Scheme(
        val primary: Long, val onPrimary: Long,
        val primaryContainer: Long, val onPrimaryContainer: Long,
        val secondary: Long, val onSecondary: Long,
        val secondaryContainer: Long, val onSecondaryContainer: Long,
        val tertiary: Long, val onTertiary: Long,
        val tertiaryContainer: Long, val onTertiaryContainer: Long,
        val background: Long, val onBackground: Long,
        val surface: Long, val onSurface: Long,
        val surfaceVariant: Long, val onSurfaceVariant: Long,
        val surfaceTint: Long,
        val surfaceBright: Long, val surfaceDim: Long,
        val surfaceContainerLowest: Long, val surfaceContainerLow: Long, val surfaceContainer: Long,
        val surfaceContainerHigh: Long, val surfaceContainerHighest: Long,
        val outline: Long, val outlineVariant: Long,
        val error: Long, val onError: Long, val errorContainer: Long, val onErrorContainer: Long,
        val inverseSurface: Long, val inverseOnSurface: Long, val inversePrimary: Long,
        val scrim: Long,
        // Zusatzfarben (fest in beiden Modi)
        /** Warnton für Text und Symbole (nie Marken-Gelb als Text) */
        val warning: Long,
        /** Warnkachel: Fläche und Text darauf (fest, nicht tertiaryContainer; UX -479 Punkt 4) */
        val warnContainer: Long, val onWarnContainer: Long,
        /** Erfolg als Text/Symbol auf Flächen */
        val success: Long,
        /** Erfolgsgrün nur als Fläche oder Ring (Kontrast auf Weiss nur ca. 2,9:1) */
        val successSurface: Long,
    )

    val Light = Scheme(
        primary = 0xFF1A6FD1, onPrimary = 0xFFFFFFFF,
        primaryContainer = 0xFFE6F1FE, onPrimaryContainer = 0xFF0F4FA3,
        secondary = 0xFF3E5C80, onSecondary = 0xFFFFFFFF,
        secondaryContainer = 0xFFE2E9F0, onSecondaryContainer = 0xFF273443,
        tertiary = 0xFFFFD21F, onTertiary = 0xFF273443,
        tertiaryContainer = 0xFFFFF6CC, onTertiaryContainer = 0xFF5A4300,
        background = 0xFFFFFFFF, onBackground = 0xFF273443,
        surface = 0xFFFFFFFF, onSurface = 0xFF273443,
        surfaceVariant = 0xFFE6F1FE, onSurfaceVariant = 0xFF566678,
        surfaceTint = 0x00000000,
        surfaceBright = 0xFFFFFFFF, surfaceDim = 0xFFDCE6F2,
        surfaceContainerLowest = 0xFFFFFFFF, surfaceContainerLow = 0xFFF7FAFF, surfaceContainer = 0xFFF1F7FF,
        surfaceContainerHigh = 0xFFEAF3FE, surfaceContainerHighest = 0xFFE6F1FE,
        outline = 0xFF7A8BA0, outlineVariant = 0xFFE2E9F0,
        error = 0xFFBA1A1A, onError = 0xFFFFFFFF, errorContainer = 0xFFFFDAD6, onErrorContainer = 0xFF410002,
        inverseSurface = 0xFF273443, inverseOnSurface = 0xFFF1F7FF, inversePrimary = 0xFF8DB9F2,
        scrim = 0xFF000000,
        warning = 0xFF9A5B00,
        warnContainer = 0xFFFFF6CC, onWarnContainer = 0xFF5A4300,
        success = 0xFF1F7A5C,
        successSurface = 0xFF48A887,
    )

    val Dark = Scheme(
        primary = 0xFF8DB9F2, onPrimary = 0xFF0A2F5E,
        primaryContainer = 0xFF0F4FA3, onPrimaryContainer = 0xFFE6F1FE,
        secondary = 0xFFA9BDD3, onSecondary = 0xFF14283D,
        secondaryContainer = 0xFF25324A, onSecondaryContainer = 0xFFE6EDF5,
        tertiary = 0xFFFFD21F, onTertiary = 0xFF1B2430,
        tertiaryContainer = 0xFF4A3F10, onTertiaryContainer = 0xFFFFF3C4,
        background = 0xFF0F1722, onBackground = 0xFFE6EDF5,
        surface = 0xFF0F1722, onSurface = 0xFFE6EDF5,
        surfaceVariant = 0xFF25324A, onSurfaceVariant = 0xFF9DB0C4,
        surfaceTint = 0x00000000,
        surfaceBright = 0xFF25324A, surfaceDim = 0xFF0F1722,
        surfaceContainerLowest = 0xFF0B121B, surfaceContainerLow = 0xFF131C28, surfaceContainer = 0xFF18222F,
        surfaceContainerHigh = 0xFF1E2A3A, surfaceContainerHighest = 0xFF25324A,
        outline = 0xFF6F8197, outlineVariant = 0xFF25324A,
        error = 0xFFFFB4AB, onError = 0xFF690005, errorContainer = 0xFF93000A, onErrorContainer = 0xFFFFDAD6,
        // UX -479 (1): inversePrimary dunkel #0F4FA3 statt #1A6FD1 (Kontrast Snackbar-Aktion)
        inverseSurface = 0xFFE6EDF5, inverseOnSurface = 0xFF273443, inversePrimary = 0xFF0F4FA3,
        scrim = 0xFF000000,
        warning = 0xFFFFC857,
        warnContainer = 0xFF4A3F10, onWarnContainer = 0xFFFFF3C4,
        success = 0xFF5FD1A8,
        successSurface = 0xFF48A887,
    )

    /** Knopf «Synchronisieren»: fest in beiden Modi und auch unter Systemfarben (UX -479 Punkt 4) */
    const val SYNC_BUTTON: Long = 0xFFFFD21F
    const val ON_SYNC_BUTTON: Long = 0xFF273443

    /** ActionCard dunkel (SYNC-20261120-492): hebt sich von Profilkarte und Meldungskachel (#25324A) ab */
    const val ACTION_CARD_DARK: Long = 0xFF2C3647
    const val ON_ACTION_CARD_DARK: Long = 0xFFE6EDF5

    // Hunde-Ring (DogStatus), in beiden Modi gleich
    const val DOG_OK: Long = 0xFF48A887
    const val DOG_WAIT: Long = 0xFF7EC8F2
    const val DOG_PAUSED: Long = 0xFF9AA3AE
    const val DOG_ATTENTION: Long = 0xFFE5484D
}

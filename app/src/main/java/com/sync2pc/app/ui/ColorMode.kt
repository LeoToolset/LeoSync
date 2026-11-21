package com.sync2pc.app.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sync2pc.app.data.GlobalSettings

/**
 * Farbmodus der App (SYNC-20261120-478): LEOSYNC = feste Markenpalette (Standard), SYSTEM = dynamische Systemfarben
 * (nur ab Android 12). Hell/Dunkel folgt in beiden Fällen dem System.
 */
enum class ColorMode {
    LEOSYNC, SYSTEM;

    companion object {
        /** Erste Android-Version mit dynamischen Farben (Build.VERSION_CODES.S) */
        const val MIN_SDK_SYSTEM = 31

        /** Gespeicherter Text -> Modus; unbekannt oder leer = LEOSYNC */
        fun parse(stored: String?): ColorMode = entries.firstOrNull { it.name == stored } ?: LEOSYNC

        /** Wirksamer Modus: SYSTEM nur bei sdkInt >= 31, sonst LEOSYNC; unbekannter oder leerer Wert = LEOSYNC */
        fun effective(stored: String?, sdkInt: Int): ColorMode =
            if (parse(stored) == SYSTEM && sdkInt >= MIN_SDK_SYSTEM) SYSTEM else LEOSYNC
    }
}

/** Prozessweiter Compose-Zustand des Farbmodus: beim Start aus [GlobalSettings] geladen, Wechsel wirkt sofort (kein recreate). */
object ColorModeState {
    /** Gespeicherter Wert (nicht der wirksame); vor [load] LEOSYNC */
    var stored: String by mutableStateOf(ColorMode.LEOSYNC.name)
        private set
    private var loaded = false

    /** Einmal je Prozess aus den Einstellungen lesen */
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        stored = GlobalSettings(context).colorMode
    }

    /** Wechsel: Einstellung schreiben und Zustand setzen */
    fun set(context: Context, mode: ColorMode) {
        GlobalSettings(context).colorMode = mode.name
        loaded = true
        stored = mode.name
    }
}

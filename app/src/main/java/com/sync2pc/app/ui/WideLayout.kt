package com.sync2pc.app.ui

/**
 * Breitenregeln für grosse Bildschirme (SYNC-20261120-533, Entwurf SYNC-20261120-532). Reine Regeln ohne Android, getestet in WideLayoutTest.
 * Compact (unter 600 dp) bleibt unverändert; Medium (600 bis 839 dp) einspaltig mit höchstens 720 dp; Expanded (ab 840 dp) Startseite zweispaltig.
 */
object WideLayout {
    /** Ab dieser kleinsten Breite (dp) ist Drehen erlaubt; darunter (Telefone) bleibt Hochformat */
    const val TABLET_SMALLEST_WIDTH_DP = 600
    /** Ab dieser Fensterbreite (dp) ist die Startseite zweispaltig, sofern die Spalten breit genug bleiben */
    const val EXPANDED_DP = 840
    /** Höchste Inhaltsbreite aller übrigen Seiten (dp) */
    const val CONTENT_MAX_DP = 720
    /** Höchste Breite einer Spalte der Startseite (dp) */
    const val COLUMN_MAX_DP = 560
    /** Höchste Gesamtbreite beider Spalten samt Abstand (dp) */
    const val BOTH_MAX_DP = 1180
    const val GAP_DP = 24
    /** Kleinste Spaltenbreite (dp) bei Schrift 1,0; bei grösserer Schrift wächst sie mit */
    const val COLUMN_MIN_DP = 360
    /** Höchste Breite eines Dialogs (dp); AlertDialog hält diese Grenze von Haus aus ein */
    const val DIALOG_MAX_DP = 560

    /** Seitenrand (dp) links und rechts der Spalten */
    const val GUTTER_DP = 16

    /** Breite einer Spalte (dp) bei zweispaltiger Anordnung im Fenster der Breite [widthDp] (nach Abzug der Seitenränder) */
    fun columnWidthDp(widthDp: Float): Float =
        ((minOf(widthDp - 2 * GUTTER_DP, BOTH_MAX_DP.toFloat()) - GAP_DP) / 2f).coerceAtMost(COLUMN_MAX_DP.toFloat())

    /**
     * Zweispaltig, wenn das Fenster mindestens [EXPANDED_DP] breit ist und die Spalte bei der gewählten Schrift (fontScale) mindestens
     * [COLUMN_MIN_DP] (bei Schrift 1,0) bietet: Spaltenbreite geteilt durch die Schriftvergrösserung (nie unter 1). Sonst einspaltig.
     */
    fun twoColumns(widthDp: Float, fontScale: Float): Boolean =
        widthDp >= EXPANDED_DP && columnWidthDp(widthDp) / maxOf(1f, fontScale) >= COLUMN_MIN_DP

    /** Drehen erlauben (grosser Bildschirm) oder Hochformat festhalten (Telefon) */
    fun allowRotation(smallestWidthDp: Int): Boolean = smallestWidthDp >= TABLET_SMALLEST_WIDTH_DP
}

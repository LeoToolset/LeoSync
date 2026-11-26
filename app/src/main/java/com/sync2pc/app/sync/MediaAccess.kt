package com.sync2pc.app.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.sync2pc.app.R
import com.sync2pc.app.l10n.Msg

/** Wie viel von den Fotos und Videos des Handys darf LeoSync lesen? (SYNC-20261120-497) */
enum class MediaAccessLevel {
    /** Voller Zugriff: alle Fotos und Videos (einzige Stufe, in der ein Lauf, eine Prüfung oder eine Löschentscheidung zulässig ist) */
    FULL,
    /** Android 14+ «nur ausgewählte Fotos und Videos»: der MediaStore zeigt nur die gewählten Dateien, alles andere sähe wie «gelöscht» aus */
    PARTIAL,
    /** Keine Medienberechtigung */
    NONE,
}

/**
 * Gemeinsame, oberflächenunabhängige Prüfung des Medienzugriffs für Hintergrundlauf, Löschlogik, Erinnerung und Einrichtungskarte.
 *
 * Hintergrund: Ohne Berechtigung liefert der MediaStore keine Fehler, sondern leere Ergebnisse. Ein Lauf endete deshalb als
 * «nichts zu tun», und die Löschlogik hielt jede Datei für «nicht mehr vorhanden». Nur [MediaAccessLevel.FULL] darf deshalb
 * als Grundlage für Scans und Löschstatus dienen. Die reinen Entscheidungen ([requiredFor], [levelOf], [errorKey], [shouldNotify])
 * sind ohne Android testbar (MediaAccessTest); [level] liest nur den aktuellen Berechtigungsstand.
 */
object MediaAccess {
    /** Berechtigungen, die für den vollen Zugriff nötig sind (Stufe je Android-Version, wie bisher in der Einrichtungskarte) */
    fun requiredFor(sdk: Int): List<String> = when {
        sdk >= 33 -> listOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
        sdk == 29 -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    /**
     * Reine Entscheidung: [granted] = die erteilten Berechtigungen. Voller Zugriff nur, wenn alle nötigen erteilt sind. Ab Android 14
     * (API 34) gilt «nur ausgewählte Fotos» (READ_MEDIA_VISUAL_USER_SELECTED ohne den vollen Zugriff) als [MediaAccessLevel.PARTIAL],
     * nie als ausreichend.
     */
    fun levelOf(sdk: Int, granted: Set<String>): MediaAccessLevel = when {
        requiredFor(sdk).all { it in granted } -> MediaAccessLevel.FULL
        sdk >= 34 && Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED in granted -> MediaAccessLevel.PARTIAL
        else -> MediaAccessLevel.NONE
    }

    /** Aktueller Zugriff des Handys. Ein Fehler beim Lesen gilt als «kein Zugriff» (sicherer Ausfall: nie scannen oder löschen) */
    fun level(context: Context): MediaAccessLevel = try {
        val sdk = Build.VERSION.SDK_INT
        val candidates = requiredFor(sdk) + (if (sdk >= 34) listOf(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) else emptyList())
        levelOf(sdk, candidates.filter {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }.toSet())
    } catch (e: Exception) { MediaAccessLevel.NONE }

    /** true = voller Zugriff (Scan und Löschstatus zulässig) */
    fun isFull(context: Context): Boolean = level(context) == MediaAccessLevel.FULL

    /**
     * Ressourcen-Name des Fehlertexts eines Laufs ohne vollen Zugriff (Kennung nach DEC-159); null bei vollem Zugriff.
     * Dieselben Namen erkennt [ProblemKinds.fromKeys] als [ProblemKind.MEDIA_ACCESS].
     */
    fun errorKey(level: MediaAccessLevel): String? = when (level) {
        MediaAccessLevel.FULL -> null
        MediaAccessLevel.PARTIAL -> KEY_PARTIAL
        MediaAccessLevel.NONE -> KEY_NONE
    }

    /** Fehlermeldung als Kennung für den Lauf (Verlauf, Meldung der Startseite); null bei vollem Zugriff */
    fun errorMsg(level: MediaAccessLevel): Msg? = when (level) {
        MediaAccessLevel.FULL -> null
        MediaAccessLevel.PARTIAL -> Msg.of(R.string.err_media_access_partial)
        MediaAccessLevel.NONE -> Msg.of(R.string.err_media_access_none)
    }

    /**
     * Benachrichtigen? Ein manueller Lauf meldet immer; automatische Läufe nur beim Wechsel in diesen Zustand, solange für das Profil
     * nicht schon dieselbe Meldung ([previous] = Art der gespeicherten Meldung vor dem Lauf) offen ist. Bei jedem Lauf zu klingeln
     * (alle 15 Minuten) wäre Lärm; die Meldung der Startseite und die Erinnerung «lange nicht gesichert» bleiben bestehen.
     */
    fun shouldNotify(manual: Boolean, previous: ProblemKind?): Boolean = manual || previous != ProblemKind.MEDIA_ACCESS

    /**
     * Entscheidung der Erinnerung «lange nicht gesichert» für ein Fotoprofil (rein): ohne vollen Zugriff immer eine Zeile (die Zahl der
     * wartenden Dateien ist dann nicht ermittelbar, 0 heisst nicht «nichts zu tun»); sonst nur bei wartenden Dateien.
     */
    fun staleLine(level: MediaAccessLevel, pendingFiles: Int): StaleLine = when {
        level != MediaAccessLevel.FULL -> StaleLine.NO_ACCESS
        pendingFiles > 0 -> StaleLine.PENDING
        else -> StaleLine.SKIP
    }

    enum class StaleLine { SKIP, PENDING, NO_ACCESS }

    /**
     * Löschlogik: Ist die Handy-Datei nach der MediaStore-Abfrage vorhanden, gelöscht oder nicht feststellbar? Ohne vollen Zugriff
     * liefert der MediaStore auch für vorhandene Dateien eine leere Antwort; dann gilt «nicht feststellbar» (Löschstatus bleibt),
     * nie «Datei weg» (das setzte den Status auf erledigt).
     */
    internal fun phoneNowOf(fullAccess: Boolean, queried: Boolean, row: Pair<Long, Long>?): PhoneNow = when {
        !queried -> PhoneNow.Unknown
        row != null -> PhoneNow.Present(row.first, row.second)
        !fullAccess -> PhoneNow.Unknown
        else -> PhoneNow.Gone
    }

    /**
     * SYNC-20261125-572: Die Meldung des letzten Laufs («nur ausgewählte Fotos …», «Medienzugriff fehlt») ist nach erteiltem vollem
     * Zugriff überholt und wird nicht mehr angezeigt, auch wenn noch kein neuer Lauf sie ersetzt hat. [keys] = Schlüssel der
     * Laufmeldung ([Msg.keys]); ohne vollen Zugriff bleibt sie stehen. Nur Anzeige, der Zugriff selbst wird im Lauf neu geprüft.
     */
    fun runMessageObsolete(keys: Set<String>?, level: MediaAccessLevel): Boolean =
        level == MediaAccessLevel.FULL && keys != null && (KEY_NONE in keys || KEY_PARTIAL in keys)

    internal const val KEY_NONE = "err_media_access_none"
    internal const val KEY_PARTIAL = "err_media_access_partial"
}

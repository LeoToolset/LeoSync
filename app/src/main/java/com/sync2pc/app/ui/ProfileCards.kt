@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.sync2pc.app.ui

import androidx.compose.ui.platform.testTag
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import com.sync2pc.app.data.VerifyLevel
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.runtime.collectAsState
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.CredentialCrypto
import com.sync2pc.app.data.DeleteMode
import com.sync2pc.app.data.ConflictMode
import com.sync2pc.app.data.NumberInput
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.ProfileOverlap
import com.sync2pc.app.data.ProfileWizard
import com.sync2pc.app.data.ProfileWizard.Step
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.saveable.rememberSaveable
import com.sync2pc.app.data.ProfileType
import com.sync2pc.app.data.SyncDirection
import com.sync2pc.app.l10n.str
import com.sync2pc.app.mirror.FolderCheck
import com.sync2pc.app.mirror.GuardStore
import com.sync2pc.app.mirror.LocalTree
import com.sync2pc.app.mirror.MirrorEngine
import com.sync2pc.app.mirror.MirrorGuard
import com.sync2pc.app.mirror.Side
import com.sync2pc.app.smb.SmbSession
import com.sync2pc.app.smb.SmbTarget
import com.sync2pc.app.sync.SyncScheduler
import com.sync2pc.app.sync.WifiHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.MutableState

// Karten von "Profil bearbeiten" (0.9.5 aus ProfileScreen.kt ausgelagert). Sie bekommen den Profil-Zustand
// als MutableState, damit der Code der Karten unverändert bleibt.

/** Fehlertext unter einem Zahlenfeld ([text] leer oder ausserhalb von [range]), sonst null */
internal fun rangeError(text: String, range: IntRange): (@Composable () -> Unit)? =
    if (NumberInput.isValid(text, range)) null
    else { { Text(str(R.string.profile_number_range, range.first, range.last)) } }

/** Ordner-Profil: Richtung, Löschungen, Versionen, Papierkorb-Frist, Konflikte, Prüfintervall */
@Composable
internal fun MirrorOptionsCard(
    pState: MutableState<Profile>, trashState: MutableState<String>, trashName: String,
) {
    var p by pState
    var trashText by trashState
    SectionCard(str(R.string.profile_direction)) {
        HintMore(str(R.string.profile_direction_hint))
        SyncDirection.entries.forEach { d ->
            Row(
                Modifier.fillMaxWidth().clickable { p = p.copy(direction = d.name) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = p.dir() == d, onClick = { p = p.copy(direction = d.name) })
                Text(d.label)
            }
        }
        SwitchRow(
            str(R.string.profile_propagate), p.propagateDeletes,
            subtitle = str(R.string.profile_propagate_sub, trashName),
        ) { p = p.copy(propagateDeletes = it) }
        SwitchRow(
            str(R.string.profile_keep_versions), p.keepVersions,
            subtitle = str(R.string.profile_keep_versions_sub, trashName),
        ) { p = p.copy(keepVersions = it) }
        // P7/P8: leer oder ausserhalb des Bereichs wird nie still gespeichert (Fehlertext, Speichern gesperrt)
        OutlinedTextField(
            trashText,
            { v ->
                trashText = NumberInput.filter(v, 4)
                NumberInput.parse(trashText, NumberInput.TRASH_DAYS.first, NumberInput.TRASH_DAYS.last)
                    ?.let { p = p.copy(trashRetentionDays = it) }
            },
            label = { Text(str(R.string.profile_trash_days)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = !NumberInput.isValid(trashText, NumberInput.TRASH_DAYS),
            supportingText = rangeError(trashText, NumberInput.TRASH_DAYS),
            singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        HintMore(str(R.string.profile_trash_days_hint, trashName))
        if (p.dir() == SyncDirection.BOTH) {
            Text(str(R.string.profile_conflict_question), style = MaterialTheme.typography.bodyMedium)
            ConflictMode.entries.forEach { m ->
                Row(
                    Modifier.fillMaxWidth().clickable { p = p.copy(conflictMode = m.name) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = p.conflict() == m, onClick = { p = p.copy(conflictMode = m.name) })
                    Text(m.label)
                }
            }
            if (p.conflict() == ConflictMode.NEWER) HintMore(str(R.string.profile_conflict_newer_hint))
        }
    }
}

/** Fotos-Profil: was nach dem Hochladen passiert, Prüfstufe ([onRequestFull] = Rückfrage für "Komplett") */
@Composable
internal fun PhotoOptionsCard(pState: MutableState<Profile>, onRequestFull: () -> Unit) {
    val ctx = LocalContext.current
    var p by pState
    SectionCard(str(R.string.profile_after_upload)) {
        HintMore(str(R.string.profile_after_upload_hint))
        // Wer Fotos entfernt, braucht eine Prüfung: "Aus" springt dann auf "Mittel" (0.9.0)
        fun setDelete(m: DeleteMode) {
            var np = p.copy(deleteMode = m.name)
            if (m != DeleteMode.KEEP && VerifyLevel.of(np.verifyLevel) == VerifyLevel.OFF) {
                np = np.copy(verifyLevel = VerifyLevel.MEDIUM.code)
                Toast.makeText(ctx, str(R.string.verify_raised), Toast.LENGTH_LONG).show()
            }
            p = np
        }
        DeleteMode.entries.forEach { m ->
            Row(
                Modifier.fillMaxWidth().clickable { setDelete(m) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = p.delete() == m, onClick = { setDelete(m) })
                Text(m.label)
            }
        }
        if (p.delete() != DeleteMode.KEEP) HintMore(str(R.string.profile_delete_hint))
        if (p.delete() == DeleteMode.DELETE) Text(
            str(R.string.profile_delete_final_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
        )
        // Android 10 hat keinen Papierkorb: «In den Papierkorb verschieben» löscht dort endgültig (SYNC-20261120-502);
        // nur Hinweis, das Verhalten der Löschung bleibt unverändert
        if (p.delete() == DeleteMode.TRASH && android.os.Build.VERSION.SDK_INT < 30) Text(
            str(R.string.profile_delete_trash_android10_hint),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
        )
        // Prüfstufe nach dem Hochladen (0.9.0)
        Text(str(R.string.profile_verify), style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 8.dp))
        HintMore(str(R.string.profile_verify_hint))
        val deleting = p.delete() != DeleteMode.KEEP
        fun chooseLevel(lv: VerifyLevel) {
            if (lv == VerifyLevel.FULL && p.verify() != VerifyLevel.FULL) onRequestFull()
            else p = p.copy(verifyLevel = lv.code)
        }
        // SYNC-20261122-556: «Aus» (Altwert 0) wird nicht mehr angeboten; p.verify() zeigt dafür «Wenig»/«Mittel» als gewählt
        VerifyLevel.entries.filter { it != VerifyLevel.OFF }.forEach { lv ->
            Row(
                Modifier.fillMaxWidth().clickable { chooseLevel(lv) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = p.verify() == lv, onClick = { chooseLevel(lv) })
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text(lv.label, color = MaterialTheme.colorScheme.onSurface)
                    Text(lv.sub, style = MaterialTheme.typography.bodySmall,
                        color = if (lv == VerifyLevel.FULL) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (deleting) HintMore(str(R.string.profile_verify_required))
    }
}

/**
 * Block «Heimatland» in der Karte «Ordnerstruktur» (SYNC-20261120-481, UX -480 §5). [editable] (global noch nicht festgelegt):
 * Erklärung und Auswahl ohne Vorbelegung, bei [error] (Weiter/Speichern ohne Wahl) roter Text mit Warnsymbol und Scrollen zum
 * Feld ([scrollTick] > 0). Sonst reine Anzeige mit Hinweis auf die Einstellung.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeCountryBlock(homeIso: String?, editable: Boolean, error: Boolean, scrollTick: Int, onPick: (String) -> Unit) {
    if (editable) {
        val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
        LaunchedEffect(scrollTick) { if (scrollTick > 0) requester.bringIntoView() }
        Text(str(R.string.profile_home_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        Hint(str(R.string.profile_home_ask))
        Column(Modifier.fillMaxWidth().bringIntoViewRequester(requester)) {
            HomeCountryField(homeIso, str(R.string.home_choose), onPick, error = if (error) str(R.string.wizard_missing_home) else null)
        }
        Hint(str(R.string.profile_home_ask_more))
    } else if (homeIso != null) {
        val name = homeCountryName(homeIso, null)
        Text(
            if (homeIso.isEmpty()) str(R.string.profile_home_value_none) else str(R.string.profile_home_value, name),
            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
        )
        Hint(str(R.string.profile_home_set_more))
    }
}

/** Beispielpfad je Ordnerstruktur (Text in den Sprachdateien) */
private fun layoutExample(l: com.sync2pc.app.data.FolderLayout): String = str(when (l) {
    com.sync2pc.app.data.FolderLayout.MONTH_SUFFIX -> R.string.profile_layout_ex_month_suffix
    com.sync2pc.app.data.FolderLayout.COUNTRY_FOLDER -> R.string.profile_layout_ex_country_folder
    com.sync2pc.app.data.FolderLayout.COUNTRY_SUBFOLDER -> R.string.profile_layout_ex_country_subfolder
    com.sync2pc.app.data.FolderLayout.MONTH_ONLY -> R.string.profile_layout_ex_month_only
    com.sync2pc.app.data.FolderLayout.YEAR_ONLY -> R.string.profile_layout_ex_year_only
    com.sync2pc.app.data.FolderLayout.YEAR_COUNTRY_SUFFIX -> R.string.profile_layout_ex_year_country_suffix
    com.sync2pc.app.data.FolderLayout.YEAR_COUNTRY_SUBFOLDER -> R.string.profile_layout_ex_year_country_subfolder
    com.sync2pc.app.data.FolderLayout.FLAT -> R.string.profile_layout_ex_flat
})

/**
 * Fotos-Profil: Ordnerstruktur auf dem PC (SYNC-20261109-085, DEC-148/151: Wertfeld mit Auswahlliste).
 * Schalter «Nach Land sortieren» über dem Wertfeld (SYNC-20261117-454, UX -451 Variante A): wählt zwischen Codes,
 * die Auswahl zeigt nur die zur Stellung passenden Einträge; bei «Struktur beibehalten» ausgegraut.
 * [lockedText] != null = nur Anzeige mit diesem Hinweis (nach dem ersten Sync oder während eines Laufs);
 * [adoptedFrom] = Name des Profils, dessen Struktur wegen gleichem Ziel übernommen wurde.
 */
@Composable
internal fun FolderLayoutCard(
    layout: com.sync2pc.app.data.FolderLayout, lockedText: String?, adoptedFrom: String?, pickable: Boolean = true,
    // Heimatland (SYNC-20261120-481, UX -480 §5): [homeIso] = Wert (null = nicht festgelegt/gewählt, "" = «Kein Heimatland»);
    // [homeEditable] = noch nicht global festgelegt -> Auswahl (Pflicht im Assistenten), sonst reine Anzeige mit Hinweis
    homeIso: String? = null, homeEditable: Boolean = false, homeError: Boolean = false, homeScrollTick: Int = 0,
    onHomePick: (String) -> Unit = {},
    onPick: (com.sync2pc.app.data.FolderLayout) -> Unit,
    // Zusatzebenen unter der Struktur (SYNC-20261125-583); bei «Struktur beibehalten» ohne Wirkung und nicht wählbar
    splitType: Boolean = false, splitSource: Boolean = false,
    onSplitType: (Boolean) -> Unit = {}, onSplitSource: (Boolean) -> Unit = {},
    /** Name des Quellordners im Beispielpfad (aus dem ersten Quellordner des Profils); null = noch keiner, dann «Camera» */
    exampleSource: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    val countryHintRes = if (homeIso == "") R.string.profile_layout_country_hint_none else R.string.profile_layout_country_hint
    val flat = layout == com.sync2pc.app.data.FolderLayout.FLAT
    // Stellung des Schalters: aus dem Code; bei «Struktur beibehalten» bleibt die letzte Stellung (Standard an)
    // rememberSaveable (SYNC-20261120-467): bleibt über Konfigurationswechsel erhalten
    var lastCountryOn by rememberSaveable { mutableStateOf(true) }
    // Zuletzt gewählte Variante mit Land je Familie, damit an -> aus -> an sie wiederherstellt (UX -451 §4.1);
    // gespeichert als Liste der Codes
    val lastWithCountry = rememberSaveable(saver = androidx.compose.runtime.saveable.Saver<androidx.compose.runtime.snapshots.SnapshotStateMap<com.sync2pc.app.data.FolderLayout.Family, com.sync2pc.app.data.FolderLayout>, ArrayList<String>>(
        save = { m -> ArrayList(m.values.map { it.code }) },
        restore = { l -> mutableStateMapOf<com.sync2pc.app.data.FolderLayout.Family, com.sync2pc.app.data.FolderLayout>().also { m ->
            l.mapNotNull { com.sync2pc.app.data.FolderLayout.parse(it) }.forEach { m[it.family] = it }
        } },
    )) { mutableStateMapOf<com.sync2pc.app.data.FolderLayout.Family, com.sync2pc.app.data.FolderLayout>() }
    LaunchedEffect(layout) {
        if (!flat) lastCountryOn = layout.withCountry
        if (layout.withCountry) lastWithCountry[layout.family] = layout
    }
    val countryOn = if (flat) lastCountryOn else layout.withCountry
    val editable = lockedText == null && pickable
    SectionCard(str(R.string.profile_layout_title)) {
        SwitchRow(
            title = str(R.string.profile_layout_country_switch),
            checked = countryOn,
            subtitle = str(if (flat) R.string.profile_layout_country_flat else countryHintRes),
            enabled = editable && !flat,
        ) { on -> onPick(layout.switchCountry(on, lastWithCountry[layout.family])) }
        val value = layout.label
        if (editable) ValueField(str(R.string.profile_layout_title), value) { open = true }
        else Column {
            Text(str(R.string.profile_layout_title), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        // SYNC-20261126-589 C1, C5: erst die Trenn-Schalter (bei «Struktur beibehalten» ausgeblendet), dann EIN Beispielblock
        if (!flat) {
            SwitchRow(
                title = str(R.string.split_source_title), checked = splitSource,
                subtitle = str(R.string.split_source_hint), enabled = editable,
            ) { on -> onSplitSource(on) }
            SwitchRow(
                title = str(R.string.split_type_title), checked = splitType,
                subtitle = str(R.string.split_type_hint), enabled = editable,
            ) { on -> onSplitType(on) }
        }
        // C2: Struktur und Schalter zusammen; «Ohne Land» (nur bei Strukturen mit Land) direkt darunter mit denselben Zusatzebenen
        val source = if (!flat && splitSource) exampleSource ?: "Camera" else null
        val photos = if (!flat && splitType) str(R.string.folder_type_photos) else null
        val videos = if (!flat && splitType) str(R.string.folder_type_videos) else null
        Column {
            LayoutExample.lines(layoutExample(layout), source, photos, videos).forEach { Hint(it) }
            if (layout.withCountry) Hint(LayoutExample.withExtras(str(
                if (layout.family == com.sync2pc.app.data.FolderLayout.Family.YEAR) R.string.profile_layout_example_none_year
                else R.string.profile_layout_example_none), source, photos))
        }
        if (layout.withCountry) HomeCountryBlock(homeIso, homeEditable, homeError, homeScrollTick, onHomePick)
        if (flat) Hint(str(R.string.profile_layout_flat_hint))
        if (adoptedFrom != null) Hint(str(R.string.profile_layout_adopted, adoptedFrom))
        Hint(lockedText ?: str(R.string.profile_layout_hint))
    }
    if (open) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = { open = false },
        title = { Text(str(R.string.profile_layout_pick_title), modifier = Modifier.testTag("nav_profil_ordnerstruktur_titel")) },
        text = {
            // Scrollbar: sechs Einträge mit Beispielen sind bei Schrift 2,0 höher als der Bildschirm (UX -451 §9)
            DialogScroll(spacing = Arrangement.spacedBy(4.dp)) {
                com.sync2pc.app.data.FolderLayout.choices(countryOn).forEach { l ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(l); open = false },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = l == layout, onClick = { onPick(l); open = false })
                        Column(Modifier.padding(vertical = 4.dp)) {
                            Text(l.label)
                            Hint(layoutExample(l))
                        }
                    }
                }
                // Heimatland und Fotos ohne Standort (gilt für Monat und Jahr; die Beispiele stehen je Eintrag)
                if (countryOn) Hint(str(countryHintRes))
                Hint(str(R.string.profile_layout_hint))
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = { open = false }, modifier = Modifier.testTag("nav_profil_ordnerstruktur_abbrechen")) { Text(str(R.string.common_cancel)) } },
    )
}

@file:OptIn(ExperimentalMaterial3Api::class)

package com.sync2pc.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.l10n.plural
import com.sync2pc.app.l10n.str
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.GlobalSettings
import com.sync2pc.app.data.Profile
import com.sync2pc.app.data.messageText
import com.sync2pc.app.sync.PreviewEntry
import com.sync2pc.app.sync.SyncEngine
import com.sync2pc.app.sync.Notifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Simulation (Trockenlauf) für EIN Profil: zeigt, welche Datei in welchen Ordner käme bzw. was der
 * Ordner-Sync tun würde – ohne etwas zu übertragen. Wahlweise nur die ersten X Dateien (schneller).
 */
@Composable
fun PreviewScreen(profileId: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDatabase.get(ctx).dao() }
    val settings = remember { GlobalSettings(ctx) }
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<Profile?>(null) }
    var running by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var statusFailed by remember { mutableStateOf(false) }
    // V1: Offline-Vorschau (PC nicht erreichbar): Liste zeigt nur eine Annahme
    var offline by remember { mutableStateOf(false) }
    // V2: Ergebnis ohne Aktionen erklären; Typ des Profils für den passenden Wortlaut
    var statusEmptyOk by remember { mutableStateOf(false) }
    var mirrorProfile by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<List<PreviewEntry>?>(null) }
    val expanded = remember { mutableStateMapOf<String, Boolean>() }
    // 0 = alle
    var all by remember { mutableStateOf(settings.previewLimit == 0) }
    var limitText by remember { mutableStateOf((settings.previewLimit.takeIf { it > 0 } ?: 100).toString()) }
    val limit = limitText.toIntOrNull()?.takeIf { it in 1..100_000 }

    LaunchedEffect(profileId) { profile = withContext(Dispatchers.IO) { dao.profile(profileId) } }
    // Zurück-Geste führt ins Profil (nicht zur Startseite)
    androidx.activity.compose.BackHandler { onBack() }

    fun start() {
        val p = profile ?: return
        val max = if (all) Int.MAX_VALUE else (limit ?: return)
        settings.previewLimit = if (all) 0 else max
        running = true; result = null; statusFailed = false; offline = false; statusEmptyOk = false; status = str(R.string.preview_starting); expanded.clear()
        scope.launch {
            val onProgress: (com.sync2pc.app.sync.SyncProgress) -> Unit = { pr ->
                status = if (pr.totalFiles > 0) "${pr.phase} ${pr.doneFiles} / ${pr.totalFiles}" else pr.phase
            }
            val engine: com.sync2pc.app.sync.SyncRunner =
                if (p.type() == com.sync2pc.app.data.ProfileType.MIRROR)
                    com.sync2pc.app.mirror.MirrorEngine(ctx, p, com.sync2pc.app.l10n.Msg.of(R.string.profile_simulation), dryRun = true, onProgress = onProgress, previewLimit = max, pcAccess = com.sync2pc.app.sync.PcAccess.USER)
                else SyncEngine(ctx, p, com.sync2pc.app.l10n.Msg.of(R.string.profile_simulation), dryRun = true, onProgress = onProgress, previewLimit = max, pcAccess = com.sync2pc.app.sync.PcAccess.USER)
            val run = withContext(Dispatchers.IO) { engine.run() }
            result = engine.preview.toList()
            status = run.messageText()
            offline = run.messageCode?.contains("eng_offline_preview") == true
            statusFailed = run.status == com.sync2pc.app.data.RunStatus.FAILED || offline
            mirrorProfile = p.type() == com.sync2pc.app.data.ProfileType.MIRROR
            // Nur die Standardzeile "0 Aktionen simuliert" entfällt; andere Meldungen bleiben sichtbar
            statusEmptyOk = !offline && run.status != com.sync2pc.app.data.RunStatus.FAILED &&
                result.orEmpty().isEmpty() && (run.messageCode?.contains("eng_actions_all") == true)
            running = false
        }
    }

    ScreenScaffold(title = str(R.string.profile_simulation) + (profile?.let { " – ${it.name}" } ?: ""), nav = "simulation", onBack = onBack) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                SectionCard {
                    Hint(str(R.string.preview_hint))
                    // SYNC-20261125-573 (4), SYNC-20261126-589 D1: der Umbruch fluchtet mit «Nur die ersten», der Radioknopf steht mittig
                    // zur ersten Zeile. Alle Teile haben dieselbe Mindesthöhe wie das Eingabefeld (wächst mit der Schrift)
                    val lineHeight = with(LocalDensity.current) {
                        maxOf(56.dp, MaterialTheme.typography.bodyLarge.lineHeight.toDp() + 32.dp)
                    }
                    Row(Modifier.fillMaxWidth().clickable { all = false }, verticalAlignment = Alignment.Top) {
                        Box(Modifier.height(lineHeight), contentAlignment = Alignment.Center) {
                            RadioButton(selected = !all, onClick = { all = false })
                        }
                        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                        androidx.compose.foundation.layout.FlowRow(Modifier.weight(1f)) {
                            Box(Modifier.height(lineHeight), contentAlignment = Alignment.CenterStart) {
                                Text(str(R.string.preview_only_first), softWrap = false)
                            }
                            OutlinedTextField(
                                limitText, { v -> limitText = v.filter { it.isDigit() }.take(6); all = false },
                                singleLine = true, isError = !all && limit == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.padding(horizontal = 8.dp).width(96.dp).heightIn(min = lineHeight),
                            )
                            Box(Modifier.height(lineHeight), contentAlignment = Alignment.CenterStart) {
                                Text(str(R.string.preview_files), softWrap = false)
                            }
                        }
                    }
                    // V3: Fehlertext mit Bereich statt nur rotem Rahmen
                    if (!all && limit == null) ErrorText(str(R.string.preview_limit_error))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { all = true }) {
                        RadioButton(selected = all, onClick = { all = true })
                        Text(str(R.string.preview_all_files))
                    }
                    Hint(str(R.string.preview_all_hint))
                    Button(onClick = { start() }, enabled = !running && profile != null && (all || limit != null)) {
                        Text(str(R.string.preview_start))
                    }
                    if (running) LinearProgressIndicator(Modifier.fillMaxWidth())
                    status?.let { if (statusEmptyOk) Unit else if (statusFailed) ErrorText(it) else Text(it) }
                }
            }
            val r = result
            if (r != null) {
                val groups = r.groupBy { it.targetFolder }.toSortedMap()
                // V1: im Offline-Fall steht der Hinweis immer bei der Liste, nicht nur in der Statuszeile
                if (offline) item { ErrorText(str(R.string.preview_offline_assumption)) }
                if (r.isEmpty() && !offline && !statusFailed) {
                    // V2: leeres Ergebnis erklären, "0 Dateien in 0 Ordner" entfällt
                    item { Text(str(if (mirrorProfile) R.string.preview_nothing_to_do else R.string.preview_nothing_new),
                        style = MaterialTheme.typography.titleMedium) }
                } else if (r.isNotEmpty()) item { Text(plural(R.plurals.preview_summary, r.size, r.size, plural(R.plurals.free_n_folders, groups.size)),
                    style = MaterialTheme.typography.titleMedium) }
                // SYNC-20261126-589 D2: Datenmenge der simulierten, zu übertragenden Dateien (Fotoprofile)
                val p = profile
                if (r.isNotEmpty() && !mirrorProfile && p != null) item(key = "preview-size") {
                    TransferSizeSummary(r, p.includeImages, p.includeVideos)
                }
                groups.forEach { (folder, entries) ->
                    item(key = folder) {
                        val open = expanded[folder] == true
                        Card(Modifier.fillMaxWidth().clickable { expanded[folder] = !open }) {
                            Column(Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        groupLabel(folder), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                                        color = if (entries.first().needsDecision) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text("${entries.size}")
                                }
                                if (entries.first().needsDecision) Hint(str(R.string.preview_needs_decision))
                                if (open) {
                                    entries.take(200).forEach { Text(it.fileName, style = MaterialTheme.typography.bodySmall) }
                                    if (entries.size > 200) Hint(str(R.string.preview_more, entries.size - 200))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** «Zu übertragen: …» samt je einer Zeile für Fotos und Videos (nur im Profil eingeschaltete Typen) */
@Composable
private fun TransferSizeSummary(entries: List<PreviewEntry>, images: Boolean, videos: Boolean) {
    @Composable
    fun sizeText(list: List<PreviewEntry>): String {
        val sum = TransferSize.of(list)
        val text = Notifications.formatBytes(sum.bytes)
        return if (sum.incomplete) str(R.string.preview_size_at_least, text) else text
    }
    Column {
        Text(str(R.string.preview_to_transfer, sizeText(entries)), style = MaterialTheme.typography.bodyLarge)
        if (images) entries.filter { !it.video }.let { Text(str(R.string.preview_to_transfer_photos, it.size, sizeText(it)), style = MaterialTheme.typography.bodyMedium) }
        if (videos) entries.filter { it.video }.let { Text(str(R.string.preview_to_transfer_videos, it.size, sizeText(it)), style = MaterialTheme.typography.bodyMedium) }
    }
}

/** V4: "2026\? (12)" (Ordner noch offen) als verständlicher Text, z. B. "2026 – Dezember (Ordner noch offen)" */
private fun groupLabel(folder: String): String {
    val g = PreviewGroupLabel.parse(folder) ?: return folder
    return str(R.string.preview_group_open, PreviewGroupLabel.title(g, monthNames))
}
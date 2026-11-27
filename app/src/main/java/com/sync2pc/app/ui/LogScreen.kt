package com.sync2pc.app.ui

import androidx.compose.ui.platform.testTag
import com.sync2pc.app.data.RunStatus

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.l10n.str
import com.sync2pc.app.data.AppDatabase
import com.sync2pc.app.data.LogItem
import com.sync2pc.app.data.RunGrouping
import com.sync2pc.app.data.SyncRun
import com.sync2pc.app.data.messageText
import com.sync2pc.app.data.text
import com.sync2pc.app.data.triggerText
import androidx.compose.material3.FilterChip
import com.sync2pc.app.diag.Diagnostics
import com.sync2pc.app.sync.Notifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LogScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDatabase.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    // Alle Läufe der letzten 90 Tage (älter löscht pruneRuns), höchstens 2000
    val runs by remember { dao.runsFlow(2000) }.collectAsState(initial = emptyList())
    var open by remember { mutableStateOf<Long?>(null) }
    var openGroup by remember { mutableStateOf<Long?>(null) }
    val settings = remember { com.sync2pc.app.data.GlobalSettings(ctx) }
    var onlyErrors by remember { mutableStateOf(settings.logFilterErrors) }
    var onlyTransfers by remember { mutableStateOf(settings.logFilterTransfers) }
    val grouped = remember(runs) { RunGrouping.group(runs) }
    val shown = RunGrouping.filter(grouped, onlyErrors, onlyTransfers)
    var confirmClear by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }

    // L2: Filter gelten nur, solange die Seite offen ist; beim Verlassen zurück auf «Alle»
    DisposableEffect(Unit) {
        onDispose { settings.logFilterErrors = false; settings.logFilterTransfers = false }
    }

    if (confirmClear) AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = { confirmClear = false },
        title = { Text(str(R.string.log_clear_title), modifier = Modifier.testTag("nav_verlauf_loeschen_titel")) },
        text = { Text(str(R.string.log_clear_text, runs.size)) },
        dismissButton = { TextButton(onClick = { confirmClear = false }, modifier = Modifier.testTag("nav_verlauf_loeschen_abbrechen")) { Text(str(R.string.common_cancel)) } },
        confirmButton = {
            TextButton(onClick = {
                confirmClear = false
                scope.launch {
                    // Vor dem Löschen zwischenhalten, damit «Rückgängig» alles unverändert wiederherstellen kann
                    val savedRuns = withContext(Dispatchers.IO) { dao.clearableRuns() }
                    val savedLogs = withContext(Dispatchers.IO) { dao.allLogEntries() }
                    withContext(Dispatchers.IO) { dao.clearLogs(); dao.clearRuns() }
                    val res = snackbar.showSnackbar(
                        message = str(R.string.log_cleared),
                        actionLabel = str(R.string.log_undo),
                        duration = SnackbarDuration.Long,
                    )
                    if (res == SnackbarResult.ActionPerformed) withContext(Dispatchers.IO) {
                        dao.restoreRuns(savedRuns); dao.restoreLogs(savedLogs)
                    }
                }
            }, modifier = Modifier.testTag("nav_verlauf_loeschen_bestaetigen")) { Text(str(R.string.log_clear), color = MaterialTheme.colorScheme.error) }
        },
    )

    ScreenScaffold(
        title = str(R.string.home_cd_log),
        nav = "verlauf",
        onBack = onBack,
        snackbarHost = { LeoSnackbarHost(snackbar) },
        actions = {
            IconButton(modifier = Modifier.testTag("nav_verlauf_teilen"), onClick = {
                scope.launch {
                    try {
                        val text = Diagnostics.logExport(ctx)
                        Diagnostics.shareAsFile(ctx, text, str(R.string.log_export_file, Diagnostics.fileStamp()))
                    } catch (e: Exception) {
                        android.widget.Toast.makeText(ctx, str(R.string.log_export_failed, e.message ?: ""), android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }) { Icon(Icons.Filled.Share, str(R.string.log_share)) }
            IconButton(onClick = { confirmClear = true }, enabled = runs.isNotEmpty(), modifier = Modifier.testTag("nav_verlauf_papierkorb")) {
                Icon(Icons.Filled.Delete, str(R.string.log_clear))
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                // SYNC-20261112-252 P2: Chip-Text einzeilig (kein Wortbruch). Bei grosser Schrift teilen «Alle» und «Fehler» die Breite,
                // «Übertragungen» steht in einer eigenen Zeile mit voller Breite.
                val big = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.4f
                val chipText: @Composable (String) -> Unit = { Text(it, maxLines = 1, softWrap = false) }
                val chipAll: @Composable (Modifier) -> Unit = { m ->
                    // "Alle" = kein Filter (setzt beide zurück); "Fehler"/"Übertragungen" einzeln oder zusammen
                    FilterChip(selected = !onlyErrors && !onlyTransfers, onClick = {
                        onlyErrors = false; onlyTransfers = false
                        settings.logFilterErrors = false; settings.logFilterTransfers = false
                    }, label = { chipText(str(R.string.free_all)) }, leadingIcon = checkIcon(!onlyErrors && !onlyTransfers), modifier = m)
                }
                val chipErrors: @Composable (Modifier) -> Unit = { m ->
                    FilterChip(selected = onlyErrors, onClick = { onlyErrors = !onlyErrors; settings.logFilterErrors = onlyErrors },
                        label = { chipText(str(R.string.log_filter_errors)) }, leadingIcon = checkIcon(onlyErrors), modifier = m)
                }
                val chipTransfers: @Composable (Modifier) -> Unit = { m ->
                    FilterChip(selected = onlyTransfers, onClick = { onlyTransfers = !onlyTransfers; settings.logFilterTransfers = onlyTransfers },
                        label = { chipText(str(R.string.log_filter_transfers)) }, leadingIcon = checkIcon(onlyTransfers), modifier = m)
                }
                if (big) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        chipAll(Modifier.weight(1f)); chipErrors(Modifier.weight(1f))
                    }
                    chipTransfers(Modifier.fillMaxWidth())
                } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chipAll(Modifier); chipErrors(Modifier); chipTransfers(Modifier)
                }
            }
            if (shown.isEmpty()) item {
                Text(str(when {
                    runs.isEmpty() -> R.string.log_empty
                    onlyErrors && onlyTransfers -> R.string.log_empty_both
                    onlyErrors -> R.string.log_empty_errors
                    else -> R.string.log_empty_transfers
                }))
            }
            items(shown, key = { item ->
                when (item) {
                    is LogItem.Single -> "r" + item.run.id
                    is LogItem.Idle -> "g" + item.runs.first().id
                }
            }) { item ->
                when (item) {
                    is LogItem.Single -> RunCard(item.run, open == item.run.id) {
                        open = if (open == item.run.id) null else item.run.id
                    }
                    is LogItem.Idle -> {
                        val gid = item.runs.first().id
                        IdleCard(item.runs, openGroup == gid) { openGroup = if (openGroup == gid) null else gid }
                    }
                }
            }
        }
    }
}

/** Haken vor gewählten Filter-Chips (Auswahl nicht nur an der Füllfarbe erkennbar) */
private fun checkIcon(selected: Boolean): (@Composable () -> Unit)? =
    if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(FilterChipDefaults.IconSize)) }) else null

/** Handlungsempfehlung je Fehlerart (L1); nur Anzeige, erkannt am Text des Eintrags; null = kein eigener Rat */
internal fun errorAdviceRes(text: String): Int? = when {
    // SYNC-20261127-666: PC nicht erkannt bzw. anderer PC: Die Meldung nennt den nächsten Schritt selbst; «erneut synchronisieren» führt nicht zum Ziel
    Regex("antwortet ein anderer PC als bisher|A different PC answers|ist noch nicht erkannt|is not recognised yet|liefert keine Kennung|provides no ID", RegexOption.IGNORE_CASE)
        .containsMatchIn(text) -> null
    // SYNC-20261127-678: Die Meldung nennt den gesperrten Ordner und den nächsten Schritt selbst
    Regex("Kein Zugriff auf den Ordner|No access to the folder", RegexOption.IGNORE_CASE).containsMatchIn(text) -> null
    // SYNC-20261122-564: Texte aus fileError() (DE/EN), vor der allgemeinen Verbindungsregel
    Regex("kein Speicherplatz mehr frei|no free storage left", RegexOption.IGNORE_CASE).containsMatchIn(text) -> R.string.log_advice_pc_full
    Regex("signiert seine Antworten nicht mehr|no longer signs its replies|SmbSigningRejected|Unsigned reply", RegexOption.IGNORE_CASE).containsMatchIn(text) -> R.string.log_advice_signing
    // SYNC-20261127-649: Halt des ganzen Laufs; eigener Rat ohne «Nichts wurde gelöscht» (der Meldungstext sagt es, wenn es zutrifft)
    Regex("darf in diese Freigabe nicht schreiben|is not allowed to write to this share", RegexOption.IGNORE_CASE).containsMatchIn(text) -> R.string.log_advice_write_halted
    Regex("Keine Schreibrechte auf der Freigabe|Kein Schreibrecht auf der PC-Freigabe|No write permission on the PC share", RegexOption.IGNORE_CASE).containsMatchIn(text) -> R.string.log_advice_write_denied
    Regex("FileNotFound|ENOENT|No such file", RegexOption.IGNORE_CASE).containsMatchIn(text) -> R.string.log_advice_missing
    Regex("UnknownHost|Unable to resolve|SocketException|SocketTimeout|ConnectException|ECONN|timed? ?out|Connection|SMB|network|Netzwerk|Verbindung", RegexOption.IGNORE_CASE)
        .containsMatchIn(text) -> R.string.log_advice_connection
    else -> R.string.log_advice_unknown
}

/** Mehrere aufeinanderfolgende Läufe ohne Übertragung als ein Eintrag; antippen zeigt die einzelnen Läufe */
@Composable
private fun IdleCard(runs: List<SyncRun>, expanded: Boolean, onClick: () -> Unit) {
    val newest = runs.first()
    val oldest = runs.last()
    val profiles = runs.map { it.profileName.trim() }.distinct().joinToString(", ")
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Kein "OK" mehr (0.9.0): hervorgehoben wird nur, was nicht OK ist
                Text(str(R.string.log_idle_group, runs.size), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall)
            }
            val end = formatTime(newest.finishedAt ?: newest.startedAt)
            val start = formatTime(oldest.startedAt)
            // Gleicher Tag -> beim Ende nur die Uhrzeit
            val endShort = if (start.substringBefore(' ') == end.substringBefore(' ')) end.substringAfter(' ') else end
            Hint("$start – $endShort · $profiles")
            if (expanded) runs.forEach { r ->
                Text("#${r.id} · ${formatTime(r.startedAt)} · ${r.profileName} (${r.triggerText()})",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun RunCard(r: SyncRun, expanded: Boolean, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDatabase.get(ctx).dao() }
    val warnColor = LocalLeoSyncExtraColors.current.warning
    val (label, color) = when (r.status) {
        RunStatus.OK -> str(R.string.common_ok) to MaterialTheme.colorScheme.primary
        RunStatus.PARTIAL -> str(R.string.log_status_partial) to warnColor
        RunStatus.FAILED -> str(R.string.log_status_failed) to MaterialTheme.colorScheme.error
        RunStatus.CANCELLED -> str(R.string.log_status_paused) to MaterialTheme.colorScheme.onSurfaceVariant
        RunStatus.INTERRUPTED -> str(R.string.log_status_interrupted) to MaterialTheme.colorScheme.onSurfaceVariant
        RunStatus.WAITING -> str(R.string.log_status_waiting) to warnColor
        else -> str(R.string.log_status_running) to MaterialTheme.colorScheme.primary
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#${r.id} · " + formatTime(r.startedAt) + " · " + r.profileName.trim(), modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall)
                if (r.status != RunStatus.OK) Text(label, color = color)
            }
            Hint(str(R.string.log_trigger, r.triggerText()))
            Text(r.messageText())
            if (r.bytes > 0) Hint(Notifications.formatBytes(r.bytes))
            if (expanded) {
                val entries by remember(r.id) { dao.logFlow(r.id) }.collectAsState(initial = emptyList())
                val firstError = entries.takeLast(300).firstOrNull { it.level == "E" }
                entries.takeLast(300).forEach { e ->
                    Text(
                        "${formatClock(e.time)}  ${e.text()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = when (e.level) {
                            "E" -> MaterialTheme.colorScheme.error
                            "W" -> warnColor
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                    )
                    // Empfehlung unter dem ersten Fehler; der technische Text bleibt darüber als Zeile erhalten
                    val advice = if (e === firstError) errorAdviceRes(e.text()) else null
                    if (advice != null) Text(
                        str(advice),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

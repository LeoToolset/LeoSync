package com.sync2pc.app.ui

import android.content.Context
import com.sync2pc.app.data.GlobalSettings
import com.sync2pc.app.sync.ProblemStore
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.data.SyncDao
import com.sync2pc.app.l10n.str
import com.sync2pc.app.sync.PcFinder
import com.sync2pc.app.sync.PcMove
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Neue Adresse eines PCs übernehmen («PC neu suchen», Profil-Editor und Startseite): alle Profile des PCs in einer Transaktion, danach die
 * Merker ausserhalb der Datenbank (Signierpflicht und Verschlüsselungsstatus hängen am Pfad) und die durch die neue Adresse erledigten
 * PC-Meldungen, Wartezustand und Überspring-Grund (SYNC-20261126-620). Kein Synchronisierungslauf, die Planung bleibt. Rückgabe: geänderte Profile.
 */
internal suspend fun applyPcMove(ctx: Context, dao: SyncDao, oldHost: String, guid: String, newHost: String): List<PcMove.Change> = withContext(Dispatchers.IO) {
    val changes = dao.moveHost(oldHost, guid, newHost)
    for (c in changes) {
        com.sync2pc.app.smb.SigningStatus.carryOver(c.before, c.after)
        com.sync2pc.app.smb.EncryptionStatus.lastKnown(c.before)?.let { com.sync2pc.app.smb.EncryptionStatus.record(c.after, it) }
    }
    if (changes.isNotEmpty()) {
        val ids = changes.map { it.after.id }.toSet()
        val problems = ProblemStore(ctx)
        val obsolete = ids.filter { problems.get(it)?.kind in PcMove.OBSOLETE_PROBLEMS }
        for (id in obsolete) problems.clearKinds(id, PcMove.OBSOLETE_PROBLEMS)
        GlobalSettings(ctx).clearAfterPcMove(ids, removedProblem = obsolete.isNotEmpty())
    }
    changes
}

/**
 * Dialog «PC im Heimnetz suchen» (SYNC-20261125-580, Gestaltung nach SYNC-20261126-589 A und B). Die Suche startet beim Öffnen des Dialogs
 * (nur auf Antippen der Schaltfläche) bzw. mit «Erneut suchen», läuft nur im WLAN und endet mit dem Schliessen.
 *  - Einrichtung ([savedGuid] = null): Trefferliste, Antippen übernimmt die Adresse ([onPick]); vor der Wahl werden keine Zugangsdaten gesendet.
 *  - «PC neu suchen» ([savedGuid] gesetzt): angeboten wird nur ein Gerät mit der gespeicherten Kennung oder dem gespeicherten Rechnernamen
 *    ([savedNames]); [onMove] erst nach «Übernehmen».
 *
 * Die Knöpfe stehen untereinander (volle Breite), damit sie auch bei grosser Schrift nie überlappen; lange Inhalte scrollen.
 */
@Composable
internal fun PcSearchDialog(
    savedGuid: String?,
    savedHost: String,
    savedNames: com.sync2pc.app.sync.PcNames? = null,
    onPick: (host: String) -> Unit,
    onMove: (oldHost: String, newHost: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var progress by remember { mutableStateOf(0 to 1) }
    var outcome by remember { mutableStateOf<PcFinder.Outcome?>(null) }
    LaunchedEffect(attempt) {
        outcome = null
        progress = 0 to 1
        outcome = PcFinder.search(ctx) { done, total -> progress = done to total }
    }
    val result = outcome
    val decision = (result as? PcFinder.Outcome.Done)?.takeIf { savedGuid != null }
        ?.let { PcFinder.decideRediscover(it.found, savedGuid.orEmpty(), savedHost, savedNames) }
    val moved = decision as? PcFinder.Rediscover.Moved
    AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = onDismiss,
        title = {
            DialogTitleText(str(when {
                moved != null -> R.string.pcsearch_again_found_title
                savedGuid != null -> R.string.pcsearch_again_title
                else -> R.string.pcsearch_title
            }), Modifier.testTag("nav_pc_suche_titel"))
        },
        text = {
            DialogScroll(spacing = Arrangement.spacedBy(8.dp)) {
                when {
                    result == null -> {
                        Text(str(R.string.pcsearch_running, progress.first, progress.second))
                        LinearProgressIndicator(progress = { progress.first.toFloat() / progress.second.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
                        Text(str(R.string.pcsearch_only_wifi), style = MaterialTheme.typography.bodySmall)
                    }
                    result is PcFinder.Outcome.NoWifi -> Text(str(R.string.pcsearch_no_wifi))
                    result is PcFinder.Outcome.NoPermission -> Text(str(R.string.pcsearch_no_permission))
                    decision != null -> when (decision) {
                        is PcFinder.Rediscover.None -> Text(str(R.string.pcsearch_again_none))
                        is PcFinder.Rediscover.Multiple -> Text(str(R.string.pcsearch_again_multiple, decision.hosts.joinToString(", ")))
                        is PcFinder.Rediscover.Unchanged -> Text(str(R.string.pcsearch_again_unchanged, decision.host))
                        is PcFinder.Rediscover.Moved -> Text(str(R.string.pcsearch_again_found, decision.found.host, decision.oldHost))
                    }
                    result is PcFinder.Outcome.Done -> {
                        if (result.found.isEmpty()) Text(str(R.string.pcsearch_none))
                        else {
                            Text(str(R.string.pcsearch_pick_hint))
                            result.found.forEach { f -> PcHitRow(f) { onPick(f.host) } }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogButtonColumn {
                when {
                    // Nur «Übernehmen» ändert etwas
                    moved != null -> {
                        StackedButton(str(R.string.pcsearch_again_apply), modifier = Modifier.testTag("nav_pc_suche_uebernehmen")) { onMove(moved.oldHost, moved.found.host) }
                        StackedButton(str(R.string.common_cancel), modifier = Modifier.testTag("nav_pc_suche_abbrechen"), onClick = onDismiss)
                    }
                    result == null -> StackedButton(str(R.string.common_cancel), modifier = Modifier.testTag("nav_pc_suche_abbrechen"), onClick = onDismiss)
                    else -> {
                        val retry = decision !is PcFinder.Rediscover.Unchanged &&
                            !(savedGuid == null && result is PcFinder.Outcome.Done && result.found.isNotEmpty())
                        if (retry) StackedButton(str(R.string.pcsearch_retry), modifier = Modifier.testTag("nav_pc_suche_erneut")) { attempt++ }
                        StackedButton(str(R.string.pcsearch_close), modifier = Modifier.testTag("nav_pc_suche_schliessen"), onClick = onDismiss)
                    }
                }
            }
        },
    )
}

/**
 * Trefferzeile, sichtbar antippbar: Name als Überschrift (darunter die Adresse), ohne Namen die Adresse (darunter «Name unbekannt»);
 * bei Windows-Merkmal darunter die Kennzeichnung «Windows» (SYNC-20261128-725), nie eine Gegenaussage.
 */
@Composable
private fun PcHitRow(found: PcFinder.Found, onClick: () -> Unit) {
    val name = PcFinder.displayName(found)
    OutlinedCard(onClick = onClick, modifier = Modifier.fillMaxWidth().semantics { role = Role.Button }) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(AppIcons.Computer, contentDescription = null)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(name ?: found.host, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(if (name != null) found.host else str(R.string.pcsearch_no_name),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (found.windows) {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small,
                        modifier = Modifier.padding(top = 4.dp)) {
                        Text(str(R.string.pcsearch_windows), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

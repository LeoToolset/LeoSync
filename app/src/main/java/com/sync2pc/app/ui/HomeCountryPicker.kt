package com.sync2pc.app.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.data.HomeCountry
import com.sync2pc.app.geo.CountryLookup
import com.sync2pc.app.l10n.str
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Anzeigename eines Heimatland-Werts (SYNC-20261120-481): "" = «Kein Heimatland», sonst Landesname in der App-Sprache
 * (Rückfall Kürzel). [quoted] = «Kein Heimatland» in Anführungszeichen (für Sätze).
 */
internal fun homeCountryName(iso: String, lookup: CountryLookup?, quoted: Boolean = false): String =
    if (iso.isEmpty()) str(if (quoted) R.string.home_none_quoted else R.string.home_none)
    else lookup?.nameFor(iso, null) ?: CountryLookup.displayName(iso, iso) ?: iso

/**
 * Wertfeld «Heimatland» mit Auswahldialog (UX -480 §2): Eingabe nur über die Auswahl, nie als freier Code.
 * [selected] null = nicht festgelegt (zeigt [unsetText]); [onPick] bekommt "" («Kein Heimatland») oder einen Ländercode.
 * Fehlen die Länderdaten, ist das Feld ausgegraut mit dem Grund. [error] = Fehlertext unter dem Feld (mit Warnsymbol).
 */
@Composable
fun HomeCountryField(selected: String?, unsetText: String, onPick: (String) -> Unit, error: String? = null) {
    val ctx = LocalContext.current
    val lookup by produceState<CountryLookup?>(null) { value = withContext(Dispatchers.IO) { CountryLookup.get(ctx) } }
    var open by rememberSaveable { mutableStateOf(false) }
    val label = str(R.string.settings_home_country)
    val missingData = lookup?.isAvailable == false
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (missingData) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(str(R.string.settings_geo_missing), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f))
            }
        } else {
            ValueField(label, selected?.let { homeCountryName(it, lookup) } ?: unsetText, isError = error != null) { open = true }
        }
        if (error != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
            Text(error, Modifier.padding(start = 6.dp), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall)
        }
    }
    val cl = lookup
    if (open && cl != null && cl.isAvailable) HomeCountryDialog(
        current = selected, lookup = cl, onDismiss = { open = false }, onPick = { open = false; onPick(it) },
    )
}

/** Dialog «Heimatland wählen»: Suchfeld, «Kein Heimatland» zuerst, dann alle Länder alphabetisch; Wahl speichert sofort */
@Composable
private fun HomeCountryDialog(current: String?, lookup: CountryLookup, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val entries = remember(lookup) { lookup.allCountries() }
    val shown = entries.filter { HomeCountry.matches(it.name, query) }
    val noneName = str(R.string.home_none)
    val showNone = HomeCountry.matches(noneName, query)
    AlertDialog(
        modifier = Modifier.navRoot(), onDismissRequest = onDismiss,
        title = { DialogTitleText(str(R.string.home_dialog_title), Modifier.testTag("nav_heimatland_titel")) },
        text = {
            Column {
                OutlinedTextField(
                    query, { query = it }, label = { Text(str(R.string.home_search)) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                // SYNC-20261120-528: beim Öffnen zur gewählten Zeile scrollen (nur einmal, nicht bei jeder Sucheingabe)
                val listState = androidx.compose.foundation.lazy.rememberLazyListState()
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    val i = if (current == null || current == HomeCountry.NONE) -1 else entries.indexOfFirst { it.iso == current }
                    if (i >= 0) listState.scrollToItem(i + 1) // +1: Zeile «Kein Heimatland» steht davor
                }
                LazyColumn(Modifier.fillMaxWidth().selectableGroup(), state = listState) {
                    if (showNone) item {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = current == HomeCountry.NONE, role = Role.RadioButton) { onPick(HomeCountry.NONE) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = current == HomeCountry.NONE, onClick = null)
                            Column(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp)) {
                                Text(noneName)
                                Hint(str(R.string.home_none_sub))
                            }
                        }
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    }
                    items(shown, key = { it.iso }) { c ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .selectable(selected = current == c.iso, role = Role.RadioButton) { onPick(c.iso) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = current == c.iso, onClick = null)
                            Text(c.name, Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp))
                        }
                    }
                    if (shown.isEmpty() && !showNone) item { Hint(str(R.string.home_search_empty)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.testTag("nav_heimatland_abbrechen")) { Text(str(R.string.common_cancel)) } },
    )
}

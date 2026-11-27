@file:OptIn(ExperimentalMaterial3Api::class)

package com.sync2pc.app.ui

import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sync2pc.app.R
import com.sync2pc.app.l10n.Texts
import com.sync2pc.app.l10n.TimeFormat
import com.sync2pc.app.l10n.str
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date

/**
 * Zusatzfarben ausserhalb des Material-3-Schemas (SYNC-20261120-478). Werte in beiden Modi fest (Barrierefreiheit), ausser
 * [hintContainer]/[onHintContainer]: tertiaryContainer des aktiven Schemas.
 */
@androidx.compose.runtime.Immutable
class LeoSyncExtraColors(
    val warning: Color,
    /** Warnkachel (MessagesCard): feste Fläche und Textfarbe, auch unter Systemfarben */
    val warnContainer: Color, val onWarnContainer: Color,
    val success: Color, val successSurface: Color,
    val hintContainer: Color, val onHintContainer: Color,
    val dogOk: Color, val dogWait: Color, val dogPaused: Color, val dogAttention: Color,
    /** Knopf «Synchronisieren»: fest gelb in beiden Modi und Farbmodi */
    val syncButton: Color, val onSyncButton: Color,
)

val LocalLeoSyncExtraColors = androidx.compose.runtime.staticCompositionLocalOf {
    extraColorsOf(LeoSyncPalette.Light, Color(LeoSyncPalette.Light.tertiaryContainer), Color(LeoSyncPalette.Light.onTertiaryContainer))
}

private fun extraColorsOf(p: LeoSyncPalette.Scheme, hint: Color, onHint: Color) = LeoSyncExtraColors(
    warning = Color(p.warning),
    warnContainer = Color(p.warnContainer), onWarnContainer = Color(p.onWarnContainer),
    success = Color(p.success), successSurface = Color(p.successSurface),
    hintContainer = hint, onHintContainer = onHint,
    dogOk = Color(LeoSyncPalette.DOG_OK), dogWait = Color(LeoSyncPalette.DOG_WAIT),
    dogPaused = Color(LeoSyncPalette.DOG_PAUSED), dogAttention = Color(LeoSyncPalette.DOG_ATTENTION),
    syncButton = Color(LeoSyncPalette.SYNC_BUTTON), onSyncButton = Color(LeoSyncPalette.ON_SYNC_BUTTON),
)

private fun LeoSyncPalette.Scheme.toColorScheme(dark: Boolean): androidx.compose.material3.ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = Color(primary), onPrimary = Color(onPrimary),
        primaryContainer = Color(primaryContainer), onPrimaryContainer = Color(onPrimaryContainer),
        secondary = Color(secondary), onSecondary = Color(onSecondary),
        secondaryContainer = Color(secondaryContainer), onSecondaryContainer = Color(onSecondaryContainer),
        tertiary = Color(tertiary), onTertiary = Color(onTertiary),
        tertiaryContainer = Color(tertiaryContainer), onTertiaryContainer = Color(onTertiaryContainer),
        background = Color(background), onBackground = Color(onBackground),
        surface = Color(surface), onSurface = Color(onSurface),
        surfaceVariant = Color(surfaceVariant), onSurfaceVariant = Color(onSurfaceVariant),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(inverseSurface), inverseOnSurface = Color(inverseOnSurface), inversePrimary = Color(inversePrimary),
        error = Color(error), onError = Color(onError), errorContainer = Color(errorContainer), onErrorContainer = Color(onErrorContainer),
        outline = Color(outline), outlineVariant = Color(outlineVariant), scrim = Color(scrim),
        surfaceBright = Color(surfaceBright), surfaceDim = Color(surfaceDim),
        surfaceContainerLowest = Color(surfaceContainerLowest), surfaceContainerLow = Color(surfaceContainerLow),
        surfaceContainer = Color(surfaceContainer), surfaceContainerHigh = Color(surfaceContainerHigh),
        surfaceContainerHighest = Color(surfaceContainerHighest),
    )
}

@Composable
fun LeoSyncTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    // SYSTEM nur ab Android 12 (sonst LEOSYNC); Hell/Dunkel folgt immer dem System (SYNC-20261120-478)
    val mode = ColorMode.effective(ColorModeState.stored, Build.VERSION.SDK_INT)
    val palette = if (dark) LeoSyncPalette.Dark else LeoSyncPalette.Light
    val scheme = when {
        // SDK-Prüfung zusätzlich hier: [ColorMode.effective] schützt zwar schon, Lint (NewApi) erkennt das aber nicht (SYNC-20261125-587)
        mode == ColorMode.SYSTEM && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        else -> palette.toColorScheme(dark)
    }
    val extra = extraColorsOf(palette, scheme.tertiaryContainer, scheme.onTertiaryContainer)
    androidx.compose.runtime.CompositionLocalProvider(LocalLeoSyncExtraColors provides extra) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/**
 * Wurzel eines eigenen Fensters (Activity-Inhalt, Dialog, Menü, Sheet): ab hier erscheinen testTags im uiautomator-Dump
 * als resource-id (blinde Navigation, SYNC-20261126-608). Namen: `nav_<fenster>_<element>`, Erkennung `nav_<fenster>_titel`.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.navRoot(): Modifier = semantics { testTagsAsResourceId = true }

@Composable
fun ScreenScaffold(
    title: String,
    /** Fenstername der Navigations-Kennungen (`nav_<nav>_titel`, `nav_<nav>_zurueck`) */
    nav: String,
    onBack: (() -> Unit)?,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    snackbarHost: @Composable () -> Unit = {},
    /** false: Inhalt nicht auf 720 dp begrenzen (Startseite ordnet ihre Breite selbst an) */
    limitWidth: Boolean = true,
    content: @Composable (PaddingValues) -> Unit,
) {
    // SYNC-20261120-533: auf grossen Bildschirmen Inhalt und Aktionsleiste auf höchstens 720 dp begrenzen, mittig; Kopfzeile bleibt breit
    val maxW = WideLayout.CONTENT_MAX_DP.dp
    Scaffold(
        bottomBar = {
            if (limitWidth) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = maxW)) { bottomBar() }
            } else bottomBar()
        },
        snackbarHost = snackbarHost,
        topBar = {
            TopAppBar(
                title = { Text(title, modifier = Modifier.testTag("nav_${nav}_titel")) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack, modifier = Modifier.testTag("nav_${nav}_zurueck")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = str(R.string.common_back))
                    }
                },
                actions = actions,
            )
        },
        content = { pad ->
            if (limitWidth) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = maxW).fillMaxHeight()) { content(pad) }
            } else content(pad)
        },
    )
}

/** Kartenfläche (SYNC-20261120-478): surfaceContainer mit 1-dp-Linie outlineVariant; Dialoge und Sheets bleiben Material-Standard */
@Composable
internal fun leoCardColors() = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

@Composable
internal fun leoCardBorder() = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

@Composable
fun SectionCard(
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), colors = leoCardColors(), border = leoCardBorder()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

/**
 * Karte, die sich auf- und zuklappen lässt (0.9.0, für optionale Bereiche im Profil). Zugeklappt steht nur
 * [closedHint] unter dem Titel; der Zustand bleibt beim Drehen bzw. Zurückkehren erhalten.
 */
@Composable
fun CollapsibleCard(
    title: String,
    startOpen: Boolean,
    closedHint: String,
    /** Wert, der zugeklappt hinter dem Titel steht («Verschlüsselung · Wenn möglich»), SYNC-20261111-146 */
    titleSuffix: String? = null,
    /** Zählt hoch, wenn die Karte von aussen aufklappen soll (z. B. nach einem Fehler) */
    openSignal: Int = 0,
    headerModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable(title) { mutableStateOf(startOpen) }
    androidx.compose.runtime.LaunchedEffect(openSignal) { if (openSignal > 0) open = true }
    Card(modifier = Modifier.fillMaxWidth(), colors = leoCardColors(), border = leoCardBorder()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(headerModifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically) {
                Text(if (!open && titleSuffix != null) "$title · $titleSuffix" else title,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f))
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = when {
                        open -> str(R.string.profile_section_collapse)
                        // R8a: eingeklappt mit Wert (nicht «Nicht eingestellt»)
                        titleSuffix != null -> str(R.string.profile_section_collapsed_value, titleSuffix)
                        else -> str(R.string.profile_section_unset)
                    },
                )
            }
            if (open) content() else Hint(closedHint)
        }
    }
}

@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    subtitle: String? = null,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!checked) }.padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

/**
 * Snackbar-Host mit der Aktion («Rückgängig») unter dem Text (SYNC-20261111-218 B4): bei grosser Schrift nimmt die Aktion sonst
 * Breite weg und der Text bricht mitten im Wort um.
 */
@Composable
fun LeoSnackbarHost(state: androidx.compose.material3.SnackbarHostState) {
    androidx.compose.material3.SnackbarHost(state) { data ->
        androidx.compose.material3.Snackbar(data, actionOnNewLine = true)
    }
}

/**
 * UNC-Pfad ohne Zeilenumbruch direkt nach dem Präfix «\\» (SYNC-20261111-218 B2): Wortverbinder (U+2060) hinter jedem
 * Backslash des Präfixes, damit bei grosser Schrift nicht ein einzelnes «\» in eigener Zeile steht. Nur zur Anzeige.
 */
fun uncNoBreak(path: String): String =
    if (path.startsWith("\\\\")) "\\⁠\\⁠" + path.substring(2) else path

/**
 * SYNC-20261111-222 B2b: Pfad mit Umbruchmöglichkeit nur nach "\" (Zero-Width-Space). Der erste Pfadteil (bis zum ersten
 * "\" nach dem Anfang) bleibt zusammen, damit ein vorangestelltes Icon nicht allein in einer Zeile steht.
 */
fun pathBreakAfterBackslash(path: String): String {
    val h = path.indexOf('\\', path.lastIndexOf('\u2060') + 1)
    return if (h < 0) path else path.substring(0, h + 1) + path.substring(h + 1).replace("\\", "\\\u200B")
}

/**
 * Dialogtext vertikal scrollbar (-122 Punkt 1): Titel und Schaltflächen bleiben stehen, der Text ist bei jeder
 * Systemschrift bis zum letzten Wort erreichbar (der Material3-AlertDialog scrollt seinen Textbereich nicht selbst).
 * SYNC-20261111-176 R2: Solange Text überläuft, zeigt ein Scrollbalken am Rand und ein Verlauf am unteren Rand,
 * dass es weitergeht.
 */
@Composable
fun DialogScroll(
    spacing: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberScrollState()
    val bar = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val fade = AlertDialogDefaults.containerColor
    Column(
        Modifier
            .drawWithContent {
                drawContent()
                val max = state.maxValue
                if (max > 0 && max != Int.MAX_VALUE) {
                    val h = size.height
                    val fadeH = 32.dp.toPx().coerceAtMost(h)
                    if (state.canScrollForward) drawRect(
                        Brush.verticalGradient(listOf(Color.Transparent, fade), startY = h - fadeH, endY = h),
                        topLeft = Offset(0f, h - fadeH), size = Size(size.width, fadeH),
                    )
                    val thumb = (h * h / (h + max)).coerceAtLeast(24.dp.toPx())
                    val top = (h - thumb) * state.value / max
                    drawRoundRect(bar, Offset(size.width - 4.dp.toPx(), top), Size(3.dp.toPx(), thumb), CornerRadius(2.dp.toPx()))
                }
            }
            .verticalScroll(state),
        verticalArrangement = spacing,
        content = content,
    )
}

/**
 * Knopfspalte für Dialoge mit drei oder mehr Knöpfen (SYNC-20261111-176 R1): gestapelt, je Knopf volle Breite,
 * Reihenfolge von oben nach unten wie übergeben. In den Knopfplatz `confirmButton` setzen, `dismissButton` weglassen.
 */
@Composable
fun DialogButtonColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), content = content)
}

@Composable
fun ColumnScope.StackedButton(text: String, color: Color = Color.Unspecified, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // SYNC-20261111-221 B9: Text zentriert, auch wenn er bei grosser Schrift auf mehrere Zeilen umbricht
    TextButton(onClick = onClick, modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(text, color = color, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/**
 * Dialogtitel, dessen Schriftgrösse bei sehr grosser Systemschrift (über 1,7) nicht weiter wächst: sonst passt ein langes Wort wie
 * «Synchronisierung» nicht mehr in eine Zeile und das letzte Zeichen steht allein in der nächsten (SYNC-20261112-252).
 */
@Composable
fun DialogTitleText(text: String, modifier: Modifier = Modifier) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val cap = if (scale > 1.7f) 1.7f / scale else 1f
    val base = MaterialTheme.typography.headlineSmall
    Text(text, modifier = modifier, style = base.copy(fontSize = base.fontSize * cap, lineHeight = base.lineHeight * cap))
}

@Composable
fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Fehlermeldung im Rotton des Themes (SYNC-20261109-071): gut lesbar in Hell und Dunkel, nur für echte Fehler. */
@Composable
fun ErrorText(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Medium)
}

/** SYNC-20261127-649: «Verbunden, aber ohne Schreibrecht» in der Warnfarbe, darunter was zu tun ist */
@Composable
internal fun NoWriteWarning(text: String) {
    val extra = LocalLeoSyncExtraColors.current
    androidx.compose.material3.Surface(color = extra.warnContainer, contentColor = extra.onWarnContainer, shape = MaterialTheme.shapes.small) {
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        ) {
            Text("⚠ $text", fontWeight = FontWeight.Medium)
            Text(str(R.string.no_write_warning_help), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/**
 * Langer Hinweis, aufgeräumt (0.11.0): sichtbar ist nur der erste Satz, der Rest hinter "Mehr dazu".
 * Kurze Texte (bis [limit] Zeichen oder nur ein Satz) erscheinen wie [Hint].
 */
@Composable
fun HintMore(text: String, limit: Int = 120, extraBottom: androidx.compose.ui.unit.Dp = 0.dp) {
    // Satzende = ". ", "! " oder "? " nach mindestens zwei Zeichen ohne Punkt -> "z. B." und "e.g." trennen nicht
    val cut = SENTENCE_END.find(text)?.range?.first?.minus(1)?.takeIf { it in 1 until text.length - 2 }
    if (text.length <= limit || cut == null) { Hint(text); return }
    var open by rememberSaveable(text) { mutableStateOf(false) }
    Column {
        Hint(if (open) text else text.substring(0, cut + 1))
        Text(
            str(if (open) R.string.common_less else R.string.common_more),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { open = !open }.padding(vertical = 6.dp),
        )
        // SYNC-20261113-311: zusätzlicher Abstand unter dem Link (nur wo angefordert), damit das nächste Feld nicht darauf klebt
        if (extraBottom > 0.dp) androidx.compose.foundation.layout.Spacer(Modifier.height(extraBottom))
    }
}

private val SENTENCE_END = Regex("(?<=[^\\s.]{2}[.!?]) ")

/** Technischer Fehlertext zum Aufklappen unter einer verständlichen Meldung (0.11.0) */
@Composable
fun ErrorDetails(technical: String) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(
            str(if (open) R.string.common_details_hide else R.string.common_details),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { open = !open }.padding(vertical = 6.dp),
        )
        if (open) Hint(technical)
    }
}

/** Datum + Uhrzeit nach Systemeinstellung (SYNC-20261111-233); nur Uhrzeit: [formatClock], nur Datum: [formatDate] */
fun formatTime(ms: Long): String = TimeFormat.dateTime(ms)

/** Datum + Uhrzeit mit Sekunden, damit Versionen derselben Minute unterscheidbar sind */
fun formatTimeSec(ms: Long): String = TimeFormat.dateTime(ms, seconds = true)

/** Nur Uhrzeit nach Systemeinstellung (12 h/24 h) */
fun formatClock(ms: Long): String = TimeFormat.clock(ms)

/** Nur Datum nach Systemeinstellung */
fun formatDate(ms: Long): String = TimeFormat.date(ms)

/** Monatsnamen in der App-Sprache (Januar … / January …) */
val monthNames: List<String>
    get() = DateFormatSymbols.getInstance(Texts.locale).months.take(12)

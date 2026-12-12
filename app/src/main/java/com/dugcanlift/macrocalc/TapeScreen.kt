package com.dugcanlift.macrocalc

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dugcanlift.kit.TapeSite
import com.dugcanlift.kit.trimZeros
import com.dugcanlift.macrocalc.data.Tape
import com.dugcanlift.macrocalc.data.TapeStore
import com.dugcanlift.macrocalc.data.normalizeDecimalInput
import com.dugcanlift.macrocalc.data.todayKey
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors
import java.time.LocalDate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

/**
 * Home → Body weight → Tape: "Tape measurements" (LIFT superproject spec
 * `2026-12-02-train-from-alpha-progression-design.md`, item 25). Today's fields first, prefilled
 * with today's readings, all optional; Save replaces today's reading for each site and a blank field
 * is not measured. Then each site's latest reading and its day; a site opens its last 90 days as a
 * line, as body weight is, with no goal line. Inches, as this build stores them.
 */
@Composable
fun TapeDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val store = remember { TapeStore.get(context) }
    val days by store.days.collectAsState()
    val today = todayKey()
    val fields = remember {
        mutableStateMapOf<TapeSite, String>().apply {
            store.all()[today]?.forEach { (site, inches) -> put(site, inches.trimZeros()) }
        }
    }
    var showing by rememberSaveable { mutableStateOf<String?>(null) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_done)) }
                    Text(
                        Tape.TITLE,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center
                    )
                    TextButton(
                        onClick = {
                            val readings = fields.mapNotNull { (site, text) ->
                                text.trim().toDoubleOrNull()?.let { site to it }
                            }.toMap()
                            store.save(today, readings)
                        },
                        colors = dclTextButtonColors()
                    ) { Text(stringResource(R.string.common_save)) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                        .widthIn(max = 640.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(R.string.tape_today), style = MaterialTheme.typography.titleSmall)
                    TapeSite.entries.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { site ->
                                OutlinedTextField(
                                    value = fields[site] ?: "",
                                    onValueChange = { fields[site] = normalizeDecimalInput(it) },
                                    label = { Text(stringResource(R.string.tape_field, KitWords.tapeSite(site))) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    colors = dclTextFieldColors(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    val latest = Tape.latest(days)
                    if (latest.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.tape_latest), style = MaterialTheme.typography.titleSmall)
                        latest.forEach { reading ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showing = if (showing == reading.site.name) null else reading.site.name }
                                    .padding(vertical = 8.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    Text(KitWords.tapeSite(reading.site), modifier = Modifier.weight(1f))
                                    Text(Tape.text(reading.inches))
                                    Text(
                                        " · " + shortDay(LocalDate.parse(reading.day)),
                                        color = muted
                                    )
                                }
                                if (showing == reading.site.name) {
                                    val points = Tape.history(days, reading.site, today)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    if (points.size > 1) {
                                        TapeChart(reading.site, points, today)
                                    } else {
                                        Text(
                                            pluralStringResource(R.plurals.tape_one_reading, Tape.HISTORY_DAYS, Tape.HISTORY_DAYS),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = muted
                                        )
                                    }
                                }
                            }
                            HorizontalDivider()
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(Tape.FOOTER, style = MaterialTheme.typography.bodyMedium, color = muted)
                }
            }
        }
    }
}

/** A site's last 90 days as a line on a date axis, scale fitted to the readings. No goal line. */
@Composable
private fun TapeChart(site: TapeSite, points: List<Pair<String, Double>>, today: String) {
    val line = MaterialTheme.colorScheme.primary
    val guide = MaterialTheme.colorScheme.outline
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val values = points.map { it.second }
    val low = values.min()
    val high = values.max()
    val pad = ((high - low) * 0.1).coerceAtLeast(0.25)
    val bottom = low - pad
    val top = high + pad
    val first = LocalDate.parse(points.first().first)
    val end = LocalDate.parse(today)
    val span = (end.toEpochDay() - first.toEpochDay()).coerceAtLeast(1).toFloat()
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(Tape.text(high), style = MaterialTheme.typography.labelSmall, color = muted)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .semantics { contentDescription = L10n.s(R.string.tape_over_last_days, KitWords.tapeSite(site), Tape.HISTORY_DAYS) }
        ) {
            val w = size.width
            val h = size.height
            fun y(v: Double) = (h - ((v - bottom) / (top - bottom) * h)).toFloat()
            fun x(day: String) = (LocalDate.parse(day).toEpochDay() - first.toEpochDay()) / span * w
            listOf(y(high), y(low)).forEach { gy -> drawLine(guide, Offset(0f, gy), Offset(w, gy), strokeWidth = 1f) }
            var previous: Offset? = null
            points.forEach { (day, v) ->
                val at = Offset(x(day), y(v))
                previous?.let { drawLine(line, it, at, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round) }
                drawCircle(line, radius = 2.5.dp.toPx(), center = at)
                previous = at
            }
        }
        Text(Tape.text(low), style = MaterialTheme.typography.labelSmall, color = muted)
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(shortDay(first), style = MaterialTheme.typography.labelSmall, color = muted, modifier = Modifier.weight(1f))
            Text(shortDay(end), style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}

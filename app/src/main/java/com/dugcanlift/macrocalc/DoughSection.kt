package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.dugcanlift.kit.DoughFermentation
import com.dugcanlift.kit.DoughFormula
import com.dugcanlift.kit.DoughPercents
import com.dugcanlift.kit.DoughStyles
import com.dugcanlift.kit.DoughYeastType
import com.dugcanlift.macrocalc.data.DoughPercentField
import com.dugcanlift.macrocalc.data.DoughSave
import com.dugcanlift.macrocalc.data.DoughState
import com.dugcanlift.macrocalc.data.RecipeRepository
import com.dugcanlift.macrocalc.data.RecipeWeightUnit
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.normalizeDecimalInput
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors
import kotlinx.coroutines.launch
import androidx.compose.ui.res.stringResource

/**
 * Cook -> Dough: baker's percentages worked out from a piece count and a piece weight. The maths,
 * the table's rounding and every word are the kit's (`DoughFormula`, `DoughStyles`), so this build
 * says what LIFT iPhone, LIFT web and every Coach say for the same dough. The input rules are
 * [DoughState]'s. A calculator: nothing is kept until Save as recipe makes an ordinary recipe and
 * opens it in the editor ([onSaved]), where the flour can be costed.
 *
 * The piece weight is held in grams and shown in the recipe weight unit
 * ([SettingsStore.recipeWeightUnit]), so switching converts the shown number and never relabels it.
 */
@Composable
internal fun DoughSection(repo: RecipeRepository, contentWidth: Float, onSaved: (recipeId: String) -> Unit) {
    val context = LocalContext.current
    val settings = remember { SettingsStore.get(context) }
    val scope = rememberCoroutineScope()

    var state by rememberSaveable(stateSaver = DoughStateSaver) { mutableStateOf(DoughState.initial()) }
    var unit by remember { mutableStateOf(settings.recipeWeightUnit) }

    // What the fields show. Kept apart from [state] so a half-typed "2." or a blank stays as typed;
    // [state] takes each good figure as it comes, and a field shows the figure in use when it is
    // left. Rewritten from [state] whenever something other than typing changes it.
    var piecesText by rememberSaveable { mutableStateOf(state.pieces.toString()) }
    var weightText by rememberSaveable { mutableStateOf(unit.fieldText(state.pieceGrams)) }
    var percentTexts by rememberSaveable { mutableStateOf(percentFieldTexts(state)) }
    var editingPercents by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    fun replace(next: DoughState) {
        state = next
        piecesText = next.pieces.toString()
        weightText = unit.fieldText(next.pieceGrams)
        percentTexts = percentFieldTexts(next)
    }

    val form: @Composable (Modifier) -> Unit = { modifier ->
        Card(modifier = modifier, border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                FieldLabel(stringResource(R.string.dough_style))
                ChipRow(
                    options = DoughStyles.all.map { it.id },
                    selected = state.styleId,
                    label = { id -> DoughStyles.style(id)?.let(KitWords.dough.styleName) ?: id },
                    onSelect = { replace(state.withStyle(it)) }
                )

                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = piecesText,
                        onValueChange = { typed ->
                            piecesText = typed.filter { it.isDigit() }.take(2)
                            state = state.withPieces(piecesText)
                        },
                        label = { Text(stringResource(R.string.dough_pieces)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = dclTextFieldColors(),
                        modifier = Modifier.weight(1f).onFocusChanged {
                            // Anything but 1 to 24 reads back as the last good figure once left.
                            if (!it.isFocused) piecesText = state.pieces.toString()
                        }
                    )
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { typed ->
                            weightText = normalizeDecimalInput(typed)
                            state = state.withPieceWeight(weightText, unit)
                        },
                        label = { Text(stringResource(R.string.dough_piece_weight, unit.abbreviation)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = dclTextFieldColors(),
                        modifier = Modifier.weight(1f).onFocusChanged {
                            if (!it.isFocused) weightText = unit.fieldText(state.pieceGrams)
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))
                FieldLabel(stringResource(R.string.dough_unit))
                ChipRow(
                    options = RecipeWeightUnit.entries,
                    selected = unit,
                    label = { it.label },
                    onSelect = { next ->
                        unit = next
                        settings.recipeWeightUnit = next
                        // The grams stay; only the number shown converts.
                        weightText = next.fieldText(state.pieceGrams)
                    }
                )

                if (state.style.isPizza) {
                    Spacer(Modifier.height(8.dp))
                    FieldLabel(stringResource(R.string.dough_diameter))
                    ChipRow<Int?>(
                        options = DoughStyles.diameters,
                        selected = state.diameter,
                        label = { L10n.s(R.string.dough_inches, "$it") },
                        onSelect = { inches -> inches?.let { replace(state.withDiameter(it)) } }
                    )
                }

                Spacer(Modifier.height(8.dp))
                FieldLabel(stringResource(R.string.dough_yeast))
                ChipRow(
                    options = DoughYeastType.entries,
                    selected = state.yeastType,
                    label = KitWords.dough.yeastName,
                    onSelect = { replace(state.withYeast(it, state.fermentation)) }
                )

                Spacer(Modifier.height(8.dp))
                FieldLabel(stringResource(R.string.dough_fermentation))
                ChipRow(
                    options = DoughFermentation.entries,
                    selected = state.fermentation,
                    label = KitWords.dough.fermentationName,
                    onSelect = { replace(state.withYeast(state.yeastType, it)) }
                )

                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { editingPercents = !editingPercents }, colors = dclTextButtonColors()) {
                    Text(stringResource(R.string.dough_edit_percentages))
                }
                if (editingPercents) {
                    Text(
                        stringResource(R.string.dough_percent_note),
                        style = MaterialTheme.typography.bodySmall
                    )
                    DoughPercentField.entries.forEach { field ->
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = percentTexts[field.ordinal],
                            onValueChange = { typed ->
                                val text = normalizeDecimalInput(typed)
                                percentTexts = percentTexts.toMutableList().also { it[field.ordinal] = text }
                                state = state.withPercent(field, text)
                            },
                            label = { Text(field.label) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            colors = dclTextFieldColors(),
                            modifier = Modifier.fillMaxWidth().onFocusChanged {
                                // A blank field reads as 0, and says so once it is left.
                                if (!it.isFocused) {
                                    val shown = DoughState.percentFieldText(field.of(state.shownPercents))
                                    if (percentTexts[field.ordinal] != shown) {
                                        percentTexts = percentTexts.toMutableList().also { list -> list[field.ordinal] = shown }
                                    }
                                }
                            }
                        )
                    }
                    if (state.edited) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { replace(state.withStylePercents()) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = dclOutlinedButtonColors()
                        ) { Text(stringResource(R.string.dough_use_style_percentages)) }
                    }
                }
            }
        }
    }

    val result: @Composable (Modifier) -> Unit = { modifier ->
        val input = state.input
        val doughUnit = unit.doughUnit
        val words = KitWords.dough
        Card(modifier = modifier, border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = DoughFormula.summary(input, doughUnit, words),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                DoughTableRow(stringResource(R.string.dough_col_ingredient), stringResource(R.string.dough_col_amount), stringResource(R.string.dough_col_bakers), header = true)
                HorizontalDivider()
                DoughFormula.rows(input, words).forEach { row ->
                    DoughTableRow(
                        row.name,
                        DoughFormula.amountText(row.grams, doughUnit, row.isYeast),
                        DoughFormula.percentText(row.percent, row.isYeast)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(words.fermentationLine(input.fermentation), style = MaterialTheme.typography.bodySmall)

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { shareText(context, DoughFormula.text(input, doughUnit, words)) },
                        modifier = Modifier.weight(1f),
                        colors = dclOutlinedButtonColors()
                    ) { Text(stringResource(R.string.common_share)) }
                    OutlinedButton(
                        onClick = {
                            TextPrintDocument.print(
                                context,
                                DoughFormula.recipeTitle(input, doughUnit, words),
                                DoughFormula.text(input, doughUnit, words)
                            )
                        },
                        modifier = Modifier.weight(1f),
                        colors = dclOutlinedButtonColors()
                    ) { Text(stringResource(R.string.common_print)) }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        saving = true
                        scope.launch {
                            val saved = DoughSave.save(repo, input, unit)
                            saving = false
                            onSaved(saved.id)
                        }
                    },
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.dough_save_recipe)) }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (AdaptiveLayout.doughIsTwoPane(contentWidth)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp),
                verticalAlignment = Alignment.Top
            ) {
                form(Modifier.weight(1f))
                result(Modifier.weight(1f))
            }
        } else {
            form(Modifier.fillMaxWidth())
            Spacer(Modifier.height(12.dp))
            result(Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(bottom = 4.dp).semantics { heading() }
    )
}

@Composable
private fun DoughTableRow(name: String, amount: String, percent: String, header: Boolean = false) {
    val style = if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(name, style = style, modifier = Modifier.weight(1.4f))
        Text(amount, style = style, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(percent, style = style, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

private fun percentFieldTexts(state: DoughState): List<String> =
    DoughPercentField.entries.map { DoughState.percentFieldText(it.of(state.shownPercents)) }

/** The calculator survives the activity being recreated (a theme change), as every form here does. */
private val DoughStateSaver: Saver<DoughState, Any> = listSaver(
    save = { s ->
        val p = s.percents
        listOf(
            s.styleId, s.pieces, s.pieceGrams, s.diameter ?: -1, s.yeastType.id, s.fermentation.id,
            p?.let { doubleArrayOf(it.hydration, it.salt, it.oil, it.sugar, it.yeast) }
        )
    },
    restore = { v ->
        val p = v[6] as DoubleArray?
        DoughState(
            styleId = v[0] as String,
            pieces = v[1] as Int,
            pieceGrams = v[2] as Double,
            diameter = (v[3] as Int).takeIf { it > 0 },
            yeastType = DoughYeastType.fromId(v[4] as String) ?: DoughYeastType.INSTANT,
            fermentation = DoughFermentation.fromId(v[5] as String) ?: DoughFermentation.SAME_DAY,
            percents = p?.let { DoughPercents(it[0], it[1], it[2], it[3], it[4]) }
        )
    }
)

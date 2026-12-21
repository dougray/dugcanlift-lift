package com.dugcanlift.macrocalc

import androidx.activity.compose.rememberLauncherForActivityResult
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dugcanlift.macrocalc.data.AmountUnit
import com.dugcanlift.macrocalc.data.Barcode
import com.dugcanlift.macrocalc.data.BarcodeFoodDraft
import com.dugcanlift.macrocalc.data.BarcodeLookup
import com.dugcanlift.macrocalc.data.BarcodeOutcome
import com.dugcanlift.macrocalc.data.BrandedFoods
import com.dugcanlift.macrocalc.data.FoodEntry
import com.dugcanlift.macrocalc.data.FoodSearch
import com.dugcanlift.macrocalc.data.FoodSearchResult
import com.dugcanlift.macrocalc.data.NameHit
import com.dugcanlift.macrocalc.data.NameSearch
import com.dugcanlift.macrocalc.data.Nutriments
import com.dugcanlift.macrocalc.data.NutrientDetailsText
import com.dugcanlift.macrocalc.data.Per100
import com.dugcanlift.macrocalc.data.RememberedFoodStore
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.Symbology
import com.dugcanlift.macrocalc.data.barcodeFoodEntry
import com.dugcanlift.macrocalc.data.nutriments
import com.dugcanlift.macrocalc.data.readersMonthYear
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import androidx.compose.ui.res.stringResource

/** A code that was found, ready for the amount step. */
private data class BarcodeFound(
    val barcode: Barcode,
    val name: String,
    val per100: Per100,
    val perMilliliter: Boolean,
    /** Grams or milliliters, to start the amount at. */
    val serving: Double?,
    val remembered: Boolean,
    /** Where the figures came from. */
    val source: String
)

/**
 * Finding a food by name or barcode. A name is searched on the phone (what the person entered, then
 * USDA's branded foods, [NameSearch]) and on Open Food Facts. A barcode, scanned or
 * typed, is answered on the phone: what the person entered before, then the bundled USDA database
 * ([BarcodeLookup]), and failing both the per-100 g form, which remembers it. Either way the amount
 * step hands a finished [FoodEntry] to [onConfirm].
 */
@Composable
fun FoodSearchPanel(
    date: String,
    onConfirm: (FoodEntry) -> Unit,
    onCancel: () -> Unit
) {
    val scope = rememberCoroutineScope()

    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<FoodSearchResult>>(emptyList()) }
    // Found on the phone by name, above Open Food Facts' results.
    var phoneResults by remember { mutableStateOf<List<NameHit>>(emptyList()) }
    var message by remember { mutableStateOf<String?>(null) }
    var hasSearched by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<FoodSearchResult?>(null) }
    var found by remember { mutableStateOf<BarcodeFound?>(null) }
    var draft by remember { mutableStateOf<BarcodeFoodDraft?>(null) }
    var forgetting by remember { mutableStateOf<BarcodeFound?>(null) }

    val context = LocalContext.current
    val remembered = remember { RememberedFoodStore.get(context) }
    val unit = remember { SettingsStore.get(context).servingUnit }

    // A name hit logs exactly like the same product found by its barcode.
    fun openHit(hit: NameHit) {
        found = BarcodeFound(
            hit.barcode, hit.displayName, hit.per100, hit.perMilliliter, hit.serving, hit.remembered,
            source = hit.released?.let { L10n.s(R.string.food_barcode_source, readersMonthYear(it)) }
                ?: L10n.s(R.string.food_barcode_yours)
        )
    }

    // Shared by both the text search and the barcode scanner.
    fun consume(outcome: FoodSearch.Outcome, emptyMessage: String) {
        when (outcome) {
            is FoodSearch.Outcome.Success -> {
                results = outcome.results
                if (outcome.results.isEmpty() && phoneResults.isEmpty()) message = emptyMessage
            }
            is FoodSearch.Outcome.Failure -> {
                results = emptyList()
                // What the phone found stays; the failure is still said, in case more was expected.
                message = outcome.message
            }
        }
        searching = false
        hasSearched = true
    }

    fun lookUp(raw: String, symbology: Symbology?) {
        searching = true
        message = null
        results = emptyList()
        phoneResults = emptyList()
        hasSearched = false
        scope.launch {
            // Off the main thread: the first lookup copies the database out of the app.
            var database: BrandedFoods? = null
            val outcome = withContext(Dispatchers.IO) {
                BarcodeLookup.look(raw, symbology, remembered::find) { barcode ->
                    database = BrandedFoods.installed(context)
                    database?.find(barcode)
                }
            }
            searching = false
            when (outcome) {
                is BarcodeOutcome.Remembered -> found = with(outcome.food) {
                    BarcodeFound(
                        outcome.barcode, if (brand == null) name else "$name ($brand)", per100g,
                        perMilliliter = false, serving = servingGrams, remembered = true,
                        source = L10n.s(R.string.food_barcode_yours)
                    )
                }
                is BarcodeOutcome.Branded -> found = with(outcome.product) {
                    BarcodeFound(
                        outcome.barcode, if (brand == null) name else "$name ($brand)", per100,
                        perMilliliter, serving, remembered = false,
                        source = L10n.s(R.string.food_barcode_source, readersMonthYear(database!!.released))
                    )
                }
                is BarcodeOutcome.Unknown -> draft = BarcodeFoodDraft.unknown(outcome.barcode, unit)
                BarcodeOutcome.DidNotScanCleanly -> message = L10n.s(R.string.food_barcode_unclean)
            }
        }
    }

    // ZXing asks for the camera permission itself when the scanner opens, so
    // there's no separate permission dance here.
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { scan ->
        scan.contents?.let { lookUp(it, Barcode.symbology(scan.formatName)) }
    }

    fun runSearch() {
        if (query.isBlank() || searching) return
        // A typed barcode number is looked up on the phone, never sent anywhere.
        if (Barcode.typed(query) != null) {
            lookUp(query, null)
            return
        }
        searching = true
        message = null
        phoneResults = emptyList()
        scope.launch {
            // The phone first, and shown as soon as it is ready: it needs no network. The first
            // search copies the database out of the app, so none of this is on the main thread.
            phoneResults = withContext(Dispatchers.IO) {
                NameSearch.search(query, remembered.all(), BrandedFoods.installed(context))
            }
            consume(FoodSearch.searchByName(query), L10n.s(R.string.food_nothing_found))
        }
    }

    draft?.let { current ->
        BarcodeFoodForm(
            draft = current,
            unit = unit,
            onChange = { draft = it },
            onSave = {
                val per100 = current.per100() ?: return@BarcodeFoodForm
                val name = current.name.trim()
                remembered.remember(current.barcode.normalised, name, per100, servingGrams = current.servingGrams)
                draft = null
                val grams = current.amountGrams(unit)
                if (current.logs && grams != null) {
                    onConfirm(
                        barcodeFoodEntry(date, name, grams, false, per100.nutriments(grams), formatAmount(grams, unit))
                    )
                }
            },
            onCancel = { draft = null }
        )
        return
    }

    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = stringResource(R.string.food_search_title), style = MaterialTheme.typography.titleMedium)

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = stringResource(R.string.food_search_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            NameField(
                value = query,
                onValueChange = { query = it },
                label = stringResource(R.string.food_or_brand)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { runSearch() }, enabled = query.isNotBlank() && !searching) {
                    Text(stringResource(if (searching) R.string.food_searching else R.string.common_search))
                }
                OutlinedButton(
                    onClick = {
                        scanLauncher.launch(
                            ScanOptions()
                                .setDesiredBarcodeFormats(ScanOptions.PRODUCT_CODE_TYPES)
                                .setPrompt(L10n.s(R.string.food_point_camera))
                                .setBeepEnabled(false)
                                .setOrientationLocked(true)
                        )
                    },
                    enabled = !searching,
                    colors = dclOutlinedButtonColors()
                ) {
                    Text(stringResource(R.string.food_scan))
                }
                OutlinedButton(onClick = onCancel, colors = dclOutlinedButtonColors()) { Text(stringResource(R.string.common_cancel)) }
            }

            message?.let {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (phoneResults.isNotEmpty() || results.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                phoneResults.forEach { hit ->
                    PhoneResultRow(hit = hit, onClick = { openHit(hit) })
                }
                results.forEach { result ->
                    SearchResultRow(result = result, onClick = { picked = result })
                }
            } else if (hasSearched && message == null) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.food_nothing_found),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    picked?.let { result ->
        AmountEntryDialog(
            title = result.displayName,
            perMilliliter = false,
            serving = null,
            nutritionFor = result::nutrition,
            onConfirm = { grams, nutrition, amountLabel ->
                onConfirm(result.toFoodEntry(date, grams, nutrition, amountLabel))
                picked = null
            },
            onDismiss = { picked = null }
        )
    }

    found?.let { food ->
        AmountEntryDialog(
            title = food.name,
            perMilliliter = food.perMilliliter,
            serving = food.serving,
            nutritionFor = food.per100::nutriments,
            source = food.source,
            // A remembered food is per 100 g, so a drink's per 100 ml figures cannot be kept. (A
            // drink already logged is another matter: its amount can be corrected in the log.)
            onEdit = if (food.perMilliliter) null else {
                {
                    draft = BarcodeFoodDraft.editing(food.barcode, food.name, food.per100, food.serving)
                    found = null
                }
            },
            onForget = if (food.remembered) {
                { forgetting = food; found = null }
            } else null,
            onConfirm = { amount, nutrition, amountLabel ->
                onConfirm(barcodeFoodEntry(date, food.name, amount, food.perMilliliter, nutrition, amountLabel))
                found = null
            },
            onDismiss = { found = null }
        )
    }

    forgetting?.let { food ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.food_barcode_forget_title)) },
            text = { Text(stringResource(R.string.food_barcode_forget_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        remembered.forget(food.barcode.normalised)
                        forgetting = null
                    },
                    colors = dclTextButtonColors()
                ) { Text(stringResource(R.string.food_barcode_forget_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = null }, colors = dclTextButtonColors()) {
                    Text(stringResource(R.string.common_cancel))
                }
            }
        )
    }
}

/**
 * Asks for the amount actually eaten, in whichever unit the person prefers (read from
 * [SettingsStore], mirroring LIFT iOS), or in milliliters or fluid ounces for a drink, and computes
 * the figures from the per-100 basis. [source] and the two actions are a barcode food's.
 */
@Composable
private fun AmountEntryDialog(
    title: String,
    perMilliliter: Boolean,
    serving: Double?,
    nutritionFor: (Double) -> Nutriments,
    onConfirm: (amount: Double, nutrition: Nutriments, amountLabel: String) -> Unit,
    onDismiss: () -> Unit,
    source: String? = null,
    onEdit: (() -> Unit)? = null,
    onForget: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore.get(context) }

    // Read once per dialog open; the real Serving Size preference lives in
    // Settings (DashboardScreen) now, so this just follows it rather than
    // offering its own switcher.
    val unit = settings.servingUnit
    val typedIn = AmountUnit.of(unit, perMilliliter)
    var amountText by remember {
        mutableStateOf(serving?.let { trimAmount(typedIn.fromBase(it)) }.orEmpty())
    }

    val enteredAmount = amountText.toDoubleOrNull()
    val amount = enteredAmount?.let { typedIn.toBase(it) }
    val nutrition: Nutriments? = amount?.let(nutritionFor)
    val valid = amount != null && amount > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                source?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Text(
                    text = stringResource(R.string.food_how_much),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                NumberField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = stringResource(R.string.food_amount_unit, typedIn.abbreviation)
                )

                nutrition?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.food_macro_line_full, "${it.calories}", "${it.proteinG}", "${it.fatG}", "${it.carbsG}", "${it.fiberG}"),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    NutrientDetailsText.line(it.details)?.let { line ->
                        Text(
                            text = line,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                onEdit?.let {
                    TextButton(onClick = it, colors = dclTextButtonColors()) {
                        Text(stringResource(if (onForget == null) R.string.common_edit else R.string.food_barcode_edit_title))
                    }
                }
                onForget?.let {
                    TextButton(onClick = it, colors = dclTextButtonColors()) {
                        Text(stringResource(R.string.food_barcode_forget))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (amount != null && nutrition != null) {
                        // Same formatAmount used for the amount/macro line on
                        // TodayScreen, so the name suffix and that line always
                        // agree — see gram-based-serving-android Task "final
                        // fix wave".
                        val label = if (perMilliliter) {
                            "${trimAmount(typedIn.fromBase(amount))} ${typedIn.abbreviation}"
                        } else formatAmount(amount, unit)
                        onConfirm(amount, nutrition, label)
                    }
                },
                enabled = valid,
                colors = dclTextButtonColors()
            ) { Text(stringResource(R.string.common_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) } }
    )
}

@Composable
private fun PhoneResultRow(hit: NameHit, onClick: () -> Unit) {
    val per = hit.per100
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Text(text = hit.displayName, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(
                R.string.food_macro_line_basis, "${per.calories.roundToInt()}",
                stringResource(if (hit.perMilliliter) R.string.food_per_100ml else R.string.food_per_100g),
                "${per.proteinG.roundToInt()}", "${per.fatG.roundToInt()}", "${per.carbsG.roundToInt()}"
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = hit.released?.let { stringResource(R.string.food_barcode_source, readersMonthYear(it)) }
                ?: stringResource(R.string.food_barcode_yours),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SearchResultRow(result: FoodSearchResult, onClick: () -> Unit) {
    val values = result.perServing ?: result.per100g
    val basis = when {
        result.perServing != null && result.servingSize.isNotEmpty() -> result.servingSize
        result.perServing != null -> L10n.s(R.string.food_per_serving)
        else -> L10n.s(R.string.food_per_100g)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    ) {
        Text(text = result.displayName, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(R.string.food_macro_line_basis, "${values.calories}", basis, "${values.proteinG}", "${values.fatG}", "${values.carbsG}"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

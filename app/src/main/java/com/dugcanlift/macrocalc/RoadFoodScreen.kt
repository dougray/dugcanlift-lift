package com.dugcanlift.macrocalc

import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dugcanlift.kit.NutrientDetails
import com.dugcanlift.macrocalc.data.FoodRepository
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.NutrientDetailsText
import com.dugcanlift.macrocalc.data.Remaining
import com.dugcanlift.macrocalc.data.RoadFood
import com.dugcanlift.macrocalc.data.RoadFoodChain
import com.dugcanlift.macrocalc.data.RoadFoodData
import com.dugcanlift.macrocalc.data.RoadFoodAllergens
import com.dugcanlift.macrocalc.data.RoadFoodItem
import com.dugcanlift.macrocalc.data.RoadFoodMeal
import com.dugcanlift.macrocalc.data.RoadFoodStore
import com.dugcanlift.macrocalc.data.RoadPicks
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.forDate
import com.dugcanlift.macrocalc.data.mealForHour
import com.dugcanlift.macrocalc.data.remainingFor
import com.dugcanlift.macrocalc.data.todayKey
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.adaptive.GridRow
import com.dugcanlift.macrocalc.ui.adaptive.MeasuredPane
import com.dugcanlift.macrocalc.ui.adaptive.rowMajor
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Calendar
import java.util.Locale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

/**
 * Road Food, reached from Food: pick a chain (or the gas station), and see what
 * there fits what is left of today, ranked, with one tap to log it.
 *
 * The rules that decide what is shown are [RoadFood] (a port of LIFT web's
 * `road-food.js`), and "what is left" is [remainingFor], the function Home and
 * Food read their "kcal left" from. The data is a bundled asset
 * ([RoadFoodStore]), so this works with no signal. No location of any kind:
 * the person picks the chain.
 *
 * [onClose] is told whether anything was logged, so Food can show today.
 */
@Composable
fun RoadFoodScreen(goal: MacroResult?, onClose: (loggedAny: Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val repo = remember { FoodRepository.get(context) }
    val settings = remember { SettingsStore.get(context) }
    val scope = rememberCoroutineScope()

    var data by remember { mutableStateOf<RoadFoodData?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        repo.load()
        data = RoadFoodStore.load(context)
        if (data == null) loadError = RoadFoodStore.lastError ?: "unknown error"
    }

    // "picker", "chain:<id>" or "snacks:<category>" (blank for all), saveable so a
    // recreation keeps the place open.
    var view by rememberSaveable { mutableStateOf("picker") }
    var mealName by rememberSaveable {
        mutableStateOf(mealForHour(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)).name)
    }
    var note by rememberSaveable { mutableStateOf("") }
    var loggedAny by rememberSaveable { mutableStateOf(false) }
    var recent by remember { mutableStateOf(settings.roadFoodRecent) }
    // What a coach marked and sent in a plan link, or null when none has. Held
    // here so clearing them re-draws the whole screen, not just one card.
    var picks by remember { mutableStateOf(settings.roadPicks) }
    // Allergens avoided, kept across places and launches (RoadFoodAllergens).
    var avoiding by remember { mutableStateOf(settings.roadFoodAvoid) }
    // Items put together before ordering (RoadFoodMeal). Saveable so a theme
    // change keeps it, but never kept across places: a new place is a new order.
    var plate by rememberSaveable(
        stateSaver = Saver<RoadFoodMeal, ArrayList<String>>(save = { it.toSaved() }, restore = { RoadFoodMeal.fromSaved(it) })
    ) { mutableStateOf(RoadFoodMeal()) }

    val allEntries by repo.entries.collectAsState()
    val today = todayKey()
    val remaining = remainingFor(goal, allEntries.forDate(today))

    fun backToPicker() {
        view = "picker"
        note = ""
        plate = RoadFoodMeal()
    }
    BackHandler { if (view == "picker") onClose(loggedAny) else backToPicker() }

    val loadedData = data
    val openChain = view.removePrefix("chain:").takeIf { view.startsWith("chain:") }
        ?.let { id -> loadedData?.chains?.firstOrNull { it.id == id } }
    val openSnacks = view.startsWith("snacks:")
    // The whole place's menu, every category of the gas station included, so a
    // snack added under Jerky is still in the meal while Drinks is showing.
    val placeMenu = when {
        openChain != null -> openChain.items
        openSnacks -> loadedData?.snacks.orEmpty()
        else -> emptyList()
    }

    MeasuredPane(modifier = modifier.fillMaxSize()) { paneWidth ->
        val contentWidth = AdaptiveLayout.contentWidth(paneWidth)
        val gutter = AdaptiveLayout.sideGutter(paneWidth).dp
        Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = gutter, vertical = 8.dp)
        ) {
            TextButton(onClick = { if (view == "picker") onClose(loggedAny) else backToPicker() }, colors = dclTextButtonColors()) {
                Text(stringResource(if (view == "picker") R.string.rf_back_to_food else R.string.rf_all_chains))
            }

            val loaded = data
            if (loaded == null) {
                Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (loadError != null) {
                            Text(stringResource(R.string.rf_load_failed), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "($loadError)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                stringResource(R.string.rf_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                return@Column
            }

            val chain = openChain
            val snackCategory = view.removePrefix("snacks:").takeIf { view.startsWith("snacks:") }

            if (chain == null && snackCategory == null) {
                Picker(
                    data = loaded,
                    recentIds = recent,
                    picks = picks,
                    onClearPicks = {
                        picks = null
                        settings.roadPicks = null
                    },
                    contentWidth = contentWidth,
                    onChain = { id ->
                        recent = RoadFood.remember(recent, id)
                        settings.roadFoodRecent = recent
                        view = "chain:$id"
                        note = ""
                        plate = RoadFoodMeal()
                    },
                    onSnacks = {
                        view = "snacks:"
                        note = ""
                        plate = RoadFoodMeal()
                    }
                )
            } else {
                Place(
                    data = loaded,
                    chain = chain,
                    snackCategory = snackCategory,
                    remaining = remaining,
                    today = today,
                    meal = Meal.entries.firstOrNull { it.name == mealName } ?: Meal.SNACK,
                    note = note,
                    picks = picks,
                    avoiding = avoiding,
                    onAvoid = { allergen ->
                        avoiding = if (allergen in avoiding) avoiding - allergen else avoiding + allergen
                        settings.roadFoodAvoid = avoiding
                    },
                    plate = plate,
                    onPlateAdd = { plate = plate.add(it) },
                    onPlateRemove = { plate = plate.remove(it) },
                    twoPane = AdaptiveLayout.roadFoodIsTwoPane(contentWidth),
                    onCategory = { view = "snacks:$it" },
                    onMeal = { mealName = it.name },
                    onLog = { item ->
                        val meal = Meal.entries.firstOrNull { it.name == mealName } ?: Meal.SNACK
                        val entry = RoadFood.entryFor(item, chain?.name, meal, date = today)
                        scope.launch { repo.add(entry) }
                        loggedAny = true
                        val after = remainingFor(goal, allEntries.forDate(today) + entry)
                        note = L10n.s(R.string.rf_logged_item, item.name, meal.label) + when {
                            after == null -> ""
                            after.calories >= 0 -> L10n.s(R.string.rf_kcal_left, "${after.calories}")
                            else -> L10n.s(R.string.rf_kcal_over, "${-after.calories}")
                        }
                    }
                )
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
        // Pinned below the list rather than placed in it, so it is seen wherever
        // the row that was added had been scrolled to.
        if (!plate.isEmpty && placeMenu.isNotEmpty()) {
            PlateTray(
                line = plate.line(placeMenu, remaining),
                modifier = Modifier.padding(horizontal = gutter, vertical = 8.dp),
                onClear = { plate = RoadFoodMeal() },
                onLog = {
                    // Each item as its own entry, exactly as "Log it" writes one.
                    val meal = Meal.entries.firstOrNull { it.name == mealName } ?: Meal.SNACK
                    val now = System.currentTimeMillis()
                    val entries = plate.items(placeMenu).mapIndexed { i, item ->
                        RoadFood.entryFor(item, openChain?.name, meal, date = today, loggedAt = now + i)
                    }
                    if (entries.isNotEmpty()) {
                        scope.launch { entries.forEach { repo.add(it) } }
                        loggedAny = true
                        val after = remainingFor(goal, allEntries.forDate(today) + entries)
                        note = L10n.s(R.string.rf_logged_item, L10n.p(R.plurals.count_items, entries.size, entries.size), meal.label) + when {
                            after == null -> ""
                            after.calories >= 0 -> L10n.s(R.string.rf_kcal_left, "${after.calories}")
                            else -> L10n.s(R.string.rf_kcal_over, "${-after.calories}")
                        }
                    }
                    plate = RoadFoodMeal()
                }
            )
        }
        }
    }
}

/** The meal being put together: its total against what is left, Clear, and Log meal. */
@Composable
private fun PlateTray(line: String, modifier: Modifier, onClear: () -> Unit, onLog: () -> Unit) {
    Card(modifier = modifier.fillMaxWidth(), border = dclCardBorder()) {
        Row(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text(stringResource(R.string.rf_your_meal), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(line, style = MaterialTheme.typography.bodyMedium)
            }
            TextButton(onClick = onClear, colors = dclTextButtonColors()) { Text(stringResource(R.string.rf_clear)) }
            Button(onClick = onLog, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                Text(stringResource(R.string.rf_log_meal))
            }
        }
    }
}

private val checkedFormat: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

private fun checkedLabel(day: String?): String? = RoadFood.parseDay(day)?.format(checkedFormat.withLocale(Locale.getDefault()))

/**
 * A document's own date, printed no more precisely than the document wrote it:
 * "Mar 29, 2021" for a chart that gives a day, "Nov 2022" for one that names
 * only a month. The month-and-year pattern comes from the locale rather than a
 * fixed "MMM yyyy", so it reads right wherever the phone is set.
 */
private fun publishedLabel(day: String?): String? {
    val date = RoadFood.parseDocDay(day) ?: return null
    if (day != null && day.length > 7) return date.format(checkedFormat.withLocale(Locale.getDefault()))
    val locale = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, "yMMM")
    return date.format(DateTimeFormatter.ofPattern(pattern, locale))
}

private fun titleCase(text: String): String =
    text.split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.titlecase(Locale.getDefault()) } }

@Composable
private fun Picker(
    data: RoadFoodData,
    recentIds: List<String>,
    picks: RoadPicks?,
    onClearPicks: () -> Unit,
    contentWidth: Float,
    onChain: (String) -> Unit,
    onSnacks: () -> Unit
) {
    val columns = AdaptiveLayout.cardColumns(contentWidth)
    val ordered = RoadFood.orderChains(data.chains, recentIds)
    val pickIds = picks?.ids.orEmpty()

    Text("Road Food", style = MaterialTheme.typography.headlineSmall)
    Spacer(modifier = Modifier.height(4.dp))
    Text(
        stringResource(R.string.rf_intro),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(modifier = Modifier.height(16.dp))

    // What a coach marked, when a plan brought any. Only what this copy of the
    // file still has is counted -- an id it does not know is skipped -- so the
    // card can be empty while picks are stored, and then it is not drawn.
    val everything = data.chains.flatMap { it.items } + data.snacks
    val pickedTotal = RoadFood.pickCount(everything, pickIds)
    if (picks != null && pickedTotal > 0) {
        val places = data.chains.count { RoadFood.pickCount(it.items, pickIds) > 0 } +
            (if (RoadFood.pickCount(data.snacks, pickIds) > 0) 1 else 0)
        Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(picks.label(stringResource(R.string.picks_word)), style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    stringResource(
                        R.string.rf_picks_summary,
                        pluralStringResource(R.plurals.count_items, pickedTotal, pickedTotal),
                        pluralStringResource(R.plurals.count_places, places, places)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                // Retracting is this phone's job: a plan with no picks in it is
                // silent about them, not a retraction (see RoadPicks).
                OutlinedButton(onClick = onClearPicks, modifier = Modifier.fillMaxWidth(), colors = dclOutlinedButtonColors()) {
                    Text(stringResource(R.string.rf_clear_picks))
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }

    @Composable
    fun cards(tiles: List<@Composable (Modifier) -> Unit>) {
        if (columns == 1) {
            tiles.forEach { tile ->
                tile(Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(12.dp))
            }
        } else {
            rowMajor(tiles, columns).forEach { row ->
                GridRow(cells = row, columns = columns) { tile -> tile(Modifier.fillMaxSize()) }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (data.snacks.isNotEmpty()) {
        val categories = data.snackCategories
        cards(listOf { m ->
            val gasPicked = RoadFood.pickCount(data.snacks, pickIds)
            PlaceCard(
                title = stringResource(R.string.rf_gas_station),
                subtitle = (if (categories.isEmpty()) stringResource(R.string.rf_snacks) else titleCase(categories.joinToString(", "))) +
                    (if (gasPicked > 0) stringResource(R.string.rf_picked_for_you, gasPicked) else ""),
                modifier = m,
                onClick = onSnacks
            )
        })
    }

    fun chainTiles(chains: List<RoadFoodChain>): List<@Composable (Modifier) -> Unit> = chains.map { c ->
        { m: Modifier ->
            val count = c.items.size
            val picked = RoadFood.pickCount(c.items, pickIds)
            PlaceCard(
                title = c.name,
                subtitle = pluralStringResource(R.plurals.count_items, count, count) +
                    (if (picked > 0) stringResource(R.string.rf_picked_for_you, picked) else "") +
                    (publishedLabel(c.publishedOn)?.let { stringResource(R.string.rf_published_clause, it) } ?: "") +
                    (checkedLabel(c.checkedOn)?.let { stringResource(R.string.rf_checked_clause, it) } ?: ""),
                modifier = m,
                onClick = { onChain(c.id) }
            )
        }
    }

    if (ordered.recent.isNotEmpty()) {
        SectionHeading(stringResource(R.string.rf_recent))
        cards(chainTiles(ordered.recent))
    }
    if (ordered.rest.isNotEmpty()) {
        SectionHeading(stringResource(if (ordered.recent.isNotEmpty()) R.string.rf_all_chains else R.string.rf_chains))
        cards(chainTiles(ordered.rest))
    }
    Text(
        stringResource(R.string.rf_numbers_note),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun SectionHeading(text: String) {
    Spacer(modifier = Modifier.height(8.dp))
    Text(text, style = MaterialTheme.typography.titleMedium, color = dclAccentText())
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun PlaceCard(title: String, subtitle: String, modifier: Modifier, onClick: () -> Unit) {
    Card(modifier = modifier, onClick = onClick, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Place(
    data: RoadFoodData,
    chain: RoadFoodChain?,
    snackCategory: String?,
    remaining: Remaining?,
    today: String,
    meal: Meal,
    note: String,
    picks: RoadPicks?,
    avoiding: Set<String>,
    onAvoid: (String) -> Unit,
    plate: RoadFoodMeal,
    onPlateAdd: (RoadFoodItem) -> Unit,
    onPlateRemove: (RoadFoodItem) -> Unit,
    twoPane: Boolean,
    onCategory: (String) -> Unit,
    onMeal: (Meal) -> Unit,
    onLog: (RoadFoodItem) -> Unit
) {
    val isSnacks = chain == null
    val items = if (chain != null) chain.items
    else data.snacks.filter { snackCategory.isNullOrEmpty() || it.category == snackCategory }
    // What the chain's allergen chart says it covers; nothing for the gas station.
    val covered = chain?.allergensCovered.orEmpty()
    val allergenFiltered = RoadFoodAllergens.filter(items, covered, avoiding)

    Text(chain?.name ?: stringResource(R.string.rf_gas_station), style = MaterialTheme.typography.headlineSmall)

    // What the chain published, and when a person last read it: two different
    // facts, both on screen. A gas-station view mixes products, so it shows the
    // oldest date among what is on screen, and no snack states a date of its own.
    val checkedOn = if (chain != null) chain.checkedOn
    else items.mapNotNull { it.checkedOn }.filter { RoadFood.parseDay(it) != null }.minOrNull()
    val published = publishedLabel(chain?.publishedOn)
    val checked = checkedLabel(checkedOn)
    val uriHandler = LocalUriHandler.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                published != null && checked != null -> stringResource(R.string.rf_published_checked, published, checked)
                published != null -> stringResource(R.string.rf_published, published)
                checked != null -> stringResource(R.string.rf_checked_on, checked)
                else -> stringResource(R.string.rf_no_check_date)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val source = chain?.source
        if (source != null && source.startsWith("https://")) {
            TextButton(onClick = { uriHandler.openUri(source) }, colors = dclTextButtonColors()) { Text(stringResource(R.string.catalog_source)) }
        }
    }
    // The warning keys off the chain's own document date when it states one, and
    // the day a person read it when it does not -- a 2021 chart read yesterday
    // is old, whoever read it and whenever.
    val aged = if (chain != null) RoadFood.ageDate(chain) else checkedOn
    if (RoadFood.isStale(aged, today) == true) {
        Text(
            if (published != null) {
                stringResource(R.string.rf_stale_dated, published)
            } else {
                stringResource(R.string.rf_stale)
            },
            style = MaterialTheme.typography.bodyMedium
        )
    }

    if (isSnacks) {
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            (listOf("") + data.snackCategories).forEach { c ->
                FilterChip(
                    selected = (snackCategory ?: "") == c,
                    onClick = { onCategory(c) },
                    label = { Text(if (c.isEmpty()) stringResource(R.string.rf_all) else titleCase(c)) }
                )
            }
        }
    }

    // Avoid: what the chain's own chart says an item contains hides it, and is
    // counted. An item the chart is silent on stays, and says so on its row.
    Spacer(modifier = Modifier.height(8.dp))
    Text(stringResource(R.string.rf_avoid), style = MaterialTheme.typography.labelLarge)
    Spacer(modifier = Modifier.height(4.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        RoadFoodAllergens.ALL.forEach { allergen ->
            FilterChip(
                selected = allergen in avoiding,
                onClick = { onAvoid(allergen) },
                label = { Text(RoadFoodAllergens.label(allergen)) }
            )
        }
    }
    if (avoiding.isNotEmpty()) {
        Text(
            RoadFoodAllergens.avoidNote(allergenFiltered.hiddenCount, chain),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }

    // Ranked first, then the coach's picks floated to the top of each group.
    // Nothing about the ranking changes: the same items fit, in the same order
    // among themselves, and the same ones are left out.
    val ranked = RoadFood.withPicks(RoadFood.rank(allergenFiltered.shown, remaining?.calories), picks?.ids.orEmpty())
    Spacer(modifier = Modifier.height(12.dp))
    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            val headline = RoadFood.fitHeadline(remaining)
            if (headline == null) {
                Text(stringResource(R.string.rf_no_goal), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.rf_no_goal_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(headline, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.rf_ranking_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (ranked.fits.isEmpty() && ranked.over.isEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (remaining != null && remaining.calories <= 0)
                            stringResource(R.string.rf_calories_used)
                        else stringResource(R.string.rf_nothing_fits),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            if (picks != null && ranked.count > 0) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.rf_picks_first, picks.label(stringResource(R.string.picks_word))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    if (note.isNotEmpty()) {
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            note,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
    }

    val rules = if (chain != null) RoadFood.rulesFor(data.rules, chain.kind) else RoadFood.snackRules(data.rules)
    // "Doug's pick", or nothing at all on an item nobody picked.
    val pickLabel: (RoadFoodItem) -> String? =
        { item -> picks?.takeIf { item in ranked }?.label(L10n.s(R.string.pick_word)) }
    val row: @Composable (RoadFoodItem) -> Unit = { item ->
        ItemRow(
            item = item,
            pickLabel = pickLabel(item),
            notStated = RoadFoodAllergens.notStatedLine(RoadFoodAllergens.verdict(item, covered, avoiding)),
            inPlate = plate.count(item.id),
            onPlateAdd = onPlateAdd,
            onPlateRemove = onPlateRemove,
            onLog = onLog
        )
    }
    val list: @Composable () -> Unit = {
        Spacer(modifier = Modifier.height(12.dp))
        Text(stringResource(R.string.rf_log_to), style = MaterialTheme.typography.labelLarge)
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            Meal.entries.forEach { m ->
                FilterChip(selected = m == meal, onClick = { onMeal(m) }, label = { Text(m.label) })
            }
        }
        if (ranked.fits.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            ItemList(ranked.fits, row)
        }
        if (ranked.over.isNotEmpty()) {
            SectionHeading(stringResource(R.string.rf_little_over))
            Text(
                stringResource(R.string.rf_within_10),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            // A pick that is over stays over: the pick is about the food, and
            // what is left of the day is the lifter's own arithmetic.
            ItemList(ranked.over, row)
        }
    }
    val ordering: @Composable () -> Unit = {
        if (rules.isNotEmpty()) {
            SectionHeading(stringResource(R.string.rf_ordering))
            Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    rules.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }

    if (!twoPane) {
        list()
        ordering()
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(AdaptiveLayout.PANE_GAP_DP.dp)) {
            Column(modifier = Modifier.weight(1f)) { list() }
            Column(modifier = Modifier.weight(1f)) { ordering() }
        }
    }
}

@Composable
private fun ItemList(items: List<RoadFoodItem>, row: @Composable (RoadFoodItem) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), border = dclCardBorder()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
            items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(item)
            }
        }
    }
}

@Composable
private fun ItemRow(
    item: RoadFoodItem,
    pickLabel: String?,
    notStated: String?,
    inPlate: Int,
    onPlateAdd: (RoadFoodItem) -> Unit,
    onPlateRemove: (RoadFoodItem) -> Unit,
    onLog: (RoadFoodItem) -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            // A coach's pick, said in words under the name and above the
            // numbers, where web puts it. Weight, not colour: this labels what
            // a coach marked, it does not grade the food.
            if (pickLabel != null) {
                Text(
                    pickLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(RoadFood.macroLine(item), style = MaterialTheme.typography.bodyMedium, color = muted)
            listOfNotNull(RoadFood.densityText(item), item.serving).takeIf { it.isNotEmpty() }?.let {
                Text(it.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            // Shown, never targeted: plain text, no colour, no threshold.
            NutrientDetailsText.line(NutrientDetails(item.saturatedFatG, item.sugarG, item.sodiumMg))?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = muted)
            }
            item.modification?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
            RoadFoodAllergens.containsLine(item)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = muted)
            }
            // In the body colour, not muted: this is the line someone avoiding
            // an allergen needs to read before ordering.
            notStated?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            item.barcode?.let { Text(stringResource(R.string.rf_barcode, it), style = MaterialTheme.typography.bodySmall, color = muted) }
        }
        // "+" adds one to the meal being put together; once there is one, the
        // count and "−" show beside it. Only what can be logged can be added.
        if (inPlate > 0) {
            IconButton(
                onClick = { onPlateRemove(item) },
                modifier = Modifier.size(40.dp).semantics { contentDescription = L10n.s(R.string.rf_one_less, item.name) }
            ) { Text("\u2212", style = MaterialTheme.typography.titleLarge, color = dclAccentText()) }
            Text("$inPlate", style = MaterialTheme.typography.titleSmall)
        }
        IconButton(
            onClick = { onPlateAdd(item) },
            enabled = RoadFood.canLog(item),
            modifier = Modifier.size(40.dp).semantics { contentDescription = L10n.s(R.string.rf_add_to_meal, item.name) }
        ) {
            Text(
                "+",
                style = MaterialTheme.typography.titleLarge,
                color = if (RoadFood.canLog(item)) dclAccentText() else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
            )
        }
        // Nothing to log without a calorie figure; every entry in LIFT has one.
        OutlinedButton(
            onClick = { onLog(item) },
            enabled = RoadFood.canLog(item),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            modifier = Modifier.padding(start = 8.dp).semantics { contentDescription = L10n.s(R.string.rf_log_named, item.name) },
            colors = dclOutlinedButtonColors()
        ) {
            Text(stringResource(R.string.rf_log_it))
        }
    }
}

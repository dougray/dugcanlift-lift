package com.dugcanlift.macrocalc

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.InputChip
import androidx.compose.material3.SuggestionChip
import com.dugcanlift.macrocalc.ui.theme.dclAccentText
import com.dugcanlift.macrocalc.ui.theme.dclCardBorder
import com.dugcanlift.macrocalc.ui.theme.dclOutlinedButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextButtonColors
import com.dugcanlift.macrocalc.ui.theme.dclTextFieldColors
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import com.dugcanlift.macrocalc.ui.adaptive.AdaptiveLayout
import com.dugcanlift.macrocalc.ui.adaptive.GridRow
import com.dugcanlift.macrocalc.ui.adaptive.MeasuredPane
import com.dugcanlift.macrocalc.ui.adaptive.columnMajor
import com.dugcanlift.macrocalc.ui.adaptive.rowMajor
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.unit.dp
import com.dugcanlift.kit.CaptionRecipe
import com.dugcanlift.kit.PhotoRecipeText
import com.dugcanlift.kit.RecipeTags
import com.dugcanlift.liftocr.TesseractRecipeReader
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import com.dugcanlift.kit.RecipeText
import com.dugcanlift.kit.ShoppingAmountFormat
import com.dugcanlift.kit.RecipeIngredient
import com.dugcanlift.kit.Split
import com.dugcanlift.kit.trimZeros
import com.dugcanlift.macrocalc.data.CookSampleData
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.NutrientDetailsText
import com.dugcanlift.macrocalc.data.ingredientsFromLines
import com.dugcanlift.macrocalc.data.recipeNutritionFromText
import com.dugcanlift.macrocalc.data.PlanTotals
import com.dugcanlift.macrocalc.data.PlannedMeal
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.data.RecipeDraft
import com.dugcanlift.macrocalc.data.RecipeRepository
import com.dugcanlift.macrocalc.data.RecipeSearch
import com.dugcanlift.macrocalc.data.RecipeWeightField
import com.dugcanlift.macrocalc.data.RecipeWeightUnit
import com.dugcanlift.macrocalc.data.ShoppingList
import com.dugcanlift.macrocalc.data.AddIngredients
import com.dugcanlift.macrocalc.data.AddAll
import com.dugcanlift.macrocalc.data.Duplicate
import com.dugcanlift.macrocalc.data.shown
import com.dugcanlift.macrocalc.data.FillWeekInput
import com.dugcanlift.macrocalc.data.PlanMove
import androidx.compose.ui.platform.LocalView
import com.dugcanlift.macrocalc.data.RoadFoodStore
import com.dugcanlift.macrocalc.data.ShoppingRow
import com.dugcanlift.macrocalc.data.ShoppingRows
import com.dugcanlift.macrocalc.data.ShoppingScan
import com.dugcanlift.macrocalc.data.Barcode
import com.dugcanlift.macrocalc.data.BrandedFoods
import com.dugcanlift.macrocalc.data.RememberedFoodStore
import com.dugcanlift.macrocalc.watchlink.ShoppingWatchSync
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.key
import androidx.compose.ui.text.input.ImeAction
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.dugcanlift.macrocalc.data.FoodRepository
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.planBetween
import com.dugcanlift.macrocalc.data.cookDisplay
import com.dugcanlift.macrocalc.data.estimatedMark
import com.dugcanlift.macrocalc.data.todayKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource

/**
 * COOK — recipes, the week's plan, and the shopping list that falls out of it.
 *
 * The client half. The trainer half is the COOK page in Coach, which authors
 * the same [PlannedMeal] shapes and sends them here as a link.
 *
 * Three sections rather than three tabs: they are one workflow — pick recipes,
 * place them on days, shop for what that adds up to — and splitting them across
 * the top bar would suggest they are separate places.
 *
 * Mirrors `CookView` in the iOS build.
 */

private enum class CookSection(@StringRes private val labelRes: Int) {
    RECIPES(R.string.cook_recipes),
    PLAN(R.string.cook_plan),
    SHOPPING(R.string.cook_shopping),
    // Last, after the sections every build already had: Coach puts it after Road.
    DOUGH(R.string.cook_dough);

    val label: String get() = L10n.s(labelRes)
}

@Composable
fun CookScreen(
    modifier: Modifier = Modifier,
    /** The saved goal Home and the food log read ([GoalStore]); null when none is set. */
    goal: MacroResult? = null
) {
    val context = LocalContext.current
    val repo = remember { RecipeRepository.get(context) }

    LaunchedEffect(Unit) { repo.load() }

    var section by rememberSaveable { mutableStateOf(CookSection.RECIPES) }
    // The catalogue takes the whole tab while it is open, as Road Food takes Food's.
    var browsingCatalogue by rememberSaveable { mutableStateOf(false) }
    // Here rather than in the recipes section, so Dough's Save as recipe can open the recipe it
    // made. By id and saveable, so an open editor outlives the activity being recreated.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    // A search is for the list in front of you, not something to come back to: it clears
    // whenever the section changes.
    var recipeQuery by rememberSaveable { mutableStateOf("") }
    // The tag chip, null for All. Not remembered past this screen, and a section change leaves it
    // alone (only the search clears).
    var recipeTag by rememberSaveable { mutableStateOf<String?>(null) }

    if (browsingCatalogue) {
        RecipeCatalogScreen(
            repo = repo,
            onClose = { browsingCatalogue = false },
            modifier = modifier
        )
        return
    }

    // Each section decides its own columns from the width it is actually given (ui/adaptive).
    MeasuredPane(modifier = modifier.fillMaxSize()) { paneWidth ->
        val contentWidth = AdaptiveLayout.contentWidth(paneWidth)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = AdaptiveLayout.sideGutter(paneWidth).dp, vertical = 16.dp)
        ) {
            ChipRow(
                options = CookSection.entries,
                selected = section,
                label = { it.label },
                onSelect = {
                    if (it != section) recipeQuery = ""
                    section = it
                }
            )

            Spacer(modifier = Modifier.height(16.dp))

            when (section) {
                CookSection.RECIPES -> RecipesSection(
                    repo = repo,
                    contentWidth = contentWidth,
                    query = recipeQuery,
                    onQueryChange = { recipeQuery = it },
                    tag = recipeTag,
                    onTagChange = { recipeTag = it },
                    editingId = editingId,
                    onEdit = { editingId = it },
                    onBrowseCatalogue = { browsingCatalogue = true }
                )
                CookSection.PLAN -> PlanSection(repo, contentWidth, goal)
                CookSection.SHOPPING -> ShoppingSection(repo, contentWidth)
                CookSection.DOUGH -> DoughSection(repo, contentWidth, onSaved = { id ->
                    // The new recipe, open in the editor, so the flour can be costed.
                    recipeQuery = ""
                    section = CookSection.RECIPES
                    editingId = id
                })
            }
        }
    }
}

/* ---------- recipes ---------- */

@Composable
private fun RecipesSection(
    repo: RecipeRepository,
    contentWidth: Float,
    query: String,
    onQueryChange: (String) -> Unit,
    tag: String?,
    onTagChange: (String?) -> Unit,
    editingId: String?,
    onEdit: (String?) -> Unit,
    onBrowseCatalogue: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val recipes by repo.recipes.collectAsState()
    val editing = editingId?.let { id -> recipes.firstOrNull { it.id == id } }
    var creating by rememberSaveable { mutableStateOf(false) }
    val feedback = LocalAppFeedback.current
    // The recipe whose "Add ingredients to the list" is open, by id.
    var addingToList by rememberSaveable { mutableStateOf<String?>(null) }
    // The recipe open in Cook mode, by id.
    var cookingId by rememberSaveable { mutableStateOf<String?>(null) }
    // "Add all to the list" open, for the recipes shown under the selected tag.
    var addingAll by rememberSaveable { mutableStateOf(false) }
    // Duplicate: the copy is saved at once and its editor opens, the name field showing the copy name.
    val duplicate: (Recipe) -> Unit = { recipe ->
        scope.launch { repo.duplicateRecipe(recipe.id)?.let { onEdit(it.id) } }
    }
    val columns = AdaptiveLayout.cardColumns(contentWidth)
    // The tag chips: All, then the tags in use, most-used first (the kit's RecipeTags). A chip whose
    // last recipe went falls back to All, so a filtered list can never be left with no way out.
    val chips = RecipeTags.chips(recipes.map { it.tags })
    val selectedTag = RecipeTags.selection(tag, chips)
    LaunchedEffect(selectedTag) { if (selectedTag != tag) onTagChange(selectedTag) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Button(
            onClick = { creating = true },
            modifier = if (columns == 1) Modifier.fillMaxWidth()
            else Modifier.widthIn(max = AdaptiveLayout.MAX_WIDE_BUTTON_DP.dp).fillMaxWidth()
        ) {
            Text(stringResource(R.string.cook_new_recipe))
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (recipes.isEmpty()) {
            Text(
                text = stringResource(R.string.cook_no_recipes),
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            // Search: the title or any ingredient line as written, any case (RecipeSearch).
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text(stringResource(R.string.cook_search_recipes)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = L10n.s(R.string.cook_search_recipes) },
                colors = dclTextFieldColors()
            )
            Spacer(modifier = Modifier.height(12.dp))
            // The search text AND the chip: both narrow the same list. Search does not read tags.
            val sorted = RecipeSearch.shown(recipes, query, selectedTag)
            if (chips.isNotEmpty()) {
                ChipRow(
                    options = listOf<String?>(null) + chips,
                    selected = selectedTag,
                    label = { it ?: TAG_ALL },
                    onSelect = onTagChange
                )
                Spacer(modifier = Modifier.height(12.dp))
            }
            // A tag is a collection: under a tag chip, everything shown onto the shopping list at once.
            if (selectedTag != null && sorted.isNotEmpty()) {
                OutlinedButton(onClick = { addingAll = true }, colors = dclOutlinedButtonColors()) {
                    Text(AddAll.TITLE)
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            val share: (Recipe) -> Unit = { shareText(context, recipeText(it)) }
            val print: (Recipe) -> Unit = { TextPrintDocument.print(context, it.name, recipeText(it)) }
            if (sorted.isEmpty()) {
                Text(text = RecipeSearch.noMatch(query), style = MaterialTheme.typography.bodyMedium)
            } else if (columns == 1) {
                sorted.forEach { recipe ->
                    RecipeCard(
                        recipe = recipe,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                        onClick = { onEdit(recipe.id) },
                        onShare = { share(recipe) },
                        onPrint = { print(recipe) },
                        onAddToList = { addingToList = recipe.id },
                        onCook = { cookingId = recipe.id },
                        onDuplicate = { duplicate(recipe) }
                    )
                }
            } else {
                rowMajor(sorted, columns).forEach { row ->
                    GridRow(cells = row, columns = columns) { recipe ->
                        RecipeCard(
                            recipe = recipe,
                            modifier = Modifier.fillMaxSize(),
                            onClick = { onEdit(recipe.id) },
                            onShare = { share(recipe) },
                            onPrint = { print(recipe) },
                            onAddToList = { addingToList = recipe.id },
                            onCook = { cookingId = recipe.id },
                            onDuplicate = { duplicate(recipe) }
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }

        // Below the list on purpose: it must not appear in the top of a
        // screenshot. Debuggable builds only, so it is never in a release —
        // checked from the manifest flag rather than BuildConfig, which this
        // module does not generate.
        if (isDebuggable(LocalContext.current)) {
            Spacer(modifier = Modifier.height(24.dp))
            TextButton(onClick = { scope.launch { CookSampleData.load(repo) } }, colors = dclTextButtonColors()) {
                Text(stringResource(R.string.cook_load_samples), style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    if (creating) {
        RecipeEditorDialog(
            repo = repo,
            existing = null,
            onBrowseCatalogue = {
                creating = false
                onBrowseCatalogue()
            }
        ) { creating = false }
    }
    editing?.let { recipe ->
        RecipeEditorDialog(repo = repo, existing = recipe) { onEdit(null) }
    }
    cookingId?.let { id -> recipes.firstOrNull { it.id == id } }?.let { recipe ->
        CookModeScreen(
            recipe = recipe,
            // A recipe with no steps offers Edit: Cook mode closes and the editor opens on it.
            onEdit = {
                cookingId = null
                onEdit(recipe.id)
            },
            onClose = { cookingId = null }
        )
    }
    if (addingAll) {
        val tagShown = RecipeTags.selection(tag, RecipeTags.chips(recipes.map { it.tags }))
        val shown = RecipeSearch.shown(recipes, query, tagShown)
        if (tagShown == null || shown.isEmpty()) {
            addingAll = false
        } else {
            AddAllDialog(
                tag = tagShown,
                recipes = shown,
                onAdd = { portions ->
                    addingAll = false
                    scope.launch {
                        val count = repo.addItems(AddAll.texts(portions))
                        feedback.show(ShoppingRows.addedMessage(count))
                    }
                },
                onDismiss = { addingAll = false }
            )
        }
    }
    addingToList?.let { id -> recipes.firstOrNull { it.id == id } }?.let { recipe ->
        AddIngredientsDialog(
            recipe = recipe,
            onAdd = { servings ->
                addingToList = null
                scope.launch {
                    val count = repo.addItems(AddIngredients.texts(recipe, servings))
                    feedback.show(ShoppingRows.addedMessage(count))
                }
            },
            onDismiss = { addingToList = null }
        )
    }
}

/**
 * A recipe as Share and Print give it: the kit's [RecipeText], the words every build shares. The
 * ingredients are the lines as the person wrote them; the per-serving line is left out when the
 * macros are not set.
 */
internal fun recipeText(recipe: Recipe): String = RecipeText.text(
    title = recipe.name,
    servings = recipe.servings,
    ingredients = recipe.ingredients.map { it.rawText },
    steps = recipe.steps,
    perServing = recipe.nutritionPerServing,
    words = KitWords.recipeText
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeCard(
    recipe: Recipe,
    modifier: Modifier,
    onClick: () -> Unit,
    onShare: () -> Unit,
    onPrint: () -> Unit,
    onAddToList: () -> Unit,
    onCook: () -> Unit,
    onDuplicate: () -> Unit
) {
    Card(modifier = modifier, onClick = onClick, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = recipe.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = servingsLabel(recipe.servings),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            val nutrition = recipe.nutritionPerServing
            Text(
                // Deliberately not "0 kcal". An unknown that renders
                // as zero becomes a zero-calorie dinner in a day total.
                // cookDisplay, not trimZeros: a catalogue recipe whose source stated
                // no yield stores its whole-dish totals divided by the servings
                // chosen (898.1 / 6), and that is a computed Cook amount.
                // "estimated" after the macros, in the accent, when they are an
                // estimate -- LIFT iPhone's card.
                text = buildAnnotatedString {
                    if (nutrition == null) {
                        append(L10n.s(R.string.cook_macros_not_set))
                    } else {
                        append(
                            L10n.s(
                                R.string.cook_macro_line,
                                nutrition.calories.cookDisplay(),
                                nutrition.proteinG.cookDisplay(),
                                nutrition.carbsG.cookDisplay(),
                                nutrition.fatG.cookDisplay()
                            )
                        )
                        estimatedMark(nutrition)?.let { mark ->
                            append("  ")
                            withStyle(SpanStyle(color = dclAccentText())) { append(mark) }
                        }
                    }
                },
                style = MaterialTheme.typography.bodySmall
            )
            NutrientDetailsText.line(nutrition?.details)?.let { line ->
                Text(text = stringResource(R.string.cook_line_per_serving, line), style = MaterialTheme.typography.bodySmall)
            }

            if (recipe.ingredients.isNotEmpty()) {
                Text(
                    text = pluralStringResource(R.plurals.count_ingredients_cook, recipe.ingredients.size, recipe.ingredients.size),
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (recipe.tags.isNotEmpty()) {
                Text(
                    text = recipe.tags.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // The recipe as plain text: the share sheet, or paper. Neither is a send and neither
            // records anything. Named for the recipe, as LIFT web's buttons are, so a screen
            // reader does not hear a row of identical "Share"s. Cook comes first: it is the one
            // that is used with flour on your hands. Duplicate sits beside Share, and the row wraps
            // rather than squeezing a word in two on a phone.
            FlowRow {
                TextButton(
                    onClick = onCook,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_cook_named, recipe.name) }
                ) { Text(COOK_BUTTON) }
                // A copy to make a variation of: saved at once, and its editor opens.
                TextButton(
                    onClick = onDuplicate,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = Duplicate.accessibleName(recipe.name) }
                ) { Text(Duplicate.LABEL) }
                TextButton(
                    onClick = onShare,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_share_named, recipe.name) }
                ) { Text(stringResource(R.string.common_share)) }
                TextButton(
                    onClick = onPrint,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_print_named, recipe.name) }
                ) { Text(stringResource(R.string.common_print)) }
            }
            // Its ingredients onto the shopping list at a servings count, as lines that stay until
            // removed. Only for a recipe with something to add.
            if (AddIngredients.canAdd(recipe)) {
                TextButton(
                    onClick = onAddToList,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics {
                        contentDescription = L10n.s(R.string.cook_add_ingredients_of, recipe.name)
                    }
                ) { Text(stringResource(R.string.cook_add_ingredients)) }
            }
        }
    }
}

/**
 * Ingredients are typed as free text — "2 tbsp olive oil" — and parsed on save.
 * The raw line is always kept: it is what the person checks the parse against,
 * and what the shopping list falls back to when the parse fails.
 */
@Composable
internal fun RecipeEditorDialog(
    repo: RecipeRepository,
    existing: Recipe?,
    /** Offered beside "Paste a recipe", on a new recipe only. */
    onBrowseCatalogue: (() -> Unit)? = null,
    /**
     * A recipe read off a page by the "Send to LIFT" bookmarklet ([RecipeLink]). It fills a new
     * recipe for the person to check, and nothing is kept until they tap Save. Never with
     * [existing].
     */
    draft: RecipeDraft? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The recipe weight unit: the person's own, remembered across recipes, and the one the Dough
    // tool's piece weight follows. The model is always grams.
    val settings = remember { SettingsStore.get(context) }
    // What the fields start from: the recipe being edited, or the page's recipe being checked.
    val start = existing ?: draft?.recipe
    // A page that stated no yield leaves Servings empty, and Save waits for it: never a guess.
    val servingsAsked = draft != null && !draft.servingsStated

    var name by rememberSaveable { mutableStateOf(start?.name ?: "") }
    var servings by rememberSaveable {
        mutableStateOf(if (servingsAsked) "" else (start?.servings ?: 1.0).trimZeros())
    }
    var totalWeight by rememberSaveable(stateSaver = RecipeWeightFieldSaver) {
        mutableStateOf(RecipeWeightField.of(existing?.totalWeightGrams, settings.recipeWeightUnit))
    }
    var ingredientText by rememberSaveable {
        mutableStateOf(start?.ingredients.orEmpty().joinToString("\n") { it.rawText })
    }
    var stepText by rememberSaveable { mutableStateOf(start?.steps.orEmpty().joinToString("\n")) }
    // Tags are this app's own (CLAUDE.md "Recipe tags"). A page's recipe arrives untagged.
    var tags by rememberSaveable(stateSaver = TagListSaver) { mutableStateOf(existing?.tags.orEmpty()) }
    var tagText by rememberSaveable { mutableStateOf("") }
    val allRecipes by repo.recipes.collectAsState()
    // Paste-a-recipe, offered only on a new recipe: pasting over a recipe that
    // already exists would replace work rather than start from it.
    var pasting by rememberSaveable { mutableStateOf(false) }
    var pasteText by rememberSaveable { mutableStateOf("") }
    var splitAdvice by rememberSaveable { mutableStateOf<String?>(null) }
    var showingBookmarklet by rememberSaveable { mutableStateOf(false) }
    // Import from a photo: up to four pictures read on this phone into the paste box (PhotoImport).
    var photo by remember { mutableStateOf(PhotoImport()) }
    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = PhotoRecipeText.MAX_PICTURES)
    ) { uris ->
        photo = photo.picked(uris.size)
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        pasting = true
        scope.launch {
            // Read and released: the pictures are never stored, backed up or sent.
            val text = runCatching { TesseractRecipeReader(context).use { it.text(uris) } }.getOrDefault("")
            photo = photo.finished(text)
            photo.boxText?.let { pasteText = it }
        }
    }

    var calories by rememberSaveable { mutableStateOf(start?.nutritionPerServing?.calories?.trimZeros() ?: "") }
    var protein by rememberSaveable { mutableStateOf(start?.nutritionPerServing?.proteinG?.trimZeros() ?: "") }
    var carbs by rememberSaveable { mutableStateOf(start?.nutritionPerServing?.carbsG?.trimZeros() ?: "") }
    var fat by rememberSaveable { mutableStateOf(start?.nutritionPerServing?.fatG?.trimZeros() ?: "") }
    var fiber by rememberSaveable { mutableStateOf(start?.nutritionPerServing?.fiberG?.trimZeros() ?: "") }
    var saturatedFat by rememberSaveable { mutableStateOf(NutrientDetailsText.field(start?.nutritionPerServing?.saturatedFatG)) }
    var sugar by rememberSaveable { mutableStateOf(NutrientDetailsText.field(start?.nutritionPerServing?.sugarG)) }
    var sodium by rememberSaveable { mutableStateOf(NutrientDetailsText.field(start?.nutritionPerServing?.sodiumMg)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.cook_new_recipe else R.string.cook_edit_recipe)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (draft != null) {
                    Text(
                        text = recipeDraftNote(draft),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                // Paste a recipe written out as text -- a video caption, an
                // email, a card off the fridge. `CaptionRecipe` only PROPOSES
                // a split; it fills the fields below and they are checked
                // before anything is saved. That is what makes it safe: a
                // wrong split costs an edit, never a number, because
                // `IngredientParser` still reads the quantities on save and
                // still refuses to weigh a volume.
                if (existing == null && draft == null) {
                    if (!pasting) {
                        TextButton(onClick = { pasting = true }, colors = dclTextButtonColors()) { Text(stringResource(R.string.cook_paste_recipe)) }
                        // Pictures already on the phone: the system's photo picker, which needs no
                        // permission. There is no camera button.
                        TextButton(
                            enabled = photo.canPick,
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            colors = dclTextButtonColors()
                        ) { Text(PhotoImport.ROW) }
                        // The one way in that needs no typing: 600+ recipes ship
                        // in the app as an asset, so it needs no connection either.
                        onBrowseCatalogue?.let { browse ->
                            TextButton(onClick = browse, colors = dclTextButtonColors()) { Text(stringResource(R.string.cook_browse_catalog)) }
                        }
                        // The third way in: a bookmark that hands over the recipe on a page the
                        // browser already has open. See RecipeLink.
                        TextButton(onClick = { showingBookmarklet = true }, colors = dclTextButtonColors()) {
                            Text(SEND_FROM_BROWSER)
                        }
                    } else {
                        OutlinedTextField(
                            value = pasteText,
                            onValueChange = { pasteText = it },
                            label = { Text(stringResource(R.string.cook_paste_label)) },
                            placeholder = { Text("Ingredients:\n- 2 eggs\n\nMethod:\n1. Whisk") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = dclTextFieldColors()
                        )
                        photo.note?.let { note ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!photo.canPick) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(text = note, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(text = PASTE_WEBSITE_NOTE, style = MaterialTheme.typography.bodySmall)
                        Row {
                            TextButton(
                                enabled = pasteText.isNotBlank() && photo.canPick,
                                onClick = {
                                    val parsed = CaptionRecipe.parse(pasteText)
                                    if (parsed.isEmpty) {
                                        splitAdvice = L10n.s(R.string.cook_paste_nothing)
                                    } else {
                                        name = parsed.name.orEmpty()
                                        ingredientText = parsed.ingredientLines.joinToString("\n")
                                        stepText = parsed.steps.joinToString("\n")
                                        // Only ever from an explicit "serves 4".
                                        // A guessed yield silently divides every
                                        // macro by a number nobody chose.
                                        parsed.servings?.let { servings = it.trimZeros() }
                                        splitAdvice = when (parsed.split) {
                                            Split.LABELLED ->
                                                L10n.s(R.string.cook_split_labelled)
                                            Split.INFERRED ->
                                                L10n.s(R.string.cook_split_inferred)
                                            Split.UNSORTED ->
                                                L10n.s(R.string.cook_split_unsorted)
                                        } + if (parsed.servings == null) {
                                            L10n.s(R.string.cook_split_no_servings)
                                        } else ""
                                        pasting = false
                                        pasteText = ""
                                        photo = PhotoImport()
                                    }
                                },
                                colors = dclTextButtonColors()
                            ) { Text(stringResource(R.string.cook_read_it)) }
                            TextButton(
                                onClick = { pasting = false; pasteText = ""; photo = PhotoImport() },
                                colors = dclTextButtonColors()
                            ) { Text(stringResource(R.string.common_cancel)) }
                        }
                    }
                    splitAdvice?.let {
                        Text(text = it, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.gyms_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )

                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = servings, onValueChange = { servings = it }, label = stringResource(R.string.field_servings))

                Spacer(modifier = Modifier.height(8.dp))
                ChipRow(
                    options = RecipeWeightUnit.entries,
                    selected = totalWeight.unit,
                    label = { it.label },
                    onSelect = { unit ->
                        // Convert through grams, never relabel: switching must keep the mass
                        // entered. Relabelling turned 1200 g into 1200 oz on Coach iPhone before
                        // this rule existed there.
                        totalWeight = totalWeight.inUnit(unit)
                        settings.recipeWeightUnit = unit
                    }
                )
                NumberField(
                    value = totalWeight.text,
                    onValueChange = { totalWeight = totalWeight.typed(it) },
                    label = stringResource(R.string.cook_total_weight, totalWeight.unit.abbreviation)
                )
                Text(
                    text = stringResource(R.string.cook_total_weight_note),
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = ingredientText,
                    onValueChange = { ingredientText = it },
                    label = { Text(stringResource(R.string.cook_ingredients_field)) },
                    placeholder = { Text("2 tbsp olive oil") },
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )

                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = stepText,
                    onValueChange = { stepText = it },
                    label = { Text(stringResource(R.string.cook_method_field)) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )

                Spacer(modifier = Modifier.height(12.dp))
                TagsField(
                    tags = tags,
                    typed = tagText,
                    chips = RecipeTags.chips(allRecipes.map { it.tags }),
                    onTyped = { tagText = it },
                    onTags = { tags = it }
                )

                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.cook_macros_per_serving), style = MaterialTheme.typography.labelLarge)
                Text(
                    text = stringResource(R.string.cook_macros_blank_note),
                    style = MaterialTheme.typography.bodySmall
                )

                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = calories, onValueChange = { calories = it }, label = stringResource(R.string.field_calories_kcal))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = protein, onValueChange = { protein = it }, label = stringResource(R.string.field_protein_g))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = carbs, onValueChange = { carbs = it }, label = stringResource(R.string.field_carbs_g))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = fat, onValueChange = { fat = it }, label = stringResource(R.string.field_fat_g))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = fiber, onValueChange = { fiber = it }, label = stringResource(R.string.field_fiber_g))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = saturatedFat, onValueChange = { saturatedFat = it }, label = stringResource(R.string.field_saturated_fat_g))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = sugar, onValueChange = { sugar = it }, label = stringResource(R.string.field_sugar_g))
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(value = sodium, onValueChange = { sodium = it }, label = stringResource(R.string.field_sodium_mg))
                val macrosBlank = listOf(calories, protein, carbs, fat, fiber).all { it.isBlank() }
                val detailsTyped = listOf(saturatedFat, sugar, sodium).any { it.isNotBlank() }
                if (macrosBlank && detailsTyped) {
                    Text(
                        text = stringResource(R.string.cook_extra_nutrients_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                if (existing != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch { repo.deleteRecipe(existing.id) }
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = dclOutlinedButtonColors()
                    ) {
                        Text(stringResource(R.string.cook_delete_recipe))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() &&
                    (!servingsAsked || (servings.trim().toDoubleOrNull() ?: 0.0) > 0),
                onClick = {
                    val recipe = buildRecipe(
                        existing = existing,
                        draft = draft?.recipe,
                        name = name.trim(),
                        servings = servings.toDoubleOrNull() ?: 1.0,
                        totalWeightGrams = totalWeight.grams,
                        ingredientText = ingredientText,
                        stepText = stepText,
                        calories = calories, protein = protein, carbs = carbs, fat = fat,
                        fiber = fiber, saturatedFat = saturatedFat, sugar = sugar, sodium = sodium,
                        // A tag still in the field when Save is tapped is meant, not lost.
                        tags = tags + tagText
                    )
                    scope.launch {
                        if (existing == null) repo.addRecipe(recipe) else repo.updateRecipe(recipe)
                    }
                    onDismiss()
                },
                colors = dclTextButtonColors()
            ) { Text(stringResource(R.string.common_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) } }
    )

    if (showingBookmarklet) {
        BookmarkletDialog(onDismiss = { showingBookmarklet = false })
    }
}

/**
 * The form note above a page's recipe, and the yield line when the page gave none. The wording
 * every build shares, with {App} = LIFT: change it in every build or in none.
 */
internal fun recipeDraftNote(draft: RecipeDraft): String {
    val site = draft.sourceHost ?: draft.recipe.sourceUrl.orEmpty()
    val note = L10n.s(R.string.cook_draft_note, site)
    return if (draft.servingsStated) note
    else L10n.s(R.string.cook_draft_no_yield, note)
}

/** Under the paste box: the shared sentence that points a website at the bookmarklet instead. */
internal val PASTE_WEBSITE_NOTE: String get() = L10n.s(R.string.cook_paste_website_note)

internal fun buildRecipe(
    existing: Recipe?,
    /** A page's recipe being checked: what the editor has no field for comes from here. */
    draft: Recipe? = null,
    name: String,
    servings: Double,
    totalWeightGrams: Double?,
    ingredientText: String,
    stepText: String,
    calories: String,
    protein: String,
    carbs: String,
    fat: String,
    fiber: String,
    saturatedFat: String,
    sugar: String,
    sodium: String,
    /** The editor's tags; null keeps the recipe's own. Normalized by the kit's rule either way. */
    tags: List<String>? = null
): Recipe {
    val ingredients: List<RecipeIngredient> = ingredientsFromLines(ingredientText.lines())

    val steps = stepText.lines().map { it.trim() }.filter { it.isNotEmpty() }

    // Every field the figure holds is passed back in. Fibre was once absent
    // here, so every save rebuilt the figure without it and silently zeroed
    // whatever the recipe had -- and saturated fat, sugar and sodium would go
    // the same way if they were left out.
    val nutrition = recipeNutritionFromText(
        calories, protein, carbs, fat, fiber, saturatedFat, sugar, sodium,
        // Likewise `estimated`: rebuilding the figure reset the flag, so an
        // imported recipe stopped admitting it was an estimate the first time
        // anyone opened it. Editing a number does not make it a measurement.
        estimated = (existing ?: draft)?.nutritionPerServing?.estimated ?: false
    )

    val base = existing ?: draft ?: Recipe(name = name)
    return base.copy(
        name = name,
        servings = if (servings > 0) servings else 1.0,
        totalWeightGrams = totalWeightGrams,
        ingredients = ingredients,
        steps = steps,
        nutritionPerServing = nutrition,
        tags = RecipeTags.normalize(tags ?: base.tags)
    )
}

/**
 * The editor's Tags: the recipe's tags as chips (tap one to remove it), a field that stops at
 * [RecipeTags.EDITOR_MAX_LENGTH] characters with Add tag beside it, and the tags already in use
 * that match what is typed. The rule itself never cuts a tag; only this field stops.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsField(
    tags: List<String>,
    typed: String,
    chips: List<String>,
    onTyped: (String) -> Unit,
    onTags: (List<String>) -> Unit
) {
    fun add(tag: String) {
        onTags(RecipeTags.normalize(tags + tag))
        onTyped("")
    }
    Text(TAGS_LABEL, style = MaterialTheme.typography.labelLarge)
    if (tags.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tags.forEach { tag ->
                InputChip(
                    selected = false,
                    onClick = { onTags(tags.filterNot { it == tag }) },
                    label = { Text("$tag  \u00D7") },
                    modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_remove_tag, tag) }
                )
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = typed,
            onValueChange = { onTyped(it.take(RecipeTags.EDITOR_MAX_LENGTH)) },
            placeholder = { Text(ADD_TAG) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (typed.isNotBlank()) add(typed) }),
            modifier = Modifier.weight(1f).semantics { contentDescription = ADD_TAG },
            colors = dclTextFieldColors()
        )
        TextButton(onClick = { add(typed) }, enabled = typed.isNotBlank(), colors = dclTextButtonColors()) {
            Text(ADD_TAG)
        }
    }
    val suggestions = RecipeTags.suggestions(typed, tags, chips)
    if (suggestions.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            suggestions.take(MAX_TAG_SUGGESTIONS).forEach { tag ->
                SuggestionChip(onClick = { add(tag) }, label = { Text(tag) })
            }
        }
    }
}

/* Tag words, approved 2026-11-30. */
internal val TAGS_LABEL: String get() = L10n.s(R.string.cook_tags)
internal val ADD_TAG: String get() = L10n.s(R.string.cook_add_tag)
internal val TAG_ALL: String get() = L10n.s(R.string.cook_tag_all)
private const val MAX_TAG_SUGGESTIONS = 8

/** The editor's tags across the activity being recreated. */
private val TagListSaver: Saver<List<String>, Any> = listSaver(save = { it }, restore = { it })

/* ---------- plan ---------- */

@Composable
private fun PlanSection(repo: RecipeRepository, contentWidth: Float, goal: MacroResult?) {
    val context = LocalContext.current
    val foodRepo = remember { FoodRepository.get(context) }
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current

    val recipes by repo.recipes.collectAsState()
    val plan by repo.plan.collectAsState()

    var picking by rememberSaveable { mutableStateOf<Pair<String, Meal>?>(null) }
    // The meal whose Move dialog is open, by id.
    var movingId by rememberSaveable { mutableStateOf<String?>(null) }
    var filling by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    val days = weekDays()

    // A move, by drag or by the dialog: the same row on another day or meal, then a screen reader
    // hears where it went. Onto its own slot, or for a logged meal, nothing happens.
    val move: (PlannedMeal, String, Meal) -> Unit = { planned, day, meal ->
        if (PlanMove.canMove(planned) && PlanMove.changes(planned, day, meal)) {
            scope.launch {
                if (repo.move(planned.id, day, meal)) {
                    view.announceForAccessibility(PlanMove.announcement(planned.recipeName, dayLabel(day), meal))
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (recipes.isEmpty()) {
            Text(
                text = stringResource(R.string.cook_add_recipe_first),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        // Fill my week: shown whenever the plan is, and disabled with the reason under it.
        val unavailable = FillWeekInput.unavailable(goal, recipes)
        OutlinedButton(
            onClick = { filling = true },
            enabled = unavailable == null,
            colors = dclOutlinedButtonColors()
        ) { Text(FillWeekInput.TITLE) }
        unavailable?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.height(12.dp))

        val columns = AdaptiveLayout.planDayColumns(contentWidth)
        val dayCard: @Composable (String, Modifier) -> Unit = { day, cardModifier ->
            PlanDayCard(
                day = day,
                // A week's seven columns are too narrow for the meal label beside its recipes.
                stacked = columns > 2,
                plan = plan,
                totals = PlanTotals.lines(plan, day, goal),
                canAdd = recipes.isNotEmpty(),
                modifier = cardModifier,
                onAdd = { meal -> picking = day to meal },
                onLog = { planned ->
                    scope.launch {
                        val entry = planned.toFoodEntry() ?: return@launch
                        // Write the entry first, then
                        // record it: that id is the only
                        // thing stopping a second tap
                        // logging the same dinner twice.
                        foodRepo.add(entry)
                        repo.markLogged(planned.id, entry.id)
                    }
                },
                onRemove = { planned ->
                    scope.launch { repo.unplan(planned.id) }
                    feedback.showUndo(L10n.s(R.string.common_removed_named, planned.recipeName)) { repo.restorePlanned(planned) }
                },
                onMove = { planned -> movingId = planned.id },
                onDrop = { id, meal -> plan.firstOrNull { it.id == id }?.let { move(it, day, meal) } }
            )
        }
        if (columns == 1) {
            days.forEach { day ->
                dayCard(day, Modifier.fillMaxWidth().padding(bottom = 12.dp))
            }
        } else {
            rowMajor(days, columns).forEach { row ->
                GridRow(cells = row, columns = columns, gap = if (columns > 2) 8f else AdaptiveLayout.GRID_GAP_DP) { day ->
                    dayCard(day, Modifier.fillMaxSize())
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    movingId?.let { id -> plan.firstOrNull { it.id == id } }?.let { planned ->
        MoveMealDialog(
            planned = planned,
            days = days,
            dayLabel = ::dayLabel,
            onMove = { day, meal ->
                movingId = null
                move(planned, day, meal)
            },
            onDismiss = { movingId = null }
        )
    }
    if (filling) {
        FillWeekDialog(
            repo = repo,
            goal = goal,
            days = days,
            onDismiss = { filling = false }
        )
    }

    picking?.let { (day, meal) ->
        RecipePickerDialog(
            recipes = recipes,
            onDismiss = { picking = null },
            onPick = { recipe, servings, amountGrams ->
                scope.launch { repo.plan(recipe, day, meal, servings, amountGrams) }
                picking = null
            }
        )
    }
}

/**
 * One day of the plan. [stacked] puts each meal's label above its recipes instead of beside them,
 * for the week's seven narrow columns; the phone and two-column layouts keep the label beside.
 */
@Composable
private fun PlanDayCard(
    day: String,
    stacked: Boolean,
    plan: List<PlannedMeal>,
    /** [PlanTotals.lines] for this day: none, or the two lines under the heading. */
    totals: List<String>,
    canAdd: Boolean,
    modifier: Modifier,
    onAdd: (Meal) -> Unit,
    onLog: (PlannedMeal) -> Unit,
    onRemove: (PlannedMeal) -> Unit,
    onMove: (PlannedMeal) -> Unit,
    /** A meal dragged here by its id, onto [Meal]: it is added beside what is there. */
    onDrop: (String, Meal) -> Unit
) {
    Card(modifier = modifier, border = dclCardBorder()) {
        Column(modifier = Modifier.padding(if (stacked) 12.dp else 16.dp)) {
            Text(dayLabel(day), style = MaterialTheme.typography.titleMedium)
            // The day's totals, secondary and unbounded: each line wraps at a narrow width rather
            // than cutting a number off. No colour and no bar; the numbers are the whole story.
            totals.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))

            Meal.entries.forEach { meal ->
                val forSlot = plan.filter { it.date == day && it.mealOrDefault == meal }

                val slot: @Composable (Modifier) -> Unit = { slotModifier ->
                    if (forSlot.isEmpty()) {
                        TextButton(
                            onClick = { onAdd(meal) },
                            enabled = canAdd,
                            colors = dclTextButtonColors()
                        ) { Text(stringResource(R.string.common_add)) }
                    } else {
                        Column(modifier = slotModifier) {
                            forSlot.forEach { planned ->
                                PlannedRow(
                                    planned = planned,
                                    onLog = { onLog(planned) },
                                    onRemove = { onRemove(planned) },
                                    onMove = { onMove(planned) },
                                    narrow = stacked
                                )
                            }
                        }
                    }
                }

                // Every slot takes a dragged meal, outlined in the accent while one is over it.
                val dropModifier = Modifier.mealDropTarget { id -> onDrop(id, meal) }
                if (stacked) {
                    Column(modifier = Modifier.fillMaxWidth().then(dropModifier).padding(vertical = 4.dp)) {
                        Text(text = meal.label, style = MaterialTheme.typography.bodySmall)
                        slot(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(modifier = Modifier.fillMaxWidth().then(dropModifier).padding(vertical = 4.dp)) {
                        Text(
                            text = meal.label,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.width(84.dp)
                        )
                        slot(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PlannedRow(
    planned: PlannedMeal,
    onLog: () -> Unit,
    onRemove: () -> Unit,
    onMove: () -> Unit,
    /** In a week's narrow column: the two actions stack rather than breaking "Remove" in two. */
    narrow: Boolean = false
) {
    // A long press lifts the meal to drag it to another slot; a logged meal is in the food log on
    // its day and stays put. Move below does the same without a drag.
    val canMove = PlanMove.canMove(planned)
    Column(
        modifier = Modifier.fillMaxWidth()
            .then(if (canMove) Modifier.mealDragSource(planned.id) else Modifier)
            .padding(bottom = 4.dp)
    ) {
        Text(planned.recipeName, style = MaterialTheme.typography.bodyMedium)

        // Scaled by grams or servings in one place, the same figure the day totals add up.
        val previewCalories = planned.scaledNutrition?.calories

        previewCalories?.let { calories ->
            Text(
                text = stringResource(R.string.kcal_value, calories.trimZeros()),
                style = MaterialTheme.typography.bodySmall
            )
        }

        val actions: @Composable () -> Unit = {
            when {
                planned.isLogged ->
                    Text(stringResource(R.string.cook_logged), style = MaterialTheme.typography.bodySmall)
                planned.snapshotNutrition != null ->
                    TextButton(onClick = onLog, colors = dclTextButtonColors()) { Text(stringResource(R.string.rf_log_it), maxLines = 1) }
            }
            if (canMove) {
                TextButton(
                    onClick = onMove,
                    colors = dclTextButtonColors(),
                    modifier = Modifier.semantics { contentDescription = PlanMove.title(planned.recipeName) }
                ) { Text(PlanMove.LABEL, maxLines = 1) }
            }
            TextButton(onClick = onRemove, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_remove), maxLines = 1) }
        }
        if (narrow) {
            // One above the other: side by side they need more than a week's column has.
            Column { actions() }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) { actions() }
        }
    }
}

@Composable
internal fun RecipePickerDialog(
    recipes: List<Recipe>,
    onDismiss: () -> Unit,
    // recipe, servings, amountGrams — amountGrams is non-null only for the
    // gram-based flow (recipe.nutritionPerGram != null), which pins servings
    // at its default and lets amountGrams carry the actual quantity.
    onPick: (Recipe, Double, Double?) -> Unit
) {
    var servings by rememberSaveable { mutableStateOf("1") }
    // Set when a gram-capable recipe row is tapped, to show the amount-entry
    // step before calling onPick. A recipe without nutritionPerGram never
    // sets this — it goes straight to onPick with today's servings behavior.
    var amountRecipe by remember { mutableStateOf<Recipe?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cook_pick_recipe)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                NumberField(value = servings, onValueChange = { servings = it }, label = stringResource(R.string.field_servings))
                Spacer(modifier = Modifier.height(12.dp))

                recipes.sortedBy { it.name.lowercase() }.forEach { recipe ->
                    val multiplier = servings.toDoubleOrNull() ?: 1.0
                    TextButton(
                        onClick = {
                            // Gate on nutritionPerGram, not totalWeightGrams — a
                            // recipe can have a weight set with no macros ever
                            // entered, in which case nutritionPerGram is
                            // correctly null and gram-based logging cannot run.
                            if (recipe.nutritionPerGram != null) {
                                amountRecipe = recipe
                            } else {
                                onPick(recipe, multiplier, null)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = dclTextButtonColors()
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            Text(recipe.name, modifier = Modifier.weight(1f))
                            recipe.nutritionPerServing?.let {
                                Text(stringResource(R.string.kcal_value, (it.calories * multiplier).cookDisplay()))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) } }
    )

    amountRecipe?.let { recipe ->
        RecipeAmountEntryDialog(
            recipe = recipe,
            onConfirm = { grams ->
                onPick(recipe, 1.0, grams)
                amountRecipe = null
            },
            onDismiss = { amountRecipe = null }
        )
    }
}

/**
 * Second step of picking a recipe whose nutritionPerGram is known: how much
 * of the finished dish, in whichever unit the person prefers. Mirrors
 * FoodSearchPanel's AmountEntryDialog for FoodSearchResult.
 */
@Composable
private fun RecipeAmountEntryDialog(
    recipe: Recipe,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val unit = remember { SettingsStore.get(context).servingUnit }
    var amountText by rememberSaveable { mutableStateOf("") }

    val enteredAmount = amountText.toDoubleOrNull()
    val grams = enteredAmount?.let { unit.toGrams(it) }
    val perGram = recipe.nutritionPerGram
    val nutrition = if (grams != null && perGram != null) perGram.scaled(grams) else null
    val valid = grams != null && grams > 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(recipe.name) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.cook_how_much_planning),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(8.dp))

                NumberField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = stringResource(R.string.food_amount_unit, unit.abbreviation)
                )

                nutrition?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.cook_macro_line, it.calories.trimZeros(), it.proteinG.trimZeros(), it.carbsG.trimZeros(), it.fatG.trimZeros()),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { grams?.let { onConfirm(it) } },
                enabled = valid,
                colors = dclTextButtonColors()
            ) { Text(stringResource(R.string.cook_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) } }
    )
}

/* ---------- shopping ---------- */

@Composable
private fun ShoppingSection(repo: RecipeRepository, contentWidth: Float) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val feedback = LocalAppFeedback.current
    val recipes by repo.recipes.collectAsState()
    val plan by repo.plan.collectAsState()
    val checked by repo.checked.collectAsState()
    val added by repo.addedItems.collectAsState()
    val notes by repo.notes.collectAsState()
    val settings = remember { SettingsStore.get(context) }
    var groupByAisle by rememberSaveable { mutableStateOf(settings.shoppingGroupByAisle) }

    // Only what is still ahead. A list that keeps yesterday's shopping on it
    // stops being a list you trust. What the plan makes and what the person added, as one list:
    // ShoppingWatchSync.rows, the same rule the watch's list is built by.
    val rows = ShoppingWatchSync.rows(recipes, plan, added, notes, weekDays())

    var newItem by rememberSaveable { mutableStateOf("") }
    // The row whose note is open, by its tick key, and the note being typed.
    var noteFor by rememberSaveable { mutableStateOf<String?>(null) }
    var noteText by rememberSaveable { mutableStateOf("") }

    fun addTyped() {
        val text = newItem.trim()
        if (text.isEmpty()) return
        newItem = ""
        scope.launch { repo.addItems(listOf(text)) }
    }

    // Scan: the food log's own scanner, read against what is on the phone and nothing else
    // (ShoppingScan): foods remembered, the bundled USDA database, then Road Food snacks. ZXing asks
    // for the camera permission itself when it opens. A miss adds nothing.
    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { scan ->
        val code = scan.contents ?: return@rememberLauncherForActivityResult
        val symbology = Barcode.symbology(scan.formatName)
        scope.launch {
            val snacks = RoadFoodStore.load(context)?.snacks.orEmpty()
            // Off the main thread: the first lookup copies the database out of the app.
            val text = withContext(Dispatchers.IO) {
                val remembered = RememberedFoodStore.get(context)
                ShoppingScan.lookup(code, snacks, symbology, remembered::find) { barcode ->
                    BrandedFoods.installed(context)?.find(barcode)
                }
            }
            if (text == null) feedback.show(ShoppingRows.SCAN_MISS) else repo.addItems(listOf(text))
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(modifier = Modifier.widthIn(max = AdaptiveLayout.READABLE_DP.dp * 1.3f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = newItem,
                    onValueChange = { newItem = it },
                    placeholder = { Text(stringResource(R.string.cook_add_item)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addTyped() }),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = L10n.s(R.string.cook_add_item) },
                    colors = dclTextFieldColors()
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(onClick = { addTyped() }, enabled = newItem.isNotBlank()) { Text(stringResource(R.string.common_add)) }
                Spacer(modifier = Modifier.width(8.dp))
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
                    colors = dclOutlinedButtonColors()
                ) { Text(stringResource(R.string.food_scan)) }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (rows.isEmpty()) {
            Text(
                text = stringResource(R.string.cook_nothing_planned),
                style = MaterialTheme.typography.bodyMedium
            )
            return@Column
        }

        // Group by aisle: on until someone turns it off, on this phone only (never in a backup).
        // It moves lines under headings and changes no number, tick or amount.
        Column(modifier = Modifier.widthIn(max = AdaptiveLayout.READABLE_DP.dp * 1.3f)) {
            SwitchRow(label = ShoppingRows.GROUP_BY_AISLE, checked = groupByAisle) {
                groupByAisle = it
                settings.shoppingGroupByAisle = it
            }
        }

        // The list as plain text, in the order on screen and grouped as the screen is: the share
        // sheet, or paper. Neither is a send and neither records anything; notes are in it, and
        // never in a link.
        Row {
            TextButton(
                onClick = { shareText(context, ShoppingRows.text(rows, checked, groupByAisle)) },
                colors = dclTextButtonColors(),
                modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_share_list) }
            ) { Text(stringResource(R.string.common_share)) }
            TextButton(
                onClick = {
                    TextPrintDocument.print(context, L10n.s(R.string.cook_shopping_list), ShoppingRows.text(rows, checked, groupByAisle))
                },
                colors = dclTextButtonColors(),
                modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_print_list) }
            ) { Text(stringResource(R.string.common_print)) }
        }
        Spacer(modifier = Modifier.height(4.dp))

        val card: @Composable (ShoppingRow, Modifier) -> Unit = { row, cardModifier ->
            ShoppingRowCard(
                row = row,
                isChecked = row.tickKey in checked,
                modifier = cardModifier,
                onCheckedChange = { scope.launch { repo.setChecked(row.tickKey, it) } },
                onNote = {
                    noteFor = row.tickKey
                    noteText = row.note.orEmpty()
                },
                onRemove = (row as? ShoppingRow.Added)?.let { addedRow ->
                    { scope.launch { repo.removeItem(addedRow.item.id) } }
                }
            )
        }

        val columns = AdaptiveLayout.shoppingColumns(contentWidth)
        val lines: @Composable (List<ShoppingRow>) -> Unit = { group ->
            if (columns == 1) {
                group.forEach { row ->
                    // Keyed, so a swiped-away line's state never lands on the line that moves up.
                    key(row.tickKey) { card(row, Modifier.fillMaxWidth().padding(bottom = 8.dp)) }
                }
            } else {
                // Read down each column, in the list's own order. Two columns of short lines drift
                // apart across a whole tablet, so they stay within reading distance.
                Column(modifier = Modifier.widthIn(max = AdaptiveLayout.READABLE_DP.dp * 1.3f)) {
                    columnMajor(group, columns).forEach { row ->
                        GridRow(cells = row, columns = columns, gap = 8f) { cell ->
                            key(cell.tickKey) { card(cell, Modifier.fillMaxSize()) }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
        if (groupByAisle) {
            // A heading per aisle that has something in it, in the kit's order (ShoppingRows.grouped).
            ShoppingRows.grouped(rows).forEach { (aisle, inAisle) ->
                key(aisle.id) {
                    Text(
                        text = KitWords.aisle(aisle),
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier
                            .padding(top = 8.dp, bottom = 6.dp)
                            .semantics { heading() }
                    )
                    lines(inAisle)
                }
            }
        } else {
            lines(rows)
        }

        if (checked.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            TextButton(onClick = { scope.launch { repo.clearTicks() } }, colors = dclTextButtonColors()) {
                Text(stringResource(R.string.cook_clear_ticks))
            }
            Text(
                text = ShoppingRows.CLEAR_TICKS_FOOTNOTE,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }

    // One line of text; an empty note deletes the note.
    val editing = noteFor?.let { key -> rows.firstOrNull { it.tickKey == key } }
    if (noteFor != null && editing == null) noteFor = null
    editing?.let { row ->
        AlertDialog(
            onDismissRequest = { noteFor = null },
            title = { Text(stringResource(R.string.cook_note)) },
            text = {
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    placeholder = { Text(stringResource(R.string.cook_add_note)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dclTextFieldColors()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val text = noteText
                        noteFor = null
                        scope.launch {
                            when (row) {
                                is ShoppingRow.Added -> repo.setItemNote(row.item.id, text)
                                is ShoppingRow.Derived -> repo.setLineNote(row.line.key, text)
                            }
                        }
                    },
                    colors = dclTextButtonColors()
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { noteFor = null }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}

/**
 * One line of the list. An added line also swipes away, either way, and has a Remove button for
 * anyone who cannot swipe; a derived line cannot be removed (the plan makes it).
 */
@Composable
private fun ShoppingRowCard(
    row: ShoppingRow,
    isChecked: Boolean,
    modifier: Modifier,
    onCheckedChange: (Boolean) -> Unit,
    onNote: () -> Unit,
    onRemove: (() -> Unit)?
) {
    val content: @Composable () -> Unit = {
        Card(modifier = modifier, border = dclCardBorder()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 12.dp, end = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.Top
            ) {
                Checkbox(
                    checked = isChecked,
                    onCheckedChange = onCheckedChange,
                    modifier = Modifier.semantics { contentDescription = row.name }
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f).padding(top = 12.dp)) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.bodyLarge,
                        textDecoration =
                            if (isChecked) TextDecoration.LineThrough else TextDecoration.None
                    )
                    if (row is ShoppingRow.Derived) {
                        if (row.line.amounts.isNotEmpty()) {
                            Text(
                                text = ShoppingAmountFormat.label(row.line.amounts),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        // Ingredients that never parsed, verbatim, so nothing
                        // silently drops off the list you shop from.
                        row.line.unparsed.forEach { raw ->
                            Text(raw, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    row.note?.let { note ->
                        Text(
                            text = note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row {
                        TextButton(
                            onClick = onNote,
                            colors = dclTextButtonColors(),
                            modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_note_for, row.name) }
                        ) { Text(stringResource(R.string.cook_note)) }
                        if (onRemove != null) {
                            TextButton(
                                onClick = onRemove,
                                colors = dclTextButtonColors(),
                                modifier = Modifier.semantics { contentDescription = L10n.s(R.string.common_remove_named, row.name) }
                            ) { Text(stringResource(R.string.common_remove)) }
                        }
                    }
                }
            }
        }
    }

    if (onRemove == null) {
        content()
        return
    }
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        backgroundContent = {},
        onDismiss = { onRemove() }
    ) { content() }
}

/**
 * "Add ingredients to the list": a servings stepper starting at the recipe's own, by 0.5 and never
 * under 0.5, then Add. One added line per line of [ShoppingList.forRecipe] -- the plan's own
 * aggregator -- in [ShoppingRows.addedItemText]'s words. Adding twice adds twice.
 */
@Composable
private fun AddIngredientsDialog(recipe: Recipe, onAdd: (Double) -> Unit, onDismiss: () -> Unit) {
    var servings by rememberSaveable(recipe.id) { mutableDoubleStateOf(maxOf(recipe.safeServings, AddIngredients.STEP)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cook_add_ingredients)) },
        text = {
            Column {
                Text(recipe.name, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { servings = AddIngredients.down(servings) },
                        enabled = servings > AddIngredients.STEP,
                        colors = dclOutlinedButtonColors(),
                        modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_fewer_servings) }
                    ) { Text("−") }
                    Text(
                        text = servingsLabel(servings),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    OutlinedButton(
                        onClick = { servings = AddIngredients.up(servings) },
                        colors = dclOutlinedButtonColors(),
                        modifier = Modifier.semantics { contentDescription = L10n.s(R.string.cook_more_servings) }
                    ) { Text("+") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(servings) }, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, colors = dclTextButtonColors()) { Text(stringResource(R.string.common_cancel)) } }
    )
}

/* ---------- days ---------- */

/** Today plus six. A plan is a week you are shopping for, not a calendar. The watch's list's rule too. */
internal fun weekDays(): List<String> = ShoppingWatchSync.upcomingDays()

internal fun dayLabel(key: String): String {
    if (key == todayKey()) return L10n.s(R.string.common_today)
    val date = DAY_KEY_FORMAT.parse(key) ?: return key
    val tomorrow = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }
    if (key == DAY_KEY_FORMAT.format(tomorrow.time)) return L10n.s(R.string.cook_tomorrow)
    return WEEKDAY_FORMAT.format(date)
}

private fun isDebuggable(context: android.content.Context): Boolean =
    (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0

internal fun servingsLabel(value: Double): String =
    if (value == 1.0) L10n.s(R.string.cook_one_serving) else L10n.s(R.string.cook_servings, value.cookDisplay())

private val DAY_KEY_FORMAT: SimpleDateFormat
    get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

private val WEEKDAY_FORMAT: SimpleDateFormat
    get() = L10n.dateFormat("EEEE", "EEEE")

/** The editor's weight field across the activity being recreated: grams, the text, the unit. */
private val RecipeWeightFieldSaver: Saver<RecipeWeightField, Any> = listSaver(
    save = { listOf(it.grams ?: -1.0, it.text, it.unit.key) },
    restore = { v ->
        RecipeWeightField(
            grams = (v[0] as Double).takeIf { it > 0 },
            text = v[1] as String,
            unit = RecipeWeightUnit.fromKey(v[2] as String)
        )
    }
)

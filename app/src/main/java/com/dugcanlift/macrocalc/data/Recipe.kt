package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.kit.RecipeIngredient
import com.dugcanlift.kit.RecipeNutrition
import com.dugcanlift.kit.RecipeTags
import com.dugcanlift.kit.ShoppingAisle
import com.dugcanlift.kit.ShoppingAmountFormat
import com.dugcanlift.kit.trimZeros
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * COOK — recipes, meal planning and the shopping list derived from them.
 *
 * COOK is to eating what COACH is to training: a named surface spanning an
 * in-app section, a page on the site, and one written contract every client
 * shares. See `CoachShare.kt` for the pattern.
 *
 * The wire format these are built from is defined once and shared with the iOS
 * app and the public library, the way `coach/SHARE-FORMAT.md` already is. It
 * currently lives at `homelab/cook-ingest/schema/recipe.schema.json` and
 * belongs in `dugcanlift-site/cook/` next to COACH's.
 *
 * Nutrition on the wire is always PER SERVING, which is also how
 * [FoodEntry] stores it here — scaling happens in `totalCalories` and friends.
 *
 * Same storage approach as the rest of `data/`: plain data classes and
 * org.json, no Room, no annotation processing. And the same forward-compatible
 * reader rule — every field falls back to a default, so a file written by an
 * older version still loads.
 */

data class Recipe(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val servings: Double = 1.0,
    /** Total finished weight of the whole dish, in grams. Null until
     * filled in via the recipe editor — neither this field nor any
     * reliable per-ingredient gram total existed before this feature
     * (see IngredientParser's own doc comment: only ingredients already
     * written in grams resolve to a gram value). */
    val totalWeightGrams: Double? = null,
    val ingredients: List<RecipeIngredient> = emptyList(),
    val steps: List<String> = emptyList(),
    /** Per serving. Null means unknown — not zero. */
    val nutritionPerServing: RecipeNutrition? = null,
    /** The post this came from. Null for a hand-entered recipe. */
    val sourceUrl: String? = null,
    val sourceAuthor: String? = null,
    /**
     * Caption, transcript and OCR text merged, kept verbatim.
     *
     * Not a nicety. An import is shown beside its source text so a misheard
     * quantity is visible before it is saved. Never auto-log an import, and
     * never drop this to save space.
     */
    val sourceTranscript: String? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val importedAt: Long = System.currentTimeMillis(),
    /**
     * The person's own words for finding this recipe again ("dinner", "meal prep"), in the order
     * typed and the case first typed, under the kit's [RecipeTags] rule. This app's own recipe
     * record, so no shared model changes. Never in a link, a total, an amount or the shopping
     * list: a tag finds a recipe and does nothing else. See CLAUDE.md "Recipe tags".
     */
    val tags: List<String> = emptyList()
) {
    val wasImported: Boolean get() = sourceUrl != null

    /** Servings can never be zero; a shopping list divides by it. */
    val safeServings: Double get() = if (servings > 0) servings else 1.0

    /** Total nutrition for the whole finished dish. Null if
     * nutritionPerServing was never entered/estimated. */
    val totalNutrition: RecipeNutrition?
        get() = nutritionPerServing?.scaled(servings)

    /** Nutrition per gram of the finished dish. Null until both
     * totalNutrition and totalWeightGrams exist. */
    val nutritionPerGram: RecipeNutrition?
        get() {
            val total = totalNutrition ?: return null
            val weight = totalWeightGrams ?: return null
            if (weight <= 0) return null
            return total.scaled(1.0 / weight)
        }

    /**
     * Duplicate: a new recipe with a new id, [name] (the kit's `CopyName`, see [Duplicate]) and
     * [now] as its time, and everything else this one stores -- ingredients, steps, macros, weight,
     * the source and its credit, tags. Planned meals and the shopping list are not the recipe's, so
     * nothing of theirs comes with it. Ingredients are immutable values here, with no id of their
     * own, so the copy shares no row it could change.
     */
    fun duplicated(name: String, now: Long = System.currentTimeMillis(), newId: String = UUID.randomUUID().toString()): Recipe =
        copy(id = newId, name = name, importedAt = now)
}

/**
 * A recipe placed on a future day. Not a log entry — nothing is eaten yet.
 *
 * Logging one writes a separate [FoodEntry] carrying its own copy of the
 * numbers. Editing a recipe in March must not rewrite what January's log says
 * was eaten.
 */
data class PlannedMeal(
    val id: String = UUID.randomUUID().toString(),
    val recipeId: String,
    /** "yyyy-MM-dd", same key format the food log uses. */
    val date: String = todayKey(),
    val meal: String = Meal.DINNER.name,
    val servings: Double = 1.0,
    /** Grams of the dish this instance represents, when planned/logged
     * via the gram-based flow. Null for legacy servings-based instances. */
    val amountGrams: Double? = null,
    // Snapshot fields, copied at plan time for the same reason FoodEntry
    // snapshots reference data.
    val recipeName: String = "",
    val snapshotNutrition: RecipeNutrition? = null,
    /** recipe.nutritionPerGram captured once at creation time — matches
     * snapshotNutrition's own snapshot-on-write convention, so a later
     * edit to the recipe never changes an already-planned/logged meal. */
    val snapshotNutritionPerGram: RecipeNutrition? = null,
    /** Set once turned into a real log entry, so logging twice is visible. */
    val loggedFoodEntryId: String? = null,
    /**
     * Whether a coach's plan link booked this meal, rather than the lifter placing it in Cook.
     *
     * The week card shows **only a coach's**: a dinner you planned yourself is yours to move, and
     * holding it up on a card headed "your coach's plan" would make an expectation out of your own
     * note-taking. LIFT web keeps the same fact as one field, `fromCoach`, set to the plan's `n` or
     * to `true`; two fields here because Kotlin has no such union and a sentinel string would be
     * the same thing badly. They meet in the backup file, where the spelling is web's.
     */
    val fromCoach: Boolean = false,
    /**
     * The coach who booked it, when the plan named one. Read by [PlanLog.sentBy] and nothing else,
     * exactly as [ScheduledSession.fromCoach] is. Null with [fromCoach] true is a plan that named
     * nobody — which is still a coach's meal.
     */
    val coachName: String? = null
) {
    val isLogged: Boolean get() = loggedFoodEntryId != null

    companion object {
        /**
         * A meal of [recipe] on [date] at [meal], with its snapshot taken now: per serving, and per
         * gram as well when planned by weight. [RecipeRepository.plan] books with it and Fill my
         * week's review previews with it, so a suggestion's figures are the booked meal's.
         */
        fun of(
            recipe: Recipe,
            date: String,
            meal: Meal,
            servings: Double = 1.0,
            amountGrams: Double? = null,
            fromCoach: Boolean = false,
            coachName: String? = null
        ): PlannedMeal = PlannedMeal(
            recipeId = recipe.id,
            date = date,
            meal = meal.name,
            servings = servings,
            amountGrams = amountGrams,
            recipeName = recipe.name,
            // Snapshot at plan time, per serving. PlannedMeal.toFoodEntry
            // passes servings through, so this must NOT be pre-scaled.
            snapshotNutrition = recipe.nutritionPerServing,
            // Snapshot at plan time, per gram, only for the gram-based
            // flow — a later edit to the recipe must not change an
            // already-planned meal.
            snapshotNutritionPerGram = if (amountGrams != null) recipe.nutritionPerGram else null,
            fromCoach = fromCoach,
            coachName = coachName
        )
    }

    val mealOrDefault: Meal
        get() = Meal.entries.firstOrNull { it.name == meal } ?: Meal.DINNER

    /**
     * This meal's figures as planned, unrounded: the per-gram snapshot times [amountGrams] for a
     * meal planned by weight, otherwise the per-serving snapshot times [servings]. LIFT iPhone's
     * `PlannedMeal.scaledNutrition`, and what logging it writes (before [toFoodEntry]'s own
     * rounding). The plan row's calories and the day totals ([PlanTotals]) both read it, so they
     * cannot disagree. Null when the recipe never had macros.
     *
     * Gram-based plans pin [servings] to 1.0 (see RecipeRepository.plan()), so the per-serving
     * snapshot times [servings] would be the whole recipe's figures, not the portion planned:
     * the gram path wins whenever both fields are present.
     */
    val scaledNutrition: RecipeNutrition?
        get() {
            val grams = amountGrams
            val perGram = snapshotNutritionPerGram
            if (grams != null && perGram != null) return perGram.scaled(grams)
            return snapshotNutrition?.scaled(servings)
        }

    /**
     * Builds the log entry for this planned meal, or null when the recipe never
     * had macros. Better no entry than a zero-calorie dinner in the day total.
     *
     * When [amountGrams]/[snapshotNutritionPerGram] are both set (the
     * gram-based flow), the result is pre-scaled to that amount and
     * `servings` is pinned to 1.0 — see [FoodEntry.amountGrams]. Otherwise
     * [FoodEntry] holds per-serving macros and scales by `servings`, so the
     * snapshot is passed through unscaled and `servings` carries the multiple.
     */
    fun toFoodEntry(): FoodEntry? {
        val grams = amountGrams
        val perGram = snapshotNutritionPerGram
        if (grams != null && perGram != null) {
            val scaled = perGram.scaled(grams)
            val details = NutrientDetailsText.scaled(perGram.details, grams)
            return FoodEntry(
                name = recipeName,
                servings = 1.0,
                amountGrams = grams,
                calories = scaled.calories.roundToIntSafe(),
                proteinG = scaled.proteinG.roundToIntSafe(),
                fatG = scaled.fatG.roundToIntSafe(),
                carbsG = scaled.carbsG.roundToIntSafe(),
                fiberG = scaled.fiberG.loggedFiber(),
                date = date,
                meal = meal,
                saturatedFatG = details.saturatedFatG,
                sugarG = details.sugarG,
                sodiumMg = details.sodiumMg
            )
        }
        val perServing = snapshotNutrition ?: return null
        // Per serving, like the macros beside them; `servings` multiplies both.
        val details = NutrientDetailsText.scaled(perServing.details, 1.0)
        return FoodEntry(
            name = recipeName,
            servings = servings,
            calories = perServing.calories.roundToIntSafe(),
            proteinG = perServing.proteinG.roundToIntSafe(),
            fatG = perServing.fatG.roundToIntSafe(),
            carbsG = perServing.carbsG.roundToIntSafe(),
            fiberG = perServing.fiberG.loggedFiber(),
            date = date,
            meal = meal,
            saturatedFatG = details.saturatedFatG,
            sugarG = details.sugarG,
            sodiumMg = details.sodiumMg
        )
    }
}

/**
 * A recipe's fiber as a [FoodEntry] holds it. A recipe can say "fiber unknown" (null); a log
 * entry cannot -- [FoodEntry.fiberG] is a whole number across the whole food log, and its day
 * total is a plain sum. Unknown logs as 0, which is what the day total does with it on LIFT
 * iPhone as well (`totals.fiberG ?? 0`), so the day reads the same on both phones.
 */
internal fun Double?.loggedFiber(): Int = this?.roundToIntSafe() ?: 0

/* ---------- shopping list ---------- */

/**
 * One aggregated line. Derived from the plan, never stored — only the tick-off
 * state is persisted, so re-deriving the list doesn't empty the basket.
 *
 * [amounts] is a map because units that cannot be combined must stay apart:
 * "2 cloves" and "30 g" of garlic are not addable.
 */
data class ShoppingListLine(
    val key: String,
    val displayName: String,
    val amounts: Map<String, Double> = emptyMap(),
    /** Ingredients that never parsed, shown as-is so nothing is dropped. */
    val unparsed: List<String> = emptyList(),
    /**
     * Where in a shop the line is found: derived from the name each time the list is built, never
     * stored, so the kit's table can improve without a migration ([ShoppingAisle.forKey]).
     */
    val aisle: ShoppingAisle = ShoppingAisle.OTHER
)

object ShoppingList {

    /**
     * Aggregates ingredients across planned meals.
     *
     * Amounts scale by each meal's servings against the recipe's own serving
     * count, so planning two servings of a four-serving recipe buys half.
     */
    fun build(meals: List<PlannedMeal>, recipes: Map<String, Recipe>): List<ShoppingListLine> =
        aggregate(meals.mapNotNull { meal -> recipes[meal.recipeId]?.let { it to meal.servings } })

    /**
     * One recipe at [servings], as "Add ingredients to the list" adds it: the same function the
     * plan's list is built by, so the two cannot disagree about an amount.
     */
    fun forRecipe(recipe: Recipe, servings: Double): List<ShoppingListLine> =
        aggregate(listOf(recipe to servings))

    /**
     * Several recipes, each at its own servings, as one set of lines: "Add all to the list". The
     * same aggregator again, so butter in two recipes is one line, as it is on the plan's list.
     */
    fun forPortions(portions: List<Pair<Recipe, Double>>): List<ShoppingListLine> = aggregate(portions)

    /**
     * The one aggregator: each recipe's non-optional ingredients scaled by the servings asked for
     * over the recipe's own, added together by item name and unit. The kit has none, so this is it
     * for both the plan and Add ingredients.
     */
    private fun aggregate(portions: List<Pair<Recipe, Double>>): List<ShoppingListLine> {
        val amounts = mutableMapOf<String, MutableMap<String, Double>>()
        val names = mutableMapOf<String, String>()
        val unparsed = mutableMapOf<String, MutableList<String>>()
        // For the aisle: the ingredients behind each line (ShoppingAisle.forKey reads them).
        val behind = mutableMapOf<String, MutableList<RecipeIngredient>>()

        for ((recipe, servings) in portions) {
            val factor = servings / recipe.safeServings

            for (ingredient in recipe.ingredients) {
                if (ingredient.optional) continue
                val name = ingredient.item?.takeIf { it.isNotBlank() } ?: ingredient.rawText
                val key = name.trim().lowercase()
                if (key.isEmpty()) continue
                names.putIfAbsent(key, name)
                behind.getOrPut(key) { mutableListOf() } += ingredient

                val qty = ingredient.qty
                val unit = ingredient.unit
                if (qty != null && unit != null) {
                    val byUnit = amounts.getOrPut(key) { mutableMapOf() }
                    byUnit[unit] = (byUnit[unit] ?: 0.0) + qty * factor
                } else {
                    unparsed.getOrPut(key) { mutableListOf() }.add(ingredient.rawText)
                }
            }
        }

        return names.keys.sorted().map { key ->
            ShoppingListLine(
                key = key,
                displayName = names[key] ?: key,
                amounts = amounts[key]?.toMap() ?: emptyMap(),
                unparsed = unparsed[key]?.toList() ?: emptyList(),
                // The kit's derived-line rule: Other unless an ingredient behind it had a parsed
                // item, Canned & jarred when any had a can or jar unit, else the key's aisle.
                aisle = ShoppingAisle.forKey(key, behind[key].orEmpty())
            )
        }
    }

}

/**
 * A computed Cook amount for a screen: at most two decimals, trailing zeros dropped, half-up on
 * the shortest decimal string. The kit's [ShoppingAmountFormat.amount], which was ported from this
 * function and prints the same for every value, so LIFT Android, LIFT iPhone and LIFT web print
 * the same list. The shopping list itself calls [ShoppingAmountFormat.label].
 *
 * Scaling a recipe by planned servings rarely divides evenly -- 1 serving of a 3-serving recipe
 * with 5 eggs is 1.6666666666666665 of them -- and the kit's [trimZeros] prints a fraction exactly
 * as the Double holds it. Display only: the amount itself is never rounded, so adding lines
 * together stays exact.
 */
fun Double.cookDisplay(): String = ShoppingAmountFormat.amount(this)

/**
 * The word a library card adds after its macros when they are an estimate:
 * LIFT iPhone's CookView row, word for word, drawn in the accent text colour.
 * A catalogue copy is the usual way to have one, and a backup from another
 * build can carry it too, so it is read off [RecipeNutrition.estimated], not
 * the source. Null -- nothing new on the card -- for a recipe whose macros
 * are not an estimate, or that has no macros: an estimate of nothing says
 * nothing. Display only.
 */
const val ESTIMATED_MARK = "estimated"

fun estimatedMark(nutrition: RecipeNutrition?): String? =
    if (nutrition?.estimated == true) ESTIMATED_MARK else null

/* ---------- editing ---------- */

/**
 * A recipe's ingredient lines as stored: each trimmed, blanks dropped, and each
 * parsed by [IngredientParser], which keeps the raw line beside the parse.
 *
 * The one path a typed, pasted or catalogue recipe's ingredients take on save,
 * so the three cannot disagree about what a line means.
 */
fun ingredientsFromLines(lines: List<String>): List<RecipeIngredient> =
    lines.map { it.trim() }.filter { it.isNotEmpty() }.map { IngredientParser.parse(it) }

/**
 * A recipe's per-serving nutrition from the editor's text fields, or null.
 *
 * Null unless a macro was actually typed -- an untouched form must not write
 * zeros, which would later log as a zero-calorie meal. Saturated fat, sugar and
 * sodium ride along when a macro is there, blank staying null; on their own
 * they have nowhere to go, because a [RecipeNutrition] cannot exist without
 * calories and inventing a zero for them is the very thing this refuses to do.
 * The editor says so beside the fields.
 */
fun recipeNutritionFromText(
    calories: String,
    protein: String,
    carbs: String,
    fat: String,
    fiber: String,
    saturatedFat: String,
    sugar: String,
    sodium: String,
    estimated: Boolean
): RecipeNutrition? {
    val typed = listOf(calories, protein, carbs, fat, fiber).map { it.trim().toDoubleOrNull() }
    if (typed.all { it == null }) return null
    return RecipeNutrition(
        calories = typed[0] ?: 0.0,
        proteinG = typed[1] ?: 0.0,
        carbsG = typed[2] ?: 0.0,
        fatG = typed[3] ?: 0.0,
        // Blank is unknown, never 0 g: LIFT iPhone's NutritionFacts.fiberG rule.
        fiberG = typed[4],
        estimated = estimated,
        saturatedFatG = NutrientDetailsText.parse(saturatedFat),
        sugarG = NutrientDetailsText.parse(sugar),
        sodiumMg = NutrientDetailsText.parse(sodium)
    )
}

/* ---------- helpers ---------- */

internal fun Double.roundToIntSafe(): Int =
    if (isNaN() || isInfinite()) 0 else Math.round(this).toInt()

/* ---------- JSON ---------- */

internal fun RecipeNutrition.toJson(): JSONObject = JSONObject().apply {
    put("calories", calories)
    put("proteinG", proteinG)
    put("carbsG", carbsG)
    put("fatG", fatG)
    put("estimated", estimated)
    // Written only when known. Absent is unknown, never zero (BACKUP-FORMAT).
    fiberG?.let { put("fiberG", it) }
    saturatedFatG?.let { put("saturatedFatG", it) }
    sugarG?.let { put("sugarG", it) }
    sodiumMg?.let { put("sodiumMg", it) }
}

internal fun recipeNutritionFromJson(o: JSONObject?): RecipeNutrition? {
    if (o == null) return null
    return RecipeNutrition(
        calories = o.finiteDouble("calories", 0.0),
        proteinG = o.finiteDouble("proteinG", 0.0),
        carbsG = o.finiteDouble("carbsG", 0.0),
        fatG = o.finiteDouble("fatG", 0.0),
        // Absent or null is unknown (LIFT iPhone writes no key for nil). Every recipe an
        // earlier build stored has the key, so its zeros stay zeros: nobody can say now
        // which of them were unknown.
        fiberG = o.finiteDoubleOrNull("fiberG"),
        estimated = o.optBoolean("estimated", false),
        saturatedFatG = optNutrient(o, "saturatedFatG"),
        sugarG = optNutrient(o, "sugarG"),
        sodiumMg = optNutrient(o, "sodiumMg")
    )
}

internal fun RecipeIngredient.toJson(): JSONObject = JSONObject().apply {
    put("rawText", rawText)
    item?.let { put("item", it) }
    qty?.let { put("qty", it) }
    unit?.let { put("unit", it) }
    grams?.let { put("grams", it) }
    put("optional", optional)
    note?.let { put("note", it) }
}

internal fun recipeIngredientFromJson(o: JSONObject): RecipeIngredient = RecipeIngredient(
    rawText = o.optString("rawText", ""),
    item = o.optStringOrNull("item"),
    qty = o.finiteDoubleOrNull("qty"),
    unit = o.optStringOrNull("unit"),
    grams = o.finiteDoubleOrNull("grams"),
    optional = o.optBoolean("optional", false),
    note = o.optStringOrNull("note")
)

internal fun Recipe.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("servings", servings)
    totalWeightGrams?.let { put("totalWeightGrams", it) }
    put("ingredients", JSONArray().also { a -> ingredients.forEach { a.put(it.toJson()) } })
    put("steps", JSONArray().also { a -> steps.forEach { a.put(it) } })
    nutritionPerServing?.let { put("nutritionPerServing", it.toJson()) }
    sourceUrl?.let { put("sourceUrl", it) }
    sourceAuthor?.let { put("sourceAuthor", it) }
    sourceTranscript?.let { put("sourceTranscript", it) }
    prepMinutes?.let { put("prepMinutes", it) }
    cookMinutes?.let { put("cookMinutes", it) }
    put("importedAt", importedAt)
    // Omitted when there are none, as every build writes it (BACKUP-FORMAT `tags`).
    if (tags.isNotEmpty()) put("tags", JSONArray().also { a -> tags.forEach { a.put(it) } })
}

internal fun recipeFromJson(o: JSONObject): Recipe = Recipe(
    id = o.optString("id", UUID.randomUUID().toString()),
    name = o.optString("name", ""),
    servings = o.finiteDouble("servings", 1.0),
    totalWeightGrams = o.finiteDoubleOrNull("totalWeightGrams"),
    ingredients = o.optJSONArray("ingredients").mapObjects(::recipeIngredientFromJson),
    steps = o.optJSONArray("steps").mapStrings(),
    nutritionPerServing = recipeNutritionFromJson(o.optJSONObject("nutritionPerServing")),
    sourceUrl = o.optStringOrNull("sourceUrl"),
    sourceAuthor = o.optStringOrNull("sourceAuthor"),
    sourceTranscript = o.optStringOrNull("sourceTranscript"),
    prepMinutes = o.finiteIntOrNull("prepMinutes"),
    cookMinutes = o.finiteIntOrNull("cookMinutes"),
    importedAt = o.finiteLong("importedAt", System.currentTimeMillis()),
    // Leniently: not an array is none, a non-string is dropped, then the tag rule.
    tags = RecipeTags.lenient(o.opt("tags"))
)

/* `fromCoach` is LIFT web's own spelling and LIFT web's own shape -- the coach's name, or `true`
 * for a plan that named nobody -- so one file moves between the three builds. Omitted entirely for
 * a meal the lifter placed, which is what every file written before this says about every meal. */
internal fun PlannedMeal.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("recipeId", recipeId)
    put("date", date)
    put("meal", meal)
    put("servings", servings)
    amountGrams?.let { put("amountGrams", it) }
    put("recipeName", recipeName)
    snapshotNutrition?.let { put("snapshotNutrition", it.toJson()) }
    snapshotNutritionPerGram?.let { put("snapshotNutritionPerGram", it.toJson()) }
    loggedFoodEntryId?.let { put("loggedFoodEntryId", it) }
    if (fromCoach) put("fromCoach", coachName ?: true)
}

internal fun plannedMealFromJson(o: JSONObject): PlannedMeal = PlannedMeal(
    id = o.optString("id", UUID.randomUUID().toString()),
    recipeId = o.optString("recipeId", ""),
    date = o.optString("date", todayKey()),
    meal = o.optString("meal", Meal.DINNER.name),
    servings = o.finiteDouble("servings", 1.0),
    amountGrams = o.finiteDoubleOrNull("amountGrams"),
    recipeName = o.optString("recipeName", ""),
    snapshotNutrition = recipeNutritionFromJson(o.optJSONObject("snapshotNutrition")),
    snapshotNutritionPerGram = recipeNutritionFromJson(o.optJSONObject("snapshotNutritionPerGram")),
    loggedFoodEntryId = o.optStringOrNull("loggedFoodEntryId"),
    // Read leniently, as every optional field in this file is: a string is the coach's name,
    // anything else truthy is a coach who named nobody, and absent or false is the lifter's own.
    fromCoach = o.opt("fromCoach").let { it != null && it != JSONObject.NULL && it != false },
    coachName = (o.opt("fromCoach") as? String)?.trim()?.ifBlank { null }
)

/**
 * Parses the shared wire format from `recipe.schema.json`.
 *
 * Kept separate from [recipeFromJson], which reads this app's own stored form.
 * The two look similar today and must be free to drift: one is a contract with
 * the ingest service, the other is a private file format.
 */
fun recipeFromWireJson(o: JSONObject): Recipe = Recipe(
    name = o.optString("name", "").ifBlank { "Untitled recipe" },
    servings = o.finiteDouble("servings", 1.0),
    ingredients = o.optJSONArray("ingredients").mapObjects(::recipeIngredientFromJson),
    steps = o.optJSONArray("steps").mapStrings(),
    // Absent means unknown. Do not substitute zeros.
    nutritionPerServing = recipeNutritionFromJson(o.optJSONObject("nutritionPerServing")),
    sourceUrl = o.optStringOrNull("sourceURL"),
    sourceAuthor = o.optStringOrNull("sourceAuthor"),
    sourceTranscript = o.optStringOrNull("sourceTranscript"),
    prepMinutes = o.finiteIntOrNull("prepMinutes"),
    cookMinutes = o.finiteIntOrNull("cookMinutes")
)

/* ---------- json helpers ---------- */

private fun JSONObject.optStringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key, "").takeIf { it.isNotEmpty() }

internal fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }.map(transform)
}

internal fun JSONArray?.mapStrings(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it, "") }.filter { it.isNotBlank() }
}

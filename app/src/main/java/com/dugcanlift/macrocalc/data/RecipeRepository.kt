package com.dugcanlift.macrocalc.data

import android.content.Context
import com.dugcanlift.kit.RecipeTags
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File

/**
 * Stores recipes, the meal plan, shopping-list tick-offs, and the lines and
 * notes the person adds to that list, as JSON arrays in the app's private
 * files directory. Nothing leaves the device.
 *
 * Mirrors [FoodRepository] deliberately: same temp-file-then-rename write, same
 * "corrupt file starts empty rather than crashing" read, same singleton. If
 * that one ever moves to Room, this moves with it.
 */
class RecipeRepository private constructor(context: Context) {

    private val dir = context.applicationContext.filesDir
    private val recipeFile = File(dir, RECIPES_FILE)
    private val planFile = File(dir, PLAN_FILE)
    private val checkedFile = File(dir, CHECKED_FILE)
    private val itemsFile = File(dir, ITEMS_FILE)
    private val notesFile = File(dir, NOTES_FILE)
    private val tickTimesFile = File(dir, TICK_TIMES_FILE)

    private val _recipes = MutableStateFlow<List<Recipe>>(emptyList())
    val recipes: StateFlow<List<Recipe>> = _recipes.asStateFlow()

    private val _plan = MutableStateFlow<List<PlannedMeal>>(emptyList())
    val plan: StateFlow<List<PlannedMeal>> = _plan.asStateFlow()

    /** Lowercased item names already in the basket. */
    private val _checked = MutableStateFlow<Set<String>>(emptySet())
    val checked: StateFlow<Set<String>> = _checked.asStateFlow()

    /** Lines the person added to the shopping list, in the order they were added. */
    private val _addedItems = MutableStateFlow<List<AddedShoppingItem>>(emptyList())
    val addedItems: StateFlow<List<AddedShoppingItem>> = _addedItems.asStateFlow()

    /** Notes on derived lines, by [ShoppingListLine.key]. */
    private val _notes = MutableStateFlow<Map<String, String>>(emptyMap())
    val notes: StateFlow<Map<String, String>> = _notes.asStateFlow()

    /** Call once on startup. Safe to call again. */
    suspend fun load() = withContext(Dispatchers.IO) {
        _recipes.value = readRecipes()
        _plan.value = readPlan()
        _checked.value = readChecked()
        _addedItems.value = readItems()
        _notes.value = readNotes().associate { it.itemKey to it.text }
    }

    /* ---------- recipes ---------- */

    suspend fun addRecipe(recipe: Recipe) = withContext(Dispatchers.IO) {
        val updated = readRecipes() + recipe
        writeRecipes(updated)
        _recipes.value = updated
    }

    suspend fun updateRecipe(recipe: Recipe) = withContext(Dispatchers.IO) {
        val updated = readRecipes().map { if (it.id == recipe.id) recipe else it }
        writeRecipes(updated)
        _recipes.value = updated
    }

    /**
     * Duplicate: a copy of recipe [id] under the kit's copy name, saved at once, or null when there
     * is no such recipe. The editor opens on it; Cancel there keeps it and Delete removes it.
     */
    suspend fun duplicateRecipe(id: String, now: Long = System.currentTimeMillis()): Recipe? =
        withContext(Dispatchers.IO) {
            val current = readRecipes()
            val original = current.firstOrNull { it.id == id } ?: return@withContext null
            val copy = original.duplicated(Duplicate.recipeName(original, current), now)
            val updated = current + copy
            writeRecipes(updated)
            _recipes.value = updated
            copy
        }

    /**
     * Deletes a recipe and any *unlogged* plan entries pointing at it.
     *
     * Logged entries are left alone: the [FoodEntry] they produced carries its
     * own copy of the numbers, and history must not change because a recipe was
     * tidied up later.
     */
    suspend fun deleteRecipe(id: String) = withContext(Dispatchers.IO) {
        val updatedRecipes = readRecipes().filterNot { it.id == id }
        writeRecipes(updatedRecipes)
        _recipes.value = updatedRecipes

        val updatedPlan = readPlan().filterNot { it.recipeId == id && !it.isLogged }
        writePlan(updatedPlan)
        _plan.value = updatedPlan
    }

    /* ---------- meal plan ---------- */

    suspend fun plan(
        recipe: Recipe,
        date: String,
        meal: Meal,
        servings: Double = 1.0,
        /** Grams of the dish, when planning via the gram-based flow instead
         * of servings. Non-null here switches the snapshot below to
         * per-gram, matching [PlannedMeal.toFoodEntry]'s gram branch. */
        amountGrams: Double? = null,
        /** Whether a coach's plan link booked this, rather than the lifter placing it. Only
         * [PlanImporter] passes true; the week card shows a coach's meals and not your own. */
        fromCoach: Boolean = false,
        /** The coach who booked it, when the plan named one. */
        coachName: String? = null
    ) = withContext(Dispatchers.IO) {
        val entry = PlannedMeal.of(recipe, date, meal, servings, amountGrams, fromCoach, coachName)
        val updated = readPlan() + entry
        writePlan(updated)
        _plan.value = updated
    }

    /**
     * Books [meals] in one write, in order: Fill my week's "Add N meals to the plan". They are
     * ordinary meals, built by [PlannedMeal.of] as [plan] builds one.
     */
    suspend fun planAll(meals: List<PlannedMeal>) = withContext(Dispatchers.IO) {
        if (meals.isEmpty()) return@withContext
        val updated = readPlan() + meals
        writePlan(updated)
        _plan.value = updated
    }

    /**
     * Moves a planned meal to [date] and [meal]: the same row, id, servings or grams, snapshot and
     * coach marker, only its day and meal changed ([PlanMove]). A logged meal, a meal not here, or
     * a move onto its own slot writes nothing and returns false.
     */
    suspend fun move(id: String, date: String, meal: Meal): Boolean = withContext(Dispatchers.IO) {
        val current = readPlan()
        val updated = PlanMove.move(current, id, date, meal)
        if (updated === current) return@withContext false
        writePlan(updated)
        _plan.value = updated
        true
    }

    suspend fun unplan(id: String) = withContext(Dispatchers.IO) {
        val updated = readPlan().filterNot { it.id == id }
        writePlan(updated)
        _plan.value = updated
    }

    /**
     * Puts back a planned meal [unplan] just removed -- the same row, id, snapshot,
     * logged flag and coach marker -- for Undo. Does nothing if it is already there.
     */
    suspend fun restorePlanned(meal: PlannedMeal) = withContext(Dispatchers.IO) {
        val current = readPlan()
        if (current.any { it.id == meal.id }) return@withContext
        val updated = current + meal
        writePlan(updated)
        _plan.value = updated
    }

    /**
     * Marks a planned meal as logged. Call after the [FoodEntry] is actually
     * written, never before — this flag is what stops a second log.
     */
    suspend fun markLogged(planId: String, foodEntryId: String) = withContext(Dispatchers.IO) {
        val updated = readPlan().map {
            if (it.id == planId) it.copy(loggedFoodEntryId = foodEntryId) else it
        }
        writePlan(updated)
        _plan.value = updated
    }

    /* ---------- shopping list ---------- */

    /**
     * Ticks or unticks a line, and notes when ([atEpochSec]): the watch's tick for the same line is
     * applied only when it is newer than this ([com.dugcanlift.macrocalc.watchlink.ShoppingWatchSync]).
     * A tick from the watch passes the watch's own time.
     */
    suspend fun setChecked(itemKey: String, isChecked: Boolean, atEpochSec: Long = nowEpochSec()) =
        withContext(Dispatchers.IO) {
            val key = itemKey.trim().lowercase()
            val updated = readChecked().toMutableSet().apply {
                if (isChecked) add(key) else remove(key)
            }
            writeChecked(updated)
            recordTickTimes(listOf(key), atEpochSec)
            _checked.value = updated
        }

    /** This phone's last change to each line's tick, epoch seconds, by tick key. Never backed up. */
    fun tickTimes(): Map<String, Long> = readTickTimes()

    /** Forgets the times of keys no longer on the list, so the side-car stays the list's size. */
    @Synchronized
    fun pruneTickTimes(keep: Set<String>) {
        val times = readTickTimes()
        val kept = times.filterKeys { it in keep }
        if (kept.size != times.size) writeTickTimes(kept)
    }

    /**
     * Clear ticks: unticks every line, and deletes the added lines that were ticked -- they are
     * bought, and there is nothing to come back to. A derived line cannot be deleted (the plan
     * makes it), so it is only unticked. The footnote under the button says so.
     */
    suspend fun clearTicks() = withContext(Dispatchers.IO) {
        val ticked = readChecked()
        val items = readItems()
        val kept = items.filterNot { it.tickKey in ticked }
        if (kept.size != items.size) {
            writeItems(kept)
            _addedItems.value = kept
        }
        writeChecked(emptySet())
        recordTickTimes(ticked, nowEpochSec())
        _checked.value = emptySet()
    }

    /** Adds one line per text, in order; blank texts add nothing. Returns how many it added. */
    suspend fun addItems(texts: List<String>): Int = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fresh = texts.map { it.trim() }.filter { it.isNotEmpty() }
            .map { AddedShoppingItem(text = it, addedAt = now) }
        if (fresh.isEmpty()) return@withContext 0
        val updated = readItems() + fresh
        writeItems(updated)
        _addedItems.value = updated
        fresh.size
    }

    /** Removes an added line, its note with it, and its tick. */
    suspend fun removeItem(id: String) = withContext(Dispatchers.IO) {
        val updated = readItems().filterNot { it.id.equals(id, ignoreCase = true) }
        writeItems(updated)
        _addedItems.value = updated
        val tick = ShoppingRows.addedTickKey(id)
        val checked = readChecked()
        if (tick in checked) {
            val remaining = checked - tick
            writeChecked(remaining)
            _checked.value = remaining
        }
    }

    /** A note on an added line. A blank note removes it. */
    suspend fun setItemNote(id: String, text: String) = withContext(Dispatchers.IO) {
        val note = text.trim().takeIf { it.isNotEmpty() }
        val updated = readItems().map { if (it.id.equals(id, ignoreCase = true)) it.copy(note = note) else it }
        writeItems(updated)
        _addedItems.value = updated
    }

    /**
     * A note on a derived line, keyed by its [ShoppingListLine.key] as given. A blank note
     * deletes it. Never swept when the plan drops the line: it is only not shown.
     */
    suspend fun setLineNote(itemKey: String, text: String) = withContext(Dispatchers.IO) {
        val note = text.trim()
        val updated = readNotes().filterNot { it.itemKey == itemKey }.toMutableList()
        if (note.isNotEmpty()) updated += ShoppingNote(itemKey, note)
        writeNotes(updated)
        _notes.value = updated.associate { it.itemKey to it.text }
    }

    /* ---------- backup ---------- */

    /** Read straight from disk, so a backup is complete even if [load] has not
     *  run yet in this process. Shopping ticks are deliberately not offered:
     *  the backup format leaves them out. */
    fun recipesForBackup(): List<Recipe> = readRecipes()
    fun planForBackup(): List<PlannedMeal> = readPlan()
    fun addedItemsForBackup(): List<AddedShoppingItem> = readItems()
    fun notesForBackup(): List<ShoppingNote> = readNotes()

    /**
     * Adds the shopping lines and notes this device does not already have: lines by id
     * (case-insensitively), notes by key. Where both sides have one, this device's copy wins, and
     * an older file never deletes anything. Returns how many records were added.
     */
    @Synchronized
    fun restoreShopping(incomingItems: List<AddedShoppingItem>, incomingNotes: List<ShoppingNote>): Int {
        val items = readItems()
        val knownIds = items.map { it.id.lowercase() }.toSet()
        val freshItems = incomingItems
            .filter { it.id.lowercase() !in knownIds }
            .distinctBy { it.id.lowercase() }
        if (freshItems.isNotEmpty()) {
            val all = items + freshItems
            writeItems(all)
            _addedItems.value = all
        }

        val notes = readNotes()
        val knownKeys = notes.map { it.itemKey }.toSet()
        val freshNotes = incomingNotes.filter { it.itemKey !in knownKeys }.distinctBy { it.itemKey }
        if (freshNotes.isNotEmpty()) {
            val all = notes + freshNotes
            writeNotes(all)
            _notes.value = all.associate { it.itemKey to it.text }
        }
        return freshItems.size + freshNotes.size
    }

    /**
     * Adds the recipes and planned meals this device does not already have.
     * Never overwrites, except to add a file's tags to a recipe already here. Returns how many
     * records were added.
     *
     * Recipes first, so a meal whose recipe arrives in the same file keeps it.
     * A meal whose recipe exists in neither the file nor the device is skipped:
     * it would render as a meal with nothing behind it.
     */
    @Synchronized
    fun restoreMissing(incomingRecipes: List<Recipe>, incomingPlan: List<PlannedMeal>): Int {
        // A recipe already here keeps everything it has and gains the file's tags it lacks, compared
        // ignoring case, this phone's first (RecipeTags.union). A restore never removes a tag.
        val incomingTags = incomingRecipes.groupBy { backupIdKey(it.id) }
            .mapValues { (_, same) -> same.flatMap { it.tags } }
        var tagsGrew = false
        val recipes = readRecipes().map { local ->
            val theirs = incomingTags[backupIdKey(local.id)] ?: return@map local
            val union = RecipeTags.union(local.tags, theirs)
            if (union == local.tags) local else local.copy(tags = union).also { tagsGrew = true }
        }
        val knownRecipes = recipes.map { backupIdKey(it.id) }.toSet()
        val freshRecipes = incomingRecipes
            .filter { backupIdKey(it.id) !in knownRecipes }
            .distinctBy { backupIdKey(it.id) }
        val allRecipes = recipes + freshRecipes

        val plan = readPlan()
        val knownMeals = plan.map { backupIdKey(it.id) }.toSet()
        val recipeKeys = allRecipes.map { backupIdKey(it.id) }.toSet()
        val freshMeals = incomingPlan
            .filter { backupIdKey(it.id) !in knownMeals && backupIdKey(it.recipeId) in recipeKeys }
            .distinctBy { backupIdKey(it.id) }

        if (freshRecipes.isNotEmpty() || tagsGrew) {
            writeRecipes(allRecipes)
            _recipes.value = allRecipes
        }
        if (freshMeals.isNotEmpty()) {
            val allMeals = plan + freshMeals
            writePlan(allMeals)
            _plan.value = allMeals
        }
        return freshRecipes.size + freshMeals.size
    }

    /* ---------- file access ---------- */

    @Synchronized
    private fun readRecipes(): List<Recipe> =
        readArray(recipeFile) { recipeFromJson(it) }

    @Synchronized
    private fun readPlan(): List<PlannedMeal> =
        readArray(planFile) { plannedMealFromJson(it) }

    @Synchronized
    private fun readChecked(): Set<String> {
        if (!checkedFile.exists()) return emptySet()
        return try {
            val array = JSONArray(checkedFile.readText())
            (0 until array.length()).map { array.optString(it, "") }
                .filter { it.isNotBlank() }
                .toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    @Synchronized
    private fun readTickTimes(): Map<String, Long> {
        if (!tickTimesFile.exists()) return emptyMap()
        return try {
            val o = org.json.JSONObject(tickTimesFile.readText())
            o.keys().asSequence().mapNotNull { k -> (o.opt(k) as? Number)?.toLong()?.let { k to it } }.toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    @Synchronized
    private fun recordTickTimes(keys: Collection<String>, atEpochSec: Long) {
        if (keys.isEmpty()) return
        writeTickTimes(readTickTimes() + keys.associateWith { atEpochSec })
    }

    @Synchronized
    private fun writeTickTimes(times: Map<String, Long>) {
        val o = org.json.JSONObject()
        times.forEach { (k, v) -> o.put(k, v) }
        val temp = File(tickTimesFile.parentFile, "${tickTimesFile.name}.tmp")
        temp.writeText(o.toString())
        temp.renameTo(tickTimesFile)
    }

    @Synchronized
    private fun readItems(): List<AddedShoppingItem> {
        val now = System.currentTimeMillis()
        return readArray(itemsFile) { addedShoppingItemFromJson(it, now) }.filterNotNull()
    }

    @Synchronized
    private fun readNotes(): List<ShoppingNote> =
        readArray(notesFile) { shoppingNoteFromJson(it) }.filterNotNull()

    private fun <T> readArray(file: File, transform: (org.json.JSONObject) -> T): List<T> {
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { array.optJSONObject(it) }.map(transform)
        } catch (e: Exception) {
            // Corrupt or truncated file shouldn't crash the app on launch.
            emptyList()
        }
    }

    @Synchronized
    private fun writeRecipes(items: List<Recipe>) =
        writeAtomically(recipeFile, JSONArray().also { a -> items.forEach { a.put(it.toJson()) } })

    @Synchronized
    private fun writePlan(items: List<PlannedMeal>) =
        writeAtomically(planFile, JSONArray().also { a -> items.forEach { a.put(it.toJson()) } })

    @Synchronized
    private fun writeChecked(keys: Set<String>) =
        writeAtomically(checkedFile, JSONArray().also { a -> keys.forEach { a.put(it) } })

    @Synchronized
    private fun writeItems(items: List<AddedShoppingItem>) =
        writeAtomically(itemsFile, JSONArray().also { a -> items.forEach { a.put(it.toJson()) } })

    @Synchronized
    private fun writeNotes(notes: List<ShoppingNote>) =
        writeAtomically(notesFile, JSONArray().also { a -> notes.forEach { a.put(it.toJson()) } })

    /** Temp file then rename, so an interrupted write can't truncate the real one. */
    private fun writeAtomically(file: File, array: JSONArray) {
        val temp = File(file.parentFile, "${file.name}.tmp")
        temp.writeText(array.toString())
        temp.renameTo(file)
    }

    companion object {
        private const val RECIPES_FILE = "recipes.json"
        private const val PLAN_FILE = "meal_plan.json"
        private const val CHECKED_FILE = "shopping_checked.json"
        private const val ITEMS_FILE = "shopping_items.json"
        private const val NOTES_FILE = "shopping_notes.json"
        private const val TICK_TIMES_FILE = "shopping_tick_times.json"

        private fun nowEpochSec(): Long = System.currentTimeMillis() / 1000

        @Volatile
        private var instance: RecipeRepository? = null

        fun get(context: Context): RecipeRepository =
            instance ?: synchronized(this) {
                instance ?: RecipeRepository(context).also { instance = it }
            }
    }
}

/** Planned meals for one day, in meal order. */
fun List<PlannedMeal>.planForDate(date: String): List<PlannedMeal> =
    filter { it.date == date }.sortedBy { it.mealOrDefault.ordinal }

/** Planned meals across an inclusive "yyyy-MM-dd" range — what the list is built from. */
fun List<PlannedMeal>.planBetween(startDate: String, endDate: String): List<PlannedMeal> =
    filter { it.date >= startDate && it.date <= endDate }.sortedBy { it.date }

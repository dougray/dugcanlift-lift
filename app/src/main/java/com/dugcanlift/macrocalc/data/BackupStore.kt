package com.dugcanlift.macrocalc.data

import android.content.Context
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.macrocalc.MacroResult
import org.json.JSONArray
import org.json.JSONObject
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * Reads and writes the backup file the user saves from the dashboard.
 *
 * The format is deliberately the same one the web version of LIFT writes, and
 * the record shapes already match field for field, so a backup taken in a
 * browser restores here and vice versa. That is the only migration path there
 * is: with no account and no server, moving to a new phone means carrying a
 * file across.
 *
 * Restoring is additive. It adds what is missing and never overwrites what is
 * already on the device, so restoring last month's file onto a working phone
 * cannot cost you today's session. The trade is that a restore cannot undo a
 * deletion, which is the safer way round.
 */
object BackupStore {

    private const val VERSION = 1
    private const val APP = "lift"

    data class RestoreResult(val added: Int, val ok: Boolean, val problem: String? = null)

    fun build(context: Context): String {
        adoptPreservedOutdoor(context)
        val remembered = RememberedFoodStore.get(context).all()
        val food = FoodRepository.get(context).entries.value
        val workouts = WorkoutRepository.get(context).sessions.value
        val routines = RoutineRepository.get(context).routines.value
        val coach = CoachStore.get(context)
        val settings = SettingsStore.get(context)
        val goal = GoalStore.get(context).get()
        val cook = RecipeRepository.get(context)

        // Sections another client wrote that this app does not store go in
        // first and are overwritten below by anything this app does store --
        // a preserved copy must never roll back the device's own data.
        val data = JSONObject()
        foreignData(context)?.let { preserved ->
            preserved.keys().forEach { k ->
                if (k !in STORED && k !in NEVER_BACKED_UP) data.put(k, preserved.get(k))
            }
        }
        data.put("recipes", JSONArray().apply { cook.recipesForBackup().forEach { put(it.toJson()) } })
        data.put("plan", JSONArray().apply { cook.planForBackup().forEach { put(it.toJson()) } })
        // The lines and notes the person added to the shopping list, each left out when there are
        // none (BACKUP-FORMAT `shoppingItems` / `shoppingNotes`). Ticks still are not backed up.
        cook.addedItemsForBackup().takeIf { it.isNotEmpty() }?.let { items ->
            data.put("shoppingItems", JSONArray().apply { items.forEach { put(it.toJson()) } })
        }
        cook.notesForBackup().takeIf { it.isNotEmpty() }?.let { notes ->
            data.put("shoppingNotes", JSONArray().apply { notes.forEach { put(it.toJson()) } })
        }

        data.put("food", JSONArray().apply { food.forEach { put(it.toJson()) } })
        // Foods entered once against a barcode, left out when there are none. Backups only:
        // a coach's link never carries them.
        if (remembered.isNotEmpty()) data.put("rememberedBarcodes", RememberedBarcodes.toJson(remembered))
        data.put("workouts", JSONArray().apply { workouts.forEach { put(it.toJson()) } })
        data.put("routines", JSONArray().apply { routines.forEach { put(it.toJson()) } })
        data.put("outdoor", JSONArray().apply {
            OutdoorActivityRepository.get(context).activitiesForBackup().forEach { put(outdoorForBackup(it)) }
        })

        goal?.let {
            data.put("goal", JSONObject()
                .put("calories", it.calories)
                .put("proteinG", it.proteinG)
                .put("fatG", it.fatG)
                .put("carbsG", it.carbsG)
                .put("fiberG", it.fiberG))
        }

        data.put("settings", JSONObject()
            .put("focus", settings.focus.name)
            .put("stepGoal", settings.stepGoal))

        // The coach block carries the lifter id on purpose. Without it a
        // restored phone introduces itself to the coach as a new person and
        // turns up in their roster twice.
        data.put("coach", JSONObject()
            .put("email", coach.email)
            .put("you", coach.lifterName)
            .put("id", coach.lifterId)
            .put("weeks", coach.weeks)
            .put("itemised", coach.itemisedFood))

        coach.profile?.let {
            data.put("profile", JSONObject()
                .put("sex", it.sex)
                .put("age", it.age)
                .put("heightIn", it.heightIn))
        }

        val weights = JSONObject()
        coach.bodyweights().forEach { (date, lb) -> weights.put(date, lb) }
        data.put("weights", weights)
        // BACKUP-FORMAT `tape`: day → site → inches, beside `weights`, omitted when empty.
        TapeStore.get(context).all().takeIf { it.isNotEmpty() }?.let { data.put("tape", Tape.toBackup(it)) }

        // Steps are not here. They are read from Health Connect at the moment
        // they are needed rather than stored, so this app has nothing of its
        // own to hand over — Health Connect keeps its own history.

        val root = JSONObject()
            .put("v", VERSION)
            .put("app", APP)
            .put("saved", todayKey())
            .put("data", data)

        // Hand back whatever another platform recorded that this one has no
        // field for. Dropping it would mean an iPhone's backup came through
        // here and lost its warmup flags on the way out.
        foreignExt(context)?.let { root.put("ext", it) }

        return root.toString(1)
    }

    fun restore(context: Context, text: String): RestoreResult {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return RestoreResult(0, false, L10n.s(R.string.backup_not_lift))
        }

        if (root.optString("app") != APP) {
            return RestoreResult(0, false, L10n.s(R.string.backup_not_lift))
        }
        val data = root.optJSONObject("data")
            ?: return RestoreResult(0, false, L10n.s(R.string.backup_not_lift))

        adoptPreservedOutdoor(context)

        var added = 0

        // What an iPhone keeps beside the common shape, keyed by record id.
        val ios = root.optJSONObject("ext")?.optJSONObject("ios")

        data.optJSONArray("food")?.let { array ->
            val repository = FoodRepository.get(context)
            val held = repository.stored().associateBy { backupIdKey(it.id) }
            val repaired = mutableListOf<FoodEntry>()
            val incoming = (0 until array.length()).mapNotNull {
                runCatching {
                    val entry = foodEntryFromJson(array.getJSONObject(it))
                    val extras = iosExtras(ios?.optJSONObject("food"), entry.id)
                    foodFromIos(withIosDetails(entry, extras), extras, held[backupIdKey(entry.id)], repaired)
                }.getOrNull()
            }
            repository.restoreRepaired(repaired)
            added += repository.restoreMissing(incoming)
        }

        data.optJSONArray("workouts")?.let { array ->
            val incoming = (0 until array.length()).mapNotNull {
                runCatching { withIosWarmups(workoutSessionFromJson(array.getJSONObject(it)), ios?.optJSONObject("sets")) }.getOrNull()
            }
            added += WorkoutRepository.get(context).restoreMissing(incoming)
        }

        data.optJSONArray("routines")?.let { array ->
            val incoming = (0 until array.length()).mapNotNull {
                runCatching { routineFromJson(array.getJSONObject(it)) }.getOrNull()
            }
            added += RoutineRepository.get(context).restoreMissing(incoming)
        }

        data.optJSONArray("outdoor")?.let { array ->
            val incoming = (0 until array.length()).mapNotNull {
                runCatching { outdoorForRestore(array.getJSONObject(it)) }.getOrNull()
            }
            added += OutdoorActivityRepository.get(context).restoreMissing(incoming)
        }

        // Recipes and the meal plan, restored together so a planned meal can be
        // checked against recipes arriving in this same file.
        val incomingRecipes = data.optJSONArray("recipes")?.let { array ->
            (0 until array.length()).mapNotNull {
                runCatching {
                    val recipe = recipeForRestore(array.getJSONObject(it))
                    withIosDetails(recipe, iosExtras(ios?.optJSONObject("recipes"), recipe.id))
                }.getOrNull()
            }
        }.orEmpty()
        val incomingPlan = data.optJSONArray("plan")?.let { array ->
            (0 until array.length()).mapNotNull {
                runCatching { plannedMealFromJson(array.getJSONObject(it)) }.getOrNull()
            }
        }.orEmpty()
        if (incomingRecipes.isNotEmpty() || incomingPlan.isNotEmpty()) {
            added += RecipeRepository.get(context).restoreMissing(incomingRecipes, incomingPlan)
        }

        // Added shopping lines by id and notes by key, this device's copy winning; junk entries
        // are skipped, and a file written before these keys restores exactly as it did.
        val now = System.currentTimeMillis()
        val incomingItems = data.optJSONArray("shoppingItems")?.let { array ->
            (0 until array.length()).mapNotNull { i ->
                array.optJSONObject(i)?.let { addedShoppingItemFromJson(it, now) }
            }
        }.orEmpty()
        val incomingNotes = data.optJSONArray("shoppingNotes")?.let { array ->
            (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::shoppingNoteFromJson) }
        }.orEmpty()
        if (incomingItems.isNotEmpty() || incomingNotes.isNotEmpty()) {
            added += RecipeRepository.get(context).restoreShopping(incomingItems, incomingNotes)
        }

        val goals = GoalStore.get(context)
        if (goals.get() == null) {
            data.optJSONObject("goal")?.let {
                goals.save(MacroResult(
                    calories = it.finiteInt("calories", 0),
                    proteinG = it.finiteInt("proteinG", 0),
                    fatG = it.finiteInt("fatG", 0),
                    carbsG = it.finiteInt("carbsG", 0),
                    fiberG = it.finiteInt("fiberG", 0)))
            }
        }

        val coach = CoachStore.get(context)
        data.optJSONObject("coach")?.let {
            if (coach.email.isBlank()) coach.email = it.optString("email")
            if (coach.lifterName.isBlank()) coach.lifterName = it.optString("you")
            it.optString("id").takeIf { id -> id.isNotBlank() }?.let(coach::restoreLifterId)
        }

        if (coach.profile == null) {
            data.optJSONObject("profile")?.let {
                coach.profile = LifterProfile(
                    sex = it.optString("sex"),
                    age = it.finiteInt("age", 0),
                    heightIn = it.finiteDouble("heightIn", 0.0))
            }
        }

        data.optJSONObject("weights")?.let { incoming ->
            val existing = coach.bodyweights()
            incoming.keys().forEach { date ->
                // A null or non-finite weigh-in is not a reading. Recording it
                // would store NaN, and the next weigh-in's write would throw.
                val lb = incoming.finiteDoubleOrNull(date)
                if (lb != null && !existing.containsKey(date)) {
                    coach.recordBodyweight(lb, date)
                }
            }
        }

        // Remembered barcodes merge by code, newest correction winning, so an older file
        // never undoes one made since.
        data.optJSONArray("rememberedBarcodes")?.let {
            added += RememberedFoodStore.get(context).restore(RememberedBarcodes.fromJson(it))
        }

        // Tape: additive by (day, site), this phone's reading winning; junk skipped, never fatal.
        data.optJSONObject("tape")?.let { incoming ->
            added += TapeStore.get(context).restore(Tape.fromBackup(incoming))
        }

        // Keep the parts of the file this app cannot read, so saving again
        // returns them intact. See coach/BACKUP-FORMAT.md in the site repo.
        root.optJSONObject("ext")?.let { ext ->
            if (ext.length() > 0) {
                prefs(context).edit().putString(KEY_FOREIGN_EXT, ext.toString()).apply()
            }
        }

        // The same promise for `data`: a section this app does not store --
        // web's `steps`, or one a newer client adds -- is kept and written back
        // out, rather than lost the moment this app re-saves the file.
        val unknown = JSONObject()
        data.keys().forEach { k -> if (k !in STORED && k !in NEVER_BACKED_UP) unknown.put(k, data.get(k)) }
        if (unknown.length() > 0) {
            val merged = foreignData(context) ?: JSONObject()
            unknown.keys().forEach { k -> merged.put(k, unknown.get(k)) }
            prefs(context).edit().putString(KEY_FOREIGN_DATA, merged.toString()).apply()
        }

        return RestoreResult(added, true)
    }

    /**
     * A recipe from a file, with its ingredient lines reparsed rather than
     * trusted. `rawText` is the contract and every client runs the same parser;
     * only the fields the parser does not own -- `optional`, `note` -- are
     * carried across, so a cached quantity cannot outlive a line that no longer
     * parses to it.
     */
    internal fun recipeForRestore(o: JSONObject): Recipe {
        val recipe = recipeFromJson(o)
        return recipe.copy(ingredients = recipe.ingredients.map { cached ->
            IngredientParser.parse(cached.rawText).copy(optional = cached.optional, note = cached.note)
        })
    }

    /**
     * The `ext.ios.<section>` record for [id], matched case-insensitively
     * because iOS writes ids in upper case and a file may have been through a
     * client that lowered them.
     */
    internal fun iosExtras(section: JSONObject?, id: String): JSONObject? {
        if (section == null) return null
        section.optJSONObject(id)?.let { return it }
        val key = section.keys().asSequence().firstOrNull { it.equals(id, ignoreCase = true) } ?: return null
        return section.optJSONObject(key)
    }

    /**
     * Sugar and sodium from an iPhone file's `ext.ios.food` when the common
     * fields are missing. Before BACKUP-FORMAT gave them common names, iOS
     * wrote them only there; the common field wins whenever both exist.
     * iOS never recorded saturated fat, so there is nothing to fall back to.
     */
    /**
     * BACKUP-FORMAT's `isWarmup`, read from `ext.ios.sets` (keyed by set id) where the common field
     * is missing: an iPhone file written before the flag joined the common shape kept it only there.
     * Only `true` marks a warm-up; the common field's own `true` always stands.
     */
    internal fun withIosWarmups(session: WorkoutSession, iosSets: JSONObject?): WorkoutSession {
        if (iosSets == null || iosSets.length() == 0) return session
        fun warm(id: String) = iosSets.optJSONObject(id)?.opt("isWarmup") == true ||
            iosSets.optJSONObject(id.uppercase())?.opt("isWarmup") == true
        if (session.exercises.none { e -> e.sets.any { !it.isWarmup && warm(it.id) } }) return session
        return session.copy(exercises = session.exercises.map { e ->
            e.copy(sets = e.sets.map { if (!it.isWarmup && warm(it.id)) it.copy(isWarmup = true) else it })
        })
    }

    /**
     * BACKUP-FORMAT `food[]`: the figures are for one serving and `servings`
     * multiplies them. An `ext.ios.food` record with no `quantity` is from an
     * iPhone build that wrote its typed amount as `servings` (140 for 140 g)
     * beside figures that were already totals, so it is read as one serving.
     *
     * [extras] then gains the `quantity` a newer iPhone writes, so the `ext`
     * this app keeps no longer claims the old meaning for an entry whose
     * servings may be changed here later. An untouched copy [held] from a
     * restore made before this rule goes to [repaired]; one changed since is
     * the person's, and is left alone.
     */
    internal fun foodFromIos(
        entry: FoodEntry,
        extras: JSONObject?,
        held: FoodEntry?,
        repaired: MutableList<FoodEntry>
    ): FoodEntry {
        if (extras == null || extras.has("quantity")) return entry
        var mine = held
        if (mine != null && mine.servings == entry.servings && mine.calories == entry.calories) {
            mine = mine.copy(servings = 1.0)
            repaired.add(mine)
        }
        if (mine == null || mine.servings == 1.0) {
            extras.put("quantity", entry.servings.takeIf { it > 0 } ?: 1.0)
        }
        return entry.copy(servings = 1.0)
    }

    internal fun withIosDetails(entry: FoodEntry, extras: JSONObject?): FoodEntry =
        if (extras == null) entry else entry.copy(
            sugarG = entry.sugarG ?: optNutrient(extras, "sugarG"),
            sodiumMg = entry.sodiumMg ?: optNutrient(extras, "sodiumMg")
        )

    /** The same fallback for a recipe, from `ext.ios.recipes`. A recipe with
     *  no macros has nowhere to hold them, so it is left as it is. */
    internal fun withIosDetails(recipe: Recipe, extras: JSONObject?): Recipe {
        val nutrition = recipe.nutritionPerServing
        if (extras == null || nutrition == null) return recipe
        return recipe.copy(nutritionPerServing = nutrition.copy(
            sugarG = nutrition.sugarG ?: optNutrient(extras, "sugarG"),
            sodiumMg = nutrition.sodiumMg ?: optNutrient(extras, "sodiumMg")
        ))
    }

    /**
     * One activity in BACKUP-FORMAT's `outdoor[]` shape: this app's own storage
     * names, and only the fields the format lists. Mirrors LIFT web's
     * `LiftOutdoor.toBackup`.
     *
     * `healthConnectRecordId` is deliberately left out. It says this phone
     * exported the activity to its Health Connect; carried to another phone it
     * would claim an export that never happened there, and the export button
     * would never appear. `activeCalories` (never set by this app) and a point's
     * `verticalAccuracyMeters` (only used for that export) are not in the format.
     */
    internal fun outdoorForBackup(a: OutdoorActivity): JSONObject = JSONObject()
        .put("id", a.id)
        .put("activityType", a.activityType.name)
        .put("startedAtEpochMs", a.startedAtEpochMs)
        .put("endedAtEpochMs", a.endedAtEpochMs)
        .put("distanceMeters", a.distanceMeters)
        .put("elevationGainMeters", a.elevationGainMeters)
        .put("routePoints", JSONArray().also { array ->
            a.routePoints.forEach { p ->
                array.put(JSONObject()
                    .put("latitude", p.latitude)
                    .put("longitude", p.longitude)
                    .put("altitudeMeters", p.altitudeMeters)
                    .put("recordedAtEpochMs", p.recordedAtEpochMs)
                    .put("horizontalAccuracyMeters", p.horizontalAccuracyMeters))
            }
        })
        // Heart rate: each key omitted when unknown, so a run without one writes the file it
        // always did. Whole bpm and the source's name, nothing graded.
        .apply {
            a.averageBpm?.let { put("averageBpm", it) }
            a.maxBpm?.let { put("maxBpm", it) }
            a.heartRateSource?.let { put("heartRateSource", it) }
        }

    /**
     * An activity from a file, or null for anything that is not a finished
     * activity of a known type -- the rules of LIFT web's
     * `LiftOutdoor.fromBackup`. A recording with no end is never written, even
     * if a file carries one, and an unknown type is skipped rather than guessed
     * as a run.
     *
     * Never carries `healthConnectRecordId`, even from a file that has one: an
     * activity restored here was not exported from this phone.
     *
     * The format allows a null altitude; this app's points always have one, and
     * 0.0 is what its own tracker records before a fix reports altitude.
     */
    internal fun outdoorForRestore(o: JSONObject): OutdoorActivity? {
        val id = when (val raw = o.opt("id")) {
            null, JSONObject.NULL -> return null
            is String -> raw.takeIf { it.isNotEmpty() } ?: return null
            else -> raw.toString()
        }
        val started = finite(o.opt("startedAtEpochMs")) ?: return null
        val ended = finite(o.opt("endedAtEpochMs")) ?: return null
        val type = OutdoorActivityType.entries.firstOrNull { it.name == o.opt("activityType") } ?: return null

        val array = o.optJSONArray("routePoints")
        val points = if (array == null) emptyList() else (0 until array.length()).mapNotNull { i ->
            val p = array.optJSONObject(i) ?: return@mapNotNull null
            val latitude = finite(p.opt("latitude")) ?: return@mapNotNull null
            val longitude = finite(p.opt("longitude")) ?: return@mapNotNull null
            RoutePoint(
                latitude = latitude,
                longitude = longitude,
                altitudeMeters = finite(p.opt("altitudeMeters")) ?: 0.0,
                recordedAtEpochMs = finite(p.opt("recordedAtEpochMs"))?.toLong() ?: started.toLong(),
                horizontalAccuracyMeters = finite(p.opt("horizontalAccuracyMeters")) ?: 0.0,
                verticalAccuracyMeters = 0.0
            )
        }
        return OutdoorActivity(
            id = id,
            activityType = type,
            startedAtEpochMs = started.toLong(),
            endedAtEpochMs = ended.toLong(),
            distanceMeters = finite(o.opt("distanceMeters")) ?: OutdoorActivityMath.totalDistanceMeters(points),
            elevationGainMeters = finite(o.opt("elevationGainMeters"))
                ?: OutdoorActivityMath.elevationGainMeters(points),
            routePoints = points,
            healthConnectRecordId = null,
            // A string, a bool, 141.5 or 1e300 is not a measurement: null, never a throw.
            averageBpm = wholeBpmOrNull(o.opt("averageBpm")),
            maxBpm = wholeBpmOrNull(o.opt("maxBpm")),
            heartRateSource = sourceNameOrNull(o.opt("heartRateSource"))
        )
    }

    private fun finite(value: Any?): Double? =
        (value as? Number)?.toDouble()?.takeIf { it.isFinite() }

    /**
     * Before this app stored `outdoor`, a file's `outdoor` section was kept
     * aside with the other sections it did not read, and written back out
     * untouched. Now that `outdoor` is [STORED], that copy would be filtered out
     * of the next save and lost, so it is moved into the repository instead --
     * under the same restore rules as a file, adding only ids this phone does
     * not have -- and removed from the preserved sections.
     *
     * Done at the start of both [build] and [restore], the only two places the
     * preserved copy is read: before a save so the file carries those
     * activities, and before a restore so a second file's merge sees them. It is
     * a no-op once the copy is gone. Not done at app start, so an update never
     * rewrites a user's stores until they use backups again.
     */
    private fun adoptPreservedOutdoor(context: Context) {
        val preserved = foreignData(context) ?: return
        val section = preserved.optJSONArray("outdoor")
        if (!preserved.has("outdoor")) return
        if (section != null) {
            val incoming = (0 until section.length()).mapNotNull {
                runCatching { section.optJSONObject(it)?.let(::outdoorForRestore) }.getOrNull()
            }
            OutdoorActivityRepository.get(context).restoreMissing(incoming)
        }
        preserved.remove("outdoor")
        prefs(context).edit().apply {
            if (preserved.length() == 0) remove(KEY_FOREIGN_DATA)
            else putString(KEY_FOREIGN_DATA, preserved.toString())
        }.apply()
    }

    /**
     * Remembered barcodes an earlier version preserved as a section it did not store (a restored
     * iPhone backup) become this app's own. Called by [RememberedFoodStore.get], so the first
     * scan finds them, and the held copy is removed, so a forgotten code stays forgotten.
     */
    internal fun adoptPreservedBarcodes(context: Context, store: RememberedFoodStore) {
        val preserved = foreignData(context) ?: return
        if (!preserved.has("rememberedBarcodes")) return
        preserved.optJSONArray("rememberedBarcodes")?.let { store.restore(RememberedBarcodes.fromJson(it)) }
        preserved.remove("rememberedBarcodes")
        prefs(context).edit().apply {
            if (preserved.length() == 0) remove(KEY_FOREIGN_DATA)
            else putString(KEY_FOREIGN_DATA, preserved.toString())
        }.apply()
    }

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences("dcl_backup", Context.MODE_PRIVATE)

    private fun foreignData(context: Context): JSONObject? {
        val raw = prefs(context).getString(KEY_FOREIGN_DATA, null) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()?.takeIf { it.length() > 0 }
    }

    private fun foreignExt(context: Context): JSONObject? {
        val raw = prefs(context).getString(KEY_FOREIGN_EXT, null) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()?.takeIf { it.length() > 0 }
    }

    private const val KEY_FOREIGN_EXT = "foreign_ext"
    private const val KEY_FOREIGN_DATA = "foreign_data"

    /** Sections this app stores and writes from its own data. Anything else in
     *  a file's `data` is preserved. `steps` is deliberately absent: this app
     *  reads steps from Health Connect, so a browser's `steps` is preserved,
     *  not stored. */
    internal val STORED = setOf(
        "food", "workouts", "routines", "goal", "settings", "coach", "profile", "weights", "tape",
        "recipes", "plan", "outdoor", "shoppingItems", "shoppingNotes", "rememberedBarcodes"
    )

    /** Never written and never preserved, by the format: ticks mark one week's
     *  shop, and restoring last month's would show this week's list as bought. */
    internal val NEVER_BACKED_UP = setOf("shopping")
}

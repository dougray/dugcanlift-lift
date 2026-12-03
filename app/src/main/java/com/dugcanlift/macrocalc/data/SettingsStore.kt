package com.dugcanlift.macrocalc.data

import android.content.Context

/**
 * App preferences that aren't the macro goal: the training focus, which decides
 * which set fields the workout UI shows, and the smaller choices beside it.
 */
class SettingsStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("dcl_settings", Context.MODE_PRIVATE)

    init {
        // Every line that prints effort reads this; it follows the stored setting from launch.
        EffortDisplay.scale = EffortDisplay.scaleFor(prefs.getBoolean(EffortDisplay.ENABLED_KEY, false))
    }

    var focus: TrainingFocus
        get() {
            val stored = prefs.getString(KEY_FOCUS, null) ?: return TrainingFocus.BODYBUILDING
            // Falls back rather than crashing if a focus is ever renamed or removed.
            return TrainingFocus.entries.firstOrNull { it.name == stored }
                ?: TrainingFocus.BODYBUILDING
        }
        set(value) {
            prefs.edit().putString(KEY_FOCUS, value.name).apply()
        }

    /** 10,000 is a starting recommendation, not a requirement — editable from the dashboard. */
    var stepGoal: Int
        get() = prefs.getInt(KEY_STEP_GOAL, 10_000)
        set(value) {
            prefs.edit().putInt(KEY_STEP_GOAL, value).apply()
        }

    var servingUnit: ServingUnit
        get() {
            val stored = prefs.getString(KEY_SERVING_UNIT, null) ?: return ServingUnit.GRAMS
            return ServingUnit.entries.firstOrNull { it.name == stored } ?: ServingUnit.GRAMS
        }
        set(value) { prefs.edit().putString(KEY_SERVING_UNIT, value.name).apply() }

    /**
     * How a recipe's weight is shown and typed: the recipe editor's total weight and the Dough
     * tool's piece weight. Stored as "g" or "oz" (Coach's values), grams until someone chooses.
     * Display only: every weight is stored in grams.
     */
    var recipeWeightUnit: RecipeWeightUnit
        get() = RecipeWeightUnit.fromKey(prefs.getString(KEY_RECIPE_WEIGHT_UNIT, null))
        set(value) { prefs.edit().putString(KEY_RECIPE_WEIGHT_UNIT, value.key).apply() }

    /**
     * The shopping list's "Group by aisle" switch: on until someone turns it off. This phone's
     * choice only, never in a backup, the key every Android build uses.
     */
    var shoppingGroupByAisle: Boolean
        get() = prefs.getBoolean(KEY_SHOPPING_GROUP_BY_AISLE, true)
        set(value) { prefs.edit().putBoolean(KEY_SHOPPING_GROUP_BY_AISLE, value).apply() }

    /**
     * Fill my week's meals to fill, the last choice made, in meal order: Breakfast, Lunch and Dinner
     * until someone chooses. On this phone only, never in a backup and not per anything -- the key
     * every build uses. Stored as slot words; none chosen is stored too (and Suggest waits for one).
     */
    var fillWeekSlots: List<Meal>
        get() {
            val stored = prefs.getString(KEY_FILL_WEEK_SLOTS, null) ?: return FillWeekInput.DEFAULT_SLOTS
            val words = stored.split(',').map { it.trim() }.toSet()
            return Meal.entries.filter { FillWeekInput.slotWord(it) in words }
        }
        set(value) {
            val words = Meal.entries.filter { it in value }.joinToString(",") { FillWeekInput.slotWord(it) }
            prefs.edit().putString(KEY_FILL_WEEK_SLOTS, words).apply()
        }

    /**
     * Whether this exercise is logged left and right separately, keyed the way
     * the dictionary is (`name|equipment`).
     *
     * Unset means nobody has answered yet, and only then does the name decide
     * ([PerSideLogging.looksUnilateral]). Once the lifter sets it either way
     * that value is stored and the guess is never consulted again — including
     * when they turn it *off* for something that looks unilateral, which is the
     * case a "the guess unless it was turned on" shortcut gets wrong.
     */
    fun logsPerSide(matchKey: String): Boolean {
        val key = PerSideLogging.prefKey(matchKey)
        if (!prefs.contains(key)) return PerSideLogging.looksUnilateral(PerSideLogging.nameOf(matchKey))
        return prefs.getBoolean(key, false)
    }

    fun setLogsPerSide(matchKey: String, value: Boolean) {
        prefs.edit().putBoolean(PerSideLogging.prefKey(matchKey), value).apply()
    }

    /**
     * Road Food's recently opened chains, most recent first, as chain ids
     * ([RoadFood.remember] keeps the list). A convenience about one screen, not
     * a record, so it stays on this phone and is not in the backup -- LIFT
     * web's `lift.roadRecent` follows the same rule.
     */
    var roadFoodRecent: List<String>
        get() = prefs.getString(KEY_ROAD_RECENT, null)
            ?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(value) { prefs.edit().putString(KEY_ROAD_RECENT, value.joinToString("\n")).apply() }

    /**
     * The allergens Road Food hides items for, shared by every place
     * ([RoadFoodAllergens]). Avoiding nothing removes the key, as LIFT
     * iPhone's `roadFoodAvoid` does. A preference about one screen, so on this
     * phone only, like [roadFoodRecent].
     */
    var roadFoodAvoid: Set<String>
        get() = RoadFoodAllergens.decode(prefs.getString(KEY_ROAD_AVOID, null))
        set(value) {
            val stored = RoadFoodAllergens.encode(value)
            prefs.edit().apply {
                if (stored == null) remove(KEY_ROAD_AVOID) else putString(KEY_ROAD_AVOID, stored)
            }.apply()
        }

    /**
     * The road picks a coach's plan brought, or null when no plan has brought
     * any (and after "Clear these picks").
     *
     * Replaced whole by the next plan that carries some, never merged: a link
     * carrying picks is the coach's current answer (see [RoadPicks]). On this
     * phone only, like [roadFoodRecent] and for the same reason -- LIFT web
     * keeps `lift.roadPicks` out of its backup's `STORED` list too, and a coach
     * re-sending is how they come back.
     */
    var roadPicks: RoadPicks?
        get() = RoadPicks.fromJson(prefs.getString(KEY_ROAD_PICKS, null))
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(KEY_ROAD_PICKS) else putString(KEY_ROAD_PICKS, value.toJson())
            }.apply()
        }

    /**
     * Every gym and the current one ([Gyms]). The first read builds "My gym" from the old
     * equipment and plate keys and stores it; from then on those keys are left in place and no
     * longer read. On this phone only, like [roadFoodRecent]: not in the backup file.
     */
    var gyms: Gyms
        get() {
            val raw = prefs.getString(Gyms.STORAGE_KEY, null)
            val gyms = Gyms.fromJson(raw, MyEquipment.load(prefs), PlateSetup.fromJson(prefs.getString(KEY_PLATE_SETUP, null)))
            if (raw == null) prefs.edit().putString(Gyms.STORAGE_KEY, gyms.toJson()).apply()
            return gyms
        }
        set(value) { prefs.edit().putString(Gyms.STORAGE_KEY, value.toJson()).apply() }

    /** The current gym ([Gyms.currentGym]). */
    val currentGym: Gym get() = gyms.currentGym

    /**
     * The equipment the **current gym** does **not** have, as [MyEquipment] spells it. Empty means
     * everything is owned, so an untouched phone hides nothing.
     */
    var equipmentNotOwned: Set<String>
        get() = currentGym.notOwned
        set(value) { gyms = gyms.updateCurrent { it.copy(notOwned = value.toSet()) } }

    /** Whether Train offers a warm-up ramp above an exercise's sets ([WarmupSuggestion]). On unless turned off. */
    var suggestsWarmups: Boolean
        get() = prefs.getBoolean(WarmupSuggestion.ENABLED_KEY, true)
        set(value) { prefs.edit().putBoolean(WarmupSuggestion.ENABLED_KEY, value).apply() }

    /** Whether Train suggests a lighter week ([LighterWeek]). On unless turned off. */
    var suggestsLighterWeek: Boolean
        get() = prefs.getBoolean(LighterWeek.ENABLED_KEY, true)
        set(value) { prefs.edit().putBoolean(LighterWeek.ENABLED_KEY, value).apply() }

    /** The lighter weeks taken, the last eight, and the snooze ([LighterWeek.State]). On this phone only. */
    var lighterWeeks: LighterWeek.State
        get() = LighterWeek.State.fromJson(prefs.getString(LighterWeek.STATE_KEY, null))
        set(value) { prefs.edit().putString(LighterWeek.STATE_KEY, value.toJson()).apply() }

    /** The Add Exercise picker's order ([ExerciseSort]): Recent until someone chooses. */
    var exerciseSort: ExerciseSort.Order
        get() = ExerciseSort.Order.fromKey(prefs.getString(ExerciseSort.STORAGE_KEY, null))
        set(value) { prefs.edit().putString(ExerciseSort.STORAGE_KEY, value.key).apply() }

    /**
     * "Show effort as RIR": off by default. Display only -- every set still stores, backs up and
     * sends RPE ([com.dugcanlift.kit.Effort]). Writing it also sets [EffortDisplay.scale], which every
     * line that prints effort reads.
     */
    var showsEffortAsRir: Boolean
        get() = prefs.getBoolean(EffortDisplay.ENABLED_KEY, false)
        set(value) {
            prefs.edit().putBoolean(EffortDisplay.ENABLED_KEY, value).apply()
            EffortDisplay.scale = EffortDisplay.scaleFor(value)
        }

    /** Ready-made's "Days a week", 2 to 6, 3 until someone chooses ([StarterSplitChoice]). */
    var splitDays: Int
        get() = prefs.getInt(StarterSplitChoice.DAYS_KEY, StarterSplitChoice.DEFAULT_DAYS).coerceIn(StarterSplitChoice.DAY_CHOICES.first(), StarterSplitChoice.DAY_CHOICES.last())
        set(value) { prefs.edit().putInt(StarterSplitChoice.DAYS_KEY, value).apply() }

    /** Whether Train suggests the next weight ([ProgressionRule]). On unless turned off. */
    var suggestsNextWeight: Boolean
        get() = prefs.getBoolean(ProgressionRule.ENABLED_KEY, true)
        set(value) { prefs.edit().putBoolean(ProgressionRule.ENABLED_KEY, value).apply() }

    /**
     * The body weight goal, drawn as a dashed line on Home's Body weight card ([BodyWeightTrend]).
     * Pounds, like every weight here; null -- and no key at all -- is no goal. On this phone only,
     * as LIFT iPhone keeps `bodyWeightGoalKg`: not in the backup file, and never sent to a coach.
     */
    var bodyWeightGoalLb: Double?
        get() = prefs.getString(KEY_BODY_WEIGHT_GOAL, null)?.toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
        set(value) {
            prefs.edit().apply {
                if (value == null || !value.isFinite() || value <= 0) remove(KEY_BODY_WEIGHT_GOAL)
                else putString(KEY_BODY_WEIGHT_GOAL, value.toString())
            }.apply()
        }

    /**
     * "Rest between sets" as stored, or null when nobody has moved the stepper. Read the rest to
     * start through [restSeconds], never this: never set is the default, not zero.
     */
    var restBetweenSetsStored: Int?
        get() = if (prefs.contains(RestBetweenSets.KEY)) prefs.getInt(RestBetweenSets.KEY, 0) else null
        set(value) {
            prefs.edit().apply {
                if (value == null) remove(RestBetweenSets.KEY) else putInt(RestBetweenSets.KEY, value)
            }.apply()
        }

    /** The rest a tick starts, in seconds, or null for none ([RestBetweenSets.resolved]). */
    val restSeconds: Int? get() = RestBetweenSets.resolved(restBetweenSetsStored)

    /** Whether a live session keeps the screen on ([LiveSessionScreen]). On unless turned off. */
    var keepsScreenOn: Boolean
        get() = prefs.getBoolean(LiveSessionScreen.ENABLED_KEY, LiveSessionScreen.DEFAULT_ENABLED)
        set(value) { prefs.edit().putBoolean(LiveSessionScreen.ENABLED_KEY, value).apply() }

    /**
     * The **current gym's** plates and what each bar weighs, for the plate line under a set's weight
     * ([PlateMath]). Pounds. Never an empty rack. On this phone only: not in the backup file, as the
     * iPhone's is not.
     */
    var plateSetup: PlateSetup
        get() = currentGym.plates
        set(value) { gyms = gyms.updateCurrent { it.copy(plates = value) } }

    /**
     * Where a run's heart rate comes from ([HeartRateSourcePicker]). Unset is automatic, which
     * only ever picks a device the person added. On this phone only: not in the backup file.
     */
    var heartRateSetting: HeartRateSetting
        get() = HeartRateSetting.fromStored(runCatching { prefs.getString(KEY_HEART_RATE_SETTING, null) }.getOrNull())
        set(value) { prefs.edit().putString(KEY_HEART_RATE_SETTING, value.toStored()).apply() }

    /**
     * The heart rate devices the person added, in the order added (automatic takes the first in
     * range). Stored as one JSON array of `{id, name}`; an unreadable value is no devices. On this
     * phone only: a Bluetooth address means nothing on another one.
     */
    var heartRateDevices: List<AddedHeartRateDevice>
        get() = runCatching {
            val array = org.json.JSONArray(prefs.getString(KEY_HEART_RATE_DEVICES, null) ?: return@runCatching emptyList())
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                val id = (o.opt("id") as? String)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                AddedHeartRateDevice(id, (o.opt("name") as? String) ?: "")
            }.distinctBy { it.id }   // the setter's rule, for a list it did not write
        }.getOrDefault(emptyList())
        set(value) {
            prefs.edit().apply {
                // One entry per id, the first kept in the order added: the picker takes the first
                // match, so a repeated id must not shadow or reorder anything.
                val unique = value.distinctBy { it.id }.filter { it.id.isNotEmpty() }
                if (unique.isEmpty()) remove(KEY_HEART_RATE_DEVICES)
                else putString(KEY_HEART_RATE_DEVICES, org.json.JSONArray().apply {
                    unique.forEach { put(org.json.JSONObject().put("id", it.id).put("name", it.name)) }
                }.toString())
            }.apply()
        }

    companion object {
        private const val KEY_HEART_RATE_SETTING = "heart_rate_setting"
        private const val KEY_HEART_RATE_DEVICES = "heart_rate_devices"
        private const val KEY_PLATE_SETUP = "plate_setup_pounds"
        private const val KEY_ROAD_RECENT = "road_food_recent"
        private const val KEY_ROAD_PICKS = "road_food_picks"
        private const val KEY_ROAD_AVOID = "road_food_avoid"
        private const val KEY_FOCUS = "training_focus"
        private const val KEY_STEP_GOAL = "step_goal"
        private const val KEY_SERVING_UNIT = "serving_unit"
        private const val KEY_RECIPE_WEIGHT_UNIT = "recipeWeightUnit"
        private const val KEY_SHOPPING_GROUP_BY_AISLE = "shoppingGroupByAisle"
        private const val KEY_FILL_WEEK_SLOTS = "fillWeekSlots"
        private const val KEY_BODY_WEIGHT_GOAL = "body_weight_goal_lb"

        @Volatile
        private var instance: SettingsStore? = null

        fun get(context: Context): SettingsStore =
            instance ?: synchronized(this) {
                instance ?: SettingsStore(context).also { instance = it }
            }
    }
}

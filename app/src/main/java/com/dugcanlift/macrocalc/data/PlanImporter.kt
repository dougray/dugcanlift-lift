package com.dugcanlift.macrocalc.data

import android.content.Context
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.kit.PlanPayload
import com.dugcanlift.kit.PlanRecipe
import com.dugcanlift.kit.RecipeNutrition
import com.dugcanlift.kit.PlanSet
import com.dugcanlift.kit.PlanWorkoutExercise
import com.dugcanlift.kit.ShareSide
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import androidx.annotation.PluralsRes
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

sealed class PlanImportResult {
    data class Imported(
        val recipeCount: Int,
        val mealCount: Int,
        val routineCount: Int,
        val sessionCount: Int,
        /** How many road picks the plan carried. 0 when it carried none, which
         *  leaves whatever was already stored exactly as it was. */
        val roadPickCount: Int = 0
    ) : PlanImportResult()
    object AlreadyImported : PlanImportResult()
}

object PlanImporter {

    fun summarize(payload: PlanPayload): String {
        val parts = mutableListOf<String>()
        if (payload.recipes.isNotEmpty()) parts += pluralize(payload.recipes.size, R.plurals.import_recipes)
        if (payload.meals.isNotEmpty()) parts += pluralize(payload.meals.size, R.plurals.import_meals)
        if (payload.workouts.isNotEmpty()) {
            val dayCount = payload.sessions.map { it.date }.distinct().size
            parts += if (dayCount > 0)
                L10n.s(R.string.import_scheduled_across, pluralize(payload.workouts.size, R.plurals.import_workouts), pluralize(dayCount, R.plurals.import_days))
            else
                pluralize(payload.workouts.size, R.plurals.import_workouts)
        } else if (payload.sessions.isNotEmpty()) {
            // Defensive: sessions with no workout templates shouldn't be silently dropped either.
            val dayCount = payload.sessions.map { it.date }.distinct().size
            parts += L10n.s(R.string.import_sessions_across, pluralize(dayCount, R.plurals.import_days))
        }
        // Named like the other halves, so a plan that is only picks is not a
        // dialog saying "Nothing to import" over a link that holds six.
        RoadPicks.fromPlan(payload.rawJson)?.let { parts += pluralize(it.ids.size, R.plurals.import_road_picks) }
        return if (parts.isEmpty()) L10n.s(R.string.import_nothing) else parts.joinToString(", ")
    }

    private fun pluralize(count: Int, @PluralsRes id: Int): String = L10n.p(id, count, count)

    /** A validated (recipeIndex-resolved) meal, ready to write with no further I/O or lookups. */
    private data class ValidMeal(val recipe: Recipe, val date: String, val meal: Meal, val servings: Double)

    /** A validated (workoutIndex-resolved) session, ready to write with no further I/O or lookups. */
    private data class ValidSession(val routine: Routine, val workoutName: String, val date: String)

    suspend fun accept(payload: PlanPayload, context: Context): PlanImportResult {
        val hash = sha256(payload.rawJson)
        val importedStore = ImportedPlanStore.get(context)
        if (importedStore.contains(hash)) return PlanImportResult.AlreadyImported

        // --- Pass 1: build and validate everything in memory. No repository writes here —
        // if anything throws, nothing has been persisted yet ("no partial accept"). ---

        val recipes = payload.recipes.map { pr ->
            Recipe(
                name = pr.name,
                servings = pr.servings,
                ingredients = pr.ingredients.map { IngredientParser.parse(it) },
                steps = pr.steps,
                nutritionPerServing = withDetails(pr)
            )
        }

        val validMeals = payload.meals.mapNotNull { pm ->
            payload.recipes.getOrNull(pm.recipeIndex) ?: return@mapNotNull null
            val savedRecipe = recipes.getOrNull(pm.recipeIndex) ?: return@mapNotNull null
            ValidMeal(
                recipe = savedRecipe,
                date = pm.date,
                meal = mealSlotToMeal(pm.mealSlot),
                servings = pm.servings
            )
        }

        val routines = routinesOf(payload)

        val validSessions = payload.sessions.mapNotNull { ps ->
            val workout = payload.workouts.getOrNull(ps.workoutIndex) ?: return@mapNotNull null
            val routine = routines.getOrNull(ps.workoutIndex) ?: return@mapNotNull null
            ValidSession(routine = routine, workoutName = workout.name, date = ps.date)
        }

        // --- Pass 2: everything above built successfully — now write it all. ---

        val recipeRepo = RecipeRepository.get(context)
        val routineRepo = RoutineRepository.get(context)
        val sessionRepo = ScheduledSessionRepository.get(context)

        val coach = coachName(payload.rawJson)
        recipes.forEach { recipeRepo.addRecipe(it) }
        // Marked as the coach's, so the week card can show what they booked and leave the lifter's
        // own planned meals alone -- and so `sentBy` can sign a week that booked only food.
        validMeals.forEach { vm ->
            recipeRepo.plan(
                recipe = vm.recipe, date = vm.date, meal = vm.meal, servings = vm.servings,
                fromCoach = true, coachName = coach
            )
        }
        routines.forEach { routineRepo.save(it) }
        // An each-side exercise turns on "Left and right separately" for that
        // lift when the plan is accepted, if it is not on already. The lifter
        // can turn it back off; that choice is theirs from then on. A set that
        // only names a side changes nothing here: the session offers L and R
        // for it without touching the preference.
        val settings = SettingsStore.get(context)
        routines.flatMap { it.exercises }.filter { it.eachSide }.forEach {
            settings.setLogsPerSide(LoggedExercise(name = it.name, equipment = it.equipment).matchKey, true)
        }
        validSessions.forEach { vs ->
            sessionRepo.add(ScheduledSession(
                routineId = vs.routine.id,
                routineName = vs.workoutName,
                date = vs.date,
                fromCoach = coach
            ))
        }
        // `rf`: what the coach is happy with on the road, replacing whatever
        // was stored, whole. A plan with no `rf` -- every older Coach, every
        // "here is a recipe" send -- says nothing about picks rather than
        // retracting them, so nothing is written for one. Nothing is checked
        // against road-food.json here either: an id this build does not have is
        // skipped where the list is drawn, so a file that gains the item back
        // shows the pick again rather than having thrown it away on arrival.
        // See RoadPicks and coach/PLAN-FORMAT.md "Road picks".
        val picks = RoadPicks.fromPlan(payload.rawJson)
        if (picks != null) settings.roadPicks = picks
        importedStore.add(hash)

        return PlanImportResult.Imported(
            recipeCount = recipes.size,
            mealCount = validMeals.size,
            routineCount = routines.size,
            sessionCount = validSessions.size,
            roadPickCount = picks?.ids?.size ?: 0
        )
    }

    /**
     * The recipe's macros with the plan's `ux` -- saturated fat, sugar and
     * sodium per serving -- on them. The kit already folds `ux` in when `u`
     * came too; this keeps any value it did not. A plan that sent `ux` with no
     * `u` has nowhere to put it: a recipe's nutrition cannot exist without
     * calories, and inventing zeros for them would log a zero-calorie meal.
     */
    internal fun withDetails(pr: PlanRecipe): RecipeNutrition? {
        val nutrition = pr.nutritionPerServing ?: return null
        val ux = pr.nutrientDetailsPerServing ?: return nutrition
        return nutrition.copy(
            saturatedFatG = nutrition.saturatedFatG ?: ux.saturatedFatG,
            sugarG = nutrition.sugarG ?: ux.sugarG,
            sodiumMg = nutrition.sodiumMg ?: ux.sodiumMg
        )
    }

    /**
     * The coach's own name, as PLAN-FORMAT's head key `n` gave it, or null when the plan carried
     * none.
     *
     * Read from the raw JSON rather than from [PlanPayload.coachName], which is **not** the wire's
     * `n`: the pinned kit decodes it as `optString("n", "Your coach")`, so a plan that named nobody
     * and a plan sent by a coach called "Your coach" arrive indistinguishable, and storing the
     * placeholder would sign a week "From Your coach" in somebody else's capital letters. `rf` is
     * read off `rawJson` in the same way, for the same kind of reason.
     *
     * Free text from another app, so it is trimmed, its runs of whitespace collapsed to single
     * spaces — the one thing a browser does for nothing and Compose does not, and web is what this
     * has to read like — and blank is nobody. It is never parsed, never matched against anything and
     * never anything but a string on screen.
     */
    internal fun coachName(rawJson: String): String? = runCatching {
        (org.json.JSONObject(rawJson).opt("n") as? String)?.replace(WHITESPACE, " ")?.trim()
            ?.ifBlank { null }
    }.getOrNull()

    private val WHITESPACE = Regex("\\s+")

    private fun mealSlotToMeal(slot: Int): Meal = when (slot) {
        0 -> Meal.BREAKFAST
        1 -> Meal.LUNCH
        3 -> Meal.SNACK
        else -> Meal.DINNER
    }

    /**
     * The plan's workouts as routines, with their set types on them.
     *
     * `g` and flags bits 3-4 are read off the plan's own JSON ([SetTypes.planTypes]): the pinned kit
     * decodes neither. A workout whose raw shape does not line up with what the kit decoded -- which
     * the shared walk should make impossible -- takes no set types at all rather than putting a
     * group or a kind on the wrong exercise. A plan without set types builds exactly what it did.
     */
    internal fun routinesOf(payload: PlanPayload): List<Routine> {
        val types = SetTypes.planTypes(payload.rawJson)
        return payload.workouts.mapIndexed { wi, pw ->
            val t = types.getOrNull(wi)?.takeIf { typed ->
                typed.groups.size == pw.exercises.size &&
                    typed.kinds.indices.all { typed.kinds[it].size == pw.exercises[it].sets.size }
            }
            Routine(
                name = pw.name,
                exercises = pw.exercises.mapIndexed { ei, pe ->
                    toRoutineExercise(pe, group = t?.groups?.get(ei), kinds = t?.kinds?.get(ei).orEmpty())
                }
            )
        }
    }

    /**
     * One prescribed exercise, kept as the coach wrote it.
     *
     * The coach's sets go on [RoutineExercise.prescribed], one by one, whenever
     * [RoutineExercise]'s flattened targets cannot say what they say — a ramp,
     * a set whose weight was left to the lifter, each side, a set naming one.
     * PLAN-FORMAT lists sets individually for that reason, and [Prescription]
     * is the rule.
     *
     * The targets are still filled in, for the readers that have only ever had
     * them (a routine saved from a workout, a starter split, a file an older
     * build wrote) and so a prescription they can say in full stores exactly
     * what it always did. Where they do reduce a ramp, they take the most
     * common value of each field — not [WorkoutSession.toRoutine]'s
     * `maxOrNull()` for weight — because this is a *prescription*, not a record
     * of a workout performed: what the coach literally wrote as a set beats a
     * weight/rep combination synthesised from the extremes.
     */
    private fun toRoutineExercise(pe: PlanWorkoutExercise, group: Int?, kinds: List<SetKind?>): RoutineExercise {
        fun <T> mostCommon(values: List<T?>): T? =
            values.filterNotNull().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key

        return RoutineExercise(
            name = pe.name,
            equipment = pe.equipment,
            note = pe.note,
            targetSets = pe.sets.size.coerceAtLeast(1),
            targetReps = mostCommon(pe.sets.map { it.reps }),
            targetWeightLb = mostCommon(pe.sets.map { it.weightLb }),
            targetRpe = mostCommon(pe.sets.map { it.rpe }),
            targetDurationSec = mostCommon(pe.sets.map { it.durationSec }),
            targetDistanceMeters = mostCommon(pe.sets.map { it.distanceMeters }),
            // The targets above cannot say 60/60/70, "you pick the weight",
            // "each side" or "plus one on the left", so a prescription that
            // says any of those is kept set by set as well. One they say in
            // full is exactly what it was. A drop or rest-pause set differs from the straight
            // first set before it, so a prescription with a kind in it is always kept set by set.
            prescribed = pe.sets.mapIndexed { i, set -> toPrescribedSet(set, kinds.getOrNull(i)) }
                .takeIf { Prescription.needsSetBySet(it, pe.eachSide) },
            eachSide = pe.eachSide,
            group = group
        )
    }

    private fun toPrescribedSet(set: PlanSet, kind: SetKind?) = PrescribedSet(
        weightLb = set.weightLb,
        reps = set.reps,
        rpe = set.rpe,
        durationSec = set.durationSec,
        distanceMeters = set.distanceMeters,
        side = when (set.side) {
            ShareSide.LEFT -> SetSide.LEFT
            ShareSide.RIGHT -> SetSide.RIGHT
            null -> null
        },
        kind = kind
    )

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

class ImportedPlanStore private constructor(context: Context) {
    private val file = File(context.applicationContext.filesDir, "imported_plans.json")

    suspend fun contains(hash: String): Boolean = withContext(Dispatchers.IO) {
        read().contains(hash)
    }

    suspend fun add(hash: String) = withContext(Dispatchers.IO) {
        val updated = read() + hash
        write(updated)
    }

    @Synchronized
    private fun write(hashes: Set<String>) {
        val temp = File(file.parentFile, "imported_plans.json.tmp")
        temp.writeText(org.json.JSONArray(hashes.toList()).toString())
        temp.renameTo(file)
    }

    private fun read(): Set<String> {
        if (!file.exists()) return emptySet()
        return try {
            val array = org.json.JSONArray(file.readText())
            (0 until array.length()).map { array.getString(it) }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    companion object {
        @Volatile private var instance: ImportedPlanStore? = null
        fun get(context: Context): ImportedPlanStore =
            instance ?: synchronized(this) { instance ?: ImportedPlanStore(context).also { instance = it } }
    }
}

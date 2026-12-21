package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.WarmupRamp
import com.dugcanlift.macrocalc.KitWords
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The warm-up line on an exercise card, under the next weight:
 * `Warmups for 225 lb: 45 x 10 · 90 x 5 · 135 x 3 · 180 x 2` with **Add**. LIFT superproject spec
 * `2026-12-02-train-from-alpha-progression-design.md`, item 21; the ramp and its words are the kit's
 * [WarmupRamp], checked against `warmup-cases.json`. This says only which weight it ramps to, what
 * the current gym can load, and when the line is shown.
 *
 * Shown when "Suggest warmups" is on and the exercise has a working weight and no warm-up yet. Not
 * for a bodyweight lift, a lift logged a side at a time, or an empty ramp. Shown on a coach's
 * routine too: a warm-up is not prescribed, and PLAN-FORMAT never sends one. Nothing on the watch.
 */
object WarmupSuggestion {
    const val ENABLED_KEY = "suggests_warmups"

    data class Line(val working: Double, val steps: List<WarmupRamp.Step>, val text: String)

    /** W: the heaviest weight among the exercise's straight, two-sided working sets. */
    fun working(exercise: LoggedExercise): Double? =
        exercise.sets.filter { !it.isWarmup && it.kind == null && it.side == null }
            .mapNotNull { it.weightLb }.filter { it.isFinite() && it > 0 }.maxOrNull()

    fun line(enabled: Boolean, perSide: Boolean, exercise: LoggedExercise, gym: Gym): Line? {
        if (!enabled || perSide || exercise.hasPerSideSets) return null
        if (exercise.sets.any { it.isWarmup }) return null
        if (MyEquipment.normalised(exercise.equipment) in BODYWEIGHT) return null
        val w = working(exercise) ?: return null
        val bar = BarKind.of(exercise.name, exercise.equipment)
        val steps = WarmupRamp.sets(
            working = w,
            barWeight = bar?.let { gym.plates.barWeight(it) },
            roundDown = { Gyms.roundDown(it, bar, exercise.equipment, gym) }
        )
        val text = WarmupRamp.line(steps, w, "lb", KitWords.warmup) ?: return null
        return Line(w, steps, text)
    }

    /**
     * The exercise with the ramp's sets inserted before its first working set, flagged warm-up and
     * not ticked done (fresh ids, so no tick names them). The line then goes, because a warm-up is
     * logged.
     */
    fun add(exercise: LoggedExercise, line: Line): LoggedExercise {
        val warmups = line.steps.map { WorkoutSet(weightLb = it.weight, reps = it.reps, isWarmup = true) }
        val first = exercise.sets.indexOfFirst { !it.isWarmup }.let { if (it < 0) exercise.sets.size else it }
        return exercise.copy(sets = exercise.sets.take(first) + warmups + exercise.sets.drop(first))
    }

    /** Equipment spellings that mean the lifter's own body: no load to ramp. */
    private val BODYWEIGHT = setOf("body only", "bodyweight", "body weight")

    val SETTINGS_FOOTER: String get() = L10n.s(R.string.warmup_footer)
}

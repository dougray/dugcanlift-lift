package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.PersonalBests
import com.dugcanlift.macrocalc.KitWords
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The `New bests` card on a day's training, under its last session. LIFT superproject spec
 * `2026-12-02-train-from-alpha-progression-design.md`, item 24; the records and their words are the
 * kit's [PersonalBests], checked against `personal-bests-cases.json`. This says only what LIFT
 * hands it.
 *
 * - A lift is name, equipment **and side** ([sideKey]): a left-arm row and a right-arm row are two
 *   lifts here as everywhere else, titled "… · Left" / "… · Right".
 * - Today is every session on the day, pooled; "earlier" is each day before it, each pooled.
 * - Every set is handed over, warm-ups flagged: the kit leaves them out, and a set with fewer than
 *   one rep. A set with reps and no weight is a bodyweight set (weight 0); a timed or distance set
 *   has no reps and is not read.
 *
 * Worked out when shown and never stored, so editing a set or an earlier day changes it. No badge,
 * no sound, no count of records, no streak, nothing sent.
 */
object NewBests {
    val TITLE: String get() = L10n.s(R.string.newbests_title)

    fun results(day: String, sessions: List<WorkoutSession>): List<PersonalBests.Result> {
        val today = sessions.filter { it.date == day }.sortedBy { it.startedAt }
        if (today.isEmpty()) return emptyList()
        val earlier = sessions.filter { it.date < day }.groupBy { it.date }

        // Each lift once, in the day's exercise order, its sides apart.
        val order = LinkedHashMap<String, Pair<String, MutableList<WorkoutSet>>>()
        today.flatMap { it.exercises }.forEach { exercise ->
            exercise.sets.forEach { set ->
                val key = sideKey(exercise.matchKey, set.side)
                val title = exercise.displayName + (set.side?.let { " · ${it.label}" } ?: "")
                order.getOrPut(key) { title to ArrayList() }.second += set
            }
        }
        val lifts = order.map { (key, entry) ->
            PersonalBests.Lift(
                title = entry.first,
                today = entry.second.mapNotNull(::logged),
                earlierDays = earlier.entries.sortedBy { it.key }.mapNotNull { (_, list) ->
                    list.flatMap { it.exercises }.flatMap { e -> e.sets.filter { sideKey(e.matchKey, it.side) == key } }
                        .takeIf { it.isNotEmpty() }?.mapNotNull(::logged)
                }
            )
        }
        return PersonalBests.results(lifts, "lb", KitWords.personalBests)
    }

    private fun logged(set: WorkoutSet): PersonalBests.LoggedSet? {
        val reps = set.reps ?: return null
        return PersonalBests.LoggedSet(set.weightLb ?: 0.0, reps, set.isWarmup)
    }
}

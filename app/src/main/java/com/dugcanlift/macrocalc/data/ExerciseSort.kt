package com.dugcanlift.macrocalc.data

import java.util.Locale
import androidx.annotation.StringRes
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The Add Exercise picker's `Sort`: `Recent` (the default) · `Most done` · `A to Z`, stored per
 * device. LIFT superproject spec `2026-12-02-train-from-alpha-progression-design.md`, item 26.
 *
 * - A lift's identity is `name|equipment`, trimmed and lowercased ([LoggedExercise.matchKey]), in
 *   every build.
 * - Recent: the newest day logged first. Most done: the most distinct days logged, ties by recent.
 *   Both put lifts never done after, in library order. A to Z: by name, case ignored, then equipment.
 * - It applies to search results too, before the 40-row cap.
 */
object ExerciseSort {
    const val STORAGE_KEY = "exercise_sort"
    val LABEL: String get() = L10n.s(R.string.sort_label)

    enum class Order(val key: String, @StringRes private val labelRes: Int) {
        RECENT("recent", R.string.sort_recent),
        MOST_DONE("mostDone", R.string.sort_most_done),
        A_TO_Z("aToZ", R.string.sort_a_to_z);

        val label: String get() = L10n.s(labelRes)

        companion object {
            fun fromKey(key: String?): Order = entries.firstOrNull { it.key == key } ?: RECENT
        }
    }

    /** Per identity: the newest day it was logged, and on how many distinct days. */
    data class History(val lastDay: Map<String, String>, val days: Map<String, Int>)

    /** A lift is logged on a day when an exercise of it there holds a set. */
    fun history(sessions: List<WorkoutSession>): History {
        val dates = HashMap<String, MutableSet<String>>()
        sessions.forEach { session ->
            session.exercises.forEach { e ->
                if (e.name.isNotBlank() && e.sets.isNotEmpty()) dates.getOrPut(e.matchKey) { HashSet() } += session.date
            }
        }
        return History(dates.mapValues { it.value.max() }, dates.mapValues { it.value.size })
    }

    fun key(name: String, equipment: String): String = "${name.trim()}|${equipment.trim()}".lowercase(Locale.US)

    /** [items] in [order]. Stable: a tie keeps the order it came in, which is the library's. */
    fun <T> sorted(items: List<T>, order: Order, history: History, name: (T) -> String, equipment: (T) -> String): List<T> {
        fun k(item: T) = key(name(item), equipment(item))
        return when (order) {
            Order.A_TO_Z -> items.sortedWith(
                compareBy<T>({ name(it).trim().lowercase(Locale.ROOT) }, { equipment(it).trim().lowercase(Locale.ROOT) })
            )
            Order.RECENT -> {
                val (done, never) = items.partition { history.lastDay.containsKey(k(it)) }
                done.sortedByDescending { history.lastDay.getValue(k(it)) } + never
            }
            Order.MOST_DONE -> {
                val (done, never) = items.partition { history.days.containsKey(k(it)) }
                done.sortedWith(compareByDescending<T> { history.days.getValue(k(it)) }
                    .thenByDescending { history.lastDay.getValue(k(it)) }) + never
            }
        }
    }
}

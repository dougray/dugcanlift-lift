package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.CopyName
import java.util.Locale
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The routine editor and the plan editor (Arrange), as rules with no view in them. LIFT superproject
 * spec `2026-12-02-train-from-alpha-progression-design.md`, item 28: a plan is a folder (a rotation)
 * and a day is a routine in it.
 *
 * - **Edit** renames a routine, adds and removes exercises, and sets each exercise's targets
 *   (`targetSets`, `targetReps`, `targetWeightLb`, `targetRpe`, time and distance). Blank stays blank,
 *   never 0. Set types and each side keep their own controls.
 * - **Arrange** moves an exercise up, down or to another routine of the folder. A moved exercise
 *   leaves its superset, and both routines are regrouped ([SetTypes.runs]) so no group of one is
 *   left; its set kinds go with it, since they are its own fields here.
 * - **Copy a routine in** copies a routine from another folder into this one with [duplicated]
 *   (new ids for it and every exercise; sides and kinds are fields on the exercises, so nothing
 *   needs re-keying on this build), named the same when that name is free in the folder and by
 *   [CopyName.next] when it is not. The copy is the lifter's own.
 * - **Never a routine a coach booked**: no Edit, and Arrange shows it marked `From your coach` and
 *   moves nothing into or out of it. It can still be copied.
 */
object RoutineEditing {
    val FROM_YOUR_COACH: String get() = L10n.s(R.string.planlog_sent_by)
    val ARRANGE: String get() = L10n.s(R.string.routines_arrange)
    val COPY_IN: String get() = L10n.s(R.string.routines_copy_in)
    val EDIT: String get() = L10n.s(R.string.common_edit)
    val DONE: String get() = L10n.s(R.string.common_done)

    /** A routine any booking names: the coach's numbers, so not edited or rearranged here. */
    fun isCoachBooked(routine: Routine, bookings: List<ScheduledSession>): Boolean =
        bookings.any { it.routineId == routine.id }

    /** "Move to Pull". */
    fun moveToLabel(routine: Routine): String = L10n.s(R.string.routines_move_to, routine.name)

    /** The exercises regrouped as stored: renumbered, a group of one removed. */
    private fun Routine.regroupedExercises(list: List<RoutineExercise>): Routine =
        copy(exercises = list.regrouped({ group }) { copy(group = it) })

    fun renamed(routine: Routine, name: String): Routine = routine.copy(name = name.trim().ifEmpty { routine.name })

    fun adding(routine: Routine, name: String, equipment: String): Routine =
        routine.copy(exercises = routine.exercises + RoutineExercise(name = name.trim(), equipment = equipment.trim()))

    fun removing(routine: Routine, exerciseId: String): Routine =
        routine.regroupedExercises(routine.exercises.filterNot { it.id == exerciseId })

    fun replacing(routine: Routine, exercise: RoutineExercise): Routine =
        routine.copy(exercises = routine.exercises.map { if (it.id == exercise.id) exercise else it })

    /** Exercise [exerciseId] one place up ([by] -1) or down (+1), out of its superset. Unchanged at an end. */
    fun moving(routine: Routine, exerciseId: String, by: Int): Routine {
        val index = routine.exercises.indexOfFirst { it.id == exerciseId }
        val to = index + by
        if (index < 0 || to !in routine.exercises.indices) return routine
        val list = routine.exercises.toMutableList()
        val moved = list.removeAt(index).copy(group = null)
        list.add(to, moved)
        return routine.regroupedExercises(list)
    }

    /**
     * Exercise [exerciseId] from [from] to the end of [to] (or at [at]), out of its superset, both
     * routines regrouped. Null when it is not in [from] or the two are one routine.
     */
    fun movingTo(from: Routine, to: Routine, exerciseId: String, at: Int? = null): Pair<Routine, Routine>? {
        if (from.id == to.id) return null
        val exercise = from.exercises.firstOrNull { it.id == exerciseId } ?: return null
        val list = to.exercises.toMutableList()
        list.add((at ?: list.size).coerceIn(0, list.size), exercise.copy(group = null))
        return from.regroupedExercises(from.exercises.filterNot { it.id == exerciseId }) to to.regroupedExercises(list)
    }

    /** Routines in other folders, which Copy a routine in lists. */
    fun copyable(all: List<Routine>, folder: String): List<Routine> =
        all.filterNot { sameFolder(it.folder, folder) }

    /**
     * [source] copied into [folder]: the same name when no routine there has it, otherwise
     * [CopyName.next] against the folder's names ("Push copy", "Push copy 2").
     */
    fun copyInto(source: Routine, folder: String, all: List<Routine>, now: Long = System.currentTimeMillis()): Routine {
        val names = all.filter { sameFolder(it.folder, folder) }.map { it.name }
        val free = names.none { it.trim().lowercase(Locale.ROOT) == source.name.trim().lowercase(Locale.ROOT) }
        val name = if (free) source.name else CopyName.next(source.name, names)
        return source.duplicated(name, now).copy(folder = folder)
    }

    private fun sameFolder(a: String, b: String) = a.trim().equals(b.trim(), ignoreCase = true)

    /* ---------- the editor's number fields: blank stays blank ---------- */

    /** A typed whole number, or null for blank or junk -- never 0 for a blank. */
    fun wholeOrNull(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it > 0 }

    /** A typed decimal, or null for blank or junk. */
    fun decimalOrNull(text: String): Double? = text.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0 }
}

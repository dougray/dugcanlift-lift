package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Add Exercise picker's Sort (spec item 26): Recent, Most done, A to Z, by name|equipment. */
@RunWith(RobolectricTestRunner::class)
class ExerciseSortTest {

    private fun day(date: String, vararg lifts: Pair<String, String>) = WorkoutSession(
        date = date,
        exercises = lifts.map { (n, e) -> LoggedExercise(name = n, equipment = e, sets = listOf(WorkoutSet(weightLb = 100.0, reps = 5))) }
    )

    private val log = listOf(
        day("2026-11-01", "Squat" to "Barbell", "Lat Pulldown" to "Cable"),
        day("2026-11-03", "Squat" to "Barbell", "Lat Pulldown" to "Machine"),
        day("2026-11-05", "squat " to "barbell", "Curl" to "Dumbbell"),
        day("2026-11-05", "Curl" to "Dumbbell")
    )

    private val library = listOf(
        "Bench" to "Barbell", "Curl" to "Dumbbell", "Lat Pulldown" to "Cable", "Lat Pulldown" to "Machine",
        "Squat" to "Barbell", "Zercher" to "Barbell", "ab wheel" to ""
    )

    private fun sort(order: ExerciseSort.Order) =
        ExerciseSort.sorted(library, order, ExerciseSort.history(log), { it.first }, { it.second })

    @Test fun `recent is newest day first, never-done after in library order`() {
        assertEquals(
            listOf("Curl" to "Dumbbell", "Squat" to "Barbell", "Lat Pulldown" to "Machine", "Lat Pulldown" to "Cable",
                "Bench" to "Barbell", "Zercher" to "Barbell", "ab wheel" to ""),
            sort(ExerciseSort.Order.RECENT)
        )
    }

    @Test fun `most done counts distinct days, ties by recent`() {
        val sorted = sort(ExerciseSort.Order.MOST_DONE)
        assertEquals("Squat" to "Barbell", sorted[0])
        // Curl: one day (two sessions on it) and newest; the pulldowns one day each, older.
        assertEquals(listOf("Curl" to "Dumbbell", "Lat Pulldown" to "Machine", "Lat Pulldown" to "Cable"), sorted.subList(1, 4))
        assertEquals(listOf("Bench" to "Barbell", "Zercher" to "Barbell", "ab wheel" to ""), sorted.drop(4))
    }

    @Test fun `a to z by name, case-insensitive, then equipment`() {
        assertEquals(
            listOf("ab wheel", "Bench", "Curl", "Lat Pulldown|Cable", "Lat Pulldown|Machine", "Squat", "Zercher"),
            sort(ExerciseSort.Order.A_TO_Z).map { if (it.first == "Lat Pulldown") "${it.first}|${it.second}" else it.first }
        )
    }

    @Test fun `identity is trimmed and lowercased`() {
        assertEquals(3, ExerciseSort.history(log).days["squat|barbell"])
        assertEquals(ExerciseSort.Order.RECENT, ExerciseSort.Order.fromKey(null))
        assertEquals(listOf("Recent", "Most done", "A to Z"), ExerciseSort.Order.entries.map { it.label })
    }

    @Test fun `search applies it before the cap`() {
        val lib = (1..60).map { LibraryExercise(name = "Press $it", muscle = "chest", equipment = "barbell", category = "", level = "") }
        val history = ExerciseSort.history(listOf(day("2026-11-01", "Press 60" to "Barbell")))
        val result = searchExerciseLibraryOwned(lib, "press", sort = { ExerciseSort.sorted(it, ExerciseSort.Order.RECENT, history, { e -> e.name }, { e -> e.storedEquipment }) })
        assertEquals("Press 60", result.shown.first().name)
    }
}

package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.kit.DayKey
import com.dugcanlift.kit.PersonalBests
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "New bests" (spec item 24) against the kit's `personal-bests-cases.json`, through
 * [NewBests.results]: each case's lifts become a day's logged exercises and each earlier day a
 * session of its own, so the app's pooling, keying and warm-up flag are what is checked.
 */
@RunWith(RobolectricTestRunner::class)
class NewBestsTest {

    private val day = "2026-12-02"

    private fun sets(a: JSONArray): List<WorkoutSet> = TrainFixtures.objects(a).map { s ->
        WorkoutSet(
            weightLb = s.optDouble("weight").takeIf { !it.isNaN() },
            reps = if (s.has("reps") && !s.isNull("reps")) s.getInt("reps") else null,
            isWarmup = s.optBoolean("warmup", false)
        )
    }

    @Test fun `the fixture is the kit's bytes`() {
        assertTrue(TrainFixtures.checksumMatches("personal-bests-cases.json"))
    }

    @Test fun `every case, through the app's day`() {
        val cases = TrainFixtures.objects(TrainFixtures.json("personal-bests-cases.json").getJSONArray("cases"))
        assertTrue(cases.size >= 8)
        cases.filter { it.getString("unit") == "lb" }.forEach { c ->
            val lifts = TrainFixtures.objects(c.getJSONArray("lifts"))
            val sessions = ArrayList<WorkoutSession>()
            sessions += WorkoutSession(date = day, exercises = lifts.map { LoggedExercise(name = it.getString("title"), sets = sets(it.getJSONArray("today"))) })
            val earliest = lifts.maxOf { it.getJSONArray("earlierDays").length() }
            for (i in 0 until earliest) {
                val date = DayKey.adding(-(earliest - i), day)
                sessions += WorkoutSession(
                    date = date,
                    exercises = lifts.mapNotNull { lift ->
                        val days = lift.getJSONArray("earlierDays")
                        days.optJSONArray(i)?.let { LoggedExercise(name = lift.getString("title"), sets = sets(it)) }
                    }
                )
            }
            val expect = TrainFixtures.objects(c.getJSONArray("expect")).map {
                PersonalBests.Result(it.getString("title"), TrainFixtures.strings(it.getJSONArray("lines")))
            }
            assertEquals(c.getString("id"), expect, NewBests.results(day, sessions))
        }
    }

    private fun bench(vararg sets: WorkoutSet) = LoggedExercise(name = "Bench Press", equipment = "Barbell", sets = sets.toList())

    @Test fun `a warm-up is never a record`() {
        val log = listOf(
            WorkoutSession(date = "2026-12-01", exercises = listOf(bench(WorkoutSet(weightLb = 200.0, reps = 5)))),
            WorkoutSession(date = day, exercises = listOf(bench(WorkoutSet(weightLb = 250.0, reps = 1, isWarmup = true), WorkoutSet(weightLb = 190.0, reps = 5))))
        )
        assertTrue(NewBests.results(day, log).isEmpty())
    }

    @Test fun `the day's sessions are pooled and sides are apart`() {
        val log = listOf(
            WorkoutSession(date = "2026-12-01", exercises = listOf(
                LoggedExercise(name = "Row", equipment = "Dumbbell", sets = listOf(
                    WorkoutSet(weightLb = 50.0, reps = 8, side = SetSide.LEFT), WorkoutSet(weightLb = 50.0, reps = 8, side = SetSide.RIGHT)
                ))
            )),
            WorkoutSession(date = day, startedAt = 1, exercises = listOf(
                LoggedExercise(name = "Row", equipment = "Dumbbell", sets = listOf(WorkoutSet(weightLb = 55.0, reps = 8, side = SetSide.LEFT)))
            )),
            WorkoutSession(date = day, startedAt = 2, exercises = listOf(
                LoggedExercise(name = "Row", equipment = "Dumbbell", sets = listOf(WorkoutSet(weightLb = 50.0, reps = 8, side = SetSide.RIGHT)))
            ))
        )
        val results = NewBests.results(day, log)
        assertEquals(listOf("Row (Dumbbell) · Left"), results.map { it.title })
    }
}

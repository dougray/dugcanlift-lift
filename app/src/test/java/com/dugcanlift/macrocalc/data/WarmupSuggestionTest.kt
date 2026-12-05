package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.kit.WarmupRamp
import com.dugcanlift.macrocalc.data.TrainFixtures.stringOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Warm-ups (spec item 21) against the kit's `warmup-cases.json`, through **this app's** rounding:
 * a bar case is loaded by [PlateMath] from a [PlateSetup] holding the case's plates, a dumbbell case
 * by the gym's dumbbells, a step case by whole 5 lb steps ([Gyms.roundDown]).
 */
@RunWith(RobolectricTestRunner::class)
class WarmupSuggestionTest {

    @Test fun `the fixture is the kit's bytes`() {
        assertTrue(TrainFixtures.checksumMatches("warmup-cases.json"))
    }

    @Test fun `every case this build can load gives the kit's steps and line`() {
        var ran = 0
        TrainFixtures.objects(TrainFixtures.json("warmup-cases.json").getJSONArray("cases")).forEach { c ->
            val id = c.getString("id")
            val gymJson = c.getJSONObject("gym")
            val working = c.getDouble("working")
            val unit = c.getString("unit")
            val (gym, bar, equipment) = when {
                gymJson.has("plates") -> {
                    val plates = TrainFixtures.objects(gymJson.getJSONArray("plates"))
                        .map { PlateSetup.Plate(it.getDouble("weight"), it.getInt("pairs")) }
                    val setup = PlateSetup(plates, emptyMap()).withBar(BarKind.BARBELL, gymJson.getDouble("bar"))
                    Triple(Gym(name = "Case", plates = setup), BarKind.BARBELL, "Barbell")
                }
                gymJson.has("dumbbells") ->
                    Triple(Gym(name = "Case", dumbbells = TrainFixtures.doubles(gymJson.getJSONArray("dumbbells"))), null, "Dumbbell")
                // This build's machines step by 5 lb; a case with another step is the kit's alone.
                gymJson.getDouble("step") == ProgressionRule.STEP_LB -> Triple(Gym(name = "Case"), null, "Machine")
                else -> return@forEach
            }
            val steps = WarmupRamp.sets(
                working = working,
                barWeight = bar?.let { gym.plates.barWeight(it) },
                roundDown = { Gyms.roundDown(it, bar, equipment, gym) }
            )
            val expect = c.getJSONObject("expect")
            val expectSteps = TrainFixtures.objects(expect.getJSONArray("steps")).map { it.getDouble("weight") to it.getInt("reps") }
            assertEquals(id, expectSteps, steps.map { it.weight to it.reps })
            assertEquals(id, expect.stringOrNull("line"), WarmupRamp.line(steps, working, unit))
            ran++
        }
        assertTrue("ran $ran cases", ran >= 12)
    }

    private fun bench(vararg sets: WorkoutSet) =
        LoggedExercise(name = "Bench Press", equipment = "Barbell", sets = sets.toList())

    private val gym = Gym(name = "Home")

    @Test fun `the line on a card ramps to the heaviest straight working set`() {
        val exercise = bench(
            WorkoutSet(weightLb = 205.0, reps = 5),
            WorkoutSet(weightLb = 225.0, reps = 5),
            WorkoutSet(weightLb = 300.0, reps = 5, kind = SetKind.DROP)
        )
        val line = WarmupSuggestion.line(true, false, exercise, gym)!!
        assertEquals(225.0, line.working, 0.0)
        assertEquals("Warmups for 225 lb: 45 x 10 · 90 x 5 · 135 x 3 · 180 x 2", line.text)
    }

    @Test fun `no line when off, per side, warmed up, bodyweight or with no weight`() {
        val working = WorkoutSet(weightLb = 225.0, reps = 5)
        assertNull(WarmupSuggestion.line(false, false, bench(working), gym))
        assertNull(WarmupSuggestion.line(true, true, bench(working), gym))
        assertNull(WarmupSuggestion.line(true, false, bench(WorkoutSet(weightLb = 45.0, reps = 10, isWarmup = true), working), gym))
        assertNull(WarmupSuggestion.line(true, false, bench(working.copy(side = SetSide.LEFT)), gym))
        assertNull(WarmupSuggestion.line(true, false, LoggedExercise(name = "Pullups", equipment = "Body Only", sets = listOf(working)), gym))
        assertNull(WarmupSuggestion.line(true, false, bench(WorkoutSet(reps = 5)), gym))
    }

    @Test fun `Add puts the ramp before the first working set, flagged warm-up`() {
        val first = WorkoutSet(weightLb = 225.0, reps = 5)
        val second = WorkoutSet(weightLb = 225.0, reps = 5)
        val exercise = bench(first, second)
        val added = WarmupSuggestion.add(exercise, WarmupSuggestion.line(true, false, exercise, gym)!!)
        assertEquals(listOf(true, true, true, true, false, false), added.sets.map { it.isWarmup })
        assertEquals(listOf(45.0, 90.0, 135.0, 180.0), added.sets.take(4).map { it.weightLb })
        assertEquals(listOf(first.id, second.id), added.sets.drop(4).map { it.id })
        assertNull("the line goes once a warm-up is logged", WarmupSuggestion.line(true, false, added, gym))
    }

    @Test fun `a dumbbell lift ramps through the dumbbells owned`() {
        val gym = Gym(name = "Home", dumbbells = listOf(5.0, 10.0, 15.0, 20.0, 25.0, 30.0, 35.0, 45.0, 50.0))
        val exercise = LoggedExercise(name = "Dumbbell Bench Press", equipment = "Dumbbell", sets = listOf(WorkoutSet(weightLb = 50.0, reps = 8)))
        assertEquals("Warmups for 50 lb: 20 x 5 · 30 x 3 · 35 x 2", WarmupSuggestion.line(true, false, exercise, gym)!!.text)
        assertFalse(WarmupSuggestion.SETTINGS_FOOTER.isBlank())
    }
}

package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.kit.EffortScale
import com.dugcanlift.macrocalc.data.TrainFixtures.doubleOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Show effort as RIR" (spec item 27) against the kit's `effort-cases.json`, through
 * [EffortDisplay]: display only, storage stays RPE, and under RPE every line reads as before.
 */
@RunWith(RobolectricTestRunner::class)
class EffortDisplayTest {

    @After fun backToRpe() {
        EffortDisplay.scale = EffortScale.RPE
    }

    private val effort = TrainFixtures.json("effort-cases.json")

    private fun scale(id: String) = if (id == "rir") EffortScale.RIR else EffortScale.RPE

    @Test fun `the fixture is the kit's bytes`() {
        assertTrue(TrainFixtures.checksumMatches("effort-cases.json"))
    }

    @Test fun `every display case`() {
        val cases = TrainFixtures.objects(effort.getJSONArray("display"))
        assertTrue(cases.size >= 8)
        cases.forEach { c ->
            val rpe = c.getDouble("rpe")
            val s = scale(c.getString("scale"))
            val id = "$rpe ${c.getString("scale")}"
            assertEquals(id, c.getString("text"), EffortDisplay.fieldText(rpe, s))
            assertEquals(id, c.getString("inline"), EffortDisplay.inline(rpe, s))
            assertEquals(id, c.getString("labeled"), EffortDisplay.labeled(rpe, s))
        }
        assertEquals(effort.getJSONObject("labels").getString("rpe"), EffortDisplay.label(EffortScale.RPE))
        assertEquals(effort.getJSONObject("labels").getString("rir"), EffortDisplay.label(EffortScale.RIR))
    }

    @Test fun `every typed case stores the RPE it means`() {
        TrainFixtures.objects(effort.getJSONArray("typed")).forEach { c ->
            val typed = c.getDouble("typed")
            assertEquals("$typed ${c.getString("scale")}", c.doubleOrNull("expect"), EffortDisplay.toStored(typed.toString(), scale(c.getString("scale"))))
        }
    }

    @Test fun `the screens' lines follow the setting and the stored value does not move`() {
        val set = PrescribedSet(weightLb = 185.0, reps = 5, rpe = 8.0)
        val exercise = RoutineExercise(name = "Squat", equipment = "Barbell", targetSets = 3, targetReps = 5, targetRpe = 8.0)
        val rpeSummary = exercise.summary
        assertTrue(rpeSummary, rpeSummary.contains("RPE 8"))
        assertEquals("185 x 5 @8", PlanLog.setNumbers(185.0, 5, 8.0, null, null))

        EffortDisplay.scale = EffortScale.RIR
        assertTrue(exercise.summary, exercise.summary.contains("RIR 2"))
        assertEquals("185 x 5 RIR 2", PlanLog.setNumbers(185.0, 5, 8.0, null, null))
        assertTrue(set.summary.contains("RIR 2"))
        assertEquals("stored as RPE", 8.0, exercise.targetRpe!!, 0.0)
    }

    @Test fun `the footer`() {
        assertEquals(
            "RIR is reps in reserve: how many more you could have done. LIFT shows it as 10 − RPE and still saves RPE, so your log and your coach read the same.",
            EffortDisplay.SETTINGS_FOOTER
        )
    }
}

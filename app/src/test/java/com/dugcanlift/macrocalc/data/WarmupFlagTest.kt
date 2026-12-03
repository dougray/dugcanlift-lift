package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.ShareLinkCodec
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The warm-up flag (spec item 21), which this build lacked: stored only when true, read from an
 * iPhone backup's `ext.ios`, sent as `flags` bit 0, and left out of what the iPhone leaves it out of.
 */
@RunWith(RobolectricTestRunner::class)
class WarmupFlagTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    @After
    fun resetSingletons() {
        listOf(CoachStore::class.java, SettingsStore::class.java).forEach {
            val field = it.getDeclaredField("instance")
            field.isAccessible = true
            field.set(null, null)
        }
    }

    @Test fun `isWarmup is written only when true and read back`() {
        val working = WorkoutSet(weightLb = 225.0, reps = 5)
        assertFalse(working.toJson().has("isWarmup"))
        val warmup = working.copy(isWarmup = true)
        assertEquals(true, warmup.toJson().get("isWarmup"))
        assertTrue(workoutSetFromJson(warmup.toJson()).isWarmup)
        assertFalse(workoutSetFromJson(working.toJson()).isWarmup)
        assertFalse("junk is working", workoutSetFromJson(working.toJson().put("isWarmup", "yes")).isWarmup)
    }

    @Test fun `an iPhone backup's warm-ups are read from ext ios`() {
        val set = WorkoutSet(id = "aaaa-bbbb", weightLb = 45.0, reps = 10)
        val other = WorkoutSet(id = "cccc", weightLb = 225.0, reps = 5)
        val session = WorkoutSession(exercises = listOf(LoggedExercise(name = "Squat", equipment = "Barbell", sets = listOf(set, other))))
        val ios = JSONObject("""{"AAAA-BBBB":{"isWarmup":true},"cccc":{"isWarmup":false}}""")
        val read = BackupStore.withIosWarmups(session, ios)
        assertEquals(listOf(true, false), read.exercises.single().sets.map { it.isWarmup })
        assertEquals(session, BackupStore.withIosWarmups(session, null))
    }

    @Test fun `a link sends flags bit 0, beside the side`() {
        val nowMs = 1_789_345_600_000L
        val session = WorkoutSession(
            date = dateKey(nowMs), name = "Legs", startedAt = nowMs,
            exercises = listOf(LoggedExercise(name = "Squat", equipment = "Barbell", sets = listOf(
                WorkoutSet(weightLb = 45.0, reps = 10, isWarmup = true),
                WorkoutSet(weightLb = 20.0, reps = 10, isWarmup = true, side = SetSide.LEFT),
                WorkoutSet(weightLb = 225.0, reps = 5)
            )))
        )
        val store = CoachStore.get(context).apply { restoreLifterId("warm0001"); lifterName = "Doug"; weeks = 4 }
        val json = ShareLinkCodec.buildJson(CoachShare.buildSharePayload(store, SettingsStore.get(context), null, listOf(session), emptyList(), emptyMap(), nowMs = nowMs))
        val day = (0 until json.getJSONArray("d").length()).map { json.getJSONArray("d").getJSONObject(it) }.first { it.has("w") }
        val tuples = day.getJSONArray("w").getJSONArray(0).getJSONArray(1)
        assertEquals("[45,10,null,null,null,1]", tuples.getJSONArray(0).toString())
        assertEquals("[20,10,null,null,null,3]", tuples.getJSONArray(1).toString())
        assertEquals("[225,5]", tuples.getJSONArray(2).toString())
    }

    @Test fun `warm-ups are left out of the counts, the next weight and the e1RM`() {
        val exercise = LoggedExercise(name = "Squat", equipment = "Barbell", sets = listOf(
            WorkoutSet(weightLb = 315.0, reps = 1, isWarmup = true),
            WorkoutSet(weightLb = 225.0, reps = 5)
        ))
        val sessions = listOf(WorkoutSession(date = "2026-12-01", exercises = listOf(exercise)))
        assertEquals(mapOf("2026-12-01" to 1), TrainingYear.setsByDay(sessions))
        val history = ProgressionRule.sessions(exercise.copy(id = "today"), "2026-12-02", sessions)
        assertEquals(listOf(225.0), history.single().sets.map { it.weight })
        assertEquals(1, exercise.workingSets.size)
    }
}

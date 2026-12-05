package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.kit.DayKey
import com.dugcanlift.kit.DeloadRule
import com.dugcanlift.macrocalc.data.TrainFixtures.doubleOrNull
import com.dugcanlift.macrocalc.data.TrainFixtures.stringOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.json.JSONObject

/**
 * Lighter weeks (spec item 22) against the kit's `deload-cases.json`. The suggestion cases are run
 * through [LighterWeek.suggestion] itself: each case's sessions become logged days whose best set's
 * Epley estimate is exactly the case's `bestE1RM` (weight e1RM / 2 for 30 reps), so the app's
 * reading of a day -- not the kit's -- is what is checked.
 */
@RunWith(RobolectricTestRunner::class)
class LighterWeekTest {

    private val deload = TrainFixtures.json("deload-cases.json")

    @Test fun `the fixture is the kit's bytes`() {
        assertTrue(TrainFixtures.checksumMatches("deload-cases.json"))
    }

    private fun sessionsOf(case: JSONObject): List<WorkoutSession> {
        val byDay = sortedMapOf<String, MutableList<LoggedExercise>>()
        TrainFixtures.objects(case.getJSONArray("lifts")).forEach { lift ->
            TrainFixtures.objects(lift.getJSONArray("sessions")).forEach { s ->
                byDay.getOrPut(s.getString("dayKey")) { ArrayList() } += LoggedExercise(
                    name = lift.getString("name"),
                    sets = listOf(
                        WorkoutSet(weightLb = 60.0, reps = 10, isWarmup = true),
                        WorkoutSet(weightLb = s.getDouble("bestE1RM") / 2, reps = 30)
                    )
                )
            }
        }
        return byDay.entries.mapIndexed { i, (day, exercises) ->
            WorkoutSession(date = day, exercises = exercises, startedAt = i * 1000L)
        }
    }

    @Test fun `every suggestion case, through the app's reading of the log`() {
        val cases = TrainFixtures.objects(deload.getJSONArray("suggestion"))
        assertTrue(cases.size >= 10)
        cases.forEach { c ->
            val id = c.getString("id")
            val state = LighterWeek.State(
                weeks = c.stringOrNull("lastDeloadEnd")?.let { listOf(LighterWeek.Window(it, it)) }.orEmpty(),
                snoozedUntil = c.stringOrNull("snoozedUntil")
            )
            val got = LighterWeek.suggestion(true, c.getString("today"), sessionsOf(c), emptyList(), emptyList(), state)
            if (c.isNull("expect")) {
                assertNull(id, got)
            } else {
                val expect = c.getJSONObject("expect")
                assertNotNull(id, got)
                // The names are the lifts the app found stalled; their order is the log's, not the case's.
                assertEquals(id, TrainFixtures.strings(expect.getJSONArray("stalled")).toSet(), got!!.stalled.toSet())
                assertEquals(id, TrainFixtures.strings(expect.getJSONArray("lines")).last(), got.lines.last())
            }
        }
    }

    @Test fun `weight, sets and the lighter line through the next weight`() {
        TrainFixtures.objects(deload.getJSONArray("weight")).forEach { c ->
            val top = c.getDouble("top")
            val got = ProgressionRule.lighter(
                ProgressionRule.Target(reps = 5, sets = 3),
                listOf(ProgressionRule.Session("2026-12-01", listOf(ProgressionRule.LoggedSet(top, 5)))),
                step = c.getDouble("step")
            )
            assertEquals(c.getString("id"), c.doubleOrNull("expect"), got?.to)
        }
        TrainFixtures.objects(deload.getJSONArray("sets")).forEach { c ->
            val got = ProgressionRule.lighter(
                ProgressionRule.Target(reps = 5, sets = c.getInt("straight")),
                listOf(ProgressionRule.Session("2026-12-01", listOf(ProgressionRule.LoggedSet(185.0, 5)))),
                step = 5.0
            )
            assertEquals(c.getInt("expect"), got!!.sets)
        }
        TrainFixtures.objects(deload.getJSONArray("line")).filter { it.getString("unit") == "lb" }.forEach { c ->
            val next = ProgressionRule.Next.Lighter(c.getDouble("weight"), c.getDouble("from"), c.getInt("sets"), c.getInt("reps"))
            assertEquals(c.getString("expect"), ProgressionRule.line(next))
        }
    }

    @Test fun `a dumbbell lift's lighter week is the heaviest dumbbell at or under 90 percent`() {
        val got = ProgressionRule.lighter(
            ProgressionRule.Target(reps = 8, sets = 4),
            listOf(ProgressionRule.Session("2026-12-01", listOf(ProgressionRule.LoggedSet(50.0, 8)))),
            step = 5.0,
            dumbbells = listOf(20.0, 25.0, 35.0, 40.0, 50.0)
        )
        assertEquals(40.0, got!!.to, 0.0)
        assertEquals(2, got.sets)
    }

    /** Two lifts stalled over four sessions, the newest yesterday. */
    private fun stalledLog(today: String): List<WorkoutSession> = (0 until 4).map { i ->
        val day = DayKey.adding(-(1 + i * 3), today)
        WorkoutSession(
            date = day,
            name = "Day $i",
            startedAt = (10 - i) * 1000L,
            exercises = listOf("Bench Press", "Squat").map { name ->
                LoggedExercise(name = name, equipment = "Barbell", sets = listOf(WorkoutSet(weightLb = if (i == 3) 200.0 else 190.0, reps = 5)))
            }
        )
    }

    @Test fun `a stalled log is suggested, and a coach's routine is never read`() {
        val today = "2026-12-10"
        val log = stalledLog(today)
        assertNotNull(LighterWeek.suggestion(true, today, log, emptyList(), emptyList(), LighterWeek.State()))
        assertNull("off", LighterWeek.suggestion(false, today, log, emptyList(), emptyList(), LighterWeek.State()))

        val coach = Routine(name = "Coach day", exercises = emptyList())
        val bookings = log.map { ScheduledSession(routineId = coach.id, routineName = coach.name, date = it.date, startedSessionId = it.id) }
        assertNull(LighterWeek.suggestion(true, today, log, listOf(coach), bookings, LighterWeek.State()))
    }

    @Test fun `days inside a lighter week are not read`() {
        val today = "2026-12-10"
        val log = stalledLog(today)
        // A week long ago covering the oldest session: three sessions left, not eligible.
        val oldest = log.last().date
        val state = LighterWeek.State(weeks = listOf(LighterWeek.Window(oldest, oldest)))
        assertTrue(LighterWeek.lifts(log, emptyList(), emptyList(), state).all { it.sessions.size == 3 })
    }

    @Test fun `start, snooze and end`() {
        val today = "2026-12-02"
        val started = LighterWeek.State().starting(today)
        assertEquals(LighterWeek.Window("2026-12-02", "2026-12-08"), started.active(today))
        assertNull("no card during a lighter week", LighterWeek.suggestion(true, today, stalledLog(today), emptyList(), emptyList(), started))
        assertTrue("ended the day it started: gone", started.ending(today).weeks.isEmpty())
        val later = started.ending("2026-12-05")
        assertEquals(listOf(LighterWeek.Window("2026-12-02", "2026-12-04")), later.weeks)
        assertEquals("2026-12-16", LighterWeek.State().snoozing(today).snoozedUntil)
        val stored = LighterWeek.State.fromJson(started.snoozing(today).toJson())
        assertEquals(started.snoozing(today), stored)
        assertEquals(LighterWeek.State(), LighterWeek.State.fromJson("not json"))
    }

    @Test fun `the last eight are kept`() {
        var state = LighterWeek.State()
        (0 until 10).forEach { state = state.starting(DayKey.adding(it * 40, "2026-01-01")) }
        assertEquals(8, state.weeks.size)
    }

    @Test fun `the words`() {
        assertEquals("Lighter week until Tue, Dec 8", LighterWeek.untilLine(LighterWeek.Window("2026-12-02", "2026-12-08"), java.util.Locale.US))
        assertEquals("Start a lighter week", LighterWeek.START)
        assertEquals("Not now", LighterWeek.NOT_NOW)
        assertEquals("End it now", LighterWeek.END)
        assertEquals("Suggest a lighter week", LighterWeek.SETTINGS_LABEL)
        assertEquals("A lighter week?", DeloadRule.TITLE)
    }
}

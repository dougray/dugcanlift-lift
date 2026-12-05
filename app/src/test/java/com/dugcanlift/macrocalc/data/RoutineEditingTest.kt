package com.dugcanlift.macrocalc.data

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The routine editor and Arrange (spec item 28), as [RoutineEditing]'s rules. */
@RunWith(RobolectricTestRunner::class)
class RoutineEditingTest {

    private fun ex(name: String, group: Int? = null) = RoutineExercise(name = name, equipment = "Barbell", group = group)

    private val push = Routine(name = "Push", folder = "PPL", exercises = listOf(ex("Bench", 1), ex("Fly", 1), ex("Dip")))
    private val pull = Routine(name = "Pull", folder = "PPL", exercises = listOf(ex("Row", 1), ex("Curl", 1)))

    @Test fun `moving an exercise to another routine takes it out of its superset and regroups both`() {
        val fly = push.exercises[1]
        val (from, to) = RoutineEditing.movingTo(push, pull, fly.id)!!
        assertEquals(listOf("Bench", "Dip"), from.exercises.map { it.name })
        assertEquals("a group of one is no group", listOf<Int?>(null, null), from.exercises.map { it.group })
        assertEquals(listOf("Row", "Curl", "Fly"), to.exercises.map { it.name })
        assertEquals(listOf(1, 1, null), to.exercises.map { it.group })
        assertNull(RoutineEditing.movingTo(push, push, fly.id))
    }

    @Test fun `move up and down, out of the superset`() {
        val dip = push.exercises[2]
        val up = RoutineEditing.moving(push, dip.id, -1)
        assertEquals(listOf("Bench", "Dip", "Fly"), up.exercises.map { it.name })
        assertEquals(listOf<Int?>(null, null, null), up.exercises.map { it.group })
        assertEquals(push, RoutineEditing.moving(push, push.exercises[0].id, -1))
    }

    @Test fun `a copy keeps kinds and sides with new ids, named by the destination folder`() {
        val source = Routine(
            name = "Push", folder = "Other",
            exercises = listOf(
                RoutineExercise(name = "Bench", equipment = "Barbell", targetSets = 3, setKinds = listOf(null, SetKind.DROP), group = 1),
                RoutineExercise(name = "Lunge", equipment = "Dumbbell", eachSide = true, prescribed = listOf(PrescribedSet(reps = 8, side = SetSide.LEFT)), group = 1)
            )
        )
        val copy = RoutineEditing.copyInto(source, "PPL", listOf(push, pull, source))
        assertEquals("Push copy", copy.name)
        assertEquals("PPL", copy.folder)
        assertNotEquals(source.id, copy.id)
        assertTrue(copy.exercises.map { it.id }.none { id -> source.exercises.any { it.id == id } })
        assertEquals(source.exercises.map { it.copy(id = "") }, copy.exercises.map { it.copy(id = "") })
        assertEquals("the same name when free", "Push", RoutineEditing.copyInto(source, "Upper", listOf(source)).name)
        assertEquals(listOf(source), RoutineEditing.copyable(listOf(push, pull, source), "ppl"))
    }

    @Test fun `blank stays blank, never zero`() {
        assertNull(RoutineEditing.wholeOrNull(""))
        assertNull(RoutineEditing.wholeOrNull("0"))
        assertNull(RoutineEditing.decimalOrNull("  "))
        assertEquals(8, RoutineEditing.wholeOrNull("8"))
        assertEquals(62.5, RoutineEditing.decimalOrNull("62.5")!!, 0.0)
    }

    @Test fun `rename, add and remove`() {
        assertEquals("Push A", RoutineEditing.renamed(push, " Push A ").name)
        assertEquals("Push", RoutineEditing.renamed(push, "  ").name)
        val added = RoutineEditing.adding(push, "Overhead Press", "Barbell")
        assertEquals("Overhead Press", added.exercises.last().name)
        assertNull("added with no targets but the set count", added.exercises.last().targetReps)
        val removed = RoutineEditing.removing(push, push.exercises[0].id)
        assertEquals(listOf<Int?>(null, null), removed.exercises.map { it.group })
    }

    @Test fun `a coach's routine has no Edit`() {
        val booking = ScheduledSession(routineId = pull.id, routineName = pull.name, date = "2026-12-03")
        assertTrue(RoutineEditing.isCoachBooked(pull, listOf(booking)))
        assertFalse(RoutineEditing.isCoachBooked(push, listOf(booking)))
        assertEquals("Move to Pull", RoutineEditing.moveToLabel(pull))
        assertEquals("From your coach", RoutineEditing.FROM_YOUR_COACH)
        assertEquals("Copy a routine in", RoutineEditing.COPY_IN)
    }
}

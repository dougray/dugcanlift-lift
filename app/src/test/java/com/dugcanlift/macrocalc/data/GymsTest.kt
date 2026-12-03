package com.dugcanlift.macrocalc.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Gyms (spec item 23): the first read changes nothing, and dumbbells decide a dumbbell lift's weights. */
@RunWith(RobolectricTestRunner::class)
class GymsTest {

    @Test fun `the first read is My gym, made exactly from the old keys`() {
        val plates = PlateSetup.standard().withPairs(0, 2.5).withBar(BarKind.BARBELL, 35.0)
        val gyms = Gyms.fromJson(null, setOf("cable", "machine"), plates)
        assertEquals(1, gyms.gyms.size)
        val gym = gyms.currentGym
        assertEquals("My gym", gym.name)
        assertEquals(setOf("cable", "machine"), gym.notOwned)
        assertEquals(plates, gym.plates)
        assertEquals((1..20).map { it * 5.0 }, gym.dumbbells)
        assertFalse("one gym: no menu on Train", gyms.showsMenu)
    }

    @Test fun `the settings read builds it once and keeps it, leaving the old keys alone`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("dcl_settings", Context.MODE_PRIVATE)
        val settings = SettingsStore.get(context)
        val first = settings.gyms
        assertEquals(first, settings.gyms)
        settings.equipmentNotOwned = setOf("kettlebells")
        assertEquals(setOf("kettlebells"), settings.gyms.currentGym.notOwned)
        assertTrue("stored on the first read", prefs.contains(Gyms.STORAGE_KEY))
        assertFalse("the old key is no longer written", prefs.contains("equipment_not_owned"))
    }

    @Test fun `stored round trip, adding, selecting and deleting`() {
        var gyms = Gyms.firstRead(emptySet(), PlateSetup.standard())
        gyms = gyms.adding("Home").update(gyms.gyms.first().id) { it }
        assertTrue(gyms.showsMenu)
        assertEquals("Home", gyms.currentGym.name)
        val home = gyms.currentGym.id
        gyms = gyms.update(home) { it.copy(dumbbells = Gyms.sortedWeights(listOf(25.0, 10.0, 10.0, -5.0))) }
        assertEquals(listOf(10.0, 25.0), gyms.currentGym.dumbbells)
        assertEquals(gyms, Gyms.fromJson(gyms.toJson(), emptySet(), PlateSetup.standard()))
        val first = gyms.gyms.first().id
        assertEquals(first, gyms.select(first).currentGym.id)
        gyms = gyms.deleting(home)
        assertEquals(1, gyms.gyms.size)
        assertFalse("never the last one", gyms.canDelete(gyms.gyms.single().id))
        assertEquals("Delete Home?", Gyms.deleteQuestion("Home"))
        assertEquals("Its equipment, plates and dumbbells go with it. Your training log doesn't change.", Gyms.DELETE_TEXT)
        assertEquals("Gym: Home", Gyms.menuLabel(Gym(name = "Home")))
    }

    private fun session(vararg sets: Pair<Double, Int>) =
        ProgressionRule.Session("2026-12-01", sets.map { ProgressionRule.LoggedSet(it.first, it.second) })

    private val rack = listOf(20.0, 25.0, 30.0, 35.0, 45.0, 50.0)

    @Test fun `a dumbbell lift steps up to the next dumbbell owned`() {
        val next = ProgressionRule.next(10, 3, listOf(session(35.0 to 10, 35.0 to 10, 35.0 to 10)), 5.0, rack)
        assertEquals(45.0, (next as ProgressionRule.Next.Up).to, 0.0)
    }

    @Test fun `with none heavier it is the same again`() {
        val next = ProgressionRule.next(10, 3, listOf(session(50.0 to 10, 50.0 to 10, 50.0 to 10)), 5.0, rack)
        assertTrue(next is ProgressionRule.Next.Same)
    }

    @Test fun `it backs off to the heaviest owned at or under 90 percent`() {
        val missed = session(50.0 to 8, 50.0 to 7, 50.0 to 6)
        val next = ProgressionRule.next(10, 3, listOf(missed, missed.copy(date = "2026-11-28")), 5.0, rack)
        assertEquals(45.0, (next as ProgressionRule.Next.BackOff).to, 0.0)
    }

    @Test fun `the warm-up rounding reads the gym`() {
        val gym = Gym(name = "Home", dumbbells = rack)
        assertEquals(30.0, Gyms.roundDown(33.0, null, "Dumbbell", gym), 0.0)
        assertEquals(0.0, Gyms.roundDown(15.0, null, "Dumbbell", gym), 0.0)
        assertEquals(130.0, Gyms.roundDown(133.0, null, "Machine", gym), 0.0)
    }
}

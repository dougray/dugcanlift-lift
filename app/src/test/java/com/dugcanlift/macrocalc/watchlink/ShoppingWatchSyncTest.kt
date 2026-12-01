package com.dugcanlift.macrocalc.watchlink

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.kit.ShoppingAisle
import com.dugcanlift.liftkit.link.Hello
import com.dugcanlift.liftkit.link.LinkMessage
import com.dugcanlift.liftkit.link.LinkPayloads
import com.dugcanlift.liftkit.link.LinkRole
import com.dugcanlift.liftkit.link.LinkSession
import com.dugcanlift.liftkit.link.LinkState
import com.dugcanlift.liftkit.link.MessageType
import com.dugcanlift.liftkit.link.ShoppingSnapshot
import com.dugcanlift.liftkit.link.ShoppingTick
import com.dugcanlift.macrocalc.data.AddedShoppingItem
import com.dugcanlift.macrocalc.data.CoachStore
import com.dugcanlift.macrocalc.data.FoodRepository
import com.dugcanlift.macrocalc.data.GoalStore
import com.dugcanlift.macrocalc.data.Meal
import com.dugcanlift.macrocalc.data.PlannedMeal
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.data.RecipeRepository
import com.dugcanlift.macrocalc.data.RoutineRepository
import com.dugcanlift.macrocalc.data.SettingsStore
import com.dugcanlift.macrocalc.data.WorkoutRepository
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar

/**
 * The phone's half of the Wear shopping list (LIFT Link 6; plan 4 Task 6 with the execution plan's
 * Phase W changes): what the watch is sent, when, and which of its ticks land. The bytes are the
 * shared `:link` package's and pinned there.
 */
@RunWith(RobolectricTestRunner::class)
class ShoppingWatchSyncTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before
    @After
    fun resetSingletons() {
        listOf(FoodRepository::class.java, WorkoutRepository::class.java,
               RoutineRepository::class.java, RecipeRepository::class.java,
               CoachStore::class.java, SettingsStore::class.java, GoalStore::class.java).forEach {
            val field = it.getDeclaredField("instance")
            field.isAccessible = true
            field.set(null, null)
        }
    }

    private val days = listOf("2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06", "2026-12-07")

    private val chili = Recipe(
        id = "chili", name = "Chili", servings = 4.0,
        ingredients = listOf("500 g ground beef", "1 can (14 oz) tomatoes", "2 onions", "salt to taste", "1 tsp cumin")
            .map { IngredientParser.parse(it) }
    )
    private val meal = PlannedMeal(recipeId = "chili", date = "2026-12-02", meal = Meal.DINNER.name, servings = 4.0)

    private fun rows(added: List<AddedShoppingItem> = emptyList(), notes: Map<String, String> = emptyMap()) =
        ShoppingWatchSync.rows(listOf(chili), listOf(meal), added, notes, days)

    // ---- the snapshot -----------------------------------------------------------------------

    @Test
    fun snapshotIsGroupedInAisleOrder() {
        val snap = ShoppingWatchSync.snapshot(rows(listOf(AddedShoppingItem(id = "P", text = "paper towels", addedAt = 1))), emptySet(), 100)
        val ids = snap.sections.map { it.aisle }
        assertEquals(ids.map { ShoppingAisle.fromId(it)!! }.sortedBy { it.ordinal }.map { it.id }, ids)
        assertTrue(snap.sections.all { it.lines.isNotEmpty() })
        snap.sections.forEach { assertEquals(ShoppingAisle.fromId(it.aisle)!!.title, it.heading) }
        // Every row the phone shows, derived and added, once each.
        assertEquals(rows(listOf(AddedShoppingItem(id = "P", text = "paper towels", addedAt = 1))).map { it.tickKey }.toSet(),
            snap.sections.flatMap { s -> s.lines.map { it.key } }.toSet())
        assertTrue(snap.sections.flatMap { it.lines }.any { it.key == "added:p" })
    }

    @Test
    fun theWatchIsGroupedWhateverThePhonesSwitchSays() {
        SettingsStore.get(context).shoppingGroupByAisle = false
        val snap = ShoppingWatchSync.snapshot(rows(), emptySet(), 0)
        assertTrue(snap.sections.size > 1)
    }

    @Test
    fun tickedComesFromChecks() {
        val r = rows(listOf(AddedShoppingItem(id = "a1", text = "2 lemons", addedAt = 1)))
        val snap = ShoppingWatchSync.snapshot(r, setOf("onions", "added:a1"), 0)
        val lines = snap.sections.flatMap { it.lines }.associateBy { it.key }
        assertTrue(lines.getValue("onions").ticked)
        assertTrue(lines.getValue("added:a1").ticked)
        assertFalse(lines.getValue("ground beef").ticked)
    }

    @Test
    fun amountsAreWhatTheRowShowsAndNotesTravel() {
        val r = rows(listOf(AddedShoppingItem(id = "a1", text = "Greek yogurt", note = "the big tub", addedAt = 1)), mapOf("onions" to "red"))
        val lines = ShoppingWatchSync.snapshot(r, emptySet(), 0).sections.flatMap { it.lines }.associateBy { it.key }
        assertEquals("500 g", lines.getValue("ground beef").amounts)
        assertEquals("red", lines.getValue("onions").note)
        // An added line shows nothing under its name.
        assertEquals("", lines.getValue("added:a1").amounts)
        assertEquals("the big tub", lines.getValue("added:a1").note)
        // Text that never parsed is said, so the line still says something.
        assertEquals("salt to taste", lines.getValue("salt to taste").name)
        assertNull(lines.getValue("ground beef").note)
    }

    @Test
    fun emptyPlanIsAnEmptySnapshot() {
        val snap = ShoppingWatchSync.snapshot(ShoppingWatchSync.rows(listOf(chili), emptyList(), emptyList(), emptyMap(), days), emptySet(), 5)
        assertTrue(snap.isEmpty)
        assertEquals(emptyList<ShoppingSnapshot.Section>(), snap.sections)
    }

    @Test
    fun theWeekIsTodayPlusSix() {
        val today = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 30) }
        assertEquals(
            listOf("2026-12-30", "2026-12-31", "2027-01-01", "2027-01-02", "2027-01-03", "2027-01-04", "2027-01-05"),
            ShoppingWatchSync.upcomingDays(today)
        )
    }

    @Test
    fun aDayRolloverPushes() {
        // Yesterday's meal leaves the list when the week moves on, and the feed sends the change.
        val (phone, _) = linked()
        val feed = ShoppingWatchFeed()
        val before = ShoppingWatchSync.snapshot(rows(), emptySet(), 1)
        assertNotNull(feed.onLinkReady(phone, before))
        val nextWeek = days.map { it.replace("2026-12-0", "2026-12-1") }
        val after = ShoppingWatchSync.snapshot(ShoppingWatchSync.rows(listOf(chili), listOf(meal), emptyList(), emptyMap(), nextWeek), emptySet(), 2)
        assertTrue(after.isEmpty)
        assertNotNull(feed.onListChanged(phone, after))
    }

    // ---- ticks from the watch ---------------------------------------------------------------

    @Test
    fun aStaleWatchTickIsIgnored() {
        // The person unticked onions on the phone at 200; the watch's tick from 150 arrives late.
        assertNull(ShoppingWatchSync.keyToApply(ShoppingTick("onions", true, 150), rows(), mapOf("onions" to 200L)))
        assertNull(ShoppingWatchSync.keyToApply(ShoppingTick("onions", true, 200), rows(), mapOf("onions" to 200L)))
    }

    @Test
    fun aFreshTickIsAppliedAsAPhoneTick() = runTest {
        val repo = RecipeRepository.get(context)
        repo.setChecked("onions", false, atEpochSec = 100)
        val key = ShoppingWatchSync.keyToApply(ShoppingTick("onions", true, 150), rows(), repo.tickTimes())
        assertEquals("onions", key)
        repo.setChecked(key!!, true, atEpochSec = 150)
        assertTrue("onions" in repo.checked.value)
        assertEquals(150L, repo.tickTimes()["onions"])
    }

    @Test
    fun anAddedKeyTicksOnlyTheAddedLine() {
        val r = rows(listOf(AddedShoppingItem(id = "A1", text = "onions", addedAt = 1)))
        assertEquals("added:a1", ShoppingWatchSync.keyToApply(ShoppingTick("added:a1", true, 10), r, emptyMap()))
        assertEquals("onions", ShoppingWatchSync.keyToApply(ShoppingTick("onions", true, 10), r, emptyMap()))
    }

    @Test
    fun aTickForAKeyNoLongerListedIsDropped() {
        assertNull(ShoppingWatchSync.keyToApply(ShoppingTick("added:gone", true, 10), rows(), emptyMap()))
    }

    @Test
    fun aCutKeyStillLands() {
        val long = "x".repeat(70) + " extra virgin olive oil"
        val item = AddedShoppingItem(id = long, text = "oil", addedAt = 1)
        val r = rows(listOf(item))
        val cut = ShoppingSnapshot.cap(item.tickKey)
        assertTrue(cut.length < item.tickKey.length)
        assertEquals(item.tickKey, ShoppingWatchSync.keyToApply(ShoppingTick(cut, true, 10), r, emptyMap()))
    }

    @Test
    fun clearTicksPushesWithoutTheAddedLines() = runTest {
        val repo = RecipeRepository.get(context)
        repo.addRecipe(chili)
        repo.plan(chili, "2026-12-02", Meal.DINNER, servings = 4.0)
        repo.addItems(listOf("paper towels"))
        val added = repo.addedItems.value.single()
        repo.setChecked(added.tickKey, true)
        repo.setChecked("onions", true)
        val (phone, _) = linked()
        val feed = ShoppingWatchFeed()
        fun list() = ShoppingWatchSync.snapshot(
            ShoppingWatchSync.rows(repo.recipes.value, repo.plan.value, repo.addedItems.value, repo.notes.value, days),
            repo.checked.value, 1
        )
        feed.onLinkReady(phone, list())
        repo.clearTicks()
        val after = list()
        val message = feed.onListChanged(phone, after)
        assertNotNull(message)
        val sent = LinkPayloads.decodeShoppingList(message!!.payload)
        val keys = sent.sections.flatMap { s -> s.lines.map { it.key } }
        assertFalse(added.tickKey in keys)
        assertTrue(sent.sections.flatMap { it.lines }.none { it.ticked })
        assertTrue("onions" in keys)
    }

    // ---- when the list goes -----------------------------------------------------------------

    @Test
    fun aSettledLinkPushesTheList() {
        val (phone, watch) = linked()
        val feed = ShoppingWatchFeed()
        val list = ShoppingWatchSync.snapshot(rows(), emptySet(), 7)
        val message = feed.onLinkReady(phone, list)
        assertEquals(MessageType.SHOPPING_LIST_PUSHED.code, message!!.type)
        // The watch reads it back as sent.
        val received = watch.receive(message).events.single()
        assertEquals(com.dugcanlift.liftkit.link.LinkEvent.ShoppingListReceived(list.capped()), received)
        // The same list again is not sent between settles; a new settle sends it regardless.
        assertNull(feed.onListChanged(phone, list.copy(generatedAtEpochSec = 8)))
        assertNotNull(feed.onLinkReady(phone, list))
    }

    @Test
    fun aStaleTickStillPutsTheWatchRight() {
        val (phone, _) = linked()
        val feed = ShoppingWatchFeed()
        val list = ShoppingWatchSync.snapshot(rows(), emptySet(), 7)
        feed.onLinkReady(phone, list)
        assertNotNull(feed.afterTick(phone, list, applied = false))
        assertNull(feed.afterTick(phone, list, applied = true))
    }

    @Test
    fun anOlderPeerGetsNoShoppingList() {
        val phone = LinkSession(LinkRole.CENTRAL, "Pixel 8", ByteArray(Hello.NONCE_BYTES) { 1 }, alreadyPaired = true)
        phone.start()
        phone.receive(LinkMessage(MessageType.HELLO_ACK,
            LinkPayloads.encodeHello(Hello(1, 5, 5, "Old watch", ByteArray(Hello.NONCE_BYTES) { 2 }))))
        assertEquals(LinkState.READY, phone.state)
        assertEquals(5, phone.negotiatedVersion)
        val feed = ShoppingWatchFeed()
        val list = ShoppingWatchSync.snapshot(rows(), emptySet(), 7)
        assertNull(feed.onLinkReady(phone, list))
        assertNull(feed.onListChanged(phone, list))
        assertNull(feed.afterTick(phone, list, applied = false))
    }

    @Test
    fun nothingIsSentBeforeTheLinkIsUp() {
        val feed = ShoppingWatchFeed()
        val list = ShoppingWatchSync.snapshot(rows(), emptySet(), 7)
        assertNull(feed.onListChanged(null, list))
        val idle = LinkSession(LinkRole.CENTRAL, "Pixel 8", ByteArray(Hello.NONCE_BYTES) { 1 }, alreadyPaired = true)
        assertNull(feed.onLinkReady(idle, list))
    }

    private fun linked(): Pair<LinkSession, LinkSession> {
        val phone = LinkSession(LinkRole.CENTRAL, "Pixel 8", ByteArray(Hello.NONCE_BYTES) { 1 }, alreadyPaired = true)
        val watch = LinkSession(LinkRole.PERIPHERAL, "Pixel Watch 2", ByteArray(Hello.NONCE_BYTES) { 2 }, alreadyPaired = true)
        watch.start()
        phone.receive(watch.receive(phone.start().send.single()).send.single())
        assertEquals(LinkState.READY, phone.state)
        return phone to watch
    }
}

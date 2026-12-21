package com.dugcanlift.macrocalc.data

import androidx.test.core.app.ApplicationProvider
import com.dugcanlift.kit.IngredientParser
import com.dugcanlift.kit.ShoppingListText
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.security.MessageDigest

/**
 * The shopping list you can write on: plan `2026-11-29-dough-and-shopping-list.md` Phase B's test
 * list, as it applies to LIFT Android, and Scan. `fixtures/shopping-text-cases.json` and its
 * `.sha256` are dugcanlift-kit's bytes: copy both from `dugcanlift-kit/data/` together, never edit
 * either here and never regenerate them from this code.
 */
@RunWith(RobolectricTestRunner::class)
class ShoppingAdditionsTest {

    private val context get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    // Process-wide singletons that Robolectric's classloader reuses; see RecipeRepositoryTest and
    // BackupStoreTest (CoachStore caches a random lifter id that CoachShareCaptureTest pins).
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

    private fun repo() = RecipeRepository.get(context)

    private val chicken = Recipe(
        name = "Chicken and rice",
        servings = 4.0,
        ingredients = listOf(
            "1200 g chicken thigh", "2 tbsp olive oil", "olive oil", "3 eggs", "salt to taste", "400 g rice"
        ).map { IngredientParser.parse(it) }
    )

    private val salad = Recipe(
        name = "Spinach salad",
        servings = 2.0,
        ingredients = listOf("300 g spinach", "2 lemons").map { IngredientParser.parse(it) }
    )

    private fun rows(r: RecipeRepository, start: String = "2026-12-01", end: String = "2026-12-07") =
        ShoppingRows.merge(
            ShoppingList.build(r.plan.value.planBetween(start, end), r.recipes.value.associateBy { it.id }),
            r.addedItems.value,
            r.notes.value
        )

    // MARK: - Added items and notes

    @Test
    fun addedItemSurvivesPlanChange() = runTest {
        val r = repo()
        r.addRecipe(chicken)
        r.plan(chicken, "2026-12-02", Meal.DINNER, servings = 4.0)
        r.addItems(listOf("Birthday candles"))

        r.unplan(r.plan.value.single().id)
        r.addRecipe(salad)
        r.plan(salad, "2026-12-03", Meal.LUNCH, servings = 2.0)

        val names = rows(r).map { it.name }
        assertTrue("the added line is still there", "Birthday candles" in names)
        assertFalse("the dropped meal's lines are gone", names.any { it.contains("chicken", ignoreCase = true) })

        // And across the process: it is on disk, not only in memory.
        resetSingletons()
        repo().load()
        assertEquals(listOf("Birthday candles"), repo().addedItems.value.map { it.text })
    }

    @Test
    fun noteOnDerivedLineHiddenNotDeletedWhenPlanDropsIt() = runTest {
        val r = repo()
        r.addRecipe(salad)
        r.plan(salad, "2026-12-02", Meal.LUNCH, servings = 2.0)
        val spinach = rows(r).first { it.name == "spinach" } as ShoppingRow.Derived
        r.setLineNote(spinach.line.key, "baby leaves")
        assertEquals("baby leaves", rows(r).first { it.name == "spinach" }.note)

        // The plan drops the line: not shown, not deleted.
        val meal = r.plan.value.single()
        r.unplan(meal.id)
        assertTrue(rows(r).none { it.name == "spinach" })
        assertEquals("baby leaves", r.notes.value["spinach"])

        // The plan makes it again: the note is back with it.
        r.plan(salad, "2026-12-04", Meal.LUNCH, servings = 1.0)
        assertEquals("baby leaves", rows(r).first { it.name == "spinach" }.note)

        // An empty note deletes the note.
        r.setLineNote("spinach", "  ")
        assertNull(r.notes.value["spinach"])
        assertNull(rows(r).first { it.name == "spinach" }.note)
    }

    @Test
    fun clearTicksDeletesOnlyTickedAddedItems() = runTest {
        val r = repo()
        r.addRecipe(salad)
        r.plan(salad, "2026-12-02", Meal.LUNCH, servings = 2.0)
        r.addItems(listOf("Birthday candles", "Foil"))
        val candles = r.addedItems.value.first { it.text == "Birthday candles" }
        r.setChecked(candles.tickKey, true)
        r.setChecked("spinach", true)

        r.clearTicks()

        assertEquals("only the ticked added line goes", listOf("Foil"), r.addedItems.value.map { it.text })
        assertTrue("every line is unticked", r.checked.value.isEmpty())
        assertTrue("a ticked derived line is only unticked", rows(r).any { it.name == "spinach" })
    }

    @Test
    fun tickingAddedItemDoesNotTickDerivedLineOfSameName() = runTest {
        val r = repo()
        r.addRecipe(salad)
        r.plan(salad, "2026-12-02", Meal.LUNCH, servings = 2.0)
        r.addItems(listOf("spinach", "spinach"))
        val (first, second) = r.addedItems.value
        r.setChecked(first.tickKey, true)

        val rows = rows(r)
        val checked = r.checked.value
        assertEquals("added:${first.id}", first.tickKey)
        assertFalse("the derived spinach is not ticked", "spinach" in checked)
        assertFalse("the other added spinach is not ticked", second.tickKey in checked)
        assertEquals(1, rows.count { it.tickKey in checked })
        // Same name: the derived line first, then the added ones by when they were added.
        assertTrue(rows[rows.indexOfFirst { it.name == "spinach" }] is ShoppingRow.Derived)
    }

    @Test
    fun `the list sorts by lowercased name, derived first on a tie, then by addedAt`() {
        val derived = listOf(
            ShoppingListLine("spinach", "spinach", mapOf("g" to 300.0)),
            ShoppingListLine("lemons", "lemons", mapOf(IngredientParser.COUNT_UNIT to 2.0))
        )
        val added = listOf(
            AddedShoppingItem(id = "b", text = "Spinach", addedAt = 20),
            AddedShoppingItem(id = "a", text = "spinach", addedAt = 10),
            AddedShoppingItem(id = "c", text = "Apples", addedAt = 30)
        )
        val merged = ShoppingRows.merge(derived, added, emptyMap())
        assertEquals(listOf("Apples", "lemons", "spinach", "spinach", "Spinach"), merged.map { it.name })
        assertTrue(merged[2] is ShoppingRow.Derived)
        assertEquals(listOf("a", "b"), merged.drop(3).map { (it as ShoppingRow.Added).item.id })
    }

    @Test
    fun `removing an added line takes its tick and note with it`() = runTest {
        val r = repo()
        r.addItems(listOf("Foil"))
        val foil = r.addedItems.value.single()
        r.setItemNote(foil.id, "the wide roll")
        r.setChecked(foil.tickKey, true)
        assertEquals("the wide roll", r.addedItems.value.single().note)

        r.removeItem(foil.id)

        assertTrue(r.addedItems.value.isEmpty())
        assertTrue(r.checked.value.isEmpty())
    }

    @Test
    fun `an empty field adds nothing`() = runTest {
        assertEquals(0, repo().addItems(listOf("", "   ")))
        assertTrue(repo().addedItems.value.isEmpty())
    }

    // MARK: - Add ingredients to the list

    @Test
    fun addIngredientsMatchesPlanListAtSameServings() = runTest {
        val r = repo()
        r.addRecipe(chicken)
        r.plan(chicken, "2026-12-02", Meal.DINNER, servings = 2.5)
        val planned = ShoppingList.build(r.plan.value, r.recipes.value.associateBy { it.id })

        // The same aggregator, at the same servings, gives the same lines.
        assertEquals(planned, ShoppingList.forRecipe(chicken, 2.5))

        val texts = AddIngredients.texts(chicken, 2.5)
        assertEquals(planned.map(ShoppingRows::addedItemText), texts)
        assertEquals(
            // A line with no amounts is its name alone, even when it carries unparsed text; the
            // bare "olive oil" line repeats its name, so it reads once.
            listOf("chicken thigh, 750 g", "eggs, 1.88", "olive oil, 1.25 tbsp", "rice, 250 g",
                "salt to taste"),
            texts
        )

        // And each added line with amounts reads in Share what the planned line reads there. (A
        // line with only unparsed text differs: the derived line's Share text is a kit follow-up.)
        val withAmounts = planned.filter { it.amounts.isNotEmpty() }
        val plannedText = ShoppingListText.text(
            listOf(ShoppingListText.Section(null, withAmounts.map { ShoppingListText.Line(it.displayName, it.amounts, it.unparsed) })),
            grouped = false
        )
        val addedText = ShoppingListText.text(
            listOf(ShoppingListText.Section(null, withAmounts.map { ShoppingListText.Line(ShoppingRows.addedItemText(it)) })),
            grouped = false
        )
        assertEquals(plannedText, addedText)

        // Adding twice adds twice: nothing merges.
        assertEquals(5, r.addItems(texts))
        assertEquals(5, r.addItems(AddIngredients.texts(chicken, 2.5)))
        assertEquals(10, r.addedItems.value.size)
    }

    @Test
    fun `the added text is the name alone when there is nothing else, and the words are the plan's`() {
        assertEquals("Chicken thigh, 600 g",
            ShoppingRows.addedItemText(ShoppingListLine("chicken thigh", "Chicken thigh", mapOf("g" to 600.0))))
        // An unparsed line that repeats the name reads once (kit 1.12.1's list rule, applied here).
        assertEquals("olive oil, 1 tbsp",
            ShoppingRows.addedItemText(ShoppingListLine("olive oil", "olive oil", mapOf("tbsp" to 1.0), listOf("olive oil"))))
        assertEquals("Olive oil, 1 tbsp",
            ShoppingRows.addedItemText(ShoppingListLine("olive oil", "Olive oil", mapOf("tbsp" to 1.0), listOf("  OLIVE OIL "))))
        // Unparsed text that says something else still follows the amounts.
        assertEquals("Flour, 200 g + a handful",
            ShoppingRows.addedItemText(ShoppingListLine("flour", "Flour", mapOf("g" to 200.0), listOf("a handful"))))
        assertEquals("Lemons", ShoppingRows.addedItemText(ShoppingListLine("lemons", "Lemons")))
        assertEquals("salt to taste",
            ShoppingRows.addedItemText(ShoppingListLine("salt to taste", "salt to taste", unparsed = listOf("salt to taste"))))
        assertEquals("Added 1 item to the list", ShoppingRows.addedMessage(1))
        assertEquals("Added 5 items to the list", ShoppingRows.addedMessage(5))
    }

    @Test
    fun `the servings stepper moves by a half and never under one`() {
        assertEquals(4.5, AddIngredients.up(4.0), 0.0)
        assertEquals(3.5, AddIngredients.down(4.0), 0.0)
        assertEquals(0.5, AddIngredients.down(1.0), 0.0)
        assertEquals(0.5, AddIngredients.down(0.5), 0.0)
        assertFalse(AddIngredients.canAdd(Recipe(name = "Nothing")))
        assertTrue(AddIngredients.canAdd(salad))
    }

    // MARK: - Backups

    private fun file(data: JSONObject) = JSONObject()
        .put("v", 1).put("app", "lift").put("saved", "2026-11-30").put("data", data).toString()

    @Test
    fun backupRoundTripsItemsAndNotes() = runTest {
        val r = repo()
        r.addItems(listOf("Birthday candles"))
        val candles = r.addedItems.value.single()
        r.setItemNote(candles.id, "the tall ones")
        r.setLineNote("spinach", "baby leaves")

        val saved = JSONObject(BackupStore.build(context)).getJSONObject("data")
        val items = saved.getJSONArray("shoppingItems")
        assertEquals(1, items.length())
        val item = items.getJSONObject(0)
        assertEquals(setOf("id", "text", "note", "addedAt"), item.keys().asSequence().toSet())
        assertEquals(candles.id, item.getString("id"))
        assertEquals(candles.addedAt, item.getLong("addedAt"))
        val note = saved.getJSONArray("shoppingNotes").getJSONObject(0)
        assertEquals(setOf("key", "text"), note.keys().asSequence().toSet())
        assertEquals("spinach", note.getString("key"))

        // Onto an empty phone.
        val text = BackupStore.build(context)
        context.filesDir.listFiles()?.forEach { it.delete() }
        resetSingletons()
        val result = BackupStore.restore(context, text)
        assertTrue(result.ok)
        assertEquals(2, result.added)
        val back = repo()
        back.load()
        assertEquals(listOf(candles.copy(note = "the tall ones")), back.addedItems.value)
        assertEquals(mapOf("spinach" to "baby leaves"), back.notes.value)
    }

    @Test
    fun `a phone with nothing added writes neither key`() {
        val saved = JSONObject(BackupStore.build(context)).getJSONObject("data")
        assertFalse(saved.has("shoppingItems"))
        assertFalse(saved.has("shoppingNotes"))
    }

    @Test
    fun olderBackupNeverDeletesAnItem() = runTest {
        val r = repo()
        r.addItems(listOf("Foil"))
        r.setLineNote("spinach", "baby leaves")
        val foil = r.addedItems.value.single()

        // A file written before these keys: everything restores as it did, nothing goes.
        assertTrue(BackupStore.restore(context, file(JSONObject().put("recipes", JSONArray()))).ok)
        // A file that has other lines, and the same note key with other words: the phone's wins.
        val other = JSONObject()
            .put("shoppingItems", JSONArray()
                .put(JSONObject().put("id", foil.id.uppercase()).put("text", "Not foil").put("addedAt", 1))
                .put(JSONObject().put("id", "B2C3").put("text", "Candles")))
            .put("shoppingNotes", JSONArray().put(JSONObject().put("key", "spinach").put("text", "any")))
        val before = System.currentTimeMillis()
        assertEquals(1, BackupStore.restore(context, file(other)).added)

        val items = repo().addedItems.value
        assertEquals("the phone's copy wins, matched case-insensitively", "Foil", items.first { it.id == foil.id }.text)
        val candles = items.first { it.text == "Candles" }
        assertEquals("ids are stored lowercase", "b2c3", candles.id)
        assertTrue("a missing addedAt reads as the restore", candles.addedAt >= before)
        assertEquals("baby leaves", repo().notes.value["spinach"])
        assertEquals(2, items.size)
    }

    @Test
    fun `junk entries are skipped, never fail the import`() = runTest {
        val junk = JSONObject()
            .put("shoppingItems", JSONArray()
                .put(JSONObject().put("text", "no id"))
                .put(JSONObject().put("id", "x1").put("text", "  "))
                .put(JSONObject().put("id", 7).put("text", "a number for an id"))
                .put("not an object")
                .put(JSONObject().put("id", "x2").put("text", "Good").put("note", " ").put("addedAt", "soon")))
            .put("shoppingNotes", JSONArray()
                .put(JSONObject().put("key", "").put("text", "blank key"))
                .put(JSONObject().put("key", "rice").put("text", ""))
                .put(JSONObject().put("key", "rice").put("text", "brown")))
        val result = BackupStore.restore(context, file(junk))
        assertTrue(result.ok)
        assertEquals(2, result.added)
        val good = repo().addedItems.value.single()
        assertEquals("Good", good.text)
        assertNull("a blank note is no note", good.note)
        assertEquals(mapOf("rice" to "brown"), repo().notes.value)
    }

    // MARK: - Nothing reaches a link

    @Test
    fun planLinkByteIdenticalWithNotesAndItems() = runTest {
        // LIFT sends one link, the coach share link. The list is never in it.
        val before = CoachShareFixture.canonical(CoachShareFixture.buildToday(context).substringAfter('#'))
        resetSingletons()
        val r = repo()
        r.addItems(listOf("Birthday candles"))
        r.setItemNote(r.addedItems.value.single().id, "the tall ones")
        r.setLineNote("spinach", "baby leaves")
        r.setChecked(r.addedItems.value.single().tickKey, true)
        resetSingletons()
        val after = CoachShareFixture.canonical(CoachShareFixture.buildToday(context).substringAfter('#'))
        assertEquals(before, after)
    }

    // MARK: - Share and Print text

    private fun resourceBytes(name: String) =
        javaClass.classLoader!!.getResourceAsStream("fixtures/$name")!!.readBytes()

    @Test
    fun `the shopping text fixture is the kit's bytes`() {
        val sum = String(resourceBytes("shopping-text-cases.sha256"), Charsets.UTF_8).trim()
        assertTrue(sum.matches(Regex("[0-9a-f]{64}")))
        val actual = MessageDigest.getInstance("SHA-256").digest(resourceBytes("shopping-text-cases.json"))
            .joinToString("") { "%02x".format(it) }
        assertEquals(
            "shopping-text-cases.json does not match its .sha256. Copy dugcanlift-kit/data/" +
                "shopping-text-cases.json AND shopping-text-cases.sha256 over together; never edit either here.",
            sum, actual
        )
    }

    /**
     * Every ungrouped fixture case through this app's own path: its lines as derived or added rows
     * (a line with amounts or unparsed text is derived; a bare one is added) through
     * [ShoppingRows.text]. Grouped cases wait for ReciMe's aisles; the kit tests those.
     */
    @Test
    fun shoppingTextMatchesFixture() {
        val table = JSONObject(String(resourceBytes("shopping-text-cases.json"), Charsets.UTF_8))
        val cases = table.getJSONArray("cases").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val ungrouped = cases.filter { !it.getBoolean("grouped") }
        assertTrue(ungrouped.size >= 3)
        ungrouped.forEach { c ->
            val checked = mutableSetOf<String>()
            var at = 0L
            val rows = c.getJSONArray("sections").let { s -> (0 until s.length()).map { s.getJSONObject(it) } }
                .flatMap { section ->
                    section.getJSONArray("lines").let { l -> (0 until l.length()).map { l.getJSONObject(it) } }
                }
                .mapIndexed { i, line ->
                    val name = line.getString("name")
                    val amounts = line.getJSONObject("amounts").let { o -> o.keys().asSequence().associateWith { o.getDouble(it) } }
                    val unparsed = line.getJSONArray("unparsed").let { u -> (0 until u.length()).map { u.getString(it) } }
                    val note = if (line.isNull("note")) null else line.getString("note")
                    val row: ShoppingRow = if (amounts.isEmpty() && unparsed.isEmpty()) {
                        ShoppingRow.Added(AddedShoppingItem(id = "id$i", text = name, note = note, addedAt = at++))
                    } else {
                        ShoppingRow.Derived(ShoppingListLine("key$i", name, amounts, unparsed), note)
                    }
                    if (line.getBoolean("checked")) checked += row.tickKey
                    row
                }
            // The fixture's own order is the screen's order here: text() never re-sorts.
            assertEquals(c.getString("id"), c.getString("text"), ShoppingRows.text(rows, checked))
        }
    }

    @Test
    fun `a long list runs onto a second page with no line lost`() {
        val rows = (1..80).map { ShoppingRow.Added(AddedShoppingItem(id = "i$it", text = "Item $it", note = "note $it", addedAt = it.toLong())) }
        val lines = TextPrintout.lines(ShoppingRows.text(rows, emptySet()))
        assertEquals(1 + 80 * 2, lines.size)
        val pages = TextPrintout.paginate(lines.map { 13f }, lines.map { it.before })
        assertTrue(pages.size > 1)
        assertEquals(lines.indices.toList(), pages.flatten())
    }

    // MARK: - Scan

    private val snacks = listOf(
        RoadFoodItem(id = "s1", name = "Oikos Plain Nonfat Greek Yogurt", brand = "Oikos", barcode = "036632027146"),
        RoadFoodItem(id = "s2", name = "Mystery Bar", barcode = "0857777004263")
    )

    @Test
    fun scanMissAddsNothing() = runTest {
        val r = repo()
        assertFalse(ShoppingScan.add(r, snacks, "5901234123457"))
        assertFalse(ShoppingScan.add(r, snacks, ""))
        assertTrue(r.addedItems.value.isEmpty())
        assertEquals("Not in the offline food list. Type it instead.", ShoppingRows.SCAN_MISS)
    }

    @Test
    fun `a scanned product is added by name and brand, whatever the code's length`() = runTest {
        val r = repo()
        // The EAN-13 of a UPC-A, and a code the file writes with a leading zero.
        assertTrue(ShoppingScan.add(r, snacks, "0036632027146"))
        assertTrue(ShoppingScan.add(r, snacks, "857777004263"))
        assertEquals(listOf("Oikos Plain Nonfat Greek Yogurt, Oikos", "Mystery Bar"), r.addedItems.value.map { it.text })
    }

    @Test
    fun `the bundled snacks carry their brands`() {
        // Read from the source tree, as RoadFoodTest reads it: unit tests have no merged assets.
        val data = parseRoadFood(java.io.File("src/main/assets/${RoadFoodStore.ASSET}").readText())
        val jerky = ShoppingScan.find(data.snacks, "017082877727")!!
        assertEquals("Jack Link's", jerky.brand)
    }

    // MARK: - Scan reads remembered foods, then the USDA database, then Road Food

    private val flakes = Per100(357.0, 7.0, 84.0, 0.4)
    private val rememberedFlakes = RememberedFood("36000291452", "My corn flakes", "Home", flakes, null, 1, 1)
    private val usdaFlakes = BrandedProduct("Corn flakes", "Acme", flakes, 30.0, perMilliliter = false)
    private val usdaCola = BrandedProduct("Cola", null, flakes, null, perMilliliter = true)

    private fun lookup(
        code: String,
        remembered: RememberedFood? = null,
        branded: Map<String, BrandedProduct> = emptyMap(),
        symbology: Symbology? = null,
        asked: MutableList<String> = mutableListOf()
    ) = ShoppingScan.lookup(
        code, snacks, symbology,
        remembered = { c -> asked.add("remembered:$c"); remembered?.takeIf { it.code == c } },
        branded = { b -> asked.add("branded:${b.normalised}"); branded[b.normalised] }
    )

    @Test
    fun `a remembered food answers first, by name and brand`() {
        val asked = mutableListOf<String>()
        assertEquals(
            "My corn flakes, Home",
            lookup("036000291452", rememberedFlakes, mapOf("36000291452" to usdaFlakes), asked = asked)
        )
        assertEquals("the database is not even opened", listOf("remembered:36000291452"), asked)
    }

    @Test
    fun `then the USDA database, in any of the code's spellings, and a drink or a brandless food by name alone`() {
        val db = mapOf("36000291452" to usdaFlakes, "4006381333931" to usdaCola)
        listOf("036000291452", "0036000291452", "00036000291452").forEach {
            assertEquals(it, "Corn flakes, Acme", lookup(it, branded = db))
        }
        assertEquals("Cola", lookup("4006381333931", branded = db))
    }

    @Test
    fun `then the Road Food snacks, which still answer when the first two do not know the code`() {
        // 036632027146 is a real UPC-A (check digit passes): asked of both before the snacks.
        val asked = mutableListOf<String>()
        assertEquals("Oikos Plain Nonfat Greek Yogurt, Oikos", lookup("036632027146", asked = asked))
        assertEquals(listOf("remembered:36632027146", "branded:36632027146"), asked)
        // A code that is not a retail barcode (a snack file's own short code, or a misread) is only
        // looked for among the snacks, as it always was, and never offered to the other two.
        asked.clear()
        val odd = listOf(RoadFoodItem(id = "s9", name = "House bar", barcode = "12345"))
        assertEquals("House bar", ShoppingScan.lookup(
            "12345", odd, remembered = { asked.add(it); null }, branded = { asked.add(it.normalised); null }
        ))
        assertTrue("an unclean code is never offered to the other two", asked.isEmpty())
    }

    @Test
    fun `the first source to know a code wins over a later one`() {
        // The snack's code is also in the database: the database's wording is what is added.
        val usda = BrandedProduct("Greek yogurt", "Oikos", flakes, null, false)
        assertEquals("Greek yogurt, Oikos", lookup("036632027146", branded = mapOf("36632027146" to usda)))
    }

    @Test
    fun `a miss in all three adds nothing, and the words are the same`() = runTest {
        val r = repo()
        assertEquals(null, lookup("5901234123457", branded = emptyMap()))
        assertFalse(ShoppingScan.add(r, snacks, "5901234123457", null, { null }, { null }))
        assertFalse(ShoppingScan.add(r, snacks, "not a code", null, { null }, { null }))
        assertTrue(r.addedItems.value.isEmpty())
        assertEquals("Not in the offline food list. Type it instead.", ShoppingRows.SCAN_MISS)
    }

    @Test
    fun `a scanned database food is added as one line`() = runTest {
        val r = repo()
        assertTrue(ShoppingScan.add(r, snacks, "0036000291452", Symbology.EAN13, { null }, { usdaFlakes }))
        assertEquals(listOf("Corn flakes, Acme"), r.addedItems.value.map { it.text })
    }

    @Test
    fun `scan makes no request`() {
        val source = java.io.File("src/main/java/com/dugcanlift/macrocalc/data/ShoppingAdditions.kt").readText()
        assertFalse(source.contains("FoodSearch"))
        assertFalse(source.contains("HttpURLConnection"))
    }
}

package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.ShoppingAisle
import com.dugcanlift.kit.ShoppingAmountFormat
import com.dugcanlift.kit.ShoppingListText
import com.dugcanlift.macrocalc.KitWords
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The shopping list you can write on (LIFT superproject spec `2026-11-13-dough-and-shopping-list-
 * design.md` section 1, plan `2026-11-29-dough-and-shopping-list.md` Phase B). The derived lines
 * still come and go with the plan; what the person adds stays until they remove it.
 */

/**
 * A line the person typed, scanned, or added from a recipe. Only text: "2 lb chicken" is the
 * text, and nothing parses it. [note] is part of the line. [id] is lowercase, as every build
 * writes it, and [addedAt] is epoch milliseconds, which orders lines of the same name.
 */
data class AddedShoppingItem(
    val id: String = UUID.randomUUID().toString().lowercase(),
    val text: String,
    val note: String? = null,
    val addedAt: Long = System.currentTimeMillis()
) {
    /** Its tick in the same check table the derived lines use, so it never ticks one of them. */
    val tickKey: String get() = ShoppingRows.addedTickKey(id)
}

/**
 * A note on a derived line, keyed by [ShoppingListLine.key] exactly as the line's tick is, never
 * re-normalised here. It follows the line while the plan still makes it, and is simply not shown,
 * never deleted, while it does not.
 */
data class ShoppingNote(val itemKey: String, val text: String)

/** One row of the list on screen, and in Share and Print: derived from the plan, or added. */
sealed class ShoppingRow {
    abstract val name: String
    abstract val tickKey: String
    abstract val note: String?

    /**
     * Where in a shop it is. The one place this build decides a row's aisle: the screen, Share and
     * Print and the watch's list all read it. Derived each time, never stored, and a note never
     * decides it.
     */
    abstract val aisle: ShoppingAisle

    data class Derived(val line: ShoppingListLine, override val note: String?) : ShoppingRow() {
        override val name: String get() = line.displayName
        override val tickKey: String get() = line.key
        override val aisle: ShoppingAisle get() = line.aisle
    }

    /** An added line's aisle is the kit's matcher on the item its own text parses to; no item is Other. */
    data class Added(
        val item: AddedShoppingItem,
        override val aisle: ShoppingAisle = ShoppingAisle.ofAddedText(item.text)
    ) : ShoppingRow() {
        override val name: String get() = item.text
        override val tickKey: String get() = item.tickKey
        override val note: String? get() = item.note
    }
}

object ShoppingRows {

    const val ADDED_PREFIX = "added:"

    fun addedTickKey(id: String): String = ADDED_PREFIX + id.lowercase()

    /**
     * Derived and added lines as one list, sorted by lowercased name. When the names are equal the
     * derived line comes first, then the added lines by [AddedShoppingItem.addedAt]. A note on a
     * derived line shows only while the plan still makes that line.
     */
    fun merge(
        derived: List<ShoppingListLine>,
        added: List<AddedShoppingItem>,
        notes: Map<String, String>
    ): List<ShoppingRow> {
        val rows = derived.map { ShoppingRow.Derived(it, notes[it.key]) } + added.map { ShoppingRow.Added(it) }
        return rows.sortedWith(
            compareBy<ShoppingRow> { it.name.lowercase() }
                .thenBy { if (it is ShoppingRow.Derived) 0 else 1 }
                .thenBy { (it as? ShoppingRow.Added)?.item?.addedAt ?: 0L }
        )
    }

    /**
     * The rows under their aisles, in the kit's aisle order, an empty aisle left out. Within an
     * aisle the list keeps its own order ([merge]'s: lowercased name, the derived line first, then
     * added lines by when they were added). Grouping changes no number, tick or amount.
     */
    fun grouped(rows: List<ShoppingRow>): List<Pair<ShoppingAisle, List<ShoppingRow>>> =
        ShoppingAisle.grouped(rows) { it.aisle }

    /**
     * The list as Share and Print give it: the kit's [ShoppingListText], in the order the screen
     * shows. With "Group by aisle" on, one section per non-empty aisle under the aisle's heading
     * and `grouped: true`; off, one section and `grouped: false`. Notes are in it; they never reach
     * a link.
     */
    fun text(rows: List<ShoppingRow>, checked: Set<String>, groupByAisle: Boolean = false): String =
        if (groupByAisle) {
            ShoppingListText.text(
                grouped(rows).map { (aisle, inAisle) ->
                    ShoppingListText.Section(KitWords.aisle(aisle), inAisle.map { line(it, checked) })
                },
                grouped = true,
                words = KitWords.shoppingText
            )
        } else {
            ShoppingListText.text(
                listOf(ShoppingListText.Section(null, rows.map { line(it, checked) })),
                grouped = false,
                words = KitWords.shoppingText
            )
        }

    /** The "Group by aisle" switch's words. */
    val GROUP_BY_AISLE: String get() = L10n.s(R.string.shop_group_by_aisle)

    private fun line(row: ShoppingRow, checked: Set<String>) = when (row) {
        is ShoppingRow.Derived -> ShoppingListText.Line(
            name = row.name,
            amounts = row.line.amounts,
            unparsed = row.line.unparsed,
            checked = row.tickKey in checked,
            note = row.note
        )
        is ShoppingRow.Added -> ShoppingListText.Line(
            name = row.name,
            checked = row.tickKey in checked,
            note = row.note
        )
    }

    /**
     * An "Add ingredients to the list" line's text, dugcanlift-kit's `ShoppingList.addedItemText`:
     * a line with amounts reads its name, ", " and the amounts ([ShoppingAmountFormat.label]) with
     * any text that never parsed after " + " -- "Chicken thigh, 600 g", "Flour, 200 g + a handful".
     * Unparsed text that only repeats the line's name (trimmed, in any case) is left out, the rule
     * the kit's `ShoppingListText` follows (liftcore 1.12.1), so "1 tbsp olive oil" plus a bare
     * "olive oil" reads "olive oil, 1 tbsp" here and on the list. A line with no amounts is its
     * name alone, even when it carries unparsed text, so "salt to taste" is never written twice.
     */
    fun addedItemText(line: ShoppingListLine): String {
        if (line.amounts.isEmpty()) return line.displayName
        val name = folded(line.displayName)
        val parts = listOf(ShoppingAmountFormat.label(line.amounts)) + line.unparsed.filter { folded(it) != name }
        return "${line.displayName}, ${parts.joinToString(" + ")}"
    }

    /** The kit's `ShoppingListText` comparison: trimmed and lowercased, in the root locale. */
    private fun folded(text: String): String = text.trim().lowercase(Locale.ROOT)

    /** "Added 1 item to the list" / "Added {n} items to the list". */
    fun addedMessage(count: Int): String =
        L10n.p(R.plurals.shop_added, count, count)

    /** What a Scan that finds nothing says. Nothing is added. */
    val SCAN_MISS: String get() = L10n.s(R.string.shop_scan_miss)

    /** The footnote under Clear ticks. */
    val CLEAR_TICKS_FOOTNOTE: String get() = L10n.s(R.string.shop_clear_ticks_footnote)
}

/* ---------- on disk and in a backup: the same field names ---------- */

/** `{id, text, note?, addedAt}`: BACKUP-FORMAT's `shoppingItems` entry, and this app's file. */
internal fun AddedShoppingItem.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("text", text)
    .apply { note?.let { put("note", it) } }
    .put("addedAt", addedAt)

/**
 * One `shoppingItems` entry, or null when it is junk: no id or blank text is skipped, never a
 * failed import. Ids are read case-insensitively (stored lowercase), a blank note is no note, and a
 * missing or unreadable `addedAt` reads as [now], the moment of the restore.
 */
internal fun addedShoppingItemFromJson(o: JSONObject, now: Long): AddedShoppingItem? {
    val id = (o.opt("id") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val text = (o.opt("text") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val note = (o.opt("note") as? String)?.trim()?.takeIf { it.isNotEmpty() }
    val addedAt = (o.opt("addedAt") as? Number)?.toDouble()?.takeIf { it.isFinite() }?.toLong() ?: now
    return AddedShoppingItem(id = id.lowercase(), text = text, note = note, addedAt = addedAt)
}

/** `{key, text}`: BACKUP-FORMAT's `shoppingNotes` entry, and this app's file. */
internal fun ShoppingNote.toJson(): JSONObject = JSONObject().put("key", itemKey).put("text", text)

/** One `shoppingNotes` entry, or null when its key or text is blank. The key is kept as written. */
internal fun shoppingNoteFromJson(o: JSONObject): ShoppingNote? {
    val key = (o.opt("key") as? String)?.takeIf { it.isNotBlank() } ?: return null
    val text = (o.opt("text") as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return ShoppingNote(key, text)
}

/* ---------- Scan ---------- */

/**
 * Scan beside Add: the existing barcode scanner (ZXing, on the device) read the way the food log's
 * scan reads a code: foods the person remembered, then the bundled USDA branded foods, then the
 * bundled Road Food snacks, which have barcodes of their own. **Never Open Food Facts**: nothing
 * in the shopping list makes a request. A hit adds "{name}, {brand}"; a miss adds nothing.
 */
object ShoppingScan {

    /** Digits only, leading zeros dropped, so a UPC-A, its EAN-13 and its GTIN-14 are one code. */
    fun normalise(code: String): String = code.filter { it.isDigit() }.trimStart('0')

    /** The snack carrying [code], or null. */
    fun find(snacks: List<RoadFoodItem>, code: String): RoadFoodItem? {
        val wanted = normalise(code)
        if (wanted.isEmpty()) return null
        return snacks.firstOrNull { item -> item.barcode?.let(::normalise) == wanted }
    }

    /** "{name}, {brand}", or the name alone when there is no brand. */
    fun itemText(item: RoadFoodItem): String = itemText(item.name, item.brand)

    /** "{name}, {brand}", or the name alone when there is no brand. */
    fun itemText(name: String, brand: String?): String {
        val brandText = brand?.trim().orEmpty()
        return if (brandText.isEmpty()) name.trim() else "${name.trim()}, $brandText"
    }

    /**
     * The line [code] adds, or null on a miss. The three sources in order, and the first to know
     * the code answers, as in [BarcodeLookup]. A code that does not pass the barcode check digit
     * (a misread, or a snack file's own spelling) is only looked for among the snacks, as it
     * always was, so it can never match a remembered food or a database row by accident.
     * [branded] opens the database, so call this off the main thread.
     */
    fun lookup(
        code: String,
        snacks: List<RoadFoodItem>,
        symbology: Symbology? = null,
        remembered: (String) -> RememberedFood? = { null },
        branded: (Barcode) -> BrandedProduct? = { null }
    ): String? {
        Barcode.read(code, symbology)?.let { barcode ->
            remembered(barcode.normalised)?.let { return itemText(it.name, it.brand) }
            branded(barcode)?.let { return itemText(it.name, it.brand) }
        }
        return find(snacks, code)?.let(::itemText)
    }

    /** Adds the scanned product, or nothing at all on a miss. Returns whether it added a line. */
    suspend fun add(
        repo: RecipeRepository,
        snacks: List<RoadFoodItem>,
        code: String,
        symbology: Symbology? = null,
        remembered: (String) -> RememberedFood? = { null },
        branded: (Barcode) -> BrandedProduct? = { null }
    ): Boolean {
        val text = lookup(code, snacks, symbology, remembered, branded) ?: return false
        repo.addItems(listOf(text))
        return true
    }
}

/* ---------- Add ingredients to the list ---------- */

/**
 * A recipe's ingredients as added lines: [ShoppingList.forRecipe], the aggregator the plan's list
 * uses, at the stepper's servings, each line in [ShoppingRows.addedItemText]'s words. So a recipe
 * added at 2 servings reads what the plan's list reads for a meal of it at 2 servings.
 */
object AddIngredients {

    const val STEP = 0.5

    fun up(servings: Double): Double = servings + STEP

    /** Never under [STEP]. */
    fun down(servings: Double): Double = maxOf(STEP, servings - STEP)

    fun texts(recipe: Recipe, servings: Double): List<String> =
        ShoppingList.forRecipe(recipe, servings).map(ShoppingRows::addedItemText)

    /** Whether the recipe has anything to add: one non-optional ingredient line at least. */
    fun canAdd(recipe: Recipe): Boolean = recipe.ingredients.any { !it.optional && it.rawText.isNotBlank() }
}

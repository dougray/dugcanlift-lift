package com.dugcanlift.macrocalc.data

import android.database.sqlite.SQLiteDatabase
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Finding a food by name on the phone: `LIKE` over the bundled database (Android's SQLite has no
 * FTS5, so the file's `search` table is not used) and the remembered foods ([NameSearch]).
 */
@RunWith(RobolectricTestRunner::class)
class NameSearchTest {

    private val flakes = Per100(357.0, 7.0, 84.0, 0.4)

    /** The database's own shape (format 1), with a handful of rows to rank. */
    private fun sample(extra: List<Triple<Long, String, Int?>> = emptyList()): BrandedFoods {
        val file = File.createTempFile("sample", ".db").apply { delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL) WITHOUT ROWID")
            db.execSQL("CREATE TABLE brands (id INTEGER PRIMARY KEY, name TEXT NOT NULL)")
            db.execSQL(
                "CREATE TABLE products (code INTEGER PRIMARY KEY, name TEXT NOT NULL, brand INTEGER, " +
                    "kcal INTEGER NOT NULL, protein INTEGER NOT NULL, carbs INTEGER NOT NULL, fat INTEGER NOT NULL, " +
                    "fiber INTEGER, sugar INTEGER, satfat INTEGER, sodium INTEGER, serving INTEGER, " +
                    "ml INTEGER NOT NULL DEFAULT 0)"
            )
            db.execSQL("INSERT INTO meta VALUES ('released','2026-10-29')")
            db.execSQL("INSERT INTO brands VALUES (1,'Chobani'), (2,'Trader Joe''s'), (3,'Acme'), (4,'Greek Gods')")
            fun row(code: Long, name: String, brand: Int?, ml: Int = 0) = db.execSQL(
                "INSERT INTO products VALUES (?,?,?,1000,100,100,100,NULL,NULL,NULL,NULL,1500,?)",
                arrayOf<Any?>(code, name, brand, ml)
            )
            row(1001, "Plain Greek Yogurt Cup", 1)
            row(1002, "Greek Yogurt", 2)
            row(1003, "GREEK YOGURT WITH HONEY", 3)
            row(1004, "Yogurt, Greek style", 3)
            row(1005, "Strawberry Yogurt", 4) // brand has "greek", name has "yogurt"
            row(1006, "Greek Salad Dressing", 3)
            row(1007, "100% Juice", 3)
            row(1008, "Juice_Box", 3)
            row(1009, "Cola", null, ml = 1)
            row(1010, "Joe's Cola", 2, ml = 1)
            row(1011, "Greek honey yogurt", 3)
            extra.forEach { (code, name, brand) -> row(code, name, brand) }
            db.execSQL("PRAGMA application_id = ${0x4C494654}")
            db.version = 1
        }
        return BrandedFoods.open(file)!!
    }

    private fun names(query: String, db: BrandedFoods = sample()) = db.search(query).map { it.product.name }

    @Test fun `every word must match the name or the brand, in any order, ignoring case`() {
        assertEquals(6, names("greek yogurt").size)
        assertEquals(names("greek yogurt").toSet(), names("  YOGURT   GREEK ").toSet())
        assertEquals(names("greek yogurt").toSet(), names("YOGURT, greek!").toSet())
        // A brand word counts: Chobani is the brand, not in the name.
        assertEquals(listOf("Plain Greek Yogurt Cup"), names("chobani yogurt"))
        // Every word, not any: salad is only in one name.
        assertEquals(listOf("Greek Salad Dressing"), names("greek salad"))
    }

    @Test fun `a name that starts with what was typed ranks first, then the first word, then the rest, each shorter first`() {
        assertEquals(
            listOf(
                "Greek Yogurt",             // starts with "greek yogurt", 12 characters
                "GREEK YOGURT WITH HONEY",  // starts with it, 23
                "Greek honey yogurt",       // starts with "greek" only
                "Strawberry Yogurt",        // contains both (the brand has greek), 17
                "Yogurt, Greek style",      // 19
                "Plain Greek Yogurt Cup"    // 22
            ),
            names("greek yogurt")
        )
    }

    @Test fun `a hit is the same product a barcode gives`() {
        val db = sample()
        val hit = db.search("joe's cola").single()
        assertEquals("1010", hit.code)
        assertEquals(hit.product, db.find(Barcode(hit.code, hit.code)))
        assertEquals("Trader Joe's", hit.product.brand)
        assertTrue(hit.product.perMilliliter)
        assertEquals(100.0, hit.product.per100.calories, 1e-9)
        val named = NameSearch.branded(listOf(hit), db.released).single()
        assertEquals("Joe's Cola (Trader Joe's)", named.displayName)
        assertEquals("2026-10-29", named.released)
        assertTrue(named.perMilliliter)
        assertEquals(150.0, named.serving!!, 1e-9)
        assertEquals("Cola", NameSearch.displayName("Cola", null))
    }

    @Test fun `at most 25 come back, and a limit is honored`() {
        val many = (2000L until 2060L).map { Triple(it, "Oat bar $it", 3) }
        val db = sample(many)
        assertEquals(25, db.search("oat bar").size)
        assertEquals(3, db.search("oat bar", limit = 3).size)
        assertEquals(60, sample(many).search("oat bar", limit = 100).size)
        assertTrue(db.search("oat bar", limit = 0).isEmpty())
    }

    @Test fun `empty, blank and junk input find nothing and never the whole database`() {
        val db = sample()
        listOf("", "   ", "%", "_", "\\", "'", "\"", "a", "--", ",,", "!!", "% %", "x").forEach {
            assertEquals("'$it'", emptyList<BrandedHit>(), db.search(it))
        }
        assertTrue(NameSearch.words("").isEmpty())
        assertTrue(NameSearch.words(" , ; ").isEmpty())
    }

    @Test fun `LIKE's own characters and quotes are literal text, not patterns or SQL`() {
        val db = sample()
        assertEquals(listOf("100% Juice"), names("100%", db)) // the edge punctuation is dropped
        assertTrue("an inner % is not a wildcard", names("10%0", db).isEmpty())
        assertEquals(listOf("Juice_Box"), names("juice_box", db))
        assertTrue("an inner _ is not a wildcard", names("ju_ce", db).isEmpty())
        assertTrue(names("%%", db).isEmpty())
        assertEquals(listOf("Joe's Cola"), names("joe's cola", db))
        assertEquals(listOf("Joe's Cola"), names("Joe\u2019s cola", db))
        // An injection attempt is just words that match nothing, and the table is still there.
        assertTrue(names("x'; DROP TABLE products; --", db).isEmpty())
        assertEquals(1, names("cola", db).size - 1)
    }

    @Test fun `words are split, trimmed of punctuation and bounded`() {
        assertEquals(listOf("greek", "yogurt"), NameSearch.words("  Greek,  yogurt! "))
        assertEquals(listOf("joe's", "7-up"), NameSearch.words("Joe's 7-up"))
        assertEquals(listOf("greek"), NameSearch.words("greek greek"))
        assertEquals(8, NameSearch.words("a1 b2 c3 d4 e5 f6 g7 h8 i9 j0").size)
        // A single character is not enough on its own, but can narrow a longer word.
        assertTrue(NameSearch.words("7").isEmpty())
        assertEquals(listOf("7", "up"), NameSearch.words("7 up"))
        assertEquals("100\\%", NameSearch.likeEscaped("100%"))
        assertEquals("a\\_b\\\\c", NameSearch.likeEscaped("a_b\\c"))
    }

    // MARK: - remembered foods

    private fun mine(code: String, name: String, brand: String? = null, serving: Double? = null) =
        RememberedFood(code, name, brand, flakes, serving, 1, 1)

    @Test fun `remembered foods that match are found by name and brand, ranked like the database`() {
        val foods = listOf(
            mine("111", "Homemade greek yogurt bowl"),
            mine("222", "Greek yogurt", "Acme", serving = 170.0),
            mine("333", "Corn flakes")
        )
        val hits = NameSearch.remembered(foods, "greek yogurt")
        assertEquals(listOf("Greek yogurt (Acme)", "Homemade greek yogurt bowl"), hits.map { it.displayName })
        assertTrue(hits.all { it.remembered && !it.perMilliliter && it.released == null })
        assertEquals(170.0, hits[0].serving!!, 0.0)
        assertEquals("222", hits[0].barcode.normalised)
        assertEquals(listOf("Greek yogurt (Acme)"), NameSearch.remembered(foods, "acme").map { it.displayName })
        assertTrue(NameSearch.remembered(foods, "%").isEmpty())
        assertTrue(NameSearch.remembered(foods, "").isEmpty())
    }

    @Test fun `remembered foods come first, and the database does not repeat a code they hold`() {
        val db = sample()
        val foods = listOf(mine("1002", "My own Greek yogurt", brand = "Me"))
        val hits = NameSearch.search("greek yogurt", foods, db)
        assertEquals("My own Greek yogurt (Me)", hits.first().displayName)
        assertTrue(hits.first().remembered)
        assertEquals(1, hits.count { it.barcode.normalised == "1002" })
        assertFalse(hits.drop(1).any { it.remembered })
        assertEquals(6, hits.size)
    }

    @Test fun `a phone without the database still finds what the person remembered, and the cap is 25 in all`() {
        val foods = (1..30).map { mine("9$it", "Protein shake $it") }
        val hits = NameSearch.search("protein shake", foods, database = null)
        assertEquals(25, hits.size)
        assertTrue(hits.all { it.remembered })
        val mixed = NameSearch.search("oat bar", foods + mine("5", "Oat bar mine"), sample((3000L until 3040L).map { Triple(it, "Oat bar $it", 3) }))
        assertEquals(25, mixed.size)
        assertEquals("Oat bar mine", mixed.first().displayName)
    }

    @Test fun `a name search never reaches the barcode lookup's unknown case`() {
        assertNull(sample().find(Barcode("1", "1")))
    }

    @Test fun `the bundled database answers a real name, ranked, capped and quick enough`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = BrandedFoods.open(BrandedFoods.install(context)!!)!!
        val started = System.nanoTime()
        val found = db.search("greek yogurt")
        val millis = (System.nanoTime() - started) / 1_000_000
        assertEquals(25, found.size)
        assertTrue(found.first().product.name.lowercase().startsWith("greek yogurt"))
        // Shorter names first within the same kind of match.
        val starting = found.takeWhile { it.product.name.lowercase().startsWith("greek yogurt") }
        assertEquals(starting.sortedBy { it.product.name.length }.map { it.code }, starting.map { it.code })
        assertTrue("took ${millis} ms", millis < 5_000)
        // A hit is the very product its own barcode gives.
        found.take(3).forEach { assertEquals(it.product, db.find(Barcode(it.code, it.code))) }
        // Typing only a brand finds that brand's products; junk finds nothing.
        assertTrue(db.search("chobani").isNotEmpty())
        assertTrue(db.search("%").isEmpty())
        assertTrue(db.search("zzzzqqqq").isEmpty())
    }
}

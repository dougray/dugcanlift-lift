package com.dugcanlift.macrocalc.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Reading the barcode database (dugcanlift-kit data/README.md, "Branded foods", format 1). */
@RunWith(RobolectricTestRunner::class)
class BrandedFoodsTest {

    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    private fun sample(applicationId: Int = 0x4C494654): File {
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
            db.execSQL("INSERT INTO brands VALUES (1,'Acme')")
            db.execSQL("INSERT INTO products VALUES (36000291452,'Corn flakes',1,3571,75,840,4,30,NULL,NULL,7290,300,0)")
            db.execSQL("INSERT INTO products VALUES (4006381333931,'Cola',NULL,420,0,106,0,NULL,106,0,40,3550,1)")
            db.execSQL("PRAGMA application_id = $applicationId")
            db.version = 1
        }
        return file
    }

    private fun code(raw: String) = Barcode.read(raw)!!

    @Test fun `every spelling finds the one row, in tenths, with unknown left unknown`() {
        val foods = BrandedFoods.open(sample())!!
        listOf("036000291452", "0036000291452", "00036000291452").forEach {
            assertEquals("Corn flakes", foods.find(code(it))?.name)
        }
        val product = foods.find(code("036000291452"))!!
        assertEquals("Acme", product.brand)
        assertEquals(357.1, product.per100.calories, 1e-9)
        assertEquals(7.5, product.per100.proteinG, 1e-9)
        assertEquals(3.0, product.per100.fiberG!!, 1e-9)
        assertNull(product.per100.sugarG)
        assertEquals(729.0, product.per100.sodiumMg!!, 1e-9)
        assertEquals(30.0, product.serving!!, 1e-9)
        assertEquals(false, product.perMilliliter)
        assertEquals("2026-10-29", foods.released)
        val cola = foods.find(code("4006381333931"))!!
        assertTrue(cola.perMilliliter)
        assertNull(cola.brand)
        assertNull(foods.find(code("73513537")))
    }

    @Test fun `a file that is not this database is refused`() {
        assertNull(BrandedFoods.open(sample(applicationId = 7)))
        assertNull(BrandedFoods.open(File.createTempFile("junk", ".db").apply { writeText("not a database") }))
        assertNull(BrandedFoods.open(File(context.cacheDir, "missing.db")))
    }

    @Test fun `the bundled database installs outside any backup and replaces a half-written copy`() {
        val file = BrandedFoods.install(context)!!
        assertTrue(file.path.startsWith(context.noBackupFilesDir.path))
        val full = file.length()
        file.writeText("half")
        val again = BrandedFoods.install(context)!!
        assertEquals(full, again.length())
        assertEquals(listOf(again.name), again.parentFile!!.list()!!.toList())

        val foods = BrandedFoods.open(again)!!
        val cola = foods.find(code("049000000450"))
        assertNotNull(cola)
        assertTrue(cola!!.perMilliliter)
        assertEquals(0.0, cola.per100.calories, 0.0)
        assertEquals("2026-10-29", foods.released)
    }

    @Test fun `remembered beats the database, and the rest read as they should`() {
        val foods = BrandedFoods.open(sample())!!
        val mine = RememberedFood("36000291452", "Mine", null, Per100(1.0, 1.0, 1.0, 1.0), null, 1, 1)
        fun look(raw: String, remembered: RememberedFood? = null, branded: BrandedFoods? = foods) =
            BarcodeLookup.look(raw, null, { code -> remembered?.takeIf { it.code == code } }, { branded?.find(it) })

        assertEquals("Mine", (look("036000291452", mine) as BarcodeOutcome.Remembered).food.name)
        assertEquals("Corn flakes", (look("036000291452") as BarcodeOutcome.Branded).product.name)
        assertEquals("73513537", (look("73513537") as BarcodeOutcome.Unknown).barcode.normalised)
        assertTrue(look("036000291452", branded = null) is BarcodeOutcome.Unknown)
        assertEquals(BarcodeOutcome.DidNotScanCleanly, look("036000291453", mine))
    }
}

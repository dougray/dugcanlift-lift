package com.dugcanlift.macrocalc.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import org.json.JSONObject

/** A product from the bundled database. [serving] is in grams, or milliliters when [perMilliliter]. */
data class BrandedProduct(
    val name: String,
    val brand: String?,
    val per100: Per100,
    val serving: Double?,
    val perMilliliter: Boolean
)

/**
 * USDA's branded foods, bundled with the app (dugcanlift-kit data/README.md, "Branded foods").
 * The barcode is the primary key, figures are stored in tenths, and NULL is "not stated".
 *
 * Only `products`, `brands` and `meta` are read here. The file's `search` table is FTS5, which
 * Android's SQLite does not have: name search still uses Open Food Facts.
 */
class BrandedFoods private constructor(private val db: SQLiteDatabase, val released: String) {

    fun find(barcode: Barcode): BrandedProduct? = runCatching {
        db.rawQuery(
            "SELECT p.name, b.name, p.kcal, p.protein, p.carbs, p.fat, p.fiber, p.satfat, p.sugar, " +
                "p.sodium, p.serving, p.ml FROM products p LEFT JOIN brands b ON b.id = p.brand " +
                "WHERE p.code = ?",
            arrayOf(barcode.normalised)
        ).use { row ->
            if (!row.moveToFirst()) return@use null
            BrandedProduct(
                name = row.getString(0),
                brand = row.getString(1),
                per100 = Per100(
                    calories = row.tenths(2)!!,
                    proteinG = row.tenths(3)!!,
                    carbsG = row.tenths(4)!!,
                    fatG = row.tenths(5)!!,
                    fiberG = row.tenths(6),
                    saturatedFatG = row.tenths(7),
                    sugarG = row.tenths(8),
                    sodiumMg = row.tenths(9)
                ),
                serving = row.tenths(10),
                perMilliliter = row.getInt(11) == 1
            )
        }
    }.getOrNull()

    private fun Cursor.tenths(column: Int): Double? = if (isNull(column)) null else getLong(column) / 10.0

    companion object {
        private const val APPLICATION_ID = 0x4C494654
        private const val FORMAT = 1
        private var shared: BrandedFoods? = null

        /**
         * The bundled database, copied out on first use. Null when it cannot be (a full phone, a
         * damaged file): the code then reads as unknown and the person enters the food. Call off
         * the main thread, since the first call copies about 47 MB.
         */
        @Synchronized
        fun installed(context: Context): BrandedFoods? =
            shared ?: install(context.applicationContext)?.let(::open).also { shared = it }

        /**
         * SQLite cannot open a file inside an APK, so the asset is copied to the no-backup folder,
         * which neither a cloud backup nor a phone transfer takes. The copy is renamed into place
         * only when whole, so an interrupted one is never read.
         */
        internal fun install(context: Context): File? = runCatching {
            val manifest = JSONObject(context.assets.open("branded-foods.json").use { it.readBytes().decodeToString() })
            val db = manifest.getJSONObject("db")
            val folder = File(context.noBackupFilesDir, "branded-foods").apply { mkdirs() }
            val target = File(folder, db.getString("file"))
            if (target.length() != db.getLong("bytes")) {
                // An older release's copy goes first, so it is not holding the space this one needs.
                folder.listFiles()?.forEach { it.delete() }
                val partial = File(folder, "${target.name}.part")
                context.assets.open("branded-foods.db").use { input ->
                    partial.outputStream().use { input.copyTo(it) }
                }
                check(partial.length() == db.getLong("bytes") && partial.renameTo(target))
            }
            target
        }.getOrNull()

        internal fun open(file: File): BrandedFoods? = runCatching {
            if (!file.isFile) return null
            val db = SQLiteDatabase.openDatabase(
                file.path, null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS
            )
            val applicationId = db.rawQuery("PRAGMA application_id", null).use { it.moveToFirst(); it.getInt(0) }
            if (applicationId != APPLICATION_ID || db.version != FORMAT) {
                db.close()
                return null
            }
            val released = db.rawQuery("SELECT value FROM meta WHERE key = 'released'", null)
                .use { it.moveToFirst(); it.getString(0) }
            BrandedFoods(db, released)
        }.getOrNull()
    }
}

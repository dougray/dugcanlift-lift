package com.dugcanlift.macrocalc.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** A food's figures per 100 g, or per 100 ml for a drink. Null is "not known", never zero. */
data class Per100(
    val calories: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val fiberG: Double? = null,
    val saturatedFatG: Double? = null,
    val sugarG: Double? = null,
    val sodiumMg: Double? = null
)

/**
 * A food the person entered once against a barcode, so the next scan finds it. [code] is
 * [Barcode.normalised]. The person's answer beats the bundled database.
 */
data class RememberedFood(
    val code: String,
    val name: String,
    val brand: String?,
    val per100g: Per100,
    val servingGrams: Double?,
    val rememberedAt: Long,
    val updatedAt: Long
)

/**
 * The rules for remembered foods, with no Android in them. The JSON is the backup's
 * `data.rememberedBarcodes[]` (coach/BACKUP-FORMAT.md), and the device stores the same shape.
 */
object RememberedBarcodes {
    private const val MAX_DATE_MS = 8_640_000_000_000_000.0

    fun toJson(foods: List<RememberedFood>): JSONArray = JSONArray().apply {
        foods.sortedBy { it.code }.forEach { food ->
            val per = food.per100g
            put(JSONObject().apply {
                put("code", food.code)
                put("name", food.name)
                food.brand?.let { put("brand", it) }
                put("per100g", JSONObject().apply {
                    put("calories", per.calories)
                    put("proteinG", per.proteinG)
                    put("carbsG", per.carbsG)
                    put("fatG", per.fatG)
                    per.fiberG?.let { put("fiberG", it) }
                    per.saturatedFatG?.let { put("saturatedFatG", it) }
                    per.sugarG?.let { put("sugarG", it) }
                    per.sodiumMg?.let { put("sodiumMg", it) }
                })
                food.servingGrams?.let { put("servingGrams", it) }
                put("rememberedAt", food.rememberedAt)
                put("updatedAt", food.updatedAt)
            })
        }
    }

    /** A row that cannot be a food is skipped, never fatal to the file. */
    fun fromJson(rows: JSONArray): List<RememberedFood> =
        (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::read) }

    private fun read(row: JSONObject): RememberedFood? {
        val written = (row.opt("code") as? String) ?: return null
        if (!Barcode.checksOut(written)) return null
        val name = (row.opt("name") as? String)?.trim().orEmpty()
        if (name.isEmpty()) return null
        val per = row.optJSONObject("per100g") ?: return null
        fun amount(key: String): Double? =
            (per.opt(key) as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= 0.0 }

        val per100 = Per100(
            calories = amount("calories") ?: return null,
            proteinG = amount("proteinG") ?: return null,
            carbsG = amount("carbsG") ?: return null,
            fatG = amount("fatG") ?: return null,
            fiberG = amount("fiberG"),
            saturatedFatG = amount("saturatedFatG"),
            sugarG = amount("sugarG"),
            sodiumMg = amount("sodiumMg")
        )
        val updatedAt = date(row.opt("updatedAt"))
        return RememberedFood(
            code = written.trimStart('0'),
            name = name,
            brand = (row.opt("brand") as? String)?.trim()?.takeIf { it.isNotEmpty() },
            per100g = per100,
            servingGrams = (row.opt("servingGrams") as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0.0 },
            rememberedAt = date(row.opt("rememberedAt")) ?: updatedAt ?: 0L,
            updatedAt = updatedAt ?: 0L
        )
    }

    private fun date(value: Any?): Long? =
        (value as? Number)?.toDouble()?.takeIf { it.isFinite() && it >= -MAX_DATE_MS && it <= MAX_DATE_MS }?.toLong()

    /** By code, newest `updatedAt` wins, a tie keeps the device's: an older file undoes nothing. */
    fun merge(device: List<RememberedFood>, file: List<RememberedFood>): List<RememberedFood> {
        val byCode = LinkedHashMap<String, RememberedFood>()
        device.forEach { byCode[it.code] = it }
        file.forEach { incoming ->
            val held = byCode[incoming.code]
            if (held == null || incoming.updatedAt > held.updatedAt) byCode[incoming.code] = incoming
        }
        return byCode.values.toList()
    }

    /** [servingGrams] is the database's, kept when a product is corrected; a held one wins. */
    fun remember(
        foods: List<RememberedFood>, code: String, name: String, per100g: Per100, now: Long,
        servingGrams: Double? = null
    ): List<RememberedFood> {
        val held = foods.firstOrNull { it.code == code }
        val food = RememberedFood(
            code, name, held?.brand, per100g, held?.servingGrams ?: servingGrams,
            rememberedAt = held?.rememberedAt ?: now, updatedAt = now
        )
        return foods.filterNot { it.code == code } + food
    }
}

/** Remembered foods on this device, in their own preferences file. */
class RememberedFoodStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("dcl_barcodes", Context.MODE_PRIVATE)

    fun all(): List<RememberedFood> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching { RememberedBarcodes.fromJson(JSONArray(raw)) }.getOrDefault(emptyList())
    }

    fun find(code: String): RememberedFood? = all().firstOrNull { it.code == code }

    fun remember(
        code: String, name: String, per100g: Per100, now: Long = System.currentTimeMillis(),
        servingGrams: Double? = null
    ) = save(RememberedBarcodes.remember(all(), code, name, per100g, now, servingGrams))

    /** Foods already logged keep their name and figures: they are stored on the entry itself. */
    fun forget(code: String) = save(all().filterNot { it.code == code })

    /** Merges a backup's rows and returns how many codes are new here. */
    fun restore(incoming: List<RememberedFood>): Int {
        val before = all()
        val after = RememberedBarcodes.merge(before, incoming)
        if (after != before) save(after)
        return after.size - before.size
    }

    private fun save(foods: List<RememberedFood>) {
        prefs.edit().putString(KEY, RememberedBarcodes.toJson(foods).toString()).apply()
    }

    companion object {
        private const val KEY = "remembered"
        fun get(context: Context) = RememberedFoodStore(context)
            .also { BackupStore.adoptPreservedBarcodes(context.applicationContext, it) }
    }
}

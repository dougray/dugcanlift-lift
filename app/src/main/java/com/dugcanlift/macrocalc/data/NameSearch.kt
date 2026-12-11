package com.dugcanlift.macrocalc.data

/**
 * A food found by name on the phone: one the person remembered against a barcode, or one from the
 * bundled USDA database. It logs exactly like the same product found by its barcode. [displayName]
 * is the barcode path's name rule, "name (brand)"; [released] is the database's release date, null
 * for a food the person entered.
 */
data class NameHit(
    val barcode: Barcode,
    val displayName: String,
    val per100: Per100,
    val perMilliliter: Boolean,
    /** Grams, or milliliters when [perMilliliter], to start the amount at. */
    val serving: Double?,
    val released: String?
) {
    val remembered: Boolean get() = released == null
}

/**
 * Finding a food by name in what is on the phone, with no Android in it (the database read is
 * [BrandedFoods.search]). Nothing here is sent anywhere: a name typed is never a request.
 *
 * Every typed word must appear in the name or the brand, in any order. Remembered foods come
 * first, as they do for a barcode, and a database row for a barcode the person remembered is
 * dropped, because theirs is the answer for that code. At most [LIMIT] in all.
 */
object NameSearch {

    const val LIMIT = 25
    private const val MAX_WORDS = 8

    /**
     * The words to look for: lower case, split on spaces and commas, the punctuation around each
     * word removed (an apostrophe or hyphen inside one stays: "joe's", "7-up"). Empty when nothing
     * is worth a search: no words, or none of two characters or more, which would match half the
     * database.
     */
    fun words(query: String): List<String> {
        val words = query.lowercase().replace('’', '\'').split(Regex("[\\s,;]+"))
            .map { it.trim { c -> !c.isLetterOrDigit() } }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(MAX_WORDS)
        return if (words.any { it.length >= 2 }) words else emptyList()
    }

    /** [word] with LIKE's own characters made literal, for `ESCAPE '\'`. */
    fun likeEscaped(word: String): String =
        word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    /** The remembered foods that contain every word of [query], in the database's ranking. */
    fun remembered(foods: List<RememberedFood>, query: String): List<NameHit> {
        val words = words(query)
        if (words.isEmpty()) return emptyList()
        val phrase = words.joinToString(" ")
        fun named(food: RememberedFood) = food.name.lowercase()
        return foods
            .filter { food ->
                val haystack = "${named(food)} ${food.brand?.lowercase().orEmpty()}"
                words.all { it in haystack }
            }
            .sortedWith(
                compareBy<RememberedFood> {
                    when {
                        named(it).startsWith(phrase) -> 0
                        named(it).startsWith(words.first()) -> 1
                        else -> 2
                    }
                }.thenBy { it.name.length }.thenBy { it.name }.thenBy { it.code }
            )
            .map { food ->
                NameHit(
                    Barcode(food.code, food.code), displayName(food.name, food.brand), food.per100g,
                    perMilliliter = false, serving = food.servingGrams, released = null
                )
            }
    }

    /** The branded rows as hits. [released] is the database's date for the source line. */
    fun branded(hits: List<BrandedHit>, released: String): List<NameHit> = hits.map { hit ->
        with(hit.product) {
            NameHit(Barcode(hit.code, hit.code), displayName(name, brand), per100, perMilliliter, serving, released)
        }
    }

    /** Remembered first, then the database's rows for codes not remembered, [LIMIT] in all. */
    fun combine(remembered: List<NameHit>, branded: List<NameHit>): List<NameHit> {
        val mine = remembered.map { it.barcode.normalised }.toSet()
        return (remembered + branded.filterNot { it.barcode.normalised in mine }).take(LIMIT)
    }

    /**
     * What the person's [query] finds on the phone. [database] is null when the bundled file could
     * not be opened (a full phone, a damaged file): remembered foods still answer. Call off the
     * main thread.
     */
    fun search(query: String, remembered: List<RememberedFood>, database: BrandedFoods?): List<NameHit> =
        combine(
            remembered(remembered, query),
            database?.let { branded(it.search(query, LIMIT), it.released) }.orEmpty()
        )

    /** The barcode path's name rule: "name (brand)", or the name alone. */
    fun displayName(name: String, brand: String?): String = if (brand == null) name else "$name ($brand)"
}

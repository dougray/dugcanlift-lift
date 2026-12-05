package com.dugcanlift.macrocalc.data

import android.content.Context
import com.dugcanlift.kit.DayKey
import com.dugcanlift.kit.TapeSite
import com.dugcanlift.kit.trimZeros
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * Tape measurements: day → site → inches. LIFT superproject spec
 * `2026-12-02-train-from-alpha-progression-design.md`, item 25. The sites, their order, their words,
 * their wire codes and their backup names are the kit's [TapeSite] (`tape-sites.json`).
 *
 * **Inches, as every length here is**: this build stores inches as it stores pounds, and inches are
 * what SHARE-FORMAT's `tm` and BACKUP-FORMAT's `data.tape` carry, rounded to 0.01. One reading per
 * day and site: saving again replaces that day's reading for the site, and a blank field is not
 * measured. Body data: on this phone, in the backup file, and in a Send to Coach link the person
 * sends -- nowhere else. Never Health Connect.
 */
class TapeStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences("dcl_tape", Context.MODE_PRIVATE)

    private val _days = MutableStateFlow(read())
    /** Day key → site → inches, days in order. */
    val days: StateFlow<Map<String, Map<TapeSite, Double>>> = _days.asStateFlow()

    fun all(): Map<String, Map<TapeSite, Double>> = _days.value

    /**
     * [day]'s readings become [readings]: a site with a value is that value, rounded to the
     * hundredth; a site absent or blank is not measured that day. A day left with none is removed.
     */
    @Synchronized
    fun save(day: String, readings: Map<TapeSite, Double>) {
        val clean = Tape.clean(readings)
        val updated = _days.value.toMutableMap()
        if (clean.isEmpty()) updated.remove(day) else updated[day] = clean
        write(updated)
    }

    /**
     * BACKUP-FORMAT `data.tape`, additive by (day, site): **this phone's reading wins** where both
     * have one, so an older file never overwrites a later measurement. Returns how many readings
     * were added.
     */
    @Synchronized
    fun restore(incoming: Map<String, Map<TapeSite, Double>>): Int {
        var added = 0
        val updated = _days.value.mapValues { it.value.toMutableMap() }.toMutableMap()
        incoming.forEach { (day, sites) ->
            val held = updated.getOrPut(day) { LinkedHashMap() }
            sites.forEach { (site, inches) ->
                if (site !in held) { held[site] = inches; added++ }
            }
        }
        if (added > 0) write(updated.mapValues { Tape.ordered(it.value) })
        return added
    }

    private fun read(): Map<String, Map<TapeSite, Double>> =
        Tape.fromBackup(prefs.getString(KEY, null)?.let { runCatching { JSONObject(it) }.getOrNull() })

    private fun write(days: Map<String, Map<TapeSite, Double>>) {
        val sorted = days.filterValues { it.isNotEmpty() }.toSortedMap()
        prefs.edit().apply {
            if (sorted.isEmpty()) remove(KEY) else putString(KEY, Tape.toBackup(sorted).toString())
        }.apply()
        _days.value = sorted
    }

    companion object {
        private const val KEY = "tape"

        @Volatile
        private var instance: TapeStore? = null

        fun get(context: Context): TapeStore =
            instance ?: synchronized(this) {
                instance ?: TapeStore(context).also { instance = it }
            }
    }
}

/** The rules for tape readings, with no store in them: what is kept, how it reads, how it travels. */
object Tape {
    val TITLE: String get() = L10n.s(R.string.tape_title)
    val BUTTON: String get() = L10n.s(R.string.tape_button)
    val FOOTER: String get() = L10n.s(R.string.tape_footer)
    const val HISTORY_DAYS = 90

    /** Finite and above 0, rounded to the hundredth, in site order. Anything else is not a reading. */
    fun clean(readings: Map<TapeSite, Double>): Map<TapeSite, Double> =
        ordered(readings.filterValues { it.isFinite() && it > 0 }.mapValues { Math.round(it.value * 100) / 100.0 })

    fun ordered(readings: Map<TapeSite, Double>): Map<TapeSite, Double> =
        LinkedHashMap<TapeSite, Double>().also { out -> TapeSite.entries.forEach { s -> readings[s]?.let { out[s] = it } } }

    /** BACKUP-FORMAT `data.tape`: day → backup name → inches, days and sites in order. */
    fun toBackup(days: Map<String, Map<TapeSite, Double>>): JSONObject = JSONObject().also { o ->
        days.toSortedMap().forEach { (day, sites) ->
            if (sites.isEmpty()) return@forEach
            o.put(day, JSONObject().also { d -> ordered(sites).forEach { (s, v) -> d.put(s.backupName, v) } })
        }
    }

    /**
     * Read leniently, never failing the file: a day key that is not `YYYY-MM-DD`, a day that is not
     * an object, a site this build does not know, a value that is not a finite number above 0 --
     * each is skipped and the rest kept.
     */
    fun fromBackup(o: JSONObject?): Map<String, Map<TapeSite, Double>> {
        if (o == null) return emptyMap()
        val out = sortedMapOf<String, Map<TapeSite, Double>>()
        o.keys().forEach { day ->
            if (DayKey.parse(day) == null || !Regex("\\d{4}-\\d{2}-\\d{2}").matches(day)) return@forEach
            val sites = o.optJSONObject(day) ?: return@forEach
            val readings = LinkedHashMap<TapeSite, Double>()
            sites.keys().forEach { name ->
                val site = TapeSite.fromBackupName(name) ?: return@forEach
                val v = (sites.opt(name) as? Number)?.toDouble() ?: return@forEach
                if (v.isFinite() && v > 0) readings[site] = v
            }
            val clean = clean(readings)
            if (clean.isNotEmpty()) out[day] = clean
        }
        return out
    }

    /** "32.5 in". */
    fun text(inches: Double): String = L10n.s(R.string.tape_inches, inches.trimZeros())

    /** Each site measured, its latest reading and the day of it, in site order. */
    data class Latest(val site: TapeSite, val inches: Double, val day: String)

    fun latest(days: Map<String, Map<TapeSite, Double>>): List<Latest> =
        TapeSite.entries.mapNotNull { site ->
            days.entries.filter { site in it.value }.maxByOrNull { it.key }?.let { Latest(site, it.value.getValue(site), it.key) }
        }

    /** One site's readings over the last [HISTORY_DAYS] days ending [today], oldest first. */
    fun history(days: Map<String, Map<TapeSite, Double>>, site: TapeSite, today: String): List<Pair<String, Double>> {
        val from = DayKey.adding(-(HISTORY_DAYS - 1), today)
        return days.entries.filter { it.key in from..today }.sortedBy { it.key }
            .mapNotNull { (day, sites) -> sites[site]?.let { day to it } }
    }
}

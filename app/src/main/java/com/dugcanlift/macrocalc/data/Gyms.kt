package com.dugcanlift.macrocalc.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID
import kotlin.math.floor
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * One place someone trains: its name, the equipment it lacks ([MyEquipment], still stored as what
 * it does *not* have), its plates and bars ([PlateSetup], the pound rack this build keeps), and its
 * dumbbells -- the weights owned, sorted. LIFT superproject spec
 * `2026-12-02-train-from-alpha-progression-design.md`, item 23.
 *
 * A day does not record its gym: history is the lifter's, wherever it happened.
 */
data class Gym(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val notOwned: Set<String> = emptySet(),
    val plates: PlateSetup = PlateSetup.standard(),
    val dumbbells: List<Double> = Gyms.DEFAULT_DUMBBELLS_LB
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("notOwned", JSONArray().also { a -> notOwned.sorted().forEach { a.put(it) } })
        put("plates", JSONObject(plates.toJson()))
        put("dumbbells", JSONArray().also { a -> dumbbells.forEach { a.put(it) } })
    }

    companion object {
        /** Lenient: a gym with no name is skipped; anything else unreadable takes its default. */
        fun fromJson(o: JSONObject): Gym? {
            val name = o.optString("name", "").trim().takeIf { it.isNotEmpty() } ?: return null
            val notOwned = o.optJSONArray("notOwned")?.let { a ->
                (0 until a.length()).mapNotNull { a.opt(it) as? String }.map(MyEquipment::normalised)
                    .filter { it.isNotEmpty() }.toSet()
            } ?: emptySet()
            val dumbbells = o.optJSONArray("dumbbells")?.let { a ->
                Gyms.sortedWeights((0 until a.length()).mapNotNull { (a.opt(it) as? Number)?.toDouble() })
            } ?: Gyms.DEFAULT_DUMBBELLS_LB
            return Gym(
                id = o.optString("id", "").ifBlank { UUID.randomUUID().toString() },
                name = name,
                notOwned = notOwned,
                plates = PlateSetup.fromJson(o.optJSONObject("plates")?.toString()),
                dumbbells = dumbbells
            )
        }
    }
}

/**
 * Every gym on this phone and which one is current. One JSON value under [STORAGE_KEY]
 * (`{current, gyms: [...]}`), on this phone only and never in the backup -- equipment and plates
 * never were.
 *
 * **The first read builds "My gym"** from the keys this build kept before gyms existed
 * (`equipment_not_owned`, `plate_setup_pounds`) and the default dumbbells, so nothing changes for
 * anyone. Those keys are left where they are and no longer read ([SettingsStore.gyms]).
 */
data class Gyms(val current: String, val gyms: List<Gym>) {

    /** The current gym; the first when [current] names none (never empty: [fromJson] sees to it). */
    val currentGym: Gym get() = gyms.firstOrNull { it.id == current } ?: gyms.first()

    /** Train's "Gym: Home" menu shows only with two or more, so a one-gym person sees nothing new. */
    val showsMenu: Boolean get() = gyms.size >= 2

    fun select(id: String): Gyms = if (gyms.any { it.id == id }) copy(current = id) else this

    /** The gym with [id] replaced by [change]'s result. */
    fun update(id: String, change: (Gym) -> Gym): Gyms = copy(gyms = gyms.map { if (it.id == id) change(it) else it })

    /** The current gym changed: what Settings' equipment and plate rows write through. */
    fun updateCurrent(change: (Gym) -> Gym): Gyms = update(currentGym.id, change)

    /** A new gym with everything owned, the standard rack and the default dumbbells, made current. */
    fun adding(name: String, id: String = UUID.randomUUID().toString()): Gyms {
        val gym = Gym(id = id, name = name.trim().ifEmpty { nextName() })
        return Gyms(current = gym.id, gyms = gyms + gym)
    }

    /** Not the last one: there is always a gym to read plates and equipment from. */
    fun canDelete(id: String): Boolean = gyms.size > 1 && gyms.any { it.id == id }

    fun deleting(id: String): Gyms {
        if (!canDelete(id)) return this
        val left = gyms.filterNot { it.id == id }
        return Gyms(current = if (current == id) left.first().id else current, gyms = left)
    }

    /** "Gym 2", "Gym 3": a name nobody has yet, for a gym added without one. */
    fun nextName(): String {
        val taken = gyms.map { it.name.lowercase(Locale.ROOT) }.toSet()
        var n = gyms.size + 1
        while (L10n.s(R.string.gym_n, n).lowercase(Locale.ROOT) in taken) n++
        return L10n.s(R.string.gym_n, n)
    }

    fun toJson(): String = JSONObject().apply {
        put("current", current)
        put("gyms", JSONArray().also { a -> gyms.forEach { a.put(it.toJson()) } })
    }.toString()

    companion object {
        const val STORAGE_KEY = "gyms"
        val FIRST_NAME: String get() = L10n.s(R.string.gym_first_name)

        /** 5 to 100 lb by 5: a commercial dumbbell rack. */
        val DEFAULT_DUMBBELLS_LB: List<Double> = (1..20).map { it * 5.0 }

        /** "Gym: Home", the menu at the top of Train's day. */
        fun menuLabel(gym: Gym): String = L10n.s(R.string.gym_menu, gym.name)

        /** Settings' confirmation, word for word from the spec. */
        fun deleteQuestion(name: String): String = L10n.s(R.string.common_delete_named_q, name)
        val DELETE_TEXT: String get() = L10n.s(R.string.gym_delete_text)

        /**
         * The gyms from what is stored, or -- the first read, with nothing stored -- "My gym" made from
         * the old equipment and plate keys and the default dumbbells. Unreadable is the same first read.
         */
        fun fromJson(raw: String?, legacyNotOwned: Set<String>, legacyPlates: PlateSetup): Gyms {
            val parsed = raw?.let { text ->
                runCatching {
                    val o = JSONObject(text)
                    val array = o.optJSONArray("gyms") ?: JSONArray()
                    val gyms = (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(Gym::fromJson) }
                        .distinctBy { it.id }
                    if (gyms.isEmpty()) null else Gyms(o.optString("current", gyms.first().id), gyms)
                }.getOrNull()
            }
            return parsed ?: firstRead(legacyNotOwned, legacyPlates)
        }

        fun firstRead(legacyNotOwned: Set<String>, legacyPlates: PlateSetup): Gyms {
            val gym = Gym(name = FIRST_NAME, notOwned = legacyNotOwned, plates = legacyPlates, dumbbells = DEFAULT_DUMBBELLS_LB)
            return Gyms(current = gym.id, gyms = listOf(gym))
        }

        /** Above 0, finite, rounded to the hundredth, once each, lightest first. */
        fun sortedWeights(weights: List<Double>): List<Double> =
            weights.filter { it.isFinite() && it > 0 }.map { Math.round(it * 100) / 100.0 }.distinct().sorted()

        /** A lift done with dumbbells, by its equipment: the dumbbells owned decide its weights. */
        fun isDumbbellLift(equipment: String?): Boolean =
            MyEquipment.normalised(equipment).let { it == "dumbbell" || it == "dumbbells" }

        /** The next dumbbell owned above [weight], or null when none is heavier. */
        fun nextDumbbell(weight: Double, dumbbells: List<Double>): Double? =
            dumbbells.filter { it > weight + 0.001 }.minOrNull()

        /** The heaviest dumbbell owned at or under [weight], or null. */
        fun dumbbellAtOrUnder(weight: Double, dumbbells: List<Double>): Double? =
            dumbbells.filter { it <= weight + 0.001 }.maxOrNull()

        /**
         * The heaviest load this gym makes at or under [x], for the warm-up ramp: plate math for a
         * lift on a bar, the dumbbells owned for a dumbbell lift, otherwise whole steps of 5 lb. Zero
         * when nothing fits, which the ramp drops.
         */
        fun roundDown(x: Double, bar: BarKind?, equipment: String?, gym: Gym): Double {
            if (!x.isFinite() || x <= 0) return 0.0
            if (bar != null) return when (val load = PlateMath.load(x, bar, gym.plates)) {
                is PlateMath.Load.Plates -> load.total
                PlateMath.Load.JustTheBar -> gym.plates.barWeight(bar)
                else -> 0.0
            }
            if (isDumbbellLift(equipment)) return dumbbellAtOrUnder(x, gym.dumbbells) ?: 0.0
            return floor(x / ProgressionRule.STEP_LB + 1e-9) * ProgressionRule.STEP_LB
        }
    }
}

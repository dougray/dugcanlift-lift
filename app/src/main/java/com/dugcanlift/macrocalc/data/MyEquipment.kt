package com.dugcanlift.macrocalc.data

import android.content.SharedPreferences
import java.util.Locale
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * The equipment someone has, which narrows exercise search to what they can actually do. Kept as
 * what they do *not* have, so nothing set is everything owned and an untouched phone hides nothing.
 *
 * An exercise whose equipment is not listed is never hidden: unknown is not "needs something you
 * lack", and hiding it would be a claim nobody made.
 *
 * A port of LIFT iPhone's `MyEquipment`, function for function. On this phone only, like
 * [SettingsStore.roadFoodRecent]: not in the backup, as the iPhone keeps it out of its own.
 */
object MyEquipment {
    const val STORAGE_KEY = "equipment_not_owned"

    data class Kind(
        /** The value as `exercises.json` spells it ([LibraryExercise.equipment]). */
        val id: String,
        val displayName: String
    )

    /**
     * Every equipment value in the bundled exercise data, in the order a gym is usually described.
     * `MyEquipmentTest` checks the data has no value missing from this list.
     */
    val kinds: List<Kind> get() = listOf(
        Kind("barbell", L10n.s(R.string.equip_barbell)),
        Kind("e-z curl bar", L10n.s(R.string.equip_ez_bar)),
        Kind("dumbbell", L10n.s(R.string.equip_dumbbells)),
        Kind("kettlebells", L10n.s(R.string.equip_kettlebells)),
        Kind("cable", L10n.s(R.string.equip_cable)),
        Kind("machine", L10n.s(R.string.equip_machines)),
        Kind("bands", L10n.s(R.string.equip_bands)),
        Kind("medicine ball", L10n.s(R.string.equip_medicine_ball)),
        Kind("exercise ball", L10n.s(R.string.equip_exercise_ball)),
        Kind("foam roll", L10n.s(R.string.equip_foam_roller)),
        Kind("body only", L10n.s(R.string.equip_bodyweight)),
        Kind("other", L10n.s(R.string.equip_other)),
    )

    fun normalised(equipment: String?): String = (equipment ?: "").trim().lowercase(Locale.ROOT)

    fun allows(equipment: String?, notOwned: Set<String>): Boolean {
        val value = normalised(equipment)
        return value.isEmpty() || value !in notOwned
    }

    /** What to show, and how many were left out, so search can say so. */
    data class Filtered<T>(val shown: List<T>, val leftOut: Int)

    fun <T> filter(items: List<T>, notOwned: Set<String>, equipment: (T) -> String?): Filtered<T> {
        if (notOwned.isEmpty()) return Filtered(items, 0)
        val shown = items.filter { allows(equipment(it), notOwned) }
        return Filtered(shown, items.size - shown.size)
    }

    fun load(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(STORAGE_KEY, null)?.toSet() ?: emptySet()

    /** Owning everything removes the key, rather than storing an empty list. */
    fun save(notOwned: Set<String>, prefs: SharedPreferences) {
        prefs.edit().apply {
            if (notOwned.isEmpty()) remove(STORAGE_KEY) else putStringSet(STORAGE_KEY, notOwned.toSet())
        }.apply()
    }

    /** Search's own line: "1 exercise needs equipment you don't have." */
    fun leftOutText(leftOut: Int): String =
        L10n.p(R.plurals.equip_left_out_search, leftOut, leftOut)

    /** The line above the results: narrowed, and by how much, or not narrowed at all. */
    fun statusText(filtering: Boolean, leftOut: Int): String = when {
        !filtering -> L10n.s(R.string.equip_all)
        leftOut > 0 -> L10n.s(R.string.equip_yours_left_out, leftOut)
        else -> L10n.s(R.string.equip_yours)
    }

    val SETTINGS_FOOTER: String get() = L10n.s(R.string.equip_footer)
}

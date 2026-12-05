package com.dugcanlift.macrocalc.data

import android.content.Context
import com.dugcanlift.kit.StarterSplitPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * Ready-made routines — push/pull/legs, upper/lower, full body — for the
 * person who has not written any yet.
 *
 * These waited on the exercise library for a concrete reason, not a tidiness
 * one: a split is a list of exercise names, and a name that does not match
 * what the app searches produces history that lines up with nothing. Every
 * name in `splits.json` exists verbatim in `exercises.json`, and a test
 * checks all of them rather than trusting that.
 *
 * Adding one **copies** it into your own routines with fresh ids. It is then
 * an ordinary routine: rename it, change the sets, delete it. There is no
 * second kind of routine to maintain, and nothing here stays special after
 * the tap.
 *
 * The asset is `dugcanlift-kit/data/splits.json`, copied with `splits.sha256` byte for byte, as
 * `road-food.json` is: never edit either here. Its `splits` list says which folders are strength
 * splits and for how many days a week ([StarterSplitChoice]).
 */
const val STARTER_SPLITS_ASSET = "splits.json"

/**
 * Reads the bundled splits into ordinary [Routine] values.
 *
 * Ids are minted fresh on every read, so a starter and the copy someone adds
 * are never the same object. A malformed routine is skipped rather than
 * throwing: one bad entry should cost that split, not the whole list.
 */
fun parseStarterSplits(json: String): List<Routine> {
    val rows = JSONObject(json).optJSONArray("routines") ?: return emptyList()
    val out = ArrayList<Routine>(rows.length())
    for (i in 0 until rows.length()) {
        val row = rows.optJSONObject(i) ?: continue
        val name = row.optString("name", "")
        if (name.isBlank()) continue

        val list = row.optJSONArray("exercises")
        val exercises = ArrayList<RoutineExercise>(list?.length() ?: 0)
        for (j in 0 until (list?.length() ?: 0)) {
            val e = list?.optJSONObject(j) ?: continue
            val exerciseName = e.optString("name", "")
            if (exerciseName.isBlank()) continue
            exercises.add(
                RoutineExercise(
                    name = exerciseName,
                    equipment = e.optString("equipment", ""),
                    targetSets = e.optInt("sets", 3),
                    targetReps = if (e.has("reps") && !e.isNull("reps")) e.optInt("reps") else null,
                    targetDurationSec = if (e.has("durationSec") && !e.isNull("durationSec")) {
                        e.optInt("durationSec")
                    } else {
                        null
                    },
                )
            )
        }
        if (exercises.isEmpty()) continue

        out.add(Routine(name = name, folder = row.optString("folder", ""), exercises = exercises))
    }
    return out
}

/**
 * Whether this starter is already in [existing].
 *
 * Matched on folder and name rather than id, because a copy has its own id by
 * design. Someone who renamed their copy gets the starter offered again, which
 * is the right way round: the alternative is a starter that vanishes because
 * of an edit they made to something else.
 */
fun List<Routine>.alreadyHas(starter: Routine): Boolean = any {
    it.name.equals(starter.name, ignoreCase = true) &&
        it.folder.equals(starter.folder, ignoreCase = true)
}

/**
 * Holds the parsed splits for the life of the process. Six routines off a
 * bundled file — cheap, but there is no reason to re-read it on every frame.
 */
object StarterSplitStore {

    @Volatile private var cached: List<Routine>? = null
    @Volatile private var cachedSplits: List<StarterSplitPicker.Split>? = null
    @Volatile private var failed = false

    /** The file's strength splits ([StarterSplitPicker]), after [load]. Empty until then, or when unreadable. */
    val splits: List<StarterSplitPicker.Split> get() = cachedSplits ?: emptyList()

    suspend fun load(context: Context): List<Routine> = withContext(Dispatchers.IO) {
        cached?.let { return@withContext it }
        if (failed) return@withContext emptyList()

        try {
            val json = context.applicationContext.assets
                .open(STARTER_SPLITS_ASSET)
                .bufferedReader()
                .use { it.readText() }
            cachedSplits = StarterSplitPicker.splits(json)
            parseStarterSplits(json).also { cached = it }
        } catch (e: Exception) {
            // A missing or broken asset costs the starter list and nothing
            // else. Writing your own routines is the path that already worked.
            failed = true
            emptyList()
        }
    }
}

/**
 * Ready-made's question: `Days a week` (2 · 3 · 4 · 5 · 6, stored, 3 by default) and the current
 * gym's equipment. LIFT superproject spec `2026-12-02-train-from-alpha-progression-design.md`,
 * item 29; which split fits is the kit's [StarterSplitPicker], checked against
 * `split-picks-cases.json`. A folder the file does not list as a split (Mobility & Recovery,
 * Running) fits any week and is listed under its own heading.
 */
object StarterSplitChoice {
    const val DAYS_KEY = "split_days"
    const val DEFAULT_DAYS = 3
    val DAY_CHOICES = listOf(2, 3, 4, 5, 6)

    val DAYS_LABEL: String get() = L10n.s(R.string.split_days_label)
    val OTHERS_HEADING: String get() = L10n.s(R.string.split_others)
    val NOTHING_FITS: String get() = L10n.s(R.string.split_nothing_fits)
    val SHOW_ALL: String get() = L10n.s(R.string.split_show_all)

    /** "With your equipment at Home". */
    fun gymLine(gym: Gym): String = L10n.s(R.string.split_gym_line, gym.name)

    /** "Add these 3 routines", "Add this routine": the ones not saved yet. */
    fun addLabel(count: Int): String = L10n.p(R.plurals.split_add, count, count)

    data class Offer(
        /** The strength splits that fit, in file order, each with its routines. */
        val fitting: List<Pair<String, List<Routine>>>,
        /** Folders that are not strength splits, which fit any week. */
        val others: List<Pair<String, List<Routine>>>
    )

    fun offer(starters: List<Routine>, splits: List<StarterSplitPicker.Split>, days: Int, notOwned: Set<String>, showAll: Boolean = false): Offer {
        val byFolder = starters.groupBy { it.folder }
        val strength = splits.map { it.folder }.toSet()
        val picked = if (showAll) splits else StarterSplitPicker.fitting(splits, days, notOwned)
        return Offer(
            fitting = picked.mapNotNull { split -> byFolder[split.folder]?.let { split.folder to it } },
            others = byFolder.filterKeys { it !in strength }.toList()
        )
    }
}

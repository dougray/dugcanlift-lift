package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.trimZeros
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import androidx.annotation.StringRes
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/** Which number summarises a session under a given focus. */
enum class FocusSummary { VOLUME, TOP_SET, WORK, DISTANCE }

/** Which series the exercise progression chart plots under a given focus. */
enum class FocusChart { STRENGTH, VOLUME, WORK, PACE }

/**
 * Training style.
 *
 * This used to control only which fields the UI showed, and Bodybuilding and
 * Powerlifting carried identical flags — so picking between the two most
 * likely options changed nothing whatsoever. It now also decides what a new
 * set starts at, which number summarises a session, and what the progression
 * chart plots, because those are the things that actually differ between a
 * hypertrophy block and a strength block.
 *
 * The visibility flags stay, because they still matter: an endurance set has
 * no business asking for reps.
 *
 * `defaultReps` seeds the FIRST set of an exercise only. Every set after it
 * copies the one before, which is a better guess than any constant. Null means
 * the focus has no opinion.
 *
 * Every set stores every field regardless of focus, so switching focus — or
 * opening a log written on a device set to another focus — never loses data.
 */
enum class TrainingFocus(
    @StringRes private val labelRes: Int,
    val showWeight: Boolean,
    val showReps: Boolean,
    val showRpe: Boolean,
    val showTime: Boolean,
    val showDistance: Boolean,
    val defaultReps: Int?,
    val summary: FocusSummary,
    val chart: FocusChart
) {
    BODYBUILDING(R.string.focus_bodybuilding, true, true, true, false, false,
        defaultReps = 10, summary = FocusSummary.VOLUME, chart = FocusChart.VOLUME),
    POWERLIFTING(R.string.focus_powerlifting, true, true, true, false, false,
        defaultReps = 5, summary = FocusSummary.TOP_SET, chart = FocusChart.STRENGTH),
    CROSSFIT(R.string.focus_crossfit, true, true, false, true, false,
        defaultReps = null, summary = FocusSummary.WORK, chart = FocusChart.WORK),
    HYROX(R.string.focus_hyrox, true, true, false, true, true,
        defaultReps = null, summary = FocusSummary.DISTANCE, chart = FocusChart.PACE),
    ENDURANCE(R.string.focus_endurance, false, false, true, true, true,
        defaultReps = null, summary = FocusSummary.DISTANCE, chart = FocusChart.PACE),
    EVERYTHING(R.string.focus_everything, true, true, true, true, true,
        defaultReps = 8, summary = FocusSummary.VOLUME, chart = FocusChart.STRENGTH);

    val label: String get() = L10n.s(labelRes)
}

/**
 * Which limb performed a set.
 *
 * There is no `BOTH` entry on purpose: absent is both, and it is the only thing
 * every set ever written by an older build can mean. A `BOTH` constant would
 * invite a non-null default, and a default of either side would be a guess
 * about training that nobody made.
 *
 * [wire] is BACKUP-FORMAT's spelling — a named field, so a file stays readable
 * by a human and by a platform that has never heard of sides. [short] is the
 * one letter the log shows.
 */
enum class SetSide(val wire: String, @StringRes private val shortRes: Int, @StringRes private val labelRes: Int) {
    LEFT("left", R.string.side_left_short, R.string.side_left),
    RIGHT("right", R.string.side_right_short, R.string.side_right);

    val short: String get() = L10n.s(shortRes)
    val label: String get() = L10n.s(labelRes)

    companion object {
        /** Null for absent, blank, or anything this build does not recognise: all of them mean both. */
        fun fromWire(value: String?): SetSide? =
            entries.firstOrNull { it.wire.equals(value?.trim(), ignoreCase = true) }
    }
}

/**
 * One set. Every field is optional because a set means different things
 * depending on the movement — 185 lb x 5 for a squat, 400 m in 90 s for a
 * sled push, just 12 reps for a bodyweight movement.
 *
 * Distance is stored in metres as the canonical unit and converted for
 * display, so changing display units later can't corrupt stored data.
 *
 * [side] is the same shape: null means both, which is what every set written
 * before per-limb tracking means and what every set of a two-sided lift means
 * now. Nothing ever fills it in by guessing.
 *
 * [maxBpm] is the same shape again: null is "not measured", which is every set
 * logged here and every set from a watch that measured nothing.
 */
data class WorkoutSet(
    val id: String = UUID.randomUUID().toString(),
    val weightLb: Double? = null,
    val reps: Int? = null,
    val rpe: Double? = null,
    val durationSec: Int? = null,
    val distanceMeters: Double? = null,
    val side: SetSide? = null,
    /**
     * What a coach's plan asked this set to be -- a drop set or rest-pause -- copied from the
     * prescription when the session started, so its row can say so. Null is straight. What was
     * asked, not a claim about what was done, and it never reaches a coach: SHARE-FORMAT has no set
     * type. An exercise's first set is straight whatever this says ([SetTypes.kindAt]).
     */
    val kind: SetKind? = null,
    /**
     * The highest heart rate the Wear OS watch measured around this set, in whole bpm, as it arrived
     * over LIFT Link version 4 ([HeartRateLines]). Null is not measured -- never zero. Read-only: no
     * phone reads heart rate, nothing here writes one, an edit to the set's numbers keeps it, and
     * deleting the set deletes it. It never reaches a coach, LIFT web or a CSV file.
     */
    val maxBpm: Int? = null,
    /**
     * A warm-up set: logged, shown in the secondary color with "warmup" beside it, and left out of
     * the next weight, the lighter-week check, records, estimated-1RM charts and the year's and
     * week's set counts -- LIFT iPhone's `SetEntry.isWarmup`. BACKUP-FORMAT `isWarmup: true`, omitted
     * when false; SHARE-FORMAT flags bit 0.
     */
    val isWarmup: Boolean = false
) {
    /** Weight moved, for the sets where that means something. */
    val volumeLb: Double
        get() = if (weightLb != null && reps != null) weightLb * reps else 0.0

    /**
     * A side alone is not a set. The L/R control has a value from the moment
     * the form opens, so counting it here would let an empty form be saved.
     */
    val isEmpty: Boolean
        get() = weightLb == null && reps == null && rpe == null &&
            durationSec == null && distanceMeters == null

    /** Epley, as [estimatedOneRepMax] takes it per exercise. Null unless this set is weight x reps. */
    val estimatedOneRepMax: Double?
        get() {
            val weight = weightLb ?: return null
            val reps = reps ?: return null
            return if (reps <= 0) null else weight * (1.0 + reps / 30.0)
        }
}

/**
 * One set as a coach prescribed it, kept so a session can count against it.
 *
 * The same numbers as [WorkoutSet] with nothing logged about it: no id, and
 * every field optional because a prescription is often partial ("five reps,
 * you pick the weight"). [side] is PLAN-FORMAT "Sides" rule 2 -- a set for one
 * side only, done on that side once. Null is both.
 */
data class PrescribedSet(
    val weightLb: Double? = null,
    val reps: Int? = null,
    val rpe: Double? = null,
    val durationSec: Int? = null,
    val distanceMeters: Double? = null,
    val side: SetSide? = null,
    /** PLAN-FORMAT "Set types", flags bits 3-4: a drop set or rest-pause. Null is straight, and an exercise's first set always is. */
    val kind: SetKind? = null
) {
    /**
     * "185 x 5", "5 reps", "600s 1600m L", for [RoutineExercise.summary]'s list
     * of a coach's sets. A field the coach left blank is left out, never
     * written as a zero; a set that gave nothing at all is "as written".
     */
    val summary: String
        get() {
            val parts = mutableListOf<String>()
            if (weightLb != null && reps != null) parts += "${weightLb.trimZeros()} x $reps"
            else {
                weightLb?.let { parts += L10n.s(R.string.lb_value, it.trimZeros()) }
                reps?.let { parts += L10n.s(R.string.planlog_reps, "$it") }
            }
            rpe?.let { parts += EffortDisplay.labeled(it) }
            durationSec?.let { parts += "${it}s" }
            distanceMeters?.let { parts += "${it.trimZeros()}m" }
            side?.let { parts += it.short }
            // Side then kind, Coach web's order: "30 x 12 L drop".
            return (if (parts.isEmpty()) L10n.s(R.string.train_as_written) else parts.joinToString(" ")) + SetTypes.suffix(kind)
        }
}

/**
 * Equipment is a separate field rather than part of the name, because
 * "Lat Pulldown (Cable)" and "Lat Pulldown (Machine)" are different lifts with
 * different numbers — and keeping them apart means history matches correctly.
 *
 * Stored as free text rather than an enum: the UI suggests the common ones,
 * but Hyrox and CrossFit need Sled, Ski Erg, Wall Ball and the rest, which a
 * closed list would flatten into "Other".
 */
data class LoggedExercise(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val equipment: String = "",
    val sets: List<WorkoutSet> = emptyList(),
    val note: String = "",
    /**
     * A coach's prescription, kept when it says anything about sides, so the
     * header can count against it ("L 1/3 · R 0/3") and Add set can offer the
     * next set it asks for -- and so both survive a relaunch. Null for every
     * exercise that did not start from one. Informational: progression, the
     * imbalance figure and volume read [sets], never this.
     */
    val prescribed: List<PrescribedSet>? = null,
    /** PLAN-FORMAT's `b: 1`: every set in [prescribed] is done on both sides. */
    val eachSide: Boolean = false,
    /**
     * The superset or circuit this exercise is in, copied from the routine or plan it started from
     * -- adjacent exercises sharing it are one group ([SetTypes]). Null is not grouped.
     * Informational, like [prescribed]: nothing that reads the log reads this.
     */
    val group: Int? = null
) {
    val volumeLb: Double get() = sets.sumOf { it.volumeLb }

    val displayName: String
        get() = if (equipment.isBlank()) name else "$name ($equipment)"

    /**
     * What history lookups match on — the exercise's identity, which is still
     * name and equipment. A side is a property of a *set*, not of the lift
     * being trained, so a day's left and right sets stay in the one exercise
     * and only the series drawn from them are keyed per side ([sideKey]).
     */
    val matchKey: String
        get() = "${name.trim()}|${equipment.trim()}".lowercase(java.util.Locale.US)

    /** This exercise's sets for one side. Null asks for the both-sided ones. */
    fun sets(side: SetSide?): List<WorkoutSet> = sets.filter { it.side == side }

    /** How many sets are logged per side, for the "L 3 · R 3" line. */
    fun setCount(side: SetSide?): Int = sets.count { it.side == side }

    /** The sets that are not warm-ups: what the next weight, records, charts and counts read. */
    val workingSets: List<WorkoutSet> get() = sets.filterNot { it.isWarmup }

    /** True once any set of this exercise names a side. */
    val hasPerSideSets: Boolean get() = sets.any { it.side != null }
}

/**
 * The key a chart or a grouping uses: name, equipment **and** side.
 *
 * Same reasoning as equipment. A left-arm row and a right-arm row are not the
 * same lift, and averaging them hides exactly the thing being looked for — the
 * way one line once merged a cable pulldown with a machine pulldown.
 */
fun sideKey(matchKey: String, side: SetSide?): String = "$matchKey|${side?.wire ?: ""}"

/** [sideKey] for a whole exercise's sets on one side. */
fun LoggedExercise.sideKey(side: SetSide?): String = sideKey(matchKey, side)

val COMMON_EQUIPMENT = listOf(
    "Barbell", "Dumbbell", "Machine", "Cable", "Smith Machine",
    "Kettlebell", "Bodyweight", "Band", "Sled", "Rower",
    "Ski Erg", "Assault Bike", "Wall Ball", "Sandbag"
)

data class WorkoutSession(
    val id: String = UUID.randomUUID().toString(),
    val date: String = todayKey(),
    val name: String = "",
    val note: String = "",
    val exercises: List<LoggedExercise> = emptyList(),
    val startedAt: Long = System.currentTimeMillis(),
    /**
     * The session's average and highest heart rate, in whole bpm, for a session the Wear OS watch
     * ran and measured (LIFT Link version 4). Null is not measured, never zero -- every session
     * logged on this phone. Shown on the session's card and never graded.
     */
    val averageBpm: Int? = null,
    val maxBpm: Int? = null
) {
    val volumeLb: Double get() = exercises.sumOf { it.volumeLb }
    val setCount: Int get() = exercises.sumOf { it.sets.size }
}

/* ---------- JSON ---------- */

/**
 * BACKUP-FORMAT's `side`: `"left"` or `"right"`, **omitted when both** — this
 * is the file the web build and the iPhone read, and a named field is what
 * survives a platform that has never heard of it. Omitting it also means a
 * phone with no per-limb sets writes byte for byte the file it wrote before.
 */
internal fun WorkoutSet.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    weightLb?.let { put("weightLb", it) }
    reps?.let { put("reps", it) }
    rpe?.let { put("rpe", it) }
    durationSec?.let { put("durationSec", it) }
    distanceMeters?.let { put("distanceMeters", it) }
    side?.let { put("side", it.wire) }
    kind?.let { put("kind", it.wire) }
    // Omitted when not measured, so a set with no heart rate writes the object it always did.
    maxBpm?.let { put("maxBpm", it) }
    // BACKUP-FORMAT `isWarmup: true`, omitted when false: a working set writes the object it always did.
    if (isWarmup) put("isWarmup", true)
}

/** A heart rate as a file holds it: a whole bpm above zero, or nothing. Junk is not measured. */
internal fun JSONObject.bpmOrNull(key: String): Int? {
    val value = finiteDoubleOrNull(key) ?: return null
    return if (value >= 1.0 && value % 1.0 == 0.0 && value <= Int.MAX_VALUE) value.toInt() else null
}

internal fun workoutSetFromJson(o: JSONObject): WorkoutSet = WorkoutSet(
    id = o.optString("id", UUID.randomUUID().toString()),
    weightLb = o.finiteDoubleOrNull("weightLb"),
    reps = o.finiteIntOrNull("reps"),
    rpe = o.finiteDoubleOrNull("rpe"),
    durationSec = o.finiteIntOrNull("durationSec"),
    distanceMeters = o.finiteDoubleOrNull("distanceMeters"),
    // No `side`, or a spelling this build does not know, is both. A backup
    // written before per-limb tracking restores exactly as it always did.
    side = SetSide.fromWire(if (o.isNull("side")) null else o.optString("side", "")),
    // BACKUP-FORMAT's `kind`, read leniently: anything but "drop" or "restPause" is straight.
    kind = SetKind.fromWire(o.opt("kind")),
    // No `maxBpm`, or anything but a whole bpm above zero, is not measured: an older file restores
    // exactly as it did.
    maxBpm = o.bpmOrNull("maxBpm"),
    // Only `true` is a warm-up; anything else, or nothing, is a working set, never a failed read.
    isWarmup = o.opt("isWarmup") == true
)

internal fun LoggedExercise.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("equipment", equipment)
    put("note", note)
    // An exercise's first set is written straight whatever it holds: there is no set before it.
    put("sets", JSONArray().also { array -> sets.firstStraight { copy(kind = null) }.forEach { array.put(it.toJson()) } })
    // LIFT web's spellings (BACKUP-FORMAT, a logged exercise started from a
    // per-side prescription), both omitted when absent -- so an exercise
    // without one writes the same object it always did.
    putPrescription(prescribed, eachSide)
    group?.let { put("group", it) }
}

/**
 * The list with its first set made straight: there is no set before it to drop from or pause
 * after, so a file never holds a kind there and a read never keeps one (BACKUP-FORMAT, PLAN-FORMAT
 * "Set types"). The same list when the first set has no kind -- every list written before set types.
 */
internal fun <T> List<T>.firstStraight(straighten: T.() -> T): List<T> {
    val first = firstOrNull() ?: return this
    val straight = first.straighten()
    return if (straight == first) this else listOf(straight) + drop(1)
}

/** `prescribed` and `eachSide: true`, each omitted when there is nothing to say. */
internal fun JSONObject.putPrescription(prescribed: List<PrescribedSet>?, eachSide: Boolean) {
    prescribed?.let { sets ->
        put("prescribed", JSONArray().also { array ->
            sets.firstStraight { copy(kind = null) }.forEach { array.put(it.toJson()) }
        })
    }
    if (eachSide) put("eachSide", true)
}

/** A prescribed set: the numbers the coach gave, each omitted when not given, and `side` as a logged set spells it. */
internal fun PrescribedSet.toJson(): JSONObject = JSONObject().apply {
    weightLb?.let { put("weightLb", it) }
    reps?.let { put("reps", it) }
    rpe?.let { put("rpe", it) }
    durationSec?.let { put("durationSec", it) }
    distanceMeters?.let { put("distanceMeters", it) }
    side?.let { put("side", it.wire) }
    kind?.let { put("kind", it.wire) }
}

internal fun prescribedSetFromJson(o: JSONObject): PrescribedSet = PrescribedSet(
    weightLb = o.finiteDoubleOrNull("weightLb"),
    reps = o.finiteIntOrNull("reps"),
    rpe = o.finiteDoubleOrNull("rpe"),
    durationSec = o.finiteIntOrNull("durationSec"),
    distanceMeters = o.finiteDoubleOrNull("distanceMeters"),
    side = SetSide.fromWire(if (o.isNull("side")) null else o.optString("side", "")),
    kind = SetKind.fromWire(o.opt("kind"))
)

/** Lenient: a missing or malformed `prescribed` is none, a set that is not an object is skipped. */
internal fun JSONObject.prescribedOrNull(): List<PrescribedSet>? {
    val array = optJSONArray("prescribed") ?: return null
    return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::prescribedSetFromJson) }
        .firstStraight { copy(kind = null) }
}

/** Only `true` is each side; anything else, or nothing, is not. */
internal fun JSONObject.eachSideFlag(): Boolean = opt("eachSide") == true

internal fun loggedExerciseFromJson(o: JSONObject): LoggedExercise {
    val setsArray = o.optJSONArray("sets")
    val sets = if (setsArray == null) emptyList() else
        (0 until setsArray.length()).map { workoutSetFromJson(setsArray.getJSONObject(it)) }
            .firstStraight { copy(kind = null) }
    return LoggedExercise(
        id = o.optString("id", UUID.randomUUID().toString()),
        name = o.optString("name", ""),
        equipment = o.optString("equipment", ""),
        sets = sets,
        note = o.optString("note", ""),
        prescribed = o.prescribedOrNull(),
        eachSide = o.eachSideFlag(),
        // Lenient: anything but a positive integer is not grouped. The session's runs are
        // renumbered as it is read ([workoutSessionFromJson]), so a group of one is none.
        group = SetTypes.groupOf(o.opt("group"))
    )
}

internal fun WorkoutSession.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("date", date)
    put("name", name)
    put("note", note)
    put("startedAt", startedAt)
    averageBpm?.let { put("averageBpm", it) }
    maxBpm?.let { put("maxBpm", it) }
    // Groups as the wire would number them: a superset left with one member, after the other was
    // removed from the day, is written as no group at all.
    val groups = SetTypes.runs(exercises.map { it.group })
    put("exercises", JSONArray().also { array ->
        exercises.forEachIndexed { i, e -> array.put(e.copy(group = groups[i]).toJson()) }
    })
}

internal fun workoutSessionFromJson(o: JSONObject): WorkoutSession {
    val exercisesArray = o.optJSONArray("exercises")
    val exercises = if (exercisesArray == null) emptyList() else
        (0 until exercisesArray.length()).map {
            loggedExerciseFromJson(exercisesArray.getJSONObject(it))
        }.regrouped({ group }) { copy(group = it) }
    return WorkoutSession(
        id = o.optString("id", UUID.randomUUID().toString()),
        date = o.optString("date", todayKey()),
        name = o.optString("name", ""),
        note = o.optString("note", ""),
        exercises = exercises,
        startedAt = o.finiteLong("startedAt", 0L),
        averageBpm = o.bpmOrNull("averageBpm"),
        maxBpm = o.bpmOrNull("maxBpm")
    )
}

/**
 * A list of exercises with its groups renumbered as the wire would number them ([SetTypes.runs]):
 * 1, 2, 3... in order, a group of one removed. The same list when nothing changes -- every list
 * written before set types.
 */
internal fun <T> List<T>.regrouped(group: T.() -> Int?, withGroup: T.(Int?) -> T): List<T> {
    val runs = SetTypes.runs(map { it.group() })
    if (runs == map { it.group() }) return this
    return mapIndexed { i, e -> e.withGroup(runs[i]) }
}

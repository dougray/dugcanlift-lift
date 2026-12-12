package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.DayKey
import com.dugcanlift.kit.DeloadRule
import com.dugcanlift.macrocalc.KitWords
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import com.dugcanlift.macrocalc.R
import com.dugcanlift.macrocalc.L10n

/**
 * A lighter week: when to suggest one, and what the next weight says during one. LIFT superproject
 * spec `2026-12-02-train-from-alpha-progression-design.md`, item 22; the rule and its words are the
 * kit's [DeloadRule], checked against `deload-cases.json`. This holds what the app hands it.
 *
 * - Per lift (name and equipment), the best estimated 1RM of each day's straight working sets --
 *   warm-ups, drop sets and rest-pause left out, as [ProgressionRule.sessions] reads a day -- newest
 *   day first. A day the lift was logged a side at a time is left out, as the next weight leaves it.
 * - **Never for a routine a coach scheduled**: a session started from a booked routine is not read,
 *   so its lifts are not counted. The next weight's line on it is unchanged.
 * - Sessions inside a lighter week are not read, here or by the next weight.
 *
 * State is on this phone only ([State]): the last eight weeks taken and the snooze. "Start a
 * lighter week" writes today to today + 6; "End it now" sets its end to yesterday, and a week
 * started today and ended at once is removed.
 */
object LighterWeek {
    const val ENABLED_KEY = "suggests_lighter_week"
    const val STATE_KEY = "lighter_weeks"
    private const val KEPT = 8

    data class Window(val from: String, val to: String) {
        fun holds(day: String): Boolean = day in from..to
    }

    data class State(val weeks: List<Window> = emptyList(), val snoozedUntil: String? = null) {

        /** The lighter week [today] is in, or null. */
        fun active(today: String): Window? = weeks.lastOrNull { it.holds(today) }

        /** The end of the latest lighter week that has ended by [today] or ends later: the gap's start. */
        val lastEnd: String? get() = weeks.maxOfOrNull { it.to }

        fun isInside(day: String): Boolean = weeks.any { it.holds(day) }

        fun starting(today: String): State =
            copy(weeks = (weeks + Window(today, DayKey.adding(DeloadRule.LENGTH_DAYS - 1, today))).takeLast(KEPT))

        fun snoozing(today: String): State = copy(snoozedUntil = DayKey.adding(DeloadRule.SNOOZE_DAYS, today))

        fun ending(today: String): State {
            val current = active(today) ?: return this
            val yesterday = DayKey.adding(-1, today)
            val rest = weeks.filterNot { it == current }
            return copy(weeks = if (current.from >= today) rest else rest + current.copy(to = yesterday))
        }

        fun toJson(): String = JSONObject().apply {
            put("weeks", JSONArray().also { a -> weeks.forEach { a.put(JSONObject().put("from", it.from).put("to", it.to)) } })
            snoozedUntil?.let { put("snoozedUntil", it) }
        }.toString()

        companion object {
            fun fromJson(raw: String?): State {
                if (raw == null) return State()
                return runCatching {
                    val o = JSONObject(raw)
                    val a = o.optJSONArray("weeks") ?: JSONArray()
                    val weeks = (0 until a.length()).mapNotNull { i ->
                        val w = a.optJSONObject(i) ?: return@mapNotNull null
                        val from = w.optString("from", "")
                        val to = w.optString("to", "")
                        if ((DayKey.parse(from) != null) && (DayKey.parse(to) != null) && from <= to) Window(from, to) else null
                    }
                    State(weeks, o.optString("snoozedUntil", "").takeIf { (DayKey.parse(it) != null) })
                }.getOrDefault(State())
            }
        }
    }

    /** The lifts the rule reads, newest day first, coach routines and lighter weeks left out. */
    fun lifts(
        sessions: List<WorkoutSession>,
        routines: List<Routine>,
        bookings: List<ScheduledSession>,
        state: State
    ): List<DeloadRule.Lift> {
        val coachRoutines = bookings.map { it.routineId }.toSet()
        val read = sessions.filter { session ->
            !state.isInside(session.date) &&
                ProgressionRule.routineOf(session, routines, bookings)?.id?.let { it in coachRoutines } != true
        }
        val names = LinkedHashMap<String, String>()
        val byLift = HashMap<String, MutableMap<String, MutableList<WorkoutSet>>>()
        read.sortedByDescending { it.startedAt }.forEach { session ->
            session.exercises.forEach { e ->
                if (e.matchKey.startsWith("|")) return@forEach
                names.putIfAbsent(e.matchKey, e.displayName)
                byLift.getOrPut(e.matchKey) { HashMap() }.getOrPut(session.date) { ArrayList() } += e.sets
            }
        }
        return names.mapNotNull { (key, name) ->
            val days = byLift[key] ?: return@mapNotNull null
            val list = days.entries.sortedByDescending { it.key }.mapNotNull { (day, sets) ->
                if (sets.any { it.side != null }) return@mapNotNull null
                bestE1RM(sets)?.let { DeloadRule.Session(day, it) }
            }
            if (list.isEmpty()) null else DeloadRule.Lift(name, list)
        }
    }

    /** Epley on the day's best straight working set. Null when the day has none with weight and reps. */
    fun bestE1RM(sets: List<WorkoutSet>): Double? =
        sets.filter { !it.isWarmup && it.kind == null }.mapNotNull { set ->
            val w = set.weightLb ?: return@mapNotNull null
            val r = set.reps ?: return@mapNotNull null
            if (w > 0 && r > 0) w * (1.0 + r / 30.0) else null
        }.maxOrNull()

    /** The card, or null: off, during a lighter week (the card says that instead), or nothing stalled. */
    fun suggestion(
        enabled: Boolean,
        today: String,
        sessions: List<WorkoutSession>,
        routines: List<Routine>,
        bookings: List<ScheduledSession>,
        state: State
    ): DeloadRule.Suggestion? {
        if (!enabled || state.active(today) != null) return null
        return DeloadRule.suggestion(
            lifts(sessions, routines, bookings, state), today, state.lastEnd, state.snoozedUntil, KitWords.deload
        )
    }

    /** "Lighter week until Tue, Dec 9". */
    fun untilLine(window: Window, locale: Locale = Locale.getDefault()): String =
        L10n.s(R.string.lighter_until, ProgressionRule.day(window.to, locale))

    val START: String get() = L10n.s(R.string.lighter_start)
    val NOT_NOW: String get() = L10n.s(R.string.lighter_not_now)
    val END: String get() = L10n.s(R.string.lighter_end)
    val SETTINGS_LABEL: String get() = L10n.s(R.string.lighter_settings)
}

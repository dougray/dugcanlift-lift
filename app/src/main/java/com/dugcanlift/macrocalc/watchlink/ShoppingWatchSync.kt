package com.dugcanlift.macrocalc.watchlink

import com.dugcanlift.kit.ShoppingAmountFormat
import com.dugcanlift.liftkit.link.LinkMessage
import com.dugcanlift.liftkit.link.LinkSession
import com.dugcanlift.liftkit.link.LinkState
import com.dugcanlift.liftkit.link.ShoppingSnapshot
import com.dugcanlift.liftkit.link.ShoppingTick
import com.dugcanlift.macrocalc.KitWords
import com.dugcanlift.macrocalc.data.AddedShoppingItem
import com.dugcanlift.macrocalc.data.PlannedMeal
import com.dugcanlift.macrocalc.data.Recipe
import com.dugcanlift.macrocalc.data.ShoppingList
import com.dugcanlift.macrocalc.data.ShoppingRow
import com.dugcanlift.macrocalc.data.ShoppingRows
import com.dugcanlift.macrocalc.data.planBetween
import com.dugcanlift.macrocalc.data.todayKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.Locale.ROOT

/**
 * The shopping list on the Wear OS watch (LIFT Link version 6; LIFT superproject plan
 * `2026-11-12-recime-4-watch-shopping-list.md` Task 6, as amended by `2026-11-30-recime-features.md`
 * Phase W). The rules, with no Bluetooth in them: which rows the list holds, the snapshot the watch
 * is sent, and whether a tick from the watch is applied. [WatchLinkTransport] only moves the bytes.
 *
 * - **The list is the phone's list.** [rows] is what Cook -> Shopping shows, derived and added, so
 *   the screen and the watch cannot disagree about what is on it.
 * - **Always by aisle on the watch**, in the kit's aisle order, whatever the phone's "Group by aisle"
 *   switch says, with no empty aisle. The watch never carries the aisle table: the headings travel.
 * - A line's `key` is its tick key here (`added:<lowercase id>` for an added line), its `amounts` the
 *   text the phone row shows under the name, and its note travels when it has one. The link caps
 *   every string and the line count itself (`ShoppingSnapshot.capped`).
 * - **A tick from the watch is the person's own tick**, applied only when it is newer than this
 *   phone's own last change to that key, and dropped when its key is no longer on the list.
 */
object ShoppingWatchSync {

    /** Today plus six, as local day keys: the week the list is built from. The screen's rule too. */
    fun upcomingDays(today: Calendar = Calendar.getInstance()): List<String> {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return (0 until 7).map { offset ->
            val day = today.clone() as Calendar
            day.add(Calendar.DAY_OF_YEAR, offset)
            format.format(day.time)
        }
    }

    /**
     * Today's day key now and again each time the day turns over, so a list kept current all day
     * drops yesterday's meals at midnight. Wakes at local midnight, or every 15 minutes at most, so
     * a clock or time zone change is caught too; emits only when the key changes.
     */
    fun dayKeys(): Flow<String> = flow {
        while (true) {
            emit(todayKey())
            val now = Calendar.getInstance()
            val midnight = (now.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 1); set(Calendar.MILLISECOND, 0)
            }
            delay(minOf(midnight.timeInMillis - now.timeInMillis, 15 * 60 * 1000L).coerceAtLeast(1000L))
        }
    }.distinctUntilChanged()

    /** The rows Cook -> Shopping shows for [days]: the plan's lines and the added ones, as one list. */
    fun rows(
        recipes: List<Recipe>,
        plan: List<PlannedMeal>,
        added: List<AddedShoppingItem>,
        notes: Map<String, String>,
        days: List<String>
    ): List<ShoppingRow> {
        val upcoming = plan.planBetween(days.first(), days.last())
        val lines = ShoppingList.build(upcoming, recipes.associateBy { it.id })
        return ShoppingRows.merge(lines, added, notes)
    }

    /**
     * What the phone row shows under the name: the amounts, then any text that never parsed, joined
     * as the kit's `ShoppingListText` joins them (unparsed text that only repeats the name left out).
     * Empty when the row shows nothing, as an added line does.
     */
    fun amountsText(row: ShoppingRow): String = when (row) {
        is ShoppingRow.Added -> ""
        is ShoppingRow.Derived -> {
            val name = row.name.trim().lowercase(ROOT)
            buildList {
                if (row.line.amounts.isNotEmpty()) add(ShoppingAmountFormat.label(row.line.amounts))
                addAll(row.line.unparsed.filter { it.trim().lowercase(ROOT) != name })
            }.joinToString(" + ")
        }
    }

    /** The snapshot the watch is sent: every row, by aisle, ticked as the phone has it. */
    fun snapshot(rows: List<ShoppingRow>, checked: Set<String>, generatedAtEpochSec: Long): ShoppingSnapshot =
        ShoppingSnapshot(
            generatedAtEpochSec = generatedAtEpochSec,
            sections = ShoppingRows.grouped(rows).map { (aisle, inAisle) ->
                ShoppingSnapshot.Section(
                    aisle = aisle.id,
                    heading = KitWords.aisle(aisle),
                    lines = inAisle.map { row ->
                        ShoppingSnapshot.Line(
                            key = row.tickKey,
                            name = row.name,
                            amounts = amountsText(row),
                            ticked = row.tickKey in checked,
                            note = row.note?.takeIf { it.isNotBlank() }
                        )
                    }
                )
            }
        )

    /**
     * The phone's key a watch [tick] is for, or null when it is not applied: no row on the list has
     * that key (compared as the watch saw it, cut by `ShoppingSnapshot.cap`), or the phone changed that
     * line at or after the moment the watch ticked it. [lastChanged] is this phone's own last change
     * to each key, in epoch seconds.
     */
    fun keyToApply(tick: ShoppingTick, rows: List<ShoppingRow>, lastChanged: Map<String, Long>): String? {
        val key = rows.firstOrNull { ShoppingSnapshot.cap(it.tickKey) == tick.key }?.tickKey ?: return null
        val phoneChanged = lastChanged[key]
        return if (phoneChanged != null && phoneChanged >= tick.atEpochSec) null else key
    }
}

/**
 * When the list goes to the watch. On every settle of the link, always (a watch that was away has
 * an old list or none). Between settles, only when the list differs from what was last sent, so a
 * write that changes nothing the watch shows sends nothing. After a tick from the watch that was not
 * applied, always, so the watch's own optimistic tick is put right. A link that settled below
 * version 6 is sent nothing: `LinkSession.pushShoppingList` returns null there.
 */
class ShoppingWatchFeed {

    private var lastSent: List<ShoppingSnapshot.Section>? = null

    fun onLinkReady(session: LinkSession, list: ShoppingSnapshot): LinkMessage? {
        lastSent = null
        return send(session, list)
    }

    fun onListChanged(session: LinkSession?, list: ShoppingSnapshot): LinkMessage? {
        if (session == null || list.sections == lastSent) return null
        return send(session, list)
    }

    fun afterTick(session: LinkSession?, list: ShoppingSnapshot, applied: Boolean): LinkMessage? {
        if (session == null) return null
        return if (applied) onListChanged(session, list) else send(session, list)
    }

    private fun send(session: LinkSession, list: ShoppingSnapshot): LinkMessage? {
        if (session.state != LinkState.READY) return null
        return session.pushShoppingList(list)?.also { lastSent = list.sections }
    }
}

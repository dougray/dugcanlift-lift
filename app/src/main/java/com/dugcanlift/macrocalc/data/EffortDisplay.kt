package com.dugcanlift.macrocalc.data

import com.dugcanlift.kit.Effort
import com.dugcanlift.kit.EffortScale

/**
 * How effort reads on this phone: RPE as logged, or RIR ("Show effort as RIR", Home → Training
 * settings). LIFT superproject spec `2026-12-02-train-from-alpha-progression-design.md`, item 27.
 *
 * **Display only.** Storage, the backup, the CSV, SHARE-FORMAT and PLAN-FORMAT stay RPE; a typed RIR
 * is stored as the RPE it means ([toStored]). The words and the arithmetic are the kit's [Effort],
 * checked against `effort-cases.json`. Under RPE a line reads as it did before this existed (`@8`,
 * `RPE 8`); the one change is the kit's two-decimal rounding, so a stored 7.333 reads `@7.33`.
 *
 * One process-wide value, set from [SettingsStore.showsEffortAsRir] at launch and when it changes:
 * the setting is on Home and every line that prints effort is on another screen, read as it opens.
 */
object EffortDisplay {
    const val ENABLED_KEY = "shows_effort_as_rir"

    @Volatile
    var scale: EffortScale = EffortScale.RPE

    fun scaleFor(rir: Boolean): EffortScale = if (rir) EffortScale.RIR else EffortScale.RPE

    /** Beside a set: "@8", or "RIR 2". */
    fun inline(rpe: Double, scale: EffortScale = this.scale): String = Effort.inline(rpe, scale)

    /** With its label: "RPE 8", or "RIR 2". */
    fun labeled(rpe: Double, scale: EffortScale = this.scale): String = Effort.labeled(rpe, scale)

    /** A field's label: "RPE" or "RIR". */
    fun label(scale: EffortScale = this.scale): String = Effort.label(scale)

    /** What a field shows for a stored RPE: "8", or "2" under RIR. */
    fun fieldText(rpe: Double, scale: EffortScale = this.scale): String = Effort.text(rpe, scale)

    /**
     * The RPE to store for what was typed: RIR 2 stores RPE 8, rounded to two decimals. Outside
     * 0...10 is refused (null) on either scale, as `effort-cases.json` has it -- before this an RPE of
     * 11 was stored as typed.
     */
    fun toStored(typed: String, scale: EffortScale = this.scale): Double? {
        val value = typed.trim().toDoubleOrNull() ?: return null
        return Effort.rpe(value, scale)
    }

    const val SETTINGS_FOOTER =
        "RIR is reps in reserve: how many more you could have done. LIFT shows it as 10 − RPE and " +
            "still saves RPE, so your log and your coach read the same."
}

package com.dugcanlift.macrocalc

import kotlin.math.roundToInt
import androidx.annotation.StringRes

/**
 * Ported to match the calculator at dugcanlift.com exactly, including its
 * rounding order. Any change here should be mirrored on the site, or the two
 * will hand the same person different numbers.
 */

enum class Sex(@StringRes private val labelRes: Int) {
    MALE(R.string.sex_male),
    FEMALE(R.string.sex_female);

    val label: String get() = L10n.s(labelRes)
}

enum class Activity(@StringRes private val labelRes: Int, @StringRes private val descriptionRes: Int, val factor: Double) {
    SEDENTARY(R.string.activity_sedentary, R.string.activity_sedentary_desc, 1.200),
    LIGHT(R.string.activity_light, R.string.activity_light_desc, 1.375),
    MODERATE(R.string.activity_moderate, R.string.activity_moderate_desc, 1.550),
    ACTIVE(R.string.activity_active, R.string.activity_active_desc, 1.725),
    VERY_ACTIVE(R.string.activity_very_active, R.string.activity_very_active_desc, 1.900);

    val label: String get() = L10n.s(labelRes)
    val description: String get() = L10n.s(descriptionRes)
}

/** Calorie adjustment applied to TDEE, in kcal. Additive, matching the site. */
enum class Goal(@StringRes private val labelRes: Int, val adjustKcal: Int) {
    LOSE(R.string.goal_lose, -500),
    MAINTAIN(R.string.goal_maintain, 0),
    GAIN(R.string.goal_gain, 300);

    val label: String get() = L10n.s(labelRes)
}

enum class ProteinTarget(val label: String, val gramsPerLb: Double) {
    P07("0.7 g/lb", 0.7),
    P08("0.8 g/lb", 0.8),
    P10("1.0 g/lb", 1.0)
}

enum class FatTarget(val label: String, val fraction: Double) {
    F20("20%", 0.20),
    F25("25%", 0.25),
    F30("30%", 0.30),
    F35("35%", 0.35)
}

data class MacroResult(
    val calories: Int,
    val proteinG: Int,
    val fatG: Int,
    val carbsG: Int,
    val fiberG: Int
)

fun calculateMacros(
    sex: Sex,
    age: Int,
    weightLb: Double,
    heightIn: Double,
    activity: Activity,
    goal: Goal,
    proteinTarget: ProteinTarget = ProteinTarget.P08,
    fatTarget: FatTarget = FatTarget.F25
): MacroResult {
    val weightKg = weightLb * 0.453592
    val heightCm = heightIn * 2.54

    // Mifflin-St Jeor
    val bmr = if (sex == Sex.MALE) {
        10.0 * weightKg + 6.25 * heightCm - 5.0 * age + 5.0
    } else {
        10.0 * weightKg + 6.25 * heightCm - 5.0 * age - 161.0
    }

    val tdee = bmr * activity.factor
    val targetCalories = (tdee + goal.adjustKcal).roundToInt()

    // Protein is set from bodyweight, then its calories come off the top.
    val proteinG = (proteinTarget.gramsPerLb * weightLb).roundToInt()
    val proteinCal = proteinG * 4

    // Fat is a share of total calories.
    val fatG = (targetCalories * fatTarget.fraction / 9.0).roundToInt()

    // Carbs take what's left. Note this uses the ROUNDED fat grams, exactly as
    // the site does — using the unrounded value would drift by a gram or two.
    val remainingCal = targetCalories - proteinCal - (fatG * 9)
    val carbsG = (maxOf(remainingCal, 0) / 4.0).roundToInt()

    // Dietary Guidelines: 14 g per 1000 kcal.
    val fiberG = (targetCalories / 1000.0 * 14.0).roundToInt()

    return MacroResult(
        calories = targetCalories,
        proteinG = proteinG,
        fatG = fatG,
        carbsG = carbsG,
        fiberG = fiberG
    )
}

package com.example.tracker.ui.workout

import com.example.tracker.domain.model.WeightUnit
import com.example.tracker.ui.common.toWesternDigits
import kotlin.math.roundToInt

/**
 * Parsing, validation and stepping for the weight and reps a user types into a set.
 * Works on text so half-typed input such as "47." survives until the user finishes typing.
 */
internal object SetInput {
    const val REPS_STEP = 1
    private const val MAX_WEIGHT_KG = 1_000.0
    private const val MAX_REPS = 999

    /** Weights show at most two decimals. */
    private const val HUNDREDTHS = 100.0

    /**
     * The typed weight in kilograms, read in [unit] (≥ 0, "," or "." as the decimal separator,
     * Arabic digits accepted); null if invalid.
     */
    fun parseWeight(text: String, unit: WeightUnit = WeightUnit.KG): Double? =
        parseNumber(text)?.takeIf { it >= 0.0 }?.let(unit::toKg)?.takeIf { it <= MAX_WEIGHT_KG }

    /** Reps ≥ 1 (a set with no reps isn't a set); null if invalid. */
    fun parseReps(text: String): Int? =
        text.toWesternDigits().trim().toIntOrNull()?.takeIf { it in 1..MAX_REPS }

    /** [kg] as typed in [unit]: "50" or "47.5"; empty when there is no value yet. */
    fun formatWeight(kg: Double?, unit: WeightUnit = WeightUnit.KG): String {
        if (kg == null) return ""
        val rounded = (unit.fromKg(kg) * HUNDREDTHS).roundToInt() / HUNDREDTHS
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }

    fun formatReps(reps: Int?): String = reps?.toString().orEmpty()

    /**
     * Adds [steps] of [unit]'s step (2.5 kg or 5 lb) to the typed weight, which is in [unit];
     * empty counts as 0, and it never goes below 0.
     */
    fun stepWeight(text: String, steps: Int, unit: WeightUnit = WeightUnit.KG): String {
        val current = parseNumber(text) ?: 0.0
        val max = unit.fromKg(MAX_WEIGHT_KG)
        return formatWeight(unit.toKg((current + steps * unit.step).coerceIn(0.0, max)), unit)
    }

    private fun parseNumber(text: String): Double? = text.toWesternDigits().trim().replace(',', '.').toDoubleOrNull()

    /** Adds [steps] reps to the typed reps (empty counts as 0), never below 1. */
    fun stepReps(text: String, steps: Int): String {
        val current = text.toWesternDigits().trim().toIntOrNull() ?: 0
        return formatReps((current + steps * REPS_STEP).coerceIn(1, MAX_REPS))
    }
}

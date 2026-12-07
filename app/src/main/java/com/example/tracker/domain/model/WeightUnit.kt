package com.example.tracker.domain.model

/**
 * The unit weights are shown and typed in. Everything is stored in kilograms, so switching
 * units never changes history; only what's on screen is converted.
 */
enum class WeightUnit {
    KG,
    LB;

    /** [kg] in this unit. */
    fun fromKg(kg: Double): Double = if (this == KG) kg else kg / KG_PER_LB

    /** A [value] in this unit, in kilograms. */
    fun toKg(value: Double): Double = if (this == KG) value else value * KG_PER_LB

    /** How much the + and − buttons change a typed weight: the smallest common plate pair. */
    val step: Double get() = if (this == KG) KG_STEP else LB_STEP

    companion object {
        /** The international pound, exactly. */
        const val KG_PER_LB = 0.45359237
        private const val KG_STEP = 2.5
        private const val LB_STEP = 5.0
    }
}

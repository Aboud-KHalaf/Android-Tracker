package com.example.tracker.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.example.tracker.R
import com.example.tracker.domain.model.WorkoutSet

/** A set's result, as shown in summaries. */
sealed interface SetValueUi {
    data class WeightReps(val weightKg: Double, val reps: Int) : SetValueUi
    data class Hold(val seconds: Int) : SetValueUi
}

/** The set's logged or planned value, or null if it has none yet. */
fun WorkoutSet.toSetValue(): SetValueUi? = when {
    weightKg != null && reps != null -> SetValueUi.WeightReps(weightKg, reps)
    durationSeconds != null -> SetValueUi.Hold(durationSeconds)
    else -> null
}

/** "50 kg × 8" or "1:05". */
@Composable
@ReadOnlyComposable
fun SetValueUi.text(): String = when (this) {
    is SetValueUi.WeightReps ->
        stringResource(LocalWeightUnit.current.pick(R.string.set_weight_reps, R.string.set_weight_reps_lb), weightNumber(weightKg), reps)
    is SetValueUi.Hold -> formatClock(seconds)
}

/**
 * A list of sets in short form: "45×10 · 50×8 · 50×8 kg" for weights, "0:45 · 0:40" for holds.
 * Assumes all sets are of one kind, as they are within an exercise.
 */
@Composable
@ReadOnlyComposable
fun List<SetValueUi>.compactText(): String {
    val separator = stringResource(R.string.separator_dot)
    val parts = map { value ->
        when (value) {
            is SetValueUi.WeightReps ->
                stringResource(R.string.set_weight_reps_compact, weightNumber(value.weightKg), value.reps)
            is SetValueUi.Hold -> formatClock(value.seconds)
        }
    }
    val joined = parts.joinToString(separator)
    val weightsRes = LocalWeightUnit.current.pick(R.string.workout_last_time_weights, R.string.workout_last_time_weights_lb)
    return if (firstOrNull() is SetValueUi.WeightReps) stringResource(weightsRes, joined) else joined
}

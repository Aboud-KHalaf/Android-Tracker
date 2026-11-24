package com.example.tracker.domain.program

import com.example.tracker.domain.model.ExerciseConfig
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import java.time.DayOfWeek

/**
 * A complete program that isn't saved yet, e.g. one read from JSON an AI chat wrote. Saving
 * it creates the program, its days in this order, and any exercises missing from the library.
 */
data class ProgramDraft(
    val name: String,
    val days: List<DayDraft>,
) {
    val exerciseCount: Int get() = days.sumOf { it.exercises.size }
}

/** A training day of a [ProgramDraft]; [dayOfWeek] is null for a day done whenever the user likes. */
data class DayDraft(
    val name: String,
    val dayOfWeek: DayOfWeek?,
    val exercises: List<ExerciseDraft>,
)

/**
 * An exercise of a [DayDraft]. It is matched to a library exercise by name (ignoring case);
 * only when none matches is a new one created with [type] and [muscleGroup].
 */
data class ExerciseDraft(
    val name: String,
    val type: ExerciseType,
    val muscleGroup: MuscleGroup?,
    val config: ExerciseConfig,
)

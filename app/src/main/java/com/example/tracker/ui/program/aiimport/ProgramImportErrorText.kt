package com.example.tracker.ui.program.aiimport

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import com.example.tracker.R
import com.example.tracker.domain.program.ProgramImportError
import com.example.tracker.ui.common.currentLocale
import com.example.tracker.ui.common.fullName

/** What the user reads for each import problem. */
// One flat branch per error type; splitting it would only hide the mapping.
@Suppress("CyclomaticComplexMethod")
@Composable
@ReadOnlyComposable
fun ProgramImportError.message(): String = when (this) {
    ProgramImportError.NotJson -> stringResource(R.string.program_import_error_not_json)
    is ProgramImportError.UnsupportedVersion -> stringResource(R.string.program_import_error_version, version)
    ProgramImportError.MissingProgramName -> stringResource(R.string.program_import_error_program_name)
    ProgramImportError.NoDays -> stringResource(R.string.program_import_error_no_days)
    is ProgramImportError.TooManyDays -> stringResource(R.string.program_import_error_too_many_days, max)
    is ProgramImportError.MissingDayName -> stringResource(R.string.program_import_error_day_name, dayNumber)
    is ProgramImportError.UnknownWeekday -> stringResource(R.string.program_import_error_weekday, day, value)
    is ProgramImportError.DuplicateWeekday ->
        stringResource(R.string.program_import_error_duplicate_weekday, weekday.fullName(currentLocale()))
    is ProgramImportError.NoExercises -> stringResource(R.string.program_import_error_no_exercises, day)
    is ProgramImportError.TooManyExercises -> stringResource(R.string.program_import_error_too_many_exercises, day, max)
    is ProgramImportError.MissingExerciseName ->
        stringResource(R.string.program_import_error_exercise_name, day, exerciseNumber)
    is ProgramImportError.UnknownExerciseType -> stringResource(R.string.program_import_error_type, exercise, value)
    is ProgramImportError.InvalidSets -> stringResource(R.string.program_import_error_sets, exercise, max)
    is ProgramImportError.InvalidReps -> stringResource(R.string.program_import_error_reps, exercise)
    is ProgramImportError.InvalidWeight -> stringResource(R.string.program_import_error_weight, exercise)
    is ProgramImportError.InvalidDuration -> stringResource(R.string.program_import_error_duration, exercise)
}

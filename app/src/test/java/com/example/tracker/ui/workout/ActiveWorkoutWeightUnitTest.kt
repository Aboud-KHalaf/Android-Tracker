package com.example.tracker.ui.workout

import com.example.tracker.data.repository.FakeTimeProvider
import com.example.tracker.domain.model.Exercise
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.WeightUnit
import com.example.tracker.domain.model.Workout
import com.example.tracker.domain.model.WorkoutExercise
import com.example.tracker.domain.model.WorkoutSet
import com.example.tracker.testing.FakeExerciseRepository
import com.example.tracker.testing.FakeRestAlarm
import com.example.tracker.testing.FakeSettingsRepository
import com.example.tracker.testing.FakeWorkoutRepository
import com.example.tracker.testing.MainDispatcherRule
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Logging sets when the user counts in pounds: typed and shown in lb, stored in kg. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutWeightUnitTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val time = FakeTimeProvider(Instant.parse("2026-10-03T09:00:00Z"))
    private val workouts = FakeWorkoutRepository(now = { time.now() })
    private val settings = FakeSettingsRepository().apply { weightUnit.value = WeightUnit.LB }
    private val squat = Exercise("squat", "Squat", ExerciseType.WEIGHT_REPS)

    init {
        workouts.activeWorkout.value = Workout(
            id = "w1",
            planId = "legs",
            name = "Leg Day",
            startedAt = Instant.parse("2026-10-03T08:30:00Z"),
            finishedAt = null,
            // 102.0583 kg is 225 lb.
            exercises = listOf(WorkoutExercise("we", squat, 0, listOf(WorkoutSet("s1", 0, 102.0583, 5, null, null)))),
        )
    }

    private fun TestScope.editorOf(viewModel: ActiveWorkoutViewModel): () -> SetEditorUi.WeightReps {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return {
            val state = viewModel.uiState.value as ActiveWorkoutUiState.Success
            state.sets.filterIsInstance<SetRowUi.Active>().single().editor as SetEditorUi.WeightReps
        }
    }

    @Test
    fun storedKg_showsInPoundsAndStepsByFive() = runTest {
        val viewModel = ActiveWorkoutViewModel("w1", workouts, settings, FakeRestAlarm(), time, FakeExerciseRepository())
        val editor = editorOf(viewModel)

        assertEquals(SetEditorUi.WeightReps("225", "5", WeightUnit.LB), editor())

        viewModel.onWeightStep(1)
        assertEquals("230", editor().weightText)
    }

    @Test
    fun completingASet_savesTheTypedPoundsAsKg() = runTest {
        val viewModel = ActiveWorkoutViewModel("w1", workouts, settings, FakeRestAlarm(), time, FakeExerciseRepository())
        editorOf(viewModel)
        viewModel.onWeightTextChange("135")

        viewModel.onCompleteSet()

        assertEquals(61.235, workouts.set("s1").weightKg!!, 0.001)
    }
}

package com.example.tracker.ui.workout

import com.example.tracker.R
import com.example.tracker.data.repository.FakeTimeProvider
import com.example.tracker.domain.model.Exercise
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import com.example.tracker.domain.model.Workout
import com.example.tracker.domain.model.WorkoutExercise
import com.example.tracker.domain.model.WorkoutSet
import com.example.tracker.testing.FakeExerciseRepository
import com.example.tracker.testing.FakeRestAlarm
import com.example.tracker.testing.FakeSettingsRepository
import com.example.tracker.testing.FakeWorkoutRepository
import com.example.tracker.testing.MainDispatcherRule
import com.example.tracker.ui.common.ExerciseOptionUi
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Adding exercises to a workout in progress and taking them out. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutExerciseEditTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val time = FakeTimeProvider(Instant.parse("2026-10-03T09:00:00Z"))
    private val workouts = FakeWorkoutRepository(now = { time.now() })
    private val exercises = FakeExerciseRepository()
    private val started = Instant.parse("2026-10-03T08:30:00Z")

    private val bench = Exercise("bench", "Bench Press", ExerciseType.WEIGHT_REPS)
    private val incline = Exercise("incline", "Incline Dumbbell Press", ExerciseType.WEIGHT_REPS)

    private fun set(id: String, position: Int, kg: Double?, reps: Int?) = WorkoutSet(id, position, kg, reps, null, null)

    init {
        workouts.activeWorkout.value = Workout(
            id = "w1",
            planId = "push",
            name = "Push Day",
            startedAt = started,
            finishedAt = null,
            exercises = listOf(
                WorkoutExercise("we-bench", bench, 0, listOf(set("s1", 0, 50.0, 8), set("s2", 1, 50.0, 8))),
                WorkoutExercise("we-incline", incline, 1, listOf(set("s3", 0, 20.0, 10))),
            ),
        )
    }

    private fun createViewModel() =
        ActiveWorkoutViewModel("w1", workouts, FakeSettingsRepository(), FakeRestAlarm(), time, exercises)

    private fun TestScope.collectState(viewModel: ActiveWorkoutViewModel): () -> ActiveWorkoutUiState.Success {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return { viewModel.uiState.value as ActiveWorkoutUiState.Success }
    }

    @Test
    fun addExercise_appendsItWithLastTimesSetsAndOpensIt() = runTest {
        workouts.library["squat"] = Exercise("squat", "Squat", ExerciseType.WEIGHT_REPS, MuscleGroup.LEGS)
        workouts.lastTimes["squat"] = listOf(set("q1", 0, 100.0, 5), set("q2", 1, 100.0, 5))
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onAddExercise("squat")

        assertEquals(3, state().exerciseCount)
        assertEquals(2, state().exerciseIndex)
        assertEquals("Squat", state().exercise.name)
        assertEquals(2, state().sets.size)
    }

    @Test
    fun addExercise_withoutAMuscle_savesTheChosenOneFirst() = runTest {
        val row = Exercise("row", "Row", ExerciseType.WEIGHT_REPS)
        exercises.exercises.value = listOf(row)
        workouts.library["row"] = row
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onAddExercise("row", MuscleGroup.BACK)

        assertEquals(MuscleGroup.BACK, exercises.exercises.value.single().muscleGroup)
    }

    @Test
    fun createExercise_addsTheNewLibraryExercise() = runTest {
        workouts.library["exercise-1"] = Exercise("exercise-1", "Dips", ExerciseType.WEIGHT_REPS)
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onCreateExercise("  Dips ", ExerciseType.WEIGHT_REPS, MuscleGroup.CHEST)

        assertEquals(listOf("Dips" to ExerciseType.WEIGHT_REPS), exercises.createdExercises)
        assertEquals("Dips", state().exercise.name)
    }

    @Test
    fun addExercise_failure_showsMessage() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)

        // Not in the fake's library, so adding it fails.
        viewModel.onAddExercise("unknown")

        assertEquals(ActiveWorkoutEvent.ShowMessage(R.string.workout_error_add_exercise), viewModel.events.first())
    }

    @Test
    fun exerciseOptions_listTheLibrary() = runTest {
        exercises.exercises.value = listOf(Exercise("row", "Row", ExerciseType.WEIGHT_REPS, MuscleGroup.BACK))
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.exerciseOptions.collect {} }

        assertEquals(
            listOf(ExerciseOptionUi("row", "Row", ExerciseType.WEIGHT_REPS, MuscleGroup.BACK)),
            viewModel.exerciseOptions.value,
        )
    }

    @Test
    fun removeExercise_dropsTheOpenOneAndOpensItsNeighbour() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onNextExercise()

        viewModel.onRemoveExercise()

        assertEquals(1, state().exerciseCount)
        assertEquals("Bench Press", state().exercise.name)
    }

    @Test
    fun removingTheLastExercise_leavesTheWorkoutEmpty() = runTest {
        workouts.activeWorkout.value = workouts.activeWorkout.value!!.let { it.copy(exercises = it.exercises.take(1)) }
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onRemoveExercise()

        assertEquals(ActiveWorkoutUiState.Empty("Push Day", started), viewModel.uiState.value)
    }

    @Test
    fun emptyWorkout_firstExerciseAddedOpensIt() = runTest {
        workouts.activeWorkout.value = workouts.activeWorkout.value!!.copy(planId = null, exercises = emptyList())
        workouts.library["squat"] = Exercise("squat", "Squat", ExerciseType.WEIGHT_REPS, MuscleGroup.LEGS)
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(ActiveWorkoutUiState.Empty("Push Day", started), viewModel.uiState.value)

        viewModel.onAddExercise("squat")

        val state = viewModel.uiState.value as ActiveWorkoutUiState.Success
        assertEquals("Squat", state.exercise.name)
        assertEquals(1, state.exerciseCount)
    }

    @Test
    fun removeExercise_failure_showsMessage() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)
        workouts.writeError = IllegalStateException("disk")

        viewModel.onRemoveExercise()

        assertEquals(ActiveWorkoutEvent.ShowMessage(R.string.workout_error_remove_exercise), viewModel.events.first())
    }
}

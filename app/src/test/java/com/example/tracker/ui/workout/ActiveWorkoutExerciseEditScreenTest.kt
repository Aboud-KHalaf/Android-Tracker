package com.example.tracker.ui.workout

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.MuscleGroup
import com.example.tracker.ui.common.ExerciseOptionUi
import com.example.tracker.ui.common.SetValueUi
import com.example.tracker.ui.theme.TrackerTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ActiveWorkoutExerciseEditScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun state(exerciseCount: Int = 2) = ActiveWorkoutUiState.Success(
        workoutName = "Push Day",
        startedAt = Instant.now().minusSeconds(600),
        exerciseIndex = 0,
        exerciseCount = exerciseCount,
        exercise = CurrentExerciseUi("we", "bench", "Bench Press", ExerciseType.WEIGHT_REPS, lastTime = emptyList()),
        sets = listOf(SetRowUi.Active("s1", 1, SetValueUi.WeightReps(50.0, 8), SetEditorUi.WeightReps("50", "8"))),
        previousExerciseName = null,
        nextExerciseName = "Incline Press".takeIf { exerciseCount > 1 },
        completedSetCount = 0,
        openSetCount = 1,
    )

    @Test
    fun addExercise_picksOneFromTheLibrary() {
        val added = mutableListOf<String>()
        compose.setContent {
            TrackerTheme {
                ActiveWorkoutScreen(
                    uiState = state(),
                    actions = ActiveWorkoutActions(
                        exercises = WorkoutExerciseActions(onAdd = { id, _ -> added += id }),
                    ),
                    exerciseOptions = listOf(ExerciseOptionUi("squat", "Squat", ExerciseType.WEIGHT_REPS, MuscleGroup.LEGS)),
                )
            }
        }

        compose.onNodeWithText("Add exercise").performScrollTo().performClick()
        compose.onNodeWithText("Squat").performClick()

        assertEquals(listOf("squat"), added)
    }

    @Test
    fun removeExercise_asksFirst() {
        var removed = 0
        compose.setContent {
            TrackerTheme {
                ActiveWorkoutScreen(
                    uiState = state(),
                    actions = ActiveWorkoutActions(exercises = WorkoutExerciseActions(onRemove = { removed++ })),
                )
            }
        }

        compose.onNodeWithContentDescription("More options for Bench Press").performClick()
        compose.onNodeWithText("Remove from workout").performClick()
        compose.onNodeWithText("Remove Bench Press?").assertExists()
        compose.onNodeWithText("Remove").performClick()

        assertEquals(1, removed)
    }

    @Test
    fun emptyWorkout_offersToAddTheFirstExercise() {
        val added = mutableListOf<String>()
        compose.setContent {
            TrackerTheme {
                ActiveWorkoutScreen(
                    uiState = ActiveWorkoutUiState.Empty("Quick workout", Instant.now()),
                    actions = ActiveWorkoutActions(exercises = WorkoutExerciseActions(onAdd = { id, _ -> added += id })),
                    exerciseOptions = listOf(ExerciseOptionUi("squat", "Squat", ExerciseType.WEIGHT_REPS, MuscleGroup.LEGS)),
                )
            }
        }

        compose.onNodeWithText("No exercises yet").assertExists()
        compose.onNodeWithText("Add exercise").performClick()
        compose.onNodeWithText("Squat").performClick()

        assertEquals(listOf("squat"), added)
    }

    @Test
    fun emptyWorkout_finishingDiscardsIt() {
        var discarded = 0
        compose.setContent {
            TrackerTheme {
                ActiveWorkoutScreen(
                    uiState = ActiveWorkoutUiState.Empty("Quick workout", Instant.now()),
                    actions = ActiveWorkoutActions(onDiscard = { discarded++ }),
                )
            }
        }

        compose.onNodeWithText("Finish").performClick()
        compose.onNodeWithText("Discard").performClick()

        assertEquals(1, discarded)
    }
}

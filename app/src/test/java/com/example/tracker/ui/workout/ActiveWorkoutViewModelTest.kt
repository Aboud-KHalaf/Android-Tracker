package com.example.tracker.ui.workout

import androidx.lifecycle.SavedStateHandle
import com.example.tracker.R
import com.example.tracker.data.repository.FakeTimeProvider
import com.example.tracker.domain.model.Exercise
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.SetImprovement
import com.example.tracker.domain.model.SetType
import com.example.tracker.domain.model.Workout
import com.example.tracker.domain.model.WorkoutExercise
import com.example.tracker.domain.model.WorkoutSet
import com.example.tracker.domain.progress.toSessions
import com.example.tracker.domain.progress.weightSet
import com.example.tracker.domain.workout.RestKind
import com.example.tracker.domain.workout.RestTimes
import com.example.tracker.testing.FakeExerciseRepository
import com.example.tracker.testing.FakeRestAlarm
import com.example.tracker.testing.FakeSettingsRepository
import com.example.tracker.testing.FakeWorkoutRepository
import com.example.tracker.testing.MainDispatcherRule
import com.example.tracker.ui.common.SetValueUi
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val time = FakeTimeProvider(Instant.parse("2026-10-03T09:00:00Z"))
    private val workouts = FakeWorkoutRepository(now = { time.now() })
    private val restAlarm = FakeRestAlarm()
    private val exercises = FakeExerciseRepository()
    private val settings = FakeSettingsRepository().apply {
        restTimes.value = RestTimes(betweenSetsSeconds = 90, betweenExercisesSeconds = 120)
    }
    private val started = Instant.parse("2026-10-03T08:30:00Z")
    private val done = Instant.parse("2026-10-03T08:35:00Z")

    private val bench = Exercise("bench", "Bench Press", ExerciseType.WEIGHT_REPS)
    private val incline = Exercise("incline", "Incline Dumbbell Press", ExerciseType.WEIGHT_REPS)

    private fun set(id: String, position: Int, kg: Double?, reps: Int?, completed: Boolean = false) =
        WorkoutSet(id, position, kg, reps, null, if (completed) done else null)

    @Before
    fun setUp() {
        workouts.activeWorkout.value = Workout(
            id = "w1",
            planId = "push",
            name = "Push Day",
            startedAt = started,
            finishedAt = null,
            exercises = listOf(
                WorkoutExercise(
                    "we-bench", bench, 0,
                    listOf(set("s1", 0, 47.5, 10, completed = true), set("s2", 1, 50.0, 8), set("s3", 2, 50.0, 8)),
                ),
                WorkoutExercise("we-incline", incline, 1, listOf(set("s4", 0, 20.0, 10), set("s5", 1, 20.0, 10))),
            ),
        )
        workouts.lastTimes["bench"] = listOf(set("p1", 0, 45.0, 10), set("p2", 1, 50.0, 8), set("p3", 2, 50.0, 8))
    }

    private fun createViewModel() = ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises)

    private fun TestScope.collectState(viewModel: ActiveWorkoutViewModel): () -> ActiveWorkoutUiState.Success {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return { viewModel.uiState.value as ActiveWorkoutUiState.Success }
    }

    private fun ActiveWorkoutUiState.Success.active() = sets.filterIsInstance<SetRowUi.Active>().single()
    private fun ActiveWorkoutUiState.Success.editor() = active().editor as SetEditorUi.WeightReps

    @Test
    fun uiState_showsFirstOpenExerciseWithSetStates() = runTest {
        val state = collectState(createViewModel())()

        assertEquals("Push Day", state.workoutName)
        assertEquals(started, state.startedAt)
        assertEquals(0, state.exerciseIndex)
        assertEquals(2, state.exerciseCount)
        assertEquals("Bench Press", state.exercise.name)
        assertEquals(
            listOf(SetValueUi.WeightReps(45.0, 10), SetValueUi.WeightReps(50.0, 8), SetValueUi.WeightReps(50.0, 8)),
            state.exercise.lastTime,
        )
        assertEquals(
            listOf(
                SetRowUi.Done("s1", 1, SetValueUi.WeightReps(47.5, 10), SetImprovement.Weight(2.5)),
                SetRowUi.Active("s2", 2, SetValueUi.WeightReps(50.0, 8), SetEditorUi.WeightReps("50", "8")),
                SetRowUi.Upcoming("s3", 3, SetValueUi.WeightReps(50.0, 8)),
            ),
            state.sets,
        )
        assertNull(state.previousExerciseName)
        assertEquals("Incline Dumbbell Press", state.nextExerciseName)
        assertEquals(1, state.completedSetCount)
        assertEquals(4, state.openSetCount)
    }

    @Test
    fun steppersAndTyping_editTheDraftOnly() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onWeightStep(1)
        viewModel.onRepsStep(-1)
        assertEquals(SetEditorUi.WeightReps("52.5", "7"), state().editor())

        viewModel.onWeightTextChange("55,")
        assertEquals("55,", state().editor().weightText)
        assertEquals(50.0, workouts.set("s2").weightKg!!, 0.0)
    }

    @Test
    fun onUseLastTime_fillsTheSameSetFromLastTime() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onWeightTextChange("60")
        viewModel.onRepsTextChange("3")

        viewModel.onUseLastTime()

        assertEquals(SetEditorUi.WeightReps("50", "8"), state().editor())
    }

    @Test
    fun onCompleteSet_savesValuesMovesOnAndOffersUndo() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onWeightStep(1)

        viewModel.onCompleteSet()

        val saved = workouts.set("s2")
        assertEquals(52.5, saved.weightKg!!, 0.0)
        assertTrue(saved.isCompleted)
        assertEquals("s3", state().active().id)
        assertEquals(ActiveWorkoutEvent.SetCompleted("s2", 2), viewModel.events.first())

        viewModel.onUndoCompleteSet("s2")
        assertTrue(!workouts.set("s2").isCompleted)
        assertEquals("s2", state().active().id)
    }

    @Test
    fun onCompleteSet_invalidInput_isIgnored() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onRepsTextChange("0")
        assertTrue(!state().editor().canComplete)
        viewModel.onCompleteSet()

        assertTrue(!workouts.set("s2").isCompleted)
    }

    @Test
    fun completingLastSet_staysOnExercise() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onCompleteSet()
        viewModel.onCompleteSet()

        assertEquals(0, state().exerciseIndex)
        assertTrue(state().allSetsDone)
    }

    @Test
    fun onSelectSet_doneSetIsReopenedAndDraftOfPreviousSetSaved() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onRepsTextChange("9")

        viewModel.onSelectSet("s1")

        assertEquals(9, workouts.set("s2").reps)
        assertTrue(!workouts.set("s1").isCompleted)
        assertEquals("s1", state().active().id)
    }

    @Test
    fun onAddSet_andRemoveActiveSet() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onAddSet()
        assertEquals(4, state().sets.size)
        assertEquals(SetValueUi.WeightReps(50.0, 8), (state().sets.last() as SetRowUi.Upcoming).planned)

        viewModel.onRemoveActiveSet()
        assertEquals(listOf("s1", "s3", "new-set-1"), state().sets.map { it.id })
        assertEquals("s3", state().active().id)
    }

    @Test
    fun exerciseNavigation_staysInBounds() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onPreviousExercise()
        assertEquals(0, state().exerciseIndex)

        viewModel.onNextExercise()
        assertEquals(1, state().exerciseIndex)
        assertEquals("Bench Press", state().previousExerciseName)
        assertNull(state().nextExerciseName)
        assertTrue(state().exercise.lastTime.isEmpty())

        viewModel.onNextExercise()
        assertEquals(1, state().exerciseIndex)
    }

    @Test
    fun onFinishWorkout_finishesAndOpensItsSummary() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onFinishWorkout()

        assertNotNull(workouts.activeWorkout.value?.finishedAt)
        assertEquals(ActiveWorkoutEvent.WorkoutFinished("w1"), viewModel.events.first())
        assertEquals(ActiveWorkoutUiState.NotFound, viewModel.uiState.value)
    }

    @Test
    fun onDiscardWorkout_removesWorkout() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onDiscardWorkout()

        assertNull(workouts.activeWorkout.value)
        assertEquals(ActiveWorkoutEvent.WorkoutEnded, viewModel.events.first())
    }

    @Test
    fun failedSave_showsMessage() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)
        workouts.writeError = IllegalStateException("disk")

        viewModel.onCompleteSet()

        assertEquals(ActiveWorkoutEvent.ShowMessage(R.string.workout_error_save), viewModel.events.first())
    }

    // --- Timed (duration) sets ---

    private val plank = Exercise("plank", "Plank", ExerciseType.DURATION)

    /** A Plank-only workout: set h1 done at 0:50, h2 and h3 open, prefilled from last time. */
    private fun usePlankWorkout() {
        workouts.activeWorkout.value = workouts.activeWorkout.value!!.copy(
            exercises = listOf(
                WorkoutExercise(
                    "we-plank", plank, 0,
                    listOf(
                        WorkoutSet("h1", 0, null, null, 50, done),
                        WorkoutSet("h2", 1, null, null, 40, null),
                        WorkoutSet("h3", 2, null, null, 35, null),
                    ),
                ),
            ),
        )
        workouts.lastTimes["plank"] = listOf(
            WorkoutSet("q1", 0, null, null, 45, done),
            WorkoutSet("q2", 1, null, null, 40, done),
            WorkoutSet("q3", 2, null, null, 35, done),
        )
    }

    private fun ActiveWorkoutUiState.Success.hold() = active().editor as SetEditorUi.Duration

    @Test
    fun durationSet_startsFromZeroWithLastTimeAsTarget() = runTest {
        usePlankWorkout()
        val state = collectState(createViewModel())()

        assertEquals(SetRowUi.Done("h1", 1, SetValueUi.Hold(50), SetImprovement.Hold(5)), state.sets[0])
        assertEquals(SetEditorUi.Duration(bankedSeconds = 0, runningSince = null, targetSeconds = 40), state.hold())
        assertEquals(HoldStatus.BelowTarget(40), state.hold().statusAt(time.now()))
    }

    @Test
    fun timer_runsPausesAndAdjusts() = runTest {
        usePlankWorkout()
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onToggleTimer()
        assertTrue(state().hold().isRunning)
        time.advance(Duration.ofSeconds(30))
        assertEquals(30, state().hold().secondsAt(time.now()))

        viewModel.onToggleTimer()
        time.advance(Duration.ofSeconds(10)) // Paused: doesn't count.
        assertEquals(SetEditorUi.Duration(30, null, 40), state().hold())

        viewModel.onAdjustHold(15)
        assertEquals(HoldStatus.PastTarget(5), state().hold().statusAt(time.now()))
        viewModel.onAdjustHold(-60)
        assertEquals(0, state().hold().secondsAt(time.now()))
    }

    @Test
    fun adjustingWhileRunning_keepsRunning() = runTest {
        usePlankWorkout()
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onToggleTimer()
        time.advance(Duration.ofSeconds(20))
        viewModel.onAdjustHold(5)
        time.advance(Duration.ofSeconds(15))

        assertTrue(state().hold().isRunning)
        assertEquals(40, state().hold().secondsAt(time.now()))
        assertEquals(HoldStatus.MatchedTarget, state().hold().statusAt(time.now()))
    }

    @Test
    fun completeHold_savesElapsedSecondsAndMovesOn() = runTest {
        usePlankWorkout()
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onCompleteSet() // 0 s: nothing to log.
        assertTrue(!workouts.set("h2").isCompleted)

        viewModel.onToggleTimer()
        time.advance(Duration.ofSeconds(42))
        viewModel.onCompleteSet()

        assertEquals(42, workouts.set("h2").durationSeconds)
        assertTrue(workouts.set("h2").isCompleted)
        assertEquals(SetRowUi.Done("h2", 2, SetValueUi.Hold(42), SetImprovement.Hold(2)), state().sets[1])
        assertEquals("h3", state().active().id)
        assertEquals(0, state().hold().bankedSeconds)
    }

    @Test
    fun reopenedHold_continuesFromRecordedTime() = runTest {
        usePlankWorkout()
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onSelectSet("h1")

        assertEquals("h1", state().active().id)
        assertEquals(50, state().hold().bankedSeconds)
    }

    @Test
    fun switchingSets_savesRunningHold() = runTest {
        usePlankWorkout()
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onToggleTimer()
        time.advance(Duration.ofSeconds(25))
        viewModel.onSelectSet("h3")

        assertEquals(25, workouts.set("h2").durationSeconds)
        assertTrue(!workouts.set("h2").isCompleted)
    }

    @Test
    fun reopensOnTheExerciseStoredWithTheWorkout() = runTest {
        workouts.activeWorkout.value = workouts.activeWorkout.value!!.copy(currentExerciseIndex = 1)

        val state = collectState(createViewModel())()

        assertEquals("Incline Dumbbell Press", state.exercise.name)
    }

    @Test
    fun movingToAnotherExercise_storesItWithTheWorkout() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onNextExercise()

        assertEquals(1, workouts.activeWorkout.value!!.currentExerciseIndex)
    }

    @Test
    fun recreatedFromSavedState_keepsTheRunningHoldAndItsClock() = runTest {
        usePlankWorkout()
        val savedState = SavedStateHandle()
        val before = ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises, savedState)
        collectState(before)
        before.onToggleTimer()
        time.advance(Duration.ofSeconds(20))

        // Android ends the app in the background; its saved state comes back as plain values.
        val restored = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) })
        time.advance(Duration.ofSeconds(10))
        val after = collectState(ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises, restored))

        assertTrue(after().hold().isRunning)
        assertEquals(30, after().hold().secondsAt(time.now()))
    }

    @Test
    fun recreatedFromSavedState_keepsTypedInput() = runTest {
        val savedState = SavedStateHandle()
        val before = ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises, savedState)
        collectState(before)
        before.onWeightTextChange("52.5")

        val after = collectState(ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises, savedState))

        assertEquals(SetEditorUi.WeightReps("52.5", "8"), after().editor())
    }

    @Test
    fun onAppBackgrounded_storesTypedValuesWithoutCompletingTheSet() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onWeightTextChange("52.5")
        viewModel.onRepsTextChange("6")

        viewModel.onAppBackgrounded()

        assertEquals(52.5, workouts.set("s2").weightKg)
        assertEquals(6, workouts.set("s2").reps)
        assertNull(workouts.set("s2").completedAt)
        assertEquals(SetEditorUi.WeightReps("52.5", "6"), state().editor())
    }

    // --- Rest timer ---

    @Test
    fun completingASet_startsRestBetweenSets() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        assertNull(state().rest)

        viewModel.onCompleteSet()

        assertEquals(RestUi(RestKind.BETWEEN_SETS, time.now().plusSeconds(90), 90), state().rest)
        assertEquals(90, state().rest!!.remainingSecondsAt(time.now()))
        time.advance(Duration.ofSeconds(30))
        assertEquals(60, state().rest!!.remainingSecondsAt(time.now()))
    }

    @Test
    fun completingTheExercisesLastSet_startsRestBetweenExercises() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onCompleteSet()
        viewModel.onCompleteSet()

        assertEquals(RestUi(RestKind.BETWEEN_EXERCISES, time.now().plusSeconds(120), 120), state().rest)
    }

    @Test
    fun completingTheWorkoutsLastSet_doesNotRest() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        repeat(2) { viewModel.onCompleteSet() }
        viewModel.onNextExercise()
        viewModel.onCompleteSet()
        assertEquals(RestKind.BETWEEN_SETS, state().rest?.kind)

        viewModel.onCompleteSet()

        assertNull(state().rest)
    }

    @Test
    fun restBetweenExercises_endingOpensTheNextExercise() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        repeat(2) { viewModel.onCompleteSet() }
        assertEquals(NextExerciseUi(1, "Incline Dumbbell Press"), state().nextOpenExercise)
        assertEquals(0, state().exerciseIndex)

        viewModel.onEndRest()

        assertNull(state().rest)
        assertEquals(1, state().exerciseIndex)
        assertEquals(1, workouts.activeWorkout.value?.currentExerciseIndex)
    }

    @Test
    fun restBetweenSets_endingStaysOnTheExercise() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onCompleteSet()

        viewModel.onEndRest()

        assertNull(state().rest)
        assertEquals(0, state().exerciseIndex)
    }

    @Test
    fun restTurnedOffInSettings_doesNotRest() = runTest {
        settings.restTimes.value = RestTimes(betweenSetsSeconds = 0, betweenExercisesSeconds = 120)
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onCompleteSet()

        assertNull(state().rest)
    }

    @Test
    fun restCanBeAdjustedSkippedAndIsDroppedOnUndo() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onCompleteSet()

        viewModel.onAdjustRest(15)
        assertEquals(RestUi(RestKind.BETWEEN_SETS, time.now().plusSeconds(105), 105), state().rest)
        viewModel.onAdjustRest(-200) // Past zero: the rest is over.
        assertNull(state().rest)

        viewModel.onCompleteSet()
        viewModel.onEndRest()
        assertNull(state().rest)

        viewModel.onCompleteSet()
        viewModel.onUndoCompleteSet("s3")
        assertNull(state().rest)
    }

    @Test
    fun recreatedFromSavedState_keepsTheRestCountingDown() = runTest {
        val savedState = SavedStateHandle()
        val before = ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises, savedState)
        collectState(before)
        before.onCompleteSet()

        val restored = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) })
        time.advance(Duration.ofSeconds(40))
        val after = collectState(ActiveWorkoutViewModel("w1", workouts, settings, restAlarm, time, exercises, restored))

        assertEquals(50, after().rest!!.remainingSecondsAt(time.now()))
    }

    @Test
    fun backgroundedWhileResting_setsAnAlarmForTheEnd_andReturningCancelsIt() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)
        viewModel.onCompleteSet()

        viewModel.onAppBackgrounded()
        assertEquals(Triple("w1", RestKind.BETWEEN_SETS, time.now().plusSeconds(90)), restAlarm.scheduled)

        viewModel.onAppForegrounded()
        assertNull(restAlarm.scheduled)
    }

    @Test
    fun backgroundedWithoutARunningRest_setsNoAlarm() = runTest {
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onAppBackgrounded()
        assertNull(restAlarm.scheduled)

        viewModel.onCompleteSet()
        time.advance(Duration.ofSeconds(90)) // Already over.
        viewModel.onAppBackgrounded()
        assertNull(restAlarm.scheduled)
    }

    @Test
    fun warmUps_areNumberedApartAndNotComparedWithLastTime() = runTest {
        val state = collectState(createViewModel())

        workouts.addSet("we-bench", SetType.WARM_UP)

        val sets = state().sets
        assertEquals(listOf(1, 1, 2, 3), sets.map { it.number })
        assertEquals(listOf(SetType.WARM_UP, SetType.NORMAL, SetType.NORMAL, SetType.NORMAL), sets.map { it.type })
        // Set 1 still compares with last time's first working set.
        assertEquals(SetImprovement.Weight(2.5), (sets[1] as SetRowUi.Done).improvement)
        // The new warm-up is the first open set, so it is up next, with nothing to compare.
        assertEquals(SetType.WARM_UP, state().active().type)
        assertNull(state().active().lastTime)
        assertEquals(SetValueUi.WeightReps(50.0, 8), (sets[2] as SetRowUi.Upcoming).planned)
    }

    @Test
    fun onAddWarmUpSet_addsAWarmUpBeforeTheWorkingSets() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onAddWarmUpSet()

        assertEquals(SetType.WARM_UP, state().sets.first().type)
        assertEquals(4, state().sets.size)
    }

    @Test
    fun onSetActiveSetType_storesTheType() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onSetActiveSetType(SetType.FAILURE)

        assertEquals(SetType.FAILURE, workouts.set("s2").type)
        assertEquals(SetType.FAILURE, state().active().type)
    }

    @Test
    fun completingAWarmUp_reportsItAsAWarmUp() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onSetActiveSetType(SetType.WARM_UP)

        viewModel.onCompleteSet()

        assertEquals(ActiveWorkoutEvent.SetCompleted("s2", 1, SetType.WARM_UP), viewModel.events.first())
        assertTrue(state().sets.first { it.id == "s2" } is SetRowUi.Done)
    }

    @Test
    fun onSetActiveRpe_ratesTheActiveSetAndShowsItOnceDone() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onSetActiveRpe(8.0)
        assertEquals(8.0, state().active().rpe)
        viewModel.onCompleteSet()

        assertEquals(8.0, (state().sets.first { it.id == "s2" } as SetRowUi.Done).rpe)
        assertEquals(8.0, workouts.set("s2").rpe)
    }

    @Test
    fun onSetActiveRpe_null_clearsIt() = runTest {
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onSetActiveRpe(9.0)

        viewModel.onSetActiveRpe(null)

        assertNull(state().active().rpe)
    }

    @Test
    fun notes_areSavedAndShownWithLastTimesNote() = runTest {
        workouts.lastNotes["bench"] = "Shoulder tight"
        val viewModel = createViewModel()
        val state = collectState(viewModel)

        viewModel.onSetWorkoutNote("Good session")
        viewModel.onSetExerciseNote(" Felt fine ")

        assertEquals("Good session", state().workoutNote)
        assertEquals("Felt fine", state().exercise.note)
        assertEquals("Shoulder tight", state().exercise.lastTimeNote)
    }

    private fun supersetBenchAndIncline() {
        workouts.activeWorkout.value = workouts.activeWorkout.value!!.let { workout ->
            workout.copy(exercises = workout.exercises.map { it.copy(supersetGroup = "s") })
        }
    }

    @Test
    fun superset_completingASetGoesToThePartnerWithoutRest() = runTest {
        supersetBenchAndIncline()
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        assertEquals(listOf("Incline Dumbbell Press"), state().exercise.supersetPartners)

        viewModel.onCompleteSet()

        assertEquals(1, state().exerciseIndex)
        assertNull(state().rest)
        assertEquals(listOf("Bench Press"), state().exercise.supersetPartners)
        assertEquals(1, workouts.activeWorkout.value!!.currentExerciseIndex)
    }

    @Test
    fun superset_endOfRoundRestsAndGoesBack() = runTest {
        supersetBenchAndIncline()
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onCompleteSet()

        viewModel.onCompleteSet()

        assertEquals(0, state().exerciseIndex)
        assertEquals(RestKind.BETWEEN_SETS, state().rest?.kind)
    }

    @Test
    fun superset_undoGoesBackToTheSetsExercise() = runTest {
        supersetBenchAndIncline()
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onCompleteSet()

        viewModel.onUndoCompleteSet("s2")

        assertEquals(0, state().exerciseIndex)
        assertEquals("s2", state().active().id)
    }

    @Test
    fun completingASetPastTheAllTimeBest_isARecord() = runTest {
        workouts.sessions.value = mapOf("bench" to listOf(weightSet("old", 1, 50.0, 8)).toSessions())
        val viewModel = createViewModel()
        val state = collectState(viewModel)
        viewModel.onWeightTextChange("52.5")

        viewModel.onCompleteSet()

        assertEquals(ActiveWorkoutEvent.SetCompleted("s2", 2, isRecord = true), viewModel.events.first())
        assertTrue((state().sets.first { it.id == "s2" } as SetRowUi.Done).isRecord)
        // 47.5 kg was under the best, so the first set isn't one.
        assertFalse((state().sets.first { it.id == "s1" } as SetRowUi.Done).isRecord)
    }

    @Test
    fun matchingTheBest_isNotARecord() = runTest {
        workouts.sessions.value = mapOf("bench" to listOf(weightSet("old", 1, 50.0, 8)).toSessions())
        val viewModel = createViewModel()
        collectState(viewModel)

        viewModel.onCompleteSet()

        assertEquals(ActiveWorkoutEvent.SetCompleted("s2", 2, isRecord = false), viewModel.events.first())
    }
}

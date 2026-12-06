package com.example.tracker.data.repository

import com.example.tracker.data.local.TrackerDatabase
import com.example.tracker.domain.model.ExerciseConfig
import com.example.tracker.domain.model.ExerciseType
import com.example.tracker.domain.model.SetType
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OfflineFirstWorkoutRepositoryTest {

    private lateinit var database: TrackerDatabase
    private val time = FakeTimeProvider()
    private val ids = SequentialIds()
    private lateinit var exercises: OfflineFirstExerciseRepository
    private lateinit var plans: OfflineFirstPlanRepository
    private lateinit var workouts: OfflineFirstWorkoutRepository

    private lateinit var planId: String
    private lateinit var benchId: String
    private lateinit var plankId: String

    @Before
    fun setUp() = runTest {
        database = inMemoryDatabase()
        exercises = OfflineFirstExerciseRepository(database, time, ids)
        plans = OfflineFirstPlanRepository(database, time, ids)
        workouts = OfflineFirstWorkoutRepository(database, time, ids)

        planId = OfflineFirstProgramRepository(database, time, ids).newDay("Push Day")
        benchId = exercises.createExercise("Bench Press", ExerciseType.WEIGHT_REPS)
        plankId = exercises.createExercise("Plank", ExerciseType.DURATION)
        plans.addExercise(planId, benchId, ExerciseConfig(targetSets = 3))
        plans.addExercise(planId, plankId, ExerciseConfig(targetSets = 2))
    }

    @After
    fun tearDown() = database.close()

    /** Starts a workout, logs [benchSets] as completed bench sets, and finishes after 50 min. */
    private suspend fun logWorkout(benchSets: List<Pair<Double, Int>>): String {
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        benchSets.forEachIndexed { i, (kg, reps) ->
            val setId = bench.sets.getOrNull(i)?.id ?: workouts.addSet(bench.id)
            workouts.updateSet(setId, kg, reps, null)
            workouts.completeSet(setId)
        }
        time.advance(Duration.ofMinutes(50))
        workouts.finishWorkout(id)
        time.advance(Duration.ofDays(2))
        return id
    }

    @Test
    fun startWorkout_firstTime_createsTargetSetsWithoutValues() = runTest {
        val id = workouts.startWorkout(planId)

        val workout = workouts.observeActiveWorkout().first()!!
        assertEquals(id, workout.id)
        assertEquals("Push Day", workout.name)
        assertEquals(listOf("Bench Press", "Plank"), workout.exercises.map { it.exercise.name })
        assertEquals(listOf(3, 2), workout.exercises.map { it.sets.size })
        assertTrue(workout.exercises.flatMap { it.sets }.all { it.weightKg == null && !it.isCompleted })
    }

    @Test
    fun startWorkout_prefillsSetsFromLastTime() = runTest {
        logWorkout(listOf(45.0 to 10, 50.0 to 8))

        val id = workouts.startWorkout(planId)

        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        // Third set had no counterpart last time, so it copies the last one.
        assertEquals(listOf(45.0, 50.0, 50.0), bench.sets.map { it.weightKg })
        assertEquals(listOf(10, 8, 8), bench.sets.map { it.reps })
        assertEquals(listOf(45.0 to 10, 50.0 to 8), workouts.lastTimeSets(benchId).map { it.weightKg to it.reps })
    }

    @Test(expected = IllegalStateException::class)
    fun startWorkout_whileOneIsInProgress_isRejected() = runTest {
        workouts.startWorkout(planId)
        workouts.startWorkout(planId)
    }

    @Test
    fun finishWorkout_movesItToHistoryWithPersonalBestCount() = runTest {
        logWorkout(listOf(40.0 to 10))
        val second = logWorkout(listOf(42.5 to 8))

        assertNull(workouts.observeActiveWorkout().first())
        val history = workouts.observeHistory().first()
        assertEquals(listOf(second, history.last().id), history.map { it.id })
        assertEquals(listOf(1, 0), history.map { it.personalBestCount })
        assertEquals(Duration.ofMinutes(50), history.first().duration)
        assertEquals(2, history.first().exerciseCount)
    }

    @Test
    fun uncompletedSets_doNotCountTowardsProgress() = runTest {
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        workouts.updateSet(bench.sets[0].id, 100.0, 5, null) // never completed
        workouts.finishWorkout(id)

        assertTrue(workouts.observeExerciseSessions(benchId).first().isEmpty())
        assertTrue(workouts.lastTimeSets(benchId).isEmpty())
    }

    @Test
    fun reopenAndDeleteSet_updateTheWorkout() = runTest {
        val id = workouts.startWorkout(planId)
        val set = workouts.observeWorkout(id).first()!!.exercises.first().sets.first()

        workouts.completeSet(set.id)
        workouts.reopenSet(set.id)
        workouts.deleteSet(set.id)

        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        assertEquals(2, bench.sets.size)
        assertTrue(bench.sets.none { it.id == set.id })
    }

    @Test
    fun addSet_copiesPreviousWeightAndReps() = runTest {
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        workouts.updateSet(bench.sets.last().id, 50.0, 8, null)

        val newSetId = workouts.addSet(bench.id)

        val newSet = workouts.observeWorkout(id).first()!!.exercises.first().sets.last()
        assertEquals(newSetId, newSet.id)
        assertEquals(3, newSet.position)
        assertEquals(50.0 to 8, newSet.weightKg to newSet.reps)
    }

    @Test(expected = IllegalArgumentException::class)
    fun updateSet_negativeWeight_isRejected() = runTest {
        val id = workouts.startWorkout(planId)
        val set = workouts.observeWorkout(id).first()!!.exercises.first().sets.first()
        workouts.updateSet(set.id, -1.0, 5, null)
    }

    @Test
    fun discardWorkout_hidesItAndTombstonesEverything() = runTest {
        val id = workouts.startWorkout(planId)

        workouts.discardWorkout(id)

        assertNull(workouts.observeActiveWorkout().first())
        assertNull(workouts.observeWorkout(id).first())
        val dao = database.workoutDao()
        assertTrue(dao.pendingWorkouts().all { it.sync.deletedAt != null })
        assertTrue(dao.pendingWorkoutExercises().all { it.sync.deletedAt != null })
        assertEquals(5, dao.pendingSets().count { it.sync.deletedAt != null })
    }

    @Test
    fun startEmptyWorkout_hasNoPlanOrExercisesAndFinishesIntoHistory() = runTest {
        val id = workouts.startEmptyWorkout("  Quick workout ")

        val workout = workouts.observeActiveWorkout().first()!!
        assertEquals(id, workout.id)
        assertEquals("Quick workout", workout.name)
        assertNull(workout.planId)
        assertTrue(workout.exercises.isEmpty())

        workouts.addExercise(id, benchId)
        val set = workouts.observeWorkout(id).first()!!.exercises.single().sets.single()
        workouts.updateSet(set.id, 60.0, 5, null)
        workouts.completeSet(set.id)
        workouts.finishWorkout(id)

        assertEquals(listOf("Quick workout"), workouts.observeHistory().first().map { it.name })
    }

    @Test(expected = IllegalStateException::class)
    fun startEmptyWorkout_whileAnotherRuns_fails() = runTest {
        workouts.startWorkout(planId)
        workouts.startEmptyWorkout("Quick workout")
    }

    @Test
    fun addExercise_appendsItWithLastTimesSets() = runTest {
        logWorkout(listOf(45.0 to 10, 50.0 to 8))
        val squatId = exercises.createExercise("Squat", ExerciseType.WEIGHT_REPS)
        val id = workouts.startWorkout(planId)

        workouts.addExercise(id, squatId)
        workouts.addExercise(id, benchId)

        val workout = workouts.observeWorkout(id).first()!!
        assertEquals(listOf("Bench Press", "Plank", "Squat", "Bench Press"), workout.exercises.map { it.exercise.name })
        assertEquals(listOf(0, 1, 2, 3), workout.exercises.map { it.position })
        // New to the user: one empty set. Done before: last time's sets, ready to do again.
        assertEquals(listOf<Double?>(null), workout.exercises[2].sets.map { it.weightKg })
        assertEquals(listOf(45.0, 50.0), workout.exercises[3].sets.map { it.weightKg })
        assertTrue(workout.exercises[3].sets.none { it.isCompleted })
    }

    @Test
    fun removeExercise_dropsItsSetsAndClosesTheGap() = runTest {
        val squatId = exercises.createExercise("Squat", ExerciseType.WEIGHT_REPS)
        val id = workouts.startWorkout(planId)
        workouts.addExercise(id, squatId)
        workouts.setCurrentExercise(id, 2)
        val plank = workouts.observeWorkout(id).first()!!.exercises[1]

        workouts.removeExercise(plank.id)

        val workout = workouts.observeWorkout(id).first()!!
        assertEquals(listOf("Bench Press", "Squat"), workout.exercises.map { it.exercise.name })
        assertEquals(listOf(0, 1), workout.exercises.map { it.position })
        // The open exercise was past the end; it moves to the last one left.
        assertEquals(1, workout.currentExerciseIndex)
        assertEquals(2, database.workoutDao().pendingSets().count { it.workoutExerciseId == plank.id && it.sync.deletedAt != null })
    }

    @Test
    fun weekSummary_andPlanLastDone_reflectFinishedWorkouts() = runTest {
        // FakeTimeProvider starts on Monday 2026-09-28 16:00 UTC; logWorkout adds 2 days each time.
        logWorkout(listOf(40.0 to 10))
        logWorkout(listOf(40.0 to 10))

        val summary = workouts.observeWeekSummary(LocalDate.of(2026, 9, 28)).first()

        assertEquals(2, summary.workoutCount)
        assertEquals(Duration.ofMinutes(100), summary.totalDuration)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), summary.trainedDays)
        assertEquals(
            workouts.observeHistory().first().first().finishedAt,
            plans.observePlans().first().single().lastDoneAt,
        )
    }

    @Test
    fun personalBests_spanAllHistory() = runTest {
        logWorkout(listOf(40.0 to 10))
        val pbWorkout = logWorkout(listOf(45.0 to 6))
        logWorkout(listOf(45.0 to 8))

        val bests = workouts.observePersonalBests().first()

        assertEquals(listOf(pbWorkout), bests.map { it.workoutId })
        assertEquals(3, workouts.observeExerciseSessions(benchId).first().size)
    }

    @Test
    fun allSessions_listEveryFinishedSessionOldestFirst() = runTest {
        val first = logWorkout(listOf(40.0 to 10))
        val second = logWorkout(listOf(45.0 to 6))

        val sessions = workouts.observeAllSessions().first()

        assertEquals(listOf(first, second), sessions.map { it.workoutId })
    }

    @Test
    fun startWorkout_prefillsFromConfiguredTargetsBeforeLastTime() = runTest {
        logWorkout(benchSets = listOf(50.0 to 10))
        val bench = plans.observePlan(planId).first()!!.exercises.first()
        plans.updateExerciseConfig(bench.id, ExerciseConfig(targetSets = 2, targetWeightKg = 60.0))

        val id = workouts.startWorkout(planId)

        // Weight comes from the target; reps have no target, so they repeat last time.
        val sets = workouts.observeWorkout(id).first()!!.exercises.first().sets
        assertEquals(listOf(60.0, 60.0), sets.map { it.weightKg })
        assertEquals(listOf(10, 10), sets.map { it.reps })
    }

    @Test
    fun setCurrentExercise_isRestoredWithTheWorkout() = runTest {
        val id = workouts.startWorkout(planId)

        workouts.setCurrentExercise(id, 1)

        val reloaded = OfflineFirstWorkoutRepository(database, time, ids).observeActiveWorkout().first()!!
        assertEquals(1, reloaded.currentExerciseIndex)
    }

    @Test
    fun addSet_warmUp_goesBeforeTheWorkingSetsAndCopiesTheLastWarmUp() = runTest {
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        val first = workouts.addSet(bench.id, SetType.WARM_UP)
        workouts.updateSet(first, 20.0, 10, null)

        val second = workouts.addSet(bench.id, SetType.WARM_UP)

        val sets = workouts.observeWorkout(id).first()!!.exercises.first().sets.sortedBy { it.position }
        assertEquals(listOf(first, second) + bench.sets.map { it.id }, sets.map { it.id })
        assertEquals(listOf(0, 1, 2, 3, 4), sets.map { it.position })
        assertEquals(
            listOf(SetType.WARM_UP, SetType.WARM_UP, SetType.NORMAL, SetType.NORMAL, SetType.NORMAL),
            sets.map { it.type },
        )
        assertEquals(20.0, sets[1].weightKg)
        assertEquals(10, sets[1].reps)
    }

    @Test
    fun setSetType_changesOnlyTheType() = runTest {
        val id = workouts.startWorkout(planId)
        val set = workouts.observeWorkout(id).first()!!.exercises.first().sets.first()
        workouts.updateSet(set.id, 60.0, 8, null)

        workouts.setSetType(set.id, SetType.DROP)

        val stored = workouts.observeWorkout(id).first()!!.exercises.first().sets.first { it.id == set.id }
        assertEquals(SetType.DROP, stored.type)
        assertEquals(60.0, stored.weightKg)
    }

    @Test
    fun warmUps_areLeftOutOfProgressAndLastTime() = runTest {
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        val warmUp = workouts.addSet(bench.id, SetType.WARM_UP)
        workouts.updateSet(warmUp, 100.0, 1, null)
        workouts.completeSet(warmUp)
        val working = bench.sets.first().id
        workouts.updateSet(working, 60.0, 8, null)
        workouts.completeSet(working)
        workouts.finishWorkout(id)

        val session = workouts.observeExerciseSessions(benchId).first().single()
        assertEquals(listOf(60.0), session.sets.map { it.weightKg })
        assertEquals(listOf(60.0), workouts.lastTimeSets(benchId).map { it.weightKg })
        assertTrue(workouts.observePersonalBests().first().isEmpty())
    }

    @Test
    fun lastTimeSets_skipsAWorkoutWithOnlyWarmUps() = runTest {
        logWorkout(listOf(60.0 to 8))
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        val warmUp = workouts.addSet(bench.id, SetType.WARM_UP)
        workouts.updateSet(warmUp, 20.0, 10, null)
        workouts.completeSet(warmUp)
        workouts.finishWorkout(id)

        assertEquals(listOf(60.0), workouts.lastTimeSets(benchId).map { it.weightKg })
    }

    @Test
    fun setSetRpe_storesAndClearsTheRating() = runTest {
        val id = workouts.startWorkout(planId)
        val set = workouts.observeWorkout(id).first()!!.exercises.first().sets.first()

        workouts.setSetRpe(set.id, 8.5)
        assertEquals(8.5, workouts.observeWorkout(id).first()!!.exercises.first().sets.first().rpe)

        workouts.setSetRpe(set.id, null)
        assertNull(workouts.observeWorkout(id).first()!!.exercises.first().sets.first().rpe)
    }

    @Test(expected = IllegalArgumentException::class)
    fun setSetRpe_outOfRange_isRejected() = runTest {
        val id = workouts.startWorkout(planId)
        val set = workouts.observeWorkout(id).first()!!.exercises.first().sets.first()

        workouts.setSetRpe(set.id, 11.0)
    }

    @Test
    fun notes_areTrimmedStoredAndShownInHistoryAndProgress() = runTest {
        val id = workouts.startWorkout(planId)
        val bench = workouts.observeWorkout(id).first()!!.exercises.first()
        workouts.setWorkoutNote(id, "  Felt strong  ")
        workouts.setExerciseNote(bench.id, "Left shoulder tight")
        workouts.updateSet(bench.sets.first().id, 60.0, 8, null)
        workouts.completeSet(bench.sets.first().id)

        val workout = workouts.observeWorkout(id).first()!!
        assertEquals("Felt strong", workout.note)
        assertEquals("Left shoulder tight", workout.exercises.first().note)

        workouts.finishWorkout(id)
        assertEquals("Felt strong", workouts.observeHistory().first().single().note)
        assertEquals("Left shoulder tight", workouts.observeExerciseSessions(benchId).first().single().note)
        assertEquals("Left shoulder tight", workouts.lastTimeNote(benchId))
    }

    @Test
    fun blankNote_removesIt() = runTest {
        val id = workouts.startWorkout(planId)
        workouts.setWorkoutNote(id, "Tired")

        workouts.setWorkoutNote(id, "   ")

        assertNull(workouts.observeWorkout(id).first()!!.note)
    }

    @Test
    fun lastTimeNote_isOnlyTheLastWorkoutsNote() = runTest {
        val first = workouts.startWorkout(planId)
        workouts.setExerciseNote(workouts.observeWorkout(first).first()!!.exercises.first().id, "Old note")
        workouts.finishWorkout(first)
        time.advance(Duration.ofDays(1))
        workouts.finishWorkout(workouts.startWorkout(planId))

        assertNull(workouts.lastTimeNote(benchId))
    }

    @Test(expected = IllegalArgumentException::class)
    fun tooLongNote_isRejected() = runTest {
        workouts.setWorkoutNote(workouts.startWorkout(planId), "x".repeat(501))
    }
}

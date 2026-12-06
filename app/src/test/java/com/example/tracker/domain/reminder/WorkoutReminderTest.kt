package com.example.tracker.domain.reminder

import com.example.tracker.data.repository.FakeTimeProvider
import com.example.tracker.domain.model.Program
import com.example.tracker.domain.model.Workout
import com.example.tracker.domain.model.WorkoutPlan
import com.example.tracker.testing.FakeProgramRepository
import com.example.tracker.testing.FakeSettingsRepository
import com.example.tracker.testing.FakeWorkoutRepository
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutReminderTest {

    private val settings = FakeSettingsRepository().apply { workoutReminderEnabled.value = true }
    private val programs = FakeProgramRepository()
    private val workouts = FakeWorkoutRepository()
    private val scheduler = RecordingScheduler()
    private val reminded = mutableListOf<String>()

    // 8:00 UTC on Saturday 3 October; the fake time provider uses UTC.
    private val now = Instant.parse("2026-10-03T08:00:00Z")
    private val time = FakeTimeProvider(now)
    private val reminder = WorkoutReminder(settings, programs, workouts, scheduler, { reminded += it }, time)

    private val tomorrow = Instant.parse("2026-10-04T08:00:00Z")

    private fun day(name: String, weekday: DayOfWeek?, lastDoneAt: Instant? = null) =
        WorkoutPlan(name, name, exerciseCount = 3, lastDoneAt = lastDoneAt, programId = "p", dayOfWeek = weekday)

    private fun program(vararg days: WorkoutPlan, active: Boolean = true) = Program("p", "PPL", active, days.toList())

    @Test
    fun onAlarm_trainingDayToday_remindsAndSchedulesTomorrow() = runTest {
        programs.programs.value = listOf(program(day("Push", DayOfWeek.SATURDAY), day("Pull", DayOfWeek.MONDAY)))

        reminder.onAlarm()

        assertEquals(listOf("Push"), reminded)
        assertEquals(listOf(tomorrow), scheduler.scheduled)
    }

    @Test
    fun onAlarm_restDay_staysQuiet() = runTest {
        programs.programs.value = listOf(program(day("Pull", DayOfWeek.MONDAY)))

        reminder.onAlarm()

        assertTrue(reminded.isEmpty())
        assertEquals(listOf(tomorrow), scheduler.scheduled)
    }

    @Test
    fun onAlarm_todaysDayAlreadyDone_staysQuiet() = runTest {
        programs.programs.value = listOf(program(day("Push", DayOfWeek.SATURDAY, lastDoneAt = now.minusSeconds(3_600))))

        reminder.onAlarm()

        assertTrue(reminded.isEmpty())
    }

    @Test
    fun onAlarm_workoutInProgress_staysQuiet() = runTest {
        programs.programs.value = listOf(program(day("Push", DayOfWeek.SATURDAY)))
        workouts.activeWorkout.value = Workout("w", "Push", "Push", now, finishedAt = null, exercises = emptyList())

        reminder.onAlarm()

        assertTrue(reminded.isEmpty())
    }

    @Test
    fun onAlarm_onlyTheActiveProgramCounts() = runTest {
        programs.programs.value = listOf(program(day("Push", DayOfWeek.SATURDAY), active = false))

        reminder.onAlarm()

        assertTrue(reminded.isEmpty())
    }

    @Test
    fun onAlarm_disabled_doesNothing() = runTest {
        settings.workoutReminderEnabled.value = false
        programs.programs.value = listOf(program(day("Push", DayOfWeek.SATURDAY)))

        reminder.onAlarm()

        assertTrue(reminded.isEmpty())
        assertTrue(scheduler.scheduled.isEmpty())
    }

    @Test
    fun sync_followsTheChosenTimeOrCancels() {
        settings.workoutReminderTime.value = LocalTime.of(18, 30)
        reminder.sync()
        assertEquals(listOf(Instant.parse("2026-10-03T18:30:00Z")), scheduler.scheduled)

        settings.workoutReminderEnabled.value = false
        reminder.sync()
        assertEquals(1, scheduler.cancels)
    }

    private class RecordingScheduler : ReminderScheduler {
        val scheduled = mutableListOf<Instant>()
        var cancels = 0
        override fun schedule(at: Instant) {
            scheduled += at
        }
        override fun cancel() {
            cancels++
        }
    }
}

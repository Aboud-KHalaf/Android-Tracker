package com.example.tracker.domain.reminder

import com.example.tracker.core.TimeProvider
import com.example.tracker.domain.model.WorkoutPlan
import com.example.tracker.domain.program.nextWorkout
import com.example.tracker.domain.repository.ProgramRepository
import com.example.tracker.domain.repository.SettingsRepository
import com.example.tracker.domain.repository.WorkoutRepository
import java.time.LocalTime
import kotlinx.coroutines.flow.first

/** Shows the "workout today" notification for the training day named [dayName]. */
fun interface WorkoutReminderNotifier {
    fun showWorkoutReminder(dayName: String)
}

/**
 * The training-day reminder: at the time the user picked, if the active program has a day
 * scheduled for today that isn't done yet, the user gets a notification naming it. Rest days,
 * days already trained and a workout already in progress stay quiet. Only one alarm is ever
 * pending; each one schedules the next.
 */
class WorkoutReminder(
    private val settings: SettingsRepository,
    private val programs: ProgramRepository,
    private val workouts: WorkoutRepository,
    private val scheduler: ReminderScheduler,
    private val notifier: WorkoutReminderNotifier,
    private val time: TimeProvider,
) {
    /** Schedules the next reminder if it is enabled, otherwise cancels it. Safe to call any time. */
    fun sync() {
        if (settings.workoutReminderEnabled.value) {
            val next = ReminderTime.nextAfter(time.now().atZone(time.zone()), settings.workoutReminderTime.value)
            scheduler.schedule(next.toInstant())
        } else {
            scheduler.cancel()
        }
    }

    /** The alarm went off: remind the user of today's training day, if any, then set tomorrow's alarm. */
    suspend fun onAlarm() {
        if (!settings.workoutReminderEnabled.value) return
        try {
            todaysTrainingDay()?.let { notifier.showWorkoutReminder(it.name) }
        } finally {
            sync()
        }
    }

    /** Today's scheduled day of the active program, unless it's done already or a workout is running. */
    private suspend fun todaysTrainingDay(): WorkoutPlan? {
        if (workouts.observeActiveWorkout().first() != null) return null
        val program = programs.observePrograms().first().firstOrNull { it.isActive } ?: return null
        val zone = time.zone()
        val today = time.now().atZone(zone).toLocalDate()
        val next = nextWorkout(program, today, zone) ?: return null
        return next.day.takeIf { next.date == today }
    }

    companion object {
        /** Mornings, so there is time to plan the session. */
        val DEFAULT_TIME: LocalTime = LocalTime.of(8, 0)
    }
}

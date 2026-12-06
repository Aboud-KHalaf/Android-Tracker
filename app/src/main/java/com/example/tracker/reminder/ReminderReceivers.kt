package com.example.tracker.reminder

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.tracker.TrackerApplication
import kotlinx.coroutines.launch

/** The reminder alarm went off. */
class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as TrackerApplication).container
        val pending = goAsync()
        container.applicationScope.launch {
            try {
                container.dailyReminder.onAlarm()
            } finally {
                pending.finish()
            }
        }
    }
}

/** The training-day reminder alarm went off. */
class WorkoutReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as TrackerApplication).container
        val pending = goAsync()
        container.applicationScope.launch {
            try {
                container.workoutReminder.onAlarm()
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Alarms are lost on reboot and fire at the wrong moment after a time or time zone change, so
 * the next reminders are scheduled again on those events and after an app update. They are also
 * rescheduled when exact alarm access is granted, so the pending alarms become exact.
 */
class ReminderRescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in RESCHEDULE_ACTIONS) {
            val container = (context.applicationContext as TrackerApplication).container
            container.dailyReminder.sync()
            container.workoutReminder.sync()
        }
    }

    private companion object {
        // A plain string; Android versions before 12 just never send the exact alarm broadcast.
        @SuppressLint("InlinedApi")
        val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
        )
    }
}

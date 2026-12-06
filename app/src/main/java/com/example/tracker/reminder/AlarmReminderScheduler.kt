package com.example.tracker.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import com.example.tracker.domain.reminder.ReminderScheduler
import java.time.Instant

/**
 * Schedules the reminder with [AlarmManager]. Both kinds of alarm fire while the device dozes
 * and wake it up. When exact alarms are allowed the reminder arrives on time; otherwise the
 * system may deliver it up to about an hour late.
 */
class AlarmReminderScheduler(
    private val context: Context,
    /** Receives the alarm; each kind of reminder has its own. */
    private val receiver: Class<out BroadcastReceiver> = DailyReminderReceiver::class.java,
    /** Tells this reminder's alarm apart from the others'. */
    private val requestCode: Int = DAILY_REMINDER_REQUEST_CODE,
) : ReminderScheduler {

    private val alarmManager: AlarmManager? get() = context.getSystemService()

    override fun schedule(at: Instant) {
        val manager = alarmManager ?: return
        val triggerAt = at.toEpochMilli()
        if (manager.canScheduleExactAlarmsCompat()) {
            try {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent())
                return
            } catch (ignored: SecurityException) {
                // Exact alarm access was revoked after the check; fall back to an inexact alarm.
            }
        }
        manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent())
    }

    override fun cancel() {
        alarmManager?.cancel(pendingIntent())
    }

    private fun pendingIntent(): PendingIntent = PendingIntent.getBroadcast(
        context,
        requestCode,
        Intent(context, receiver),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val DAILY_REMINDER_REQUEST_CODE = 1
        const val WORKOUT_REMINDER_REQUEST_CODE = 2
    }
}

/** Whether the app may set exact alarms (Android 12+ asks for "Alarms & reminders" access). */
fun canScheduleExactAlarms(context: Context): Boolean =
    context.getSystemService<AlarmManager>()?.canScheduleExactAlarmsCompat() ?: false

private fun AlarmManager.canScheduleExactAlarmsCompat(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactAlarms()

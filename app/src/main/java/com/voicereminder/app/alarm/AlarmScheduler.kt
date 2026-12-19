package com.voicereminder.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.voicereminder.app.data.ReminderEntity
import com.voicereminder.app.ui.MainActivity

class AlarmScheduler(private val context: Context) {

    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }
    }

    fun schedule(reminder: ReminderEntity) {
        if (reminder.isCompleted) return
        val manager = alarmManager ?: return
        val triggerAt = maxOf(reminder.scheduledAtMillis, System.currentTimeMillis() + 1_000L)

        val alarmPendingIntent = buildAlarmPendingIntent(reminder.id)

        if (canScheduleExact()) {
            val showAppIntent = PendingIntent.getActivity(
                context,
                reminder.id.toInt(),
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val info = AlarmManager.AlarmClockInfo(triggerAt, showAppIntent)
            manager.setAlarmClock(info, alarmPendingIntent)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, alarmPendingIntent)
        }
    }

    fun cancel(reminderId: Long) {
        alarmManager?.cancel(buildAlarmPendingIntent(reminderId))
    }

    private fun buildAlarmPendingIntent(reminderId: Long): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    companion object {
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
    }
}

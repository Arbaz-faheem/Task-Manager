package com.voicereminder.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.voicereminder.app.VoiceReminderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(AlarmScheduler.EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val pendingResult = goAsync()
        val app = context.applicationContext as VoiceReminderApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminder = app.repository.getById(reminderId)
                if (reminder != null && !reminder.isCompleted) {
                    NotificationHelper.showReminderNotification(context, reminder)

                    val nextRepeat = app.repository.computeNextRepeatMillis(reminder)
                    if (nextRepeat != null) {
                        app.repository.updateReminder(
                            reminder.copy(scheduledAtMillis = nextRepeat)
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}

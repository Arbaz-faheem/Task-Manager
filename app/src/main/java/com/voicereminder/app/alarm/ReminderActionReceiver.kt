package com.voicereminder.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.voicereminder.app.VoiceReminderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId <= 0L) return

        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, reminderId.toInt())
        val pendingResult = goAsync()
        val app = context.applicationContext as VoiceReminderApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_MARK_DONE -> {
                        app.repository.markCompletedById(reminderId)
                        NotificationHelper.cancelNotification(context, notificationId)
                    }
                    ACTION_SNOOZE_10M -> {
                        app.repository.snoozeReminder(reminderId, 10L)
                        NotificationHelper.cancelNotification(context, notificationId)
                    }
                    ACTION_SNOOZE_60M -> {
                        app.repository.snoozeReminder(reminderId, 60L)
                        NotificationHelper.cancelNotification(context, notificationId)
                    }
                    ACTION_DELETE -> {
                        app.repository.deleteReminder(reminderId)
                        NotificationHelper.cancelNotification(context, notificationId)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_DONE = "com.voicereminder.app.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_10M = "com.voicereminder.app.ACTION_SNOOZE_10M"
        const val ACTION_SNOOZE_60M = "com.voicereminder.app.ACTION_SNOOZE_60M"
        const val ACTION_DELETE = "com.voicereminder.app.ACTION_DELETE"
        const val EXTRA_REMINDER_ID = "extra_reminder_id"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}

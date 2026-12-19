package com.voicereminder.app.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import com.voicereminder.app.data.ReminderEntity
import com.voicereminder.app.ui.MainActivity

object NotificationHelper {

    const val CHANNEL_REMINDERS = "reminders_high_priority"
    const val CHANNEL_RECORDING = "offscreen_recording_service"
    const val CHANNEL_CONFIRMATIONS = "voice_confirmations"
    const val RECORDING_NOTIFICATION_ID = 4001

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Scheduled Reminders",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Exact-time alerts for your voice and manual reminders"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 150, 350)
            setSound(
                alarmSound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            "Off-Screen Voice Capture",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shown briefly while listening for a voice reminder off-screen"
            setSound(null, null)
        }

        val confirmationChannel = NotificationChannel(
            CHANNEL_CONFIRMATIONS,
            "Saved Voice Tasks",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Confirms tasks added while the screen was off"
        }

        manager.createNotificationChannels(
            listOf(reminderChannel, recordingChannel, confirmationChannel)
        )
    }

    fun buildRecordingNotification(context: Context, statusText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_RECORDING)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Listening offline…")
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun showReminderNotification(context: Context, reminder: ReminderEntity) {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val openIntent = PendingIntent.getActivity(
            context,
            reminder.id.toInt(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val doneIntent = PendingIntent.getBroadcast(
            context,
            reminder.id.toInt() * 10 + 1,
            Intent(context, ReminderActionReceiver::class.java).apply {
                action = ReminderActionReceiver.ACTION_MARK_DONE
                putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminder.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snooze10Intent = PendingIntent.getBroadcast(
            context,
            reminder.id.toInt() * 10 + 2,
            Intent(context, ReminderActionReceiver::class.java).apply {
                action = ReminderActionReceiver.ACTION_SNOOZE_10M
                putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminder.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snooze60Intent = PendingIntent.getBroadcast(
            context,
            reminder.id.toInt() * 10 + 3,
            Intent(context, ReminderActionReceiver::class.java).apply {
                action = ReminderActionReceiver.ACTION_SNOOZE_60M
                putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminder.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(reminder.title)
            .setContentText("Reminder due now")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, "Done", doneIntent)
            .addAction(0, "Snooze 10m", snooze10Intent)
            .addAction(0, "Snooze 1h", snooze60Intent)
            .build()

        manager.notify(reminder.id.toInt(), notification)
    }

    fun showVoiceSavedConfirmation(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        undoReminderId: Long? = null
    ) {
        ensureChannels(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val openIntent = PendingIntent.getActivity(
            context,
            notificationId,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_CONFIRMATIONS)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        if (undoReminderId != null) {
            val undoIntent = PendingIntent.getBroadcast(
                context,
                undoReminderId.toInt() * 10 + 4,
                Intent(context, ReminderActionReceiver::class.java).apply {
                    action = ReminderActionReceiver.ACTION_DELETE
                    putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, undoReminderId)
                    putExtra(ReminderActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Undo", undoIntent)
        }

        manager.notify(notificationId, builder.build())
    }

    fun cancelNotification(context: Context, id: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(id)
    }
}

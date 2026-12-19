package com.voicereminder.app.voice

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.voicereminder.app.VoiceReminderApp
import com.voicereminder.app.alarm.NotificationHelper
import com.voicereminder.app.nlp.CommandAction
import com.voicereminder.app.nlp.ReminderCommandParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Foreground microphone service designed for reliable off-screen / lock-screen recording.
 * Gives tactile + audio start/stop cues, auto-stops on silence, repairs the sentence,
 * and saves/schedules the reminder offline.
 */
class OffScreenRecordingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val recorder = AudioRecorder()
    private var isCapturing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            recorder.requestStop()
            return START_NOT_STICKY
        }

        if (isCapturing) {
            // Tapping trigger again while active ends capture cleanly
            recorder.requestStop()
            return START_NOT_STICKY
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            NotificationHelper.showVoiceSavedConfirmation(
                context = this,
                notificationId = 4100,
                title = "Microphone permission needed",
                body = "Open VoiceReminder once to grant Microphone access for off-screen capture."
            )
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildRecordingNotification(
            this,
            "Speak your reminder now — stops automatically on silence"
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NotificationHelper.RECORDING_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NotificationHelper.RECORDING_NOTIFICATION_ID, notification)
        }

        isCapturing = true
        scope.launch {
            runOffScreenCapture()
        }
        return START_NOT_STICKY
    }

    private suspend fun runOffScreenCapture() {
        val app = applicationContext as VoiceReminderApp
        try {
            giveFeedbackCue(isStart = true)
            val samples = recorder.recordUntilSilence()
            giveFeedbackCue(isStart = false)

            val result = app.speechEngine.transcribe(samples)
            result.onSuccess { rawTranscript ->
                val dictionary = app.dictionaryStore.getReplacements()
                val parsed = ReminderCommandParser.parse(rawTranscript, dictionary)

                when (parsed.action) {
                    CommandAction.ADD -> {
                        val saved = app.repository.addReminder(
                            title = parsed.taskTitle,
                            scheduledAtMillis = parsed.scheduledAtMillis,
                            rawTranscript = parsed.rawTranscript,
                            correctedTranscript = parsed.correctedSentence,
                            repeatInterval = parsed.repeatInterval
                        )
                        val formattedTime = formatTime(saved.scheduledAtMillis)
                        NotificationHelper.showVoiceSavedConfirmation(
                            context = this,
                            notificationId = saved.id.toInt() + 5000,
                            title = "Saved: ${saved.title}",
                            body = "Reminder set for $formattedTime\n\"${saved.correctedTranscript}\"",
                            undoReminderId = saved.id
                        )
                    }
                    CommandAction.REMOVE -> {
                        val removed = app.repository.removeMatchingTask(parsed.taskTitle)
                        val title = if (removed != null) {
                            "Removed: ${removed.title}"
                        } else {
                            "No matching task found"
                        }
                        val body = if (removed != null) {
                            "Deleted via voice command"
                        } else {
                            "Heard: \"${parsed.correctedSentence}\""
                        }
                        NotificationHelper.showVoiceSavedConfirmation(
                            context = this,
                            notificationId = 4102,
                            title = title,
                            body = body
                        )
                    }
                }
            }.onFailure { err ->
                NotificationHelper.showVoiceSavedConfirmation(
                    context = this,
                    notificationId = 4101,
                    title = "Voice capture skipped",
                    body = err.message ?: "Could not transcribe offline audio"
                )
            }
        } finally {
            isCapturing = false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun giveFeedbackCue(isStart: Boolean) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            val duration = if (isStart) 60L else 40L
            vibrator?.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
        }

        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 60)
            tone.startTone(
                if (isStart) ToneGenerator.TONE_PROP_BEEP else ToneGenerator.TONE_PROP_ACK,
                140
            )
        }
    }

    private fun formatTime(millis: Long): String {
        val dt = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        return dt.format(DateTimeFormatter.ofPattern("EEE, MMM d • h:mm a"))
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.voicereminder.app.ACTION_START_RECORDING"
        const val ACTION_STOP = "com.voicereminder.app.ACTION_STOP_RECORDING"

        fun start(context: Context) {
            val intent = Intent(context, OffScreenRecordingService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

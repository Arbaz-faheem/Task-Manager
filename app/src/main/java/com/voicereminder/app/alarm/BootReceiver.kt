package com.voicereminder.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.voicereminder.app.VoiceReminderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as VoiceReminderApp

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.repository.rescheduleAllActive()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

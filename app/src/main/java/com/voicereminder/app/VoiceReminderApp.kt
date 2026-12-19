package com.voicereminder.app

import android.app.Application
import com.voicereminder.app.alarm.AlarmScheduler
import com.voicereminder.app.alarm.NotificationHelper
import com.voicereminder.app.data.CustomDictionaryStore
import com.voicereminder.app.data.ReminderDatabase
import com.voicereminder.app.data.ReminderRepository
import com.voicereminder.app.voice.SherpaOnnxEngine

class VoiceReminderApp : Application() {

    lateinit var database: ReminderDatabase
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    lateinit var repository: ReminderRepository
        private set

    lateinit var dictionaryStore: CustomDictionaryStore
        private set

    lateinit var speechEngine: SherpaOnnxEngine
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureChannels(this)
        database = ReminderDatabase.getInstance(this)
        alarmScheduler = AlarmScheduler(this)
        repository = ReminderRepository(database.reminderDao(), alarmScheduler)
        dictionaryStore = CustomDictionaryStore(this)
        speechEngine = SherpaOnnxEngine(this)
    }
}

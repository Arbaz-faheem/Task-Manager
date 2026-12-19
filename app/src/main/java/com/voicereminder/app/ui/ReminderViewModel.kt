package com.voicereminder.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voicereminder.app.VoiceReminderApp
import com.voicereminder.app.data.ReminderEntity
import com.voicereminder.app.data.RepeatInterval
import com.voicereminder.app.nlp.CommandAction
import com.voicereminder.app.nlp.ParsedCommand
import com.voicereminder.app.nlp.ReminderCommandParser
import com.voicereminder.app.voice.AudioRecorder
import com.voicereminder.app.voice.ModelStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class VoiceReviewDraft(
    val rawTranscript: String,
    val correctedSentence: String,
    val taskTitle: String,
    val scheduledAtMillis: Long,
    val repeatInterval: RepeatInterval,
    val hasExplicitTime: Boolean
)

data class ReminderUiState(
    val overdue: List<ReminderEntity> = emptyList(),
    val today: List<ReminderEntity> = emptyList(),
    val upcoming: List<ReminderEntity> = emptyList(),
    val completed: List<ReminderEntity> = emptyList(),
    val isListening: Boolean = false,
    val isTranscribing: Boolean = false,
    val micAmplitude: Float = 0f,
    val modelStatus: ModelStatus? = null,
    val canScheduleExactAlarms: Boolean = true,
    val dictionary: Map<String, String> = emptyMap(),
    val reviewDraft: VoiceReviewDraft? = null
)

sealed interface UiMessage {
    data class Info(val text: String) : UiMessage
    data class DeletedWithUndo(val reminder: ReminderEntity) : UiMessage
}

class ReminderViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as VoiceReminderApp
    private val repository = app.repository
    private val speechEngine = app.speechEngine
    private val dictionaryStore = app.dictionaryStore
    private val recorder = AudioRecorder()

    private var captureJob: Job? = null

    private val isListening = MutableStateFlow(false)
    private val isTranscribing = MutableStateFlow(false)
    private val micAmplitude = MutableStateFlow(0f)
    private val modelStatus = MutableStateFlow(speechEngine.inspectModelStatus())
    private val canExactAlarm = MutableStateFlow(app.alarmScheduler.canScheduleExact())
    private val dictionary = MutableStateFlow(dictionaryStore.getReplacements())
    private val reviewDraft = MutableStateFlow<VoiceReviewDraft?>(null)

    private val _messages = MutableSharedFlow<UiMessage>()
    val messages = _messages.asSharedFlow()

    val uiState: StateFlow<ReminderUiState> = combine(
        repository.observeAll(),
        isListening,
        isTranscribing,
        micAmplitude,
        modelStatus,
        canExactAlarm,
        dictionary,
        reviewDraft
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val all = values[0] as List<ReminderEntity>
        val listening = values[1] as Boolean
        val transcribing = values[2] as Boolean
        val amplitude = values[3] as Float
        val status = values[4] as ModelStatus
        val exact = values[5] as Boolean
        val dict = values[6] as Map<String, String>
        val draft = values[7] as VoiceReviewDraft?

        val now = System.currentTimeMillis()
        val endOfToday = endOfTodayMillis()

        val active = all.filter { !it.isCompleted }
        val done = all.filter { it.isCompleted }.sortedByDescending { it.completedAtMillis ?: 0L }

        ReminderUiState(
            overdue = active.filter { it.scheduledAtMillis < now },
            today = active.filter { it.scheduledAtMillis in now..endOfToday },
            upcoming = active.filter { it.scheduledAtMillis > endOfToday },
            completed = done,
            isListening = listening,
            isTranscribing = transcribing,
            micAmplitude = amplitude,
            modelStatus = status,
            canScheduleExactAlarms = exact,
            dictionary = dict,
            reviewDraft = draft
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReminderUiState(
            modelStatus = speechEngine.inspectModelStatus(),
            canScheduleExactAlarms = app.alarmScheduler.canScheduleExact(),
            dictionary = dictionaryStore.getReplacements()
        )
    )

    fun refreshDiagnostics() {
        modelStatus.value = speechEngine.inspectModelStatus()
        canExactAlarm.value = app.alarmScheduler.canScheduleExact()
        dictionary.value = dictionaryStore.getReplacements()
    }

    fun toggleVoiceCapture() {
        if (isListening.value) {
            recorder.requestStop()
            return
        }
        if (isTranscribing.value) return

        val status = speechEngine.inspectModelStatus()
        modelStatus.value = status
        if (!status.isReady) {
            viewModelScope.launch {
                _messages.emit(
                    UiMessage.Info("Offline Whisper model not loaded yet. Tap Settings to import model files.")
                )
            }
            return
        }

        captureJob = viewModelScope.launch {
            isListening.value = true
            try {
                val samples = recorder.recordUntilSilence(
                    onAmplitude = { amp -> micAmplitude.value = amp }
                )
                isListening.value = false
                isTranscribing.value = true

                val result = speechEngine.transcribe(samples)
                result.onSuccess { raw ->
                    handleTranscript(raw)
                }.onFailure { err ->
                    _messages.emit(UiMessage.Info(err.message ?: "Could not transcribe speech"))
                }
            } finally {
                isListening.value = false
                isTranscribing.value = false
                micAmplitude.value = 0f
            }
        }
    }

    private suspend fun handleTranscript(raw: String) {
        val parsed: ParsedCommand = ReminderCommandParser.parse(raw, dictionaryStore.getReplacements())
        when (parsed.action) {
            CommandAction.REMOVE -> {
                val removed = repository.removeMatchingTask(parsed.taskTitle)
                if (removed != null) {
                    _messages.emit(UiMessage.DeletedWithUndo(removed))
                } else {
                    _messages.emit(
                        UiMessage.Info("No active task matched \"${parsed.taskTitle}\"")
                    )
                }
            }
            CommandAction.ADD -> {
                reviewDraft.value = VoiceReviewDraft(
                    rawTranscript = parsed.rawTranscript,
                    correctedSentence = parsed.correctedSentence,
                    taskTitle = parsed.taskTitle,
                    scheduledAtMillis = parsed.scheduledAtMillis,
                    repeatInterval = parsed.repeatInterval,
                    hasExplicitTime = parsed.hasExplicitTime
                )
            }
        }
    }

    fun dismissReviewDraft() {
        reviewDraft.value = null
    }

    fun saveReviewedDraft(
        title: String,
        scheduledAtMillis: Long,
        repeatInterval: RepeatInterval,
        rawTranscript: String,
        correctedSentence: String
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.addReminder(
                title = cleanTitle,
                scheduledAtMillis = scheduledAtMillis,
                rawTranscript = rawTranscript,
                correctedTranscript = correctedSentence,
                repeatInterval = repeatInterval
            )
            reviewDraft.value = null
            _messages.emit(UiMessage.Info("Reminder saved"))
        }
    }

    fun addManualReminder(
        title: String,
        scheduledAtMillis: Long,
        repeatInterval: RepeatInterval
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.addReminder(
                title = cleanTitle,
                scheduledAtMillis = scheduledAtMillis,
                repeatInterval = repeatInterval
            )
            _messages.emit(UiMessage.Info("Task added"))
        }
    }

    fun updateExistingReminder(
        existing: ReminderEntity,
        newTitle: String,
        newScheduledAtMillis: Long,
        newRepeat: RepeatInterval
    ) {
        val cleanTitle = newTitle.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            repository.updateReminder(
                existing.copy(
                    title = cleanTitle,
                    scheduledAtMillis = newScheduledAtMillis,
                    repeatInterval = newRepeat.name
                )
            )
            _messages.emit(UiMessage.Info("Task updated"))
        }
    }

    fun toggleCompleted(reminder: ReminderEntity) {
        viewModelScope.launch {
            repository.toggleCompleted(reminder)
        }
    }

    fun deleteWithUndo(reminder: ReminderEntity) {
        viewModelScope.launch {
            repository.deleteReminder(reminder.id)
            _messages.emit(UiMessage.DeletedWithUndo(reminder))
        }
    }

    fun undoDelete(reminder: ReminderEntity) {
        viewModelScope.launch {
            repository.restoreReminder(reminder)
        }
    }

    fun addDictionaryRule(heard: String, fixed: String) {
        dictionaryStore.putReplacement(heard, fixed)
        dictionary.value = dictionaryStore.getReplacements()
    }

    fun removeDictionaryRule(heard: String) {
        dictionaryStore.removeReplacement(heard)
        dictionary.value = dictionaryStore.getReplacements()
    }

    fun importModelFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val count = speechEngine.importModelFiles(uris)
            modelStatus.value = speechEngine.inspectModelStatus()
            _messages.emit(
                UiMessage.Info(
                    if (count > 0) "Imported $count model file(s) offline"
                    else "No .onnx or .txt model files selected"
                )
            )
        }
    }

    /**
     * Lets users test the sentence corrector + time parser with typed text
     * even before copying an ONNX Whisper model onto the phone.
     */
    fun testTextCommand(inputText: String) {
        if (inputText.isBlank()) return
        viewModelScope.launch {
            handleTranscript(inputText)
        }
    }

    private fun endOfTodayMillis(): Long {
        val cal = java.util.Calendar.getInstance()
        cal.set(java.util.Calendar.HOUR_OF_DAY, 23)
        cal.set(java.util.Calendar.MINUTE, 59)
        cal.set(java.util.Calendar.SECOND, 59)
        cal.set(java.util.Calendar.MILLISECOND, 999)
        return cal.timeInMillis
    }
}

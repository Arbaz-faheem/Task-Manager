package com.voicereminder.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RepeatInterval(val label: String) {
    NONE("Once"),
    DAILY("Daily"),
    WEEKLY("Weekly")
}

@Entity(tableName = "reminders")
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val rawTranscript: String = "",
    val correctedTranscript: String = "",
    val scheduledAtMillis: Long,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val repeatInterval: String = RepeatInterval.NONE.name
) {
    fun repeatEnum(): RepeatInterval =
        RepeatInterval.entries.firstOrNull { it.name == repeatInterval } ?: RepeatInterval.NONE
}

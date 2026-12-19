package com.voicereminder.app.data

import com.voicereminder.app.alarm.AlarmScheduler
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId

/**
 * Coordinates local Room storage and exact Android alarms so tasks and triggers stay consistent.
 */
class ReminderRepository(
    private val dao: ReminderDao,
    private val alarmScheduler: AlarmScheduler
) {
    fun observeAll(): Flow<List<ReminderEntity>> = dao.observeAll()

    suspend fun getById(id: Long): ReminderEntity? = dao.getById(id)

    suspend fun addReminder(
        title: String,
        scheduledAtMillis: Long,
        rawTranscript: String = "",
        correctedTranscript: String = "",
        repeatInterval: RepeatInterval = RepeatInterval.NONE
    ): ReminderEntity {
        val entity = ReminderEntity(
            title = title.trim(),
            rawTranscript = rawTranscript.trim(),
            correctedTranscript = correctedTranscript.trim(),
            scheduledAtMillis = scheduledAtMillis,
            repeatInterval = repeatInterval.name
        )
        val newId = dao.insert(entity)
        val saved = entity.copy(id = newId)
        alarmScheduler.schedule(saved)
        return saved
    }

    suspend fun restoreReminder(reminder: ReminderEntity): ReminderEntity {
        val restoredId = dao.insert(reminder)
        val saved = reminder.copy(id = restoredId)
        if (!saved.isCompleted) {
            alarmScheduler.schedule(saved)
        }
        return saved
    }

    suspend fun updateReminder(reminder: ReminderEntity) {
        dao.update(reminder)
        if (reminder.isCompleted) {
            alarmScheduler.cancel(reminder.id)
        } else {
            alarmScheduler.schedule(reminder)
        }
    }

    suspend fun toggleCompleted(reminder: ReminderEntity) {
        val nextCompleted = !reminder.isCompleted
        val completedAt = if (nextCompleted) System.currentTimeMillis() else null
        dao.setCompleted(reminder.id, nextCompleted, completedAt)
        if (nextCompleted) {
            alarmScheduler.cancel(reminder.id)
        } else {
            val updated = reminder.copy(isCompleted = false, completedAtMillis = null)
            if (updated.scheduledAtMillis > System.currentTimeMillis()) {
                alarmScheduler.schedule(updated)
            }
        }
    }

    suspend fun markCompletedById(id: Long) {
        dao.setCompleted(id, true, System.currentTimeMillis())
        alarmScheduler.cancel(id)
    }

    suspend fun snoozeReminder(id: Long, delayMinutes: Long): ReminderEntity? {
        val current = dao.getById(id) ?: return null
        val newTime = System.currentTimeMillis() + delayMinutes * 60_000L
        val updated = current.copy(
            scheduledAtMillis = newTime,
            isCompleted = false,
            completedAtMillis = null
        )
        dao.update(updated)
        alarmScheduler.schedule(updated)
        return updated
    }

    suspend fun deleteReminder(id: Long) {
        alarmScheduler.cancel(id)
        dao.deleteById(id)
    }

    /**
     * Deletes the best matching active task by keyword (used by voice "remove ..." commands).
     */
    suspend fun removeMatchingTask(query: String): ReminderEntity? {
        val normalized = query.lowercase().trim()
        if (normalized.isEmpty()) return null
        val active = dao.getAllActive()
        val tokens = normalized.split(Regex("\\s+")).filter { it.length > 1 }
        val match = active.maxByOrNull { item ->
            val lowerTitle = item.title.lowercase()
            if (lowerTitle == normalized) 100
            else tokens.count { lowerTitle.contains(it) }
        }
        val score = match?.let { item ->
            val lowerTitle = item.title.lowercase()
            if (lowerTitle == normalized) 100 else tokens.count { lowerTitle.contains(it) }
        } ?: 0

        if (match != null && score > 0) {
            deleteReminder(match.id)
            return match
        }
        return null
    }

    suspend fun rescheduleAllActive() {
        val now = System.currentTimeMillis()
        for (item in dao.getAllActive()) {
            if (item.scheduledAtMillis > now) {
                alarmScheduler.schedule(item)
            } else {
                val nextRepeat = computeNextRepeatMillis(item)
                if (nextRepeat != null) {
                    val updated = item.copy(scheduledAtMillis = nextRepeat)
                    dao.update(updated)
                    alarmScheduler.schedule(updated)
                }
            }
        }
    }

    fun computeNextRepeatMillis(item: ReminderEntity): Long? {
        val repeat = item.repeatEnum()
        if (repeat == RepeatInterval.NONE) return null
        val zone = ZoneId.systemDefault()
        var next = Instant.ofEpochMilli(item.scheduledAtMillis).atZone(zone)
        val now = Instant.now().atZone(zone)
        while (!next.isAfter(now)) {
            next = when (repeat) {
                RepeatInterval.DAILY -> next.plusDays(1)
                RepeatInterval.WEEKLY -> next.plusWeeks(1)
                RepeatInterval.NONE -> return null
            }
        }
        return next.toInstant().toEpochMilli()
    }
}

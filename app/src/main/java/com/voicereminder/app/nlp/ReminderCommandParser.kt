package com.voicereminder.app.nlp

import com.voicereminder.app.data.RepeatInterval
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class CommandAction {
    ADD,
    REMOVE
}

data class ParsedCommand(
    val action: CommandAction,
    val rawTranscript: String,
    val correctedSentence: String,
    val taskTitle: String,
    val scheduledAtMillis: Long,
    val repeatInterval: RepeatInterval,
    val hasExplicitTime: Boolean
)

/**
 * Offline natural-language parser that turns a corrected sentence into an ADD/REMOVE
 * reminder command with an exact timestamp, recurrence, and clean task title.
 */
object ReminderCommandParser {

    private val removePattern = Regex(
        "^(?:please\\s+)?(?:remove|delete|cancel|clear)(?:\\s+(?:the|my))?(?:\\s+(?:task|reminder))?\\s+(.+)$",
        RegexOption.IGNORE_CASE
    )

    private val relativeDurationPattern = Regex(
        "\\b(?:in|after)\\s+(\\d+)\\s*(minute|minutes|min|mins|hour|hours|hr|hrs|day|days)\\b",
        RegexOption.IGNORE_CASE
    )

    private val timePattern = Regex(
        "\\b(?:at\\s+|by\\s+|around\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*(AM|PM)?\\b",
        RegexOption.IGNORE_CASE
    )

    private val commandPrefixPatterns = listOf(
        Regex("^(?:hey\\s+app|okay\\s+app|please)\\s+", RegexOption.IGNORE_CASE),
        Regex("^(?:remind\\s+me\\s+to|remind\\s+me|set\\s+(?:a\\s+)?reminder\\s+(?:to|for)|add\\s+(?:a\\s+)?task\\s+(?:to|for)?|create\\s+(?:a\\s+)?(?:task|reminder)\\s+(?:to|for)?|don't\\s+forget\\s+to)\\s+", RegexOption.IGNORE_CASE),
        Regex("^(?:to|for)\\s+", RegexOption.IGNORE_CASE)
    )

    fun parse(
        rawTranscript: String,
        customDictionary: Map<String, String> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedCommand {
        val corrected = SentenceCorrector.correct(rawTranscript, customDictionary)
        val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDateTime()

        val removeMatch = removePattern.find(corrected)
        if (removeMatch != null) {
            val targetQuery = cleanTaskTitle(removeMatch.groupValues[1])
            return ParsedCommand(
                action = CommandAction.REMOVE,
                rawTranscript = rawTranscript,
                correctedSentence = corrected,
                taskTitle = targetQuery.ifBlank { corrected },
                scheduledAtMillis = nowMillis,
                repeatInterval = RepeatInterval.NONE,
                hasExplicitTime = false
            )
        }

        var working = corrected
        var repeatInterval = RepeatInterval.NONE
        var targetDateTime: LocalDateTime? = null
        var hasExplicitTime = false

        // 1. Recurrence
        when {
            Regex("\\b(every\\s+day|daily)\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                repeatInterval = RepeatInterval.DAILY
                working = working.replace(Regex("\\b(every\\s+day|daily)\\b", RegexOption.IGNORE_CASE), " ")
            }
            Regex("\\b(every\\s+week|weekly)\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                repeatInterval = RepeatInterval.WEEKLY
                working = working.replace(Regex("\\b(every\\s+week|weekly)\\b", RegexOption.IGNORE_CASE), " ")
            }
        }

        // 2. Relative offset ("in 20 minutes", "after 2 hours")
        val relMatch = relativeDurationPattern.find(working)
        if (relMatch != null) {
            val amount = relMatch.groupValues[1].toLongOrNull() ?: 0L
            val unit = relMatch.groupValues[2].lowercase()
            if (amount > 0L) {
                targetDateTime = when {
                    unit.startsWith("min") -> now.plusMinutes(amount)
                    unit.startsWith("h") -> now.plusHours(amount)
                    else -> now.plusDays(amount)
                }
                hasExplicitTime = true
                working = working.removeRange(relMatch.range)
            }
        }

        // 3. Date & Time extraction if not relative
        if (targetDateTime == null) {
            var date: LocalDate? = null
            var time: LocalTime? = null

            when {
                Regex("\\bday\\s+after\\s+tomorrow\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                    date = now.toLocalDate().plusDays(2)
                    working = working.replace(Regex("\\bday\\s+after\\s+tomorrow\\b", RegexOption.IGNORE_CASE), " ")
                }
                Regex("\\btomorrow\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                    date = now.toLocalDate().plusDays(1)
                    working = working.replace(Regex("\\btomorrow\\b", RegexOption.IGNORE_CASE), " ")
                }
                Regex("\\btonight\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                    date = now.toLocalDate()
                    time = LocalTime.of(20, 0)
                    hasExplicitTime = true
                    working = working.replace(Regex("\\btonight\\b", RegexOption.IGNORE_CASE), " ")
                }
                Regex("\\btoday\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                    date = now.toLocalDate()
                    working = working.replace(Regex("\\btoday\\b", RegexOption.IGNORE_CASE), " ")
                }
                else -> {
                    val weekdayMatch = Regex(
                        "\\b(?:on\\s+|next\\s+)?(monday|tuesday|wednesday|thursday|friday|saturday|sunday)\\b",
                        RegexOption.IGNORE_CASE
                    ).find(working)
                    if (weekdayMatch != null) {
                        val dayOfWeek = DayOfWeek.valueOf(weekdayMatch.groupValues[1].uppercase())
                        date = now.toLocalDate().with(TemporalAdjusters.next(dayOfWeek))
                        working = working.removeRange(weekdayMatch.range)
                    }
                }
            }

            // Named times ("noon", "midnight", "morning", "afternoon", "evening")
            when {
                Regex("\\bnoon\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                    time = LocalTime.NOON
                    hasExplicitTime = true
                    working = working.replace(Regex("\\b(?:at\\s+)?noon\\b", RegexOption.IGNORE_CASE), " ")
                }
                Regex("\\bmidnight\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                    time = LocalTime.MIDNIGHT
                    date = date ?: now.toLocalDate().plusDays(1)
                    hasExplicitTime = true
                    working = working.replace(Regex("\\b(?:at\\s+)?midnight\\b", RegexOption.IGNORE_CASE), " ")
                }
            }

            // Explicit numeric clock time ("at 7:30 PM", "at 19:00", "7 AM")
            val timeMatch = timePattern.findAll(working).firstOrNull { match ->
                val hasAtOrColonOrAmPm = match.value.contains(":") ||
                    match.groupValues[3].isNotEmpty() ||
                    Regex("^(?:at|by|around)\\b", RegexOption.IGNORE_CASE).containsMatchIn(match.value)
                val hour = match.groupValues[1].toIntOrNull() ?: -1
                val min = match.groupValues[2].toIntOrNull() ?: 0
                hasAtOrColonOrAmPm && hour in 0..23 && min in 0..59
            }

            if (timeMatch != null) {
                var hour = timeMatch.groupValues[1].toInt()
                val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
                val amPm = timeMatch.groupValues[3].uppercase()

                if (amPm == "PM" && hour in 1..11) hour += 12
                if (amPm == "AM" && hour == 12) hour = 0

                if (amPm.isEmpty() && hour in 1..7 && !timeMatch.value.contains(":")) {
                    // Heuristic: "at 5" without AM/PM usually means next upcoming 5 (often PM in daytime)
                    val candidateAm = LocalDateTime.of(date ?: now.toLocalDate(), LocalTime.of(hour, minute))
                    if (candidateAm.isBefore(now)) {
                        hour += 12
                    }
                }

                time = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
                hasExplicitTime = true
                working = working.removeRange(timeMatch.range)
            } else if (time == null) {
                when {
                    Regex("\\b(?:in\\s+the\\s+)?morning\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                        time = LocalTime.of(9, 0)
                        hasExplicitTime = true
                        working = working.replace(Regex("\\b(?:in\\s+the\\s+)?morning\\b", RegexOption.IGNORE_CASE), " ")
                    }
                    Regex("\\b(?:in\\s+the\\s+)?afternoon\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                        time = LocalTime.of(14, 0)
                        hasExplicitTime = true
                        working = working.replace(Regex("\\b(?:in\\s+the\\s+)?afternoon\\b", RegexOption.IGNORE_CASE), " ")
                    }
                    Regex("\\b(?:in\\s+the\\s+)?evening\\b", RegexOption.IGNORE_CASE).containsMatchIn(working) -> {
                        time = LocalTime.of(18, 0)
                        hasExplicitTime = true
                        working = working.replace(Regex("\\b(?:in\\s+the\\s+)?evening\\b", RegexOption.IGNORE_CASE), " ")
                    }
                }
            }

            if (date != null || time != null) {
                val resolvedDate = date ?: now.toLocalDate()
                val resolvedTime = time ?: LocalTime.of(9, 0)
                var candidate = LocalDateTime.of(resolvedDate, resolvedTime)
                if (date == null && !candidate.isAfter(now)) {
                    candidate = candidate.plusDays(1)
                }
                targetDateTime = candidate
            }
        }

        // Default fallback if no time was spoken: 1 hour from now (marked hasExplicitTime = false)
        val finalDateTime = targetDateTime ?: now.plusHours(1).withSecond(0).withNano(0)
        val scheduledMillis = finalDateTime.atZone(zoneId).toInstant().toEpochMilli()

        val cleanedTitle = cleanTaskTitle(working).ifBlank {
            cleanTaskTitle(corrected).ifBlank { corrected }
        }

        return ParsedCommand(
            action = CommandAction.ADD,
            rawTranscript = rawTranscript,
            correctedSentence = corrected,
            taskTitle = cleanedTitle,
            scheduledAtMillis = scheduledMillis,
            repeatInterval = repeatInterval,
            hasExplicitTime = hasExplicitTime
        )
    }

    private fun cleanTaskTitle(input: String): String {
        var text = input.replace(Regex("\\s+"), " ").trim()
        // Strip leading reminder prefixes repeatedly in case multiple appear ("please remind me to...")
        var changed: Boolean
        do {
            changed = false
            for (pattern in commandPrefixPatterns) {
                val next = pattern.replaceFirst(text, "").trim()
                if (next != text) {
                    text = next
                    changed = true
                }
            }
        } while (changed)

        // Trim dangling prepositions/punctuation left after stripping time phrases
        text = text.replace(Regex("\\b(?:at|on|by|for|in|around)$", RegexOption.IGNORE_CASE), "")
            .trim(' ', ',', '.', '-', ':')
            .replace(Regex("\\s+"), " ")
            .trim()

        return text.replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase() else ch.toString()
        }
    }
}

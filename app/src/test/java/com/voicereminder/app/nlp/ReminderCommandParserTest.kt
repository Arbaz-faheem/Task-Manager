package com.voicereminder.app.nlp

import com.voicereminder.app.data.RepeatInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderCommandParserTest {

    private val zone = ZoneId.of("UTC")
    private val fixedNow = LocalDateTime.of(2026, 12, 20, 10, 0)
        .atZone(zone)
        .toInstant()
        .toEpochMilli()

    @Test
    fun parsesBrokenSentenceAndExtractsTaskAndTime() {
        val parsed = ReminderCommandParser.parse(
            rawTranscript = "remind to take medicine two morrow at eight thirty a m every day",
            nowMillis = fixedNow,
            zoneId = zone
        )

        assertEquals(CommandAction.ADD, parsed.action)
        assertEquals("Take medicine", parsed.taskTitle)
        assertEquals(RepeatInterval.DAILY, parsed.repeatInterval)
        assertTrue(parsed.hasExplicitTime)

        val expectedMillis = LocalDateTime.of(2026, 12, 21, 8, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        assertEquals(expectedMillis, parsed.scheduledAtMillis)
    }

    @Test
    fun parsesRelativeMinutes() {
        val parsed = ReminderCommandParser.parse(
            rawTranscript = "add task check the oven in fifteen minutes",
            nowMillis = fixedNow,
            zoneId = zone
        )

        assertEquals(CommandAction.ADD, parsed.action)
        assertEquals("Check the oven", parsed.taskTitle)
        assertTrue(parsed.hasExplicitTime)

        val expectedMillis = LocalDateTime.of(2026, 12, 20, 10, 15)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
        assertEquals(expectedMillis, parsed.scheduledAtMillis)
    }

    @Test
    fun parsesRemoveCommand() {
        val parsed = ReminderCommandParser.parse(
            rawTranscript = "remove my dentist appointment",
            nowMillis = fixedNow,
            zoneId = zone
        )

        assertEquals(CommandAction.REMOVE, parsed.action)
        assertEquals("Dentist appointment", parsed.taskTitle)
    }
}

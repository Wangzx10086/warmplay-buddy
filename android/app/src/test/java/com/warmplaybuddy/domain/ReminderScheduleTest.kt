package com.warmplaybuddy.domain

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderScheduleTest {
    private val rule = ReminderRule("id", "title", "content", LocalTime.of(9, 30), ReminderKind.CHECK_IN)

    @Test
    fun choosesTodayWhenReminderIsStillAhead() {
        val now = LocalDateTime.of(2026, 12, 9, 9, 0)
        assertEquals(LocalDateTime.of(2026, 12, 9, 9, 30), nextTriggerAt(rule, now, false))
    }

    @Test
    fun choosesTomorrowWhenReminderTimeHasPassed() {
        val now = LocalDateTime.of(2026, 12, 9, 10, 0)
        assertEquals(LocalDateTime.of(2026, 12, 10, 9, 30), nextTriggerAt(rule, now, false))
    }

    @Test
    fun completionMovesReminderToTomorrow() {
        val now = LocalDateTime.of(2026, 12, 9, 8, 0)
        assertEquals(LocalDateTime.of(2026, 12, 10, 9, 30), nextTriggerAt(rule, now, true))
    }

    @Test
    fun timezoneChangeUsesTheNewLocalClock() {
        val instant = Instant.parse("2026-12-09T17:00:00Z")
        val utcNow = LocalDateTime.ofInstant(instant, ZoneOffset.UTC)
        val losAngelesNow = LocalDateTime.ofInstant(instant, ZoneId.of("America/Los_Angeles"))
        assertEquals(LocalDateTime.of(2026, 12, 10, 9, 30), nextTriggerAt(rule, utcNow, false))
        assertEquals(LocalDateTime.of(2026, 12, 9, 9, 30), nextTriggerAt(rule, losAngelesNow, false))
    }
}

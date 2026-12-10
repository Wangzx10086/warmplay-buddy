package com.warmplaybuddy.domain

import java.time.LocalDateTime

fun nextTriggerAt(rule: ReminderRule, now: LocalDateTime, completedToday: Boolean): LocalDateTime {
    val today = now.toLocalDate().atTime(rule.time)
    return if (!completedToday && today.isAfter(now)) today else today.plusDays(1)
}

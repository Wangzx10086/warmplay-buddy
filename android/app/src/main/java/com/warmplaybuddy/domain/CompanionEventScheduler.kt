package com.warmplaybuddy.domain

enum class CompanionEventKind(val priority: Int) {
    RESULT(100),
    BREAK_REMINDER(70),
    ITEM_ADVICE(50),
    SPECIAL_EVENT(40),
    START_BRIEFING(30),
    IDLE_COMPANIONSHIP(10),
    USER_TAP(0)
}

/** Coordinates automatic speech timing without retaining game text or history. */
class CompanionEventScheduler(
    private val maxItemAdvicePerRound: Int = 4,
    private val itemAdviceCooldownMs: Long = 45_000L,
    private val automaticSpeechCooldownMs: Long = 12_000L
) {
    private var itemAdviceCount = 0
    private var lastItemAdviceAt = Long.MIN_VALUE
    private var lastAutomaticSpeechAt = Long.MIN_VALUE
    private var breakReminderSent = false

    fun beginSession() {
        beginRound()
        lastAutomaticSpeechAt = Long.MIN_VALUE
        breakReminderSent = false
    }

    fun beginRound() {
        itemAdviceCount = 0
        lastItemAdviceAt = Long.MIN_VALUE
    }

    fun canDispatch(
        kind: CompanionEventKind,
        nowElapsedMs: Long,
        quietMode: Boolean,
        inGame: Boolean = true
    ): Boolean {
        if (quietMode && kind != CompanionEventKind.USER_TAP) return false
        if (kind == CompanionEventKind.ITEM_ADVICE) {
            if (!inGame || itemAdviceCount >= maxItemAdvicePerRound) return false
            if (lastItemAdviceAt != Long.MIN_VALUE && nowElapsedMs - lastItemAdviceAt < itemAdviceCooldownMs) return false
        }
        if (kind == CompanionEventKind.BREAK_REMINDER && breakReminderSent) return false
        if (kind != CompanionEventKind.USER_TAP && kind.priority < CompanionEventKind.BREAK_REMINDER.priority) {
            if (lastAutomaticSpeechAt != Long.MIN_VALUE && nowElapsedMs - lastAutomaticSpeechAt < automaticSpeechCooldownMs) return false
        }
        return true
    }

    fun markDispatched(kind: CompanionEventKind, nowElapsedMs: Long) {
        if (kind != CompanionEventKind.USER_TAP) lastAutomaticSpeechAt = nowElapsedMs
        when (kind) {
            CompanionEventKind.ITEM_ADVICE -> {
                itemAdviceCount += 1
                lastItemAdviceAt = nowElapsedMs
            }
            CompanionEventKind.BREAK_REMINDER -> breakReminderSent = true
            else -> Unit
        }
    }

    fun countFor(kind: CompanionEventKind): Int = when (kind) {
        CompanionEventKind.ITEM_ADVICE -> itemAdviceCount
        CompanionEventKind.BREAK_REMINDER -> if (breakReminderSent) 1 else 0
        else -> 0
    }
}

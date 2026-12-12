package com.warmplaybuddy.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionEventSchedulerTest {
    @Test
    fun itemAdviceHonorsPerRoundLimitCooldownAndQuietMode() {
        val scheduler = CompanionEventScheduler(maxItemAdvicePerRound = 2, itemAdviceCooldownMs = 45_000L)
        scheduler.beginSession()
        assertTrue(scheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, 0L, quietMode = false, inGame = true))
        scheduler.markDispatched(CompanionEventKind.ITEM_ADVICE, 0L)
        assertFalse(scheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, 34_000L, quietMode = false, inGame = true))
        assertFalse(scheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, 46_000L, quietMode = true, inGame = true))
        assertTrue(scheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, 46_000L, quietMode = false, inGame = true))
        scheduler.markDispatched(CompanionEventKind.ITEM_ADVICE, 46_000L)
        assertFalse(scheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, 100_000L, quietMode = false, inGame = true))
        scheduler.beginRound()
        assertTrue(scheduler.canDispatch(CompanionEventKind.ITEM_ADVICE, 100_000L, quietMode = false, inGame = true))
    }

    @Test
    fun resultCanPreemptRoutineSpeechAndBreakReminderRunsOnce() {
        val scheduler = CompanionEventScheduler(automaticSpeechCooldownMs = 12_000L)
        scheduler.beginSession()
        scheduler.markDispatched(CompanionEventKind.START_BRIEFING, 10_000L)
        assertFalse(scheduler.canDispatch(CompanionEventKind.IDLE_COMPANIONSHIP, 15_000L, quietMode = false))
        assertTrue(scheduler.canDispatch(CompanionEventKind.RESULT, 15_000L, quietMode = false))
        assertTrue(scheduler.canDispatch(CompanionEventKind.BREAK_REMINDER, 15_000L, quietMode = false))
        scheduler.markDispatched(CompanionEventKind.BREAK_REMINDER, 15_000L)
        assertFalse(scheduler.canDispatch(CompanionEventKind.BREAK_REMINDER, 80_000L, quietMode = false))
    }
}

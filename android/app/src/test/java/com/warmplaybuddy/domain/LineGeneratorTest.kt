package com.warmplaybuddy.domain

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

class LineGeneratorTest {
    @Test
    fun slowProviderFallsBackWithinSharedBudgetForEveryEventType() = runTest {
        val generator = LineGenerator(
            modelProvider = { ModelLineProvider { delay(10_000); "too late" } },
            chooseIndex = { 0 }
        )
        val events = listOf(
            LineEvent(LineEventType.WIN),
            LineEvent(LineEventType.LOSE),
            LineEvent(LineEventType.REMINDER, reminderTitle = "签到"),
            LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.START_PLAYING)
        )
        events.forEach { event -> assertTrue(generator.generate(Persona(), event).isNotBlank()) }
        assertTrue(testScheduler.currentTime <= events.size * LineGenerator.MODEL_BUDGET_MS)
    }
}

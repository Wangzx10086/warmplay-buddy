package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameScreenStateTest {
    @Test
    fun distinguishesPreStartBriefingAndInGameTime() {
        val preStart = GameInfoParser.parse(
            listOf(
                OcrLine("第770关", top = 0.1f),
                OcrLine("选择增益道具", top = 0.4f),
                OcrLine("开始游戏", top = 0.8f)
            )
        )
        assertEquals(GameScreenState.PRE_START, preStart.screenState)
        assertEquals(null, preStart.timeLeftSec)
        assertEquals(null, preStart.roundDurationSec)

        val briefing = GameInfoParser.parse(
            listOf(
                OcrLine("05:00", top = 0.55f),
                OcrLine("目标", top = 0.62f),
                OcrLine("559 371 40", top = 0.7f)
            )
        )
        assertEquals(GameScreenState.ROUND_BRIEFING, briefing.screenState)
        assertEquals(300, briefing.roundDurationSec)
        assertEquals(null, briefing.timeLeftSec)
        assertEquals(listOf(559, 371, 40), briefing.targets.mapNotNull(GameItem::count))

        val inGame = GameInfoParser.parse(
            listOf(
                OcrLine("关卡770", top = 0.1f),
                OcrLine("05:00", top = 0.12f),
                OcrLine("等级：1", top = 0.5f)
            )
        )
        assertEquals(GameScreenState.IN_GAME, inGame.screenState)
        assertEquals(300, inGame.timeLeftSec)
        assertEquals(null, inGame.roundDurationSec)
    }

    @Test
    fun requiresStableInGameAndResultEvidence() {
        val tracker = GameStateTracker()
        val inGame = observation(GameScreenState.IN_GAME)
        val first = tracker.update(inGame)
        assertEquals(GameScreenState.UNKNOWN, first.current)
        assertFalse(first.changed)
        assertEquals(GameScreenState.IN_GAME, tracker.update(inGame).current)

        val result = observation(GameScreenState.RESULT)
        assertEquals(GameScreenState.IN_GAME, tracker.update(result).current)
        assertTrue(tracker.update(result).changed)
        assertEquals(GameScreenState.RESULT, tracker.currentState)
    }

    private fun observation(state: GameScreenState) = GameInfo(
        screenState = state,
        fieldEvidence = mapOf("screenState" to GameFieldEvidence(0.8f, GameInfoSource.LOCAL_OCR, 1L))
    )
}

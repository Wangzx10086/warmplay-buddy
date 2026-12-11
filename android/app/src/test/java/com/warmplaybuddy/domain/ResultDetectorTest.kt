package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResultDetectorTest {
    @Test
    fun longerFailureKeywordWinsOverContainedWinKeyword() {
        val detector = ResultDetector(KeywordRules(win = listOf("通关"), lose = listOf("未通关")))
        val result = detector.detect("round", "未通关")
        assertEquals(GameResult.LOSE, result?.result)
        assertEquals("未通关", result?.matchedKeyword)
    }

    @Test
    fun targetGameVictoryAndFailurePhrasesMatchTheirConfiguredResults() {
        val detector = ResultDetector(
            KeywordRules(
                win = listOf("胜利", "挑战成功", "通关成功", "恭喜通关", "闯关成功"),
                lose = listOf("挑战失败", "闯关失败", "未通关", "失败")
            )
        )
        assertEquals(GameResult.WIN, detector.detect("win", "闯关成功")?.result)
        assertEquals(GameResult.LOSE, detector.detect("lose", "闯关失败")?.result)
    }

    @Test
    fun sameLengthConflictingKeywordsWaitForAnotherFrame() {
        val detector = ResultDetector(KeywordRules(win = listOf("完成"), lose = listOf("失败")))
        assertNull(detector.detect("round", "完成，失败"))
    }

    @Test
    fun newSessionAllowsResultAgain() {
        val detector = ResultDetector(KeywordRules(win = listOf("赢"), lose = emptyList()))
        assertEquals(GameResult.WIN, detector.detect("one", "赢")?.result)
        detector.beginSession("two")
        assertEquals(GameResult.WIN, detector.detect("two", "赢")?.result)
    }

    @Test
    fun exactSameKeywordCannotBeUsedForBothResults() {
        assertEquals(true, hasIdenticalKeywords(KeywordRules(win = listOf("通关"), lose = listOf("通关"))))
        assertEquals(false, hasIdenticalKeywords(KeywordRules(win = listOf("通关"), lose = listOf("未通关"))))
    }

    @Test
    fun legacyToneAliasesResolveToTheSameTones() {
        assertEquals(Tone.COACH, PersonaRules.fromLegacyStyle("coach"))
        assertEquals(Tone.ROAST, PersonaRules.fromLegacyStyle("roast"))
        assertEquals(Tone.COACH, PersonaRules.fromLegacyStyle("calm"))
        assertEquals(Tone.ROAST, PersonaRules.fromLegacyStyle("sarcastic"))
        assertEquals(Tone.GENTLE, PersonaRules.fromLegacyStyle("gentle"))
        assertEquals(Tone.GENTLE, PersonaRules.fromLegacyStyle("energetic"))
    }
}

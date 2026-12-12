package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class GameInfoParserTest {
    @Test
    fun parsesLevelTypeNumberTimeAndSpecialEvent() {
        val info = GameInfoParser.parse("第770关 积分关卡 05:00 幸运·祝福天使出现了！")
        assertEquals(LevelType.SCORE, info.levelType)
        assertEquals(770, info.levelNo)
        assertEquals(300, info.timeLeftSec)
        assertEquals("祝福天使", info.specialEvent)
    }

    @Test
    fun unknownFieldsStayUnknownInsteadOfGuessing() {
        val info = GameInfoParser.parse("一些普通游戏文字")
        assertEquals(LevelType.UNKNOWN, info.levelType)
        assertEquals(null, info.levelNo)
        assertEquals(null, info.timeLeftSec)
        assertEquals(null, info.specialEvent)
    }
}

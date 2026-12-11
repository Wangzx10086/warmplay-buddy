package com.warmplaybuddy.domain

enum class LevelType { NORMAL, HARD, VERY_HARD, SCORE, REWARD, RACE, UNKNOWN }
data class GameItem(val name: String, val count: Int?)
data class GameInfo(val levelType: LevelType = LevelType.UNKNOWN, val levelNo: Int? = null, val timeLeftSec: Int? = null, val targets: List<GameItem> = emptyList(), val itemsInGame: List<GameItem> = emptyList(), val specialEvent: String? = null)

object GameInfoParser {
    fun parse(text: String): GameInfo {
        val compact = text.replace(" ", "")
        val type = when {
            "超难" in compact -> LevelType.VERY_HARD
            "困难" in compact -> LevelType.HARD
            "积分" in compact -> LevelType.SCORE
            "奖励" in compact -> LevelType.REWARD
            "竞速" in compact -> LevelType.RACE
            "普通" in compact -> LevelType.NORMAL
            else -> LevelType.UNKNOWN
        }
        val level = Regex("第(\\d+)关").find(compact)?.groupValues?.get(1)?.toIntOrNull()
        val time = Regex("(?:^|[^\\d])(\\d{1,2}):(\\d{2})(?:[^\\d]|$)").find(compact)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
        val event = listOf("祝福天使", "炸弹").firstOrNull { it in compact }
        return GameInfo(type, level, time, specialEvent = event)
    }
}

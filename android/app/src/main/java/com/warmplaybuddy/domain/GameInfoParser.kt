package com.warmplaybuddy.domain

enum class LevelType { NORMAL, HARD, VERY_HARD, SCORE, REWARD, RACE, UNKNOWN }

enum class GameScreenState { PRE_START, ROUND_BRIEFING, IN_GAME, RESULT, UNKNOWN }

enum class GameInfoSource { LOCAL_OCR, VISUAL_MODEL, MANUAL }

data class GameFieldEvidence(
    val confidence: Float,
    val source: GameInfoSource,
    val observedAtMillis: Long
)

data class OcrLine(
    val text: String,
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    val confidence: Float? = null
) {
    val centerX: Float get() = (left + right) / 2f
    val centerY: Float get() = (top + bottom) / 2f
}

data class GameItem(val name: String, val count: Int?)

data class GameInfo(
    val levelType: LevelType = LevelType.UNKNOWN,
    val levelNo: Int? = null,
    val timeLeftSec: Int? = null,
    val targets: List<GameItem> = emptyList(),
    val itemsInGame: List<GameItem> = emptyList(),
    val specialEvent: String? = null,
    val screenState: GameScreenState = GameScreenState.UNKNOWN,
    val roundDurationSec: Int? = null,
    val fieldEvidence: Map<String, GameFieldEvidence> = emptyMap()
) {
    fun confidenceFor(field: String): Float = fieldEvidence[field]?.confidence ?: 0f

    fun toStructuredContext(): String = buildList {
        if (screenState != GameScreenState.UNKNOWN) add("screenState=${screenState.name}")
        if (levelType != LevelType.UNKNOWN) add("levelType=${levelType.name}")
        levelNo?.let { add("levelNo=$it") }
        roundDurationSec?.let { add("roundDurationSec=$it") }
        timeLeftSec?.let { add("timeLeftSec=$it") }
        if (targets.isNotEmpty()) add("targets=${targets.joinToString { "${it.name}:${it.count ?: "unknown"}" }}")
        if (itemsInGame.isNotEmpty()) add("itemsInGame=${itemsInGame.joinToString { "${it.name}:${it.count ?: "unknown"}" }}")
        specialEvent?.let { add("specialEvent=$it") }
    }.joinToString("; ")
}

/** Converts OCR lines into a small, in-memory game state. Raw OCR text is never persisted. */
object GameInfoParser {
    private const val LEVEL_TITLE_MAX_Y = 0.45f
    private val clockPattern = Regex("(?<![:\\d])(\\d{1,2}):(\\d{2})(?![:\\d])")
    private val numberPattern = Regex("(?<![\\d:])\\d{1,4}(?![\\d:])")
    private val levelPattern = Regex("(?:第\\s*(\\d+)\\s*关|关卡\\s*(\\d+))")

    fun parse(text: String): GameInfo {
        val sourceLines = text.lines().mapIndexedNotNull { index, line ->
            line.trim().takeIf(String::isNotEmpty)?.let { value ->
                OcrLine(value, top = 0.1f + index * 0.01f, bottom = 0.2f + index * 0.01f)
            }
        }
        return parse(sourceLines)
    }

    fun parse(lines: List<OcrLine>, observedAtMillis: Long = 0L): GameInfo {
        val usableLines = lines.filter { it.text.isNotBlank() }
        val fullText = usableLines.joinToString(" ") { it.text }
        val compact = fullText.filterNot(Char::isWhitespace)
        val screenState = classifyScreen(usableLines, compact)
        val typeLines = usableLines.filter { line -> line.centerY <= LEVEL_TITLE_MAX_Y && parseLevelType(line.text) != LevelType.UNKNOWN }
        val type = typeLines.firstNotNullOfOrNull { parseLevelType(it.text) } ?: LevelType.UNKNOWN
        val levelMatch = levelPattern.find(compact)
        val levelNo = levelMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()
        val clock = parseClock(usableLines, screenState)
        val levelLines = usableLines.filter { levelPattern.containsMatchIn(it.text) }
        val timerLines = usableLines.filter { parseClockText(it.text) != null }
        val targets = if (screenState == GameScreenState.ROUND_BRIEFING) {
            parseTargetCounts(usableLines)
        } else emptyList()
        val targetLines = usableLines.filter { "目标" in it.text || (targets.isNotEmpty() && it.text.any(Char::isDigit)) }
        val event = listOf("祝福天使", "炸弹").firstOrNull { it in compact }
        val eventLines = usableLines.filter { line -> event != null && event in line.text }
        val evidence = buildMap {
            if (screenState != GameScreenState.UNKNOWN) put("screenState", evidenceFor(stateEvidenceLines(usableLines, screenState), observedAtMillis))
            if (type != LevelType.UNKNOWN) put("levelType", evidenceFor(typeLines, observedAtMillis))
            levelNo?.let { put("levelNo", evidenceFor(levelLines, observedAtMillis)) }
            when (screenState) {
                GameScreenState.ROUND_BRIEFING -> if (clock != null) put("roundDurationSec", evidenceFor(timerLines, observedAtMillis))
                GameScreenState.IN_GAME -> if (clock != null) put("timeLeftSec", evidenceFor(timerLines, observedAtMillis))
                else -> Unit
            }
            if (targets.isNotEmpty()) put("targets", evidenceFor(targetLines, observedAtMillis))
            event?.let { put("specialEvent", evidenceFor(eventLines, observedAtMillis)) }
        }

        return GameInfo(
            levelType = type,
            levelNo = levelNo,
            timeLeftSec = clock.takeIf { screenState == GameScreenState.IN_GAME },
            targets = targets,
            specialEvent = event,
            screenState = screenState,
            roundDurationSec = clock.takeIf { screenState == GameScreenState.ROUND_BRIEFING },
            fieldEvidence = evidence
        )
    }

    private fun classifyScreen(lines: List<OcrLine>, compact: String): GameScreenState {
        if (listOf("闯关成功", "闯关失败", "挑战成功", "挑战失败", "游戏结束").any(compact::contains)) {
            return GameScreenState.RESULT
        }
        if (listOf("开始游戏", "选择增益道具").any(compact::contains)) return GameScreenState.PRE_START
        val hasClock = lines.any { parseClockText(it.text) != null }
        if ("目标" in compact && hasClock && "等级" !in compact && "祝福天使" !in compact) {
            return GameScreenState.ROUND_BRIEFING
        }
        if (
            "等级" in compact || "幸运" in compact || "祝福天使" in compact ||
            ("关卡" in compact && hasClock && lines.any { it.centerY <= 0.4f })
        ) {
            return GameScreenState.IN_GAME
        }
        return GameScreenState.UNKNOWN
    }

    private fun parseLevelType(text: String): LevelType {
        val compact = text.filterNot(Char::isWhitespace)
        val title = compact.removePrefix("关卡类型：").removePrefix("关卡类型:")
        val typeLabel = Regex("(超难|困难|积分|奖励|竞速|普通)(?:关卡|关)")
            .find(title)?.groupValues?.get(1)
            ?: title.takeIf { it in setOf("超难", "困难", "积分", "奖励", "竞速", "普通") }
        return when {
            typeLabel == "超难" -> LevelType.VERY_HARD
            typeLabel == "困难" -> LevelType.HARD
            typeLabel == "积分" -> LevelType.SCORE
            typeLabel == "奖励" -> LevelType.REWARD
            typeLabel == "竞速" -> LevelType.RACE
            typeLabel == "普通" -> LevelType.NORMAL
            else -> LevelType.UNKNOWN
        }
    }

    private fun parseClock(lines: List<OcrLine>, state: GameScreenState): Int? {
        val eligibleLines = when (state) {
            GameScreenState.IN_GAME -> lines.filter { it.centerY <= 0.4f }
            GameScreenState.ROUND_BRIEFING -> lines.filter { it.centerY in 0.2f..0.85f }
            else -> emptyList()
        }
        return eligibleLines.firstNotNullOfOrNull { parseClockText(it.text) }
    }

    private fun parseClockText(text: String): Int? = clockPattern.find(text)?.let { match ->
        val minutes = match.groupValues[1].toIntOrNull() ?: return@let null
        val seconds = match.groupValues[2].toIntOrNull() ?: return@let null
        (minutes * 60 + seconds).takeIf { seconds < 60 && it <= 99 * 60 + 59 }
    }

    private fun parseTargetCounts(lines: List<OcrLine>): List<GameItem> {
        val targetLine = lines.firstOrNull { "目标" in it.text } ?: return emptyList()
        val nearbyCounts = lines
            .filter { line ->
                line !== targetLine &&
                    kotlin.math.abs(line.centerY - targetLine.centerY) <= 0.22f &&
                    parseClockText(line.text) == null &&
                    levelPattern.find(line.text) == null
            }
            .flatMap { line -> numberPattern.findAll(line.text).mapNotNull { it.value.toIntOrNull() }.toList() }
            .filter { it in 1..5_000 }
        val inlineCounts = numberPattern.findAll(targetLine.text.substringAfter("目标")).mapNotNull { it.value.toIntOrNull() }
            .filter { it in 1..5_000 }
            .toList()
        val counts = (nearbyCounts + inlineCounts).take(6)
        return counts.mapIndexed { index, count -> GameItem("目标${index + 1}", count) }
    }

    private fun stateEvidenceLines(lines: List<OcrLine>, state: GameScreenState): List<OcrLine> = when (state) {
        GameScreenState.PRE_START -> lines.filter { "开始游戏" in it.text || "选择增益道具" in it.text }
        GameScreenState.ROUND_BRIEFING -> lines.filter { "目标" in it.text || parseClockText(it.text) != null }
        GameScreenState.IN_GAME -> lines.filter {
            "等级" in it.text || "关卡" in it.text || "幸运" in it.text || "祝福天使" in it.text || parseClockText(it.text) != null
        }
        GameScreenState.RESULT -> lines.filter { listOf("闯关成功", "闯关失败", "挑战成功", "挑战失败", "游戏结束").any(it.text::contains) }
        GameScreenState.UNKNOWN -> emptyList()
    }

    private fun evidenceFor(lines: List<OcrLine>, observedAtMillis: Long): GameFieldEvidence {
        val average = lines.mapNotNull(OcrLine::confidence).filter { it in 0f..1f }.average()
        val confidence = average.takeIf { it.isFinite() }?.toFloat()?.coerceIn(0.35f, 1f) ?: 0.65f
        return GameFieldEvidence(confidence, GameInfoSource.LOCAL_OCR, observedAtMillis)
    }
}

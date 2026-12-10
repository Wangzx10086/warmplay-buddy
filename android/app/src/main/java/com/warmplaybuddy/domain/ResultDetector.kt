package com.warmplaybuddy.domain

enum class GameResult {
    WIN,
    LOSE
}

data class KeywordRules(
    val win: List<String> = emptyList(),
    val lose: List<String> = emptyList()
)

fun hasIdenticalKeywords(rules: KeywordRules): Boolean =
    rules.win.any { win -> rules.lose.any { lose -> win.equals(lose, ignoreCase = true) } }

data class ResultEvent(
    val sessionId: String,
    val result: GameResult,
    val matchedKeyword: String
)

/** In-memory text matcher. It never stores OCR text or game results on disk. */
class ResultDetector(private var rules: KeywordRules = KeywordRules()) {
    private val emitted = mutableSetOf<Pair<String, GameResult>>()
    private var keywords: List<NormalizedKeyword> = emptyList()

    init {
        replaceRules(rules)
    }

    fun replaceRules(newRules: KeywordRules) {
        rules = newRules.copy(
            win = newRules.win.map(String::trim).filter(String::isNotEmpty).distinct(),
            lose = newRules.lose.map(String::trim).filter(String::isNotEmpty).distinct()
        )
        keywords = (rules.win.map { NormalizedKeyword(GameResult.WIN, it, normalize(it)) } +
            rules.lose.map { NormalizedKeyword(GameResult.LOSE, it, normalize(it)) })
            .sortedByDescending { it.normalized.length }
    }

    fun detect(sessionId: String, recognizedText: String, isConfident: Boolean = true): ResultEvent? {
        if (sessionId.isBlank() || !isConfident) return null

        val text = normalize(recognizedText)
        val matches = keywords.filter { text.contains(it.normalized) }
        val best = matches.firstOrNull() ?: return null
        val sameLengthResults = matches.asSequence()
            .takeWhile { it.normalized.length == best.normalized.length }
            .map { it.result }
            .distinct()
            .toList()
        if (sameLengthResults.size > 1) return null
        val result = best.result
        val keyword = best.original
        if (!emitted.add(sessionId to result)) return null
        return ResultEvent(sessionId, result, keyword)
    }

    fun beginSession(sessionId: String) {
        emitted.removeAll { it.first != sessionId }
    }

    private fun normalize(value: String): String =
        value.filterNot(Char::isWhitespace).lowercase()

    private data class NormalizedKeyword(
        val result: GameResult,
        val original: String,
        val normalized: String
    )
}

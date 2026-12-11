package com.warmplaybuddy.domain

enum class Tone(val legacyStyle: String, val label: String) {
    GENTLE("gentle", "温柔鼓励"),
    COACH("calm", "干脆教练"),
    ROAST("sarcastic", "吐槽陪玩")
}

enum class PersonaMode { CLASSIC, FULL_CARD }

data class FullPersonaCard(
    val identity: String = "",
    val traits: String = "",
    val speakingStyle: String = "",
    val hobbies: String = "",
    val catchphrases: String = "",
    val boundaries: String = "",
    val relationship: String = "",
    val description: String = ""
)

data class Persona(
    val name: String = "小雪",
    val personality: String = "温柔陪伴",
    val tone: Tone = Tone.GENTLE,
    val legacyStyle: String? = null,
    val catchphrase: String = "别着急～",
    val call: String = "",
    val jokeEnabled: Boolean = true,
    val companionLevel: CompanionLevel = CompanionLevel.MODERATE,
    val personaMode: PersonaMode = PersonaMode.CLASSIC,
    val fullCard: FullPersonaCard? = null
)

enum class CompanionLevel {
    QUIET,
    MODERATE,
    ACTIVE
}

data class ToneCommand(
    val kind: Kind,
    val tone: Tone? = null,
    val persistAsDefault: Boolean = false
) {
    enum class Kind {
        EMPTY,
        AMBIGUOUS,
        CHANGE_TONE,
        RESET_TO_DEFAULT,
        MOOD,
        UNKNOWN
    }
}

object PersonaRules {
    private val legacyToneMap = mapOf(
        "gentle" to Tone.GENTLE,
        "coach" to Tone.COACH,
        "calm" to Tone.COACH,
        "roast" to Tone.ROAST,
        "sarcastic" to Tone.ROAST,
        "energetic" to Tone.GENTLE
    )

    private val tonePhrases = linkedMapOf(
        Tone.GENTLE to listOf("温柔一点", "温柔点", "温柔版", "温柔模式"),
        Tone.COACH to listOf("教练模式", "严格点", "严格一点", "严格版"),
        Tone.ROAST to listOf("吐槽一下", "吐槽一点", "吐槽模式", "吐槽版")
    )

    private val persistPhrases = listOf("以后", "设为默认", "设成默认")
    private val resetPhrases = listOf("换回默认")
    private val moodPhrases = listOf("有点烦", "好烦", "有点累", "好累", "心情不好")

    fun toneFromLegacyStyle(style: String?): Tone? = style?.let(legacyToneMap::get)

    fun fromLegacyStyle(style: String?): Tone = toneFromLegacyStyle(style) ?: Tone.GENTLE

    fun normalize(persona: Persona): Persona {
        val tone = persona.legacyStyle?.let(legacyToneMap::get) ?: persona.tone
        return persona.copy(
            name = persona.name.trim().take(12).ifEmpty { "小雪" },
            tone = tone,
            legacyStyle = tone.legacyStyle,
            personality = persona.personality.take(24),
            catchphrase = persona.catchphrase.take(20),
            call = persona.call.take(8),
            fullCard = persona.fullCard?.let { card ->
                card.copy(
                    identity = card.identity.take(80),
                    traits = card.traits.take(160),
                    speakingStyle = card.speakingStyle.take(160),
                    hobbies = card.hobbies.take(160),
                    catchphrases = card.catchphrases.take(160),
                    boundaries = card.boundaries.take(160),
                    relationship = card.relationship.take(120),
                    description = card.description.take(800)
                )
            }
        )
    }

    fun wordingTone(tone: Tone, jokeEnabled: Boolean): Tone =
        if (tone == Tone.ROAST && !jokeEnabled) Tone.COACH else tone

    fun parseToneCommand(input: String?): ToneCommand {
        val text = input.orEmpty().filterNot(Char::isWhitespace)
        if (text.isEmpty()) return ToneCommand(ToneCommand.Kind.EMPTY)

        val matchingTones = tonePhrases.filterValues { phrases -> phrases.any(text::contains) }.keys
        val reset = resetPhrases.any(text::contains)
        val persist = persistPhrases.any(text::contains)

        if (matchingTones.size + (if (reset) 1 else 0) > 1) {
            return ToneCommand(ToneCommand.Kind.AMBIGUOUS)
        }
        matchingTones.singleOrNull()?.let { tone ->
            return ToneCommand(ToneCommand.Kind.CHANGE_TONE, tone, persist)
        }
        if (reset) return ToneCommand(ToneCommand.Kind.RESET_TO_DEFAULT)
        if (moodPhrases.any(text::contains)) return ToneCommand(ToneCommand.Kind.MOOD)
        return ToneCommand(ToneCommand.Kind.UNKNOWN)
    }

}

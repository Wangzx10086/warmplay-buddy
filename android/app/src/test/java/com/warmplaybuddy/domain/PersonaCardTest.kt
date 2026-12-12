package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.test.runTest

class PersonaCardTest {
    @Test
    fun classicPersonaKeepsLegacyDefaults() {
        val persona = PersonaRules.normalize(Persona())
        assertEquals(PersonaMode.CLASSIC, persona.personaMode)
        assertEquals("温柔陪伴", persona.personality)
    }

    @Test
    fun fullCardFieldsAreBoundedWithoutChangingMode() {
        val persona = PersonaRules.normalize(
            Persona(
                personaMode = PersonaMode.FULL_CARD,
                fullCard = FullPersonaCard(description = "x".repeat(1_000))
            )
        )
        assertEquals(PersonaMode.FULL_CARD, persona.personaMode)
        assertEquals(800, persona.fullCard?.description?.length)
    }

    @Test
    fun fullCardDescriptionContainsOnlyProvidedFields() {
        val card = FullPersonaCard(identity = "导航员", traits = "冷静")
        val text = LineGenerator().fullCardDescription(card)
        assertTrue(text.contains("导航员"))
        assertTrue(text.contains("冷静"))
    }

    @Test
    fun chatCarriesBoundedHistoryToProvider() = runTest {
        var received: LineRequest? = null
        val generator = LineGenerator(
            modelProvider = { ModelLineProvider { request -> received = request; "收到" } }
        )
        val history = (1..12).map { ChatTurn("user", "第${it}句") }
        generator.chat(Persona(), history, "最新一句")
        assertEquals(8, received?.event?.chatHistory?.size)
        assertEquals("最新一句", received?.event?.structuredContext?.removePrefix("用户最新说："))
    }
}

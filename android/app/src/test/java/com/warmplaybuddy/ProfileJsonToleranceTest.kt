package com.warmplaybuddy

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileJsonToleranceTest {
    @Test
    fun nonObjectPersonaDoesNotHideValidSticker() {
        val json = JsonParser.parseString("""{"persona":"damaged","sticker":{"body":"bunny"}}""").asJsonObject
        assertNull(json.objectOrNull("persona"))
        assertEquals("bunny", json.objectOrNull("sticker")?.get("body")?.asString)
    }

    @Test
    fun arrayPersonaDoesNotHideValidSticker() {
        val json = JsonParser.parseString("""{"persona":[],"sticker":{"color":"mint"}}""").asJsonObject
        assertNull(json.objectOrNull("persona"))
        assertNotNull(json.objectOrNull("sticker"))
        assertEquals("mint", json.objectOrNull("sticker")?.get("color")?.asString)
    }
}

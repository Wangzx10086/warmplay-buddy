package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerCatalogTest {
    @Test
    fun loadsOptionsAndNormalizesSingleColorCatalog() {
        val json = """{
            "options": {
                "body": [{"id":"snowball","label":"团子"}],
                "color": [{"id":"cream","label":"奶油白"}],
                "expression": [{"id":"idle","label":"待机"}],
                "outfit": [{"id":"cape","label":"披风"}],
                "accessory": [{"id":"clip","label":"发夹"}]
            }
        }"""
        assertTrue(StickerCatalog.loadCatalog(json))
        assertEquals("cream", StickerCatalog.normalize(StickerSelection(color = "missing")).color)
        assertEquals("团子", StickerCatalog.bodies.single().label)
    }

    @Test
    fun duplicateIdsRejectCatalogAndKeepPreviousValidOptions() {
        val before = StickerCatalog.bodies
        val duplicate = """{"options":{"body":[{"id":"x","label":"A"},{"id":"x","label":"B"}],"color":[{"id":"c","label":"C"}],"expression":[{"id":"e","label":"E"}],"outfit":[{"id":"o","label":"O"}],"accessory":[{"id":"a","label":"A"}]}}"""
        assertFalse(StickerCatalog.loadCatalog(duplicate))
        assertEquals(before, StickerCatalog.bodies)
    }
}

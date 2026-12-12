package com.warmplaybuddy.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LineOutputTest {
    @Test
    fun acceptsOneShortLineAndRejectsMultilineOrLongModelOutput() {
        val generator = LineGenerator()
        assertTrue(generator.isUsableModelLine("这关时间有点紧，慢慢来。"))
        assertFalse(generator.isUsableModelLine("第一句。第二句。"))
        assertFalse(generator.isUsableModelLine("第一句。\n第二句。"))
        assertFalse(generator.isUsableModelLine("来，" + "很".repeat(101)))
    }
}

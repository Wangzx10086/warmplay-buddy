package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayPositionTest {
    @Test
    fun clampsPortraitAndLandscapeBounds() {
        assertEquals(0 to 0, clampOverlayPosition(-50f, -20f, 400, 800, 80, 80))
        assertEquals(720 to 320, clampOverlayPosition(900f, 500f, 800, 400, 80, 80))
    }

    @Test
    fun handlesViewLargerThanScreen() {
        assertEquals(0 to 0, clampOverlayPosition(50f, 50f, 80, 80, 100, 120))
    }
}

package com.warmplaybuddy.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlinx.coroutines.test.runTest

class CompletionOnceTest {
    @Test
    fun callbackRunsExactlyOnceWhenDeliveryThrows() {
        var calls = 0
        val completion = CompletionOnce { calls += 1 }
        try {
            runTest { throw IllegalStateException("delivery failed") }
        } catch (_: IllegalStateException) {
            completion.complete()
        } finally {
            completion.complete()
        }
        assertEquals(1, calls)
    }
}

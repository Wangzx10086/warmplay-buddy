package com.warmplaybuddy.domain

import java.io.IOException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelErrorStateTest {
    @Test
    fun recordsDistinctFailureKinds() {
        ModelErrorState.record(IOException("offline"))
        assertEquals(ErrorKind.NETWORK, ModelErrorState.lastKind.value)
        ModelErrorState.record(IllegalStateException("HTTP 401"))
        assertEquals(ErrorKind.HTTP, ModelErrorState.lastKind.value)
        ModelErrorState.record(ModelFailureException(ErrorKind.JSON))
        assertEquals(ErrorKind.JSON, ModelErrorState.lastKind.value)
        ModelErrorState.record(SocketTimeoutException("timed out"))
        assertEquals(ErrorKind.TIMEOUT, ModelErrorState.lastKind.value)
    }
}

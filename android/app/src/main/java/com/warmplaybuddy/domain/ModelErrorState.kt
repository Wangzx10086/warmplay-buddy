package com.warmplaybuddy.domain

enum class ErrorKind {
    NETWORK,
    HTTP,
    JSON,
    TIMEOUT
}

class ModelFailureException(val kind: ErrorKind, cause: Throwable? = null) : RuntimeException(cause)

object ModelErrorState {
    private val mutableLastKind = kotlinx.coroutines.flow.MutableStateFlow<ErrorKind?>(null)
    val lastKind = mutableLastKind

    fun record(failure: Throwable) {
        mutableLastKind.value = when {
            failure is ModelFailureException -> failure.kind
            failure is kotlinx.coroutines.TimeoutCancellationException -> ErrorKind.TIMEOUT
            failure is java.net.SocketTimeoutException -> ErrorKind.TIMEOUT
            failure is java.io.IOException -> ErrorKind.NETWORK
            failure.message?.contains("HTTP ") == true -> ErrorKind.HTTP
            else -> ErrorKind.NETWORK
        }
    }

    fun clear() {
        mutableLastKind.value = null
    }
}

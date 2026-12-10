package com.warmplaybuddy.domain

class CompletionOnce(private val callback: () -> Unit) {
    private val completed = java.util.concurrent.atomic.AtomicBoolean(false)

    fun complete() {
        if (completed.compareAndSet(false, true)) callback()
    }
}

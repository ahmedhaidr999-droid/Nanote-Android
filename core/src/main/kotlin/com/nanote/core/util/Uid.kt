package com.nanote.core.util

import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

/**
 * Unique id generator — exact port of the web app's uid().
 * Format: `<base36-millis>-<base36-monotonic-counter>-<8 random chars>`.
 */
object Uid {
    private val counter = AtomicLong(0)

    fun uid(): String {
        val c = counter.incrementAndGet()
        val rnd = UUID.randomUUID().toString().take(8)
        return "${System.currentTimeMillis().toString(36)}-${c.toString(36)}-$rnd"
    }
}

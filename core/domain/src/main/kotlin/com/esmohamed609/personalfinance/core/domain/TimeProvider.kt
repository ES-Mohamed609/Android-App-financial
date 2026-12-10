package com.esmohamed609.personalfinance.core.domain

import java.time.Instant

/** Source of the current time, replaceable in tests. */
fun interface TimeProvider {
    fun now(): Instant

    companion object {
        val System = TimeProvider { Instant.now() }
    }
}

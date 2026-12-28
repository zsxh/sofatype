package com.sofatype.ime.hotword

data class MovieHotwordState(val lastSuccessMs: Long, val lastAttemptMs: Long)

class MovieHotwordScheduler(
    intervalHours: Int,
    private val nowMs: () -> Long,
) {

    private val intervalMs: Long = intervalHours.coerceAtLeast(MIN_INTERVAL_HOURS) * MS_PER_HOUR

    fun shouldAttempt(state: MovieHotwordState): Boolean {
        val last = maxOf(state.lastSuccessMs, state.lastAttemptMs)
        return nowMs() - last >= intervalMs
    }

    private companion object {

        const val MIN_INTERVAL_HOURS = 1

        const val MS_PER_HOUR = 3_600_000L
    }
}

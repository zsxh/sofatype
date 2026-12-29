package com.sofatype.ime.hotword

import com.sofatype.ime.ImeTrace
import java.util.concurrent.atomic.AtomicBoolean

class MovieHotwordCoordinator(
    private val stateStore: MovieHotwordStateStore,
    private val scheduler: MovieHotwordScheduler,
    private val fetchRound: () -> DoubanRoundResult,
    private val refresher: () -> MovieHotwordRefresher,
    private val rebuild: () -> Unit,
    private val submit: (Runnable) -> Unit = HotwordFetchQueue::submit,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {

    private val inFlight = AtomicBoolean(false)

    fun maybeFetch() {
        if (inFlight.get()) return
        submit { runRoundIfDue() }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runRoundIfDue() {
        if (!inFlight.compareAndSet(false, true)) return
        try {
            runRound()
        } catch (e: Exception) {
            ImeTrace.w("movie hotword round failed reason=${e.javaClass.simpleName}")
        } finally {
            inFlight.set(false)
        }
    }

    private fun runRound() {
        val state = stateStore.read()
        if (!scheduler.shouldAttempt(state)) return
        val startedAt = nowMs()
        stateStore.write(MovieHotwordState(state.lastSuccessMs, startedAt))
        val result = fetchRound()
        if (!result.success) return
        if (refresher().refresh(result.collectedTitles) == null) {
            ImeTrace.w("movie hotword refresh unavailable")
            return
        }
        stateStore.write(MovieHotwordState(nowMs(), startedAt))
        rebuild()
    }
}

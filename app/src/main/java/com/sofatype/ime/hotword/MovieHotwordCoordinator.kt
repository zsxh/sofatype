package com.sofatype.ime.hotword

import com.sofatype.ime.ImeTrace
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class MovieHotwordCoordinator(
    private val stateStore: MovieHotwordStateStore,
    private val scheduler: MovieHotwordScheduler,
    private val fetchRound: () -> DoubanRoundResult,
    private val refresher: () -> MovieHotwordRefresher,
    private val rebuild: () -> Unit,
    private val submit: (Runnable) -> Unit = DEFAULT_SUBMIT,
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
        refresher().refresh(result.collectedTitles) ?: return
        stateStore.write(MovieHotwordState(nowMs(), startedAt))
        rebuild()
    }

    private companion object {

        val WORKER_EXECUTOR = ThreadPoolExecutor(
            1,
            1,
            EXECUTOR_IDLE_KEEP_ALIVE_MS,
            TimeUnit.MILLISECONDS,
            LinkedBlockingQueue(),
            { runnable -> Thread(runnable, WORKER_THREAD_NAME) },
        ).apply {
            allowCoreThreadTimeOut(true)
        }

        val DEFAULT_SUBMIT: (Runnable) -> Unit = WORKER_EXECUTOR::execute

        const val WORKER_THREAD_NAME = "MovieHotwordFetch"

        const val EXECUTOR_IDLE_KEEP_ALIVE_MS = 30_000L
    }
}

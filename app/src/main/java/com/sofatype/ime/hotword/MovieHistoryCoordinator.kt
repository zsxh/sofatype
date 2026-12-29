package com.sofatype.ime.hotword

import com.sofatype.ime.ImeTrace
import java.util.concurrent.atomic.AtomicBoolean

class MovieHistoryCoordinator(
    private val stateStore: MovieHistoryStateStore,
    private val fetchPending: (Set<String>) -> List<DoubanHistoryCategoryOutcome>,
    private val refresher: () -> MovieHistoryRefresher?,
    private val rebuild: () -> Unit,
    private val submit: (Runnable) -> Unit = HotwordFetchQueue::submit,
) {

    private val inFlight = AtomicBoolean(false)

    fun maybeFetch() {
        if (inFlight.get()) return
        submit { runRoundIfNeeded() }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun runRoundIfNeeded() {
        if (!inFlight.compareAndSet(false, true)) return
        try {
            runRound()
        } catch (e: Exception) {
            ImeTrace.w("movie history hotword round failed reason=${e.javaClass.simpleName}")
        } finally {
            inFlight.set(false)
        }
    }

    private fun runRound() {
        val completed = stateStore.readCompleted()
        if (DoubanSource.HISTORY_CATEGORY_IDS.all { it in completed }) return
        val outcomes = fetchPending(completed)
        var changed = false
        for (outcome in outcomes) {
            if (outcome.completed) {
                val refreshed = refresher()?.refresh(outcome.titles)
                if (refreshed != null) {
                    stateStore.markCompleted(outcome.categoryId)
                    changed = true
                    ImeTrace.d(
                        "movie history category=${outcome.categoryId} poolSize=${refreshed.poolSize} " +
                            "added=${refreshed.addedCount}",
                    )
                }
            }
        }
        if (changed) rebuild()
    }
}

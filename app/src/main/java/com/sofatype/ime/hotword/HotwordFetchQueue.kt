package com.sofatype.ime.hotword

import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

object HotwordFetchQueue {

    private const val WORKER_THREAD_NAME = "MovieHotwordFetch"

    private const val EXECUTOR_IDLE_KEEP_ALIVE_MS = 30_000L

    private val worker = ThreadPoolExecutor(
        1,
        1,
        EXECUTOR_IDLE_KEEP_ALIVE_MS,
        TimeUnit.MILLISECONDS,
        LinkedBlockingQueue(),
        { runnable -> Thread(runnable, WORKER_THREAD_NAME) },
    ).apply {
        allowCoreThreadTimeOut(true)
    }

    fun submit(task: Runnable) {
        worker.execute(task)
    }
}

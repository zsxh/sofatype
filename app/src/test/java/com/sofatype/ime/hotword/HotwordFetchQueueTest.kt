package com.sofatype.ime.hotword

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class HotwordFetchQueueTest {

    @Test
    fun `两路任务经同一队列串行执行`() {
        val firstStarted = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val secondStarted = CountDownLatch(1)
        try {
            HotwordFetchQueue.submit {
                firstStarted.countDown()
                releaseFirst.await(10, TimeUnit.SECONDS)
            }
            HotwordFetchQueue.submit { secondStarted.countDown() }
            assertTrue(firstStarted.await(10, TimeUnit.SECONDS))
            assertFalse(secondStarted.await(300, TimeUnit.MILLISECONDS))
            releaseFirst.countDown()
            assertTrue(secondStarted.await(10, TimeUnit.SECONDS))
        } finally {
            releaseFirst.countDown()
        }
    }
}

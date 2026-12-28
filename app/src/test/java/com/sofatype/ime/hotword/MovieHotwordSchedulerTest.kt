package com.sofatype.ime.hotword

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MovieHotwordSchedulerTest {

    private val clock = longArrayOf(100L * HOUR)

    private fun scheduler(intervalHours: Int = 12): MovieHotwordScheduler =
        MovieHotwordScheduler(intervalHours) { clock[0] }

    @Test
    fun `无记录视为到期`() {
        assertTrue(scheduler().shouldAttempt(MovieHotwordState(0L, 0L)))
    }

    @Test
    fun `成功未到期不发起`() {
        assertFalse(scheduler().shouldAttempt(MovieHotwordState(clock[0] - HOUR, 0L)))
    }

    @Test
    fun `成功到期发起`() {
        assertTrue(scheduler().shouldAttempt(MovieHotwordState(clock[0] - 13 * HOUR, 0L)))
    }

    @Test
    fun `尝试未到期即使成功更旧也不发起`() {
        assertFalse(scheduler().shouldAttempt(MovieHotwordState(clock[0] - 50 * HOUR, clock[0] - HOUR)))
    }

    @Test
    fun `尝试到期发起`() {
        assertTrue(scheduler().shouldAttempt(MovieHotwordState(clock[0] - 50 * HOUR, clock[0] - 13 * HOUR)))
    }

    @Test
    fun `恰好等于间隔视为到期`() {
        assertTrue(scheduler().shouldAttempt(MovieHotwordState(clock[0] - 12 * HOUR, 0L)))
    }

    @Test
    fun `间隔下限收敛零小时按一小时`() {
        assertFalse(MovieHotwordScheduler(0) { clock[0] }.shouldAttempt(MovieHotwordState(clock[0] - HOUR / 2, 0L)))
        assertTrue(MovieHotwordScheduler(0) { clock[0] }.shouldAttempt(MovieHotwordState(clock[0] - 2 * HOUR, 0L)))
    }

    private companion object {

        const val HOUR = 3_600_000L
    }
}

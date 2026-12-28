package com.sofatype.ime.hotword

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class MovieHotwordStateStoreTest {

    private val tempDir = createTempDirectory().toFile()

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
    }

    @Test
    fun `无文件读出零值`() {
        assertEquals(MovieHotwordState(0L, 0L), MovieHotwordStateStore(File(tempDir, "state.txt")).read())
    }

    @Test
    fun `write_read往返`() {
        val store = MovieHotwordStateStore(File(tempDir, "state.txt"))
        store.write(MovieHotwordState(111L, 222L))
        assertEquals(MovieHotwordState(111L, 222L), store.read())
    }

    @Test
    fun `损坏内容读出零值`() {
        val file = File(tempDir, "state.txt")
        file.writeText("not-a-state-file")
        assertEquals(MovieHotwordState(0L, 0L), MovieHotwordStateStore(file).read())
    }

    @Test
    fun `未知键与坏值忽略`() {
        val file = File(tempDir, "state.txt")
        file.writeText("lastSuccessMs=abc\nunknown=7\nlastAttemptMs=999\n")
        assertEquals(MovieHotwordState(0L, 999L), MovieHotwordStateStore(file).read())
    }
}

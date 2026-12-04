package com.sofatype.ime

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class T80DigitMixedInputTest {

    @Test
    fun `数字键码全表映射digit_0到digit_9`() {
        assertEquals("digit_0", KeyboardLayout.digitIdForKeyCode(7))
        assertEquals("digit_1", KeyboardLayout.digitIdForKeyCode(8))
        assertEquals("digit_2", KeyboardLayout.digitIdForKeyCode(9))
        assertEquals("digit_3", KeyboardLayout.digitIdForKeyCode(10))
        assertEquals("digit_4", KeyboardLayout.digitIdForKeyCode(11))
        assertEquals("digit_5", KeyboardLayout.digitIdForKeyCode(12))
        assertEquals("digit_6", KeyboardLayout.digitIdForKeyCode(13))
        assertEquals("digit_7", KeyboardLayout.digitIdForKeyCode(14))
        assertEquals("digit_8", KeyboardLayout.digitIdForKeyCode(15))
        assertEquals("digit_9", KeyboardLayout.digitIdForKeyCode(16))
    }

    @Test
    fun `数字键码边界外与常见非数字键码返回null`() {
        assertNull(KeyboardLayout.digitIdForKeyCode(6))
        assertNull(KeyboardLayout.digitIdForKeyCode(17))
        assertNull(KeyboardLayout.digitIdForKeyCode(29))
        assertNull(KeyboardLayout.digitIdForKeyCode(62))
        assertNull(KeyboardLayout.digitIdForKeyCode(66))
        assertNull(KeyboardLayout.digitIdForKeyCode(67))
    }

    @Test
    fun `数字键码映射与字母映射互不重叠`() {
        for (keyCode in 0..127) {
            val letter = KeyboardLayout.letterIdForKeyCode(keyCode)
            val digit = KeyboardLayout.digitIdForKeyCode(keyCode)
            assertTrue("keyCode=$keyCode 出现双重映射", letter == null || digit == null)
        }
    }

    @Test
    fun `数字键码映射id全命中数字键模型且输出值与键码一致`() {
        for (keyCode in 7..16) {
            val id = KeyboardLayout.digitIdForKeyCode(keyCode)!!
            val key = KeyboardLayout.keyById[id]
            assertTrue("id=$id 应在键位模型中", key != null)
            assertEquals(
                "id=$id 直出值应等于键码数字（小写态）",
                (keyCode - 7).toString(),
                KeyboardLayout.outputValue(key!!, CaseState.LOWER),
            )
            assertEquals(
                "id=$id 输出不受大小写影响（FR-A9）",
                (keyCode - 7).toString(),
                KeyboardLayout.outputValue(key, CaseState.UPPER),
            )
        }
    }

    @Test
    fun `组合态数字直出前序_组合串原样上屏并复位`() {
        val composer = ChineseComposer { input -> if (input == "ni") listOf("你") else emptyList() }
        composer.appendLetter('n')
        composer.appendLetter('i')
        assertEquals("ni", composer.composition)
        assertEquals("ni", composer.committedText())
        composer.reset()
        assertEquals("", composer.composition)
        assertFalse(composer.hasCandidates)
        composer.appendLetter('x')
        assertEquals("x", composer.composition)
    }

    @Test
    fun `execute直出分支中文组合态先终结再直出且候选栏同步清空`() {
        val body = mainSource("KeyActionExecutor.kt").lines()
            .joinToString("\n") { line -> if ("//" in line) line.substringBefore("//") else line }
            .substringAfter("private fun executeText(key: Key, action: KeyAction.Text)")
            .substringBefore("\n    }")
        val commitIdx = body.indexOf("commitText(KeyboardLayout.outputValue(key, session.caseState))")
        assertTrue("直出分支 commitText 存在", commitIdx >= 0)
        val branchStart = body.lastIndexOf("} else {", commitIdx)
        val finishIdx = body.indexOf("finishComposition()", branchStart)
        val refreshIdx = body.indexOf("refreshCandidatesBar()", finishIdx)
        val commitInBranch = body.indexOf("commitText(", refreshIdx)
        assertTrue(
            "直出分支须先 finishComposition 再 refreshCandidatesBar 再 commitText（终结后候选栏同步清空）",
            finishIdx > branchStart && refreshIdx > finishIdx &&
                commitInBranch > refreshIdx && commitInBranch <= commitIdx,
        )

        val guard = body.substring(branchStart, finishIdx)
        assertTrue("终结判定须含中文模式门控", guard.contains("LanguageMode.CHINESE"))
        assertTrue(
            "终结判定须含组合非空判定（空组合终结为无操作）",
            guard.contains("composer.composition.isNotEmpty()"),
        )
    }

    private fun mainSource(name: String): String =
        File("src/main/java/com/sofatype/ime/$name").readText()

    @Test
    fun `onKeyDown数字键码拦截守卫与T45字母拦截同构`() {
        val h = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h.dispatchDown(KeyEvent.KEYCODE_5, action = KeyEvent.ACTION_DOWN))
        assertFalse("数字键码拦截须消费（return true）", h.trace.contains("superKeyDown"))
        val h2 = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h2.dispatchDown(KeyEvent.KEYCODE_A, action = KeyEvent.ACTION_DOWN))
        assertEquals("字母键码拦截同构（T45）", "a", h2.composer.composition)
        assertFalse(h2.trace.contains("superKeyDown"))
        val h3 = KeyRoutingHarness(inputViewShown = true)
        h3.session.languageMode = LanguageMode.ENGLISH
        assertFalse(h3.dispatchDown(KeyEvent.KEYCODE_5, action = KeyEvent.ACTION_DOWN))
        assertTrue(h3.trace.contains("superKeyDown"))
        val h4 = KeyRoutingHarness(inputViewShown = true)
        h4.session.keyboardMode = KeyboardMode.SYMBOLS
        assertFalse(h4.dispatchDown(KeyEvent.KEYCODE_5, action = KeyEvent.ACTION_DOWN))
        assertTrue(h4.trace.contains("superKeyDown"))
        val h5 = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h5.dispatchDown(KeyEvent.KEYCODE_5, action = KeyEvent.ACTION_DOWN))
        assertTrue(h5.trace.contains("superKeyDown"))
        val h6 = KeyRoutingHarness(inputViewShown = true)
        assertFalse(h6.dispatchDown(KeyEvent.KEYCODE_5, action = KeyEvent.ACTION_DOWN, repeatCount = 1))
        assertTrue(h6.trace.contains("superKeyDown"))
    }

    @Test
    fun `onKeyUp数字键码UP显示态一律消费隐藏态透传`() {
        val h = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h.dispatchUp(KeyEvent.KEYCODE_5))
        assertFalse("数字键码 UP 显示态一律消费（T45 同款守卫）", h.trace.contains("superKeyUp"))

        val h2 = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h2.dispatchUp(KeyEvent.KEYCODE_5))
        assertTrue("数字键码 UP 隐藏态透传", h2.trace.contains("superKeyUp"))

        val h3 = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h3.dispatchUp(KeyEvent.KEYCODE_A))
        assertFalse("字母键码 UP 同款消费（T45 同款守卫）", h3.trace.contains("superKeyUp"))
    }

    @Test
    fun `T48删除分支与空格键码口径零回归`() {
        val h = KeyRoutingHarness(inputViewShown = true)
        h.currentIc = h.fakeInputConnection()
        assertTrue(h.dispatchDown(KeyEvent.KEYCODE_DEL, action = KeyEvent.ACTION_DOWN))
        assertFalse(h.trace.contains("superKeyDown"))
        assertTrue("DEL 分支守卫触发删除路径", h.trace.contains("ic.getSelectedText"))
        val h2 = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h2.dispatchDown(KeyEvent.KEYCODE_DEL, action = KeyEvent.ACTION_DOWN))
        assertTrue(h2.trace.contains("superKeyDown"))
        val h3 = KeyRoutingHarness(inputViewShown = true)
        assertFalse(h3.dispatchUp(KeyEvent.KEYCODE_SPACE))
        assertTrue("空格键码不得被拦截链消费", h3.trace.contains("superKeyUp"))
    }
}

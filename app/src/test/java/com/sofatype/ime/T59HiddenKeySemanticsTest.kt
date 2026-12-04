package com.sofatype.ime

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class T59HiddenKeySemanticsTest {

    private fun mainSource(name: String): String =
        File("src/main/java/com/sofatype/ime/$name").readText()

    private val service: String get() = mainSource("SofatypeImeService.kt")

    @Test
    fun `CONFIRM 分流判定无焦点时落激活控件分支`() {
        assertFalse(SettingsKeyRouter.confirmActivatesIme(null))
    }

    @Test
    fun `BACK 隐藏态透传宿主且远程分支先于隐藏态判定`() {
        val h = KeyRoutingHarness(inputViewShown = false, remoteRunning = true, pairedSessionActive = false)
        assertTrue(h.dispatchDown(KeyEvent.KEYCODE_BACK))
        assertFalse("远程退出分支不得透传宿主", h.trace.contains("superKeyDown"))
        assertFalse("远程退出分支不得收起输入窗", h.trace.contains("requestHideSelf"))
        val h2 = KeyRoutingHarness(inputViewShown = true, remoteRunning = true, pairedSessionActive = true)
        assertTrue(h2.dispatchDown(KeyEvent.KEYCODE_BACK))
        assertTrue("保活隐藏须 requestHideSelf", h2.trace.contains("requestHideSelf"))
        assertTrue("保活隐藏须抑制退出键聚焦", h2.session.remoteExitFocusSuppressed)
        val h3 = KeyRoutingHarness(inputViewShown = false, remoteRunning = true, pairedSessionActive = true)
        assertFalse(h3.dispatchDown(KeyEvent.KEYCODE_BACK))
        assertTrue("配对会话隐藏态 BACK 须透传宿主", h3.trace.contains("superKeyDown"))
        assertFalse(h3.trace.contains("requestHideSelf"))
        val h4 = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h4.dispatchDown(KeyEvent.KEYCODE_BACK))
        assertTrue("隐藏态 BACK 须透传宿主", h4.trace.contains("superKeyDown"))
        assertFalse(h4.trace.contains("requestHideSelf"))
        val h5 = KeyRoutingHarness(inputViewShown = true)
        h5.currentIc = h5.fakeInputConnection()
        h5.composer.appendLetter('n')
        assertTrue(h5.dispatchDown(KeyEvent.KEYCODE_BACK))
        val finishIdx = h5.trace.indexOf("ic.finishComposingText")
        val hideIdx = h5.trace.indexOf("requestHideSelf")
        assertTrue("显示态 BACK 收起前须 finishComposition（拍板增量）", finishIdx >= 0 && hideIdx > finishIdx)
    }

    @Test
    fun `方向键隐藏态透传宿主`() {
        val h = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h.dispatchDown(KeyEvent.KEYCODE_DPAD_LEFT))
        assertTrue("隐藏态方向键须透传宿主", h.trace.contains("superKeyDown"))

        val h2 = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h2.dispatchDown(KeyEvent.KEYCODE_DPAD_LEFT))
        assertFalse("显示态方向键须消费（不透传）", h2.trace.contains("superKeyDown"))
        val h3 = KeyRoutingHarness(inputViewShown = true)
        assertFalse(h3.dispatchUp(KeyEvent.KEYCODE_DPAD_LEFT))
        assertTrue("onKeyUp 不得新增方向键消费", h3.trace.contains("superKeyUp"))
    }

    @Test
    fun `确认键隐藏态消费并唤起键盘`() {
        val h = KeyRoutingHarness(inputViewShown = false, wakeSessionActive = true)
        assertTrue(h.dispatchDown(KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue("隐藏态会话活跃须 requestShowSelf 唤起", h.trace.contains("requestShowSelf"))
        assertFalse("唤起分支不得透传宿主", h.trace.contains("superKeyDown"))
        val h3 = KeyRoutingHarness(inputViewShown = true)
        h3.showGuard.onWindowShown(0L)
        assertTrue(h3.dispatchDown(KeyEvent.KEYCODE_DPAD_CENTER, action = KeyEvent.ACTION_DOWN))
        assertTrue("T38 唤起抑制窗内须吞键", !h3.deleteRepeatController.hasPendingJob())
        val h4 = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h4.dispatchDown(KeyEvent.KEYCODE_DPAD_CENTER, action = KeyEvent.ACTION_DOWN))
        assertFalse(h4.trace.contains("superKeyDown"))
    }

    @Test
    fun `会话活跃判定为双框架信号`() {
        val gateIdx = service.indexOf("confirmWakeSessionActive = {")
        assertTrue("confirmWakeSessionActive 判定接线存在", gateIdx >= 0)
        val body = service.substring(gateIdx, service.indexOf("},", gateIdx) + 2)
        assertTrue(
            "判定须含会话级信号 getCurrentInputStarted",
            body.contains("getCurrentInputStarted()"),
        )
        assertTrue(
            "判定须含真实编辑器信号（EditorInfo.TYPE_NULL）",
            body.contains("EditorInfo.TYPE_NULL"),
        )
        assertTrue(
            "判定须读取 currentInputEditorInfo",
            body.contains("currentInputEditorInfo"),
        )
    }

    @Test
    fun `确认键隐藏态无会话透传宿主且先于唤起分支`() {
        val h = KeyRoutingHarness(inputViewShown = false, wakeSessionActive = false)
        assertFalse(h.dispatchDown(KeyEvent.KEYCODE_ENTER))
        assertTrue("无会话须 trace 留痕 + 透传宿主", h.trace.contains("superKeyDown"))
        assertFalse("无会话不得触碰唤起链", h.trace.contains("requestShowSelf"))

        val h2 = KeyRoutingHarness(inputViewShown = false, wakeSessionActive = true)
        assertTrue(h2.dispatchDown(KeyEvent.KEYCODE_ENTER))
        assertTrue("会话活跃才走唤起（T88）", h2.trace.contains("requestShowSelf"))
        assertFalse(h2.trace.contains("superKeyDown"))
    }

    @Test
    fun `确认键无会话UP对称透传宿主`() {
        val h = KeyRoutingHarness(inputViewShown = false, wakeSessionActive = false)
        assertFalse(h.dispatchUp(KeyEvent.KEYCODE_DPAD_CENTER))
        assertTrue("onKeyUp 确认键无会话 UP 对称透传宿主（T88）", h.trace.contains("superKeyUp"))

        val h2 = KeyRoutingHarness(inputViewShown = true, wakeSessionActive = true)
        assertTrue(h2.dispatchUp(KeyEvent.KEYCODE_DPAD_CENTER))
        assertFalse("显示态 UP 消费（防宿主二次响应）", h2.trace.contains("superKeyUp"))
    }

    @Test
    fun `打字键码隐藏态透传（T45 与 T48 分支保留显示态门控）`() {
        val h = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h.dispatchDown(KeyEvent.KEYCODE_DEL))
        assertTrue("DEL 隐藏态透传宿主（拍板 4 固化现状）", h.trace.contains("superKeyDown"))
        val h2 = KeyRoutingHarness(inputViewShown = true)
        h2.currentIc = h2.fakeInputConnection()
        assertTrue(h2.dispatchDown(KeyEvent.KEYCODE_DEL, action = KeyEvent.ACTION_DOWN))
        assertFalse("DEL 显示态消费", h2.trace.contains("superKeyDown"))
        assertTrue("DEL 显示态须触发删除路径", h2.trace.contains("ic.getSelectedText"))
        val h3 = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h3.dispatchDown(KeyEvent.KEYCODE_A))
        assertTrue("字母键码隐藏态透传宿主", h3.trace.contains("superKeyDown"))
        val h4 = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h4.dispatchDown(KeyEvent.KEYCODE_A, action = KeyEvent.ACTION_DOWN))
        assertFalse(h4.trace.contains("superKeyDown"))
        assertEquals("字母键码显示态须进入组合态", "a", h4.composer.composition)
    }

    @Test
    fun `字母键码UP隐藏态透传对称`() {
        val h = KeyRoutingHarness(inputViewShown = false)
        assertFalse(h.dispatchUp(KeyEvent.KEYCODE_A))
        assertTrue("字母键码 UP 隐藏态透传对称（拍板 4）", h.trace.contains("superKeyUp"))

        val h2 = KeyRoutingHarness(inputViewShown = true)
        assertTrue(h2.dispatchUp(KeyEvent.KEYCODE_A))
        assertFalse("字母键码 UP 显示态消费（防孤儿 UP 双写）", h2.trace.contains("superKeyUp"))
    }

    @Test
    fun `下屏收起统一组合态落定`() {
        val body = mainSource("KeyActionExecutor.kt")
            .substringAfter("fun execute(key: Key)")
            .substringBefore("\n    }")
        val hideSelfIdx = body.indexOf("KeyAction.HideSelf, KeyAction.Done -> {")
        assertTrue("[下屏] / [完成] 合并收起分支存在", hideSelfIdx >= 0)
        val finishIdx = body.indexOf("finishComposition()", hideSelfIdx)
        val hideIdx = body.indexOf("hideAfterDispatch()", hideSelfIdx)
        assertTrue(
            "[下屏] 收起前须 finishComposition（拍板 6：与 [完成] 收起一致）",
            finishIdx > hideSelfIdx && hideIdx > finishIdx,
        )
    }

    @Test
    fun `T38两窗与T53候选口径接线零改动`() {
        assertTrue(
            "T38 收起抑制窗（shouldVetoShowRequest）接线保留",
            service.contains("showGuard.shouldVetoShowRequest("),
        )
        assertTrue(
            "T38 迟到显示兜底（shouldRehideOnShown）接线保留",
            service.contains("showGuard.shouldRehideOnShown("),
        )
        assertTrue(
            "T38 收起开窗（onHideRequested）接线保留",
            mainSource("HideDispatchController.kt").contains("showGuard.onHideRequested("),
        )
        val focusHandler = mainSource("FocusMoveHandler.kt")
        assertTrue(
            "显示态格网导航（handleKeyboardDirection）保留（FR-A11 零改动）",
            focusHandler.contains("fun handleKeyboardDirection(currentId: String, direction: FocusDirection)"),
        )
        val occupancy = File("src/test/java/com/sofatype/ime/CandidatesBarOccupancyTest.kt").readText()
        assertTrue("T53 候选口径守卫测试文件存在（本测试不改动其锁定面）", occupancy.contains("决策 42"))
    }

    @Test
    fun `宿主侧CONFIRM按焦点类型分流`() {
        val router = mainSource("SettingsKeyRouter.kt")
        assertTrue(
            "SettingsKeyRouter 须定义 confirmActivatesIme 纯决策（拍板 5）",
            router.contains("fun confirmActivatesIme(focused: View?): Boolean"),
        )
        assertTrue(
            "分流判定须以 EditText 类型为准（可输入控件 = 唤起输入法）",
            router.contains("EditText"),
        )
        val activity = mainSource("SettingsActivity.kt")
        assertTrue(
            "SettingsActivity CONFIRM 分支须调用 confirmActivatesIme 分流",
            activity.contains("SettingsKeyRouter.confirmActivatesIme(focused)"),
        )
        assertTrue(
            "可输入控件分支须 showSoftInput 唤起键盘（拍板 5）",
            activity.contains("showSoftInput("),
        )
        assertTrue(
            "其余控件分支保留 performClick（T54 既有口径）",
            activity.contains("performClick()"),
        )
    }
}

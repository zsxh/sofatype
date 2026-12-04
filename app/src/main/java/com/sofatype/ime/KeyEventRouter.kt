package com.sofatype.ime

import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import com.sofatype.ime.remote.RemoteBackPolicy
import com.sofatype.ime.remote.RemoteReentryFocusPolicy

fun Int.isImeConfirmKey(): Boolean = this == KeyEvent.KEYCODE_DPAD_CENTER ||
    this == KeyEvent.KEYCODE_ENTER ||
    this == KeyEvent.KEYCODE_NUMPAD_ENTER

// NOTE: 键事件的纯数据投影（action + repeatCount），供路由分流；字段语义同 KeyEvent 同名属性。
data class KeyEventInfo(val action: Int, val repeatCount: Int)

// NOTE: 路由主链依赖包（会话 / 删除连发 / 焦点导航 / 键动作执行）。
data class KeyRoutingChain(
    val inputSessionController: InputSessionController,
    val deleteRepeatController: DeleteRepeatController,
    val focusMoveHandler: FocusMoveHandler,
    val keyActionExecutor: KeyActionExecutor,
)

// NOTE: 远程模式门控依赖包（远程控制器 / 运行态与配对态查询 / 保活重入焦点策略）。
data class KeyRoutingRemoteGate(
    val remoteModeController: RemoteModeController,
    val remoteRunning: () -> Boolean,
    val pairedSessionActive: () -> Boolean,
    val remoteReentryFocusPolicy: RemoteReentryFocusPolicy,
)

// NOTE: 窗口与会话守卫依赖包（显示守卫 / 输入窗显隐 / 确认键唤起会话判定）。
data class KeyRoutingGuards(
    val showGuard: ImeShowGuard,
    val isInputViewShown: () -> Boolean,
    val confirmWakeSessionActive: () -> Boolean,
)

// NOTE: 窗口操作依赖包（收起 / 唤起 / 本地显示窗口）。
data class KeyRoutingWindowOps(
    val requestHideSelf: () -> Unit,
    val requestShowSelf: () -> Unit,
    val showWindow: (Boolean) -> Unit,
)

// NOTE: 键事件路由（BACK / 方向键 / 确认键 / DEL / 字母数字键码分流 + UP 对称）；自 SofatypeImeService 平移，
// 分流优先级与守卫顺序逐行等价；宿主透传经调用现场回调接线回服务。
class KeyEventRouter(
    private val session: KeyboardSession,
    private val chain: KeyRoutingChain,
    private val remoteGate: KeyRoutingRemoteGate,
    private val guards: KeyRoutingGuards,
    private val windowOps: KeyRoutingWindowOps,
) {

    private val dpadDirections = mapOf(
        KeyEvent.KEYCODE_DPAD_LEFT to FocusDirection.LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT to FocusDirection.RIGHT,
        KeyEvent.KEYCODE_DPAD_UP to FocusDirection.UP,
        KeyEvent.KEYCODE_DPAD_DOWN to FocusDirection.DOWN,
    )

    @Suppress("ReturnCount")
    fun dispatchKeyDown(keyCode: Int, ev: KeyEventInfo, superFallback: () -> Boolean): Boolean {
        ImeTrace.d("onKeyDown keyCode=$keyCode action=${ev.action} focus=${session.keyboardView?.findFocus()?.tag}")

        if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) {
            chain.deleteRepeatController.cancelDeleteRepeat()
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) return handleBackKey(superFallback)
        val direction = dpadDirections[keyCode]
        if (direction != null) return handleDirectionKey(direction, ev, superFallback)
        if (keyCode.isImeConfirmKey()) return handleConfirmKey(keyCode, ev, superFallback)
        if (keyCode == KeyEvent.KEYCODE_DEL) return handleDeleteKey(ev, superFallback)
        return handleTypingKeys(keyCode, ev, superFallback)
    }

    private fun handleBackKey(superFallback: () -> Boolean): Boolean {
        if (remoteGate.remoteRunning()) {
            when (
                RemoteBackPolicy.resolve(
                    serviceRunning = true,
                    pairedSessionActive = remoteGate.pairedSessionActive(),
                    inputViewShown = guards.isInputViewShown(),
                )
            ) {
                RemoteBackPolicy.Action.EXIT_REMOTE -> {
                    ImeTrace.d("remote exit via BACK")
                    remoteGate.remoteModeController.exitRemoteMode()
                    return true
                }
                RemoteBackPolicy.Action.HIDE_KEEP_ALIVE -> {
                    ImeTrace.d("remote keep-alive hide via BACK")
                    remoteGate.remoteReentryFocusPolicy.onKeepAliveHide()

                    remoteGate.remoteModeController.suppressRemoteExitFocusability()
                    windowOps.requestHideSelf()
                    return true
                }
                RemoteBackPolicy.Action.KEYBOARD_DEFAULT -> Unit
            }
        }

        if (!guards.isInputViewShown()) {
            return superFallback()
        }
        chain.inputSessionController.finishComposition()
        windowOps.requestHideSelf()
        return true
    }

    private fun handleDirectionKey(
        direction: FocusDirection,
        ev: KeyEventInfo,
        superFallback: () -> Boolean,
    ): Boolean {
        if (!guards.isInputViewShown()) {
            return superFallback()
        }
        if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) {
            val currentId = session.keyboardView?.findFocus()?.tag as? String
            if (currentId != null) {
                val focusHandler = chain.focusMoveHandler
                when {
                    currentId == GuideCard.BUTTON_TAG -> focusHandler.handleGuideButtonDirection(direction)
                    currentId.isCandidateId() -> focusHandler.handleCandidateRowDirection(currentId, direction)
                    else -> focusHandler.handleKeyboardDirection(currentId, direction)
                }
            } else if (remoteGate.remoteRunning()) {
                remoteGate.remoteModeController.restoreRemoteExitFocusability()
                ImeTrace.d("focus null $direction -> remote_exit（保活重显无焦点态导航）")
                remoteGate.remoteModeController.remoteExitButton?.requestFocus(View.FOCUS_DOWN)
            }
        }
        return true
    }

    private fun handleConfirmKey(
        keyCode: Int,
        ev: KeyEventInfo,
        superFallback: () -> Boolean,
    ): Boolean {
        if (!guards.isInputViewShown() && !guards.confirmWakeSessionActive()) {
            ImeTrace.d("onKeyDown keyCode=$keyCode 确认键隐藏态无输入会话 -> 透传宿主")
            return superFallback()
        }
        if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) {
            if (!guards.isInputViewShown()) {
                remoteGate.remoteModeController.restoreRemoteExitFocusability()
                remoteGate.remoteReentryFocusPolicy.onExplicitWake()
                ImeTrace.d("onKeyDown keyCode=$keyCode swallowed（输入窗隐藏态）-> requestShowSelf")

                HiddenConfirmWake(
                    requestShowSelf = windowOps.requestShowSelf,
                    vetoed = { guards.showGuard.shouldVetoShowRequest(SystemClock.uptimeMillis()) },
                    showWindow = { windowOps.showWindow(true) },
                    trace = { ImeTrace.d(it) },
                ).wake()
                return true
            }

            if (guards.showGuard.shouldSwallowConfirmKey(SystemClock.uptimeMillis())) {
                ImeTrace.d("onKeyDown keyCode=$keyCode swallowed（唤起转发副本抑制）")
                return true
            }
            session.keyboardView?.findFocus()?.performClick()

            chain.deleteRepeatController.armDeleteRepeatForFocusedKey()
        }
        return true
    }

    @Suppress("ComplexCondition")
    private fun handleDeleteKey(ev: KeyEventInfo, superFallback: () -> Boolean): Boolean {
        if (ev.action == KeyEvent.ACTION_DOWN &&
            session.keyboardMode == KeyboardMode.LETTERS &&
            session.languageMode == LanguageMode.CHINESE &&
            !remoteGate.remoteRunning() &&
            guards.isInputViewShown()
        ) {
            chain.inputSessionController.performDelete()
            return true
        }
        return superFallback()
    }

    @Suppress("ComplexCondition")
    private fun handleTypingKeys(keyCode: Int, ev: KeyEventInfo, superFallback: () -> Boolean): Boolean {
        if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0 &&
            session.keyboardMode == KeyboardMode.LETTERS &&
            session.languageMode == LanguageMode.CHINESE &&
            !remoteGate.remoteRunning() &&
            guards.isInputViewShown()
        ) {
            val letterKey = KeyboardLayout.letterIdForKeyCode(keyCode)?.let { KeyboardLayout.keyById[it] }
            if (letterKey != null) {
                chain.keyActionExecutor.execute(letterKey)
                return true
            }

            val digitKey = KeyboardLayout.digitIdForKeyCode(keyCode)?.let { KeyboardLayout.keyById[it] }
            if (digitKey != null) {
                chain.keyActionExecutor.execute(digitKey)
                return true
            }
        }
        return superFallback()
    }

    @Suppress("ReturnCount")
    fun onKeyUp(keyCode: Int, eventPresent: Boolean, superFallback: () -> Boolean): Boolean {
        if (eventPresent && keyCode.isImeConfirmKey()) {
            if (!guards.isInputViewShown() && !guards.confirmWakeSessionActive()) {
                ImeTrace.d("onKeyUp keyCode=$keyCode 确认键隐藏态无输入会话 -> 透传宿主（UP 对称）")
                return superFallback()
            }
            if (chain.deleteRepeatController.hasPendingJob()) {
                ImeTrace.d("onKeyUp keyCode=$keyCode（连删解除）")
                chain.deleteRepeatController.cancelDeleteRepeat()
            }
            return true
        }
        if (eventPresent && KeyboardLayout.letterIdForKeyCode(keyCode) != null && guards.isInputViewShown()) {
            return true
        }
        if (eventPresent && KeyboardLayout.digitIdForKeyCode(keyCode) != null && guards.isInputViewShown()) {
            return true
        }
        return superFallback()
    }
}

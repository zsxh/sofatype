package com.sofatype.ime

import android.os.SystemClock

// NOTE: 下屏收起时序（守卫登记 + 延迟收起）；自 SofatypeImeService 平移，时序逐行等价。
class HideDispatchController(
    private val showGuard: ImeShowGuard,
    private val session: KeyboardSession,
    private val hideDelayMs: Long,
    private val requestHideSelf: () -> Unit,
) {

    fun hideAfterKeyDispatch() {
        showGuard.onHideRequested(SystemClock.uptimeMillis())
        session.keyboardView?.postDelayed({ requestHideSelf() }, hideDelayMs)
    }
}

package com.sofatype.ime

import com.sofatype.ime.debug.DebugLogStore
import timber.log.Timber

// NOTE: 输入法主链统一 trace 出口；开关判定逻辑自 SofatypeImeService.trace 平移，语义不变。
object ImeTrace {

    private const val TRACE_TAG = "ImeKeyTrace"

    fun d(message: String) {
        if (BuildConfig.DEBUG || DebugLogStore.isEnabled) Timber.tag(TRACE_TAG).d(message)
    }

    fun w(message: String) {
        Timber.tag(TRACE_TAG).w(message)
    }
}

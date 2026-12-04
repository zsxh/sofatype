package com.sofatype.ime

import android.view.View
import com.sofatype.ime.remote.RemoteReentryFocusPolicy

enum class KeyboardMode { LETTERS, SYMBOLS }

// NOTE: 键盘会话共享可变状态容器；字段自 SofatypeImeService 平移，初值即默认输入态（中文 + 小写 + 字母板）。
class KeyboardSession {

    var caseState = CaseState.LOWER

    var languageMode = LanguageMode.CHINESE

    var keyboardMode = KeyboardMode.LETTERS

    var symbolsWidth = SymbolsWidth.HALF_WIDTH

    var symbolsWindowOffset = 0

    var navigator = FocusNavigator(
        KeyboardLayout.rows(LanguageMode.CHINESE),
        initialCell = KeyboardLayout.initialCell,
    )

    var keyboardView: View? = null

    val keyViews = mutableMapOf<String, View>()

    val overlayViews = mutableListOf<View>()

    val candidateViews = mutableListOf<View>()

    var candPage = 0

    var candPages: List<IntRange> = emptyList()

    fun resetCandidatePageState() {
        candPage = 0
        candPages = emptyList()
    }

    var candidateReturnKey: String? = null

    var guideReturnKey: String? = null

    var guideButtonView: View? = null

    var remoteExitFocusSuppressed = false

    val remoteReentryFocusPolicy = RemoteReentryFocusPolicy()

    var windowShown = false

    var candidateLoadStartMs = -1L

    var lastRenderedMode: RemoteMode? = null
}

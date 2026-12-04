package com.sofatype.ime

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.sofatype.ime.remote.RemoteInputServerManager

// NOTE: 远程面板视图引用包（渲染器 / 控制器 / 收起回调），供装配与空闲过期收起使用。
data class AssemblyViews(
    val remoteModeRenderer: RemoteModeRenderer,
    val remoteModeController: RemoteModeController,
    val requestHideSelf: () -> Unit,
)

// NOTE: 键盘视图装配协调（输入视图创建 + 键区重建入口）；自 SofatypeImeService 平移，
// 装配顺序（状态复位 → 视图赋值 → 退出键初始化 → 键区重建 → 远程渲染 → 回调接线）逐行等价。
class KeyboardViewAssembler(
    private val context: Context,
    private val session: KeyboardSession,
    private val composer: ChineseComposer,
    private val gridBinder: KeyboardGridBinder,
    private val candidatesBarController: CandidatesBarController,
    private val views: AssemblyViews,
) {

    companion object {

        const val REMOTE_EXIT_TAG = "remote_exit"
    }

    @Suppress("InflateParams")
    fun createInputView(): View {
        session.keyViews.clear()
        session.overlayViews.clear()
        session.candidateViews.clear()
        session.candidateReturnKey = null

        session.keyboardMode = KeyboardMode.LETTERS
        session.symbolsWidth = SymbolsWidth.HALF_WIDTH
        session.symbolsWindowOffset = 0
        composer.reset()
        session.navigator = FocusNavigator(
            KeyboardLayout.rows(session.languageMode),
            initialCell = KeyboardLayout.initialCell,
        )

        session.candPage = 0
        session.candPages = emptyList()
        val root = LayoutInflater.from(context).inflate(R.layout.ime_keyboard, null) as ViewGroup
        session.keyboardView = root
        candidatesBarController.candidatesBar = root.findViewById(R.id.candidates_bar)
        views.remoteModeRenderer.keyArea = root.findViewById(R.id.key_area)
        views.remoteModeRenderer.sideCard = root.findViewById(R.id.side_card)
        views.remoteModeRenderer.remoteModeArea = root.findViewById(R.id.remote_mode_area)
        views.remoteModeRenderer.remoteStatusDot = root.findViewById(R.id.remote_status_dot)
        views.remoteModeRenderer.remoteStatusText = root.findViewById(R.id.remote_status_text)
        views.remoteModeRenderer.remoteStatusFrom = root.findViewById(R.id.remote_status_from)
        views.remoteModeRenderer.remoteStatusPill = root.findViewById(R.id.remote_status_pill)
        views.remoteModeController.remoteExitButton = root.findViewById(R.id.remote_exit_button)
        views.remoteModeRenderer.remoteBottomHint = root.findViewById(R.id.remote_bottom_hint)
        views.remoteModeController.remoteTextScroll = root.findViewById(R.id.remote_text_scroll)
        views.remoteModeController.remoteTextView = root.findViewById(R.id.remote_text)

        views.remoteModeController.remoteExitButton?.apply {
            tag = REMOTE_EXIT_TAG
            text = RemoteUiText.EXIT_BUTTON_LABEL
            contentDescription = RemoteUiText.EXIT_BUTTON_DESCRIPTION
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { views.remoteModeController.exitRemoteMode() }
        }

        views.remoteModeRenderer.remoteBottomHint?.text = RemoteUiText.REMOTE_BOTTOM_HINT
        rebuildKeys(root, requestInitialFocus = false)

        views.remoteModeRenderer.renderRemoteUi()

        RemoteInputServerManager.onPairingStateChanged = { views.remoteModeRenderer.renderRemoteUi() }

        views.remoteModeController.renderRemoteText(RemoteInputServerManager.remoteTextSnapshot())
        RemoteInputServerManager.onRemoteTextChanged = { views.remoteModeController.renderRemoteText(it) }

        RemoteInputServerManager.onCommitRequested = { text -> views.remoteModeController.commitRemoteText(text) }

        RemoteInputServerManager.onRemoteIdleExpired = {
            ImeTrace.d("remote idle expired -> hide keyboard")
            views.requestHideSelf()
        }
        return root
    }

    fun rebuildKeys(root: View, requestInitialFocus: Boolean) {
        session.navigator = when (session.keyboardMode) {
            KeyboardMode.LETTERS -> FocusNavigator(
                KeyboardLayout.rows(session.languageMode),
                initialCell = KeyboardLayout.initialCell,
            )
            KeyboardMode.SYMBOLS -> FocusNavigator(
                SymbolsLayout.rows(session.symbolsWidth, session.symbolsWindowOffset),
                SymbolsLayout.overlayCells(),
                SymbolsLayout.initialCell,
            )
        }
        val rows = when (session.keyboardMode) {
            KeyboardMode.LETTERS -> KeyboardLayout.rows(session.languageMode)
            KeyboardMode.SYMBOLS -> SymbolsLayout.rows(session.symbolsWidth, session.symbolsWindowOffset)
        }
        gridBinder.bindRows(root, rows)
        gridBinder.bindOverlayKeys(root)

        root.invalidate()

        candidatesBarController.refreshCandidatesBar()
        if (requestInitialFocus) {
            session.keyboardView?.post {
                session.keyViews[session.navigator.initialKey()]?.requestFocus()
            }
        }
    }

    fun rebuildOnModeChange() {
        rebuildKeys(requireNotNull(session.keyboardView), requestInitialFocus = false)
    }
}

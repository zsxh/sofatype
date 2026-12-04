package com.sofatype.ime

import android.view.View

// NOTE: 键动作执行回调包（键区重建 / 收起时序），接线回服务装配层。
data class ExecutionHooks(
    val rebuildKeys: () -> Unit,
    val hideAfterDispatch: () -> Unit,
)

// NOTE: 键动作执行中枢；自 SofatypeImeService 平移，动作分派与分支内顺序逐行等价。
class KeyActionExecutor(
    private val session: KeyboardSession,
    private val composer: ChineseComposer,
    private val inputSessionController: InputSessionController,
    private val candidatesBarController: CandidatesBarController,
    private val faceRenderer: KeyFaceRenderer,
    private val hooks: ExecutionHooks,
) {

    fun execute(key: Key) {
        when (val action = key.action) {
            KeyAction.HideSelf, KeyAction.Done -> {
                inputSessionController.finishComposition()
                hooks.hideAfterDispatch()
            }

            is KeyAction.Text -> executeText(key, action)

            KeyAction.Space -> executeSpace()

            KeyAction.Delete -> inputSessionController.performDelete()

            KeyAction.CursorLeft -> inputSessionController.moveCursor(-1)
            KeyAction.CursorRight -> inputSessionController.moveCursor(1)

            KeyAction.Segment -> executeSegment()

            KeyAction.ToggleCase -> executeToggleCase()

            KeyAction.OpenSymbols -> switchKeyboardMode(KeyboardMode.SYMBOLS)
            KeyAction.BackToLetters -> switchKeyboardMode(KeyboardMode.LETTERS)
            KeyAction.ToggleWidth -> executeToggleWidth()

            KeyAction.ToggleLanguage -> executeToggleLanguage()
        }
    }

    private fun executeText(key: Key, action: KeyAction.Text) {
        if (session.keyboardMode == KeyboardMode.SYMBOLS) {
            inputSessionController.commitText(action.value)
        } else if (session.languageMode == LanguageMode.CHINESE &&
            key.id in KeyboardLayout.letterKeyIds
        ) {
            composer.appendLetter(action.value.first())
            inputSessionController.updateComposingText()
            candidatesBarController.refreshCandidatesBar()
        } else {
            if (session.languageMode == LanguageMode.CHINESE && composer.composition.isNotEmpty()) {
                inputSessionController.finishComposition()
                candidatesBarController.refreshCandidatesBar()
            }
            inputSessionController.commitText(KeyboardLayout.outputValue(key, session.caseState))
        }
    }

    private fun executeSpace() {
        val pageFirst = session.candPages.getOrNull(session.candPage)?.first
        val pageFirstCandidate = pageFirst?.let { composer.candidates.getOrNull(it) }
        if (session.languageMode == LanguageMode.CHINESE && composer.hasCandidates && pageFirstCandidate != null) {
            inputSessionController.selectCandidate(pageFirstCandidate)
        } else if (session.languageMode == LanguageMode.CHINESE && composer.composition.isNotEmpty()) {
            inputSessionController.finishComposition()
            inputSessionController.commitText(" ")
            candidatesBarController.refreshCandidatesBar()
        } else {
            inputSessionController.commitText(" ")
        }
    }

    private fun executeSegment() {
        if (composer.composition.isNotEmpty()) {
            composer.appendSegment()
            inputSessionController.updateComposingText()
            candidatesBarController.refreshCandidatesBar()
        } else {
            ImeTrace.d("segment ignored（无组合态）")
        }
    }

    private fun executeToggleCase() {
        session.caseState = if (session.caseState == CaseState.UPPER) CaseState.LOWER else CaseState.UPPER
        ImeTrace.d("case -> ${session.caseState}")
        faceRenderer.applyCaseState()
    }

    private fun executeToggleWidth() {
        session.symbolsWidth =
            if (session.symbolsWidth == SymbolsWidth.FULL_WIDTH) {
                SymbolsWidth.HALF_WIDTH
            } else {
                SymbolsWidth.FULL_WIDTH
            }
        ImeTrace.d("symbolsWidth -> ${session.symbolsWidth}")

        hooks.rebuildKeys()

        session.keyViews[SymbolsLayout.TOGGLE_WIDTH_ID]?.requestFocus(View.FOCUS_DOWN)
    }

    private fun executeToggleLanguage() {
        inputSessionController.cancelComposition()
        session.languageMode =
            if (session.languageMode == LanguageMode.CHINESE) LanguageMode.ENGLISH else LanguageMode.CHINESE
        if (session.languageMode == LanguageMode.ENGLISH) session.caseState = CaseState.LOWER
        ImeTrace.d("language -> ${session.languageMode} case -> ${session.caseState}")
        hooks.rebuildKeys()

        session.keyViews["lang"]?.requestFocus(View.FOCUS_DOWN)
    }

    fun switchKeyboardMode(mode: KeyboardMode) {
        inputSessionController.finishComposition()
        session.keyboardMode = mode
        if (mode == KeyboardMode.SYMBOLS) {
            session.symbolsWidth = when (session.languageMode) {
                LanguageMode.CHINESE -> SymbolsWidth.FULL_WIDTH
                LanguageMode.ENGLISH -> SymbolsWidth.HALF_WIDTH
            }
            session.symbolsWindowOffset = 0
        }
        ImeTrace.d("keyboardMode -> $mode symbolsWidth -> ${session.symbolsWidth}")
        hooks.rebuildKeys()
        val focusTargetId = when (mode) {
            KeyboardMode.SYMBOLS -> SymbolsLayout.BACK_ID
            KeyboardMode.LETTERS -> KeyboardLayout.SYMBOLS_ENTRY_KEY_ID
        }
        ImeTrace.d("switch keyboard focus -> $focusTargetId")
        session.keyboardView?.post { session.keyViews[focusTargetId]?.requestFocus(View.FOCUS_DOWN) }
    }
}

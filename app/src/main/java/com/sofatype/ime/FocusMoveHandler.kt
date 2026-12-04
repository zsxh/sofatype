package com.sofatype.ime

import android.view.View

// NOTE: 焦点导航处理（格网 / 候选行 / 引导卡 / 符号板窗口步进）；自 SofatypeImeService 平移，
// 导航落点与 trace 逐行等价；键区重建经回调接线回服务装配层。
class FocusMoveHandler(
    private val session: KeyboardSession,
    private val candidatesBarController: CandidatesBarController,
    private val rebuildKeys: () -> Unit,
) {

    fun handleKeyboardDirection(currentId: String, direction: FocusDirection) {
        val onTopRow = session.navigator.positionsOf(currentId).any { it.first == 1 }
        if (direction == FocusDirection.UP && onTopRow && session.candidateViews.isNotEmpty()) {
            session.candidateReturnKey = currentId
            ImeTrace.d("focus $currentId UP -> cand_0（进入候选行）")
            session.candidateViews[0].requestFocus(View.FOCUS_DOWN)
            return
        }

        if (session.keyboardMode == KeyboardMode.SYMBOLS) {
            val anchor = session.navigator.positionsOf(currentId).minByOrNull { it.first }
            val newOffset = anchor?.let {
                SymbolsLayout.windowStep(it.first, direction, session.symbolsWindowOffset)
            }
            if (anchor != null && newOffset != null) {
                stepSymbolsWindow(newOffset, anchor)
                return
            }
        }
        val nextId = session.navigator.next(currentId, direction)
        if (nextId == null && direction == FocusDirection.RIGHT && canEnterGuideButton(currentId)) {
            session.guideReturnKey = currentId
            ImeTrace.d("focus $currentId RIGHT -> ${GuideCard.BUTTON_TAG}（进入引导卡主按钮）")
            session.guideButtonView?.requestFocus(View.FOCUS_DOWN)
            return
        }
        ImeTrace.d("focus $currentId $direction -> $nextId")
        val target = nextId?.let { session.keyViews[it] }
        if (target != null) target.requestFocus(View.FOCUS_DOWN)
    }

    private fun canEnterGuideButton(currentId: String): Boolean =
        session.guideButtonView != null &&
            session.navigator.positionsOf(currentId).any { it.second == FocusNavigator.GRID_COLS }

    private fun stepSymbolsWindow(newOffset: Int, anchor: Pair<Int, Int>) {
        val previousOffset = session.symbolsWindowOffset
        session.symbolsWindowOffset = newOffset
        ImeTrace.d(
            "symbols window $previousOffset -> $newOffset" +
                "（${if (newOffset > previousOffset) "DOWN" else "UP"} 步进）",
        )
        rebuildKeys()
        val targetId = session.navigator.keyAt(anchor.first, anchor.second) ?: session.navigator.initialKey()
        ImeTrace.d("focus step -> $targetId（屏上位置 (${anchor.first}, ${anchor.second}) 不动）")
        session.keyViews[targetId]?.requestFocus(View.FOCUS_DOWN)
    }

    fun handleGuideButtonDirection(direction: FocusDirection) {
        if (direction != FocusDirection.LEFT) return
        val targetId = session.guideReturnKey?.takeIf { session.keyViews.containsKey(it) }
            ?: session.navigator.initialKey()
        ImeTrace.d("focus ${GuideCard.BUTTON_TAG} LEFT -> $targetId（回键盘）")
        session.keyViews[targetId]?.requestFocus(View.FOCUS_DOWN)
    }

    fun handleCandidateRowDirection(currentId: String, direction: FocusDirection) {
        val index = currentId.candidateIndex() ?: return
        when (val move = CandidatePager.move(index, direction, session.candPages)) {
            is CandidatePagerMove.To -> {
                ImeTrace.d("focus $currentId $direction -> cand_${move.index}")
                focusCandidateChip(move.index)
            }
            is CandidatePagerMove.Flip -> {
                val landing = if (direction == FocusDirection.LEFT) "页尾" else "页首"
                ImeTrace.d("focus $currentId $direction -> page ${move.page}（翻页，落$landing cand_${move.index}）")
                flipCandidatePage(move.page, move.index)
            }
            CandidatePagerMove.ExitDown -> exitCandidatesLayerToKeyboard(currentId)
            CandidatePagerMove.Stay -> Unit
        }
    }

    private fun focusCandidateChip(globalIndex: Int) {
        val page = session.candPages.getOrNull(session.candPage) ?: return
        if (globalIndex !in page) return
        session.candidateViews.getOrNull(globalIndex - page.first)?.requestFocus(View.FOCUS_DOWN)
    }

    private fun flipCandidatePage(page: Int, focusGlobalIndex: Int) {
        val previous = session.candPage
        session.candPage = page
        candidatesBarController.renderCandidatesRow()
        ImeTrace.d("candidates page $previous -> $page")
        focusCandidateChip(focusGlobalIndex)
    }

    fun exitCandidatesLayerToKeyboard(fromId: String) {
        val targetId = session.candidateReturnKey?.takeIf { session.keyViews.containsKey(it) }
            ?: session.navigator.initialKey()
        ImeTrace.d("focus $fromId DOWN -> $targetId（出候选区）")
        session.keyViews[targetId]?.requestFocus(View.FOCUS_DOWN)
    }

    fun refocusKeyboardAfterBarHidden() {
        val targetId = session.candidateReturnKey?.takeIf { session.keyViews.containsKey(it) }
            ?: session.navigator.initialKey()
        session.candidateReturnKey = null
        session.keyboardView?.post { session.keyViews[targetId]?.requestFocus(View.FOCUS_DOWN) }
    }
}

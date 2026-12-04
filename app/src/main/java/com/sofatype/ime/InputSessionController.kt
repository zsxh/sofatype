package com.sofatype.ime

import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection

// NOTE: 输入会话控制（组合落定 / 提交 / 删除 / 光标 / 选词上屏）；自 SofatypeImeService 平移，
// InputConnection 调用序列逐行等价。
class InputSessionController(
    private val session: KeyboardSession,
    private val composer: ChineseComposer,
    private val candidatesBarController: CandidatesBarController,
    private val inputConnection: () -> InputConnection?,
    private val refocusAfterBarHidden: () -> Unit,
) {

    private companion object {

        const val CURSOR_PROBE_CHARS = 1000
    }

    fun finishComposition() {
        if (composer.composition.isEmpty()) return
        inputConnection()?.let { ic ->
            ic.beginBatchEdit()
            try {
                ic.setComposingText(composer.committedText(), 1)
                ic.finishComposingText()
            } finally {
                ic.endBatchEdit()
            }
        }
        composer.reset()
    }

    fun cancelComposition() {
        if (composer.composition.isEmpty()) return
        inputConnection()?.let { ic ->
            ic.beginBatchEdit()
            try {
                ic.setComposingText("", 1)
                ic.finishComposingText()
            } finally {
                ic.endBatchEdit()
            }
        }
        composer.reset()
    }

    fun updateComposingText() {
        val ic = inputConnection() ?: return
        ic.setComposingText(composer.composition, 1)
    }

    fun selectCandidate(word: String) {
        val focusTag = session.keyboardView?.findFocus()?.tag as? String
        composer.reset()
        commitText(word)
        candidatesBarController.refreshCandidatesBar()
        if (focusTag?.startsWith(CandidatesBarController.CANDIDATE_ID_PREFIX) == true) {
            refocusAfterBarHidden()
        }
    }

    fun commitText(text: String?) {
        if (text.isNullOrEmpty()) return
        inputConnection()?.commitText(text, 1)
    }

    private fun deleteBackward() {
        val ic = inputConnection() ?: return
        val selected = ic.getSelectedText(0)
        val selectedLength = selected?.length ?: 0
        val beforeLength = if (selectedLength > 0) 0 else ic.getTextBeforeCursor(CURSOR_PROBE_CHARS, 0)?.length ?: 0
        val afterLength = if (selectedLength > 0) 0 else ic.getTextAfterCursor(CURSOR_PROBE_CHARS, 0)?.length ?: 0
        when (
            BackspacePolicy.resolve(
                selectionLength = selectedLength,
                beforeLength = beforeLength,
                afterLength = afterLength
            )
        ) {
            BackspacePolicy.Target.SELECTION -> ic.commitText("", 1)
            BackspacePolicy.Target.BEFORE -> ic.deleteSurroundingText(1, 0)
            BackspacePolicy.Target.AFTER -> ic.deleteSurroundingText(0, 1)
            BackspacePolicy.Target.NONE -> Unit
        }
    }

    fun performDelete() {
        if (composer.composition.isNotEmpty()) {
            composer.deleteLastLetter()
            updateComposingText()
            candidatesBarController.refreshCandidatesBar()
        } else {
            deleteBackward()
        }
    }

    fun moveCursor(delta: Int) {
        val ic = inputConnection() ?: return
        if (composer.composition.isNotEmpty()) {
            finishComposition()
            candidatesBarController.refreshCandidatesBar()
        }
        ic.beginBatchEdit()
        try {
            val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)
            if (extracted?.text != null) {
                val length = extracted.text.length
                val target = (extracted.selectionEnd + delta).coerceIn(0, length)
                ic.setSelection(target, target)
            } else {
                val beforeLength = ic.getTextBeforeCursor(CURSOR_PROBE_CHARS, 0)?.length ?: return
                val target = (beforeLength + delta).coerceIn(0, beforeLength)
                ic.setSelection(target, target)
            }
        } finally {
            ic.endBatchEdit()
        }
    }
}

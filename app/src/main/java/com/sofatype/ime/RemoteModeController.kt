package com.sofatype.ime

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.view.inputmethod.InputConnection
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.sofatype.ime.remote.RemoteInputServer
import com.sofatype.ime.remote.RemoteTextScrollTarget

// NOTE: 远程模式运行控制（进出 / 远程文本渲染 / 远程上屏 / 退出键可聚焦性）；自 SofatypeImeService 平移，逐行等价。
class RemoteModeController(
    contextProvider: () -> Context,
    private val session: KeyboardSession,
    private val composer: ChineseComposer,
    private val inputConnection: () -> InputConnection?,
    private val startRemote: () -> RemoteInputServer.StartResult,
    private val stopRemote: () -> Unit,
) {

    private val contextProvider: () -> Context = contextProvider

    private val context: Context get() = contextProvider()

    var remoteExitButton: TextView? = null

    var remoteTextView: TextView? = null

    var remoteTextScroll: ScrollView? = null

    fun enterRemoteMode() {
        ImeTrace.d("remote enter requested")
        val result = startRemote()
        if (result is RemoteInputServer.StartResult.Failed) {
            ImeTrace.d("remote enter failed: ${result.reason}")
            Toast.makeText(context, R.string.remote_start_failed_hint, Toast.LENGTH_SHORT).show()
        }
    }

    fun exitRemoteMode() {
        ImeTrace.d("remote exit requested")
        stopRemote()
    }

    fun renderRemoteText(text: String?) {
        val textView = remoteTextView ?: return
        if (text.isNullOrEmpty()) {
            textView.text = null
            return
        }

        val spannable = SpannableStringBuilder.valueOf(text)
        spannable.append(CURSOR_ANCHOR)
        spannable.setSpan(
            RemoteCursorSpan(
                widthPx = context.resources.getDimensionPixelSize(R.dimen.ime_remote_cursor_width),
                heightPx = context.resources.getDimensionPixelSize(R.dimen.ime_remote_cursor_height),
                color = context.getColor(R.color.accent),

                radiusPx = context.resources.getDimension(R.dimen.ime_remote_cursor_gap),
            ),
            spannable.length - 1,
            spannable.length,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
        )
        textView.text = spannable

        val scroll = remoteTextScroll ?: return
        scroll.post {
            val bottom = RemoteTextScrollTarget.bottomOffset(
                contentHeightPx = scroll.getChildAt(0)?.height ?: 0,
                viewportHeightPx = scroll.height,
            )
            if (bottom > 0) scroll.smoothScrollTo(0, bottom)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    fun commitRemoteText(text: String): Boolean {
        val ic = inputConnection()
        if (ic == null) {
            PerfTrace.endRemoteCommit(committed = false)
            return false
        }
        return try {
            ic.beginBatchEdit()
            try {
                ic.finishComposingText()
                composer.reset()
                ic.commitText(text, 1)
                PerfTrace.endRemoteCommit(committed = true)
                true
            } finally {
                ic.endBatchEdit()
            }
        } catch (t: Throwable) {
            PerfTrace.endRemoteCommit(committed = false)
            ImeTrace.w("远程上屏写入失败：${t.javaClass.simpleName}")
            false
        }
    }

    fun restoreRemoteExitFocusability() {
        if (!session.remoteExitFocusSuppressed) return
        session.remoteExitFocusSuppressed = false
        remoteExitButton?.apply {
            isFocusable = true
            isFocusableInTouchMode = true
        }
    }

    fun suppressRemoteExitFocusability() {
        session.keyboardView?.findFocus()?.clearFocus()
        session.remoteExitFocusSuppressed = true
        remoteExitButton?.apply {
            isFocusable = false
            isFocusableInTouchMode = false
        }
    }

    private companion object {

        const val CURSOR_ANCHOR = "\u00A0"
    }
}

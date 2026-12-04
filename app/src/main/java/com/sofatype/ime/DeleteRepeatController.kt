package com.sofatype.ime

import android.os.Handler
import android.os.Looper

// NOTE: 删除键长按连发（节奏沿 DeleteRepeatRhythm）；自 SofatypeImeService 平移，时序与取消语义逐行等价。
class DeleteRepeatController(
    private val session: KeyboardSession,
    private val inputSessionController: InputSessionController,
) {

    private val deleteRepeatRhythm = DeleteRepeatRhythm()

    private val deleteRepeatHandler: Handler by lazy { Handler(Looper.getMainLooper()) }

    private var deleteRepeatJob: Runnable? = null

    private var deleteRepeatIndex = 0

    fun armDeleteRepeatForFocusedKey() {
        val focusId = session.keyboardView?.findFocus()?.tag as? String ?: return
        val focusedKey = when (session.keyboardMode) {
            KeyboardMode.LETTERS -> KeyboardLayout.keyById[focusId]

            KeyboardMode.SYMBOLS -> SymbolsLayout.allKeys(session.symbolsWidth, session.symbolsWindowOffset)
                .firstOrNull { it.id == focusId }
        }
        if (focusedKey?.action != KeyAction.Delete) return
        deleteRepeatIndex = 0
        val job = object : Runnable {
            override fun run() {
                if (deleteRepeatJob !== this) return
                inputSessionController.performDelete()
                deleteRepeatIndex += 1
                ImeTrace.d("delete repeat #$deleteRepeatIndex")
                deleteRepeatHandler.postDelayed(this, deleteRepeatRhythm.delayBefore(deleteRepeatIndex))
            }
        }
        deleteRepeatJob = job
        deleteRepeatHandler.postDelayed(job, deleteRepeatRhythm.delayBefore(0))
    }

    fun cancelDeleteRepeat() {
        deleteRepeatJob?.let { deleteRepeatHandler.removeCallbacks(it) }
        deleteRepeatJob = null
        deleteRepeatIndex = 0
    }

    fun hasPendingJob(): Boolean = deleteRepeatJob != null

    fun onServiceDestroyed() {
        deleteRepeatHandler.removeCallbacksAndMessages(null)
    }
}

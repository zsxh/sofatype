package com.sofatype.ime

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.widget.ImageView
import android.widget.TextView

// NOTE: 键面状态渲染（⇧ 激活态 / 字母键面 / 两态键当前态）；自 SofatypeImeService 平移，逐行等价。
class KeyFaceRenderer(
    contextProvider: () -> Context,
    private val session: KeyboardSession,
) {

    private val contextProvider: () -> Context = contextProvider

    private val context: Context get() = contextProvider()

    fun applyCaseState() {
        val upper = session.caseState == CaseState.UPPER
        session.keyViews["shift"]?.let { shift ->
            shift.findViewWithTag<ImageView>(KeyViewFactory.SHIFT_ICON_TAG)?.setColorFilter(
                context.getColor(if (upper) R.color.accent_text else R.color.text_secondary),
            )
            shift.findViewWithTag<View>(KeyViewFactory.SHIFT_BAR_TAG)?.visibility =
                if (upper) View.VISIBLE else View.GONE
            shift.contentDescription = KeyboardLayout.shiftContentDescription(session.caseState)
        }
        refreshLetterKeyFaces()
    }

    fun refreshLetterKeyFaces() {
        val chineseMode = session.languageMode == LanguageMode.CHINESE
        val upperCase = session.caseState == CaseState.UPPER
        for (id in KeyboardLayout.letterKeyIds) {
            val view = session.keyViews[id] as? TextView ?: continue
            val label = KeyboardLayout.displayLabel(
                KeyboardLayout.keyById.getValue(id),
                chineseMode,
                upperCase,
            )
            view.text = label
            view.contentDescription = label
        }
    }

    @Suppress("CyclomaticComplexMethod")
    fun applyStateKeyAppearance(view: View) {
        val keyId = view.tag as? String ?: return
        val activeIndex = when (keyId) {
            "lang" -> if (session.languageMode == LanguageMode.CHINESE) 0 else 1
            SymbolsLayout.TOGGLE_WIDTH_ID -> if (session.symbolsWidth == SymbolsWidth.HALF_WIDTH) 1 else 0
            else -> return
        }
        for (index in 0..1) {
            val charView = view.findViewWithTag<TextView>(KeyViewFactory.stateCharTag(index)) ?: continue
            val active = index == activeIndex
            charView.typeface = Typeface.create(charView.typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
            charView.setTextColor(
                context.getColor(
                    when {
                        !active -> R.color.text_faint
                        view.isFocused -> R.color.text_body
                        else -> R.color.accent_text
                    },
                ),
            )
            view.findViewWithTag<View>(KeyViewFactory.stateBarTag(index))?.visibility =
                if (active) View.VISIBLE else View.GONE
        }
        view.contentDescription = when (keyId) {
            "lang" -> KeyboardLayout.langContentDescription(session.languageMode == LanguageMode.CHINESE)
            SymbolsLayout.TOGGLE_WIDTH_ID ->
                SymbolsLayout.widthContentDescription(session.symbolsWidth == SymbolsWidth.HALF_WIDTH)
            else -> view.contentDescription
        }
    }

    fun applyStateKeyAppearance() {
        session.keyViews["lang"]?.let { applyStateKeyAppearance(it) }
    }
}

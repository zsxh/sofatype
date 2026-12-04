package com.sofatype.ime

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

// NOTE: 候选 chip 视图创建与焦点外观；自 SofatypeImeService 平移，样式与点击接线逐行等价。
class CandidateChipFactory(
    contextProvider: () -> Context,
) {

    private val contextProvider: () -> Context = contextProvider

    private val context: Context get() = contextProvider()

    var onChipClick: (String) -> Unit = {}

    fun createChipView(word: String, tag: String): TextView {
        val view = TextView(context).apply {
            text = word

            contentDescription = word
            gravity = Gravity.CENTER
            maxLines = 1

            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.resources.getDimension(R.dimen.ime_chip_text))
            setPadding(
                context.resources.getDimensionPixelSize(R.dimen.ime_chip_padding_h),
                0,
                context.resources.getDimensionPixelSize(R.dimen.ime_chip_padding_h),
                0,
            )
            this.tag = tag
            isFocusable = true
            isFocusableInTouchMode = true
            setOnClickListener { onChipClick(word) }
            onFocusChangeListener = View.OnFocusChangeListener { v, _ -> applyChipAppearance(v) }
        }
        applyChipAppearance(view)
        return view
    }

    fun createChipMeasurer(): TextView {
        val measurer = TextView(context)
        measurer.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        measurer.setTextSize(TypedValue.COMPLEX_UNIT_PX, context.resources.getDimension(R.dimen.ime_chip_text))
        measurer.setPadding(
            context.resources.getDimensionPixelSize(R.dimen.ime_chip_padding_h),
            0,
            context.resources.getDimensionPixelSize(R.dimen.ime_chip_padding_h),
            0,
        )
        return measurer
    }

    fun applyChipAppearance(view: View) {
        if (view.isFocused) {
            view.background = context.getDrawable(R.drawable.bg_chip_highlight)
            (view as? TextView)?.setTextColor(context.getColor(R.color.text_body))
        } else {
            view.background = null
            (view as? TextView)?.setTextColor(context.getColor(R.color.text_body))
        }
    }
}

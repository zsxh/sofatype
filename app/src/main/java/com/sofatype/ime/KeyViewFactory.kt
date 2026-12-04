package com.sofatype.ime

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// NOTE: 键帽视图创建工厂（文本键 / 图标键 / 两态键 / ⇧ 容器键）；自 SofatypeImeService 平移，
// 外观与无障碍标注逻辑逐行等价；状态键外观与键动作执行经回调接线回服务主链。
class KeyViewFactory(
    private val context: Context,
    private val session: KeyboardSession,
    private val applyStateKeyAppearance: (View) -> Unit,
) {

    var onKeyClick: (Key) -> Unit = {}

    companion object {

        const val SHIFT_ICON_TAG = "shift_icon"

        const val SHIFT_BAR_TAG = "shift_bar"

        fun stateCharTag(index: Int): String = "state_char_$index"

        fun stateBarTag(index: Int): String = "state_bar_$index"
    }

    fun createKeyView(key: Key): View {
        val view = createKeyContentView(key)
        view.tag = key.id
        session.keyViews[key.id] = view

        if (key.stateOptions != null) applyStateKeyAppearance(view)
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.setOnClickListener { onKeyClick(key) }
        return view
    }

    private fun createKeyContentView(key: Key): View {
        val view: View = when {
            key.stateOptions != null -> createStateKeyView(key)
            key.icon == KeyIcon.SHIFT -> createShiftKey(key)
            key.icon != null -> createIconKey(key)
            else -> createTextKey(key)
        }

        view.contentDescription =
            if (key.id in KeyboardLayout.letterKeyIds) {
                KeyboardLayout.displayLabel(
                    key,
                    session.languageMode == LanguageMode.CHINESE,
                    session.caseState == CaseState.UPPER,
                )
            } else {
                key.contentDescription
            }

        if (key.icon == KeyIcon.SHIFT) {
            view.contentDescription = KeyboardLayout.shiftContentDescription(session.caseState)
        }
        return view
    }

    private fun createTextKey(key: Key): TextView {
        val sizeRes = when (key.textSize) {
            KeyTextSize.SMALL -> R.dimen.ime_key_fn_text

            KeyTextSize.DENSE -> R.dimen.ime_key_dense_text
            KeyTextSize.TRIPLE -> R.dimen.ime_key_tri_text
            KeyTextSize.NORMAL -> R.dimen.ime_key_text
        }
        return TextView(context).apply {
            text = KeyboardLayout.displayLabel(
                key,
                session.languageMode == LanguageMode.CHINESE,
                session.caseState == CaseState.UPPER,
            )
            gravity = Gravity.CENTER
            maxLines = 1

            setTextSize(TypedValue.COMPLEX_UNIT_PX, context.resources.getDimension(sizeRes))
            setTextColor(context.getColor(KeyFacePalette.textColorOf(key.variant)))
            background = context.getDrawable(KeyFacePalette.backgroundOf(key.variant))
        }
    }

    private fun createStateKeyView(key: Key): View {
        val options = requireNotNull(key.stateOptions) { "状态键缺少两态字符：${key.id}" }
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = context.getDrawable(KeyFacePalette.backgroundOf(key.variant))
            setOnFocusChangeListener { v, _ -> applyStateKeyAppearance(v) }
        }
        val textPx = context.resources.getDimension(R.dimen.ime_key_tri_text)
        val barHeight = context.resources.getDimensionPixelSize(R.dimen.ime_state_char_underline_height)
        val barOffset = context.resources.getDimensionPixelSize(R.dimen.ime_state_underline_offset)
        val charOptions = listOf(options.first, options.second)
        charOptions.forEachIndexed { index, option ->
            if (index > 0) container.addView(buildStateSeparator(textPx))
            container.addView(buildStateCell(option, index, textPx, barHeight, barOffset))
        }
        return container
    }

    private fun buildStateSeparator(textPx: Float): TextView {
        val sep = TextView(context).apply {
            text = "/"
            setTextColor(context.getColor(R.color.text_hint_faint))
            setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        sep.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply {
            marginStart = context.resources.getDimensionPixelSize(R.dimen.ime_state_sep_margin)
            marginEnd = context.resources.getDimensionPixelSize(R.dimen.ime_state_sep_margin)
        }
        return sep
    }

    private fun buildStateCell(
        option: String,
        index: Int,
        textPx: Float,
        barHeight: Int,
        barOffset: Int,
    ): LinearLayout {
        val cell = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        cell.addView(
            TextView(context).apply {
                text = option
                setTextSize(TypedValue.COMPLEX_UNIT_PX, textPx)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                tag = stateCharTag(index)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        cell.addView(
            View(context).apply {
                setBackgroundResource(R.drawable.bg_key_underline)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                tag = stateBarTag(index)
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                barHeight,
            ).apply { topMargin = barOffset },
        )
        cell.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        return cell
    }

    private fun createShiftKey(key: Key): View {
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = context.getDrawable(KeyFacePalette.backgroundOf(key.variant))
        }
        val iconSize = context.resources.getDimensionPixelSize(R.dimen.ime_icon_shift)
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_key_shift)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            tag = SHIFT_ICON_TAG
        }
        container.addView(icon, LinearLayout.LayoutParams(iconSize, iconSize))
        val bar = View(context).apply {
            setBackgroundResource(R.drawable.bg_key_underline)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            tag = SHIFT_BAR_TAG
        }
        container.addView(
            bar,
            LinearLayout.LayoutParams(
                context.resources.getDimensionPixelSize(R.dimen.ime_shift_underline_width),
                context.resources.getDimensionPixelSize(R.dimen.ime_state_underline_height),
            ).apply {
                topMargin = context.resources.getDimensionPixelSize(R.dimen.ime_shift_underline_gap)
            },
        )

        val upper = session.caseState == CaseState.UPPER
        icon.setColorFilter(context.getColor(if (upper) R.color.accent_text else R.color.text_secondary))
        bar.visibility = if (upper) View.VISIBLE else View.GONE
        return container
    }

    private fun createIconKey(key: Key): ImageView {
        val icon = key.icon ?: error("图标键缺少图标定义：${key.id}")
        val keyWidth = context.resources.getDimensionPixelSize(R.dimen.ime_key_width)
        val keyHeight = context.resources.getDimensionPixelSize(R.dimen.ime_key_height)
        val iconSize = context.resources.getDimensionPixelSize(KeyFacePalette.iconSizeOf(icon))
        return ImageView(context).apply {
            setImageResource(KeyFacePalette.iconResOf(icon))
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = context.getDrawable(KeyFacePalette.backgroundOf(key.variant))

            setPadding(
                (keyWidth - iconSize) / 2,
                (keyHeight - iconSize) / 2,
                (keyWidth - iconSize) / 2,
                (keyHeight - iconSize) / 2
            )
        }
    }
}

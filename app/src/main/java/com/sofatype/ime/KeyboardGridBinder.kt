package com.sofatype.ime

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout

// NOTE: 键盘格网行装配与浮层键（完成 / 空格 / 箭头）装配；自 SofatypeImeService 平移，几何与装配顺序逐行等价。
class KeyboardGridBinder(
    private val context: Context,
    private val factory: KeyViewFactory,
    private val session: KeyboardSession,
) {

    private val rowIds = intArrayOf(R.id.key_row_1, R.id.key_row_2, R.id.key_row_3, R.id.key_row_4)

    fun bindRows(root: View, rows: List<KeyRow>) {
        check(rows.size == rowIds.size) { "行容器数量与模型行数不一致" }
        val spacing = context.resources.getDimensionPixelSize(R.dimen.ime_key_spacing)
        val spacerWidth = context.resources.getDimensionPixelSize(R.dimen.ime_column_spacer)
        val keyWidth = context.resources.getDimensionPixelSize(R.dimen.ime_key_width)
        rows.forEachIndexed { rowIndex, row ->
            val container = root.findViewById<LinearLayout>(rowIds[rowIndex])
            container.removeAllViews()
            row.cells.forEachIndexed { cellIndex, cell ->
                when (cell) {
                    is Cell.KeyCell -> {
                        val isRowEnd = cellIndex == row.cells.lastIndex
                        container.addView(wrapForRow(cell.key, isRowEnd, spacing))
                    }
                    Cell.Spacer -> container.addView(
                        View(context),
                        LinearLayout.LayoutParams(spacerWidth, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                            marginEnd = spacing
                        },
                    )

                    Cell.EmptyCell -> container.addView(
                        View(context),
                        LinearLayout.LayoutParams(keyWidth, ViewGroup.LayoutParams.MATCH_PARENT).apply {
                            if (cellIndex != row.cells.lastIndex) marginEnd = spacing
                        },
                    )
                }
            }
        }
    }

    fun bindOverlayKeys(root: View) {
        val keyArea = root.findViewById<FrameLayout>(R.id.key_area)
        for (view in session.overlayViews) {
            keyArea.removeView(view)
        }
        session.overlayViews.clear()

        val overlays: List<Triple<Key, Int, Int>> = when (session.keyboardMode) {
            KeyboardMode.LETTERS -> listOf(
                Triple(KeyboardLayout.doneKey, R.dimen.ime_done_key_start, R.dimen.ime_done_key_width),
            )
            KeyboardMode.SYMBOLS -> listOf(
                Triple(SymbolsLayout.spaceKey, R.dimen.ime_space_key_start, R.dimen.ime_space_key_width),
                Triple(SymbolsLayout.doneKey, R.dimen.ime_symbols_done_key_start, R.dimen.ime_symbols_done_key_width),
            )
        }
        for ((key, startRes, widthRes) in overlays) {
            val view = factory.createKeyView(key)
            session.overlayViews.add(view)
            keyArea.addView(
                view,
                FrameLayout.LayoutParams(
                    context.resources.getDimensionPixelSize(widthRes),
                    context.resources.getDimensionPixelSize(R.dimen.ime_overlay_key_height),
                    Gravity.TOP or Gravity.START,
                ).apply {
                    marginStart = context.resources.getDimensionPixelSize(startRes)
                    topMargin = context.resources.getDimensionPixelSize(R.dimen.ime_overlay_key_top)
                },
            )
        }

        if (session.keyboardMode == KeyboardMode.SYMBOLS) {
            addRowArrowOverlayIfNeeded(
                keyArea,
                SymbolsLayout.canStepDown(session.symbolsWindowOffset),
                R.drawable.ic_row_arrow_down,
                R.dimen.ime_row_arrow_down_top,
            )
            addRowArrowOverlayIfNeeded(
                keyArea,
                SymbolsLayout.canStepUp(session.symbolsWindowOffset),
                R.drawable.ic_row_arrow_up,
                R.dimen.ime_row_arrow_up_top,
            )
        }
    }

    private fun addRowArrowOverlayIfNeeded(keyArea: FrameLayout, canStep: Boolean, drawableRes: Int, topRes: Int) {
        if (!canStep) return
        val arrow = createRowArrowView(drawableRes)
        session.overlayViews.add(arrow)
        keyArea.addView(
            arrow,
            FrameLayout.LayoutParams(
                context.resources.getDimensionPixelSize(R.dimen.ime_row_arrow_width),
                context.resources.getDimensionPixelSize(R.dimen.ime_row_arrow_height),
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            ).apply {
                topMargin = context.resources.getDimensionPixelSize(topRes)
            },
        )
    }

    private fun createRowArrowView(drawableRes: Int): View = ImageView(context).apply {
        setImageResource(drawableRes)
        contentDescription = null
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        isFocusableInTouchMode = false
    }

    private fun wrapForRow(key: Key, isRowEnd: Boolean, spacing: Int): View {
        val view = factory.createKeyView(key)
        view.layoutParams = LinearLayout.LayoutParams(
            context.resources.getDimensionPixelSize(R.dimen.ime_key_width),
            context.resources.getDimensionPixelSize(R.dimen.ime_key_height),
        ).apply {
            if (!isRowEnd) marginEnd = spacing
        }
        return view
    }
}

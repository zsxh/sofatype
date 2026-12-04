package com.sofatype.ime

import android.content.Context
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// NOTE: 候选栏装载 / 单行翻页渲染 / 箭头外观；自 SofatypeImeService 平移，
// 分页与渲染顺序逐行等价；页态复位回调由会话状态容器提供。
class CandidatesBarController(
    contextProvider: () -> Context,
    private val session: KeyboardSession,
    private val composer: ChineseComposer,
    private val chipFactory: CandidateChipFactory,
) {

    private val contextProvider: () -> Context = contextProvider

    private val context: Context get() = contextProvider()

    var candidatesBar: LinearLayout? = null

    companion object {

        const val CANDIDATE_ID_PREFIX = "cand_"
    }

    fun refreshCandidatesBar() {
        val bar = candidatesBar ?: return
        bar.visibility = View.VISIBLE

        val loadCandidates = session.keyboardMode == KeyboardMode.LETTERS && composer.hasCandidates
        if (loadCandidates) {
            bindCandidates()
        } else {
            bar.removeAllViews()
            session.candidateViews.clear()
            session.resetCandidatePageState()

            if (composer.composition.isNotEmpty()) {
                traceCandidateLoadCompleted(totalCount = 0, pageCount = 0)
            }
        }
    }

    fun bindCandidates() {
        session.resetCandidatePageState()
        val candidates = composer.candidates
        if (candidates.isEmpty()) return
        val gap = context.resources.getDimensionPixelSize(R.dimen.ime_chip_gap)

        val measurer = chipFactory.createChipMeasurer()
        val widths = candidates.map { word ->
            measurer.text = word
            measurer.measure(0, 0)
            measurer.measuredWidth
        }
        session.candPages = CandidatePager.paginate(
            widths,
            gap,
            candidatesAvailablePx() - candidateArrowReservedPx(),
        )
        renderCandidatesRow()

        traceCandidateLoadCompleted(candidates.size, session.candPages.size)
    }

    fun renderCandidatesRow() {
        val bar = candidatesBar ?: return
        val gap = context.resources.getDimensionPixelSize(R.dimen.ime_chip_gap)
        bar.removeAllViews()
        session.candidateViews.clear()
        bar.addView(createCandArrowView())
        val page = session.candPages.getOrNull(session.candPage)
        val candidates = composer.candidates
        if (page != null) {
            for (index in page) {
                if (index !in candidates.indices) break
                val view = chipFactory.createChipView(candidates[index], CANDIDATE_ID_PREFIX + index)
                session.candidateViews.add(view)
                bar.addView(
                    view,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    ).apply {
                        if (index != page.last) marginEnd = gap
                    },
                )
            }
        }

        bar.addView(
            View(context),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
        )
        bar.addView(createCandArrowView())
        refreshCandArrowAppearance()
    }

    private fun candidateArrowReservedPx(): Int =
        2 * (
            context.resources.getDimensionPixelSize(R.dimen.ime_cand_arrow_width) +
                context.resources.getDimensionPixelSize(R.dimen.ime_cand_arrow_gap)
            )

    private fun createCandArrowView(): TextView = TextView(context).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        includeFontPadding = false
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.resources.getDimension(R.dimen.ime_cand_arrow_text))
        setTypeface(typeface, Typeface.BOLD)
        contentDescription = null
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        isFocusable = false
        isFocusableInTouchMode = false
        layoutParams = barLayoutParamsForArrow()
    }

    private fun barLayoutParamsForArrow(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            context.resources.getDimensionPixelSize(R.dimen.ime_cand_arrow_width),
            ViewGroup.LayoutParams.MATCH_PARENT,
        ).apply { marginEnd = context.resources.getDimensionPixelSize(R.dimen.ime_cand_arrow_gap) }

    private fun refreshCandArrowAppearance() {
        val bar = candidatesBar ?: return
        val canPageBack = session.candPage > 0
        val canPageForward = session.candPage < session.candPages.size - 1

        val left = bar.getChildAt(0) as? TextView ?: return
        val right = bar.getChildAt(bar.childCount - 1) as? TextView ?: return
        left.text = "<"
        right.text = ">"
        left.setTextColor(context.getColor(if (canPageBack) R.color.text_body else R.color.text_hint_faint))
        right.setTextColor(context.getColor(if (canPageForward) R.color.text_body else R.color.text_hint_faint))
    }

    fun traceCandidateLoadCompleted(totalCount: Int, pageCount: Int) {
        val startMs = session.candidateLoadStartMs
        session.candidateLoadStartMs = -1L
        val elapsedMs = if (startMs > 0) android.os.SystemClock.uptimeMillis() - startMs else -1L
        PerfTrace.endCandidate(totalCount, pageCount)
        ImeTrace.d(
            "candidates loaded fromKey=${startMs > 0} elapsedMs=$elapsedMs" +
                " availablePx=${candidatesAvailablePx()} pages=$pageCount" +
                " total=$totalCount",
        )
    }

    private fun candidatesAvailablePx(): Int {
        val bar = candidatesBar
        if (bar != null && bar.width > 0) {
            return bar.width
        }
        return context.resources.getDimensionPixelSize(R.dimen.ime_key_zone_width)
    }
}

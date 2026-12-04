package com.sofatype.ime

import android.app.Activity
import android.view.View
import android.widget.Button
import android.widget.TextView
import com.sofatype.ime.debug.DebugLogController
import com.sofatype.ime.debug.DebugLogOptions
import com.sofatype.ime.debug.DebugLogStore
import com.sofatype.ime.debug.LogUiText
import java.util.concurrent.Executor

internal class LogSettingsUiRenderer(
    private val activity: Activity,
    private val ioExecutor: Executor,
    private val isDestroyed: () -> Boolean,
) {

    private val rowSwitch: View by lazy { activity.findViewById(R.id.row_log_switch) }
    private val rowSize: View by lazy { activity.findViewById(R.id.row_log_size) }
    private val rowView: View by lazy { activity.findViewById(R.id.row_log_view) }
    private val logSwitch: LogSwitchView by lazy { activity.findViewById(R.id.log_switch) }
    private val usageHint: TextView by lazy { activity.findViewById(R.id.log_usage_hint) }
    private val btnViewLogs: Button by lazy { activity.findViewById(R.id.btn_view_logs) }
    private val sizeOptionTexts: List<TextView> by lazy {
        listOf(
            activity.findViewById(R.id.log_size_text_1),
            activity.findViewById(R.id.log_size_text_2),
            activity.findViewById(R.id.log_size_text_5),
            activity.findViewById(R.id.log_size_text_10),
        )
    }
    private val sizeOptionBars: List<View> by lazy {
        listOf(
            activity.findViewById(R.id.log_size_bar_1),
            activity.findViewById(R.id.log_size_bar_2),
            activity.findViewById(R.id.log_size_bar_5),
            activity.findViewById(R.id.log_size_bar_10),
        )
    }

    fun refreshUi() {
        val enabled = DebugLogStore.isEnabled
        logSwitch.checked = enabled

        rowSize.isEnabled = enabled
        rowView.isEnabled = enabled
        rowSize.isFocusable = enabled
        rowView.isFocusable = enabled
        if (!enabled && (activity.currentFocus === rowSize || activity.currentFocus === rowView)) {
            rowSwitch.requestFocus()
        }

        refreshSizeSelection()
        applyGrey(enabled, sizeOptionTexts)
        applyGrey(enabled, listOf(usageHint, btnViewLogs))
        refreshRowDescriptions()
        refreshUsageHint(enabled)
    }

    private fun refreshSizeSelection() {
        val current = DebugLogStore.sizeMb
        val choices = DebugLogOptions.MB_CHOICES
        for (i in choices.indices) {
            val selected = choices[i] == current
            sizeOptionTexts[i].setTextColor(activity.getColor(if (selected) R.color.accent_text else R.color.text_dim))
            sizeOptionTexts[i].setTypeface(
                null,
                if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL
            )
            sizeOptionBars[i].visibility = if (selected) View.VISIBLE else View.GONE
        }
    }

    private fun refreshRowDescriptions() {
        val switchState = activity.getString(
            if (DebugLogStore.isEnabled) R.string.log_switch_state_on else R.string.log_switch_state_off,
        )
        rowSwitch.contentDescription = activity.getString(R.string.cd_log_switch_row, switchState)
        rowSize.contentDescription = activity.getString(
            R.string.cd_log_size_row,
            DebugLogOptions.label(DebugLogStore.sizeMb),
        )
    }

    private fun refreshUsageHint(enabled: Boolean) {
        if (!enabled) {
            usageHint.text = activity.getString(R.string.log_usage_hint_off)
            return
        }
        val file: java.io.File = DebugLogController.logFile()
        ioExecutor.execute {
            val used = if (file.exists()) file.length() else 0L
            activity.runOnUiThread {
                if (!isDestroyed()) usageHint.text = LogUiText.usageHint(used, DebugLogStore.sizeMb)
            }
        }
    }

    private fun applyGrey(enabled: Boolean, views: List<View>) {
        val color = activity.getColor(if (enabled) R.color.text_dim else R.color.text_hint_faint)
        for (view in views) {
            when (view) {
                is TextView -> view.setTextColor(color)
                is Button -> view.setTextColor(color)
            }
            view.alpha = if (enabled) 1f else 0.6f
        }
    }
}

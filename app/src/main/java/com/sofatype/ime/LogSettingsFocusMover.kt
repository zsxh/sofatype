package com.sofatype.ime

import android.app.Activity
import android.view.FocusFinder
import android.view.KeyEvent
import android.view.ViewGroup

internal class LogSettingsFocusMover(
    private val activity: Activity,
    private val onAdjustSize: (Int) -> Unit,
) {

    fun moveFocusOrAdjustSize(event: KeyEvent, step: Int): Boolean {
        val focused = activity.window.decorView.findFocus()
        if (focused === activity.findViewById(R.id.row_log_size)) {
            onAdjustSize(step)
            return true
        }
        return consumeOrMoveFocus(SettingsKeyRouter.route(event.keyCode))
    }

    fun moveFocus(route: SettingsKeyRouter.Route): Boolean =
        consumeOrMoveFocus(route)

    private fun consumeOrMoveFocus(route: SettingsKeyRouter.Route): Boolean {
        val root = activity.window.decorView as? ViewGroup ?: return true
        val focused = root.findFocus()
        val next = FocusFinder.getInstance().findNextFocus(root, focused, SettingsKeyRouter.focusDirection(route))
        next?.requestFocusFromTouch()

        return true
    }
}

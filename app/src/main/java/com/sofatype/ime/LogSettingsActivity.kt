package com.sofatype.ime

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import com.sofatype.ime.debug.DebugLogController
import com.sofatype.ime.debug.DebugLogOptions
import com.sofatype.ime.debug.DebugLogStore
import java.util.concurrent.Executors

class LogSettingsActivity : Activity() {

    private val ioExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var destroyed = false

    private lateinit var rowSwitch: View
    private lateinit var rowSize: View
    private lateinit var rowView: View

    private lateinit var uiRenderer: LogSettingsUiRenderer
    private lateinit var focusMover: LogSettingsFocusMover

    private lateinit var imeTakeoverPrompt: ImeTakeoverPrompt

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_log_settings)

        rowSwitch = findViewById(R.id.row_log_switch)
        rowSize = findViewById(R.id.row_log_size)
        rowView = findViewById(R.id.row_log_view)

        rowSwitch.setOnClickListener { toggleSwitch() }
        rowSize.setOnClickListener { }
        rowView.setOnClickListener { openViewer() }
        findViewById<Button>(R.id.btn_view_logs).setOnClickListener { openViewer() }

        findViewById<SettingsRootView>(R.id.log_settings_root).preImeKeyHandler = { handlePreImeKey(it) }

        uiRenderer = LogSettingsUiRenderer(this, ioExecutor) { destroyed }
        focusMover = LogSettingsFocusMover(this, onAdjustSize = { step -> adjustSize(step) })

        imeTakeoverPrompt = ImeTakeoverPrompt(this)

        refreshUi()
    }

    override fun onResume() {
        super.onResume()

        refreshUi()

        imeTakeoverPrompt.refresh()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) imeTakeoverPrompt.refresh()
    }

    override fun onDestroy() {
        destroyed = true
        ioExecutor.shutdownNow()
        super.onDestroy()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        finish()
    }

    private fun toggleSwitch() {
        DebugLogController.setEnabled(this, !DebugLogStore.isEnabled)
        refreshUi()
    }

    private fun adjustSize(step: Int) {
        val choices = DebugLogOptions.MB_CHOICES
        val current = DebugLogStore.sizeMb
        val index = choices.indexOf(current).coerceAtLeast(0)
        val next = (index + step).coerceIn(0, choices.size - 1)
        if (choices[next] != current) {
            DebugLogController.setSizeMb(this, choices[next])
            refreshUi()
        }
    }

    private fun openViewer() {
        startActivity(Intent(this, LogViewerActivity::class.java))
    }

    private fun refreshUi() {
        uiRenderer.refreshUi()
    }

    private fun handlePreImeKey(event: KeyEvent): Boolean {
        val route = SettingsKeyRouter.route(event.keyCode)
        if (event.action != KeyEvent.ACTION_DOWN) return route != SettingsKeyRouter.Route.PASS
        return when (route) {
            SettingsKeyRouter.Route.BACK -> {
                finish()
                true
            }
            SettingsKeyRouter.Route.CONFIRM -> {
                val focused = window.decorView.findFocus()
                if (focused === rowSwitch) {
                    toggleSwitch()
                } else if (focused === rowView) {
                    openViewer()
                }
                true
            }
            SettingsKeyRouter.Route.FOCUS_LEFT -> focusMover.moveFocusOrAdjustSize(event, step = -1)
            SettingsKeyRouter.Route.FOCUS_RIGHT -> focusMover.moveFocusOrAdjustSize(event, step = +1)
            else -> focusMover.moveFocus(route)
        }
    }
}

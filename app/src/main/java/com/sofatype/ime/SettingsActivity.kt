package com.sofatype.ime

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FocusFinder
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import com.sofatype.ime.update.InstallReceipt
import com.sofatype.ime.update.InstallReceiptDecision
import com.sofatype.ime.update.UiInstallDecision
import com.sofatype.ime.update.UpdateCheckResult
import com.sofatype.ime.update.UpdateEndpoint
import com.sofatype.ime.update.UpdateFailureReason
import com.sofatype.ime.update.UpdateRelease
import timber.log.Timber

class SettingsActivity : Activity() {

    internal enum class UiState {

        IDLE,
        CHECKING,
        UP_TO_DATE,
        NEWER,
        DOWNLOADING,

        PREPARING_INSTALL,
        FAILED,
        INSTALL_SUBMITTED,

        INSTALL_SUCCESS,
    }

    internal val mainHandler = Handler(Looper.getMainLooper())
    internal val ioExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()

    private val installStatusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

            when (InstallReceipt.decisionFor(status)) {
                InstallReceiptDecision.PENDING_USER_ACTION -> {
                    val confirm = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    if (confirm != null) {
                        Timber.tag(UPDATE_LOG_TAG).i("安装确认框转交系统 startActivity")
                        context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } else {
                        Timber.tag(UPDATE_LOG_TAG).i("安装确认 intent 缺失")
                    }
                }
                InstallReceiptDecision.SUCCESS ->
                    Timber.tag(UPDATE_LOG_TAG).i("安装成功回执")
                InstallReceiptDecision.FAILURE -> {
                    Timber.tag(UPDATE_LOG_TAG).i("安装回执失败 status=$status message=$message")
                    uiRenderer.showFailed(
                        R.string.failed_prefix_install,
                        UpdateCheckResult.Failed(
                            UpdateFailureReason.INSTALL_COMMIT,
                            httpStatus = status,
                        ),
                    )
                }
            }
        }
    }

    @Volatile
    internal var ioGeneration = 0

    @Volatile
    internal var destroyed = false

    internal var uiState = UiState.IDLE
    internal var latestRelease: UpdateRelease? = null
    internal var lastPostedPercent = -1

    internal var pendingUiChannelDecision: UiInstallDecision? = null

    internal var lastUiChannelDecision: UiInstallDecision? = null

    internal var healRecreatePending = false

    internal lateinit var btnCheckUpdate: Button
    internal lateinit var statusRow: View
    internal lateinit var statusDot: View
    internal lateinit var statusText: TextView
    internal lateinit var updateNotes: TextView
    internal lateinit var downloadProgress: ProgressBar
    private lateinit var btnUpdateProxy: Button
    internal lateinit var updateProxyDomain: TextView
    internal lateinit var proxyStatusDot: View
    internal lateinit var proxyStatusText: TextView
    internal lateinit var logStatusDot: View
    internal lateinit var logStatusText: TextView

    internal lateinit var uiRenderer: SettingsUiRenderer
    internal lateinit var uiChannelWatcher: SettingsUiChannelWatcher
    internal lateinit var updateController: SettingsUpdateController

    private var lastImeShown: Boolean? = null

    private val backExitGate = BackExitGate(windowMs = BackExitGate.WINDOW_MS)

    private lateinit var imeTakeoverPrompt: ImeTakeoverPrompt

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        pendingUiChannelDecision = savedInstanceState
            ?.getString(KEY_SAVED_UI_CHANNEL_DECISION)
            ?.let { raw -> runCatching { UiInstallDecision.valueOf(raw) }.getOrNull() }

        findViewById<TextView>(R.id.version_value).text = SettingsPackageReader.readVersionText(this)

        btnCheckUpdate = findViewById(R.id.btn_check_update)
        statusRow = findViewById(R.id.status_row)
        statusDot = findViewById(R.id.status_dot)
        statusText = findViewById(R.id.status_text)
        updateNotes = findViewById(R.id.update_notes)
        btnUpdateProxy = findViewById(R.id.btn_update_proxy)
        updateProxyDomain = findViewById(R.id.update_proxy_domain)
        proxyStatusDot = findViewById(R.id.proxy_status_dot)
        proxyStatusText = findViewById(R.id.proxy_status_text)
        uiRenderer = SettingsUiRenderer(this)
        uiChannelWatcher = SettingsUiChannelWatcher(this)
        updateController = SettingsUpdateController(this)
        uiRenderer.refreshProxyRow()
        btnUpdateProxy.setOnClickListener {
            val enabled = UpdateEndpoint.proxyEnabled(this)
            UpdateEndpoint.setProxyEnabled(this, enabled)
            uiRenderer.refreshProxyRow()
            Timber.tag(UPDATE_LOG_TAG).i("下载代理开关：$enabled")
        }
        downloadProgress = findViewById(R.id.download_progress)

        logStatusDot = findViewById(R.id.log_status_dot)
        logStatusText = findViewById(R.id.log_status_text)

        btnCheckUpdate.setOnClickListener { updateController.onUpdateAction() }

        findViewById<Button>(R.id.btn_test_typing).setOnClickListener {
            startActivity(Intent(this, TestTypingActivity::class.java))
        }

        findViewById<Button>(R.id.btn_logs).setOnClickListener {
            startActivity(Intent(this, LogSettingsActivity::class.java))
        }

        findViewById<SettingsRootView>(R.id.settings_root).preImeKeyHandler = { handlePreImeKey(it) }

        imeTakeoverPrompt = ImeTakeoverPrompt(this)
        uiRenderer.applyState(UiState.IDLE)

        val statusFilter = IntentFilter(ACTION_INSTALL_STATUS)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(installStatusReceiver, statusFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(installStatusReceiver, statusFilter)
        }
    }

    override fun onDestroy() {
        destroyed = true
        ioGeneration++
        unregisterReceiver(installStatusReceiver)

        ioExecutor.shutdownNow()
        SettingsPackageReader.updateApkFile(this).delete()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        uiChannelWatcher.evaluateUiChannelInstallResult()

        uiRenderer.refreshLogStatusRow()

        imeTakeoverPrompt.refresh()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) imeTakeoverPrompt.refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        lastUiChannelDecision?.let { outState.putString(KEY_SAVED_UI_CHANNEL_DECISION, it.name) }
    }

    @Suppress("ReturnCount")
    private fun handlePreImeKey(event: KeyEvent): Boolean {
        if (lastImeShown == true) return false
        val route = SettingsKeyRouter.route(event.keyCode)

        if (event.action != KeyEvent.ACTION_DOWN) return route != SettingsKeyRouter.Route.PASS
        return when (route) {
            SettingsKeyRouter.Route.BACK -> {
                handleBackForExit("pre-IME")
                true
            }
            SettingsKeyRouter.Route.CONFIRM -> {
                val focused = window.decorView.findFocus()
                if (SettingsKeyRouter.confirmActivatesIme(focused) && focused is EditText) {
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                    val shown = imm?.showSoftInput(focused, InputMethodManager.SHOW_IMPLICIT) ?: false
                    Timber.tag(FOCUS_LOG_TAG).i("pre-IME CONFIRM：焦点在输入框 -> showSoftInput=$shown")
                } else {
                    focused?.performClick()
                }
                true
            }
            SettingsKeyRouter.Route.PASS -> false
            else -> {
                val root = window.decorView as? ViewGroup ?: return false
                val focused = root.findFocus() ?: return false
                FocusFinder.getInstance().findNextFocus(
                    root,
                    focused,
                    SettingsKeyRouter.focusDirection(route),
                )?.requestFocusFromTouch()
                true
            }
        }
    }

    private fun handleBackForExit(fromPath: String) {
        if (backExitGate.onBack(SystemClock.uptimeMillis()) == BackExitGate.Decision.EXIT) {
            Timber.tag(FOCUS_LOG_TAG).i("$fromPath BACK：二次返回退出设置页")
            finish()
        } else {
            Timber.tag(FOCUS_LOG_TAG).i("$fromPath BACK：首击提示（二次退出窗口开启）")
            Toast.makeText(this, R.string.back_exit_hint, Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        handleBackForExit("默认 BACK")
    }

    private companion object {
        const val UPDATE_LOG_TAG = "UpdateCheck"

        const val FOCUS_LOG_TAG = "SettingsFocus"

        const val PREFS_UI_INSTALL = "update_ui_install"
        const val KEY_UI_INSTALL_BEFORE_CODE = "before_code"

        const val KEY_SAVED_UI_CHANNEL_DECISION = "ui_channel_decision"

        const val ACTION_INSTALL_STATUS = "com.sofatype.ime.action.INSTALL_STATUS"
    }
}

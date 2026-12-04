package com.sofatype.ime

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.sofatype.ime.remote.RemoteInputServerManager
import com.sofatype.ime.remote.RemoteReentryFocusPolicy

class SofatypeImeService : InputMethodService() {

    private companion object {

        const val HIDE_DELAY_MS = 120L

        const val SHOW_GUARD_MS = 800L

        const val WAKE_GUARD_MS = 500L

        const val DICT_ASSET_PATH = "dict/pinyin_dict.bin"

        const val DICT_HIGH_FREQ_ASSET_PATH = "dict/pinyin_dict_highfreq.bin"

        const val DICT_HOT_ASSET_PATH = "dict/hotwords.bin"
    }

    // NOTE: 服务壳只留生命周期与组件装配（组合根）；主链职责见同包各组件（路由 / 装配 / 远程 / 状态渲染 / 候选栏）。

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreate() {
        super.onCreate()
        ImeTrace.d("onCreate")

        pinyinEngineLoader.startPreload()
    }

    private val session = KeyboardSession()

    private val showGuard = ImeShowGuard(SHOW_GUARD_MS, WAKE_GUARD_MS)

    private val pinyinEngineLoader: PinyinEngineLoader by lazy {
        PinyinEngineLoader(
            assets = PinyinEngineAssets(
                openAsset = assets::open,
                fullAssetPath = DICT_ASSET_PATH,
                highFreqAssetPath = DICT_HIGH_FREQ_ASSET_PATH,
                hotAssetPaths = listOf(DICT_HOT_ASSET_PATH),
            ),
            onEngineReady = { scope, entryCount ->
                ImeTrace.d("pinyin engine ready scope=$scope entryCount=$entryCount")
            },
            onLoadFailure = { scope, error ->
                ImeTrace.d("pinyin engine load failed scope=$scope reason=${error.javaClass.simpleName}")
            },

            alwaysLog = { message -> ImeTrace.w(message) },
        )
    }

    private val pinyinQueryController = PinyinQueryController { pinyinEngineLoader }

    private val composer = ChineseComposer(pinyinQueryController::query)

    private val faceRenderer = KeyFaceRenderer({ this }, session)

    private val keyViewFactory = KeyViewFactory(this, session) { view ->
        faceRenderer.applyStateKeyAppearance(view)
    }

    private val gridBinder = KeyboardGridBinder(this, keyViewFactory, session)

    private val candidateChipFactory = CandidateChipFactory({ this })

    private val candidatesBarController = CandidatesBarController({ this }, session, composer, candidateChipFactory)

    private val remoteModeController = RemoteModeController(
        { this },
        session,
        composer,
        inputConnection = { currentInputConnection },
        startRemote = { RemoteInputServerManager.start(this) },
        stopRemote = { RemoteInputServerManager.stop() },
    )

    private val remoteModeRenderer = RemoteModeRenderer(this, session, remoteModeController, candidatesBarController)

    private val inputSessionController = InputSessionController(
        session,
        composer,
        candidatesBarController,
        inputConnection = { currentInputConnection },
        refocusAfterBarHidden = { focusMoveHandler.refocusKeyboardAfterBarHidden() },
    )

    private val deleteRepeatController = DeleteRepeatController(session, inputSessionController)

    private val focusMoveHandler = FocusMoveHandler(
        session,
        candidatesBarController,
        rebuildKeys = { viewAssembler.rebuildOnModeChange() },
    )

    private val keyActionExecutor = KeyActionExecutor(
        session,
        composer,
        inputSessionController,
        candidatesBarController,
        faceRenderer,
        ExecutionHooks(
            rebuildKeys = { viewAssembler.rebuildOnModeChange() },
            hideAfterDispatch = { hideDispatchController.hideAfterKeyDispatch() },
        ),
    )

    private val hideDispatchController = HideDispatchController(
        showGuard,
        session,
        hideDelayMs = HIDE_DELAY_MS,
        requestHideSelf = { requestHideSelf(0) },
    )

    private val viewAssembler = KeyboardViewAssembler(
        this,
        session,
        composer,
        gridBinder,
        candidatesBarController,
        AssemblyViews(
            remoteModeRenderer = remoteModeRenderer,
            remoteModeController = remoteModeController,
            requestHideSelf = { requestHideSelf(0) },
        ),
    )

    private val keyEventRouter = KeyEventRouter(
        session,
        KeyRoutingChain(
            inputSessionController = inputSessionController,
            deleteRepeatController = deleteRepeatController,
            focusMoveHandler = focusMoveHandler,
            keyActionExecutor = keyActionExecutor,
        ),
        KeyRoutingRemoteGate(
            remoteModeController = remoteModeController,
            remoteRunning = { RemoteInputServerManager.isRunning() },
            pairedSessionActive = { RemoteInputServerManager.hasPairedSession() },
            remoteReentryFocusPolicy = session.remoteReentryFocusPolicy,
        ),
        KeyRoutingGuards(
            showGuard = showGuard,
            isInputViewShown = { isInputViewShown() },
            confirmWakeSessionActive = {
                currentInputEditorInfo?.let { info ->
                    getCurrentInputStarted() && info.inputType != EditorInfo.TYPE_NULL
                } == true
            },
        ),
        KeyRoutingWindowOps(
            requestHideSelf = { requestHideSelf(0) },
            requestShowSelf = { requestShowSelf(0) },
            showWindow = { showWindow(it) },
        ),
    )

    init {
        keyViewFactory.onKeyClick = { key -> keyActionExecutor.execute(key) }
        candidateChipFactory.onChipClick = { word -> inputSessionController.selectCandidate(word) }
    }

    override fun onCreateInputView(): View = viewAssembler.createInputView()

    override fun onDestroy() {
        ImeTrace.d("onDestroy")
        deleteRepeatController.onServiceDestroyed()
        RemoteInputServerManager.onPairingStateChanged = null
        RemoteInputServerManager.onRemoteTextChanged = null
        RemoteInputServerManager.onCommitRequested = null
        RemoteInputServerManager.onRemoteIdleExpired = null
        super.onDestroy()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        composer.reset()
        session.candidateReturnKey = null

        ImeTrace.d("onStartInputView restarting=$restarting")
        if (RemoteInputServerManager.isRunning()) {
            when (session.remoteReentryFocusPolicy.resolveOnShow()) {
                RemoteReentryFocusPolicy.ReentryFocus.NONE ->

                    ImeTrace.d("onStartInputView keep-alive re-entry -> no default focus（决策 64）")
                RemoteReentryFocusPolicy.ReentryFocus.EXIT_BUTTON -> {
                    remoteModeController.restoreRemoteExitFocusability()
                    session.keyboardView?.post {
                        remoteModeController.remoteExitButton?.requestFocus(View.FOCUS_DOWN)
                    }
                }
            }
            return
        }
        candidatesBarController.refreshCandidatesBar()
        session.keyboardView?.post {
            session.keyViews[session.navigator.initialKey()]?.requestFocus()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val ev = event ?: return super.onKeyDown(keyCode, event)
        session.candidateLoadStartMs = SystemClock.uptimeMillis()
        PerfTrace.markKeyDown()
        try {
            val handled = keyEventRouter.dispatchKeyDown(
                keyCode,
                KeyEventInfo(ev.action, ev.repeatCount),
                superFallback = { super.onKeyDown(keyCode, ev) },
            )
            if (handled) PerfTrace.endKeyFeedbackOnDraw(session.keyboardView)
            return handled
        } finally {
            session.candidateLoadStartMs = -1L
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean =
        keyEventRouter.onKeyUp(keyCode, event != null) {
            super.onKeyUp(keyCode, event)
        }

    override fun onShowInputRequested(flags: Int, configChange: Boolean): Boolean {
        if (showGuard.shouldVetoShowRequest(SystemClock.uptimeMillis())) {
            ImeTrace.d("show request vetoed flags=$flags（收起后显示抑制窗内）")
            return false
        }
        return super.onShowInputRequested(flags, configChange)
    }

    override fun onWindowShown() {
        super.onWindowShown()
        val now = SystemClock.uptimeMillis()
        val firstShow = !session.windowShown
        session.windowShown = true
        if (!firstShow) return
        val rehide = showGuard.shouldRehideOnShown(now)
        if (rehide) {
            ImeTrace.d("onWindowShown within hide guard -> re-hide（收起后迟到显示兜底）")
        } else {
            ImeTrace.d("onWindowShown（arm wake guard）")
        }
        showGuard.onWindowShown(now)
        if (rehide) requestHideSelf(0)
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        session.windowShown = false
        deleteRepeatController.cancelDeleteRepeat()
    }
}

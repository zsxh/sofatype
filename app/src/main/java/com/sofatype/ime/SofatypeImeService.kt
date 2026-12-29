package com.sofatype.ime

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import com.sofatype.ime.hotword.DoubanHistoryRoundFetcher
import com.sofatype.ime.hotword.DoubanPageFetcher
import com.sofatype.ime.hotword.DoubanPageParser
import com.sofatype.ime.hotword.DoubanRoundFetcher
import com.sofatype.ime.hotword.DoubanSearchParser
import com.sofatype.ime.hotword.DoubanSource
import com.sofatype.ime.hotword.MovieHistoryCoordinator
import com.sofatype.ime.hotword.MovieHistoryRefresher
import com.sofatype.ime.hotword.MovieHistoryStateStore
import com.sofatype.ime.hotword.MovieHotwordCoordinator
import com.sofatype.ime.hotword.MovieHotwordRefresher
import com.sofatype.ime.hotword.MovieHotwordScheduler
import com.sofatype.ime.hotword.MovieHotwordStateStore
import com.sofatype.ime.hotword.MoviePoolStore
import com.sofatype.ime.hotword.MovieTitleAnnotator
import com.sofatype.ime.remote.RemoteInputServerManager
import com.sofatype.ime.remote.RemoteReentryFocusPolicy
import java.io.File
import kotlin.random.Random
import kotlin.random.nextLong

class SofatypeImeService : InputMethodService() {

    private companion object {

        const val HIDE_DELAY_MS = 120L

        const val SHOW_GUARD_MS = 800L

        const val WAKE_GUARD_MS = 500L

        const val DICT_ASSET_PATH = "dict/pinyin_dict.bin"

        const val DICT_HIGH_FREQ_ASSET_PATH = "dict/pinyin_dict_highfreq.bin"

        const val DICT_HOT_ASSET_PATH = "dict/hotwords.bin"

        const val MOVIE_POOL_FILE_NAME = "hotword-movie-pool.txt"

        const val MOVIE_STATE_FILE_NAME = "hotword-movie-state.txt"

        const val MOVIE_HISTORY_POOL_FILE_NAME = "hotword-movie-history.txt"

        const val MOVIE_HISTORY_STATE_FILE_NAME = "hotword-movie-history-state.txt"
    }

    // NOTE: 服务壳只留生命周期与组件装配（组合根）；主链职责见同包各组件（路由 / 装配 / 远程 / 状态渲染 / 候选栏）。

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreate() {
        super.onCreate()
        ImeTrace.d("onCreate")

        pinyinEngineLoader.startPreload()
        movieHotwordCoordinator.maybeFetch()
        movieHistoryCoordinator.maybeFetch()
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
                hotRuntimeData = { MoviePoolStore(File(filesDir, MOVIE_POOL_FILE_NAME)).readAsDictData() },
                historyRuntimeData = {
                    MoviePoolStore(File(filesDir, MOVIE_HISTORY_POOL_FILE_NAME)).readAsDictData()
                },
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

    // NOTE: 影视热词外部源（T115）：onCreate 与每次键盘拉起惰性检查落盘时间戳，到期轮次后台拉取落盘，成功后经 rebuild() 原子换装。
    private val movieHotwordCoordinator: MovieHotwordCoordinator by lazy {
        MovieHotwordCoordinator(
            stateStore = MovieHotwordStateStore(File(filesDir, MOVIE_STATE_FILE_NAME)),
            scheduler = MovieHotwordScheduler(
                BuildConfig.HOTWORD_FETCH_INTERVAL_HOURS,
                nowMs = { System.currentTimeMillis() },
            ),
            fetchRound = {
                DoubanRoundFetcher(
                    fetchBody = { url -> DoubanPageFetcher().fetch(url) },
                    parsePage = DoubanPageParser::parse,
                    applyDelayMs = { delay -> Thread.sleep(delay) },
                    pageGapMs = { Random.nextLong(DoubanSource.PAGE_GAP_MS) },
                    collectionGapMs = { Random.nextLong(DoubanSource.COLLECTION_GAP_MS) },
                ).fetchAll()
            },
            refresher = {
                MovieHotwordRefresher(
                    store = MoviePoolStore(File(filesDir, MOVIE_POOL_FILE_NAME)),
                    annotatorProvider = {
                        pinyinEngineLoader.fullDictSnapshot()?.let { mainDict -> MovieTitleAnnotator(mainDict) }
                    },
                )
            },
            rebuild = { pinyinEngineLoader.rebuild() },
        )
    }

    // NOTE: 影视历史高分（T122）：onCreate 与每次键盘拉起检查各类完成标记，未完成类后台串行采样采集，逐类成功落独立历史池后经 rebuild() 原子换装；4 类全完成后不再请求。
    private val movieHistoryCoordinator: MovieHistoryCoordinator by lazy {
        MovieHistoryCoordinator(
            stateStore = MovieHistoryStateStore(File(filesDir, MOVIE_HISTORY_STATE_FILE_NAME)),
            fetchPending = { completed ->
                DoubanHistoryRoundFetcher(
                    fetchBody = { url -> DoubanPageFetcher().fetch(url) },
                    parseCollectionPage = DoubanPageParser::parse,
                    parseSearchPage = DoubanSearchParser::parse,
                    applyDelayMs = { delay -> Thread.sleep(delay) },
                    requestGapMs = { Random.nextLong(DoubanSource.HISTORY_REQUEST_GAP_MS) },
                    categoryGapMs = { Random.nextLong(DoubanSource.HISTORY_CATEGORY_GAP_MS) },
                ).fetchPending(completed)
            },
            refresher = {
                MovieHistoryRefresher(
                    store = MoviePoolStore(File(filesDir, MOVIE_HISTORY_POOL_FILE_NAME)),
                    annotatorProvider = {
                        pinyinEngineLoader.fullDictSnapshot()?.let { mainDict -> MovieTitleAnnotator(mainDict) }
                    },
                )
            },
            rebuild = { pinyinEngineLoader.rebuild() },
        )
    }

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
        movieHotwordCoordinator.maybeFetch()
        movieHistoryCoordinator.maybeFetch()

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

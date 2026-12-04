package com.sofatype.ime

import android.content.Context
import android.view.inputmethod.InputConnection
import java.lang.reflect.Proxy
class KeyRoutingHarness(
    var inputViewShown: Boolean = true,
    var wakeSessionActive: Boolean = false,
    var remoteRunning: Boolean = false,
    var pairedSessionActive: Boolean = false,
) {

    val trace = mutableListOf<String>()

    val session = KeyboardSession()

    val showGuard = ImeShowGuard(800, 500)

    val noContext: () -> Context = { throw UnsupportedOperationException("harness 不触 Android 上下文") }

    val composer = ChineseComposer { emptyList() }

    val faceRenderer = KeyFaceRenderer(noContext, session)

    val chipFactory = CandidateChipFactory(noContext)

    val candidatesBarController = CandidatesBarController(noContext, session, composer, chipFactory)

    var currentIc: InputConnection? = null

    val remoteModeController = RemoteModeController(
        noContext,
        session,
        composer,
        inputConnection = { currentIc },
        startRemote = { com.sofatype.ime.remote.RemoteInputServer.StartResult.Failed("harness") },
        stopRemote = { trace.add("remoteExitRequested") },
    )

    val inputSessionController = InputSessionController(
        session,
        composer,
        candidatesBarController,
        inputConnection = { currentIc },
        refocusAfterBarHidden = {},
    )

    val deleteRepeatController = DeleteRepeatController(session, inputSessionController)

    val focusMoveHandler = FocusMoveHandler(session, candidatesBarController, {})

    val keyActionExecutor = KeyActionExecutor(
        session,
        composer,
        inputSessionController,
        candidatesBarController,
        faceRenderer,
        ExecutionHooks(
            rebuildKeys = {},
            hideAfterDispatch = { trace.add("hideAfterDispatch") },
        ),
    )

    var superDownResult = false

    var superUpResult = false

    val router = KeyEventRouter(
        session,
        KeyRoutingChain(
            inputSessionController = inputSessionController,
            deleteRepeatController = deleteRepeatController,
            focusMoveHandler = focusMoveHandler,
            keyActionExecutor = keyActionExecutor,
        ),
        KeyRoutingRemoteGate(
            remoteModeController = remoteModeController,
            remoteRunning = { remoteRunning },
            pairedSessionActive = { pairedSessionActive },
            remoteReentryFocusPolicy = session.remoteReentryFocusPolicy,
        ),
        KeyRoutingGuards(
            showGuard = showGuard,
            isInputViewShown = { inputViewShown },
            confirmWakeSessionActive = { wakeSessionActive },
        ),
        KeyRoutingWindowOps(
            requestHideSelf = { trace.add("requestHideSelf") },
            requestShowSelf = { trace.add("requestShowSelf") },
            showWindow = { trace.add("showWindow") },
        ),
    )

    fun dispatchDown(keyCode: Int, action: Int = 0, repeatCount: Int = 0): Boolean =
        router.dispatchKeyDown(keyCode, KeyEventInfo(action, repeatCount), superFallback = {
            trace.add("superKeyDown")
            superDownResult
        })

    fun dispatchUp(keyCode: Int, eventPresent: Boolean = true): Boolean =
        router.onKeyUp(keyCode, eventPresent, superFallback = {
            trace.add("superKeyUp")
            superUpResult
        })

    fun fakeInputConnection(): InputConnection = Proxy.newProxyInstance(
        InputConnection::class.java.classLoader,
        arrayOf(InputConnection::class.java),
    ) { _, method, _ ->
        trace.add("ic.${method.name}")
        when (method.returnType) {
            java.lang.Boolean.TYPE -> true
            java.lang.Integer.TYPE -> 0
            else -> null
        }
    } as InputConnection

    fun resetTrace() {
        trace.clear()
    }
}

package com.sofatype.ime.remote

import android.content.Context
import android.os.Handler
import android.os.Looper
import timber.log.Timber
import java.util.concurrent.Executors

@Suppress("StaticFieldLeak")
object RemoteInputServerManager {
    internal const val TAG = "RemoteInputServer"

    internal const val REPLACED_MESSAGE = "{\"type\":\"${PairingSession.MSG_REPLACED}\"}"

    internal const val DISCONNECT_NETWORK_REBUILD_MESSAGE =
        "{\"type\":\"${PairingSession.MSG_DISCONNECT}\",\"reason\":\"${PairingSession.REASON_NETWORK_REBUILD}\"}"

    internal const val CLOSE_NORMAL_EXIT = 1000

    private const val DISCONNECT_TV_EXIT_MESSAGE =
        "{\"type\":\"${PairingSession.MSG_DISCONNECT}\",\"reason\":\"${PairingSession.REASON_TV_EXIT}\"}"

    @Volatile
    internal var server: RemoteInputServer? = null

    @Volatile
    internal var addressText: String? = null

    internal val tokens = PairingTokenStore()

    internal val pairedSessions = PairedSessionRegistry()

    internal val sessionControls = HashMap<PairingSession, PairedConnection>()

    internal val teardown = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "sofatype-remote-teardown").apply { isDaemon = true }
    }

    @Volatile
    internal var stopping = false

    @Volatile
    internal var exitRequested = false

    internal val remoteBuffer = RemoteTextBuffer(PairingSession.DEFAULT_CHAR_LIMIT)

    internal val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var onPairingStateChanged: (() -> Unit)? = null

    @Volatile
    var onRemoteTextChanged: ((String?) -> Unit)? = null

    @Volatile
    var onCommitRequested: ((String) -> Boolean)? = null

    @Volatile
    var onRemoteIdleExpired: (() -> Unit)? = null

    internal val pairingEvents = RemotePairingEvents(this)

    internal val idleWatch = RemoteIdleWatch(this)

    internal val networkWatcher = RemoteNetworkWatcher(this)

    private val sessionFactory = RemoteSessionFactory(this)

    fun isRunning(): Boolean = server?.isRunning == true

    fun addressUrl(): String? {
        val addr = addressText
        val port = server?.port
        return if (addr != null && port != null) "http://$addr:$port/" else null
    }

    fun pairingUrl(): String? = pairingEvents.pairingUrlText

    fun hasPairedSession(): Boolean = pairedSessions.hasPairedSession

    fun remoteTextSnapshot(): String? = remoteBuffer.text.takeIf { it.isNotEmpty() }

    fun start(context: Context): RemoteInputServer.StartResult {
        synchronized(this) {
            exitRequested = false
        }
        return startInternal(context)
    }

    internal fun startInternal(context: Context): RemoteInputServer.StartResult {
        synchronized(this) {
            if (isRunning()) {
                return RemoteInputServer.StartResult.Failed("服务已在运行（${addressUrl()}）")
            }
            val address = RemoteAddressResolver.resolveLanAddress(context)
            if (address == null) {
                val reason = "未找到可绑定的局域网 IPv4 接口"
                Timber.tag(TAG).w("启动失败：$reason")
                return RemoteInputServer.StartResult.Failed(reason)
            }
            tokens.issue()
            pairingEvents.resetPairedState()
            pairingEvents.resetDisconnectNotice()
            exitRequested = false
            RemoteMainPageStore.invalidate()
            val tvName = RemoteAddressResolver.resolveTvName()

            val outcome = sessionFactory.resolvePortAndServer(address, tvName, context)
            val instance = outcome.server
            if (instance == null) {
                val reason = (outcome.assignment as? PortAssignment.Failed)?.reason ?: "端口分配失败（未知原因）"
                Timber.tag(TAG).w("启动失败：$reason")
                return RemoteInputServer.StartResult.Failed(reason)
            }
            when (outcome.assignment) {
                is PortAssignment.Reused ->
                    Timber.tag(TAG).i("端口复用命中：${outcome.port}（决策 63 持久化端口，跨停服 / 进程重启保留）")
                is PortAssignment.Randomized ->
                    Timber.tag(TAG).i(
                        outcome.assignment.previousPort
                            ?.let { "持久化端口 $it 被占，动态段换新随机端口：${outcome.port}（已持久化新值）" }
                            ?: "首次启动动态段随机取得端口：${outcome.port}（已持久化，后续轮复用）",
                    )
                else -> Unit
            }
            server = instance
            addressText = address.hostAddress
            pairingEvents.pairingUrlText = "http://${address.hostAddress}:${outcome.port}/?token=${tokens.peek()}"
            networkWatcher.attachContext(context.applicationContext)
            networkWatcher.register(context.applicationContext)

            idleWatch.armIdleExit(System.currentTimeMillis())

            Timber.tag(TAG).i("远程输入服务已启动：${addressUrl()}；配对地址：${pairingEvents.pairingUrlText}（WS 端点同端口 /ws）")

            mainHandler.post { onPairingStateChanged?.invoke() }
            return RemoteInputServer.StartResult.Started(outcome.port)
        }
    }

    fun stop(): Boolean {
        val notifyTarget: PairedConnection?
        synchronized(this) {
            exitRequested = true
            if (server == null || stopping) return false
            stopping = true
            notifyTarget = pairedSessions.currentConnection()
        }
        if (notifyTarget == null) {
            stopNow()
            return true
        }
        teardown.execute {
            runCatching { notifyTarget.sender.send(DISCONNECT_TV_EXIT_MESSAGE) }
            runCatching { notifyTarget.close(CLOSE_NORMAL_EXIT) }
            stopNow()
        }
        return true
    }

    internal fun stopNow() {
        synchronized(this) {
            stopping = false

            networkWatcher.clearRebuildAfterNetworkLoss()
            pairingEvents.resetDisconnectNotice()
            networkWatcher.release()
            val instance = server ?: return
            server = null
            addressText = null
            pairingEvents.clearPairingUrl()
            tokens.clear()
            pairedSessions.clear()
            sessionControls.clear()
            pairingEvents.resetPairedState()
            idleWatch.cancelIdleExit()
            idleWatch.cancelConnectedIdleWatch()
            instance.stop()
            Timber.tag(TAG).i("远程输入服务已停止，监听已关闭，配对 token 已作废")

            remoteBuffer.clear()
            mainHandler.post { onRemoteTextChanged?.invoke(null) }
            mainHandler.post { onPairingStateChanged?.invoke() }
        }
    }
}

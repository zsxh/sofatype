package com.sofatype.ime.remote

import com.sofatype.ime.PerfTrace
import timber.log.Timber

private const val DISCONNECT_NOTICE_MS = 3_000L

internal class RemotePairingEvents(private val manager: RemoteInputServerManager) {

    @Volatile
    var pairingUrlText: String? = null

    @Volatile
    var pairedClientCode: ClientCode? = null
        private set

    private val clientCodes = ClientCodeRegistry()

    @Volatile
    private var pairedDeviceName: String? = null

    @Volatile
    private var pairedDeviceKey: String? = null

    @Volatile
    private var disconnectNoticeUntil = 0L

    val isDisconnectNoticeActive: Boolean
        get() = disconnectNoticeUntil > System.currentTimeMillis()

    fun resetPairedState() {
        pairedDeviceName = null
        pairedDeviceKey = null
        pairedClientCode = null
        clientCodes.unpin()
    }

    fun resetDisconnectNotice() {
        disconnectNoticeUntil = 0
    }

    fun clearPairingUrl() {
        pairingUrlText = null
    }

    fun onPaired(session: PairingSession, deviceName: String?, deviceType: DeviceType, deviceKey: String?) {
        synchronized(manager) {
            if (!manager.isRunning()) return
            val connection = manager.sessionControls[session] ?: return
            val replaced = manager.pairedSessions.attach(session, connection)
            replaced?.let { old ->
                Timber.tag(RemoteInputServerManager.TAG).i("新设备配对成功，顶替旧连接")
                runCatching { old.sender.send(RemoteInputServerManager.REPLACED_MESSAGE) }
                runCatching { old.close(PairingSession.CLOSE_REPLACED) }
            }
            val addr = manager.addressText
            val port = manager.server?.port
            if (addr != null && port != null) {
                val token = manager.tokens.issue()
                pairingUrlText = "http://$addr:$port/?token=$token"
                Timber.tag(RemoteInputServerManager.TAG).i("配对 token 已滚动签发，二维码内容更新")
            }

            pairedClientCode = clientCodes.issue(deviceKey, deviceType, System.currentTimeMillis())
            pairedDeviceKey = deviceKey
            clientCodes.pin(deviceKey)
            pairedDeviceName = deviceName
            manager.idleWatch.cancelIdleExit()
            manager.idleWatch.markRemoteActivity()
        }
        manager.mainHandler.post { manager.onPairingStateChanged?.invoke() }
    }

    fun onPairedConnectionAttached(
        session: PairingSession,
        sender: WsMessageSender,
        close: (Int) -> Unit,
    ) {
        synchronized(manager) {
            manager.sessionControls[session] = PairedConnection(sender, close)
        }
    }

    fun onPairedSessionClosed(session: PairingSession) {
        val cleared = synchronized(manager) {
            manager.sessionControls.remove(session)
            manager.pairedSessions.detachIfCurrent(session)
        }
        if (cleared) {
            resetPairedState()
            manager.remoteBuffer.clear()
            Timber.tag(RemoteInputServerManager.TAG).i("已配对连接断开，回等待扫码态（配对码仍有效）")

            manager.idleWatch.armIdleExit(System.currentTimeMillis())

            manager.idleWatch.cancelConnectedIdleWatch()
            manager.mainHandler.post {
                val noticeUntil = System.currentTimeMillis() + DISCONNECT_NOTICE_MS
                disconnectNoticeUntil = noticeUntil
                manager.mainHandler.post { manager.onRemoteTextChanged?.invoke(null) }
                manager.mainHandler.post { manager.onPairingStateChanged?.invoke() }
                manager.mainHandler.postDelayed({
                    if (disconnectNoticeUntil == noticeUntil) {
                        disconnectNoticeUntil = 0
                        manager.mainHandler.post { manager.onPairingStateChanged?.invoke() }
                    }
                }, DISCONNECT_NOTICE_MS)
            }
        }
    }

    fun onRemoteInput(text: String) {
        manager.idleWatch.markRemoteActivity()
        clientCodes.touch(pairedDeviceKey, System.currentTimeMillis())
        val stored = manager.remoteBuffer.set(text)
        manager.mainHandler.post { manager.onRemoteTextChanged?.invoke(stored) }
    }

    fun onRemoteClear() {
        manager.idleWatch.markRemoteActivity()
        clientCodes.touch(pairedDeviceKey, System.currentTimeMillis())
        manager.remoteBuffer.clear()
        manager.mainHandler.post { manager.onRemoteTextChanged?.invoke(null) }
    }

    fun onRemoteCommit(text: String, ack: (Boolean) -> Unit) {
        PerfTrace.markRemoteCommitFrame()
        manager.idleWatch.markRemoteActivity()
        clientCodes.touch(pairedDeviceKey, System.currentTimeMillis())
        manager.mainHandler.post {
            val ok = manager.onCommitRequested?.invoke(text) ?: false
            val aftermath = RemoteCommitAftermath.of(ok)
            manager.teardown.execute {
                ack(aftermath.acknowledge)
                if (aftermath.clearRemoteBuffer) {
                    manager.remoteBuffer.clear()
                    manager.mainHandler.post { manager.onRemoteTextChanged?.invoke(null) }
                }
                if (aftermath.stopService) {
                    manager.stop()
                }
            }
        }
    }
}

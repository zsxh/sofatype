package com.sofatype.ime.remote

import com.sofatype.ime.BuildConfig
import timber.log.Timber

internal class RemoteIdleWatch(private val manager: RemoteInputServerManager) {

    private val idlePolicy = RemoteIdlePolicy()

    private var idleJob: Runnable? = null

    private val connectedIdlePolicy = RemoteConnectedIdlePolicy()

    private var connectedIdleJob: Runnable? = null

    fun armIdleExit(idleSinceMs: Long) {
        manager.mainHandler.post {
            if (!manager.isRunning()) return@post
            idlePolicy.onIdleStarted(idleSinceMs)
            idleJob?.let { manager.mainHandler.removeCallbacks(it) }
            val job = object : Runnable {
                override fun run() {
                    onIdleDeadlineReached(this)
                }
            }
            idleJob = job
            manager.mainHandler.postDelayed(job, idlePolicy.idleTimeoutMs)
        }
    }

    fun cancelIdleExit() {
        manager.mainHandler.post {
            idlePolicy.onIdleEnded()
            idleJob?.let { manager.mainHandler.removeCallbacks(it) }
            idleJob = null
        }
    }

    fun markRemoteActivity() {
        manager.mainHandler.post {
            if (!manager.isRunning()) return@post
            connectedIdlePolicy.onActivity(System.currentTimeMillis())
            if (!manager.pairedSessions.hasPairedSession) return@post
            scheduleConnectedIdleCheck(connectedIdlePolicy.connectedIdleTimeoutMs)
        }
    }

    fun cancelConnectedIdleWatch() {
        manager.mainHandler.post {
            connectedIdlePolicy.onSessionEnded()
            connectedIdleJob?.let { manager.mainHandler.removeCallbacks(it) }
            connectedIdleJob = null
        }
    }

    fun debugConnectedIdleExpire() {
        if (!BuildConfig.DEBUG) {
            Timber.tag(RemoteInputServerManager.TAG).w("已连接无活动模拟入口仅 debug 构建可用（决策 21）")
            return
        }
        manager.mainHandler.post {
            if (!manager.isRunning() || !manager.pairedSessions.hasPairedSession) {
                Timber.tag(RemoteInputServerManager.TAG).i("已连接无活动模拟忽略：无已配对会话")
                return@post
            }
            connectedIdlePolicy.onActivity(System.currentTimeMillis() - connectedIdlePolicy.connectedIdleTimeoutMs)
            scheduleConnectedIdleCheck(0L)
        }
    }

    private fun onIdleDeadlineReached(job: Runnable) {
        if (idleJob !== job) return
        idleJob = null
        if (!idlePolicy.shouldExit(System.currentTimeMillis())) return
        val paired = synchronized(manager) { manager.pairedSessions.hasPairedSession }
        if (!manager.isRunning() || paired) return
        Timber.tag(RemoteInputServerManager.TAG).i("远程模式空闲超时（无手机连接），自动退出并收起键盘")
        manager.stop()
        manager.mainHandler.post { manager.onRemoteIdleExpired?.invoke() }
    }

    private fun scheduleConnectedIdleCheck(delayMs: Long) {
        connectedIdleJob?.let { manager.mainHandler.removeCallbacks(it) }
        val job = object : Runnable {
            override fun run() {
                onConnectedIdleDeadlineReached(this)
            }
        }
        connectedIdleJob = job
        manager.mainHandler.postDelayed(job, delayMs)
    }

    private fun onConnectedIdleDeadlineReached(job: Runnable) {
        if (connectedIdleJob !== job) return
        connectedIdleJob = null
        if (!connectedIdlePolicy.shouldExit(System.currentTimeMillis())) return
        val paired = synchronized(manager) { manager.pairedSessions.hasPairedSession }
        if (!manager.isRunning() || !paired) return
        Timber.tag(RemoteInputServerManager.TAG).i("已连接无活动超时（决策 59），自动退出并收起键盘")
        manager.stop()
        manager.mainHandler.post { manager.onRemoteIdleExpired?.invoke() }
    }
}

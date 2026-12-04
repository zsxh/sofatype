package com.sofatype.ime.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import com.sofatype.ime.BuildConfig
import timber.log.Timber

internal class RemoteNetworkWatcher(private val manager: RemoteInputServerManager) {

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @Volatile
    private var rebuilding = false

    @Volatile
    private var rebuildAfterNetworkLoss = false

    @Volatile
    private var watcherContext: Context? = null

    fun attachContext(appContext: Context) {
        watcherContext = appContext
    }

    fun register(appContext: Context) {
        if (networkCallback != null) return
        val connectivity = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onLost(network: Network) {
                synchronized(manager) {
                    if (manager.server != null && !manager.stopping) rebuildAfterNetworkLoss = true
                }
            }

            override fun onAvailable(network: Network) {
                handleNetworkMaybeChanged()
            }

            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
                handleNetworkMaybeChanged()
            }
        }
        val request = android.net.NetworkRequest.Builder()
            .addCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            connectivity.registerNetworkCallback(request, callback)
            networkCallback = callback
            Timber.tag(RemoteInputServerManager.TAG).i("网络变化监听已注册（运行期生效，停止即解注册）")
        } catch (_: Exception) {
            networkCallback = null
            Timber.tag(RemoteInputServerManager.TAG).w("网络变化监听注册失败（降级为无自动重建）")
        }
    }

    fun unregisterNetworkWatcher() {
        val callback = networkCallback ?: return
        networkCallback = null
        val context = watcherContext ?: return
        val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { connectivity.unregisterNetworkCallback(callback) }
    }

    fun release() {
        unregisterNetworkWatcher()
        watcherContext = null
    }

    fun clearRebuildAfterNetworkLoss() {
        rebuildAfterNetworkLoss = false
    }

    fun handleNetworkMaybeChanged() {
        val context = watcherContext ?: return
        val shouldRebuild = synchronized(manager) {
            if (manager.server == null || manager.stopping || rebuilding) return
            val lost = rebuildAfterNetworkLoss
            rebuildAfterNetworkLoss = false
            val currentAddress = RemoteAddressResolver.resolveLanAddress(context)?.hostAddress
            lost || (currentAddress != null && currentAddress != manager.addressText)
        }
        if (shouldRebuild) rebuildForNetworkChange()
    }

    fun rebuildForNetworkChange() {
        val context = watcherContext ?: return
        synchronized(manager) {
            if (manager.server == null || manager.stopping || rebuilding) return
            rebuilding = true
        }
        val notifyTarget: PairedConnection? = synchronized(manager) { manager.pairedSessions.currentConnection() }
        Timber.tag(RemoteInputServerManager.TAG).i("检测到网络变化，重建远程输入服务并刷新二维码")
        manager.teardown.execute {
            runCatching {
                if (notifyTarget != null) {
                    runCatching {
                        notifyTarget.sender.send(RemoteInputServerManager.DISCONNECT_NETWORK_REBUILD_MESSAGE)
                    }
                    runCatching { notifyTarget.close(RemoteInputServerManager.CLOSE_NORMAL_EXIT) }
                }
                manager.stopNow()
                val restart = synchronized(manager) { !manager.exitRequested }
                if (restart) {
                    when (val result = manager.startInternal(context)) {
                        is RemoteInputServer.StartResult.Started -> {
                            val url = manager.addressUrl()
                            val pairingUrl = manager.pairingEvents.pairingUrlText
                            Timber.tag(RemoteInputServerManager.TAG)
                                .i("网络变化重建完成：$url；配对地址：$pairingUrl（二维码已刷新）")
                        }
                        is RemoteInputServer.StartResult.Failed ->
                            Timber.tag(RemoteInputServerManager.TAG).w("网络变化重建失败：${result.reason}")
                    }
                } else {
                    Timber.tag(RemoteInputServerManager.TAG).i("网络变化重建取消：远程输入已被退出")
                }
            }
            synchronized(manager) { rebuilding = false }
        }
    }

    fun debugNetworkChange() {
        if (!BuildConfig.DEBUG) {
            Timber.tag(RemoteInputServerManager.TAG).w("网络变化模拟入口仅 debug 构建可用（决策 21）")
            return
        }
        synchronized(manager) {
            if (manager.server == null || manager.stopping) {
                Timber.tag(RemoteInputServerManager.TAG).i("网络变化模拟忽略：服务未运行")
                return
            }
            rebuildAfterNetworkLoss = true
        }
        handleNetworkMaybeChanged()
    }
}

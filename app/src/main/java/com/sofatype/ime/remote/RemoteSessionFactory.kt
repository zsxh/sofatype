package com.sofatype.ime.remote

import android.content.Context
import timber.log.Timber
import java.net.InetAddress

internal class RemoteSessionFactory(private val manager: RemoteInputServerManager) {

    internal class PortBindOutcome(
        val assignment: PortAssignment,
        val server: RemoteInputServer?,
        val port: Int,
    )

    fun resolvePortAndServer(address: InetAddress, tvName: String, context: Context): PortBindOutcome {
        var startedServer: RemoteInputServer? = null
        var startedPort = -1
        val assignment = RemotePortPolicy(RemoteServicePortStore(context)).resolve { candidate ->
            val attemptServer = buildRemoteInputServer(address, tvName, context, candidate)
            when (val result = attemptServer.start()) {
                is RemoteInputServer.StartResult.Started -> {
                    startedServer = attemptServer
                    startedPort = result.port
                    PortBindAttempt.Bound(result.port)
                }
                is RemoteInputServer.StartResult.Failed ->
                    if (result.portInUse) {
                        PortBindAttempt.Occupied
                    } else {
                        PortBindAttempt.Unavailable(result.reason)
                    }
            }
        }
        return PortBindOutcome(assignment, startedServer, startedPort)
    }

    private fun buildRemoteInputServer(
        address: InetAddress,
        tvName: String,
        context: Context,
        requestedPort: Int,
    ): RemoteInputServer =
        RemoteInputServer(
            address,
            requestedPort,
            wsDelegateFactory = {
                lateinit var session: PairingSession
                session = PairingSession(
                    tokens = manager.tokens,
                    tvName = tvName,
                    listener = PairingSessionListener(
                        onInput = manager.pairingEvents::onRemoteInput,
                        onClear = manager.pairingEvents::onRemoteClear,
                        onCommit = manager.pairingEvents::onRemoteCommit,
                        onPaired = { deviceName, deviceType, deviceKey ->
                            manager.pairingEvents.onPaired(session, deviceName, deviceType, deviceKey)
                        },
                        onPairedSessionClosed = { manager.pairingEvents.onPairedSessionClosed(session) },
                    ),
                    hooks = PairingSessionHooks(
                        logEvent = { Timber.tag(RemoteInputServerManager.TAG).i(it) },
                        onConnectionAttached = { sender, close ->
                            manager.pairingEvents.onPairedConnectionAttached(session, sender, close)
                        },
                        pairingUrlProvider = { manager.pairingEvents.pairingUrlText },
                        clientCodeProvider = { manager.pairingEvents.pairedClientCode?.text },
                    ),
                )
                session
            },
            mainPageProvider = { RemoteMainPageStore.loadMainPage(context) },
        )
}

private class RemoteServicePortStore(context: Context) : RemotePortPersistence {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): Int? = prefs.getInt(KEY_SERVICE_PORT, -1).takeIf { it > 0 }

    override fun write(port: Int) {
        prefs.edit().putInt(KEY_SERVICE_PORT, port).apply()
    }

    private companion object {
        const val PREFS_NAME = "remote_service_prefs"
        const val KEY_SERVICE_PORT = "service_port"
    }
}

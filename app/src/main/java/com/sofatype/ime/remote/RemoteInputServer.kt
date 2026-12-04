package com.sofatype.ime.remote

import java.io.BufferedInputStream
import java.io.IOException
import java.net.BindException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList

interface WsSessionDelegate {

    fun onTextMessage(text: String): WsReply

    fun attachConnection(sender: WsMessageSender, close: (Int) -> Unit) {}

    fun onSessionClosed() {}
}

fun interface WsMessageSender {

    fun send(text: String): Boolean
}

sealed class WsReply {

    object None : WsReply()

    class Text(val text: String) : WsReply()

    class TextThenClose(val text: String, val closeCode: Int) : WsReply()
}

class RemoteInputServer(
    private val bindAddress: InetAddress,

    private val requestedPort: Int = 0,

    private val wsDelegate: WsSessionDelegate? = null,

    private val wsDelegateFactory: (() -> WsSessionDelegate)? = null,

    private val mainPageProvider: () -> ByteArray = { PlaceholderPage.HTML.toByteArray(StandardCharsets.UTF_8) },
) {
    sealed class StartResult {

        class Started(val port: Int) : StartResult()

        class Failed(val reason: String, val portInUse: Boolean = false) : StartResult()
    }

    private val lock = Any()
    private val connections = CopyOnWriteArrayList<Socket>()

    @Volatile
    private var running = false

    @Volatile
    private var boundPort: Int = -1

    private var listeningSocket: ServerSocket? = null

    @Volatile
    private var acceptThread: Thread? = null

    val isRunning: Boolean
        get() = synchronized(lock) { running }

    val port: Int?
        get() = synchronized(lock) { if (running) boundPort else null }

    fun start(): StartResult = synchronized(lock) {
        if (running) {
            return StartResult.Failed("服务已在运行（端口 $boundPort）")
        }
        val serverSocket = ServerSocket()
        try {
            serverSocket.setReuseAddress(true)
            serverSocket.bind(InetSocketAddress(bindAddress, requestedPort))
        } catch (e: BindException) {
            runCatching { serverSocket.close() }
            return StartResult.Failed(
                "绑定 ${bindAddress.hostAddress}:$requestedPort 失败（端口被占）：${e.message}",
                portInUse = true,
            )
        } catch (e: IOException) {
            runCatching { serverSocket.close() }
            return StartResult.Failed("绑定 ${bindAddress.hostAddress}:$requestedPort 失败：${e.message}")
        }
        listeningSocket = serverSocket
        boundPort = serverSocket.localPort
        running = true
        val thread = Thread({ acceptLoop(serverSocket) }, "sofatype-remote-accept")
        thread.isDaemon = true
        acceptThread = thread
        thread.start()
        return StartResult.Started(boundPort)
    }

    fun stop() {
        val socket: ServerSocket?
        val thread: Thread?
        synchronized(lock) {
            running = false
            boundPort = -1
            socket = listeningSocket
            listeningSocket = null
            thread = acceptThread
            acceptThread = null
        }

        closeQuietly(socket)
        for (connection in connections) {
            closeQuietly(connection)
        }
        connections.clear()
        if (thread != null && thread.isAlive) {
            try {
                thread.join(1_000)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    private fun acceptLoop(serverSocket: ServerSocket) {
        while (running) {
            val client = try {
                serverSocket.accept()
            } catch (_: IOException) {
                break
            }
            connections.add(client)
            val handler = Thread({ handleConnection(client) }, "sofatype-remote-conn")
            handler.isDaemon = true
            handler.start()
        }
        closeQuietly(serverSocket)
    }

    private fun handleConnection(client: Socket) {
        try {
            client.tcpNoDelay = true
            client.use { serve(it) }
        } catch (_: Exception) {
        } finally {
            connections.remove(client)
        }
    }

    private fun serve(socket: Socket) {
        val input = BufferedInputStream(socket.getInputStream())
        val output = socket.getOutputStream()
        val request = HttpRequestParser.parse(input)
        if (request == null) {
            output.write(
                HttpResponses.build(
                    "400 Bad Request",
                    "text/plain; charset=utf-8",
                    "请求格式错误".toByteArray(StandardCharsets.UTF_8),
                ),
            )
            output.flush()
            return
        }

        val delegate = wsDelegateFactory?.invoke() ?: wsDelegate
        when (val route = HttpRouter.route(request, mainPageProvider)) {
            is RouteResult.Respond -> {
                output.write(route.bytes)
                output.flush()
            }
            RouteResult.UpgradeWebSocket -> WsConnection(input, output, socket).runUpgrade(request, delegate)
        }
    }

    private fun closeQuietly(target: AutoCloseable?) {
        if (target != null) runCatching { target.close() }
    }
}

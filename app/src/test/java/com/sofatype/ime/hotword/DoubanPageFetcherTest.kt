package com.sofatype.ime.hotword

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketException

class DoubanPageFetcherTest {

    private val loopback: InetAddress = InetAddress.getLoopbackAddress()

    private val servers = mutableListOf<CapturingServer>()

    @After
    fun tearDown() {
        servers.forEach { it.stop() }
    }

    private class CapturedRequest(val path: String, val headers: Map<String, String>)

    private class CapturingServer(private val statusLine: String, private val body: ByteArray) {

        @Volatile
        var request: CapturedRequest? = null

        private val server = ServerSocket()

        private val thread: Thread

        init {
            server.bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
            server.soTimeout = 10_000
            thread = Thread {
                while (true) {
                    val socket = try {
                        server.accept()
                    } catch (expected: SocketException) {
                        return@Thread
                    }
                    try {
                        socket.use { s ->
                            s.soTimeout = 10_000
                            val reader = BufferedReader(
                                InputStreamReader(s.getInputStream(), Charsets.ISO_8859_1),
                            )
                            val requestLine = reader.readLine() ?: return@use
                            val headerMap = HashMap<String, String>()
                            while (true) {
                                val headerLine = reader.readLine()
                                if (headerLine.isNullOrEmpty()) break
                                val separator = headerLine.indexOf(':')
                                if (separator > 0) {
                                    headerMap[headerLine.substring(0, separator).trim().lowercase()] =
                                        headerLine.substring(separator + 1).trim()
                                }
                            }
                            request = CapturedRequest(
                                requestLine.split(" ").getOrNull(1) ?: "/",
                                headerMap,
                            )
                            val output = s.getOutputStream()
                            output.write(
                                (
                                    "HTTP/1.1 $statusLine\r\n" +
                                        "Content-Type: application/json\r\n" +
                                        "Content-Length: ${body.size}\r\n" +
                                        "Connection: close\r\n" +
                                        "\r\n"
                                    ).toByteArray(Charsets.ISO_8859_1),
                            )
                            output.write(body)
                            output.flush()
                        }
                    } catch (expected: IOException) {
                    }
                }
            }
            thread.isDaemon = true
            thread.start()
        }

        val port: Int get() = server.localPort

        fun stop() {
            server.close()
        }
    }

    private fun startServer(statusLine: String = "200 OK", body: ByteArray = ByteArray(0)): CapturingServer {
        val server = CapturingServer(statusLine, body)
        servers.add(server)
        return server
    }

    private fun url(port: Int, path: String): String = "http://${loopback.hostAddress}:$port$path"

    @Test
    fun `URL模板形状符合口径`() {
        assertEquals(
            "https://m.douban.com/rexxar/api/v2/subject_collection/tv_hot/items?start=50&count=50",
            DoubanSource.pageUrl("tv_hot", 50),
        )
        assertEquals(
            "https://m.douban.com/rexxar/api/v2/subject_collection/movie_hot_gaia/items?start=0&count=50",
            DoubanSource.pageUrl("movie_hot_gaia", 0),
        )
    }

    @Test
    fun `请求携带Referer与自有UA且响应体正确`() {
        val body = """{"total":233,"subject_collection_items":[]}"""
        val server = startServer(body = body.toByteArray(Charsets.UTF_8))
        val text = DoubanPageFetcher().fetch(url(server.port, "/rexxar/api/v2/subject_collection/tv_hot/items"))
        assertEquals(body, text)
        val request = server.request
        assertEquals("/rexxar/api/v2/subject_collection/tv_hot/items", request?.path)
        assertEquals(DoubanSource.REFERER, request?.headers?.get("referer"))
        assertEquals(DoubanSource.USER_AGENT, request?.headers?.get("user-agent"))
    }

    @Test
    fun `非2xx响应抛IOException并含状态码`() {
        val server = startServer("403 Forbidden")
        try {
            DoubanPageFetcher().fetch(url(server.port, "/rexxar/api/v2/subject_collection/tv_hot/items"))
            throw AssertionError("应抛出 IOException")
        } catch (e: IOException) {
            assertTrue(e.message!!.contains("403"))
        }
    }

    @Test
    fun `连接拒绝抛IOException`() {
        val socket = ServerSocket().also { it.bind(InetSocketAddress(loopback, 0)) }
        val port = socket.localPort
        socket.close()
        try {
            DoubanPageFetcher().fetch(url(port, "/rexxar/api/v2/subject_collection/tv_hot/items"))
            throw AssertionError("应抛出 IOException")
        } catch (expected: IOException) {
        }
    }
}

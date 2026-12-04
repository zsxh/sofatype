package com.sofatype.ime.remote

import java.io.BufferedInputStream
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.StandardCharsets

private const val PEER_CLOSE_WAIT_MS = 1_000L

private const val WRITE_ACK_TIMEOUT_MS = 2_000L

private const val PEER_CLOSE_READ_TIMEOUT_MS = 100

internal object WsFraming {

    internal fun validatedText(message: WsMessage): String {
        if (!isValidUtf8(message.payload)) {
            throw WsProtocolException(1007, "文本消息不是合法 UTF-8")
        }
        return String(message.payload, StandardCharsets.UTF_8)
    }

    internal fun validatedPayload(message: WsMessage): ByteArray {
        if (message.opcode == WsOpcode.TEXT && !isValidUtf8(message.payload)) {
            throw WsProtocolException(1007, "文本消息不是合法 UTF-8")
        }
        return message.payload
    }

    @Suppress("ComplexCondition")
    internal fun closeReplyPayload(payload: ByteArray): ByteArray {
        if (payload.isEmpty()) return ByteArray(0)
        if (payload.size == 1) throw WsProtocolException(1002, "CLOSE 帧负载长度非法（1 字节）")
        val code = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
        if (code < 1000 || code > 4999 || code == 1005 || code == 1006) {
            throw WsProtocolException(1002, "CLOSE 状态码非法：$code")
        }
        return byteArrayOf(payload[0], payload[1])
    }

    internal fun closeCodeBytes(code: Int): ByteArray =
        byteArrayOf(((code ushr 8) and 0xFF).toByte(), (code and 0xFF).toByte())

    private fun isValidUtf8(bytes: ByteArray): Boolean = try {
        StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes))
        true
    } catch (_: CharacterCodingException) {
        false
    }
}

internal class WsConnection(
    private val input: BufferedInputStream,
    private val output: java.io.OutputStream,
    private val socket: Socket,
) {

    fun runUpgrade(request: HttpRequest, delegate: WsSessionDelegate?) {
        output.write(WsHandshake.upgradeResponse(request.headers["sec-websocket-key"].orEmpty()))
        output.flush()

        val writer = ConnectionWriter(output)
        try {
            delegate?.attachConnection(
                { text -> writer.writeTextMessage(text) },
                { closeCode ->
                    runCatching {
                        writer.writeRaw(WsFrameCodec.encode(WsOpcode.CLOSE, WsFraming.closeCodeBytes(closeCode)))
                    }

                    runCatching { socket.close() }
                },
            )
            wsLoop(delegate, writer)
        } finally {
            writer.shutdown()

            delegate?.onSessionClosed()
        }
    }

    private fun wsLoop(delegate: WsSessionDelegate?, writer: ConnectionWriter) {
        val assembler = WsMessageAssembler()
        try {
            pumpWsFrames(delegate, writer, assembler)
        } catch (e: WsProtocolException) {
            runCatching {
                writer.writeRaw(WsFrameCodec.encode(WsOpcode.CLOSE, WsFraming.closeCodeBytes(e.closeCode)))
            }
        }
    }

    private fun pumpWsFrames(
        delegate: WsSessionDelegate?,
        writer: ConnectionWriter,
        assembler: WsMessageAssembler,
    ) {
        while (true) {
            val frame = WsFrameCodec.readFrom(input) ?: break
            val outcome = dispatchWsFrame(writer, delegate, assembler, frame)
            if (outcome == WsFrameOutcome.DONE_AFTER_PEER_CLOSE) {
                awaitPeerClose(socket)
                return
            }
            if (outcome == WsFrameOutcome.DONE) return
        }
    }

    private fun dispatchWsFrame(
        writer: ConnectionWriter,
        delegate: WsSessionDelegate?,
        assembler: WsMessageAssembler,
        frame: WsFrameData,
    ): WsFrameOutcome {
        when (frame.opcode) {
            WsOpcode.PING -> writer.writeRaw(WsFrameCodec.encode(WsOpcode.PONG, frame.payload))
            WsOpcode.PONG -> Unit
            WsOpcode.CLOSE -> {
                writer.writeRaw(WsFrameCodec.encode(WsOpcode.CLOSE, WsFraming.closeReplyPayload(frame.payload)))
                return WsFrameOutcome.DONE
            }
            else ->
                return if (handleWsDataMessage(writer, delegate, assembler, frame)) {
                    WsFrameOutcome.DONE_AFTER_PEER_CLOSE
                } else {
                    WsFrameOutcome.CONTINUE
                }
        }
        return WsFrameOutcome.CONTINUE
    }

    private fun handleWsDataMessage(
        writer: ConnectionWriter,
        delegate: WsSessionDelegate?,
        assembler: WsMessageAssembler,
        frame: WsFrameData,
    ): Boolean {
        val message = assembler.feed(frame) ?: return false
        when {
            delegate == null ->
                writer.writeRaw(WsFrameCodec.encode(message.opcode, WsFraming.validatedPayload(message)))
            message.opcode == WsOpcode.TEXT -> {
                val reply = delegate.onTextMessage(WsFraming.validatedText(message))
                if (reply is WsReply.Text || reply is WsReply.TextThenClose) {
                    writer.writeRaw(
                        WsFrameCodec.encode(
                            WsOpcode.TEXT,
                            replyText(reply).toByteArray(StandardCharsets.UTF_8),
                        ),
                    )
                }
                if (reply is WsReply.TextThenClose) {
                    writer.writeRaw(
                        WsFrameCodec.encode(WsOpcode.CLOSE, WsFraming.closeCodeBytes(reply.closeCode))
                    )
                    return true
                }
            }

            else -> Unit
        }
        return false
    }

    private fun replyText(reply: WsReply): String = when (reply) {
        is WsReply.Text -> reply.text
        is WsReply.TextThenClose -> reply.text
        WsReply.None -> ""
    }

    private fun awaitPeerClose(socket: Socket) {
        val deadline = System.currentTimeMillis() + PEER_CLOSE_WAIT_MS
        val previousTimeout = runCatching { socket.soTimeout }.getOrDefault(0)
        runCatching { socket.soTimeout = PEER_CLOSE_READ_TIMEOUT_MS }
        try {
            awaitPeerCloseUntil(deadline)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            runCatching { socket.soTimeout = previousTimeout }
        }
    }

    private fun awaitPeerCloseUntil(deadline: Long) {
        while (System.currentTimeMillis() < deadline) {
            if (peerSentClose()) return
            Thread.sleep(10)
        }
    }

    private fun peerSentClose(): Boolean {
        if (input.available() <= 0) return false
        val frame = try {
            WsFrameCodec.readFrom(input)
        } catch (_: java.io.IOException) {
            return true
        } ?: return true
        return frame.opcode == WsOpcode.CLOSE
    }

    private enum class WsFrameOutcome { CONTINUE, DONE, DONE_AFTER_PEER_CLOSE }

    private class ConnectionWriter(private val output: java.io.OutputStream) {
        private val executor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "sofatype-remote-writer").apply { isDaemon = true }
        }

        fun writeRaw(bytes: ByteArray) {
            executor.submit {
                output.write(bytes)
                output.flush()
            }.get()
        }

        fun writeTextMessage(text: String): Boolean = try {
            executor.submit {
                output.write(WsFrameCodec.encode(WsOpcode.TEXT, text.toByteArray(StandardCharsets.UTF_8)))
                output.flush()
            }.get(WRITE_ACK_TIMEOUT_MS, java.util.concurrent.TimeUnit.MILLISECONDS)
            true
        } catch (_: Exception) {
            false
        }

        fun shutdown() {
            executor.shutdownNow()
        }
    }
}

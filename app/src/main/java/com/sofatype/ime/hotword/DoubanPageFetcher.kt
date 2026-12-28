package com.sofatype.ime.hotword

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class DoubanPageFetcher(
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) {

    fun fetch(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Referer", DoubanSource.REFERER)
            conn.setRequestProperty("User-Agent", DoubanSource.USER_AGENT)
            val status = conn.responseCode
            if (status !in 200..299) throw IOException("HTTP $status")
            return conn.inputStream.use { input -> input.readBytes().toString(Charsets.UTF_8) }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {

        const val CONNECT_TIMEOUT_MS = 30_000

        const val READ_TIMEOUT_MS = 30_000
    }
}

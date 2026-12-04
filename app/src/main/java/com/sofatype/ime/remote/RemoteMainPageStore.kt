package com.sofatype.ime.remote

import android.content.Context
import timber.log.Timber

internal object RemoteMainPageStore {

    private const val TAG = "RemoteInputServer"

    private const val MAIN_PAGE_ASSET = "remote/index.html"

    @Volatile
    private var mainPageCache: ByteArray? = null

    fun invalidate() {
        mainPageCache = null
    }

    @Suppress("TooGenericExceptionCaught")
    fun loadMainPage(context: Context): ByteArray {
        mainPageCache?.let { return it }
        return try {
            context.assets.open(MAIN_PAGE_ASSET).use { input -> input.readBytes() }
                .also { mainPageCache = it }
        } catch (e: Exception) {
            Timber.tag(TAG).w("H5 页读取失败（${e.javaClass.simpleName}），回退占位页")
            PlaceholderPage.HTML.toByteArray(java.nio.charset.StandardCharsets.UTF_8)
        }
    }
}

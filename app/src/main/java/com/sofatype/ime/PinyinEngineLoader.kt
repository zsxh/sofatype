package com.sofatype.ime

import com.sofatype.pinyin.DictData
import com.sofatype.pinyin.DictFormat
import com.sofatype.pinyin.DictHotMerge
import com.sofatype.pinyin.PinyinEngine
import java.io.InputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class PinyinEngineAssets(
    val openAsset: (String) -> InputStream,
    val fullAssetPath: String,
    val highFreqAssetPath: String,
    val hotAssetPaths: List<String> = emptyList(),
    val hotRuntimeData: (() -> DictData?)? = null,
    val historyRuntimeData: (() -> DictData?)? = null,
)

class PinyinEngineLoader(
    private val assets: PinyinEngineAssets,
    private val threadFactory: (Runnable) -> Thread = { Thread(it, PRELOAD_THREAD_NAME) },
    private val onEngineReady: (scope: String, entryCount: Int) -> Unit = { _, _ -> },
    private val onLoadFailure: (scope: String, error: Throwable) -> Unit = { _, _ -> },
    private val alwaysLog: (String) -> Unit = {},
) {

    private val loadExecutor: ThreadPoolExecutor = ThreadPoolExecutor(
        1,
        1,
        EXECUTOR_IDLE_KEEP_ALIVE_MS,
        TimeUnit.MILLISECONDS,
        LinkedBlockingQueue(),
        threadFactory,
    ).apply { allowCoreThreadTimeOut(true) }

    @Volatile
    private var activeEngine: PinyinEngine? = null

    @Volatile
    private var fullReady: Boolean = false

    @Volatile
    private var fullData: DictData? = null

    fun engineForQuery(): PinyinEngine? = activeEngine

    fun fullDictSnapshot(): DictData? = fullData

    fun startPreload() {
        loadExecutor.execute { preloadSequence() }
    }

    fun rebuild() {
        loadExecutor.execute {
            val base = fullData
            if (base == null) {
                preloadSequence()
            } else {
                activateFullWithHot(base)
            }
        }
    }

    internal fun preloadSequence() {
        loadAndActivate(assets.highFreqAssetPath, SCOPE_HIGH_FREQ)
        loadAndActivate(assets.fullAssetPath, SCOPE_FULL)
        if (engineForQuery() == null) {
            alwaysLog(TERMINAL_FAILURE_MESSAGE)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    internal fun loadAndActivate(assetPath: String, scope: String) {
        val data = try {
            assets.openAsset(assetPath).use { DictFormat.read(it) }
        } catch (t: Throwable) {
            onLoadFailure(scope, t)
            alwaysLog(failureMessage(scope, t))
            null
        } ?: return
        if (scope == SCOPE_FULL) {
            fullData = data
            fullReady = true
            activateFullWithHot(data)
        } else if (fullReady) {
            return
        } else {
            val engine = PinyinEngine.fromData(data)
            activeEngine = engine
            onEngineReady(scope, engine.entryCount)
        }
    }

    private fun activateFullWithHot(base: DictData) {
        val hotDicts = loadHotDicts()
        val engine = if (hotDicts.isEmpty()) {
            PinyinEngine.fromData(base)
        } else {
            PinyinEngine.fromData(DictHotMerge.mergeBaseWithHot(base, hotDicts))
        }
        activeEngine = engine
        onEngineReady(SCOPE_FULL, engine.entryCount)
    }

    @Suppress("TooGenericExceptionCaught")
    private fun loadHotDicts(): List<DictData> {
        if (assets.hotAssetPaths.isEmpty() &&
            assets.hotRuntimeData == null &&
            assets.historyRuntimeData == null
        ) {
            return emptyList()
        }
        val loaded = ArrayList<DictData>(assets.hotAssetPaths.size + 2)
        loadRuntimeDict(assets.hotRuntimeData, loaded)
        loadRuntimeDict(assets.historyRuntimeData, loaded)
        for (path in assets.hotAssetPaths) {
            try {
                assets.openAsset(path).use { loaded.add(DictFormat.read(it)) }
            } catch (t: Throwable) {
                onLoadFailure(SCOPE_HOT, t)
                alwaysLog(failureMessage(SCOPE_HOT, t))
            }
        }
        return loaded
    }

    @Suppress("TooGenericExceptionCaught")
    private fun loadRuntimeDict(source: (() -> DictData?)?, loaded: MutableList<DictData>) {
        try {
            source?.invoke()?.let { loaded.add(it) }
        } catch (t: Throwable) {
            onLoadFailure(SCOPE_HOT, t)
            alwaysLog(failureMessage(SCOPE_HOT, t))
        }
    }

    companion object {

        const val SCOPE_HIGH_FREQ = "highfreq"

        const val SCOPE_FULL = "full"

        const val SCOPE_HOT = "hot"

        const val PRELOAD_THREAD_NAME = "PinyinEnginePreload"

        private const val EXECUTOR_IDLE_KEEP_ALIVE_MS = 30_000L

        internal const val TERMINAL_FAILURE_MESSAGE =
            "pinyin dict preload settled without engine (all segments failed)"

        internal fun failureMessage(scope: String, error: Throwable): String {
            val reason = error.message?.takeIf { it.isNotBlank() }
            return "pinyin dict load failed scope=$scope reason=${error.javaClass.simpleName}" +
                (reason?.let { ": $it" } ?: "")
        }
    }
}

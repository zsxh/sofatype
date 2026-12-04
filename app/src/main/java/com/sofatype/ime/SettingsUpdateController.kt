package com.sofatype.ime

import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import com.sofatype.ime.update.InstallChannel
import com.sofatype.ime.update.InstallChannels
import com.sofatype.ime.update.UpdateCheck
import com.sofatype.ime.update.UpdateCheckResult
import com.sofatype.ime.update.UpdateEndpoint
import com.sofatype.ime.update.UpdateFailureReason
import com.sofatype.ime.update.UpdateHttp
import com.sofatype.ime.update.UpdateRelease
import timber.log.Timber
import java.io.File

internal class SettingsUpdateController(private val activity: SettingsActivity) {

    fun onUpdateAction() {
        when (activity.uiState) {
            SettingsActivity.UiState.IDLE,
            SettingsActivity.UiState.UP_TO_DATE,
            SettingsActivity.UiState.INSTALL_SUBMITTED,
            SettingsActivity.UiState.INSTALL_SUCCESS,
            -> startCheck()
            SettingsActivity.UiState.NEWER -> startDownload()
            SettingsActivity.UiState.FAILED -> startCheck()
            SettingsActivity.UiState.CHECKING,
            SettingsActivity.UiState.DOWNLOADING,
            SettingsActivity.UiState.PREPARING_INSTALL,
            -> Unit
        }
    }

    fun startCheck() {
        activity.latestRelease = null
        val generation = ++activity.ioGeneration
        activity.lastPostedPercent = -1
        activity.uiRenderer.applyState(SettingsActivity.UiState.CHECKING)
        val candidates = UpdateEndpoint.candidates(activity)

        Timber.tag(UPDATE_LOG_TAG).i("手动检查发起 candidates=${candidates.size} 首选=${candidates.firstOrNull()?.url}")
        activity.ioExecutor.execute {
            val result = UpdateCheck.check(candidates, SettingsPackageReader.currentVersionName(activity)) { url ->
                Timber.tag(UPDATE_LOG_TAG).i("手动检查请求 url=$url")
                UpdateHttp.fetchText(url)
            }
            activity.uiChannelWatcher.postIfCurrent(generation) { onCheckResult(result) }
        }
    }

    fun onCheckResult(result: UpdateCheckResult) {
        Timber.tag(UPDATE_LOG_TAG).i("手动检查结果 ${UpdateFailureText.checkResultLabel(result)}")
        when (result) {
            is UpdateCheckResult.UpToDate -> {
                toast(activity.getString(R.string.toast_up_to_date))
                activity.uiRenderer.applyState(SettingsActivity.UiState.UP_TO_DATE)
            }
            is UpdateCheckResult.Newer -> {
                toast(activity.getString(R.string.toast_newer, result.release.tag))
                activity.latestRelease = result.release
                activity.updateNotes.text = result.release.notes
                activity.uiRenderer.applyState(SettingsActivity.UiState.NEWER)
            }
            is UpdateCheckResult.Failed -> {
                toast(activity.getString(R.string.failed_prefix_check) + UpdateFailureText.reasonText(activity, result))
                activity.uiRenderer.showFailed(R.string.failed_prefix_check, result)
            }
        }
    }

    @Suppress("EmptyCatchBlock", "SwallowedException")
    fun startDownload() {
        val release = activity.latestRelease ?: return
        val generation = ++activity.ioGeneration
        activity.lastPostedPercent = -1
        activity.uiRenderer.applyState(SettingsActivity.UiState.DOWNLOADING, progressBytes = 0, progressTotal = null)
        activity.ioExecutor.execute {
            try {
                val file = SettingsPackageReader.updateApkFile(activity)
                file.delete()
                UpdateHttp.downloadToFile(
                    url = release.apkUrl,
                    dest = file,
                    onProgress = { read, total ->
                        activity.uiChannelWatcher.postIfCurrent(generation) {
                            activity.uiRenderer.showProgress(read, total)
                        }
                    },
                    isCancelled = { generation != activity.ioGeneration || activity.destroyed },
                )

                activity.uiChannelWatcher.postIfCurrent(generation) { submitInstall(release, file) }
            } catch (e: UpdateHttp.CancelledException) {
            } catch (e: UpdateHttp.HttpException) {
                activity.uiChannelWatcher.postIfCurrent(generation) {
                    activity.uiRenderer.showFailed(R.string.failed_prefix_download, UpdateFailureText.wrap(e))
                }
            }
        }
    }

    fun submitInstall(release: UpdateRelease, file: File) {
        when (InstallChannels.channelFor(Build.VERSION.SDK_INT)) {
            InstallChannel.SESSION -> submitSessionInstall(file)
            InstallChannel.UI_INTENT -> activity.uiChannelWatcher.launchUiChannelInstall(release, file)
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun submitSessionInstall(file: File) {
        val generation = ++activity.ioGeneration
        activity.uiRenderer.applyState(SettingsActivity.UiState.PREPARING_INSTALL)
        activity.ioExecutor.execute {
            try {
                val installer = activity.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                val sessionId = installer.createSession(params)
                Timber.tag(UPDATE_LOG_TAG).i("安装会话创建 sessionId=$sessionId bytes=${file.length()}")
                installer.openSession(sessionId).use { session ->
                    file.inputStream().use { input ->
                        session.openWrite("sofatype_update", 0, file.length()).use { output ->
                            input.copyTo(output)
                            session.fsync(output)
                        }
                    }
                    val statusIntent = Intent(ACTION_INSTALL_STATUS).setPackage(activity.packageName)

                    val callbackFlags = if (Build.VERSION.SDK_INT >= 31) {
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    } else {
                        PendingIntent.FLAG_UPDATE_CURRENT
                    }
                    val callback = PendingIntent.getBroadcast(
                        activity,
                        sessionId,
                        statusIntent,
                        callbackFlags,
                    )
                    session.commit(callback.intentSender)
                    Timber.tag(UPDATE_LOG_TAG).i("安装会话已提交 sessionId=$sessionId")
                }
                file.delete()
                activity.uiChannelWatcher.postIfCurrent(generation) {
                    activity.uiRenderer.applyState(SettingsActivity.UiState.INSTALL_SUBMITTED)
                }
            } catch (e: Exception) {
                Timber.tag(UPDATE_LOG_TAG).i("安装会话失败：${e.javaClass.simpleName} ${e.message}")
                file.delete()
                activity.uiChannelWatcher.postIfCurrent(generation) {
                    activity.uiRenderer.showFailed(
                        R.string.failed_prefix_install,
                        UpdateCheckResult.Failed(UpdateFailureReason.INSTALL_PREPARE),
                    )
                }
            }
        }
    }

    private fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val UPDATE_LOG_TAG = "UpdateCheck"
        const val ACTION_INSTALL_STATUS = "com.sofatype.ime.action.INSTALL_STATUS"
    }
}

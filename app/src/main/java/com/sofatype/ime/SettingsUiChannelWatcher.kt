package com.sofatype.ime

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.sofatype.ime.update.UiInstallDecision
import com.sofatype.ime.update.UiInstallMarker
import com.sofatype.ime.update.UiInstallReceipt
import com.sofatype.ime.update.UpdateCheckResult
import com.sofatype.ime.update.UpdateFailureReason
import com.sofatype.ime.update.UpdateRelease
import timber.log.Timber
import java.io.File
import java.io.IOException

internal class SettingsUiChannelWatcher(private val activity: SettingsActivity) {

    fun evaluateUiChannelInstallResult() {
        activity.pendingUiChannelDecision?.let { saved ->
            restoreUiChannelDecision(saved)
            return
        }
        val beforeCode = readUiInstallMarker() ?: return
        clearUiInstallMarker()
        val afterCode = SettingsPackageReader.readVersionCode(activity)
        val decision = UiInstallReceipt.decisionFor(beforeCode, afterCode)
        Timber.tag(UPDATE_LOG_TAG).i(
            "UI 渠道结果判定 before=$beforeCode after=$afterCode decision=$decision",
        )
        SettingsPackageReader.updateApkFile(activity).delete()
        applyDecision(decision)
        scheduleHealRecreate()
    }

    fun restoreUiChannelDecision(decision: UiInstallDecision) {
        activity.pendingUiChannelDecision = null
        Timber.tag(UPDATE_LOG_TAG).i("UI 渠道判定终态自恢复 decision=$decision")
        applyDecision(decision)
    }

    fun applyDecision(decision: UiInstallDecision) {
        activity.lastUiChannelDecision = decision
        when (decision) {
            UiInstallDecision.UPDATED -> activity.uiRenderer.applyState(SettingsActivity.UiState.INSTALL_SUCCESS)
            UiInstallDecision.NOT_UPDATED ->
                activity.uiRenderer.showFailed(
                    R.string.failed_prefix_install,
                    UpdateCheckResult.Failed(UpdateFailureReason.UI_INSTALL_NOT_UPDATED),
                )
        }
    }

    fun scheduleHealRecreate() {
        activity.healRecreatePending = true
        activity.mainHandler.post {
            if (!activity.healRecreatePending || activity.destroyed) return@post
            activity.healRecreatePending = false
            Timber.tag(UPDATE_LOG_TAG).i("判定终态自愈：重建实例呈现（T50）")
            activity.recreate()
        }
    }

    fun writeUiInstallMarker(versionCodeBefore: Int) {
        activity.getSharedPreferences(PREFS_UI_INSTALL, Context.MODE_PRIVATE).edit()
            .putString(KEY_UI_INSTALL_BEFORE_CODE, UiInstallMarker.encode(versionCodeBefore))
            .apply()
    }

    fun clearUiInstallMarker() {
        activity.getSharedPreferences(PREFS_UI_INSTALL, Context.MODE_PRIVATE).edit()
            .remove(KEY_UI_INSTALL_BEFORE_CODE)
            .apply()
    }

    @Suppress("SetWorldReadable", "TooGenericExceptionCaught")
    fun launchUiChannelInstall(release: UpdateRelease, file: File) {
        val generation = ++activity.ioGeneration
        val beforeCode = SettingsPackageReader.readVersionCode(activity)
        activity.uiRenderer.applyState(SettingsActivity.UiState.PREPARING_INSTALL)
        activity.ioExecutor.execute {
            try {
                if (!file.setReadable(true, false)) {
                    throw IOException("安装器读权限放开失败")
                }
                Timber.tag(UPDATE_LOG_TAG).i(
                    "UI 渠道转交系统安装器 tag=${release.tag} bytes=${file.length()} beforeCode=$beforeCode",
                )
                postIfCurrent(generation) {
                    writeUiInstallMarker(beforeCode)
                    try {
                        activity.startActivity(uiChannelInstallIntent(file))
                    } catch (e: ActivityNotFoundException) {
                        clearUiInstallMarker()
                        Timber.tag(UPDATE_LOG_TAG).i("系统安装器缺失：${e.message}")
                        activity.uiRenderer.showFailed(
                            R.string.failed_prefix_install,
                            UpdateCheckResult.Failed(UpdateFailureReason.UI_INSTALL_NOT_UPDATED),
                        )
                        return@postIfCurrent
                    }
                    activity.uiRenderer.applyState(SettingsActivity.UiState.INSTALL_SUBMITTED)
                }
            } catch (e: Exception) {
                Timber.tag(UPDATE_LOG_TAG).i("UI 渠道安装准备失败：${e.javaClass.simpleName} ${e.message}")
                postIfCurrent(generation) {
                    activity.uiRenderer.showFailed(
                        R.string.failed_prefix_install,
                        UpdateCheckResult.Failed(UpdateFailureReason.INSTALL_PREPARE),
                    )
                }
            }
        }
    }

    fun postIfCurrent(generation: Int, update: () -> Unit) {
        activity.mainHandler.post {
            if (generation == activity.ioGeneration && !activity.destroyed) update()
        }
    }

    @Suppress("DEPRECATION")
    private fun uiChannelInstallIntent(file: File): Intent =
        Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setData(Uri.fromFile(file))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun readUiInstallMarker(): Int? =
        UiInstallMarker.decode(
            activity.getSharedPreferences(PREFS_UI_INSTALL, Context.MODE_PRIVATE)
                .getString(KEY_UI_INSTALL_BEFORE_CODE, null),
        )

    private companion object {
        const val UPDATE_LOG_TAG = "UpdateCheck"
        const val PREFS_UI_INSTALL = "update_ui_install"
        const val KEY_UI_INSTALL_BEFORE_CODE = "before_code"
    }
}

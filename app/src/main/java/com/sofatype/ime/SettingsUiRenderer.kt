package com.sofatype.ime

import android.view.View
import com.sofatype.ime.debug.DebugLogStore
import com.sofatype.ime.update.UpdateCheckResult
import com.sofatype.ime.update.UpdateEndpoint

internal class SettingsUiRenderer(private val activity: SettingsActivity) {

    fun applyState(
        state: SettingsActivity.UiState,
        progressBytes: Long? = null,
        progressTotal: Long? = null,
    ) {
        activity.uiState = state
        applyUpdateNotes(state)
        applyProgressVisibility(state)
        applyStateUi(state, progressBytes, progressTotal)
    }

    fun applyUpdateNotes(state: SettingsActivity.UiState) {
        activity.latestRelease?.let { release ->
            if (state == SettingsActivity.UiState.NEWER || state == SettingsActivity.UiState.DOWNLOADING) {
                activity.updateNotes.text = release.notes
                activity.updateNotes.visibility = View.VISIBLE
            } else {
                activity.updateNotes.visibility = View.GONE
            }
        } ?: run { activity.updateNotes.visibility = View.GONE }
    }

    private fun applyProgressVisibility(state: SettingsActivity.UiState) {
        activity.statusRow.visibility =
            if (state == SettingsActivity.UiState.IDLE) View.GONE else View.VISIBLE
        activity.downloadProgress.visibility =
            if (state == SettingsActivity.UiState.DOWNLOADING) View.VISIBLE else View.GONE
    }

    private fun applyStateUi(
        state: SettingsActivity.UiState,
        progressBytes: Long?,
        progressTotal: Long?,
    ) {
        when (state) {
            SettingsActivity.UiState.IDLE -> Unit
            SettingsActivity.UiState.CHECKING -> {
                dot(R.drawable.bg_status_dot_idle)
                activity.statusText.text = activity.getString(R.string.status_checking)
                setButton(R.string.btn_check_update, enabled = false)
            }
            SettingsActivity.UiState.UP_TO_DATE -> {
                dot(R.drawable.bg_status_dot_success)
                activity.statusText.text = activity.getString(R.string.status_up_to_date)
                setButton(R.string.btn_check_update, enabled = true)
            }
            SettingsActivity.UiState.NEWER -> {
                dot(R.drawable.bg_status_dot_waiting)
                activity.latestRelease?.let {
                    activity.statusText.text = activity.getString(R.string.status_new_version, it.tag)
                }
                setButton(R.string.btn_download_update, enabled = true)
            }
            SettingsActivity.UiState.DOWNLOADING -> {
                dot(R.drawable.bg_status_dot_waiting)
                showProgress(progressBytes ?: 0, progressTotal)
                setButton(R.string.btn_download_update, enabled = false)
            }
            SettingsActivity.UiState.PREPARING_INSTALL -> {
                dot(R.drawable.bg_status_dot_waiting)
                activity.statusText.text = activity.getString(R.string.status_preparing_install)
                setButton(R.string.btn_download_update, enabled = false)
            }
            SettingsActivity.UiState.FAILED -> setButton(R.string.btn_retry, enabled = true)
            SettingsActivity.UiState.INSTALL_SUBMITTED -> {
                dot(R.drawable.bg_status_dot_success)
                activity.statusText.text = activity.getString(R.string.status_install_submitted)
                setButton(R.string.btn_check_update, enabled = true)
            }
            SettingsActivity.UiState.INSTALL_SUCCESS -> {
                dot(R.drawable.bg_status_dot_success)
                activity.statusText.text = activity.getString(R.string.status_install_success)
                setButton(R.string.btn_check_update, enabled = true)
            }
        }
    }

    fun showProgress(bytesRead: Long, totalBytes: Long?) {
        if (activity.uiState != SettingsActivity.UiState.DOWNLOADING) return
        activity.downloadProgress.isIndeterminate = totalBytes == null
        if (totalBytes != null && totalBytes > 0) {
            val percent = ((bytesRead * 100) / totalBytes).toInt().coerceIn(0, 100)
            if (percent != activity.lastPostedPercent) {
                activity.lastPostedPercent = percent
                activity.downloadProgress.progress = percent
                activity.statusText.text = activity.getString(R.string.status_downloading, percent)
            }
        } else {
            activity.statusText.text = activity.getString(R.string.status_downloading_indeterminate)
        }
    }

    fun refreshProxyRow() {
        val enabled = UpdateEndpoint.proxyEnabled(activity)
        activity.updateProxyDomain.text =
            if (enabled) UpdateEndpoint.primaryProxyHost() else activity.getString(R.string.update_proxy_direct)
        activity.proxyStatusDot.setBackgroundResource(
            if (enabled) R.drawable.bg_status_dot_success else R.drawable.bg_status_dot_idle,
        )
        activity.proxyStatusText.text =
            activity.getString(if (enabled) R.string.update_proxy_on else R.string.update_proxy_off)
    }

    fun refreshLogStatusRow() {
        val enabled = DebugLogStore.isEnabled
        activity.logStatusDot.setBackgroundResource(
            if (enabled) R.drawable.bg_status_dot_success else R.drawable.bg_status_dot_idle,
        )
        activity.logStatusText.text =
            activity.getString(if (enabled) R.string.log_status_on else R.string.log_status_off)
    }

    fun showFailed(prefixRes: Int, result: UpdateCheckResult.Failed) {
        activity.latestRelease = null
        applyState(SettingsActivity.UiState.FAILED)
        activity.statusDot.setBackgroundResource(R.drawable.bg_status_dot_error)
        activity.statusText.text = activity.getString(
            R.string.update_status_failed_fmt,
            activity.getString(prefixRes),
            UpdateFailureText.reasonText(activity, result),
        )
    }

    private fun dot(drawableRes: Int) {
        activity.statusDot.setBackgroundResource(drawableRes)
    }

    private fun setButton(textRes: Int, enabled: Boolean) {
        activity.btnCheckUpdate.setText(textRes)
        activity.btnCheckUpdate.isEnabled = enabled
        activity.btnCheckUpdate.contentDescription = activity.btnCheckUpdate.text.toString()
    }
}

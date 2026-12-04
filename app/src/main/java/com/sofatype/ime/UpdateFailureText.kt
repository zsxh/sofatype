package com.sofatype.ime

import android.content.Context
import com.sofatype.ime.update.UpdateCheckResult
import com.sofatype.ime.update.UpdateFailureReason
import com.sofatype.ime.update.UpdateHttp

internal object UpdateFailureText {

    fun checkResultLabel(result: UpdateCheckResult): String =
        when (result) {
            is UpdateCheckResult.UpToDate -> "result=UP_TO_DATE"
            is UpdateCheckResult.Newer -> "result=NEWER tag=${result.release.tag}"
            is UpdateCheckResult.Failed -> "result=FAILED reason=${result.reason} http=${result.httpStatus ?: "-"}"
        }

    fun reasonText(context: Context, result: UpdateCheckResult.Failed): String =
        when (result.reason) {
            UpdateFailureReason.EMPTY_ENDPOINT -> context.getString(R.string.reason_endpoint_empty)
            UpdateFailureReason.CHECK_NETWORK, UpdateFailureReason.DOWNLOAD_NETWORK ->
                result.httpStatus?.let { context.getString(R.string.reason_http, it) }
                    ?: context.getString(R.string.reason_network)
            UpdateFailureReason.CHECK_HTTP -> context.getString(R.string.reason_http, result.httpStatus ?: 0)
            UpdateFailureReason.PARSE -> context.getString(R.string.reason_parse)
            UpdateFailureReason.NO_APK_ASSET -> context.getString(R.string.reason_no_apk)
            UpdateFailureReason.DOWNLOAD_IO -> context.getString(R.string.reason_download_io)
            UpdateFailureReason.INSTALL_PREPARE -> context.getString(R.string.reason_install_prepare)
            UpdateFailureReason.INSTALL_COMMIT ->
                context.getString(R.string.reason_install_commit, result.httpStatus ?: -1)
            UpdateFailureReason.UI_INSTALL_NOT_UPDATED ->
                context.getString(R.string.reason_ui_install_not_updated)
        }

    fun wrap(e: UpdateHttp.HttpException): UpdateCheckResult.Failed =
        UpdateCheckResult.Failed(e.reason, e.httpStatus)
}

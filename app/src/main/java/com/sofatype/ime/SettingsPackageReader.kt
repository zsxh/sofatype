package com.sofatype.ime

import android.app.Activity
import java.io.File

internal object SettingsPackageReader {

    const val UPDATE_APK_NAME = "update_download.apk"

    fun readVersionText(activity: Activity): String {
        val info = activity.packageManager.getPackageInfo(activity.packageName, 0)
        return VersionFormatter.format(info.versionName)
    }

    @Suppress("DEPRECATION")
    fun currentVersionName(activity: Activity): String =
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty()

    @Suppress("DEPRECATION")
    fun readVersionCode(activity: Activity): Int =
        activity.packageManager.getPackageInfo(activity.packageName, 0).versionCode

    fun updateApkFile(activity: Activity): File = File(activity.cacheDir, UPDATE_APK_NAME)
}

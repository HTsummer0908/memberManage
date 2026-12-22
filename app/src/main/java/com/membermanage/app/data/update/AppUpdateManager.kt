package com.membermanage.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.membermanage.app.BuildConfig
import com.membermanage.app.domain.update.AppUpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File

class AppUpdateManager(
    private val context: Context,
    private val client: AppUpdateClient = AppUpdateClient(
        userAgent = "MemberManage-Android/${BuildConfig.VERSION_NAME}"
    )
) {
    val currentVersionName: String
        get() = BuildConfig.VERSION_NAME

    val currentVersionCode: Int
        get() = BuildConfig.VERSION_CODE

    val releasesPageUrl: String
        get() = client.releasesPageUrl

    private val updatesDir: File
        get() = File(context.cacheDir, "updates")

    suspend fun checkForUpdate(
        useMirror: Boolean,
        mirrorPrefix: String
    ): Result<AppUpdateInfo> = withContext(Dispatchers.IO) {
        runCatching {
            client.fetchLatestUpdate(
                localVersionName = currentVersionName,
                localVersionCode = currentVersionCode,
                useMirror = useMirror,
                mirrorPrefix = mirrorPrefix
            )
        }
    }

    suspend fun downloadApk(
        update: AppUpdateInfo,
        useMirror: Boolean,
        mirrorPrefix: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            client.downloadAndVerifyApk(
                update = update,
                updatesDir = updatesDir,
                useMirror = useMirror,
                mirrorPrefix = mirrorPrefix,
                onProgress = onProgress,
                isCancelled = { !isActive }
            )
        }
    }

    fun cleanupCache() {
        client.cleanupDirectory(updatesDir)
    }

    fun canInstallPackages(): Boolean {
        return context.packageManager.canRequestPackageInstalls()
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${BuildConfig.APPLICATION_ID}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun buildInstallPermissionIntent(): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun buildOpenBrowserIntent(url: String = releasesPageUrl): Intent {
        return Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

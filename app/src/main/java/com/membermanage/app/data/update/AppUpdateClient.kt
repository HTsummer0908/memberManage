package com.membermanage.app.data.update

import com.membermanage.app.domain.update.AppUpdateInfo
import com.membermanage.app.domain.update.MirrorUrlHelper
import com.membermanage.app.domain.update.UpdateJsonParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

class HttpStatusException(val statusCode: Int, message: String) : IOException(message)

class AppUpdateClient(
    val manifestUrl: String = DEFAULT_MANIFEST_URL,
    val apiUrl: String = DEFAULT_API_URL,
    val releasesPageUrl: String = DEFAULT_RELEASES_PAGE_URL,
    private val userAgent: String = "MemberManage-Android"
) {
    companion object {
        const val REPO_OWNER = "HTsummer0908"
        const val REPO_NAME = "memberManage"
        const val DEFAULT_RELEASES_PAGE_URL =
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
        const val DEFAULT_MANIFEST_URL =
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest/download/latest.json"
        const val DEFAULT_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

        private const val MAX_REDIRECTS = 5
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 12_000
    }

    fun fetchLatestUpdate(
        localVersionName: String,
        localVersionCode: Int,
        useMirror: Boolean,
        mirrorPrefix: String
    ): AppUpdateInfo {
        val effectiveManifestUrl = MirrorUrlHelper.applyMirror(manifestUrl, useMirror, mirrorPrefix)
        val manifestAttempt = runCatching {
            val raw = fetchText(effectiveManifestUrl, acceptHeader = "application/json")
            UpdateJsonParser.parseManifest(
                rawJson = raw,
                localVersionName = localVersionName,
                localVersionCode = localVersionCode,
                defaultHtmlUrl = releasesPageUrl
            )
        }
        manifestAttempt.onSuccess { return it }

        val manifestError = manifestAttempt.exceptionOrNull()
        // Fallback to GitHub REST API when latest.json does not exist yet (404),
        // or try direct GitHub when mirror fails cleanly.
        if (manifestError is HttpStatusException && manifestError.statusCode == 404) {
            val rawApi = fetchText(apiUrl, acceptHeader = "application/vnd.github+json")
            return UpdateJsonParser.parseGitHubReleaseApi(
                rawJson = rawApi,
                localVersionName = localVersionName,
                localVersionCode = localVersionCode,
                fallbackHtmlUrl = releasesPageUrl
            )
        }

        val apiFallback = runCatching {
            val rawApi = fetchText(apiUrl, acceptHeader = "application/vnd.github+json")
            UpdateJsonParser.parseGitHubReleaseApi(
                rawJson = rawApi,
                localVersionName = localVersionName,
                localVersionCode = localVersionCode,
                fallbackHtmlUrl = releasesPageUrl
            )
        }
        apiFallback.onSuccess { return it }

        if (useMirror) {
            val directManifestFallback = runCatching {
                val raw = fetchText(manifestUrl, acceptHeader = "application/json")
                UpdateJsonParser.parseManifest(
                    rawJson = raw,
                    localVersionName = localVersionName,
                    localVersionCode = localVersionCode,
                    defaultHtmlUrl = releasesPageUrl
                )
            }
            directManifestFallback.onSuccess { return it }
        }

        throw manifestError ?: IOException("检查更新失败")
    }

    fun downloadAndVerifyApk(
        update: AppUpdateInfo,
        updatesDir: File,
        useMirror: Boolean,
        mirrorPrefix: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        isCancelled: () -> Boolean = { false }
    ): File {
        if (!updatesDir.exists()) {
            updatesDir.mkdirs()
        }
        cleanupDirectory(updatesDir)

        val safeName = File(update.apkFileName.ifBlank { "MemberManage-${update.tagName}.apk" }).name
        val finalFile = File(updatesDir, safeName)
        val partFile = File(updatesDir, "$safeName.part")
        if (partFile.exists()) partFile.delete()
        if (finalFile.exists()) finalFile.delete()

        val targetUrl = MirrorUrlHelper.applyMirror(update.downloadUrl, useMirror, mirrorPrefix)
        val conn = openConnectionWithRedirects(targetUrl, acceptHeader = "application/octet-stream")
        try {
            val contentLength = conn.contentLengthLong
            val expectedTotal = if (update.apkSizeBytes > 0L) update.apkSizeBytes else contentLength
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            var lastReportedAt = 0L

            conn.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (isCancelled()) {
                            throw InterruptedException("已取消下载")
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportedAt >= 80L || (expectedTotal > 0L && downloaded >= expectedTotal)) {
                            lastReportedAt = now
                            onProgress(downloaded, expectedTotal)
                        }
                    }
                    output.flush()
                }
            }

            if (isCancelled()) {
                throw InterruptedException("已取消下载")
            }
            onProgress(downloaded, maxOf(expectedTotal, downloaded))

            if (update.apkSizeBytes > 0L && downloaded != update.apkSizeBytes) {
                throw IOException("安装包大小校验失败（预期 ${update.apkSizeBytes} 字节，实际 $downloaded 字节）")
            }
            if (update.apkSha256.isNotBlank()) {
                val actualSha = digest.digest().joinToString("") { b ->
                    "%02x".format(Locale.ROOT, b)
                }
                if (!actualSha.equals(update.apkSha256, ignoreCase = true)) {
                    throw SecurityException("安装包 SHA-256 校验未通过，文件可能已损坏，请重试")
                }
            }

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            return finalFile
        } catch (t: Throwable) {
            partFile.delete()
            finalFile.delete()
            throw t
        } finally {
            conn.disconnect()
        }
    }

    fun cleanupDirectory(updatesDir: File) {
        if (!updatesDir.exists() || !updatesDir.isDirectory) return
        updatesDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                f.delete()
            }
        }
    }

    private fun fetchText(urlString: String, acceptHeader: String): String {
        val conn = openConnectionWithRedirects(urlString, acceptHeader)
        try {
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            if (text.trimStart().startsWith("<")) {
                throw IOException("返回了非 JSON 网页内容（可能受代理拦截或网络认证页影响）")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun openConnectionWithRedirects(
        urlString: String,
        acceptHeader: String
    ): HttpURLConnection {
        var currentUrl = urlString
        for (hop in 0..MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", userAgent)
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw HttpStatusException(code, "重定向缺少目标地址")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }
            if (code !in 200..299) {
                conn.disconnect()
                val hint = when (code) {
                    403 -> "GitHub 请求频率受限（HTTP 403），可稍后重试或通过浏览查看"
                    404 -> "未找到发布文件（HTTP 404）"
                    else -> "服务器返回错误（HTTP $code）"
                }
                throw HttpStatusException(code, hint)
            }
            return conn
        }
        throw IOException("重定向次数过多")
    }
}

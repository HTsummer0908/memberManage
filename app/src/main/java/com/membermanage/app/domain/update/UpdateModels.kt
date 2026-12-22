package com.membermanage.app.domain.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

@Serializable
data class LatestReleaseManifest(
    val tagName: String,
    val versionCode: Int = 0,
    val versionName: String,
    val title: String = "",
    val publishedAt: String = "",
    val releaseNotes: String = "",
    val apkFileName: String = "",
    val apkSize: Long = 0L,
    val apkSha256: String = "",
    val downloadUrl: String
)

@Serializable
data class GitHubApiRelease(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val assets: List<GitHubApiAsset> = emptyList()
)

@Serializable
data class GitHubApiAsset(
    val name: String = "",
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

data class AppUpdateInfo(
    val tagName: String,
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val publishedAt: String,
    val releaseNotes: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val apkSha256: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val hasNewVersion: Boolean
)

data class UpdatePreferencesState(
    val autoCheckEnabled: Boolean = true,
    val useMirror: Boolean = false,
    val mirrorPrefix: String = MirrorUrlHelper.DEFAULT_MIRROR_PREFIX,
    val ignoredVersion: String = "",
    val lastSilentCheckAt: Long = 0L
)

sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : UpdateDownloadState
    data object Verifying : UpdateDownloadState
    data class ReadyToInstall(val filePath: String) : UpdateDownloadState
    data class Error(val message: String, val canRetryWithMirror: Boolean = false) : UpdateDownloadState
}

object VersionComparator {
    fun normalizeVersionName(raw: String): String {
        return raw.trim().removePrefix("v").removePrefix("V")
    }

    fun parseNumericSegments(version: String): List<Int> {
        val core = normalizeVersionName(version)
            .substringBefore('-')
            .substringBefore('+')
        if (core.isBlank()) return emptyList()
        return core.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun compareVersionNames(remote: String, local: String): Int {
        val r = parseNumericSegments(remote)
        val l = parseNumericSegments(local)
        val maxLen = maxOf(r.size, l.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv.compareTo(lv)
        }
        return 0
    }

    fun isNewerVersion(
        remoteVersionName: String,
        remoteVersionCode: Int,
        localVersionName: String,
        localVersionCode: Int
    ): Boolean {
        val nameCmp = compareVersionNames(remoteVersionName, localVersionName)
        if (nameCmp > 0) return true
        if (nameCmp < 0) return false
        return remoteVersionCode > 0 && localVersionCode > 0 && remoteVersionCode > localVersionCode
    }
}

object MirrorUrlHelper {
    const val DEFAULT_MIRROR_PREFIX = "https://ghfast.top/"

    val PRESET_MIRRORS = listOf(
        "https://ghfast.top/",
        "https://gh-proxy.com/",
        "https://ghproxy.net/"
    )

    fun normalizePrefix(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return if (withScheme.endsWith('/')) withScheme else "$withScheme/"
    }

    fun isValidPrefix(raw: String): Boolean {
        val normalized = normalizePrefix(raw)
        if (normalized.isBlank()) return false
        return (normalized.startsWith("https://") || normalized.startsWith("http://")) &&
            normalized.substringAfter("://").substringBefore('/').contains('.')
    }

    fun applyMirror(originalUrl: String, useMirror: Boolean, mirrorPrefix: String): String {
        if (!useMirror) return originalUrl
        val normalized = normalizePrefix(mirrorPrefix)
        if (normalized.isBlank() || originalUrl.startsWith(normalized, ignoreCase = true)) {
            return originalUrl
        }
        return "$normalized$originalUrl"
    }
}

object ReleaseNotesFormatter {
    fun formatForDisplay(rawNotes: String): String {
        if (rawNotes.isBlank()) return "暂无详细更新说明"
        return rawNotes
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { line ->
                val trimmed = line.trimEnd()
                when {
                    trimmed.startsWith("### ") -> trimmed.removePrefix("### ").trim()
                    trimmed.startsWith("## ") -> trimmed.removePrefix("## ").trim()
                    trimmed.startsWith("- ") -> "• ${trimmed.removePrefix("- ").trim()}"
                    trimmed.startsWith("* ") -> "• ${trimmed.removePrefix("* ").trim()}"
                    else -> trimmed
                }
            }
            .replace("`", "")
            .trim()
    }

    fun formatPublishedDate(rawIso: String): String {
        val trimmed = rawIso.trim()
        if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
            return trimmed.substring(0, 10)
        }
        return trimmed
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = bytes / 1024.0
            String.format(Locale.US, "%.0f KB", kb)
        }
    }
}

object UpdateJsonParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parseManifest(
        rawJson: String,
        localVersionName: String,
        localVersionCode: Int,
        defaultHtmlUrl: String
    ): AppUpdateInfo {
        val m = json.decodeFromString<LatestReleaseManifest>(rawJson)
        val cleanVersion = VersionComparator.normalizeVersionName(m.versionName.ifBlank { m.tagName })
        val tag = m.tagName.ifBlank { "v$cleanVersion" }
        val newer = VersionComparator.isNewerVersion(
            remoteVersionName = cleanVersion,
            remoteVersionCode = m.versionCode,
            localVersionName = localVersionName,
            localVersionCode = localVersionCode
        )
        return AppUpdateInfo(
            tagName = tag,
            versionCode = m.versionCode,
            versionName = cleanVersion,
            title = m.title.ifBlank { "MemberManage $tag" },
            publishedAt = m.publishedAt,
            releaseNotes = m.releaseNotes,
            apkFileName = m.apkFileName.ifBlank { "MemberManage-$tag-release.apk" },
            apkSizeBytes = m.apkSize,
            apkSha256 = m.apkSha256.trim().lowercase(Locale.ROOT),
            downloadUrl = m.downloadUrl,
            htmlUrl = defaultHtmlUrl,
            hasNewVersion = newer
        )
    }

    fun parseGitHubReleaseApi(
        rawJson: String,
        localVersionName: String,
        localVersionCode: Int,
        fallbackHtmlUrl: String
    ): AppUpdateInfo {
        val rel = json.decodeFromString<GitHubApiRelease>(rawJson)
        val cleanVersion = VersionComparator.normalizeVersionName(rel.tagName)
        val selectedAsset = rel.assets.firstOrNull {
            it.name.endsWith("-release.apk", ignoreCase = true)
        } ?: rel.assets.firstOrNull {
            it.name.endsWith(".apk", ignoreCase = true)
        } ?: throw IllegalStateException("该 Release 未附带 APK 安装包")

        val newer = VersionComparator.isNewerVersion(
            remoteVersionName = cleanVersion,
            remoteVersionCode = 0,
            localVersionName = localVersionName,
            localVersionCode = localVersionCode
        )
        return AppUpdateInfo(
            tagName = rel.tagName,
            versionCode = 0,
            versionName = cleanVersion,
            title = rel.name.ifBlank { "MemberManage ${rel.tagName}" },
            publishedAt = rel.publishedAt,
            releaseNotes = rel.body,
            apkFileName = selectedAsset.name,
            apkSizeBytes = selectedAsset.size,
            apkSha256 = "",
            downloadUrl = selectedAsset.browserDownloadUrl,
            htmlUrl = rel.htmlUrl.ifBlank { fallbackHtmlUrl },
            hasNewVersion = newer
        )
    }
}

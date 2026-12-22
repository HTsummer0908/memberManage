package com.membermanage.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.membermanage.app.domain.update.AppUpdateInfo
import com.membermanage.app.domain.update.MirrorUrlHelper
import com.membermanage.app.domain.update.ReleaseNotesFormatter
import com.membermanage.app.domain.update.UpdateDownloadState
import com.membermanage.app.domain.update.UpdatePreferencesState
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.SecondaryTeal

@Composable
fun UpdateCenterDialog(
    currentVersionName: String,
    updateInfo: AppUpdateInfo?,
    isChecking: Boolean,
    checkError: String?,
    downloadState: UpdateDownloadState,
    preferences: UpdatePreferencesState,
    onDismiss: () -> Unit,
    onRecheck: (useMirrorOverride: Boolean?) -> Unit,
    onStartDownload: (useMirrorOverride: Boolean?) -> Unit,
    onCancelDownload: () -> Unit,
    onInstallReadyApk: (String) -> Unit,
    onOpenBrowser: () -> Unit,
    onIgnoreVersion: (String) -> Unit,
    onToggleAutoCheck: (Boolean) -> Unit,
    onToggleMirror: (Boolean) -> Unit,
    onSaveMirrorPrefix: (String) -> Unit
) {
    var mirrorDraft by remember(preferences.mirrorPrefix) { mutableStateOf(preferences.mirrorPrefix) }
    var showAdvancedSettings by remember { mutableStateOf(false) }

    val mirrorDirty = mirrorDraft.trim() != preferences.mirrorPrefix.trim()
    val isMirrorInvalid = mirrorDraft.isNotBlank() && !MirrorUrlHelper.isValidPrefix(mirrorDraft)

    AlertDialog(
        onDismissRequest = {
            if (downloadState !is UpdateDownloadState.Downloading) {
                onDismiss()
            }
        },
        icon = {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null,
                tint = if (updateInfo?.hasNewVersion == true) SecondaryTeal else MaterialTheme.colorScheme.primary
            )
        },
        title = {
            val titleText = when {
                isChecking -> "正在检查更新"
                checkError != null -> "检查更新失败"
                updateInfo?.hasNewVersion == true -> "发现新版本 v${updateInfo.versionName}"
                updateInfo != null -> "当前已是最新版本"
                else -> "版本更新"
            }
            Text(text = titleText, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "当前已安装版本：v$currentVersionName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                when {
                    isChecking -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text(
                                text = if (preferences.useMirror) {
                                    "正在通过加速通道读取 GitHub Release..."
                                } else {
                                    "正在从 GitHub Release 获取最新版本信息..."
                                },
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    checkError != null -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ArrearsRed.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, ArrearsRed.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = checkError,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArrearsRed
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { onRecheck(null) }) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("重试")
                                    }
                                    if (!preferences.useMirror && preferences.mirrorPrefix.isNotBlank()) {
                                        Button(onClick = { onRecheck(true) }) {
                                            Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("加速重试")
                                        }
                                    } else if (preferences.useMirror) {
                                        Button(onClick = { onRecheck(false) }) {
                                            Text("直连重试")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    updateInfo != null -> {
                        val published = ReleaseNotesFormatter.formatPublishedDate(updateInfo.publishedAt)
                        val sizeText = ReleaseNotesFormatter.formatBytes(updateInfo.apkSizeBytes)
                        val metaLine = listOfNotNull(
                            "版本 ${updateInfo.tagName}",
                            published.takeIf { it.isNotBlank() }?.let { "发布 $it" },
                            sizeText.takeIf { updateInfo.apkSizeBytes > 0L }
                        ).joinToString(" · ")

                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (updateInfo.hasNewVersion) SecondaryTeal else IncomeGreen,
                            fontWeight = FontWeight.Medium
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "更新说明",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = ReleaseNotesFormatter.formatForDisplay(updateInfo.releaseNotes),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (updateInfo.apkSha256.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.VerifiedUser,
                                            contentDescription = null,
                                            tint = IncomeGreen,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "已启用 SHA-256 校验与固定签名保护",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        when (downloadState) {
                            is UpdateDownloadState.Downloading -> {
                                val total = downloadState.totalBytes
                                val downloaded = downloadState.downloadedBytes
                                val progress = if (total > 0L) {
                                    (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                } else null
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (progress != null) {
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text(
                                            text = "正在下载：${ReleaseNotesFormatter.formatBytes(downloaded)} / ${ReleaseNotesFormatter.formatBytes(total)} (${(progress * 100).toInt()}%)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                        Text(
                                            text = "正在下载：${ReleaseNotesFormatter.formatBytes(downloaded)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            UpdateDownloadState.Verifying -> {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    Text(
                                        text = "正在校验安装包 SHA-256 完整性...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryTeal
                                    )
                                }
                            }

                            is UpdateDownloadState.ReadyToInstall -> {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = IncomeGreen.copy(alpha = 0.1f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "安装包已就绪并校验通过，点击下方「立即安装」进行覆盖升级（保留全部本地数据）。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = IncomeGreen,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            is UpdateDownloadState.Error -> {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ArrearsRed.copy(alpha = 0.08f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "下载失败：${downloadState.message}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ArrearsRed
                                        )
                                        if (downloadState.canRetryWithMirror && preferences.mirrorPrefix.isNotBlank()) {
                                            OutlinedButton(onClick = { onStartDownload(true) }) {
                                                Text("开启加速通道重试下载")
                                            }
                                        } else if (!downloadState.canRetryWithMirror) {
                                            OutlinedButton(onClick = { onStartDownload(false) }) {
                                                Text("关闭加速并直连重试")
                                            }
                                        }
                                    }
                                }
                            }

                            UpdateDownloadState.Idle -> Unit
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                TextButton(
                    onClick = { showAdvancedSettings = !showAdvancedSettings },
                    modifier = Modifier.align(Alignment.Start)
                ) {
                    Text(if (showAdvancedSettings) "收起更新与加速设置 ▴" else "更新与 GitHub 加速设置 ▾")
                }

                if (showAdvancedSettings) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleAutoCheck(!preferences.autoCheckEnabled) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动静默检查新版本", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "每日最多检查 1 次，不影响离线记账",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.autoCheckEnabled,
                                onCheckedChange = onToggleAutoCheck
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleMirror(!preferences.useMirror) },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("使用 GitHub 加速镜像", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "下载后仍会核对官方 SHA-256 与固定签名",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.useMirror,
                                onCheckedChange = onToggleMirror
                            )
                        }

                        if (preferences.useMirror) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MirrorUrlHelper.PRESET_MIRRORS.forEach { preset ->
                                    val label = preset.removePrefix("https://").removeSuffix("/")
                                    FilterChip(
                                        selected = mirrorDraft.trim() == preset,
                                        onClick = {
                                            mirrorDraft = preset
                                            onSaveMirrorPrefix(preset)
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = mirrorDraft,
                                onValueChange = { mirrorDraft = it },
                                label = { Text("自定义加速前缀（如 https://gh-proxy.com/）") },
                                singleLine = true,
                                isError = isMirrorInvalid,
                                supportingText = if (isMirrorInvalid) {
                                    { Text("请输入有效域名（以 https:// 开头）") }
                                } else null,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (mirrorDirty && !isMirrorInvalid) {
                                OutlinedButton(
                                    onClick = { onSaveMirrorPrefix(MirrorUrlHelper.normalizePrefix(mirrorDraft)) },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("保存加速地址")
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenBrowser) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("浏览器打开")
                    }
                    if (updateInfo?.hasNewVersion == true && downloadState is UpdateDownloadState.Idle) {
                        TextButton(onClick = { onIgnoreVersion(updateInfo.versionName) }) {
                            Text("忽略此版")
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                downloadState is UpdateDownloadState.ReadyToInstall -> {
                    Button(onClick = { onInstallReadyApk(downloadState.filePath) }) {
                        Text("立即安装")
                    }
                }
                downloadState is UpdateDownloadState.Downloading -> {
                    TextButton(onClick = onCancelDownload) {
                        Text("取消下载")
                    }
                }
                downloadState is UpdateDownloadState.Verifying -> Unit
                updateInfo?.hasNewVersion == true && !isChecking -> {
                    Button(onClick = { onStartDownload(null) }) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("下载并更新")
                    }
                }
                else -> {
                    TextButton(onClick = { onRecheck(null) }, enabled = !isChecking) {
                        Text("重新检查")
                    }
                }
            }
        },
        dismissButton = {
            if (downloadState !is UpdateDownloadState.Downloading && downloadState !is UpdateDownloadState.Verifying) {
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }
        }
    )
}

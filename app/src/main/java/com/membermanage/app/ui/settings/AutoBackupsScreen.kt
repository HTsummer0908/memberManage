package com.membermanage.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.backup.AccountBackupPayload
import com.membermanage.app.data.backup.AutoBackupEntry
import com.membermanage.app.data.backup.BackupPreviewInfo
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoBackupsScreen(
    currentAccount: AccountEntity?,
    lastAutoBackupDate: String,
    backups: List<AutoBackupEntry>,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onEncodeSingleAccountJson: (AccountBackupPayload) -> String,
    onInspectPayloadSummary: (AccountBackupPayload) -> BackupPreviewInfo,
    onRestoreAccountPayload: (AccountBackupPayload) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingExportPayload by remember { mutableStateOf<AccountBackupPayload?>(null) }
    var pendingRestorePayload by remember { mutableStateOf<AccountBackupPayload?>(null) }

    LaunchedEffect(Unit) {
        onRefresh()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val payload = pendingExportPayload
        pendingExportPayload = null
        if (uri == null || payload == null) return@rememberLauncherForActivityResult
        scope.launch {
            val writeResult = withContext(Dispatchers.IO) {
                runCatching {
                    val encoded = onEncodeSingleAccountJson(payload)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encoded.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("无法写入文件")
                }
            }
            writeResult
                .onSuccess { onNotify("已导出该份自动备份") }
                .onFailure { onNotify("导出失败：${it.message}") }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("自动离线备份", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                LedgerCard(containerColor = SecondaryTeal.copy(alpha = 0.08f), borderColor = SecondaryTeal.copy(alpha = 0.3f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = SecondaryTeal
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "本地自动备份保护策略",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SecondaryTeal
                            )
                        }
                        Text(
                            text = "• 每天首次打开应用自动执行一次，包含本地全部账本（不含密码等敏感信息）。\n• 仅保留最近 3 份，超出后自动清理最早的备份。\n• 保存于应用内部持久目录，覆盖更新应用不会丢失；若需卸载或换机，请点击「导出」留存副本。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (lastAutoBackupDate.isNotBlank()) {
                            Text(
                                text = "最近自动备份日期：$lastAutoBackupDate（当前已保存 ${backups.size}/3 份）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = IncomeGreen
                            )
                        }
                    }
                }
            }

            if (backups.isEmpty()) {
                item {
                    LedgerCard {
                        Text(
                            text = "暂无自动备份记录。应用会在每天首次打开且存在本地账本时自动生成备份。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            } else {
                items(backups, key = { it.fileName }) { entry ->
                    val sizeKb = String.format(Locale.US, "%.1f KB", entry.fileSizeBytes / 1024.0)
                    LedgerCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = Formatters.formatDateTime(entry.createdAt),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusPill(
                                    text = sizeKb,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "日期 ${entry.dateKey} · ${entry.accountCount} 个账本 · ${entry.memberCount} 位客户 · ${entry.transactionCount} 条流水",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            entry.accounts.forEachIndexed { idx, accPayload ->
                                if (idx > 0 || entry.accounts.size > 1) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "账本：${accPayload.accountDisplayName} (${accPayload.accountUsername}) · ${accPayload.members.size}位客户 / ${accPayload.transactions.size}条流水",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                pendingExportPayload = accPayload
                                                val fileName = "auto_backup_${accPayload.accountUsername}_${entry.dateKey}.json"
                                                exportLauncher.launch(fileName)
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("导出 JSON")
                                        }
                                        if (currentAccount != null) {
                                            OutlinedButton(
                                                onClick = { pendingRestorePayload = accPayload },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.Restore, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("恢复至此账本")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRestorePayload?.let { payload ->
        val preview = remember(payload) { onInspectPayloadSummary(payload) }
        AlertDialog(
            onDismissRequest = { pendingRestorePayload = null },
            title = { Text("确认从自动备份恢复？", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "备份来源：${preview.accountDisplayName} (${preview.accountUsername})",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "备份时间：${Formatters.formatDateTime(preview.exportedAt)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    val addonNote = if (preview.addonCount > 0) "（含 ${preview.addonCount} 项附加）" else ""
                    Text(
                        text = "包含数据：${preview.memberCount} 位客户 · ${preview.configCount} 套方案$addonNote · ${preview.transactionCount} 条流水",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "将覆盖「${currentAccount?.displayName}」当前全部数据，不可撤销。",
                        color = ArrearsRed,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestorePayload = null
                        onRestoreAccountPayload(payload)
                    }
                ) {
                    Text("确认恢复", color = ArrearsRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestorePayload = null }) { Text("取消") }
            }
        )
    }
}

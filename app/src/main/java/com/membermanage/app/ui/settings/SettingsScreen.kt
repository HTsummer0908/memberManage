package com.membermanage.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.backup.BackupPreviewInfo
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.hasPassword
import com.membermanage.app.domain.billing.QuickDurationPresets
import com.membermanage.app.domain.update.AppUpdateInfo
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    account: AccountEntity?,
    billingConfigs: List<BillingConfigWithRules>,
    customerSources: List<CustomerSourceEntity>,
    gameTags: List<GameTagEntity>,
    quickDurations: List<Int>,
    deletedCount: Int,
    autoBackupCount: Int,
    lastAutoBackupDate: String,
    currentVersionName: String,
    availableUpdate: AppUpdateInfo?,
    hasUpdateBadge: Boolean,
    onNavigateToBillingConfigs: () -> Unit,
    onNavigateToQuickDurations: () -> Unit,
    onNavigateToCustomerSources: () -> Unit,
    onNavigateToGameTags: () -> Unit,
    onNavigateToDeletedTransactions: () -> Unit,
    onNavigateToAutoBackups: () -> Unit,
    onCheckUpdate: () -> Unit,
    onStartTutorial: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onUpdatePasswordAndHint: (oldPwd: String, newPwd: String, hint: String) -> Unit,
    onUpdatePasswordHint: (hint: String) -> Unit,
    onExportJson: suspend () -> Result<String>,
    onInspectBackup: (String) -> Result<BackupPreviewInfo>,
    onImportJson: (String) -> Unit,
    onNotify: (String) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showEditNameDialog by remember { mutableStateOf(false) }
    var showChangePwdDialog by remember { mutableStateOf(false) }
    var showEditHintDialog by remember { mutableStateOf(false) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var pendingPreview by remember { mutableStateOf<BackupPreviewInfo?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            onExportJson()
                .onSuccess { jsonContent ->
                    val writeResult = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(jsonContent.toByteArray(Charsets.UTF_8))
                            } ?: throw IllegalStateException("无法写入文件")
                        }
                    }
                    writeResult
                        .onSuccess { onNotify("导出成功") }
                        .onFailure { onNotify("导出失败：${it.message}") }
                }
                .onFailure { onNotify("导出失败：${it.message}") }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("无法读取文件")
                }
            }
            readResult
                .onSuccess { content ->
                    onInspectBackup(content)
                        .onSuccess { preview ->
                            pendingPreview = preview
                            pendingImportJson = content
                        }
                        .onFailure { onNotify("解析备份失败：${it.message}") }
                }
                .onFailure { onNotify("读取失败：${it.message}") }
        }
    }

    val defaultConfig = billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("配置", fontWeight = FontWeight.Bold) }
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
                LedgerCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = account?.displayName ?: "-",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "账号 ${account?.username ?: "-"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                LedgerCard {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.Schedule,
                            title = "计费方案",
                            subtitle = if (defaultConfig != null) {
                                "${billingConfigs.size}套 · 默认「${defaultConfig.config.name}」"
                            } else "",
                            onClick = onNavigateToBillingConfigs
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Timer,
                            title = "快捷时长选项",
                            subtitle = QuickDurationPresets.formatSummary(quickDurations),
                            onClick = onNavigateToQuickDurations
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Label,
                            title = "客户来源",
                            subtitle = customerSources.joinToString(" · ") { it.name }.ifEmpty { "未配置" },
                            onClick = onNavigateToCustomerSources
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.SportsEsports,
                            title = "常玩游戏标签",
                            subtitle = gameTags.joinToString(" · ") { it.name }.ifEmpty { "未配置" },
                            onClick = onNavigateToGameTags
                        )
                    }
                }
            }

            item {
                LedgerCard {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.History,
                            title = "自动离线备份",
                            subtitle = if (lastAutoBackupDate.isNotBlank()) {
                                "每日首次打开自动备份 · 已保留 $autoBackupCount/3 份（最近 $lastAutoBackupDate）"
                            } else {
                                "每日首次打开自动备份 · 仅保留最近 3 份"
                            },
                            onClick = onNavigateToAutoBackups
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Download,
                            title = "导出 JSON 备份",
                            subtitle = "",
                            onClick = {
                                val fileName = "member_backup_${account?.username ?: "account"}_${Formatters.formatDate(LocalDate.now())}.json"
                                exportLauncher.launch(fileName)
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Upload,
                            title = "导入 JSON 备份",
                            subtitle = "",
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.DeleteSweep,
                            title = "已删除账单",
                            subtitle = if (deletedCount > 0) "已保留 $deletedCount 条已撤销并删除的记录" else "暂无已删除账单",
                            badgeText = if (deletedCount > 0) "$deletedCount" else null,
                            onClick = onNavigateToDeletedTransactions
                        )
                    }
                }
            }

            item {
                LedgerCard {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.Edit,
                            title = "账本名称",
                            subtitle = account?.displayName ?: "",
                            onClick = { showEditNameDialog = true }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.Lock,
                            title = "登录密码",
                            subtitle = if (account?.hasPassword == true) {
                                "已开启密码校验 · 点击修改或取消密码"
                            } else {
                                "当前免密登录 · 点击可设置密码"
                            },
                            onClick = { showChangePwdDialog = true }
                        )
                        if (account?.hasPassword == true) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsActionRow(
                                icon = Icons.Default.Lightbulb,
                                title = "密码提示信息",
                                subtitle = account.passwordHint.ifBlank { "未配置，点击可添加或修改" },
                                onClick = { showEditHintDialog = true }
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.HelpOutline,
                            title = "新手引导教程",
                            subtitle = "交互式体验核心记账流程",
                            onClick = onStartTutorial
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.Default.SystemUpdate,
                            title = "检查更新",
                            subtitle = if (availableUpdate != null && availableUpdate.hasNewVersion) {
                                "当前 v$currentVersionName · 发现新版本 v${availableUpdate.versionName}"
                            } else {
                                "当前版本 v$currentVersionName · GitHub Release"
                            },
                            badgeText = if (hasUpdateBadge && availableUpdate != null) {
                                "v${availableUpdate.versionName}"
                            } else null,
                            onClick = onCheckUpdate
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SettingsActionRow(
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            title = "切换 / 退出账号",
                            subtitle = "",
                            tint = ArrearsRed,
                            onClick = onLogout
                        )
                    }
                }
            }
        }
    }

    if (showEditNameDialog && account != null) {
        var newName by remember { mutableStateOf(account.displayName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("修改账本名称") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("账本名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateDisplayName(newName)
                        showEditNameDialog = false
                    },
                    enabled = newName.isNotBlank()
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("取消") }
            }
        )
    }

    if (showChangePwdDialog) {
        val currentlyHasPassword = account?.hasPassword == true
        var oldPwd by remember { mutableStateOf("") }
        var newPwd by remember { mutableStateOf("") }
        var pwdHint by remember { mutableStateOf(account?.passwordHint.orEmpty()) }
        var showOld by remember { mutableStateOf(false) }
        var showNew by remember { mutableStateOf(false) }
        val canConfirm = if (currentlyHasPassword) oldPwd.isNotEmpty() else newPwd.isNotEmpty()
        AlertDialog(
            onDismissRequest = { showChangePwdDialog = false },
            title = {
                Text(if (currentlyHasPassword) "修改 / 取消密码" else "设置登录密码")
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (currentlyHasPassword) {
                        OutlinedTextField(
                            value = oldPwd,
                            onValueChange = { oldPwd = it },
                            label = { Text("原密码 *") },
                            singleLine = true,
                            visualTransformation = if (showOld) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showOld = !showOld }) {
                                    Icon(
                                        imageVector = if (showOld) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "当前账号未设置密码，设置后将在切换账号登录时进行校验。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = newPwd,
                        onValueChange = { newPwd = it },
                        label = {
                            Text(if (currentlyHasPassword) "新密码（留空可取消密码）" else "新密码（无长度限制）")
                        },
                        singleLine = true,
                        visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showNew = !showNew }) {
                                Icon(
                                    imageVector = if (showNew) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (currentlyHasPassword && newPwd.isEmpty()) {
                        Text(
                            text = "提示：新密码保持留空并点击确认，将清除登录密码及提示并改为免密登录。",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryTeal
                        )
                    }

                    AnimatedVisibility(visible = newPwd.isNotEmpty()) {
                        OutlinedTextField(
                            value = pwdHint,
                            onValueChange = { pwdHint = it },
                            label = { Text("密码提示信息（选填）") },
                            placeholder = { Text("例如：常用尾号 / 店门密码规律") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdatePasswordAndHint(
                            oldPwd,
                            newPwd,
                            if (newPwd.isNotEmpty()) pwdHint else ""
                        )
                        showChangePwdDialog = false
                    },
                    enabled = canConfirm
                ) {
                    Text(if (currentlyHasPassword && newPwd.isEmpty()) "确认取消密码" else "确认保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePwdDialog = false }) { Text("取消") }
            }
        )
    }

    if (showEditHintDialog && account != null) {
        var hintInput by remember(account.passwordHint) { mutableStateOf(account.passwordHint) }
        AlertDialog(
            onDismissRequest = { showEditHintDialog = false },
            title = { Text("密码提示信息") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "忘记密码时可在登录页点击查看此提示，留空保存可清空提示。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = hintInput,
                        onValueChange = { hintInput = it },
                        label = { Text("密码提示") },
                        placeholder = { Text("例如：常用数字组合") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdatePasswordHint(hintInput)
                        showEditHintDialog = false
                    }
                ) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showEditHintDialog = false }) { Text("取消") }
            }
        )
    }

    if (pendingImportJson != null) {
        val preview = pendingPreview
        AlertDialog(
            onDismissRequest = {
                pendingImportJson = null
                pendingPreview = null
            },
            title = { Text("确认覆盖导入？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (preview != null) {
                        Text(
                            text = "来源账号：${preview.accountDisplayName} (${preview.accountUsername})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "导出时间：${Formatters.formatDateTime(preview.exportedAt)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        val addonNote = if (preview.addonCount > 0) "（含 ${preview.addonCount} 项附加）" else ""
                        Text(
                            text = "包含数据：${preview.memberCount} 位成员 · ${preview.configCount} 套方案$addonNote · ${preview.transactionCount} 条流水",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "格式版本：schema v${preview.schemaVersion} / r${preview.formatRevision}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = "将覆盖「${account?.displayName}」现有全部数据，不可撤销。",
                        color = ArrearsRed,
                        fontWeight = FontWeight.Medium
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val raw = pendingImportJson ?: return@TextButton
                        pendingImportJson = null
                        pendingPreview = null
                        onImportJson(raw)
                    }
                ) {
                    Text("覆盖导入", color = ArrearsRed)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingImportJson = null
                        pendingPreview = null
                    }
                ) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint
            )
            if (subtitle.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (!badgeText.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SecondaryTeal.copy(alpha = 0.14f)
            ) {
                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = SecondaryTeal
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

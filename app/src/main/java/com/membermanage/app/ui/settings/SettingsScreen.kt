package com.membermanage.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.ui.theme.ArrearsRed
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
    onNavigateToBillingConfigs: () -> Unit,
    onUpdateDisplayName: (String) -> Unit,
    onChangePassword: (oldPwd: String, newPwd: String) -> Unit,
    onExportJson: suspend () -> Result<String>,
    onImportJson: (String) -> Unit,
    onNotify: (String) -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showEditNameDialog by remember { mutableStateOf(false) }
    var showChangePwdDialog by remember { mutableStateOf(false) }
    var pendingImportJson by remember { mutableStateOf<String?>(null) }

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
                            } ?: throw IllegalStateException("无法写入目标文件")
                        }
                    }
                    writeResult
                        .onSuccess { onNotify("JSON 备份导出成功") }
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
                    } ?: throw IllegalStateException("无法读取所选文件")
                }
            }
            readResult
                .onSuccess { content -> pendingImportJson = content }
                .onFailure { onNotify("读取文件失败：${it.message}") }
        }
    }

    val defaultConfig = billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("配置与账号", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("当前登录账号", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = account?.displayName ?: "-",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "登录名：${account?.username ?: "-"}（本账号数据独立隔离）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.Schedule,
                            title = "计费方案与价格区间",
                            subtitle = if (defaultConfig != null) {
                                "共 ${billingConfigs.size} 套方案 · 默认「${defaultConfig.config.name}」(${Formatters.formatBillingUnit(defaultConfig.config.billingUnitMinutes)})"
                            } else {
                                "配置不同时间段价格与计费粒度"
                            },
                            onClick = onNavigateToBillingConfigs
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.Download,
                            title = "导出当前账号 JSON 备份",
                            subtitle = "导出成员、计费方案和全部流水到本地文件",
                            onClick = {
                                val fileName = "member_backup_${account?.username ?: "account"}_${Formatters.formatDate(LocalDate.now())}.json"
                                exportLauncher.launch(fileName)
                            }
                        )
                        HorizontalDivider()
                        SettingsActionRow(
                            icon = Icons.Default.Upload,
                            title = "导入 JSON 备份恢复",
                            subtitle = "从备份文件恢复到当前登录账号",
                            onClick = {
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        )
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        SettingsActionRow(
                            icon = Icons.Default.Edit,
                            title = "修改账本名称",
                            subtitle = account?.displayName ?: "",
                            onClick = { showEditNameDialog = true }
                        )
                        HorizontalDivider()
                        SettingsActionRow(
                            icon = Icons.Default.Lock,
                            title = "修改登录密码",
                            subtitle = "更改当前账号的本地登录密码",
                            onClick = { showChangePwdDialog = true }
                        )
                        HorizontalDivider()
                        SettingsActionRow(
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            title = "切换 / 退出账号",
                            subtitle = "返回登录页切换或创建其他独立账号",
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
        var oldPwd by remember { mutableStateOf("") }
        var newPwd by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangePwdDialog = false },
            title = { Text("修改密码") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = oldPwd,
                        onValueChange = { oldPwd = it },
                        label = { Text("原密码") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newPwd,
                        onValueChange = { newPwd = it },
                        label = { Text("新密码（至少 4 位）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onChangePassword(oldPwd, newPwd)
                        showChangePwdDialog = false
                    },
                    enabled = oldPwd.isNotEmpty() && newPwd.length >= 4
                ) { Text("确认修改") }
            },
            dismissButton = {
                TextButton(onClick = { showChangePwdDialog = false }) { Text("取消") }
            }
        )
    }

    if (pendingImportJson != null) {
        AlertDialog(
            onDismissRequest = { pendingImportJson = null },
            title = { Text("确认导入备份？") },
            text = {
                Text("导入后将覆盖当前账号「${account?.displayName}」现有的成员、计费方案和流水记录，且不可撤销。建议导入前先导出当前数据备份。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val raw = pendingImportJson ?: return@TextButton
                        pendingImportJson = null
                        onImportJson(raw)
                    }
                ) {
                    Text("确认覆盖导入", color = ArrearsRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportJson = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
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
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

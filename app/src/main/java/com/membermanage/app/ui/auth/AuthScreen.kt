package com.membermanage.app.ui.auth

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.backup.BackupPreviewInfo
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.hasPassword
import com.membermanage.app.data.repository.suggestUniqueUsername
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AuthScreen(
    existingAccounts: List<AccountEntity>,
    errorMessage: String?,
    onClearError: () -> Unit,
    onLogin: (username: String, password: String) -> Unit,
    onRegister: (username: String, password: String, displayName: String, passwordHint: String) -> Unit,
    onInspectBackup: (String) -> Result<BackupPreviewInfo>,
    onImportAsNewAccount: (
        rawJson: String,
        username: String,
        password: String,
        displayName: String,
        passwordHint: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onImportIntoExistingAccount: (
        accountId: Long,
        password: String,
        rawJson: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onImportSuccessNotice: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(if (existingAccounts.isEmpty()) 1 else 0) }
    var loginUsername by remember { mutableStateOf(existingAccounts.firstOrNull()?.username.orEmpty()) }
    var registerUsername by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var registerPasswordHint by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showLoginHint by remember { mutableStateOf(false) }
    var userInteracted by remember { mutableStateOf(false) }

    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var pendingPreview by remember { mutableStateOf<BackupPreviewInfo?>(null) }
    var fileLoadError by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            fileLoadError = null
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
                        .onFailure {
                            fileLoadError = "解析备份失败：${it.message ?: "格式无效"}"
                        }
                }
                .onFailure {
                    fileLoadError = "读取失败：${it.message ?: "未知错误"}"
                }
        }
    }

    LaunchedEffect(existingAccounts) {
        if (!userInteracted && existingAccounts.isNotEmpty()) {
            selectedTab = 0
            if (loginUsername.isBlank()) {
                loginUsername = existingAccounts.first().username
            }
        }
    }

    LaunchedEffect(errorMessage) {
        if (errorMessage?.contains("密码错误") == true) {
            showLoginHint = true
        }
    }

    val activeUsername = if (selectedTab == 0) loginUsername else registerUsername
    val matchedLoginAccount = remember(existingAccounts, loginUsername) {
        val trimmed = loginUsername.trim()
        existingAccounts.firstOrNull { it.username == trimmed }
    }
    val isPasswordlessLogin = selectedTab == 0 && matchedLoginAccount != null && !matchedLoginAccount.hasPassword

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.AccountCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .height(60.dp)
                    .fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "会员记账本",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "离线本地多账号记账",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SegmentedPillBar(
                        options = listOf("登录已有账号", "创建新账号"),
                        selectedIndex = selectedTab,
                        onSelect = { idx ->
                            userInteracted = true
                            selectedTab = idx
                            password = ""
                            registerPasswordHint = ""
                            showLoginHint = false
                            fileLoadError = null
                            onClearError()
                        }
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    if (selectedTab == 0 && existingAccounts.isNotEmpty()) {
                        Text(
                            text = "快速选择本地账号：",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(existingAccounts, key = { it.id }) { acc ->
                                FilterChip(
                                    selected = loginUsername == acc.username,
                                    onClick = {
                                        userInteracted = true
                                        loginUsername = acc.username
                                        password = ""
                                        showLoginHint = false
                                        onClearError()
                                    },
                                    label = { Text("${acc.displayName} (${acc.username})") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = activeUsername,
                        onValueChange = {
                            userInteracted = true
                            if (selectedTab == 0) {
                                loginUsername = it
                                showLoginHint = false
                            } else {
                                registerUsername = it
                            }
                            onClearError()
                        },
                        label = { Text("用户名") },
                        placeholder = if (selectedTab == 1) {
                            { Text("至少 2 个字符，如 shop01") }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedTab == 1) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("账本名称（选填）") },
                            placeholder = { Text("不填则默认与用户名相同") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (isPasswordlessLogin) {
                        Surface(
                            color = SecondaryTeal.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LockOpen,
                                    contentDescription = null,
                                    tint = SecondaryTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "该账号未设置密码，可直接免密进入账本",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryTeal,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                onClearError()
                            },
                            label = {
                                Text(
                                    if (selectedTab == 1) {
                                        "登录密码（选填，默认空密码）"
                                    } else if (matchedLoginAccount == null) {
                                        "登录密码（未设密码可留空）"
                                    } else {
                                        "登录密码"
                                    }
                                )
                            },
                            placeholder = if (selectedTab == 1) {
                                { Text("留空则免密登录，可在设置中随时开启") }
                            } else null,
                            singleLine = true,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = null
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (selectedTab == 0 && matchedLoginAccount != null && matchedLoginAccount.passwordHint.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = { showLoginHint = !showLoginHint }) {
                                    Icon(
                                        imageVector = Icons.Default.HelpOutline,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(if (showLoginHint) "收起密码提示" else "忘记密码？查看提示")
                                }
                            }
                            AnimatedVisibility(visible = showLoginHint) {
                                Surface(
                                    color = PrimaryBlue.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Lightbulb,
                                            contentDescription = null,
                                            tint = PrimaryBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "密码提示：${matchedLoginAccount.passwordHint}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedTab == 1) {
                            AnimatedVisibility(visible = password.isNotEmpty()) {
                                Column {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    OutlinedTextField(
                                        value = registerPasswordHint,
                                        onValueChange = { registerPasswordHint = it },
                                        label = { Text("密码提示信息（选填）") },
                                        placeholder = { Text("例如：常用尾号 / 生日数字，防止遗忘") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Button(
                        onClick = {
                            fileLoadError = null
                            if (selectedTab == 0) {
                                onLogin(
                                    loginUsername,
                                    if (isPasswordlessLogin) "" else password
                                )
                            } else {
                                onRegister(
                                    registerUsername,
                                    password,
                                    displayName,
                                    if (password.isNotEmpty()) registerPasswordHint else ""
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            when {
                                isPasswordlessLogin -> "直接进入账本"
                                selectedTab == 0 -> "登录进入账本"
                                else -> "创建账号并进入"
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LedgerCard(
                onClick = {
                    fileLoadError = null
                    onClearError()
                    importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = PrimaryBlue.copy(alpha = 0.1f),
                        shape = CircleShape,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.Upload,
                                contentDescription = null,
                                tint = PrimaryBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "从 JSON 备份直接导入",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "切换设备可直接选取旧备份文件一键建号并恢复账本",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!fileLoadError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = fileLoadError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    val rawJson = pendingImportJson
    val preview = pendingPreview
    if (rawJson != null && preview != null) {
        AuthBackupImportDialog(
            preview = preview,
            existingAccounts = existingAccounts,
            onDismiss = {
                pendingImportJson = null
                pendingPreview = null
            },
            onConfirmCreateAccount = { targetUser, targetPwd, targetDisplay, targetHint, setLoading, setError ->
                onImportAsNewAccount(
                    rawJson,
                    targetUser,
                    targetPwd,
                    targetDisplay,
                    targetHint,
                    { successMsg ->
                        setLoading(false)
                        pendingImportJson = null
                        pendingPreview = null
                        onImportSuccessNotice(successMsg)
                    },
                    { errMsg ->
                        setLoading(false)
                        setError(errMsg)
                    }
                )
            },
            onConfirmOverwriteExisting = { targetAccountId, verifyPwd, setLoading, setError ->
                onImportIntoExistingAccount(
                    targetAccountId,
                    verifyPwd,
                    rawJson,
                    { successMsg ->
                        setLoading(false)
                        pendingImportJson = null
                        pendingPreview = null
                        onImportSuccessNotice(successMsg)
                    },
                    { errMsg ->
                        setLoading(false)
                        setError(errMsg)
                    }
                )
            }
        )
    }
}

@Composable
internal fun AuthBackupImportDialog(
    preview: BackupPreviewInfo,
    existingAccounts: List<AccountEntity>,
    onDismiss: () -> Unit,
    onConfirmCreateAccount: (
        username: String,
        password: String,
        displayName: String,
        passwordHint: String,
        setLoading: (Boolean) -> Unit,
        setError: (String) -> Unit
    ) -> Unit,
    onConfirmOverwriteExisting: (
        accountId: Long,
        password: String,
        setLoading: (Boolean) -> Unit,
        setError: (String) -> Unit
    ) -> Unit
) {
    val existingUsernames = remember(existingAccounts) { existingAccounts.map { it.username }.toSet() }
    val hasUsernameCollision = preview.accountUsername.trim() in existingUsernames

    // 0 = create new account directly, 1 = overwrite an existing local account
    var importMode by remember { mutableIntStateOf(0) }
    var targetUsername by remember {
        mutableStateOf(suggestUniqueUsername(preview.accountUsername, existingUsernames))
    }
    var targetDisplayName by remember {
        mutableStateOf(preview.accountDisplayName.ifBlank { targetUsername })
    }
    var targetPassword by remember { mutableStateOf("") }
    var targetPasswordHint by remember { mutableStateOf("") }
    var showNewPwd by remember { mutableStateOf(false) }

    val defaultExisting = remember(existingAccounts, preview.accountUsername) {
        existingAccounts.firstOrNull { it.username == preview.accountUsername.trim() }
            ?: existingAccounts.firstOrNull()
    }
    var selectedExistingId by remember { mutableStateOf(defaultExisting?.id ?: -1L) }
    var existingPassword by remember { mutableStateOf("") }
    var showExistingPwd by remember { mutableStateOf(false) }
    var showExistingHint by remember { mutableStateOf(false) }

    var isImporting by remember { mutableStateOf(false) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val selectedExisting = existingAccounts.firstOrNull { it.id == selectedExistingId }

    AlertDialog(
        onDismissRequest = { if (!isImporting) onDismiss() },
        title = { Text("导入备份恢复账本", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "来源账本：${preview.accountDisplayName} (${preview.accountUsername})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "导出时间：${Formatters.formatDateTime(preview.exportedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val addonNote = if (preview.addonCount > 0) "（含 ${preview.addonCount} 项附加）" else ""
                        Text(
                            text = "包含数据：${preview.memberCount} 位客户 · ${preview.configCount} 套方案$addonNote · ${preview.transactionCount} 条流水",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "注：备份文件仅包含单一账本业务数据，不含原账号密码。",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryTeal
                        )
                    }
                }

                if (existingAccounts.isNotEmpty()) {
                    SegmentedPillBar(
                        options = listOf("新建账号导入", "覆盖已有账号"),
                        selectedIndex = importMode,
                        onSelect = { idx ->
                            importMode = idx
                            dialogError = null
                        }
                    )
                }

                if (importMode == 0 || existingAccounts.isEmpty()) {
                    if (hasUsernameCollision) {
                        Text(
                            text = "本地已存在账号「${preview.accountUsername}」，已自动建议新用户名；若要覆盖原账号请切换右侧选项。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(
                        value = targetUsername,
                        onValueChange = {
                            targetUsername = it
                            dialogError = null
                        },
                        label = { Text("新账号用户名 *") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetDisplayName,
                        onValueChange = { targetDisplayName = it },
                        label = { Text("账本名称（选填）") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetPassword,
                        onValueChange = {
                            targetPassword = it
                            dialogError = null
                        },
                        label = { Text("登录密码（选填，默认空密码）") },
                        placeholder = { Text("留空即可免密登录") },
                        singleLine = true,
                        visualTransformation = if (showNewPwd) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showNewPwd = !showNewPwd }) {
                                Icon(
                                    imageVector = if (showNewPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    AnimatedVisibility(visible = targetPassword.isNotEmpty()) {
                        OutlinedTextField(
                            value = targetPasswordHint,
                            onValueChange = { targetPasswordHint = it },
                            label = { Text("密码提示信息（选填）") },
                            placeholder = { Text("方便日后想起密码") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Text(
                        text = "选择要覆盖的本地账号：",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(existingAccounts, key = { it.id }) { acc ->
                            FilterChip(
                                selected = acc.id == selectedExistingId,
                                onClick = {
                                    selectedExistingId = acc.id
                                    existingPassword = ""
                                    showExistingHint = false
                                    dialogError = null
                                },
                                label = { Text("${acc.displayName} (${acc.username})") }
                            )
                        }
                    }
                    if (selectedExisting != null) {
                        Text(
                            text = "将覆盖「${selectedExisting.displayName}」现有全部数据，不可撤销。",
                            style = MaterialTheme.typography.bodySmall,
                            color = ArrearsRed,
                            fontWeight = FontWeight.Medium
                        )
                        if (selectedExisting.hasPassword) {
                            OutlinedTextField(
                                value = existingPassword,
                                onValueChange = {
                                    existingPassword = it
                                    dialogError = null
                                },
                                label = { Text("验证「${selectedExisting.displayName}」密码 *") },
                                singleLine = true,
                                visualTransformation = if (showExistingPwd) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showExistingPwd = !showExistingPwd }) {
                                        Icon(
                                            imageVector = if (showExistingPwd) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                            contentDescription = null
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (selectedExisting.passwordHint.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { showExistingHint = !showExistingHint }) {
                                        Text(if (showExistingHint) "收起提示" else "查看密码提示")
                                    }
                                }
                                AnimatedVisibility(visible = showExistingHint) {
                                    Text(
                                        text = "密码提示：${selectedExisting.passwordHint}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PrimaryBlue
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "该账号未设置密码，可直接确认覆盖导入。",
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryTeal
                            )
                        }
                    }
                }

                if (!dialogError.isNullOrBlank()) {
                    Text(
                        text = dialogError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = ArrearsRed
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isImporting && (importMode == 0 || selectedExisting != null),
                onClick = {
                    dialogError = null
                    isImporting = true
                    if (importMode == 0 || existingAccounts.isEmpty()) {
                        onConfirmCreateAccount(
                            targetUsername,
                            targetPassword,
                            targetDisplayName,
                            if (targetPassword.isNotEmpty()) targetPasswordHint else "",
                            { isImporting = it },
                            { dialogError = it }
                        )
                    } else {
                        val target = selectedExisting ?: return@TextButton
                        onConfirmOverwriteExisting(
                            target.id,
                            if (target.hasPassword) existingPassword else "",
                            { isImporting = it },
                            { err ->
                                if (err.contains("密码错误")) {
                                    showExistingHint = true
                                }
                                dialogError = err
                            }
                        )
                    }
                }
            ) {
                Text(
                    text = when {
                        isImporting -> "导入中..."
                        importMode == 0 || existingAccounts.isEmpty() -> "创建并导入"
                        else -> "确认覆盖导入"
                    },
                    color = if (importMode == 1 && existingAccounts.isNotEmpty()) ArrearsRed else PrimaryBlue
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isImporting,
                onClick = onDismiss
            ) {
                Text("取消")
            }
        }
    )
}

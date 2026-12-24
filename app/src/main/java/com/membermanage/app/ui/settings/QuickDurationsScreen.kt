package com.membermanage.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.membermanage.app.domain.billing.QuickDurationPresets
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.SecondaryTeal

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickDurationsScreen(
    durations: List<Int>,
    onBack: () -> Unit,
    onAddDuration: (Int) -> Unit,
    onRemoveDuration: (Int) -> Unit,
    onResetDefault: () -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }

    val availableSuggestions = remember(durations) {
        QuickDurationPresets.SUGGESTED_ADDITIONS.filterNot { it in durations }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("快捷时长选项", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    TextButton(onClick = { showResetConfirm = true }) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Text("恢复默认")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "新增时长选项")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                LedgerCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "用于「游玩计费」与「快速加时」一键选时",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "默认选项为 30分钟、1小时、1.5小时、2小时、3小时；可按本店习惯增删并自动按时长排序（至少保留 1 项）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (availableSuggestions.isNotEmpty()) {
                item {
                    LedgerCard {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "常见选项快捷添加",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = SecondaryTeal
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                availableSuggestions.forEach { mins ->
                                    SuggestionChip(
                                        onClick = { onAddDuration(mins) },
                                        label = { Text("+ ${QuickDurationPresets.formatLabel(mins)}") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(durations, key = { it }) { minutes ->
                LedgerCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = QuickDurationPresets.formatLabel(minutes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${minutes} 分钟",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onRemoveDuration(minutes) },
                            enabled = durations.size > 1
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "移除",
                                tint = if (durations.size > 1) ArrearsRed else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var hoursInput by remember { mutableStateOf("") }
        var minsInput by remember { mutableStateOf("") }
        val h = hoursInput.trim().toIntOrNull() ?: 0
        val m = minsInput.trim().toIntOrNull() ?: 0
        val invalidChars = (hoursInput.isNotBlank() && hoursInput.trim().toIntOrNull() == null) ||
            (minsInput.isNotBlank() && minsInput.trim().toIntOrNull() == null)
        val totalMinutes = h * 60 + m
        val isValid = !invalidChars && h >= 0 && m >= 0 && totalMinutes in QuickDurationPresets.MIN_MINUTES..QuickDurationPresets.MAX_MINUTES

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("自定义快捷时长", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = hoursInput,
                            onValueChange = { hoursInput = it },
                            label = { Text("小时") },
                            placeholder = { Text("0") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minsInput,
                            onValueChange = { minsInput = it },
                            label = { Text("分钟") },
                            placeholder = { Text("30") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Text(
                        text = when {
                            invalidChars -> "请输入有效整数"
                            totalMinutes > QuickDurationPresets.MAX_MINUTES -> "单次时长最长支持 24 小时 (1440 分钟)"
                            totalMinutes > 0 -> "预览标签：${QuickDurationPresets.formatLabel(totalMinutes)}（${totalMinutes} 分钟）"
                            else -> "请输入大于 0 的时长，例如 0 小时 45 分钟 或 2 小时 30 分钟"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (invalidChars || totalMinutes > QuickDurationPresets.MAX_MINUTES) {
                            ArrearsRed
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onAddDuration(totalMinutes)
                        showAddDialog = false
                    },
                    enabled = isValid
                ) { Text("添加", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("取消") }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("恢复默认快捷时长？") },
            text = {
                Text("将重置为：${QuickDurationPresets.formatSummary(QuickDurationPresets.DEFAULT_MINUTES)}。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDefault()
                    }
                ) { Text("确认恢复") }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("取消") }
            }
        )
    }
}

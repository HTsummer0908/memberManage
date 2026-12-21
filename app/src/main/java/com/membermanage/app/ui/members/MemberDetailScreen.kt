package com.membermanage.app.ui.members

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.ui.components.MetricItem
import com.membermanage.app.ui.components.SimpleDatePickerDialog
import com.membermanage.app.ui.components.TransactionCard
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.util.Formatters
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MemberDetailScreen(
    member: MemberEntity?,
    allTransactions: List<TransactionWithMember>,
    onBack: () -> Unit,
    onPlayConsume: (Long) -> Unit,
    onRecharge: (Long) -> Unit,
    onManualConsume: (Long) -> Unit,
    onUpdateMember: (memberId: Long, name: String, phone: String, note: String) -> Unit,
    onSetArchived: (memberId: Long, archived: Boolean) -> Unit,
    onVoidTransaction: (Long) -> Unit
) {
    if (member == null) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("成员详情") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    }
                )
            }
        ) { padding ->
            Column(modifier = Modifier.padding(padding).padding(24.dp)) {
                Text("未找到该成员信息")
            }
        }
        return
    }

    var periodFilter by remember { mutableIntStateOf(0) } // 0=全部, 1=本月, 2=本周, 3=自定义
    var customStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }
    var showEditDialog by remember { mutableStateOf(false) }
    var showVoided by remember { mutableStateOf(false) }

    val (startMillis, endMillis) = remember(periodFilter, customStart, customEnd) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        when (periodFilter) {
            1 -> {
                val s = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val e = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
                s to e
            }
            2 -> {
                val s = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                    .atStartOfDay(zone).toInstant().toEpochMilli()
                val e = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
                s to e
            }
            3 -> {
                val s = customStart.atStartOfDay(zone).toInstant().toEpochMilli()
                val e = customEnd.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
                s to e
            }
            else -> null to null
        }
    }

    val singleSummary = remember(member, allTransactions, startMillis, endMillis) {
        SummaryCalculator.calculateSingleUser(member, allTransactions, startMillis, endMillis)
    }

    val memberTransactions = remember(member.id, allTransactions, startMillis, endMillis, showVoided) {
        allTransactions.filter { item ->
            val tx = item.transaction
            val bizTime = SummaryCalculator.effectiveTimeMillis(tx)
            tx.memberId == member.id &&
                (showVoided || !tx.isVoided) &&
                (startMillis == null || bizTime >= startMillis) &&
                (endMillis == null || bizTime <= endMillis)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("${member.name} · 个人总结") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Default.Edit, contentDescription = "编辑信息")
                    }
                    IconButton(onClick = { onSetArchived(member.id, !member.isArchived) }) {
                        Icon(
                            imageVector = if (member.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = if (member.isArchived) "取消归档" else "归档成员"
                        )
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
            // 1. 账户总览卡片
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("当前账户余额", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = Formatters.formatCents(member.balanceCents),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                member.balanceCents < 0 -> ArrearsRed
                                member.balanceCents > 0 -> IncomeGreen
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        if (member.phone.isNotBlank() || member.note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = listOf(member.phone, member.note).filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricItem(
                                label = "历史总充值",
                                value = Formatters.formatCents(member.totalRechargeCents),
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "历史总消费",
                                value = Formatters.formatCents(member.totalConsumeCents),
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "历史总时长",
                                value = Formatters.formatDuration(member.totalPlayMinutes),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. 快捷操作
            if (!member.isArchived) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { onPlayConsume(member.id) }, modifier = Modifier.weight(1f)) {
                            Text("游玩计费")
                        }
                        OutlinedButton(onClick = { onRecharge(member.id) }, modifier = Modifier.weight(1f)) {
                            Text("充值")
                        }
                        OutlinedButton(onClick = { onManualConsume(member.id) }, modifier = Modifier.weight(1f)) {
                            Text("其他消费")
                        }
                    }
                }
            }

            // 3. 单一用户时间段总结
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "单人时段总结",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("全部时间", "本月", "本周", "自定义").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = periodFilter == idx,
                                    onClick = { periodFilter = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (periodFilter == 3) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { pickingStart = true }, modifier = Modifier.weight(1f)) {
                                    Text("起 ${Formatters.formatDate(customStart)}")
                                }
                                OutlinedButton(onClick = { pickingEnd = true }, modifier = Modifier.weight(1f)) {
                                    Text("止 ${Formatters.formatDate(customEnd)}")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricItem(
                                label = "期间充值",
                                value = Formatters.formatCents(singleSummary.periodRechargeCents),
                                valueColor = IncomeGreen,
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "期间消费",
                                value = Formatters.formatCents(singleSummary.periodConsumeCents),
                                valueColor = ExpenseOrange,
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "期间游玩",
                                value = Formatters.formatDuration(singleSummary.periodPlayMinutes),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MetricItem(
                                label = "消费次数",
                                value = "${singleSummary.consumeCount} 次",
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "次均消费",
                                value = Formatters.formatCents(singleSummary.avgConsumeCents),
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "次均时长",
                                value = Formatters.formatDuration(singleSummary.avgPlayMinutes),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                ) {
                    Text(
                        text = "个人流水明细 (${memberTransactions.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilterChip(
                        selected = showVoided,
                        onClick = { showVoided = !showVoided },
                        label = { Text("含已撤销") }
                    )
                }
            }

            if (memberTransactions.isEmpty()) {
                item {
                    Text(
                        text = "所选时间段内暂无流水记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(memberTransactions, key = { it.transaction.id }) { item ->
                    TransactionCard(
                        item = item,
                        showMemberName = false,
                        onVoidClick = onVoidTransaction
                    )
                }
            }
        }
    }

    if (pickingStart) {
        SimpleDatePickerDialog(
            initialDate = customStart,
            onDismiss = { pickingStart = false },
            onConfirm = { picked ->
                customStart = picked
                if (customEnd.isBefore(customStart)) customEnd = customStart
                pickingStart = false
            }
        )
    }

    if (pickingEnd) {
        SimpleDatePickerDialog(
            initialDate = customEnd,
            onDismiss = { pickingEnd = false },
            onConfirm = { picked ->
                customEnd = if (picked.isBefore(customStart)) customStart else picked
                pickingEnd = false
            }
        )
    }

    if (showEditDialog) {
        var editName by remember { mutableStateOf(member.name) }
        var editPhone by remember { mutableStateOf(member.phone) }
        var editNote by remember { mutableStateOf(member.note) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("编辑成员信息") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("姓名 / 昵称 *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it },
                        label = { Text("手机号") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editNote,
                        onValueChange = { editNote = it },
                        label = { Text("备注") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdateMember(member.id, editName, editPhone, editNote)
                        showEditDialog = false
                    },
                    enabled = editName.isNotBlank()
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("取消") }
            }
        )
    }
}

package com.membermanage.app.ui.summary

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.ui.components.MetricItem
import com.membermanage.app.ui.components.SimpleDatePickerDialog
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
fun SummaryScreen(
    members: List<MemberEntity>,
    transactions: List<TransactionWithMember>,
    onMemberClick: (Long) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0=所有用户总结, 1=时间段总结
    var allUsersSort by remember { mutableIntStateOf(0) } // 0=余额升序, 1=消费降序, 2=时长降序

    // Time range filter state: 0=今天, 1=昨天, 2=本周, 3=本月, 4=上月, 5=自定义
    var rangePreset by remember { mutableIntStateOf(3) }
    var customStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val allSummary = remember(members) { SummaryCalculator.calculateAllUsers(members) }

    val sortedMembers = remember(allSummary.members, allUsersSort) {
        when (allUsersSort) {
            0 -> allSummary.members.sortedBy { it.balanceCents }
            1 -> allSummary.members.sortedByDescending { it.totalConsumeCents }
            else -> allSummary.members.sortedByDescending { it.totalPlayMinutes }
        }
    }

    val (rangeStartMillis, rangeEndMillis, rangeLabel) = remember(rangePreset, customStart, customEnd) {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val (sDate, eDate) = when (rangePreset) {
            0 -> today to today
            1 -> today.minusDays(1) to today.minusDays(1)
            2 -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to today
            3 -> today.withDayOfMonth(1) to today
            4 -> {
                val lastMonth = today.minusMonths(1)
                lastMonth.withDayOfMonth(1) to lastMonth.withDayOfMonth(lastMonth.lengthOfMonth())
            }
            else -> customStart to customEnd
        }
        val startMs = sDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = eDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        Triple(startMs, endMs, "${Formatters.formatDate(sDate)} ~ ${Formatters.formatDate(eDate)}")
    }

    val timeSummary = remember(transactions, rangeStartMillis, rangeEndMillis) {
        SummaryCalculator.calculateTimeRange(transactions, rangeStartMillis, rangeEndMillis)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("数据总结", fontWeight = FontWeight.Bold) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("所有用户总结") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("所选时间段总结") }
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "全部成员全局总结",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "成员总数 (欠费)",
                                        value = "${allSummary.totalMembers}人 (${allSummary.arrearsMembers}欠费)",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "总剩余余额",
                                        value = Formatters.formatCents(allSummary.totalBalanceCents),
                                        valueColor = if (allSummary.totalBalanceCents < 0) ArrearsRed else IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "累计总充值",
                                        value = Formatters.formatCents(allSummary.totalRechargeCents),
                                        valueColor = IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "累计总消费",
                                        value = Formatters.formatCents(allSummary.totalConsumeCents),
                                        valueColor = ExpenseOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "累计总时长",
                                        value = Formatters.formatDuration(allSummary.totalPlayMinutes),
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "各成员明细（点击查看单人总结）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("余额低优先", "消费高优先", "时长长优先").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = allUsersSort == idx,
                                    onClick = { allUsersSort = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    if (sortedMembers.isEmpty()) {
                        item {
                            Text(
                                text = "暂无成员数据",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(sortedMembers, key = { it.id }) { m ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onMemberClick(m.id) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (m.isArchived) "${m.name} (已归档)" else m.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "余额 ${Formatters.formatCents(m.balanceCents)}",
                                            fontWeight = FontWeight.Bold,
                                            color = if (m.balanceCents < 0) ArrearsRed else IncomeGreen
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "充 ${Formatters.formatCents(m.totalRechargeCents)} · 消 ${Formatters.formatCents(m.totalConsumeCents)} · 时长 ${Formatters.formatDuration(m.totalPlayMinutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("今天", "昨天", "本周", "本月", "上月", "自定义").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = rangePreset == idx,
                                    onClick = { rangePreset = idx },
                                    label = { Text(label) }
                                )
                            }
                        }
                        if (rangePreset == 5) {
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
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "统计区间：$rangeLabel",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "期间充值 (${timeSummary.rechargeCount}笔)",
                                        value = Formatters.formatCents(timeSummary.rechargeCents),
                                        valueColor = IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "期间消费 (${timeSummary.playConsumeCount + timeSummary.manualConsumeCount}笔)",
                                        value = Formatters.formatCents(timeSummary.totalConsumeCents),
                                        valueColor = ExpenseOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "区间净变动",
                                        value = Formatters.formatCents(timeSummary.netChangeCents),
                                        valueColor = if (timeSummary.netChangeCents >= 0) IncomeGreen else ArrearsRed,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "总游玩时长",
                                        value = Formatters.formatDuration(timeSummary.totalPlayMinutes),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (timeSummary.giftCents > 0 || timeSummary.manualConsumeCents > 0) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "其中：充值赠送 ${Formatters.formatCents(timeSummary.giftCents)} · 游玩消费 ${Formatters.formatCents(timeSummary.playConsumeCents)} · 其他消费 ${Formatters.formatCents(timeSummary.manualConsumeCents)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "区间内成员明细 (${timeSummary.memberBreakdowns.size} 人有流水)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (timeSummary.memberBreakdowns.isEmpty()) {
                        item {
                            Text(
                                text = "所选时间段内暂无充值或消费记录",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(timeSummary.memberBreakdowns, key = { it.memberId }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onMemberClick(item.memberId) }
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.memberName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "共 ${item.txCount} 笔",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = "充值 ${Formatters.formatCents(item.rechargeCents)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IncomeGreen
                                        )
                                        Text(
                                            text = "消费 ${Formatters.formatCents(item.consumeCents)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ExpenseOrange
                                        )
                                        Text(
                                            text = "游玩 ${Formatters.formatDuration(item.playMinutes)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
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
}

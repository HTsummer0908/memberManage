package com.membermanage.app.ui.summary

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.domain.summary.TrendPeriod
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MetricItem
import com.membermanage.app.ui.components.SimpleDatePickerDialog
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.components.TrendChartCard
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.util.Formatters
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SummaryScreen(
    account: AccountEntity?,
    members: List<MemberEntity>,
    transactions: List<TransactionWithMember>,
    highlightTrendSwitcher: Boolean = false,
    onTrendPeriodInteracted: () -> Unit = {},
    onMemberClick: (Long) -> Unit,
    onSwitchAccount: () -> Unit
) {
    var trendPeriod by remember { mutableStateOf(TrendPeriod.WEEK) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=全局, 1=时段, 2=来源
    var allUsersSort by remember { mutableIntStateOf(0) } // 0=余额升序, 1=消费降序, 2=时长降序

    // Time range filter state: 0=今天, 1=昨天, 2=本周, 3=本月, 4=上月, 5=自定义
    var rangePreset by remember { mutableIntStateOf(3) }
    var customStart by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var customEnd by remember { mutableStateOf(LocalDate.now()) }
    var pickingStart by remember { mutableStateOf(false) }
    var pickingEnd by remember { mutableStateOf(false) }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    val todaySummary = remember(transactions, today) {
        val startMs = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        SummaryCalculator.calculateTimeRange(transactions, startMs, endMs)
    }

    val trend = remember(transactions, trendPeriod, today) {
        SummaryCalculator.calculateTrend(transactions, trendPeriod, today, zone)
    }

    val allSummary = remember(members) { SummaryCalculator.calculateAllUsers(members) }

    val sortedMembers = remember(allSummary.members, allUsersSort) {
        when (allUsersSort) {
            0 -> allSummary.members.sortedBy { it.balanceCents }
            1 -> allSummary.members.sortedByDescending { it.totalConsumeCents }
            else -> allSummary.members.sortedByDescending { it.totalPlayMinutes }
        }
    }

    val sourceBreakdown = remember(members) { SummaryCalculator.calculateSourceBreakdown(members) }

    val (rangeStartMillis, rangeEndMillis, rangeLabel) = remember(rangePreset, customStart, customEnd, today) {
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
                title = {
                    Column {
                        Text(
                            text = account?.displayName ?: "账本概览",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (account != null) {
                            Text(
                                text = "${account.username} · ${allSummary.activeMembers}人",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onSwitchAccount) {
                        Icon(Icons.Default.SwapHoriz, contentDescription = "切换账号")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 今日实时摘要条
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    PrimaryBlue.copy(alpha = 0.12f),
                                    PrimaryIndigo.copy(alpha = 0.08f)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "今日 · ${Formatters.formatDate(today)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "余额 ${Formatters.formatCents(allSummary.totalBalanceCents)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth()) {
                            MetricItem(
                                label = "今日消费",
                                value = Formatters.formatCents(todaySummary.totalConsumeCents),
                                valueColor = ExpenseOrange,
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "今日充值",
                                value = Formatters.formatCents(todaySummary.rechargeCents),
                                valueColor = IncomeGreen,
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "游玩时长",
                                value = Formatters.formatDuration(todaySummary.totalPlayMinutes),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 2. 近一周 / 近一月 / 近一年 消费趋势图
            item {
                TrendChartCard(
                    trend = trend,
                    selectedPeriod = trendPeriod,
                    highlightPeriodSwitcher = highlightTrendSwitcher,
                    onSelectPeriod = {
                        trendPeriod = it
                        onTrendPeriodInteracted()
                    }
                )
            }

            // 3. 维度切换：全局 / 时段 / 来源
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        listOf("全部成员", "时段明细", "客户来源").forEachIndexed { idx, label ->
                            val selected = selectedTab == idx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
                                    .clickable { selectedTab = idx }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    item {
                        LedgerCard {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "成员 (欠费)",
                                        value = "${allSummary.totalMembers} (${allSummary.arrearsMembers})",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "累计充值",
                                        value = Formatters.formatCents(allSummary.totalRechargeCents),
                                        valueColor = IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "累计消费",
                                        value = Formatters.formatCents(allSummary.totalConsumeCents),
                                        valueColor = ExpenseOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("余额低", "消费高", "时长长").forEachIndexed { idx, label ->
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
                            LedgerCard {
                                Text(
                                    text = "暂无成员",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(sortedMembers, key = { it.id }) { m ->
                            LedgerCard(onClick = { onMemberClick(m.id) }) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = if (m.isArchived) "${m.name} · 归档" else m.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (m.source.isNotBlank()) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                StatusPill(
                                                    text = m.source,
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                    contentColor = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Text(
                                            text = Formatters.formatCents(m.balanceCents),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (m.balanceCents < 0) ArrearsRed else IncomeGreen
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "充 ${Formatters.formatCents(m.totalRechargeCents)} · 消 ${Formatters.formatCents(m.totalConsumeCents)} · ${Formatters.formatDuration(m.totalPlayMinutes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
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
                        LedgerCard {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = rangeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "充值 (${timeSummary.rechargeCount}笔)",
                                        value = Formatters.formatCents(timeSummary.rechargeCents),
                                        valueColor = IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "消费 (${timeSummary.playConsumeCount + timeSummary.manualConsumeCount}笔)",
                                        value = Formatters.formatCents(timeSummary.totalConsumeCents),
                                        valueColor = ExpenseOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "实充净变动",
                                        value = Formatters.formatCents(timeSummary.netChangeCents),
                                        valueColor = if (timeSummary.netChangeCents >= 0) IncomeGreen else ArrearsRed,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "游玩时长",
                                        value = Formatters.formatDuration(timeSummary.totalPlayMinutes),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (timeSummary.giftCents > 0 || timeSummary.manualConsumeCents > 0) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "赠 ${Formatters.formatCents(timeSummary.giftCents)} · 游 ${Formatters.formatCents(timeSummary.playConsumeCents)} · 其他 ${Formatters.formatCents(timeSummary.manualConsumeCents)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (timeSummary.memberBreakdowns.isEmpty()) {
                        item {
                            LedgerCard {
                                Text(
                                    text = "该时段暂无记录",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(timeSummary.memberBreakdowns, key = { it.memberId }) { item ->
                            LedgerCard(onClick = { onMemberClick(item.memberId) }) {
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
                                            text = "${item.txCount}笔",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(
                                            text = "充 ${Formatters.formatCents(item.rechargeCents)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = IncomeGreen
                                        )
                                        Text(
                                            text = "消 ${Formatters.formatCents(item.consumeCents)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ExpenseOrange
                                        )
                                        Text(
                                            text = Formatters.formatDuration(item.playMinutes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (sourceBreakdown.isEmpty()) {
                        item {
                            LedgerCard {
                                Text(
                                    text = "暂无成员来源统计",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(sourceBreakdown, key = { it.sourceName }) { s ->
                            LedgerCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = s.sourceName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "${s.memberCount}人 · 余额 ${Formatters.formatCents(s.totalBalanceCents)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "消费 ${Formatters.formatCents(s.totalConsumeCents)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ExpenseOrange
                                    )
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

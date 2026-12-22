package com.membermanage.app.ui.summary

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.domain.summary.TrendPeriod
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MetricItem
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SimpleDatePickerDialog
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.components.TrendChartCard
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryScreen(
    account: AccountEntity?,
    members: List<MemberEntity>,
    transactions: List<TransactionWithMember>,
    consumeCounts: Map<Long, Int>,
    highlightTrendSwitcher: Boolean = false,
    onTrendPeriodInteracted: () -> Unit = {},
    onMemberClick: (Long) -> Unit,
    onSwitchAccount: () -> Unit
) {
    var trendPeriod by remember { mutableStateOf(TrendPeriod.WEEK) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0=全部成员, 1=时段明细, 2=来源, 3=常玩游戏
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
    val repeatSummary = remember(members, transactions) {
        SummaryCalculator.calculateRepeatCustomerSummary(members, transactions)
    }

    val sortedMembers = remember(allSummary.members, allUsersSort) {
        when (allUsersSort) {
            0 -> allSummary.members.sortedBy { it.balanceCents }
            1 -> allSummary.members.sortedByDescending { it.totalConsumeCents }
            else -> allSummary.members.sortedByDescending { it.totalPlayMinutes }
        }
    }

    val sourceBreakdown = remember(members, transactions) {
        SummaryCalculator.calculateSourceBreakdown(members, transactions)
    }
    val gameBreakdown = remember(members, transactions) {
        SummaryCalculator.calculateGameBreakdown(members, transactions)
    }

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
                                text = "${account.username} · 会员 ${allSummary.formalMembersCount} / 临时客 ${allSummary.walkInMembersCount}",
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
                                text = "总余额 ${Formatters.formatCents(allSummary.totalBalanceCents)}",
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
                                label = "现金实收",
                                value = Formatters.formatCents(todaySummary.cashInflowCents),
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

            // 3. 维度切换：全部成员 / 时段明细 / 来源 / 常玩游戏
            item {
                SegmentedPillBar(
                    options = listOf("全部客户", "时段明细", "客户来源", "常玩游戏"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }

            when (selectedTab) {
                0 -> {
                    item {
                        LedgerCard {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "客户 (欠费)",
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
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Text(
                                    text = "复购与客群结构（消费 ≥ 2 次记为回头客）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "总回头客率",
                                        value = formatPercent(repeatSummary.repeatRatePercent),
                                        valueColor = IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "回头 / 消费客",
                                        value = "${repeatSummary.repeatCustomers} / ${repeatSummary.totalConsumingCustomers}人",
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "临时客回头率",
                                        value = formatPercent(repeatSummary.walkInRepeatRatePercent),
                                        valueColor = SecondaryTeal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Text(
                                    text = "正式会员 ${repeatSummary.formalMemberCount}人 (消费 ${Formatters.formatCents(repeatSummary.formalConsumeCents)}) · 临时客 ${repeatSummary.walkInCustomerCount}人 (消费 ${Formatters.formatCents(repeatSummary.walkInConsumeCents)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    item {
                        SegmentedPillBar(
                            options = listOf("余额低优先", "消费高优先", "时长长优先"),
                            selectedIndex = allUsersSort,
                            onSelect = { allUsersSort = it }
                        )
                    }

                    if (sortedMembers.isEmpty()) {
                        item {
                            LedgerCard {
                                Text(
                                    text = "暂无客户",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(sortedMembers, key = { it.id }) { m ->
                            val isWalkIn = m.customerType == CustomerType.WALK_IN
                            val cnt = consumeCounts[m.id] ?: 0
                            LedgerCard(onClick = { onMemberClick(m.id) }) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text(
                                                text = if (m.isArchived) "${m.name} · 归档" else m.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (isWalkIn) {
                                                StatusPill(
                                                    text = "临时客",
                                                    containerColor = SecondaryTeal.copy(alpha = 0.14f),
                                                    contentColor = SecondaryTeal
                                                )
                                            }
                                            if (cnt >= 2) {
                                                StatusPill(
                                                    text = "回头客",
                                                    containerColor = IncomeGreen.copy(alpha = 0.14f),
                                                    contentColor = IncomeGreen
                                                )
                                            }
                                        }
                                        Text(
                                            text = Formatters.formatCents(m.balanceCents),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = when {
                                                m.balanceCents < 0 -> ArrearsRed
                                                m.balanceCents > 0 -> IncomeGreen
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    }
                                    if (m.source.isNotBlank() || m.favoriteGame.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (m.source.isNotBlank()) {
                                                StatusPill(
                                                    text = m.source,
                                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                                    contentColor = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            if (m.favoriteGame.isNotBlank()) {
                                                StatusPill(
                                                    text = m.favoriteGame,
                                                    containerColor = PrimaryIndigo.copy(alpha = 0.12f),
                                                    contentColor = PrimaryIndigo
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "充 ${Formatters.formatCents(m.totalRechargeCents)} · 消 ${Formatters.formatCents(m.totalConsumeCents)} · ${Formatters.formatDuration(m.totalPlayMinutes)} · 消费${cnt}次",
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
                        // Clean 3x2 uniform grid instead of awkward FlowRow wrapping
                        val presetRows = listOf(
                            listOf(0 to "今天", 1 to "昨天", 2 to "本周"),
                            listOf(3 to "本月", 4 to "上月", 5 to "自定义")
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            presetRows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { (idx, label) ->
                                        val selected = rangePreset == idx
                                        Surface(
                                            onClick = { rangePreset = idx },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 9.dp),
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
                        }

                        if (rangePreset == 5) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { pickingStart = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("起 ${Formatters.formatDate(customStart)}")
                                }
                                OutlinedButton(
                                    onClick = { pickingEnd = true },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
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
                                        label = "总消费 (${timeSummary.playConsumeCount + timeSummary.manualConsumeCount}笔)",
                                        value = Formatters.formatCents(timeSummary.totalConsumeCents),
                                        valueColor = ExpenseOrange,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    MetricItem(
                                        label = "实际现金流入 (充值+现结)",
                                        value = Formatters.formatCents(timeSummary.cashInflowCents),
                                        valueColor = IncomeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricItem(
                                        label = "游玩时长",
                                        value = Formatters.formatDuration(timeSummary.totalPlayMinutes),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "现结 ${Formatters.formatCents(timeSummary.directPayConsumeCents)} (${timeSummary.directPayCount}笔) · 余额扣款 ${Formatters.formatCents(timeSummary.balanceConsumeCents)} · 赠金 ${Formatters.formatCents(timeSummary.giftCents)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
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

                2 -> {
                    if (sourceBreakdown.isEmpty()) {
                        item {
                            LedgerCard {
                                Text(
                                    text = "暂无客户来源统计",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(sourceBreakdown, key = { it.sourceName }) { s ->
                            LedgerCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = s.sourceName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            StatusPill(
                                                text = "回头率 ${formatPercent(s.repeatRatePercent)}",
                                                containerColor = IncomeGreen.copy(alpha = 0.14f),
                                                contentColor = IncomeGreen
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatCents(s.totalConsumeCents),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ExpenseOrange
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth()) {
                                        MetricItem(
                                            label = "客户 (临时)",
                                            value = "${s.memberCount} (${s.walkInCount})",
                                            modifier = Modifier.weight(1f)
                                        )
                                        MetricItem(
                                            label = "回头 / 消费",
                                            value = "${s.repeatCount} / ${s.consumingCount}人",
                                            modifier = Modifier.weight(1f)
                                        )
                                        MetricItem(
                                            label = "总游玩时长",
                                            value = Formatters.formatDuration(s.totalPlayMinutes),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    if (gameBreakdown.isEmpty()) {
                        item {
                            LedgerCard {
                                Text(
                                    text = "暂无常玩游戏统计",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(gameBreakdown, key = { it.gameName }) { g ->
                            LedgerCard {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(
                                                text = g.gameName,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            StatusPill(
                                                text = "回头率 ${formatPercent(g.repeatRatePercent)}",
                                                containerColor = PrimaryIndigo.copy(alpha = 0.14f),
                                                contentColor = PrimaryIndigo
                                            )
                                        }
                                        Text(
                                            text = Formatters.formatCents(g.totalConsumeCents),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ExpenseOrange
                                        )
                                    }
                                    Row(Modifier.fillMaxWidth()) {
                                        MetricItem(
                                            label = "客户人数",
                                            value = "${g.customerCount}人",
                                            modifier = Modifier.weight(1f)
                                        )
                                        MetricItem(
                                            label = "回头 / 消费",
                                            value = "${g.repeatCount} / ${g.consumingCount}人",
                                            modifier = Modifier.weight(1f)
                                        )
                                        MetricItem(
                                            label = "总游玩时长",
                                            value = Formatters.formatDuration(g.totalPlayMinutes),
                                            modifier = Modifier.weight(1f)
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

private fun formatPercent(value: Double): String {
    return String.format(Locale.US, "%.1f%%", value)
}

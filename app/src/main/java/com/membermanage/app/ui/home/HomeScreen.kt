package com.membermanage.app.ui.home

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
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
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.ui.components.MetricItem
import com.membermanage.app.ui.components.TransactionCard
import com.membermanage.app.ui.members.AddMemberDialog
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.util.Formatters
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    account: AccountEntity?,
    members: List<MemberEntity>,
    transactions: List<TransactionWithMember>,
    onNavigateToPlayConsume: () -> Unit,
    onNavigateToRecharge: () -> Unit,
    onNavigateToManualConsume: () -> Unit,
    onAddMember: (name: String, phone: String, note: String, initialBalanceCents: Long) -> Unit,
    onVoidTransaction: (Long) -> Unit,
    onSwitchAccount: () -> Unit
) {
    var filterTab by remember { mutableIntStateOf(0) } // 0=全部, 1=充值, 2=消费
    var showVoided by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }

    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)

    val todaySummary = remember(transactions, today) {
        val startMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        SummaryCalculator.calculateTimeRange(transactions, startMillis, endMillis)
    }

    val filteredTransactions = remember(transactions, filterTab, showVoided) {
        transactions.filter { item ->
            val tx = item.transaction
            val matchesVoid = showVoided || !tx.isVoided
            val matchesType = when (filterTab) {
                1 -> tx.type == TransactionType.RECHARGE
                2 -> tx.type == TransactionType.PLAY_CONSUME || tx.type == TransactionType.MANUAL_CONSUME
                else -> true
            }
            matchesVoid && matchesType
        }.take(60)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = account?.displayName ?: "我的账本",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        if (account != null) {
                            Text(
                                text = "当前账号：${account.username} · 共 ${members.count { !it.isArchived }} 位成员",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onSwitchAccount) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "切换账号"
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
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "今日概况 (${Formatters.formatDate(LocalDate.now())})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MetricItem(
                                label = "今日充值",
                                value = Formatters.formatCents(todaySummary.rechargeCents),
                                valueColor = IncomeGreen,
                                modifier = Modifier.weight(1f)
                            )
                            MetricItem(
                                label = "今日消费",
                                value = Formatters.formatCents(todaySummary.totalConsumeCents),
                                valueColor = ExpenseOrange,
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

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onNavigateToPlayConsume,
                            modifier = Modifier.weight(1f).height(52.dp)
                        ) {
                            Icon(Icons.Default.Timer, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("游玩计费", fontWeight = FontWeight.SemiBold)
                        }
                        FilledTonalButton(
                            onClick = onNavigateToRecharge,
                            modifier = Modifier.weight(1f).height(52.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = IncomeGreen.copy(alpha = 0.14f),
                                contentColor = IncomeGreen
                            )
                        ) {
                            Icon(Icons.Default.AddCard, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("成员充值", fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onNavigateToManualConsume,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ShoppingBag, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("其他消费")
                        }
                        OutlinedButton(
                            onClick = { showAddMemberDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("新增成员")
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "最近流水记录",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    FilterChip(
                        selected = showVoided,
                        onClick = { showVoided = !showVoided },
                        label = { Text("含已撤销") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("全部", "仅充值", "仅消费").forEachIndexed { idx, title ->
                        FilterChip(
                            selected = filterTab == idx,
                            onClick = { filterTab = idx },
                            label = { Text(title) }
                        )
                    }
                }
            }

            if (filteredTransactions.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (members.isEmpty()) "暂无成员与流水，先点击上方「新增成员」开始记账吧" else "暂无符合条件的流水记录",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(filteredTransactions, key = { it.transaction.id }) { item ->
                    TransactionCard(
                        item = item,
                        showMemberName = true,
                        onVoidClick = onVoidTransaction
                    )
                }
            }
        }
    }

    if (showAddMemberDialog) {
        AddMemberDialog(
            onDismiss = { showAddMemberDialog = false },
            onConfirm = { name, phone, note, initialCents ->
                onAddMember(name, phone, note, initialCents)
                showAddMemberDialog = false
            }
        )
    }
}

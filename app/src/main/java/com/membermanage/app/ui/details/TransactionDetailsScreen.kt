package com.membermanage.app.ui.details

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.TransactionCard
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private const val PAGE_SIZE = 20

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailsScreen(
    transactions: List<TransactionWithMember>,
    onVoidTransaction: (Long) -> Unit
) {
    var filterTab by remember { mutableIntStateOf(0) } // 0=全部, 1=游玩, 2=消费, 3=充值
    var showVoided by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var displayLimit by remember(filterTab, showVoided, search) { mutableIntStateOf(PAGE_SIZE) }

    val filtered = remember(transactions, filterTab, showVoided, search) {
        transactions.filter { item ->
            val tx = item.transaction
            val matchesVoid = showVoided || !tx.isVoided
            val matchesType = when (filterTab) {
                1 -> tx.type == TransactionType.PLAY_CONSUME
                2 -> tx.type == TransactionType.MANUAL_CONSUME
                3 -> tx.type == TransactionType.RECHARGE
                else -> true
            }
            val matchesSearch = search.isBlank() ||
                item.memberName.contains(search, ignoreCase = true) ||
                tx.note.contains(search, ignoreCase = true)
            matchesVoid && matchesType && matchesSearch
        }
    }

    val visibleItems = remember(filtered, displayLimit) {
        if (filtered.size <= displayLimit) filtered else filtered.subList(0, displayLimit)
    }
    val hasMore = visibleItems.size < filtered.size
    val listState = rememberLazyListState()

    LaunchedEffect(filtered.size, displayLimit) {
        if (!hasMore) return@LaunchedEffect
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= visibleItems.size - 4
        }
            .distinctUntilChanged()
            .collect { nearBottom ->
                if (nearBottom && displayLimit < filtered.size) {
                    displayLimit = (displayLimit + PAGE_SIZE).coerceAtMost(filtered.size)
                }
            }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("流水详情", fontWeight = FontWeight.Bold)
                        Text(
                            text = " · ${filtered.size}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("搜成员或备注") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("全部", "游玩", "消费", "充值").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = filterTab == idx,
                            onClick = { filterTab = idx },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = showVoided,
                        onClick = { showVoided = !showVoided },
                        label = { Text("含已撤销") }
                    )
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (visibleItems.isEmpty()) {
                    item {
                        LedgerCard {
                            Text(
                                text = "暂无符合条件的记录",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = visibleItems,
                        key = { it.transaction.id },
                        contentType = { it.transaction.type }
                    ) { item ->
                        TransactionCard(
                            item = item,
                            showMemberName = true,
                            onVoidClick = onVoidTransaction
                        )
                    }

                    if (hasMore) {
                        item(key = "load_more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                TextButton(
                                    onClick = {
                                        displayLimit = (displayLimit + PAGE_SIZE).coerceAtMost(filtered.size)
                                    }
                                ) {
                                    Text("加载更多 (${visibleItems.size}/${filtered.size})")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MembersScreen(
    members: List<MemberEntity>,
    customerSources: List<CustomerSourceEntity>,
    onMemberClick: (Long) -> Unit,
    onQuickPlayConsume: (Long) -> Unit,
    onQuickRecharge: (Long) -> Unit,
    onAddMember: (name: String, phone: String, note: String, initialBalanceCents: Long, source: String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var sortMode by remember { mutableIntStateOf(0) } // 0=最近, 1=余额少, 2=消费多, 3=时长长
    var selectedSourceFilter by remember { mutableStateOf<String?>(null) }
    var showArchived by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val displayedMembers = remember(members, search, sortMode, showArchived, selectedSourceFilter) {
        val base = members.filter { m ->
            (showArchived || !m.isArchived) &&
                (selectedSourceFilter == null || m.source == selectedSourceFilter) &&
                (search.isBlank() ||
                    m.name.contains(search, ignoreCase = true) ||
                    m.phone.contains(search, ignoreCase = true) ||
                    m.source.contains(search, ignoreCase = true) ||
                    m.note.contains(search, ignoreCase = true))
        }
        when (sortMode) {
            1 -> base.sortedBy { it.balanceCents }
            2 -> base.sortedByDescending { it.totalConsumeCents }
            3 -> base.sortedByDescending { it.totalPlayMinutes }
            else -> base
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("成员", fontWeight = FontWeight.Bold)
                        Text(
                            text = " · ${members.count { !it.isArchived }}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "新客建档")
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
                    placeholder = { Text("搜姓名 / 手机 / 来源") },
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
                    listOf("最近", "余额少", "消费多", "时长长").forEachIndexed { idx, label ->
                        FilterChip(
                            selected = sortMode == idx,
                            onClick = { sortMode = idx },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = showArchived,
                        onClick = { showArchived = !showArchived },
                        label = { Text("含归档") }
                    )
                }
                if (customerSources.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = selectedSourceFilter == null,
                            onClick = { selectedSourceFilter = null },
                            label = { Text("全部来源") }
                        )
                        customerSources.forEach { src ->
                            FilterChip(
                                selected = selectedSourceFilter == src.name,
                                onClick = {
                                    selectedSourceFilter = if (selectedSourceFilter == src.name) null else src.name
                                },
                                label = { Text(src.name) }
                            )
                        }
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (displayedMembers.isEmpty()) {
                    item {
                        LedgerCard {
                            Text(
                                text = "暂无成员，点「+」添加",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = displayedMembers,
                        key = { it.id },
                        contentType = { "member" }
                    ) { member ->
                        MemberItemCard(
                            member = member,
                            onClick = { onMemberClick(member.id) },
                            onQuickPlay = { onQuickPlayConsume(member.id) },
                            onQuickRecharge = { onQuickRecharge(member.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddMemberDialog(
            customerSources = customerSources,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, phone, note, initialCents, source ->
                onAddMember(name, phone, note, initialCents, source)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun MemberItemCard(
    member: MemberEntity,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onQuickRecharge: () -> Unit
) {
    LedgerCard(onClick = onClick) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = member.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (member.source.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(
                            text = member.source,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (member.isArchived) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(
                            text = "归档",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = Formatters.formatCents(member.balanceCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        member.balanceCents < 0 -> ArrearsRed
                        member.balanceCents > 0 -> IncomeGreen
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "充 ${Formatters.formatCents(member.totalRechargeCents)} · 消 ${Formatters.formatCents(member.totalConsumeCents)} · ${Formatters.formatDuration(member.totalPlayMinutes)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val meta = listOf(member.phone, member.note).filter { it.isNotBlank() }.joinToString(" · ")
            if (meta.isNotBlank()) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!member.isArchived) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onQuickPlay,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Text("记游玩")
                    }
                    OutlinedButton(
                        onClick = onQuickRecharge,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        Text("充值")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddMemberDialog(
    customerSources: List<CustomerSourceEntity>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, phone: String, note: String, initialBalanceCents: Long, source: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedSource by remember(customerSources) {
        mutableStateOf(customerSources.firstOrNull()?.name.orEmpty())
    }
    var initialInput by remember { mutableStateOf("") }
    val parsedInitialCents = if (initialInput.isBlank()) 0L else Formatters.parseYuanToCents(initialInput)
    val isInitialInvalid = initialInput.isNotBlank() && parsedInitialCents == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新客建档", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("姓名 *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (customerSources.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "客户来源",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            customerSources.forEach { src ->
                                FilterChip(
                                    selected = selectedSource == src.name,
                                    onClick = {
                                        selectedSource = if (selectedSource == src.name) "" else src.name
                                    },
                                    label = { Text(src.name) }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("手机号") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = initialInput,
                    onValueChange = { initialInput = it },
                    label = { Text("初始余额 (元)") },
                    isError = isInitialInvalid,
                    supportingText = if (isInitialInvalid) {
                        { Text("请输入有效非负金额（最多两位小数）") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val initCents = parsedInitialCents ?: return@TextButton
                    onConfirm(name, phone, note, initCents, selectedSource)
                },
                enabled = name.isNotBlank() && parsedInitialCents != null
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

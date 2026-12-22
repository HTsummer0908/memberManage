package com.membermanage.app.ui.members

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.SearchableTagPickerSheet
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SelectorTriggerRow
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembersScreen(
    members: List<MemberEntity>,
    customerSources: List<CustomerSourceEntity>,
    gameTags: List<GameTagEntity>,
    consumeCounts: Map<Long, Int>,
    onMemberClick: (Long) -> Unit,
    onQuickPlayConsume: (Long) -> Unit,
    onQuickRecharge: (Long) -> Unit,
    onAddMember: (
        name: String,
        phone: String,
        note: String,
        initialBalanceCents: Long,
        source: String,
        customerType: String,
        favoriteGame: String
    ) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var customerTypeFilter by remember { mutableIntStateOf(0) } // 0=全部, 1=正式会员, 2=临时客
    var sortMode by remember { mutableIntStateOf(0) } // 0=最近, 1=余额少, 2=消费多, 3=时长长, 4=消费次数多
    var selectedSourceFilter by remember { mutableStateOf("") }
    var selectedGameFilter by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }

    var showAddDialog by remember { mutableStateOf(false) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showSourceFilterSheet by remember { mutableStateOf(false) }
    var showGameFilterSheet by remember { mutableStateOf(false) }

    val sortLabels = remember { listOf("最近更新", "余额最少", "消费最多", "时长最长", "复购最多") }
    val sourceOptions = remember(customerSources, members) {
        (customerSources.map { it.name } + members.map { it.source.trim() })
            .filter { it.isNotBlank() }
            .distinct()
    }
    val gameOptions = remember(gameTags, members) {
        (gameTags.map { it.name } + members.map { it.favoriteGame.trim() })
            .filter { it.isNotBlank() }
            .distinct()
    }

    val displayedMembers = remember(
        members,
        search,
        customerTypeFilter,
        sortMode,
        showArchived,
        selectedSourceFilter,
        selectedGameFilter,
        consumeCounts
    ) {
        val base = members.filter { m ->
            val matchesArchive = showArchived || !m.isArchived
            val matchesType = when (customerTypeFilter) {
                1 -> m.customerType != CustomerType.WALK_IN
                2 -> m.customerType == CustomerType.WALK_IN
                else -> true
            }
            val matchesSource = selectedSourceFilter.isBlank() || m.source == selectedSourceFilter
            val matchesGame = selectedGameFilter.isBlank() || m.favoriteGame == selectedGameFilter
            val matchesQuery = search.isBlank() ||
                m.name.contains(search, ignoreCase = true) ||
                m.phone.contains(search, ignoreCase = true) ||
                m.source.contains(search, ignoreCase = true) ||
                m.favoriteGame.contains(search, ignoreCase = true) ||
                m.note.contains(search, ignoreCase = true)
            matchesArchive && matchesType && matchesSource && matchesGame && matchesQuery
        }
        when (sortMode) {
            1 -> base.sortedBy { it.balanceCents }
            2 -> base.sortedByDescending { it.totalConsumeCents }
            3 -> base.sortedByDescending { it.totalPlayMinutes }
            4 -> base.sortedByDescending { consumeCounts[it.id] ?: 0 }
            else -> base
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("客户", fontWeight = FontWeight.Bold)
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
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("搜姓名 / 手机 / 来源 / 常玩游戏") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "清空")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                SegmentedPillBar(
                    options = listOf("全部", "正式会员", "临时客"),
                    selectedIndex = customerTypeFilter,
                    onSelect = { customerTypeFilter = it }
                )

                // Single-row horizontally scrollable filter pills (never wraps awkwardly)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    item {
                        FilterDropdownPill(
                            text = "排序：${sortLabels[sortMode]}",
                            active = sortMode != 0,
                            hasChevron = true,
                            onClick = { showSortSheet = true }
                        )
                    }
                    item {
                        FilterDropdownPill(
                            text = if (selectedSourceFilter.isBlank()) "来源：全部" else "来源：$selectedSourceFilter",
                            active = selectedSourceFilter.isNotBlank(),
                            hasChevron = true,
                            onClick = { showSourceFilterSheet = true }
                        )
                    }
                    item {
                        FilterDropdownPill(
                            text = if (selectedGameFilter.isBlank()) "游戏：全部" else "游戏：$selectedGameFilter",
                            active = selectedGameFilter.isNotBlank(),
                            hasChevron = true,
                            onClick = { showGameFilterSheet = true }
                        )
                    }
                    item {
                        FilterDropdownPill(
                            text = "含归档",
                            active = showArchived,
                            hasChevron = false,
                            onClick = { showArchived = !showArchived }
                        )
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
                                text = "暂无符合条件的客户，点右上角「+」建档",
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
                            consumeCount = consumeCounts[member.id] ?: 0,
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
            gameTags = gameTags,
            existingGameNames = gameOptions,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, phone, note, initialCents, source, customerType, favoriteGame ->
                onAddMember(name, phone, note, initialCents, source, customerType, favoriteGame)
                showAddDialog = false
            }
        )
    }

    if (showSortSheet) {
        SearchableTagPickerSheet(
            title = "排序方式",
            options = sortLabels,
            selectedValue = sortLabels[sortMode],
            allowCustomInput = false,
            allowClear = false,
            placeholder = "搜索排序项",
            onSelect = { chosen ->
                val idx = sortLabels.indexOf(chosen)
                if (idx >= 0) sortMode = idx
            },
            onDismiss = { showSortSheet = false }
        )
    }

    if (showSourceFilterSheet) {
        SearchableTagPickerSheet(
            title = "按来源筛选",
            options = sourceOptions,
            selectedValue = selectedSourceFilter,
            allowCustomInput = false,
            allowClear = true,
            clearLabel = "全部来源",
            placeholder = "搜索来源",
            onSelect = { selectedSourceFilter = it },
            onDismiss = { showSourceFilterSheet = false }
        )
    }

    if (showGameFilterSheet) {
        SearchableTagPickerSheet(
            title = "按常玩游戏筛选",
            options = gameOptions,
            selectedValue = selectedGameFilter,
            allowCustomInput = false,
            allowClear = true,
            clearLabel = "全部游戏",
            placeholder = "搜索游戏",
            onSelect = { selectedGameFilter = it },
            onDismiss = { showGameFilterSheet = false }
        )
    }
}

@Composable
private fun FilterDropdownPill(
    text: String,
    active: Boolean,
    hasChevron: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            if (hasChevron) {
                Spacer(modifier = Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MemberItemCard(
    member: MemberEntity,
    consumeCount: Int,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
    onQuickRecharge: () -> Unit
) {
    val isWalkIn = member.customerType == CustomerType.WALK_IN
    LedgerCard(onClick = onClick) {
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
                        text = member.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isWalkIn) {
                        StatusPill(
                            text = "临时客",
                            containerColor = SecondaryTeal.copy(alpha = 0.14f),
                            contentColor = SecondaryTeal
                        )
                    }
                    if (consumeCount >= 2) {
                        StatusPill(
                            text = "回头客",
                            containerColor = IncomeGreen.copy(alpha = 0.14f),
                            contentColor = IncomeGreen
                        )
                    }
                    if (member.isArchived) {
                        StatusPill(
                            text = "归档",
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = Formatters.formatCents(member.balanceCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        member.balanceCents < 0 -> ArrearsRed
                        member.balanceCents > 0 -> IncomeGreen
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (member.source.isNotBlank() || member.favoriteGame.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (member.source.isNotBlank()) {
                        StatusPill(
                            text = member.source,
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (member.favoriteGame.isNotBlank()) {
                        StatusPill(
                            text = member.favoriteGame,
                            containerColor = PrimaryIndigo.copy(alpha = 0.12f),
                            contentColor = PrimaryIndigo
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "充 ${Formatters.formatCents(member.totalRechargeCents)} · 消 ${Formatters.formatCents(member.totalConsumeCents)} · ${Formatters.formatDuration(member.totalPlayMinutes)} · 消费${consumeCount}次",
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

@Composable
fun AddMemberDialog(
    customerSources: List<CustomerSourceEntity>,
    gameTags: List<GameTagEntity> = emptyList(),
    existingGameNames: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        phone: String,
        note: String,
        initialBalanceCents: Long,
        source: String,
        customerType: String,
        favoriteGame: String
    ) -> Unit
) {
    var customerType by remember { mutableStateOf(CustomerType.MEMBER) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var selectedSource by remember(customerSources) {
        mutableStateOf(customerSources.firstOrNull()?.name.orEmpty())
    }
    var selectedGame by remember { mutableStateOf("") }
    var initialInput by remember { mutableStateOf("") }
    var showSourcePicker by remember { mutableStateOf(false) }
    var showGamePicker by remember { mutableStateOf(false) }

    val parsedInitialCents = if (customerType == CustomerType.WALK_IN || initialInput.isBlank()) {
        0L
    } else {
        Formatters.parseYuanToCents(initialInput)
    }
    val isInitialInvalid = customerType == CustomerType.MEMBER &&
        initialInput.isNotBlank() &&
        parsedInitialCents == null

    val sourceOptions = remember(customerSources) { customerSources.map { it.name } }
    val gameOptions = remember(gameTags, existingGameNames) {
        (gameTags.map { it.name } + existingGameNames).filter { it.isNotBlank() }.distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新客建档", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SegmentedPillBar(
                    options = listOf("正式会员", "临时客"),
                    selectedIndex = if (customerType == CustomerType.WALK_IN) 1 else 0,
                    onSelect = { idx ->
                        customerType = if (idx == 1) CustomerType.WALK_IN else CustomerType.MEMBER
                    }
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("姓名 / 昵称 *") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                SelectorTriggerRow(
                    label = "客户来源",
                    value = selectedSource,
                    placeholder = "点击选择来源",
                    leadingIcon = Icons.Default.Label,
                    onClick = { showSourcePicker = true }
                )
                SelectorTriggerRow(
                    label = "最常玩的游戏",
                    value = selectedGame,
                    placeholder = "点击选择或输入游戏",
                    leadingIcon = Icons.Default.SportsEsports,
                    onClick = { showGamePicker = true }
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("手机号") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                if (customerType == CustomerType.MEMBER) {
                    OutlinedTextField(
                        value = initialInput,
                        onValueChange = { initialInput = it },
                        label = { Text("初始余额 (元)") },
                        isError = isInitialInvalid,
                        supportingText = if (isInitialInvalid) {
                            { Text("请输入有效非负金额（最多两位小数）") }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val initCents = parsedInitialCents ?: return@TextButton
                    onConfirm(name, phone, note, initCents, selectedSource, customerType, selectedGame)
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

    if (showSourcePicker) {
        SearchableTagPickerSheet(
            title = "选择客户来源",
            options = sourceOptions,
            selectedValue = selectedSource,
            allowCustomInput = true,
            clearLabel = "不填来源",
            onSelect = { selectedSource = it },
            onDismiss = { showSourcePicker = false }
        )
    }

    if (showGamePicker) {
        SearchableTagPickerSheet(
            title = "最常玩的游戏",
            options = gameOptions,
            selectedValue = selectedGame,
            placeholder = "搜索或输入新游戏",
            allowCustomInput = true,
            clearLabel = "暂不设置",
            onSelect = { selectedGame = it },
            onDismiss = { showGamePicker = false }
        )
    }
}

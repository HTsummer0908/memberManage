package com.membermanage.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.repository.AddonDraft
import com.membermanage.app.data.repository.RuleDraft
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SimpleTimePickerDialog
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.util.Formatters
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingConfigsScreen(
    configs: List<BillingConfigWithRules>,
    onBack: () -> Unit,
    onCreateConfig: () -> Unit,
    onEditConfig: (Long) -> Unit,
    onSetDefault: (Long) -> Unit,
    onDeleteConfig: (Long) -> Unit
) {
    var pendingDelete by remember { mutableStateOf<BillingConfigWithRules?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("计费方案管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onCreateConfig) {
                Icon(Icons.Default.Add, contentDescription = "新建方案")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(configs, key = { it.config.id }) { item ->
                val cfg = item.config
                val sortedRules = item.rules.sortedBy { it.sortOrder }
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEditConfig(cfg.id) }
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = cfg.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                if (cfg.isDefault) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = MaterialTheme.shapes.small
                                    ) {
                                        Text(
                                            text = "默认",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Row {
                                IconButton(onClick = { onSetDefault(cfg.id) }) {
                                    Icon(
                                        imageVector = if (cfg.isDefault) Icons.Default.Star else Icons.Default.StarBorder,
                                        contentDescription = "设为默认",
                                        tint = if (cfg.isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (configs.size > 1) {
                                    IconButton(onClick = { pendingDelete = item }) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "删除方案",
                                            tint = ArrearsRed
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = "${Formatters.formatBillingUnit(cfg.billingUnitMinutes)} · 未覆盖时段兜底 ${Formatters.formatCents(cfg.defaultHourlyPriceCents)}/小时",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (sortedRules.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            sortedRules.forEach { rule ->
                                Text(
                                    text = "• ${rule.label}：${BillingCalculator.formatMinute(rule.startMinuteOfDay)} ~ ${BillingCalculator.formatMinute(rule.endMinuteOfDay)}  →  ${Formatters.formatCents(rule.hourlyPriceCents)}/小时",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        val sortedAddons = item.addons.sortedBy { it.sortOrder }
                        if (sortedAddons.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            sortedAddons.forEach { addon ->
                                val timeDesc = if (addon.hasTimeRange) {
                                    "${BillingCalculator.formatMinute(addon.startMinuteOfDay)}~${BillingCalculator.formatMinute(addon.endMinuteOfDay)}"
                                } else {
                                    "全天可用"
                                }
                                val defaultDesc = if (addon.defaultEnabled) " · 默认触发" else ""
                                Text(
                                    text = "+ [附加] ${addon.name}：+${Formatters.formatCents(addon.extraHourlyPriceCents)}/小时 ($timeDesc$defaultDesc)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PrimaryIndigo
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除计费方案？") },
            text = { Text("确认删除「${target.config.name}」吗？已记录的历史流水明细快照不受影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteConfig(target.config.id)
                        pendingDelete = null
                    }
                ) { Text("删除", color = ArrearsRed) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillingConfigEditScreen(
    existingConfig: BillingConfigWithRules?,
    onBack: () -> Unit,
    onSave: (
        configId: Long?,
        name: String,
        defaultHourlyPriceCents: Long,
        billingUnitMinutes: Int,
        isDefault: Boolean,
        rules: List<RuleDraft>,
        addons: List<AddonDraft>
    ) -> Unit
) {
    var name by remember(existingConfig) {
        mutableStateOf(existingConfig?.config?.name ?: "")
    }
    var defaultPriceInput by remember(existingConfig) {
        mutableStateOf(
            Formatters.formatCentsInput(existingConfig?.config?.defaultHourlyPriceCents ?: 2000L)
        )
    }
    var billingUnitMinutes by remember(existingConfig) {
        mutableIntStateOf(existingConfig?.config?.billingUnitMinutes ?: 30)
    }
    var isDefault by remember(existingConfig) {
        mutableStateOf(existingConfig?.config?.isDefault ?: false)
    }

    val rules = remember(existingConfig) {
        mutableStateListOf<RuleDraft>().apply {
            existingConfig?.rules?.sortedBy { it.sortOrder }?.forEach { r ->
                add(
                    RuleDraft(
                        label = r.label,
                        startMinuteOfDay = r.startMinuteOfDay,
                        endMinuteOfDay = r.endMinuteOfDay,
                        hourlyPriceCents = r.hourlyPriceCents
                    )
                )
            }
        }
    }

    val addons = remember(existingConfig) {
        mutableStateListOf<AddonDraft>().apply {
            existingConfig?.addons?.sortedBy { it.sortOrder }?.forEach { a ->
                add(
                    AddonDraft(
                        name = a.name,
                        extraHourlyPriceCents = a.extraHourlyPriceCents,
                        hasTimeRange = a.hasTimeRange,
                        startMinuteOfDay = a.startMinuteOfDay,
                        endMinuteOfDay = a.endMinuteOfDay,
                        defaultEnabled = a.defaultEnabled
                    )
                )
            }
        }
    }

    var editingRuleIndex by remember { mutableStateOf<Int?>(null) } // -1 means adding new rule
    var editingAddonIndex by remember { mutableStateOf<Int?>(null) } // -1 means adding new addon

    val validationError = remember(rules.toList()) {
        BillingCalculator.validateRules(
            rules.mapIndexed { idx, d ->
                PriceRuleEntity(
                    accountId = 0L,
                    configId = 0L,
                    label = d.label,
                    startMinuteOfDay = d.startMinuteOfDay,
                    endMinuteOfDay = d.endMinuteOfDay,
                    hourlyPriceCents = d.hourlyPriceCents,
                    sortOrder = idx
                )
            }
        )
    }

    val addonValidationError = remember(addons.toList()) {
        BillingCalculator.validateAddons(
            addons.mapIndexed { idx, a ->
                BillingAddonEntity(
                    accountId = 0L,
                    configId = 0L,
                    name = a.name,
                    extraHourlyPriceCents = a.extraHourlyPriceCents,
                    hasTimeRange = a.hasTimeRange,
                    startMinuteOfDay = if (a.hasTimeRange) a.startMinuteOfDay else 0,
                    endMinuteOfDay = if (a.hasTimeRange) a.endMinuteOfDay else 1440,
                    defaultEnabled = a.defaultEnabled,
                    sortOrder = idx
                )
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existingConfig == null) "新建计费方案" else "编辑计费方案") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("方案名称 *") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val parsedDefaultPrice = Formatters.parseYuanToCents(defaultPriceInput)
                        OutlinedTextField(
                            value = defaultPriceInput,
                            onValueChange = { defaultPriceInput = it },
                            label = { Text("默认单价 (元/时)") },
                            isError = defaultPriceInput.isNotBlank() && parsedDefaultPrice == null,
                            supportingText = if (defaultPriceInput.isNotBlank() && parsedDefaultPrice == null) {
                                { Text("请输入有效非负价格（最多两位小数）") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = "计费步长",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                        val unitRows = listOf(
                            listOf(30 to "每30分钟 (默认)", 1 to "按分钟精确"),
                            listOf(15 to "每15分钟", 60 to "每60分钟")
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            unitRows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { (unit, label) ->
                                        val selected = billingUnitMinutes == unit
                                        Surface(
                                            onClick = { billingUnitMinutes = unit },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            ),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { isDefault = !isDefault }
                        ) {
                            Checkbox(checked = isDefault, onCheckedChange = { isDefault = it })
                            Text("设为默认计费方案")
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
                    Column {
                        Text(
                            text = "时间段价格区间 (${rules.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "支持跨午夜时段（如 22:00 ~ 02:00）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { editingRuleIndex = -1 }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("添加时段")
                    }
                }
            }

            if (validationError != null) {
                item {
                    Text(
                        text = validationError,
                        color = ArrearsRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            items(rules.size) { index ->
                val rule = rules[index]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingRuleIndex = index }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rule.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${BillingCalculator.formatMinute(rule.startMinuteOfDay)} ~ ${BillingCalculator.formatMinute(rule.endMinuteOfDay)} · ${Formatters.formatCents(rule.hourlyPriceCents)}/小时",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { rules.removeAt(index) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "删除时段", tint = ArrearsRed)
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "计费附加项 (${addons.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "如夜场加收、竞技模式，可在结算时按需叠加或移除",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = { editingAddonIndex = -1 }) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("添加附加")
                    }
                }
            }

            if (addonValidationError != null) {
                item {
                    Text(
                        text = addonValidationError,
                        color = ArrearsRed,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            items(addons.size) { index ->
                val addon = addons[index]
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { editingAddonIndex = index }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = addon.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                if (addon.defaultEnabled) {
                                    StatusPill(
                                        text = "默认触发",
                                        containerColor = PrimaryIndigo.copy(alpha = 0.14f),
                                        contentColor = PrimaryIndigo
                                    )
                                }
                            }
                            val rangeText = if (addon.hasTimeRange) {
                                "${BillingCalculator.formatMinute(addon.startMinuteOfDay)} ~ ${BillingCalculator.formatMinute(addon.endMinuteOfDay)}"
                            } else {
                                "全天可用"
                            }
                            Text(
                                text = "+${Formatters.formatCents(addon.extraHourlyPriceCents)}/小时 · $rangeText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { addons.removeAt(index) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "删除附加项", tint = ArrearsRed)
                        }
                    }
                }
            }

            item {
                val defaultPriceCents = Formatters.parseYuanToCents(defaultPriceInput)
                val canSave = name.isNotBlank() &&
                    defaultPriceCents != null &&
                    defaultPriceCents >= 0L &&
                    validationError == null &&
                    addonValidationError == null
                Button(
                    onClick = {
                        val defaultCents = defaultPriceCents ?: return@Button
                        onSave(
                            existingConfig?.config?.id,
                            name,
                            defaultCents,
                            billingUnitMinutes,
                            isDefault,
                            rules.toList(),
                            addons.toList()
                        )
                    },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text("保存计费方案", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    editingRuleIndex?.let { idx ->
        val existing = if (idx in rules.indices) rules[idx] else null
        PriceRuleDialog(
            initialRule = existing,
            onDismiss = { editingRuleIndex = null },
            onConfirm = { newRule ->
                if (idx in rules.indices) {
                    rules[idx] = newRule
                } else {
                    rules.add(newRule)
                }
                editingRuleIndex = null
            }
        )
    }

    editingAddonIndex?.let { idx ->
        val existing = if (idx in addons.indices) addons[idx] else null
        BillingAddonDialog(
            initialAddon = existing,
            onDismiss = { editingAddonIndex = null },
            onConfirm = { newAddon ->
                if (idx in addons.indices) {
                    addons[idx] = newAddon
                } else {
                    addons.add(newAddon)
                }
                editingAddonIndex = null
            }
        )
    }
}

@Composable
private fun PriceRuleDialog(
    initialRule: RuleDraft?,
    onDismiss: () -> Unit,
    onConfirm: (RuleDraft) -> Unit
) {
    var label by remember { mutableStateOf(initialRule?.label ?: "") }
    var startMinute by remember { mutableIntStateOf(initialRule?.startMinuteOfDay ?: 9 * 60) }
    var endMinute by remember { mutableIntStateOf(initialRule?.endMinuteOfDay ?: 18 * 60) }
    var priceInput by remember {
        mutableStateOf(
            if (initialRule != null) Formatters.formatCentsInput(initialRule.hourlyPriceCents) else "20"
        )
    }
    var pickStartTime by remember { mutableStateOf(false) }
    var pickEndTime by remember { mutableStateOf(false) }

    val priceCents = Formatters.parseYuanToCents(priceInput)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialRule == null) "添加价格区间" else "编辑价格区间") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("时段名称（如：日场 / 黄金晚场）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = { pickStartTime = true }, modifier = Modifier.weight(1f)) {
                        Text("起 ${BillingCalculator.formatMinute(startMinute)}")
                    }
                    OutlinedButton(onClick = { pickEndTime = true }, modifier = Modifier.weight(1f)) {
                        Text("止 ${BillingCalculator.formatMinute(endMinute)}")
                    }
                }
                TextButton(
                    onClick = { endMinute = 24 * 60 },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("设为全天末尾 24:00")
                }
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    label = { Text("每小时价格（元/小时）") },
                    isError = priceInput.isNotBlank() && priceCents == null,
                    supportingText = if (priceInput.isNotBlank() && priceCents == null) {
                        { Text("请输入有效非负价格（最多两位小数）") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(
                        RuleDraft(
                            label = label.trim().ifEmpty { "自定义时段" },
                            startMinuteOfDay = startMinute,
                            endMinuteOfDay = endMinute,
                            hourlyPriceCents = priceCents ?: 0L
                        )
                    )
                },
                enabled = priceCents != null && priceCents >= 0L && startMinute != endMinute
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (pickStartTime) {
        val safeStart = startMinute.coerceIn(0, 1439)
        SimpleTimePickerDialog(
            initialTime = LocalTime.of(safeStart / 60, safeStart % 60),
            onDismiss = { pickStartTime = false },
            onConfirm = { t ->
                startMinute = t.hour * 60 + t.minute
                pickStartTime = false
            }
        )
    }

    if (pickEndTime) {
        val normalizedEnd = (endMinute % 1440).coerceIn(0, 1439)
        SimpleTimePickerDialog(
            initialTime = LocalTime.of(normalizedEnd / 60, normalizedEnd % 60),
            onDismiss = { pickEndTime = false },
            onConfirm = { t ->
                val m = t.hour * 60 + t.minute
                endMinute = if (m == 0) 24 * 60 else m
                pickEndTime = false
            }
        )
    }
}

@Composable
private fun BillingAddonDialog(
    initialAddon: AddonDraft?,
    onDismiss: () -> Unit,
    onConfirm: (AddonDraft) -> Unit
) {
    var name by remember { mutableStateOf(initialAddon?.name.orEmpty()) }
    var priceInput by remember {
        mutableStateOf(
            if (initialAddon != null) Formatters.formatCentsInput(initialAddon.extraHourlyPriceCents) else "5"
        )
    }
    var hasTimeRange by remember { mutableStateOf(initialAddon?.hasTimeRange ?: false) }
    var startMinute by remember {
        mutableIntStateOf(
            if (initialAddon?.hasTimeRange == true) initialAddon.startMinuteOfDay else 18 * 60
        )
    }
    var endMinute by remember {
        mutableIntStateOf(
            if (initialAddon?.hasTimeRange == true) initialAddon.endMinuteOfDay else 24 * 60
        )
    }
    var defaultEnabled by remember { mutableStateOf(initialAddon?.defaultEnabled ?: false) }
    var pickStartTime by remember { mutableStateOf(false) }
    var pickEndTime by remember { mutableStateOf(false) }

    val priceCents = Formatters.parseYuanToCents(priceInput)
    val invalidRange = hasTimeRange && startMinute == endMinute

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialAddon == null) "添加计费附加项" else "编辑计费附加项") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("附加项名称（如：夜场费 / 竞技模式）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceInput,
                    onValueChange = { priceInput = it },
                    label = { Text("每小时加收（元/小时）") },
                    isError = priceInput.isNotBlank() && priceCents == null,
                    supportingText = if (priceInput.isNotBlank() && priceCents == null) {
                        { Text("请输入有效非负金额（最多两位小数）") }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "生效范围",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                SegmentedPillBar(
                    options = listOf("全天可用", "指定时段触发"),
                    selectedIndex = if (hasTimeRange) 1 else 0,
                    onSelect = { idx ->
                        val enableRange = idx == 1
                        if (enableRange && !hasTimeRange && startMinute == 0 && endMinute == 1440) {
                            startMinute = 18 * 60
                            endMinute = 24 * 60
                        }
                        hasTimeRange = enableRange
                    }
                )

                if (hasTimeRange) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { pickStartTime = true }, modifier = Modifier.weight(1f)) {
                            Text("起 ${BillingCalculator.formatMinute(startMinute)}")
                        }
                        OutlinedButton(onClick = { pickEndTime = true }, modifier = Modifier.weight(1f)) {
                            Text("止 ${BillingCalculator.formatMinute(endMinute)}")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = { endMinute = 24 * 60 },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text("设为全天末尾 24:00")
                        }
                        if (startMinute > endMinute) {
                            Text(
                                text = "跨天时段",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryIndigo
                            )
                        }
                    }
                    if (invalidRange) {
                        Text(
                            text = "触发开始与结束时间不能相同",
                            style = MaterialTheme.typography.bodySmall,
                            color = ArrearsRed
                        )
                    }
                }

                Surface(
                    onClick = { defaultEnabled = !defaultEnabled },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = defaultEnabled,
                            onCheckedChange = { defaultEnabled = it }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "结算时默认勾选触发",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "下单自动勾选（若设时段则仅在该时段计费），结账时仍可取消",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    onConfirm(
                        AddonDraft(
                            name = trimmed,
                            extraHourlyPriceCents = priceCents ?: 0L,
                            hasTimeRange = hasTimeRange,
                            startMinuteOfDay = if (hasTimeRange) startMinute else 0,
                            endMinuteOfDay = if (hasTimeRange) endMinute else 1440,
                            defaultEnabled = defaultEnabled
                        )
                    )
                },
                enabled = name.isNotBlank() && priceCents != null && priceCents >= 0L && !invalidRange
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    if (pickStartTime) {
        val safeStart = startMinute.coerceIn(0, 1439)
        SimpleTimePickerDialog(
            initialTime = LocalTime.of(safeStart / 60, safeStart % 60),
            onDismiss = { pickStartTime = false },
            onConfirm = { t ->
                startMinute = t.hour * 60 + t.minute
                pickStartTime = false
            }
        )
    }

    if (pickEndTime) {
        val normalizedEnd = (endMinute % 1440).coerceIn(0, 1439)
        SimpleTimePickerDialog(
            initialTime = LocalTime.of(normalizedEnd / 60, normalizedEnd % 60),
            onDismiss = { pickEndTime = false },
            onConfirm = { t ->
                val m = t.hour * 60 + t.minute
                endMinute = if (m == 0) 24 * 60 else m
                pickEndTime = false
            }
        )
    }
}

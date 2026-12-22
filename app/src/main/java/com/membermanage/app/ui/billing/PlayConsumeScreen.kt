package com.membermanage.app.ui.billing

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.BillingResult
import com.membermanage.app.ui.components.BillingConfigPickerSheet
import com.membermanage.app.ui.components.DurationWheelPickerDialog
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MemberSearchPickerSheet
import com.membermanage.app.ui.components.SearchableTagPickerSheet
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SelectorTriggerRow
import com.membermanage.app.ui.components.SimpleDatePickerDialog
import com.membermanage.app.ui.components.WheelTimePickerDialog
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayConsumeScreen(
    members: List<MemberEntity>,
    customerSources: List<CustomerSourceEntity>,
    gameTags: List<GameTagEntity>,
    billingConfigs: List<BillingConfigWithRules>,
    consumeCounts: Map<Long, Int>,
    preselectedMemberId: Long?,
    isSubmitting: Boolean = false,
    isTutorialMode: Boolean = false,
    onSkipTutorial: () -> Unit = {},
    onBack: () -> Unit,
    onConfirmExisting: (
        memberId: Long,
        configName: String,
        startMillis: Long,
        endMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        note: String
    ) -> Unit,
    onConfirmWalkIn: (
        name: String,
        phone: String,
        source: String,
        favoriteGame: String,
        memberNote: String,
        configName: String,
        startMillis: Long,
        endMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        txNote: String
    ) -> Unit
) {
    val activeMembers = remember(members) { members.filter { !it.isArchived } }
    var isWalkInMode by remember(preselectedMemberId, activeMembers) {
        mutableStateOf(preselectedMemberId == null && activeMembers.isEmpty())
    }
    var selectedMemberId by remember(preselectedMemberId, activeMembers) {
        mutableStateOf(
            preselectedMemberId?.takeIf { id -> activeMembers.any { it.id == id } }
                ?: activeMembers.firstOrNull()?.id
        )
    }
    val selectedMember = activeMembers.firstOrNull { it.id == selectedMemberId }

    // Walk-in form state
    var walkInName by remember { mutableStateOf("") }
    var walkInPhone by remember { mutableStateOf("") }
    var walkInSource by remember(customerSources) {
        mutableStateOf(customerSources.firstOrNull()?.name.orEmpty())
    }
    var walkInGame by remember { mutableStateOf("") }

    var paymentMode by remember { mutableStateOf(PaymentMode.BALANCE) }
    LaunchedEffect(isWalkInMode, selectedMember?.id) {
        paymentMode = if (isWalkInMode || selectedMember?.customerType == CustomerType.WALK_IN) {
            PaymentMode.DIRECT_PAY
        } else {
            PaymentMode.BALANCE
        }
    }

    val autoWalkInName = remember(walkInSource, members) {
        val prefix = if (walkInSource.isNotBlank()) "${walkInSource}散客" else "临时散客"
        val dateCode = LocalDate.now().format(DateTimeFormatter.ofPattern("MMdd"))
        val stem = "$prefix-$dateCode-"
        val maxSeq = members
            .mapNotNull { m ->
                if (m.name.startsWith(stem)) {
                    m.name.removePrefix(stem).toIntOrNull()
                } else null
            }
            .maxOrNull() ?: 0
        "%s%02d".format(stem, maxSeq + 1)
    }

    // Detect potential repeat customer when typing walk-in name or phone
    val matchedExistingMember = remember(isWalkInMode, walkInName, walkInPhone, activeMembers) {
        if (!isWalkInMode) null
        else {
            val n = walkInName.trim()
            val p = walkInPhone.trim()
            if (n.isEmpty() && p.isEmpty()) null
            else activeMembers.firstOrNull { m ->
                (n.isNotEmpty() && m.name.equals(n, ignoreCase = true)) ||
                    (p.length >= 4 && m.phone.isNotBlank() && m.phone.contains(p))
            }
        }
    }

    // Billing config
    var selectedConfigId by remember(billingConfigs) {
        mutableStateOf(
            billingConfigs.firstOrNull { it.config.isDefault }?.config?.id
                ?: billingConfigs.firstOrNull()?.config?.id
        )
    }
    val selectedConfig = remember(billingConfigs, selectedConfigId) {
        billingConfigs.firstOrNull { it.config.id == selectedConfigId }
            ?: billingConfigs.firstOrNull()
    }
    var selectedAddonIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(selectedConfig?.config?.id, selectedConfig?.addons) {
        selectedAddonIds = selectedConfig?.addons
            ?.filter { it.defaultEnabled }
            ?.map { it.id }
            ?.toSet()
            .orEmpty()
    }

    // Start & End times (completely decoupled date and time pickers)
    val nowTruncated = remember { LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
    var startTime by remember { mutableStateOf(nowTruncated.minusHours(1)) }
    var endTime by remember { mutableStateOf(nowTruncated) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showDurationWheelPicker by remember { mutableStateOf(false) }

    // Sheet dialogs
    var showMemberSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showGameSheet by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }

    var note by remember { mutableStateOf("") }
    var finalAmountInput by remember { mutableStateOf("") }
    var userEditedAmount by remember { mutableStateOf(false) }

    val selectedAddons = remember(selectedConfig, selectedAddonIds) {
        selectedConfig?.addons?.filter { it.id in selectedAddonIds }.orEmpty()
    }

    val billingResult = remember(startTime, endTime, selectedConfig, selectedAddons) {
        if (selectedConfig == null || !endTime.isAfter(startTime)) {
            BillingResult(0, 0, 0L, emptyList())
        } else {
            BillingCalculator.calculate(
                startTime,
                endTime,
                selectedConfig.config,
                selectedConfig.rules,
                selectedAddons
            )
        }
    }

    LaunchedEffect(billingResult.totalCents, startTime, endTime, selectedConfigId, selectedAddonIds) {
        if (!userEditedAmount) {
            finalAmountInput = Formatters.formatCentsInput(billingResult.totalCents)
        }
    }

    val parsedFinalAmountCents = Formatters.parseYuanToCents(finalAmountInput)
    val isAmountError = finalAmountInput.isNotBlank() && parsedFinalAmountCents == null
    val finalAmountCents = parsedFinalAmountCents ?: 0L

    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }

    val sourceOptions = remember(customerSources) { customerSources.map { it.name } }
    val gameOptions = remember(gameTags, members) {
        (gameTags.map { it.name } + members.map { it.favoriteGame.trim() })
            .filter { it.isNotBlank() }
            .distinct()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("游玩时长计费", fontWeight = FontWeight.Bold) },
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
            if (isTutorialMode) {
                item {
                    LedgerCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "引导 3/5 · 已预选「体验客·小明」，直接点底部「确认扣款」体验",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onSkipTutorial) {
                                Text("跳过")
                            }
                        }
                    }
                }
            }

            // 1. 选择客户 / 临时散客
            item {
                LedgerCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "1. 消费客户",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        SegmentedPillBar(
                            options = listOf("已有客户", "临时散客 (新客)"),
                            selectedIndex = if (isWalkInMode) 1 else 0,
                            onSelect = { idx -> isWalkInMode = idx == 1 }
                        )

                        if (!isWalkInMode) {
                            if (activeMembers.isEmpty()) {
                                Text(
                                    text = "当前暂无已有客户，可切换右侧「临时散客」直接记账。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                val sub = selectedMember?.let { m ->
                                    val typeText = if (m.customerType == CustomerType.WALK_IN) "临时客" else "正式会员"
                                    listOfNotNull(
                                        typeText,
                                        m.source.takeIf { it.isNotBlank() },
                                        m.favoriteGame.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                }
                                SelectorTriggerRow(
                                    label = "选择客户（支持搜索）",
                                    value = selectedMember?.name ?: "",
                                    placeholder = "点击搜索选择客户",
                                    leadingIcon = Icons.Default.Person,
                                    supportingText = sub,
                                    trailingBadge = selectedMember?.let { Formatters.formatCents(it.balanceCents) },
                                    trailingBadgeColor = when {
                                        (selectedMember?.balanceCents ?: 0L) < 0L -> ArrearsRed
                                        (selectedMember?.balanceCents ?: 0L) > 0L -> IncomeGreen
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    onClick = { showMemberSheet = true }
                                )
                            }
                        } else {
                            OutlinedTextField(
                                value = walkInName,
                                onValueChange = { walkInName = it },
                                label = { Text("客户名称 / 闲鱼ID（留空自动编号）") },
                                placeholder = { Text(autoWalkInName) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                trailingIcon = {
                                    if (walkInName.isBlank()) {
                                        TextButton(onClick = { walkInName = autoWalkInName }) {
                                            Text("填入编号")
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (matchedExistingMember != null) {
                                val hitCount = consumeCounts[matchedExistingMember.id] ?: 0
                                Surface(
                                    onClick = {
                                        isWalkInMode = false
                                        selectedMemberId = matchedExistingMember.id
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = IncomeGreen.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, IncomeGreen.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "检测到历史客户「${matchedExistingMember.name}」(消费${hitCount}次)",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = IncomeGreen,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "直接复用 →",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = IncomeGreen
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SelectorTriggerRow(
                                    label = "来源",
                                    value = walkInSource,
                                    placeholder = "选择来源",
                                    leadingIcon = Icons.Default.Label,
                                    onClick = { showSourceSheet = true },
                                    modifier = Modifier.weight(1f)
                                )
                                SelectorTriggerRow(
                                    label = "常玩游戏",
                                    value = walkInGame,
                                    placeholder = "选择/输入",
                                    leadingIcon = Icons.Default.SportsEsports,
                                    onClick = { showGameSheet = true },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            OutlinedTextField(
                                value = walkInPhone,
                                onValueChange = { walkInPhone = it },
                                label = { Text("手机号 / 联系方式（选填，方便识别回头客）") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Settlement mode
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "结算方式",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SegmentedPillBar(
                                options = listOf("扣会员余额", "当场现结 (不扣余额)"),
                                selectedIndex = if (paymentMode == PaymentMode.DIRECT_PAY) 1 else 0,
                                onSelect = { idx ->
                                    paymentMode = if (idx == 1) PaymentMode.DIRECT_PAY else PaymentMode.BALANCE
                                }
                            )
                        }
                    }
                }
            }

            // 2. 选择计费方案
            item {
                LedgerCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "2. 计费方案",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (billingConfigs.isEmpty()) {
                            Text("暂无计费方案，请先到配置页添加。", color = ArrearsRed)
                        } else {
                            val cfg = selectedConfig?.config
                            val addons = selectedConfig?.addons.orEmpty()
                            SelectorTriggerRow(
                                label = "当前方案",
                                value = if (cfg != null) {
                                    cfg.name + if (cfg.isDefault) " (默认)" else ""
                                } else "",
                                leadingIcon = Icons.Default.Tune,
                                supportingText = cfg?.let {
                                    val addonSummary = if (addons.isNotEmpty()) " · ${addons.size}项附加" else ""
                                    "${Formatters.formatBillingUnit(it.billingUnitMinutes)} · 兜底 ${Formatters.formatCents(it.defaultHourlyPriceCents)}/h$addonSummary"
                                },
                                onClick = { showConfigSheet = true }
                            )
                            if (selectedConfig != null && addons.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "可选附加项（已选 ${selectedAddons.size}/${addons.size}）",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "可叠加或取消默认项",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                addons.forEach { addon ->
                                    val checked = addon.id in selectedAddonIds
                                    val preview = remember(startTime, endTime, selectedConfig, addon) {
                                        if (!endTime.isAfter(startTime)) {
                                            null
                                        } else {
                                            BillingCalculator.previewAddonForRange(
                                                startTime,
                                                endTime,
                                                selectedConfig.config,
                                                addon
                                            )
                                        }
                                    }
                                    val toggleAddon = {
                                        selectedAddonIds = if (checked) {
                                            selectedAddonIds - addon.id
                                        } else {
                                            selectedAddonIds + addon.id
                                        }
                                    }
                                    val rangeDesc = if (addon.hasTimeRange) {
                                        "${BillingCalculator.formatMinute(addon.startMinuteOfDay)}~${BillingCalculator.formatMinute(addon.endMinuteOfDay)}触发"
                                    } else {
                                        "全天可用"
                                    }
                                    val triggerDesc = when {
                                        preview == null -> "请先选择有效时间段"
                                        preview.matchedMinutes <= 0 -> "当前时段未触发"
                                        else -> "触发 ${preview.matchedMinutes}分"
                                    }
                                    Surface(
                                        onClick = toggleAddon,
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (checked) {
                                            SecondaryTeal.copy(alpha = 0.08f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (checked) {
                                                SecondaryTeal.copy(alpha = 0.45f)
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                            }
                                        ),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { toggleAddon() }
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Text(
                                                        text = addon.name,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (addon.defaultEnabled) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = SecondaryTeal.copy(alpha = 0.14f)
                                                        ) {
                                                            Text(
                                                                text = "默认",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = SecondaryTeal,
                                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = "+${Formatters.formatCents(addon.extraHourlyPriceCents)}/h · $rangeDesc · $triggerDesc",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(6.dp))
                                            val amountLabel = when {
                                                !checked -> "未选"
                                                preview == null || preview.amountCents <= 0L -> "¥0.00"
                                                else -> "+${Formatters.formatCents(preview.amountCents)}"
                                            }
                                            val amountColor = when {
                                                checked && preview != null && preview.amountCents > 0L -> SecondaryTeal
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Text(
                                                text = amountLabel,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = amountColor
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. 选择时间段（日期/时间分离 + 滚轮设时长 + 不覆盖结束时间）
            item {
                LedgerCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "3. 游玩时间段",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )

                        // Start Date + Start Time (separate!)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "开始时间",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DateTimePillButton(
                                    icon = Icons.Default.CalendarMonth,
                                    text = startTime.format(dateFmt),
                                    onClick = { showStartDatePicker = true },
                                    modifier = Modifier.weight(1.15f)
                                )
                                DateTimePillButton(
                                    icon = Icons.Default.AccessTime,
                                    text = startTime.format(timeFmt),
                                    onClick = { showStartTimePicker = true },
                                    modifier = Modifier.weight(0.85f)
                                )
                            }
                        }

                        // End Date + End Time (separate!)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "结束时间",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DateTimePillButton(
                                    icon = Icons.Default.CalendarMonth,
                                    text = endTime.format(dateFmt),
                                    isError = !endTime.isAfter(startTime),
                                    onClick = { showEndDatePicker = true },
                                    modifier = Modifier.weight(1.15f)
                                )
                                DateTimePillButton(
                                    icon = Icons.Default.AccessTime,
                                    text = endTime.format(timeFmt),
                                    isError = !endTime.isAfter(startTime),
                                    onClick = { showEndTimePicker = true },
                                    modifier = Modifier.weight(0.85f)
                                )
                            }
                        }

                        // Duration wheel trigger
                        Surface(
                            onClick = { showDurationWheelPicker = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Schedule,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (billingResult.actualMinutes > 0) {
                                            "当前时长：${Formatters.formatDuration(billingResult.actualMinutes)}"
                                        } else {
                                            "按游玩时长快速推算结束时间"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = "滚轮设时长 ▾",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (!endTime.isAfter(startTime)) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "结束时间需晚于开始时间（未自动修改您已设定的结束时间）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ArrearsRed
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            endTime = endTime.plusDays(1)
                                            userEditedAmount = false
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("结束日期 +1 天", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            endTime = startTime.plusHours(1)
                                            userEditedAmount = false
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text("从开始顺延 1 小时", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. 自动计费明细预览与确认
            item {
                LedgerCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "4. 计费明细预览",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (billingResult.actualMinutes <= 0) {
                            Text(
                                text = "请先选择有效的起止时间段",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("实际游玩时长", style = MaterialTheme.typography.bodyMedium)
                                Text(Formatters.formatDuration(billingResult.actualMinutes), fontWeight = FontWeight.Medium)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("计费折算时长", style = MaterialTheme.typography.bodyMedium)
                                Text(Formatters.formatDuration(billingResult.billedMinutes), fontWeight = FontWeight.Medium)
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))

                            billingResult.segments.forEach { seg ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val prefix = if (seg.isAddon) "+ " else ""
                                    Text(
                                        text = "$prefix${seg.label} ${seg.rangeText} (${seg.minutes}分 × ${Formatters.formatCents(seg.hourlyPriceCents)}/h)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (seg.isAddon) SecondaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (seg.isAddon) "+${Formatters.formatCents(seg.amountCents)}" else Formatters.formatCents(seg.amountCents),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (seg.isAddon) SecondaryTeal else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))

                            if (billingResult.addonTotalCents > 0L) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "基础 + 附加",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "${Formatters.formatCents(billingResult.baseTotalCents)} + ${Formatters.formatCents(billingResult.addonTotalCents)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = SecondaryTeal
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("系统计算总额", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = Formatters.formatCents(billingResult.totalCents),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = ExpenseOrange
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = finalAmountInput,
                                onValueChange = {
                                    finalAmountInput = it
                                    userEditedAmount = true
                                },
                                label = { Text("实收金额 (元，可微调抹零)") },
                                isError = isAmountError,
                                supportingText = if (isAmountError) {
                                    { Text("请输入有效非负金额（最多两位小数）") }
                                } else null,
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("消费备注（选填，如桌号/人数）") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            if (paymentMode == PaymentMode.DIRECT_PAY) {
                                Text(
                                    text = "结算说明：当场现结 ${Formatters.formatCents(finalAmountCents)}，不扣除账户余额，计入消费与现金实收统计。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryTeal,
                                    fontWeight = FontWeight.Medium
                                )
                            } else if (!isWalkInMode && selectedMember != null) {
                                val afterBalance = selectedMember.balanceCents - finalAmountCents
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("当前余额：${Formatters.formatCents(selectedMember.balanceCents)}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "扣款后余额：${Formatters.formatCents(afterBalance)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (afterBalance < 0) ArrearsRed else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (afterBalance < 0) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = ArrearsRed
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "余额不足，确认后将记为欠费 ${Formatters.formatCents(-afterBalance)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ArrearsRed
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                val hasValidCustomer = isWalkInMode || selectedMember != null
                val canSubmit = !isSubmitting &&
                    hasValidCustomer &&
                    selectedConfig != null &&
                    billingResult.actualMinutes > 0 &&
                    parsedFinalAmountCents != null &&
                    parsedFinalAmountCents >= 0L

                Button(
                    onClick = {
                        val config = selectedConfig ?: return@Button
                        val amount = parsedFinalAmountCents ?: return@Button
                        val zone = ZoneId.systemDefault()
                        val startMillis = startTime.atZone(zone).toInstant().toEpochMilli()
                        val endMillis = endTime.atZone(zone).toInstant().toEpochMilli()
                        if (isWalkInMode) {
                            val finalName = walkInName.trim().ifEmpty { autoWalkInName }
                            onConfirmWalkIn(
                                finalName,
                                walkInPhone,
                                walkInSource,
                                walkInGame,
                                "",
                                config.config.name,
                                startMillis,
                                endMillis,
                                billingResult,
                                amount,
                                paymentMode,
                                note
                            )
                        } else {
                            val member = selectedMember ?: return@Button
                            onConfirmExisting(
                                member.id,
                                config.config.name,
                                startMillis,
                                endMillis,
                                billingResult,
                                amount,
                                paymentMode,
                                note
                            )
                        }
                    },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "正在保存..."
                            canSubmit && paymentMode == PaymentMode.DIRECT_PAY -> "确认现结 ${Formatters.formatCents(finalAmountCents)}"
                            canSubmit -> "确认扣款 ${Formatters.formatCents(finalAmountCents)}"
                            else -> "请完善计费信息"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    // Separate Start Date / Start Time / End Date / End Time Pickers (never overwrite endTime when changing startTime)
    if (showStartDatePicker) {
        SimpleDatePickerDialog(
            initialDate = startTime.toLocalDate(),
            onDismiss = { showStartDatePicker = false },
            onConfirm = { pickedDate ->
                startTime = LocalDateTime.of(pickedDate, startTime.toLocalTime())
                userEditedAmount = false
                showStartDatePicker = false
            }
        )
    }

    if (showStartTimePicker) {
        WheelTimePickerDialog(
            initialTime = startTime.toLocalTime(),
            title = "选择开始时间",
            onDismiss = { showStartTimePicker = false },
            onConfirm = { pickedTime ->
                startTime = LocalDateTime.of(startTime.toLocalDate(), pickedTime)
                userEditedAmount = false
                showStartTimePicker = false
            }
        )
    }

    if (showEndDatePicker) {
        SimpleDatePickerDialog(
            initialDate = endTime.toLocalDate(),
            onDismiss = { showEndDatePicker = false },
            onConfirm = { pickedDate ->
                endTime = LocalDateTime.of(pickedDate, endTime.toLocalTime())
                userEditedAmount = false
                showEndDatePicker = false
            }
        )
    }

    if (showEndTimePicker) {
        WheelTimePickerDialog(
            initialTime = endTime.toLocalTime(),
            title = "选择结束时间",
            onDismiss = { showEndTimePicker = false },
            onConfirm = { pickedTime ->
                endTime = LocalDateTime.of(endTime.toLocalDate(), pickedTime)
                userEditedAmount = false
                showEndTimePicker = false
            }
        )
    }

    if (showDurationWheelPicker) {
        val currentMins = ChronoUnit.MINUTES.between(startTime, endTime)
            .takeIf { it in 1L..(24L * 60L) }?.toInt() ?: 60
        DurationWheelPickerDialog(
            initialHours = currentMins / 60,
            initialMinutes = currentMins % 60,
            startTime = startTime,
            onDismiss = { showDurationWheelPicker = false },
            onConfirm = { hours, minutes ->
                endTime = startTime.plusHours(hours.toLong()).plusMinutes(minutes.toLong())
                userEditedAmount = false
                showDurationWheelPicker = false
            }
        )
    }

    if (showMemberSheet) {
        MemberSearchPickerSheet(
            title = "选择消费客户",
            members = activeMembers,
            selectedMemberId = selectedMemberId,
            consumeCounts = consumeCounts,
            onSelect = { m -> selectedMemberId = m.id },
            onDismiss = { showMemberSheet = false }
        )
    }

    if (showSourceSheet) {
        SearchableTagPickerSheet(
            title = "选择客户来源",
            options = sourceOptions,
            selectedValue = walkInSource,
            placeholder = "搜索或输入来源",
            allowCustomInput = true,
            clearLabel = "不填来源",
            onSelect = { walkInSource = it },
            onDismiss = { showSourceSheet = false }
        )
    }

    if (showGameSheet) {
        SearchableTagPickerSheet(
            title = "最常玩的游戏",
            options = gameOptions,
            selectedValue = walkInGame,
            placeholder = "搜索或输入新游戏名称",
            allowCustomInput = true,
            clearLabel = "暂不设置",
            onSelect = { walkInGame = it },
            onDismiss = { showGameSheet = false }
        )
    }

    if (showConfigSheet) {
        BillingConfigPickerSheet(
            configs = billingConfigs,
            selectedConfigId = selectedConfig?.config?.id,
            onSelect = { cwr ->
                selectedConfigId = cwr.config.id
                userEditedAmount = false
            },
            onDismiss = { showConfigSheet = false }
        )
    }
}

@Composable
private fun DateTimePillButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    isError: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isError) {
            ArrearsRed.copy(alpha = 0.08f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            1.dp,
            if (isError) ArrearsRed else MaterialTheme.colorScheme.outline
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isError) ArrearsRed else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isError) ArrearsRed else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

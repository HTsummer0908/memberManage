package com.membermanage.app.ui.billing

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.BillingResult
import com.membermanage.app.domain.billing.PlayBillPolicy
import com.membermanage.app.domain.billing.PlaySegmentInput
import com.membermanage.app.domain.billing.PlaySegmentRecord
import com.membermanage.app.domain.billing.QuickDurationPresets
import com.membermanage.app.ui.components.BillingConfigPickerSheet
import com.membermanage.app.ui.components.ClockTimePickerDialog
import com.membermanage.app.ui.components.DurationWheelPickerDialog
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MemberSearchPickerSheet
import com.membermanage.app.ui.components.SearchableTagPickerSheet
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SelectorTriggerRow
import com.membermanage.app.ui.components.SimpleDatePickerDialog
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

private data class ExtraPlaySegmentDraft(
    val id: String,
    val configId: Long,
    val durationMinutes: Int
)

private val playSegmentJsonCodec = Json { ignoreUnknownKeys = true; encodeDefaults = true }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayConsumeScreen(
    members: List<MemberEntity>,
    customerSources: List<CustomerSourceEntity>,
    gameTags: List<GameTagEntity>,
    billingConfigs: List<BillingConfigWithRules>,
    consumeCounts: Map<Long, Int>,
    preselectedMemberId: Long?,
    quickDurations: List<Int> = QuickDurationPresets.DEFAULT_MINUTES,
    editingTransaction: TransactionWithMember? = null,
    isSubmitting: Boolean = false,
    isTutorialMode: Boolean = false,
    onSkipTutorial: () -> Unit = {},
    onBack: () -> Unit,
    onConfirmExisting: (
        memberId: Long,
        configId: Long?,
        configName: String,
        selectedAddonNames: List<String>,
        startMillis: Long,
        endMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        note: String,
        playSegmentsJson: String
    ) -> Unit,
    onConfirmWalkIn: (
        name: String,
        phone: String,
        source: String,
        favoriteGame: String,
        memberNote: String,
        configId: Long?,
        configName: String,
        selectedAddonNames: List<String>,
        startMillis: Long,
        endMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        txNote: String,
        playSegmentsJson: String
    ) -> Unit,
    onConfirmEdit: (
        txId: Long,
        configId: Long?,
        configName: String,
        selectedAddonNames: List<String>,
        startMillis: Long,
        endMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        note: String,
        playSegmentsJson: String
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _, _ -> }
) {
    val editTx = editingTransaction?.transaction
    val isEditMode = editTx != null
    val zone = ZoneId.systemDefault()

    val activeMembers = remember(members, editTx?.memberId) {
        members.filter { !it.isArchived || it.id == editTx?.memberId }
    }
    var isWalkInMode by remember(preselectedMemberId, activeMembers, isEditMode) {
        mutableStateOf(!isEditMode && preselectedMemberId == null && activeMembers.isEmpty())
    }
    var selectedMemberId by remember(preselectedMemberId, activeMembers, editTx?.memberId) {
        mutableStateOf(
            when {
                editTx != null -> editTx.memberId
                preselectedMemberId != null && activeMembers.any { it.id == preselectedMemberId } -> preselectedMemberId
                else -> activeMembers.firstOrNull()?.id
            }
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

    var paymentMode by remember(editTx?.id) {
        mutableStateOf(editTx?.paymentMode ?: PaymentMode.BALANCE)
    }
    LaunchedEffect(isWalkInMode, selectedMember?.id, isEditMode) {
        if (!isEditMode) {
            paymentMode = if (isWalkInMode || selectedMember?.customerType == CustomerType.WALK_IN) {
                PaymentMode.DIRECT_PAY
            } else {
                PaymentMode.BALANCE
            }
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

    val savedSegmentRecords = remember(editTx?.id, editTx?.playSegmentsJson) {
        val raw = editTx?.playSegmentsJson.orEmpty()
        if (raw.isBlank()) emptyList()
        else runCatching { playSegmentJsonCodec.decodeFromString<List<PlaySegmentRecord>>(raw) }.getOrDefault(emptyList())
    }

    // Billing config
    var selectedConfigId by remember(billingConfigs, editTx?.id) {
        val initialCfg = when {
            savedSegmentRecords.isNotEmpty() -> {
                billingConfigs.firstOrNull { it.config.id == savedSegmentRecords.first().configId }
                    ?: billingConfigs.firstOrNull { it.config.name == savedSegmentRecords.first().configName }
            }
            editTx != null -> PlayBillPolicy.resolveConfigForTransaction(editTx, billingConfigs)
            else -> null
        }
        mutableStateOf(
            initialCfg?.config?.id
                ?: billingConfigs.firstOrNull { it.config.isDefault }?.config?.id
                ?: billingConfigs.firstOrNull()?.config?.id
        )
    }
    val selectedConfig = remember(billingConfigs, selectedConfigId) {
        billingConfigs.firstOrNull { it.config.id == selectedConfigId }
            ?: billingConfigs.firstOrNull()
    }
    var selectedAddonIds by remember(editTx?.id) { mutableStateOf<Set<Long>>(emptySet()) }
    var initializedAddonConfigId by remember(editTx?.id) { mutableStateOf<Long?>(null) }

    LaunchedEffect(selectedConfig?.config?.id, selectedConfig?.addons, editTx?.id) {
        val cfg = selectedConfig ?: return@LaunchedEffect
        val cfgId = cfg.config.id
        if (initializedAddonConfigId == cfgId) return@LaunchedEffect

        if (editTx != null && initializedAddonConfigId == null) {
            val savedNames = PlayBillPolicy.decodeAddonNames(
                selectedAddonNamesJson = editTx.selectedAddonNamesJson,
                feeBreakdownJson = editTx.feeBreakdownJson
            ).toSet()
            selectedAddonIds = cfg.addons
                .filter { it.name in savedNames }
                .map { it.id }
                .toSet()
        } else {
            selectedAddonIds = cfg.addons
                .filter { it.defaultEnabled }
                .map { it.id }
                .toSet()
        }
        initializedAddonConfigId = cfgId
    }

    // Start & End times for primary (or first) segment
    val nowTruncated = remember { LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
    var startTime by remember(editTx?.id) {
        val initStartMillis = savedSegmentRecords.firstOrNull()?.startMillis ?: editTx?.startTimeMillis
        val initStart = initStartMillis?.let {
            LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone).truncatedTo(ChronoUnit.MINUTES)
        } ?: nowTruncated.minusHours(1)
        mutableStateOf(initStart)
    }
    var endTime by remember(editTx?.id) {
        val initEndMillis = savedSegmentRecords.firstOrNull()?.endMillis ?: editTx?.endTimeMillis
        val initEnd = initEndMillis?.let {
            LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone).truncatedTo(ChronoUnit.MINUTES)
        } ?: nowTruncated
        mutableStateOf(initEnd)
    }

    // Optional contiguous cross-mode segments (段 2, 段 3...)
    var extraSegments by remember(editTx?.id, billingConfigs) {
        val initExtras = if (savedSegmentRecords.size > 1) {
            savedSegmentRecords.drop(1).map { rec ->
                val matchedCfgId = billingConfigs.firstOrNull { it.config.id == rec.configId }?.config?.id
                    ?: billingConfigs.firstOrNull { it.config.name == rec.configName }?.config?.id
                    ?: billingConfigs.firstOrNull()?.config?.id
                    ?: rec.configId
                val mins = ((rec.endMillis - rec.startMillis) / 60_000L).toInt().coerceAtLeast(30)
                ExtraPlaySegmentDraft(
                    id = UUID.randomUUID().toString(),
                    configId = matchedCfgId,
                    durationMinutes = mins
                )
            }
        } else emptyList()
        mutableStateOf(initExtras)
    }
    var pickingExtraConfigIndex by remember { mutableIntStateOf(-1) }
    var pickingExtraDurationIndex by remember { mutableIntStateOf(-1) }

    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }
    var showDurationWheelPicker by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    // Sheet dialogs
    var showMemberSheet by remember { mutableStateOf(false) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showGameSheet by remember { mutableStateOf(false) }
    var showConfigSheet by remember { mutableStateOf(false) }

    var note by remember(editTx?.id) { mutableStateOf(editTx?.note.orEmpty()) }
    var finalAmountInput by remember(editTx?.id) {
        mutableStateOf(editTx?.let { Formatters.formatCentsInput(it.amountCents) }.orEmpty())
    }
    var userEditedAmount by remember(editTx?.id) {
        mutableStateOf(editTx != null && editTx.amountCents != editTx.calculatedCents)
    }

    val selectedAddons = remember(selectedConfig, selectedAddonIds) {
        selectedConfig?.addons?.filter { it.id in selectedAddonIds }.orEmpty()
    }

    val segmentInputs = remember(startTime, endTime, selectedConfig, extraSegments, billingConfigs) {
        val baseCfg = selectedConfig ?: return@remember emptyList()
        if (!endTime.isAfter(startTime)) return@remember emptyList()
        buildList {
            add(PlaySegmentInput(startTime, endTime, baseCfg.config, baseCfg.rules))
            var cursor = endTime
            for (extra in extraSegments) {
                val cfg = billingConfigs.firstOrNull { it.config.id == extra.configId } ?: baseCfg
                val nextEnd = cursor.plusMinutes(extra.durationMinutes.toLong().coerceAtLeast(1L))
                add(PlaySegmentInput(cursor, nextEnd, cfg.config, cfg.rules))
                cursor = nextEnd
            }
        }
    }

    val overallEndTime = remember(segmentInputs, endTime) {
        segmentInputs.lastOrNull()?.end ?: endTime
    }

    val combinedConfigName = remember(segmentInputs, selectedConfig) {
        if (segmentInputs.isEmpty()) selectedConfig?.config?.name.orEmpty()
        else segmentInputs.map { it.config.name }.distinct().joinToString(" + ")
    }

    val billingResult = remember(segmentInputs, selectedAddons) {
        if (segmentInputs.isEmpty()) {
            BillingResult(0, 0, 0L, emptyList())
        } else {
            BillingCalculator.calculateMultiSegment(segmentInputs, selectedAddons)
        }
    }

    LaunchedEffect(billingResult.totalCents, startTime, endTime, selectedConfigId, selectedAddonIds, extraSegments) {
        if (!userEditedAmount) {
            finalAmountInput = Formatters.formatCentsInput(billingResult.totalCents)
        }
    }

    val parsedFinalAmountCents = Formatters.parseYuanToCents(finalAmountInput)
    val isAmountError = finalAmountInput.isNotBlank() && parsedFinalAmountCents == null
    val finalAmountCents = parsedFinalAmountCents ?: 0L

    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateTimePreviewFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm") }
    val effectiveQuickDurations = remember(quickDurations) {
        QuickDurationPresets.normalize(quickDurations).ifEmpty { QuickDurationPresets.DEFAULT_MINUTES }
    }

    val availableBalanceForCombined = remember(isEditMode, editTx, selectedMember) {
        val m = selectedMember ?: return@remember 0L
        if (editTx != null) {
            m.balanceCents + PaymentMode.balanceDeductedCents(
                paymentMode = editTx.paymentMode,
                amountCents = editTx.amountCents,
                directPayCents = editTx.directPayCents
            )
        } else {
            m.balanceCents
        }
    }
    val canCombinedPay = !isWalkInMode &&
        selectedMember != null &&
        availableBalanceForCombined > 0L &&
        finalAmountCents > availableBalanceForCombined

    LaunchedEffect(canCombinedPay, availableBalanceForCombined) {
        if (!canCombinedPay && paymentMode == PaymentMode.COMBINED) {
            paymentMode = if (availableBalanceForCombined <= 0L) PaymentMode.DIRECT_PAY else PaymentMode.BALANCE
        }
    }

    val projectedBalanceAfter = remember(isEditMode, editTx, selectedMember, paymentMode, finalAmountCents) {
        val m = selectedMember ?: return@remember 0L
        if (editTx != null) {
            PlayBillPolicy.calculateAdjustedBalance(
                memberBalanceCents = m.balanceCents,
                oldPaymentMode = editTx.paymentMode,
                oldAmountCents = editTx.amountCents,
                newPaymentMode = paymentMode,
                newAmountCents = finalAmountCents,
                oldDirectPayCents = editTx.directPayCents
            )
        } else {
            val alloc = PaymentMode.resolveAllocation(paymentMode, m.balanceCents, finalAmountCents)
            m.balanceCents - alloc.balanceDeductedCents
        }
    }

    val sourceOptions = remember(customerSources) { customerSources.map { it.name } }
    val gameOptions = remember(gameTags, members) {
        (gameTags.map { it.name } + members.map { it.favoriteGame.trim() })
            .filter { it.isNotBlank() }
            .distinct()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (isEditMode) "修改游玩账单" else "游玩时长计费",
                        fontWeight = FontWeight.Bold
                    )
                },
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
            if (isEditMode && editTx != null) {
                item {
                    LedgerCard(containerColor = SecondaryTeal.copy(alpha = 0.1f), borderColor = SecondaryTeal.copy(alpha = 0.35f)) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "正在修改进行中 / 结束 1 小时内的账单",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = SecondaryTeal
                            )
                            Text(
                                text = "原账单实收 ${Formatters.formatCents(editTx.amountCents)} · 保存后将自动同步客户余额与统计",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isTutorialMode && !isEditMode) {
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

                        if (isEditMode) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = selectedMember?.name ?: editingTransaction?.memberName.orEmpty(),
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "修改账单时不可变更客户",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    selectedMember?.let { m ->
                                        Text(
                                            text = "余额 ${Formatters.formatCents(m.balanceCents)}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (m.balanceCents < 0L) ArrearsRed else IncomeGreen
                                        )
                                    }
                                }
                            }
                        } else {
                            SegmentedPillBar(
                                options = listOf("已有客户", "临时散客 (新客)"),
                                selectedIndex = if (isWalkInMode) 1 else 0,
                                onSelect = { idx -> isWalkInMode = idx == 1 }
                            )
                        }

                        if (!isEditMode && !isWalkInMode) {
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
                        }
                        if (!isEditMode && isWalkInMode) {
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
                            if (canCombinedPay) {
                                SegmentedPillBar(
                                    options = listOf("扣会员余额", "组合支付", "当场现结"),
                                    selectedIndex = when (paymentMode) {
                                        PaymentMode.COMBINED -> 1
                                        PaymentMode.DIRECT_PAY -> 2
                                        else -> 0
                                    },
                                    onSelect = { idx ->
                                        paymentMode = when (idx) {
                                            1 -> PaymentMode.COMBINED
                                            2 -> PaymentMode.DIRECT_PAY
                                            else -> PaymentMode.BALANCE
                                        }
                                    }
                                )
                            } else {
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
                                    val preview = remember(startTime, overallEndTime, selectedConfig, addon) {
                                        if (!overallEndTime.isAfter(startTime)) {
                                            null
                                        } else {
                                            BillingCalculator.previewAddonForRange(
                                                startTime,
                                                overallEndTime,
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

                        // Quick duration presets (user-configurable) + custom circular wheel
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "快捷选择时长（可在「配置 → 快捷时长选项」中调整）",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                effectiveQuickDurations.forEach { presetMinutes ->
                                    val isSelected = billingResult.actualMinutes == presetMinutes
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = {
                                            endTime = startTime.plusMinutes(presetMinutes.toLong())
                                            userEditedAmount = false
                                        },
                                        label = {
                                            Text(
                                                text = QuickDurationPresets.formatLabel(presetMinutes),
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                            )
                                        }
                                    )
                                }
                                FilterChip(
                                    selected = false,
                                    onClick = { showDurationWheelPicker = true },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Schedule,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("自定义") }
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

                        // Optional contiguous cross-mode segments (e.g., 休闲 -> 竞技)
                        if (billingConfigs.isNotEmpty() && endTime.isAfter(startTime)) {
                            if (extraSegments.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    text = "后续交叉模式段（连续衔接）",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                var cursor = endTime
                                extraSegments.forEachIndexed { idx, extra ->
                                    val segStart = cursor
                                    val segEnd = segStart.plusMinutes(extra.durationMinutes.toLong())
                                    cursor = segEnd
                                    val segCfg = billingConfigs.firstOrNull { it.config.id == extra.configId } ?: selectedConfig
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    StatusPill(
                                                        text = "第 ${idx + 2} 段",
                                                        containerColor = PrimaryBlue.copy(alpha = 0.14f),
                                                        contentColor = PrimaryBlue
                                                    )
                                                    Text(
                                                        text = "${segStart.format(timeFmt)} ~ ${segEnd.format(timeFmt)} (${Formatters.formatDuration(extra.durationMinutes)})",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        extraSegments = extraSegments.toMutableList().apply { removeAt(idx) }
                                                        userEditedAmount = false
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteOutline,
                                                        contentDescription = "删除分段",
                                                        modifier = Modifier.size(18.dp),
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { pickingExtraConfigIndex = idx },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = segCfg?.config?.name ?: "选方案",
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                OutlinedButton(
                                                    onClick = { pickingExtraDurationIndex = idx },
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("改时长")
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val lastCfgId = extraSegments.lastOrNull()?.configId ?: selectedConfig?.config?.id ?: billingConfigs.first().config.id
                                    val nextCfg = billingConfigs.firstOrNull { it.config.id != lastCfgId } ?: billingConfigs.first()
                                    extraSegments = extraSegments + ExtraPlaySegmentDraft(
                                        id = UUID.randomUUID().toString(),
                                        configId = nextCfg.config.id,
                                        durationMinutes = 60
                                    )
                                    userEditedAmount = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("添加下一段交叉模式")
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
                                trailingIcon = if (userEditedAmount && finalAmountCents != billingResult.totalCents) {
                                    {
                                        TextButton(
                                            onClick = {
                                                userEditedAmount = false
                                                finalAmountInput = Formatters.formatCentsInput(billingResult.totalCents)
                                            }
                                        ) {
                                            Text("重算")
                                        }
                                    }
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
                            } else if (paymentMode == PaymentMode.COMBINED && canCombinedPay) {
                                val directPart = (finalAmountCents - availableBalanceForCombined).coerceAtLeast(0L)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("可用余额：${Formatters.formatCents(availableBalanceForCombined)}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${if (isEditMode) "修改后" else "扣款后"}余额：${Formatters.formatCents(projectedBalanceAfter)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = SecondaryTeal
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "组合支付：扣余额 ${Formatters.formatCents(availableBalanceForCombined)}（余额归零）+ 当场现结 ${Formatters.formatCents(directPart)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryTeal,
                                    fontWeight = FontWeight.Medium
                                )
                            } else if (!isWalkInMode && selectedMember != null) {
                                val afterBalance = projectedBalanceAfter
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("当前余额：${Formatters.formatCents(selectedMember.balanceCents)}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "${if (isEditMode) "修改后" else "扣款后"}余额：${Formatters.formatCents(afterBalance)}",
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
                                    if (canCombinedPay) {
                                        val directPart = (finalAmountCents - availableBalanceForCombined).coerceAtLeast(0L)
                                        TextButton(
                                            onClick = { paymentMode = PaymentMode.COMBINED },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "改用组合支付：扣余额 ${Formatters.formatCents(availableBalanceForCombined)} + 现结 ${Formatters.formatCents(directPart)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = SecondaryTeal
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                val hasValidCustomer = isEditMode || isWalkInMode || selectedMember != null
                val canSubmit = !isSubmitting &&
                    hasValidCustomer &&
                    selectedConfig != null &&
                    billingResult.actualMinutes > 0 &&
                    parsedFinalAmountCents != null &&
                    parsedFinalAmountCents >= 0L

                Button(
                    onClick = { showConfirmDialog = true },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "正在保存..."
                            canSubmit && isEditMode -> "预览并保存修改 (${Formatters.formatCents(finalAmountCents)})"
                            canSubmit && paymentMode == PaymentMode.DIRECT_PAY -> "确认现结 ${Formatters.formatCents(finalAmountCents)}"
                            canSubmit && paymentMode == PaymentMode.COMBINED -> "确认组合支付 ${Formatters.formatCents(finalAmountCents)}"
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
        ClockTimePickerDialog(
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
        ClockTimePickerDialog(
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

    if (pickingExtraConfigIndex in extraSegments.indices) {
        val current = extraSegments[pickingExtraConfigIndex]
        BillingConfigPickerSheet(
            configs = billingConfigs,
            selectedConfigId = current.configId,
            onSelect = { chosen ->
                extraSegments = extraSegments.toMutableList().apply {
                    set(pickingExtraConfigIndex, current.copy(configId = chosen.config.id))
                }
                userEditedAmount = false
            },
            onDismiss = { pickingExtraConfigIndex = -1 }
        )
    }

    if (pickingExtraDurationIndex in extraSegments.indices) {
        val idx = pickingExtraDurationIndex
        val current = extraSegments[idx]
        var segStart = endTime
        for (i in 0 until idx) {
            segStart = segStart.plusMinutes(extraSegments[i].durationMinutes.toLong())
        }
        DurationWheelPickerDialog(
            initialHours = current.durationMinutes / 60,
            initialMinutes = current.durationMinutes % 60,
            startTime = segStart,
            title = "设置第 ${idx + 2} 段时长",
            onDismiss = { pickingExtraDurationIndex = -1 },
            onConfirm = { h, m ->
                val mins = (h * 60 + m).coerceAtLeast(1)
                extraSegments = extraSegments.toMutableList().apply {
                    set(idx, current.copy(durationMinutes = mins))
                }
                userEditedAmount = false
                pickingExtraDurationIndex = -1
            }
        )
    }

    if (showConfirmDialog && selectedConfig != null && parsedFinalAmountCents != null) {
        val customerLabel = when {
            isEditMode -> selectedMember?.name ?: editingTransaction?.memberName.orEmpty()
            isWalkInMode -> {
                val n = walkInName.trim().ifEmpty { autoWalkInName }
                "$n (临时新客)"
            }
            else -> selectedMember?.name.orEmpty()
        }
        val addonNames = selectedAddons.map { it.name }
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Text(
                    text = if (isEditMode) "确认修改账单" else "确认消费账单",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("客户：$customerLabel", fontWeight = FontWeight.SemiBold)
                    Text("方案：$combinedConfigName", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "时间段：${startTime.format(dateTimePreviewFmt)} ~ ${overallEndTime.format(dateTimePreviewFmt)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "时长：实玩 ${Formatters.formatDuration(billingResult.actualMinutes)} / 计费 ${Formatters.formatDuration(billingResult.billedMinutes)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (addonNames.isNotEmpty()) {
                        Text(
                            text = "已选附加：${addonNames.joinToString("、")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryTeal
                        )
                    }
                    if (billingResult.segments.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        billingResult.segments.forEach { seg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${if (seg.isAddon) "+ " else ""}${seg.label} (${seg.minutes}分)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (seg.isAddon) SecondaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = Formatters.formatCents(seg.amountCents),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    if (isEditMode && editTx != null) {
                        val diff = parsedFinalAmountCents - editTx.amountCents
                        val diffText = when {
                            diff > 0L -> "补收 ${Formatters.formatCents(diff)}"
                            diff < 0L -> "退回 ${Formatters.formatCents(-diff)}"
                            else -> "金额无变化"
                        }
                        Text(
                            text = "原实收 ${Formatters.formatCents(editTx.amountCents)} → 新实收 ${Formatters.formatCents(parsedFinalAmountCents)}（$diffText）",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = ExpenseOrange
                        )
                    } else {
                        if (parsedFinalAmountCents != billingResult.totalCents) {
                            Text(
                                text = "系统原价：${Formatters.formatCents(billingResult.totalCents)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "实收金额：${Formatters.formatCents(parsedFinalAmountCents)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ExpenseOrange
                        )
                    }
                    Text(
                        text = if (paymentMode == PaymentMode.DIRECT_PAY) {
                            "结算方式：当场现结（不扣余额）"
                        } else if (paymentMode == PaymentMode.COMBINED && canCombinedPay) {
                            val directPart = (parsedFinalAmountCents - availableBalanceForCombined).coerceAtLeast(0L)
                            "结算方式：组合支付（扣余额 ${Formatters.formatCents(availableBalanceForCombined)} + 现结 ${Formatters.formatCents(directPart)}）"
                        } else if (!isWalkInMode && selectedMember != null) {
                            "结算方式：扣余额（${Formatters.formatCents(selectedMember.balanceCents)} → ${Formatters.formatCents(projectedBalanceAfter)}）"
                        } else {
                            "结算方式：扣会员余额"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (paymentMode == PaymentMode.BALANCE && !isWalkInMode && projectedBalanceAfter < 0L) {
                            ArrearsRed
                        } else {
                            SecondaryTeal
                        }
                    )
                    if (note.isNotBlank()) {
                        Text(
                            text = "备注：${note.trim()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        val startMillis = startTime.atZone(zone).toInstant().toEpochMilli()
                        val endMillis = overallEndTime.atZone(zone).toInstant().toEpochMilli()
                        val segmentsJson = if (segmentInputs.size > 1) {
                            val records = segmentInputs.map { inp ->
                                val res = BillingCalculator.calculate(inp.start, inp.end, inp.config, inp.rules)
                                PlaySegmentRecord(
                                    configId = inp.config.id,
                                    configName = inp.config.name,
                                    startMillis = inp.start.atZone(zone).toInstant().toEpochMilli(),
                                    endMillis = inp.end.atZone(zone).toInstant().toEpochMilli(),
                                    actualMinutes = res.actualMinutes,
                                    billedMinutes = res.billedMinutes,
                                    baseAmountCents = res.baseTotalCents
                                )
                            }
                            playSegmentJsonCodec.encodeToString(records)
                        } else ""

                        if (isEditMode && editTx != null) {
                            onConfirmEdit(
                                editTx.id,
                                selectedConfig.config.id,
                                combinedConfigName,
                                addonNames,
                                startMillis,
                                endMillis,
                                billingResult,
                                parsedFinalAmountCents,
                                paymentMode,
                                note,
                                segmentsJson
                            )
                        } else if (isWalkInMode) {
                            val finalName = walkInName.trim().ifEmpty { autoWalkInName }
                            onConfirmWalkIn(
                                finalName,
                                walkInPhone,
                                walkInSource,
                                walkInGame,
                                "",
                                selectedConfig.config.id,
                                combinedConfigName,
                                addonNames,
                                startMillis,
                                endMillis,
                                billingResult,
                                parsedFinalAmountCents,
                                paymentMode,
                                note,
                                segmentsJson
                            )
                        } else {
                            val member = selectedMember ?: return@TextButton
                            onConfirmExisting(
                                member.id,
                                selectedConfig.config.id,
                                combinedConfigName,
                                addonNames,
                                startMillis,
                                endMillis,
                                billingResult,
                                parsedFinalAmountCents,
                                paymentMode,
                                note,
                                segmentsJson
                            )
                        }
                    },
                    enabled = !isSubmitting
                ) {
                    Text(
                        text = if (isEditMode) "确认修改" else "确认入账",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("返回修改")
                }
            }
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

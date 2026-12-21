package com.membermanage.app.ui.billing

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.BillingResult
import com.membermanage.app.ui.components.DateTimePickerFlow
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.util.Formatters
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayConsumeScreen(
    members: List<MemberEntity>,
    billingConfigs: List<BillingConfigWithRules>,
    preselectedMemberId: Long?,
    isSubmitting: Boolean = false,
    isTutorialMode: Boolean = false,
    onSkipTutorial: () -> Unit = {},
    onBack: () -> Unit,
    onConfirm: (
        memberId: Long,
        configName: String,
        startMillis: Long,
        endMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        note: String
    ) -> Unit
) {
    val activeMembers = remember(members) { members.filter { !it.isArchived } }
    var selectedMemberId by remember(preselectedMemberId, activeMembers) {
        mutableStateOf(
            preselectedMemberId?.takeIf { id -> activeMembers.any { it.id == id } }
                ?: activeMembers.firstOrNull()?.id
        )
    }
    var memberSearch by remember { mutableStateOf("") }

    var selectedConfigId by remember(billingConfigs) {
        mutableStateOf(
            billingConfigs.firstOrNull { it.config.isDefault }?.config?.id
                ?: billingConfigs.firstOrNull()?.config?.id
        )
    }

    val nowTruncated = remember { LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES) }
    var startTime by remember { mutableStateOf(nowTruncated.minusHours(1)) }
    var endTime by remember { mutableStateOf(nowTruncated) }

    var pickStart by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }

    var note by remember { mutableStateOf("") }
    var finalAmountInput by remember { mutableStateOf("") }
    var userEditedAmount by remember { mutableStateOf(false) }

    val selectedConfig = remember(billingConfigs, selectedConfigId) {
        billingConfigs.firstOrNull { it.config.id == selectedConfigId }
            ?: billingConfigs.firstOrNull()
    }

    val billingResult = remember(startTime, endTime, selectedConfig) {
        if (selectedConfig == null || !endTime.isAfter(startTime)) {
            BillingResult(0, 0, 0L, emptyList())
        } else {
            BillingCalculator.calculate(startTime, endTime, selectedConfig.config, selectedConfig.rules)
        }
    }

    LaunchedEffect(billingResult.totalCents, startTime, endTime, selectedConfigId) {
        if (!userEditedAmount) {
            finalAmountInput = Formatters.formatCentsInput(billingResult.totalCents)
        }
    }

    val selectedMember = activeMembers.firstOrNull { it.id == selectedMemberId }
    val parsedFinalAmountCents = Formatters.parseYuanToCents(finalAmountInput)
    val isAmountError = finalAmountInput.isNotBlank() && parsedFinalAmountCents == null
    val finalAmountCents = parsedFinalAmountCents ?: 0L
    val dateTimeFormatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("游玩时长计费") },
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
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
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
                            androidx.compose.material3.TextButton(onClick = onSkipTutorial) {
                                Text("跳过")
                            }
                        }
                    }
                }
            }
            // 1. 选择成员
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "1. 选择成员",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (activeMembers.isEmpty()) {
                            Text(
                                text = "暂无可用成员，请先建档。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ArrearsRed
                            )
                        } else {
                            if (activeMembers.size > 6) {
                                OutlinedTextField(
                                    value = memberSearch,
                                    onValueChange = { memberSearch = it },
                                    label = { Text("搜索成员姓名") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            val displayMembers = activeMembers.filter {
                                memberSearch.isBlank() || it.name.contains(memberSearch, ignoreCase = true)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                displayMembers.forEach { m ->
                                    FilterChip(
                                        selected = m.id == selectedMemberId,
                                        onClick = { selectedMemberId = m.id },
                                        label = {
                                            Text("${m.name} (${Formatters.formatCents(m.balanceCents)})")
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. 选择计费方案
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "2. 选择计费方案",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (billingConfigs.isEmpty()) {
                            Text("暂无计费方案，请先到设置页配置。", color = ArrearsRed)
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                billingConfigs.forEach { cwr ->
                                    FilterChip(
                                        selected = cwr.config.id == selectedConfig?.config?.id,
                                        onClick = {
                                            selectedConfigId = cwr.config.id
                                            userEditedAmount = false
                                        },
                                        label = {
                                            val suffix = if (cwr.config.isDefault) " (默认)" else ""
                                            Text("${cwr.config.name}$suffix")
                                        }
                                    )
                                }
                            }
                            if (selectedConfig != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "计费粒度：${Formatters.formatBillingUnit(selectedConfig.config.billingUnitMinutes)} · 兜底单价：${Formatters.formatCents(selectedConfig.config.defaultHourlyPriceCents)}/小时",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 3. 选择时间段
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "3. 输入游玩时间段",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickStart = true }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("开始时间", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = startTime.format(dateTimeFormatter),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Icon(Icons.Default.CalendarMonth, contentDescription = "修改开始时间", tint = MaterialTheme.colorScheme.primary)
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { pickEnd = true }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("结束时间", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = endTime.format(dateTimeFormatter),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = if (endTime.isAfter(startTime)) MaterialTheme.colorScheme.onSurface else ArrearsRed
                                )
                            }
                            Icon(Icons.Default.CalendarMonth, contentDescription = "修改结束时间", tint = MaterialTheme.colorScheme.primary)
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "快捷时长",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                30L to "30分钟",
                                60L to "1小时",
                                90L to "1.5小时",
                                120L to "2小时",
                                180L to "3小时",
                                240L to "4小时"
                            ).forEach { (mins, label) ->
                                OutlinedButton(
                                    onClick = {
                                        endTime = startTime.plusMinutes(mins)
                                        userEditedAmount = false
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(label, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        if (!endTime.isAfter(startTime)) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "结束时间必须晚于开始时间",
                                style = MaterialTheme.typography.bodySmall,
                                color = ArrearsRed
                            )
                        }
                    }
                }
            }

            // 4. 计费明细预览与确认
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "4. 自动计费明细预览",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (billingResult.actualMinutes <= 0) {
                            Text(
                                text = "请选择有效的时间段以生成计费明细",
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
                                    Text(
                                        text = "${seg.label} ${seg.rangeText} (${seg.minutes}分 × ${Formatters.formatCents(seg.hourlyPriceCents)}/h)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = Formatters.formatCents(seg.amountCents),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            HorizontalDivider()
                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("系统自动计算总额", style = MaterialTheme.typography.titleSmall)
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
                                label = { Text("实扣金额 (元)") },
                                isError = isAmountError || finalAmountInput.isBlank(),
                                supportingText = if (isAmountError || finalAmountInput.isBlank()) {
                                    { Text("请输入有效非负金额（最多两位小数）") }
                                } else null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = note,
                                onValueChange = { note = it },
                                label = { Text("备注") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (selectedMember != null) {
                                val afterBalance = selectedMember.balanceCents - finalAmountCents
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("成员当前余额：${Formatters.formatCents(selectedMember.balanceCents)}", style = MaterialTheme.typography.bodySmall)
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
                val canSubmit = !isSubmitting &&
                    selectedMember != null &&
                    selectedConfig != null &&
                    billingResult.actualMinutes > 0 &&
                    parsedFinalAmountCents != null &&
                    parsedFinalAmountCents >= 0L

                Button(
                    onClick = {
                        val member = selectedMember ?: return@Button
                        val config = selectedConfig ?: return@Button
                        val amount = parsedFinalAmountCents ?: return@Button
                        val zone = ZoneId.systemDefault()
                        val startMillis = startTime.atZone(zone).toInstant().toEpochMilli()
                        val endMillis = endTime.atZone(zone).toInstant().toEpochMilli()
                        onConfirm(
                            member.id,
                            config.config.name,
                            startMillis,
                            endMillis,
                            billingResult,
                            amount,
                            note
                        )
                    },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "正在保存..."
                            canSubmit -> "确认扣款 ${Formatters.formatCents(finalAmountCents)}"
                            else -> "请完善计费信息"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (pickStart) {
        DateTimePickerFlow(
            initialDateTime = startTime,
            onDismiss = { pickStart = false },
            onConfirm = { picked ->
                val previousDurationMinutes = ChronoUnit.MINUTES.between(startTime, endTime)
                    .takeIf { it in 1L..(30L * 24L * 60L) } ?: 60L
                startTime = picked
                endTime = picked.plusMinutes(previousDurationMinutes)
                userEditedAmount = false
                pickStart = false
            }
        )
    }

    if (pickEnd) {
        DateTimePickerFlow(
            initialDateTime = endTime,
            onDismiss = { pickEnd = false },
            onConfirm = { picked ->
                endTime = picked
                userEditedAmount = false
                pickEnd = false
            }
        )
    }
}

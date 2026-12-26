package com.membermanage.app.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.ui.components.BillingConfigPickerSheet
import com.membermanage.app.ui.components.ClockTimePickerDialog
import com.membermanage.app.ui.components.DurationWheelPickerDialog
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SimpleDatePickerDialog
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiProviderConfigSheet(
    config: AiProviderConfig,
    onTestConnection: suspend (AiProviderConfig) -> Result<String>,
    onSave: (AiProviderConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    var preset by remember(config) { mutableStateOf(config.preset) }
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var model by remember(config) { mutableStateOf(config.model) }
    var apiKey by remember(config) { mutableStateOf(config.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "AI 助手模型配置",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                StatusPill(
                    text = "仅存本地",
                    containerColor = SecondaryTeal.copy(alpha = 0.14f),
                    contentColor = SecondaryTeal
                )
            }

            Text(
                text = "选择预设服务商后，填写 API Key 即可使用。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "服务商预设",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProviderPreset.entries.forEach { item ->
                    val selected = item == preset
                    FilterChip(
                        selected = selected,
                        onClick = {
                            preset = item
                            if (item != AiProviderPreset.CUSTOM) {
                                baseUrl = item.defaultBaseUrl
                                model = item.defaultModel
                            }
                            testResult = null
                        },
                        label = { Text(item.displayName) }
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = preset.hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }

            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    apiKey = it
                    testResult = null
                },
                label = { Text("${preset.displayName} API Key") },
                placeholder = { Text("sk-...") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showKey = !showKey }) {
                        Icon(
                            imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showKey) "隐藏" else "显示"
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (preset == AiProviderPreset.CUSTOM) {
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL") },
                    placeholder = { Text("https://api.deepseek.com/v1") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    label = { Text("Model 名称") },
                    placeholder = { Text("deepseek-chat") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "预设接口：$baseUrl",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "默认模型：$model",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (testResult != null) {
                val (ok, msg) = testResult!!
                Surface(
                    color = if (ok) IncomeGreen.copy(alpha = 0.12f) else ArrearsRed.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) IncomeGreen else ArrearsRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (testing) return@OutlinedButton
                        testing = true
                        testResult = null
                        scope.launch {
                            val candidate = config.copy(
                                preset = preset,
                                baseUrl = baseUrl.trim(),
                                model = model.trim(),
                                apiKey = apiKey.trim()
                            )
                            val res = onTestConnection(candidate)
                            testing = false
                            testResult = res.fold(
                                onSuccess = { true to it },
                                onFailure = { false to (it.message ?: "连接失败") }
                            )
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (testing) "测试中..." else "测试连接")
                }

                Button(
                    onClick = {
                        onSave(
                            config.copy(
                                preset = preset,
                                baseUrl = baseUrl.trim(),
                                model = model.trim(),
                                apiKey = apiKey.trim()
                            )
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("保存设置")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiSegmentEditorSheet(
    draft: AiBillDraft,
    billingConfigs: List<BillingConfigWithRules>,
    onApply: (AiBillDraft) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }

    var workingDraft by remember(draft) {
        mutableStateOf(AiDraftCalculator.recalculatePlayDraft(draft, billingConfigs, preserveCustomAmount = true))
    }
    var pickingBillDate by remember { mutableStateOf(false) }
    var pickingConfigSegIndex by remember { mutableIntStateOf(-1) }
    var pickingStartTimeSegIndex by remember { mutableIntStateOf(-1) }
    var pickingEndTimeSegIndex by remember { mutableIntStateOf(-1) }
    var pickingDurationSegIndex by remember { mutableIntStateOf(-1) }

    val allAddons = remember(workingDraft.segments, billingConfigs) {
        AiDraftCalculator.resolveAvailableAddons(workingDraft.segments, billingConfigs)
    }
    val hasOverlap = remember(workingDraft.segments) {
        AiDraftValidator.hasOverlappingSegments(workingDraft.segments)
    }

    fun updateSegments(newSegments: List<AiPlaySegmentDraft>) {
        workingDraft = AiDraftCalculator.recalculatePlayDraft(
            workingDraft.copy(segments = newSegments),
            billingConfigs
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "编辑游玩分段与附加项",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "各段可独立设起止时间，间隔休息不计费",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = Formatters.formatCents(workingDraft.calculatedAmountCents),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
            }

            Surface(
                onClick = { pickingBillDate = true },
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            tint = PrimaryBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "账单日期：${workingDraft.effectiveBillDate.format(dateFmt)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "切换历史日期",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrimaryBlue,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (hasOverlap) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ArrearsRed.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, ArrearsRed.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "相邻两段存在时间重叠（前段结束晚于后段开始），请调整起止时间或点「顺接上段」。",
                        style = MaterialTheme.typography.bodySmall,
                        color = ArrearsRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(workingDraft.segments, key = { _, s -> s.id }) { idx, seg ->
                    val prevSeg = workingDraft.segments.getOrNull(idx - 1)
                    val gapMinutes = prevSeg?.let {
                        ChronoUnit.MINUTES.between(it.endTime, seg.startTime)
                    }
                    if (gapMinutes != null && gapMinutes != 0L) {
                        Text(
                            text = if (gapMinutes > 0L) {
                                "中间间隔 ${Formatters.formatDuration(gapMinutes.toInt())}（不计费）"
                            } else {
                                "⚠ 与第 $idx 段重叠 ${Formatters.formatDuration((-gapMinutes).toInt())}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (gapMinutes > 0L) SecondaryTeal else ArrearsRed,
                            modifier = Modifier.padding(start = 6.dp)
                        )
                    }

                    LedgerCard(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                    StatusPill(
                                        text = "第 ${idx + 1} 段",
                                        containerColor = PrimaryBlue.copy(alpha = 0.14f),
                                        contentColor = PrimaryBlue
                                    )
                                    Text(
                                        text = "${seg.startTime.format(timeFmt)} ~ ${seg.endTime.format(timeFmt)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val durText = if (seg.billedMinutes > 0 && seg.billedMinutes != seg.actualMinutes) {
                                        "(实${seg.actualMinutes}分/计${seg.billedMinutes}分)"
                                    } else {
                                        "(${Formatters.formatDuration(seg.actualMinutes)})"
                                    }
                                    Text(
                                        text = durText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = Formatters.formatCents(seg.baseAmountCents),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ExpenseOrange
                                    )
                                    if (workingDraft.segments.size > 1) {
                                        IconButton(
                                            onClick = {
                                                val next = workingDraft.segments.toMutableList().apply {
                                                    removeAt(idx)
                                                }
                                                updateSegments(next)
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteOutline,
                                                contentDescription = "删除此段",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (seg.billingSegments.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    seg.billingSegments.forEach { ruleSeg ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "• ${ruleSeg.label} ${ruleSeg.rangeText} (${ruleSeg.minutes}分×${Formatters.formatCents(ruleSeg.hourlyPriceCents)}/h)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = Formatters.formatCents(ruleSeg.amountCents),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { pickingConfigSegIndex = idx },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1.2f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = seg.configName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { pickingStartTimeSegIndex = idx },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("起时", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { pickingEndTimeSegIndex = idx },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("止时", style = MaterialTheme.typography.labelSmall)
                                }
                                OutlinedButton(
                                    onClick = { pickingDurationSegIndex = idx },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("时长", style = MaterialTheme.typography.labelSmall)
                                }
                            }

                            if (prevSeg != null && seg.startTime != prevSeg.endTime) {
                                TextButton(
                                    onClick = {
                                        val dur = ChronoUnit.MINUTES.between(seg.startTime, seg.endTime).toInt().coerceAtLeast(1)
                                        val updated = workingDraft.segments.toMutableList()
                                        updated[idx] = seg.copy(
                                            startTime = prevSeg.endTime,
                                            endTime = prevSeg.endTime.plusMinutes(dur.toLong()),
                                            isTimeConfirmed = true
                                        )
                                        updateSegments(updated)
                                    }
                                ) {
                                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("改为顺接上段终点 (${prevSeg.endTime.format(timeFmt)})", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    val last = workingDraft.segments.lastOrNull()
                    val start = last?.endTime ?: java.time.LocalDateTime.now().withSecond(0).withNano(0)
                    val end = start.plusMinutes(60)
                    val nextCfg = billingConfigs.firstOrNull { it.config.id != last?.configId }
                        ?: billingConfigs.firstOrNull()
                    val newSeg = AiPlaySegmentDraft(
                        id = UUID.randomUUID().toString(),
                        configId = nextCfg?.config?.id,
                        configName = nextCfg?.config?.name ?: "竞技模式",
                        startTime = start,
                        endTime = end,
                        actualMinutes = 60,
                        billedMinutes = 60,
                        baseAmountCents = 0L
                    )
                    updateSegments(workingDraft.segments + newSeg)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("添加下一段模式（如切换竞技/休闲）")
            }

            if (allAddons.isNotEmpty()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "整单附加项（已加 ${Formatters.formatCents(workingDraft.addonTotalCents)}）",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allAddons.forEach { addon ->
                        val checked = addon.name in workingDraft.selectedAddonNames
                        val rangeHint = if (addon.hasTimeRange) {
                            " · ${com.membermanage.app.domain.billing.BillingCalculator.formatMinute(addon.startMinuteOfDay)}~${com.membermanage.app.domain.billing.BillingCalculator.formatMinute(addon.endMinuteOfDay)}"
                        } else ""
                        FilterChip(
                            selected = checked,
                            onClick = {
                                val nextAddons = if (checked) {
                                    workingDraft.selectedAddonNames - addon.name
                                } else {
                                    workingDraft.selectedAddonNames + addon.name
                                }
                                workingDraft = AiDraftCalculator.recalculatePlayDraft(
                                    workingDraft.copy(selectedAddonNames = nextAddons),
                                    billingConfigs
                                )
                            },
                            label = {
                                Text("${addon.name} (+${Formatters.formatCents(addon.extraHourlyPriceCents)}/h$rangeHint)")
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消")
                }
                Button(
                    onClick = {
                        val confirmedSegs = workingDraft.segments.map {
                            it.copy(isTimeConfirmed = true, isConfigConfirmed = true)
                        }
                        onApply(
                            AiDraftValidator.revalidateDraft(
                                workingDraft.copy(segments = confirmedSegs)
                            )
                        )
                        onDismiss()
                    },
                    enabled = !hasOverlap && workingDraft.segments.all { it.endTime.isAfter(it.startTime) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("应用修改")
                }
            }
        }
    }

    if (pickingConfigSegIndex >= 0 && pickingConfigSegIndex < workingDraft.segments.size) {
        val currentSeg = workingDraft.segments[pickingConfigSegIndex]
        BillingConfigPickerSheet(
            configs = billingConfigs,
            selectedConfigId = currentSeg.configId,
            onSelect = { chosen ->
                val updated = workingDraft.segments.toMutableList()
                updated[pickingConfigSegIndex] = currentSeg.copy(
                    configId = chosen.config.id,
                    configName = chosen.config.name,
                    isConfigConfirmed = true
                )
                updateSegments(updated)
            },
            onDismiss = { pickingConfigSegIndex = -1 }
        )
    }

    if (pickingStartTimeSegIndex >= 0 && pickingStartTimeSegIndex < workingDraft.segments.size) {
        val seg = workingDraft.segments[pickingStartTimeSegIndex]
        val prevDuration = ChronoUnit.MINUTES.between(seg.startTime, seg.endTime).toInt().coerceAtLeast(1)
        ClockTimePickerDialog(
            initialTime = seg.startTime.toLocalTime(),
            title = "修改第 ${pickingStartTimeSegIndex + 1} 段开始时间",
            onDismiss = { pickingStartTimeSegIndex = -1 },
            onConfirm = { newTime ->
                var newStart = seg.startTime.toLocalDate().atTime(newTime)
                var newEnd = seg.endTime
                // Respect user-adjusted endTime unless invalid relative to newStart
                if (!newEnd.isAfter(newStart)) {
                    newEnd = newStart.plusMinutes(prevDuration.toLong())
                }
                val updated = workingDraft.segments.toMutableList()
                updated[pickingStartTimeSegIndex] = seg.copy(
                    startTime = newStart,
                    endTime = newEnd,
                    isTimeConfirmed = true
                )
                updateSegments(updated)
                pickingStartTimeSegIndex = -1
            }
        )
    }

    if (pickingEndTimeSegIndex >= 0 && pickingEndTimeSegIndex < workingDraft.segments.size) {
        val seg = workingDraft.segments[pickingEndTimeSegIndex]
        ClockTimePickerDialog(
            initialTime = seg.endTime.toLocalTime(),
            title = "修改第 ${pickingEndTimeSegIndex + 1} 段结束时间",
            onDismiss = { pickingEndTimeSegIndex = -1 },
            onConfirm = { newTime ->
                var newEnd = seg.startTime.toLocalDate().atTime(newTime)
                if (!newEnd.isAfter(seg.startTime)) {
                    newEnd = newEnd.plusDays(1)
                }
                val updated = workingDraft.segments.toMutableList()
                updated[pickingEndTimeSegIndex] = seg.copy(
                    endTime = newEnd,
                    isTimeConfirmed = true
                )
                updateSegments(updated)
                pickingEndTimeSegIndex = -1
            }
        )
    }

    if (pickingDurationSegIndex >= 0 && pickingDurationSegIndex < workingDraft.segments.size) {
        val seg = workingDraft.segments[pickingDurationSegIndex]
        val mins = ChronoUnit.MINUTES.between(seg.startTime, seg.endTime).toInt().coerceAtLeast(1)
        DurationWheelPickerDialog(
            initialHours = mins / 60,
            initialMinutes = mins % 60,
            startTime = seg.startTime,
            title = "设置第 ${pickingDurationSegIndex + 1} 段时长",
            onDismiss = { pickingDurationSegIndex = -1 },
            onConfirm = { h, m ->
                val totalMins = (h * 60 + m).coerceAtLeast(1)
                val updated = workingDraft.segments.toMutableList()
                updated[pickingDurationSegIndex] = seg.copy(
                    endTime = seg.startTime.plusMinutes(totalMins.toLong()),
                    isTimeConfirmed = true
                )
                updateSegments(updated)
                pickingDurationSegIndex = -1
            }
        )
    }

    if (pickingBillDate) {
        SimpleDatePickerDialog(
            initialDate = workingDraft.effectiveBillDate,
            onDismiss = { pickingBillDate = false },
            onConfirm = { pickedDate ->
                workingDraft = AiDraftCalculator.shiftDraftToDate(workingDraft, pickedDate, billingConfigs)
                pickingBillDate = false
            }
        )
    }
}

@Composable
fun AiWalkInNameDialog(
    initialName: String,
    onDismiss: () -> Unit,
    onConfirmName: (String) -> Unit
) {
    var nameInput by remember(initialName) { mutableStateOf(initialName) }
    val trimmed = nameInput.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("输入新临时客名称", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("客户名称 / 昵称") },
                placeholder = { Text("如：小西、散客小王") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (trimmed.isNotEmpty()) {
                        onConfirmName(trimmed)
                        onDismiss()
                    }
                },
                enabled = trimmed.isNotEmpty()
            ) {
                Text("确认新建")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun AiAmountEditDialog(
    initialAmountCents: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    var input by remember(initialAmountCents) {
        mutableStateOf(Formatters.formatCentsInput(initialAmountCents))
    }
    val parsedCents = Formatters.parseYuanToCents(input)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改实收金额", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("实收金额（元）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (parsedCents != null) {
                        onConfirm(parsedCents)
                        onDismiss()
                    }
                },
                enabled = parsedCents != null
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
fun AiLedgerTracePreviewDialog(
    draft: AiBillDraft,
    onDismiss: () -> Unit
) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = PrimaryIndigo
                )
                Text("流水详情", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                    text = when (draft.kind) {
                                        AiDraftKind.RECHARGE -> "充值"
                                        AiDraftKind.PLAY_CONSUME -> "游玩"
                                        AiDraftKind.MANUAL_CONSUME -> "消费"
                                    },
                                    containerColor = if (draft.kind == AiDraftKind.RECHARGE) {
                                        IncomeGreen.copy(alpha = 0.12f)
                                    } else {
                                        ExpenseOrange.copy(alpha = 0.12f)
                                    },
                                    contentColor = if (draft.kind == AiDraftKind.RECHARGE) IncomeGreen else ExpenseOrange
                                )
                                StatusPill(
                                    text = "AI记账",
                                    containerColor = PrimaryIndigo.copy(alpha = 0.14f),
                                    contentColor = PrimaryIndigo
                                )
                                Text(
                                    text = draft.displayCustomerName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = (if (draft.kind == AiDraftKind.RECHARGE) "+" else "-") +
                                    Formatters.formatCents(draft.finalAmountCents),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (draft.kind == AiDraftKind.RECHARGE) IncomeGreen else ExpenseOrange
                            )
                        }

                        Text(
                            text = "账单日期：${draft.effectiveBillDate.format(dateFmt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (draft.kind == AiDraftKind.PLAY_CONSUME && draft.segments.isNotEmpty()) {
                            Text(
                                text = "${draft.combinedConfigTitle} · ${Formatters.formatDuration(draft.totalPlayMinutes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            draft.segments.forEachIndexed { idx, seg ->
                                Text(
                                    text = "• 段${idx + 1} ${seg.startTime.format(timeFmt)}-${seg.endTime.format(timeFmt)} ${seg.configName} (${Formatters.formatCents(seg.baseAmountCents)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (draft.selectedAddonNames.isNotEmpty()) {
                                Text(
                                    text = "• 整单附加项：${draft.selectedAddonNames.joinToString("、")} (${Formatters.formatCents(draft.addonTotalCents)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            StatusPill(
                                text = if (draft.paymentMode == PaymentMode.DIRECT_PAY) "现结" else "扣余额",
                                containerColor = SecondaryTeal.copy(alpha = 0.14f),
                                contentColor = SecondaryTeal
                            )
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = IncomeGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "已由本人核验确认",
                                style = MaterialTheme.typography.labelSmall,
                                color = IncomeGreen
                            )
                        }

                        if (draft.sourceSnippet.isNotBlank()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "原始AI记录：「${draft.sourceSnippet}」",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("知道了") }
        }
    )
}

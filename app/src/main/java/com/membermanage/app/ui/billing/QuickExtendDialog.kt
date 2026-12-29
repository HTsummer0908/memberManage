package com.membermanage.app.ui.billing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.PlayBillPolicy
import com.membermanage.app.domain.billing.QuickDurationPresets
import com.membermanage.app.ui.components.DurationWheelPickerDialog
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickExtendDialog(
    item: TransactionWithMember,
    member: MemberEntity?,
    billingConfigs: List<BillingConfigWithRules>,
    quickDurations: List<Int>,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onRequestEditInstead: (Long) -> Unit,
    onConfirmExtend: (txId: Long, addMinutes: Int, config: BillingConfigWithRules, finalAmountOverrideCents: Long?) -> Unit
) {
    val tx = item.transaction
    val resolvedConfig = remember(tx.id, tx.configId, tx.configName, billingConfigs) {
        PlayBillPolicy.resolveConfigForTransaction(tx, billingConfigs)
    }
    val effectiveDurations = remember(quickDurations) {
        QuickDurationPresets.normalize(quickDurations).ifEmpty { QuickDurationPresets.DEFAULT_MINUTES }
    }

    var selectedAddMinutes by remember(tx.id) { mutableStateOf<Int?>(null) }
    var showCustomWheel by remember { mutableStateOf(false) }
    var confirmStep by remember { mutableStateOf(false) }
    var customAmountInput by remember { mutableStateOf("") }

    val startMillis = tx.startTimeMillis
    val endMillis = tx.endTimeMillis

    if (resolvedConfig == null || startMillis == null || endMillis == null) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("无法直接快速加时", fontWeight = FontWeight.Bold) },
            text = {
                Text("未找到该账单原关联的计费方案「${tx.configName.ifBlank { "未知" }}」，请点击「去修改账单」重新选择方案后保存。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismiss()
                        onRequestEditInstead(tx.id)
                    }
                ) { Text("去修改账单") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        )
        return
    }

    val addonNames = remember(tx.id, tx.selectedAddonNamesJson, tx.feeBreakdownJson) {
        PlayBillPolicy.decodeAddonNames(tx.selectedAddonNamesJson, tx.feeBreakdownJson)
    }
    val selectedAddons = remember(resolvedConfig, addonNames) {
        resolvedConfig.addons.filter { it.name in addonNames }
    }

    val previewMinutes = selectedAddMinutes
    val previewNewEndMillis = previewMinutes?.let { endMillis + it * 60_000L }
    val previewResult = remember(startMillis, previewNewEndMillis, resolvedConfig, selectedAddons) {
        if (previewNewEndMillis == null) null
        else BillingCalculator.calculate(
            startMillis = startMillis,
            endMillis = previewNewEndMillis,
            config = resolvedConfig.config,
            rules = resolvedConfig.rules,
            selectedAddons = selectedAddons
        )
    }
    val suggestedAmountCents = remember(previewResult, tx.calculatedCents, tx.amountCents) {
        previewResult?.let {
            PlayBillPolicy.calculateExtendedAmountCents(tx.calculatedCents, tx.amountCents, it.totalCents)
        }
    }

    if (!confirmStep) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("快速加时 · ${item.memberName}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "当前时段：${Formatters.formatShortDateTime(startMillis)} ~ ${Formatters.formatShortDateTime(endMillis)}（${Formatters.formatDuration(tx.durationMinutes)}）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "方案：${resolvedConfig.config.name}" + if (addonNames.isNotEmpty()) " · 附加：${addonNames.joinToString("、")}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryTeal
                    )
                    Text(
                        text = "请选择增加的时长：",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    val chipColors = FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        labelColor = MaterialTheme.colorScheme.onSurface,
                        selectedContainerColor = SecondaryTeal.copy(alpha = 0.16f),
                        selectedLabelColor = SecondaryTeal
                    )
                    val chipBorder = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = MaterialTheme.colorScheme.outline,
                        selectedBorderColor = SecondaryTeal.copy(alpha = 0.7f),
                        borderWidth = 1.dp,
                        selectedBorderWidth = 1.5.dp
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        effectiveDurations.forEach { mins ->
                            val selected = selectedAddMinutes == mins
                            FilterChip(
                                selected = selected,
                                onClick = { selectedAddMinutes = mins },
                                colors = chipColors,
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outline,
                                    selectedBorderColor = SecondaryTeal.copy(alpha = 0.7f),
                                    borderWidth = 1.dp,
                                    selectedBorderWidth = 1.5.dp
                                ),
                                label = { Text("+${QuickDurationPresets.formatLabel(mins)}") }
                            )
                        }
                        val isCustomSelected = selectedAddMinutes != null && selectedAddMinutes !in effectiveDurations
                        FilterChip(
                            selected = isCustomSelected,
                            onClick = { showCustomWheel = true },
                            colors = chipColors,
                            border = if (isCustomSelected) {
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = true,
                                    selectedBorderColor = SecondaryTeal.copy(alpha = 0.7f),
                                    selectedBorderWidth = 1.5.dp
                                )
                            } else chipBorder,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                val mins = selectedAddMinutes
                                Text(
                                    if (isCustomSelected && mins != null) {
                                        "+${QuickDurationPresets.formatLabel(mins)}"
                                    } else {
                                        "自定义"
                                    }
                                )
                            }
                        )
                    }
                    if (previewNewEndMillis != null && previewResult != null && suggestedAmountCents != null) {
                        val delta = suggestedAmountCents - tx.amountCents
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Text(
                            text = "加时后结束：${Formatters.formatShortDateTime(previewNewEndMillis)}（总 ${Formatters.formatDuration(previewResult.actualMinutes)}）",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "预计费用：${Formatters.formatCents(tx.amountCents)} → ${Formatters.formatCents(suggestedAmountCents)}（补收 ${Formatters.formatCents(delta.coerceAtLeast(0L))}）",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ExpenseOrange
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        suggestedAmountCents?.let {
                            customAmountInput = Formatters.formatCentsInput(it)
                            confirmStep = true
                        }
                    },
                    enabled = previewMinutes != null && suggestedAmountCents != null && !isSubmitting
                ) {
                    Text("下一步确认", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        )
    } else if (previewMinutes != null && previewNewEndMillis != null && previewResult != null && suggestedAmountCents != null) {
        val parsedAmount = Formatters.parseYuanToCents(customAmountInput)
        val isAmountError = customAmountInput.isNotBlank() && parsedAmount == null
        val finalAmount = parsedAmount ?: suggestedAmountCents
        val diff = finalAmount - tx.amountCents
        val newBalance = member?.let {
            PlayBillPolicy.calculateAdjustedBalance(
                memberBalanceCents = it.balanceCents,
                oldPaymentMode = tx.paymentMode,
                oldAmountCents = tx.amountCents,
                newPaymentMode = tx.paymentMode,
                newAmountCents = finalAmount,
                oldDirectPayCents = tx.directPayCents
            )
        }

        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("确认快速加时", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("客户：${item.memberName}", fontWeight = FontWeight.SemiBold)
                    Text("加时时长：+${QuickDurationPresets.formatLabel(previewMinutes)}", color = SecondaryTeal, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "时段变化：${Formatters.formatShortDateTime(endMillis)} → ${Formatters.formatShortDateTime(previewNewEndMillis)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "总时长：${Formatters.formatDuration(tx.durationMinutes)} → ${Formatters.formatDuration(previewResult.actualMinutes)}（计费 ${Formatters.formatDuration(previewResult.billedMinutes)}）",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (tx.calculatedCents != tx.amountCents && tx.calculatedCents > 0L) {
                        Text(
                            text = "已保留原账单优惠差额（系统新算价 ${Formatters.formatCents(previewResult.totalCents)}）",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedTextField(
                        value = customAmountInput,
                        onValueChange = { customAmountInput = it },
                        label = { Text("加时后实收总额 (元)") },
                        isError = isAmountError,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "金额变化：${Formatters.formatCents(tx.amountCents)} → ${Formatters.formatCents(finalAmount)}（${if (diff >= 0L) "补收 ${Formatters.formatCents(diff)}" else "退回 ${Formatters.formatCents(-diff)}"}）",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = ExpenseOrange
                    )
                    if (tx.paymentMode == PaymentMode.DIRECT_PAY) {
                        Text(
                            text = "结算方式：当场现结（不扣余额）",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryTeal
                        )
                    } else if (tx.paymentMode == PaymentMode.COMBINED && member != null) {
                        val reverted = member.balanceCents + PaymentMode.balanceDeductedCents(
                            tx.paymentMode, tx.amountCents, tx.directPayCents
                        )
                        val alloc = PaymentMode.resolveAllocation(PaymentMode.COMBINED, reverted, finalAmount)
                        Text(
                            text = "组合支付：扣余额 ${Formatters.formatCents(alloc.balanceDeductedCents)} + 现结 ${Formatters.formatCents(alloc.directPayCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryTeal
                        )
                    } else if (member != null && newBalance != null) {
                        Text(
                            text = "余额变化：${Formatters.formatCents(member.balanceCents)} → ${Formatters.formatCents(newBalance)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (newBalance < 0L) ArrearsRed else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val finalOverride = parsedAmount ?: return@TextButton
                        onConfirmExtend(tx.id, previewMinutes, resolvedConfig, finalOverride)
                    },
                    enabled = parsedAmount != null && parsedAmount >= 0L && !isSubmitting
                ) {
                    Text("确认加时", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmStep = false }) { Text("返回重选") }
            }
        )
    }

    if (showCustomWheel) {
        val currentEndLocal = remember(endMillis) {
            LocalDateTime.ofInstant(Instant.ofEpochMilli(endMillis), ZoneId.systemDefault())
        }
        val initMins = selectedAddMinutes ?: 60
        DurationWheelPickerDialog(
            initialHours = initMins / 60,
            initialMinutes = initMins % 60,
            startTime = currentEndLocal,
            title = "自定义加时时长",
            previewLabelPrefix = "将延长结束时间至 ",
            onDismiss = { showCustomWheel = false },
            onConfirm = { h, m ->
                selectedAddMinutes = h * 60 + m
                showCustomWheel = false
            }
        )
    }
}

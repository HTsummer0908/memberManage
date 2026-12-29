package com.membermanage.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.EntrySource
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.billing.BillingSegment
import com.membermanage.app.domain.billing.PlayBillPolicy
import com.membermanage.app.domain.billing.PlayBillWindowState
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

private val segmentJson = Json { ignoreUnknownKeys = true }

@Composable
fun LedgerCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outline,
    animateSize: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val clickableMod = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    val sizeMod = if (animateSize) {
        clickableMod.animateContentSize(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    } else {
        clickableMod
    }
    Card(
        modifier = sizeMod.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun MetricItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun rememberCurrentTimeMillis(refreshIntervalMillis: Long = 30_000L): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(refreshIntervalMillis) {
        while (true) {
            delay(refreshIntervalMillis)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
fun TransactionCard(
    item: TransactionWithMember,
    showMemberName: Boolean = true,
    nowMillis: Long = System.currentTimeMillis(),
    isDeletedView: Boolean = false,
    onVoidClick: ((Long) -> Unit)? = null,
    onDeleteClick: ((Long) -> Unit)? = null,
    onEditClick: ((Long) -> Unit)? = null,
    onQuickExtendClick: ((TransactionWithMember) -> Unit)? = null
) {
    val tx = item.transaction
    var expanded by remember { mutableStateOf(false) }
    var confirmVoid by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val windowState = if (!isDeletedView && (onEditClick != null || onQuickExtendClick != null)) {
        PlayBillPolicy.windowState(tx, nowMillis)
    } else {
        PlayBillWindowState.NOT_ELIGIBLE
    }
    val canModifyOrExtend = windowState != PlayBillWindowState.NOT_ELIGIBLE

    val segments = remember(expanded, tx.feeBreakdownJson) {
        if (!expanded || tx.feeBreakdownJson.isBlank()) {
            emptyList()
        } else {
            runCatching {
                segmentJson.decodeFromString<List<BillingSegment>>(tx.feeBreakdownJson)
            }.getOrDefault(emptyList())
        }
    }

    val typeLabel = when (tx.type) {
        TransactionType.RECHARGE -> "充值"
        TransactionType.PLAY_CONSUME -> "游玩"
        TransactionType.MANUAL_CONSUME -> "消费"
        else -> "其他"
    }

    val amountColor = when {
        tx.isVoided || tx.isDeleted -> MaterialTheme.colorScheme.onSurfaceVariant
        tx.type == TransactionType.RECHARGE -> IncomeGreen
        else -> ExpenseOrange
    }

    val amountPrefix = if (tx.type == TransactionType.RECHARGE) "+" else "-"
    val amountText = "$amountPrefix${Formatters.formatCents(tx.amountCents)}"

    LedgerCard(
        containerColor = if (tx.isVoided || tx.isDeleted) {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        onClick = { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    StatusPill(
                        text = when {
                            isDeletedView || tx.isDeleted -> "已删除"
                            tx.isVoided -> "已撤销"
                            else -> typeLabel
                        },
                        containerColor = when {
                            isDeletedView || tx.isDeleted -> ArrearsRed.copy(alpha = 0.12f)
                            tx.isVoided -> MaterialTheme.colorScheme.surfaceVariant
                            tx.type == TransactionType.RECHARGE -> IncomeGreen.copy(alpha = 0.12f)
                            else -> ExpenseOrange.copy(alpha = 0.12f)
                        },
                        contentColor = when {
                            isDeletedView || tx.isDeleted -> ArrearsRed
                            tx.isVoided -> MaterialTheme.colorScheme.onSurfaceVariant
                            else -> amountColor
                        }
                    )
                    if (tx.entrySource == EntrySource.AI_ASSISTANT && !tx.isDeleted) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(
                            text = "AI记账",
                            containerColor = PrimaryIndigo.copy(alpha = 0.14f),
                            contentColor = PrimaryIndigo
                        )
                    }
                    if (canModifyOrExtend) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(
                            text = if (windowState == PlayBillWindowState.IN_PROGRESS) "进行中" else "可续时",
                            containerColor = SecondaryTeal.copy(alpha = 0.14f),
                            contentColor = SecondaryTeal
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (showMemberName) item.memberName else Formatters.formatDateTime(tx.createdAt),
                        style = if (showMemberName) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                        fontWeight = if (showMemberName) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (showMemberName) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = amountText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = amountColor,
                        textDecoration = if (tx.isVoided || tx.isDeleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.rotate(if (expanded) 180f else 0f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val subtitle = buildString {
                    if (tx.type == TransactionType.PLAY_CONSUME && tx.startTimeMillis != null && tx.endTimeMillis != null) {
                        append("${Formatters.formatShortDateTime(tx.startTimeMillis)} ~ ${Formatters.formatShortDateTime(tx.endTimeMillis)}")
                        append(" · ${Formatters.formatDuration(tx.durationMinutes)}")
                    } else if (tx.type == TransactionType.RECHARGE && tx.giftCents > 0) {
                        append("赠 ${Formatters.formatCents(tx.giftCents)}")
                        if (tx.note.isNotBlank()) append(" · ${tx.note}")
                    } else if (tx.note.isNotBlank()) {
                        append(tx.note)
                    } else {
                        append(Formatters.formatShortDateTime(tx.createdAt))
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                if (tx.paymentMode == PaymentMode.DIRECT_PAY && tx.type != TransactionType.RECHARGE) {
                    StatusPill(
                        text = "现结",
                        containerColor = SecondaryTeal.copy(alpha = 0.14f),
                        contentColor = SecondaryTeal
                    )
                } else if (tx.paymentMode == PaymentMode.COMBINED && tx.type != TransactionType.RECHARGE) {
                    StatusPill(
                        text = "组合 现${Formatters.formatCents(tx.directPayCents)}",
                        containerColor = SecondaryTeal.copy(alpha = 0.14f),
                        contentColor = SecondaryTeal
                    )
                } else {
                    Text(
                        text = "余 ${Formatters.formatCents(tx.balanceAfterCents)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tx.balanceAfterCents < 0) ArrearsRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isDeletedView && tx.deletedAt != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "删除时间：${Formatters.formatDateTime(tx.deletedAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ArrearsRed.copy(alpha = 0.85f)
                )
            }

            if (canModifyOrExtend) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (onQuickExtendClick != null) {
                        OutlinedButton(
                            onClick = { onQuickExtendClick(item) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SecondaryTeal.copy(alpha = 0.6f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccessTime,
                                contentDescription = null,
                                tint = SecondaryTeal
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("快速加时", color = SecondaryTeal, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (onEditClick != null) {
                        OutlinedButton(
                            onClick = { onEditClick(tx.id) },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("修改", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (expanded) {
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (showMemberName) {
                        Text(
                            text = "记账 ${Formatters.formatDateTime(tx.createdAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (tx.updatedAt != null) {
                        Text(
                            text = "最近修改 ${Formatters.formatDateTime(tx.updatedAt)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryTeal
                        )
                    }
                    if (tx.configName.isNotBlank()) {
                        Text(
                            text = "${tx.configName} · 实玩 ${Formatters.formatDuration(tx.durationMinutes)} / 计费 ${Formatters.formatDuration(tx.billedMinutes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (tx.calculatedCents != tx.amountCents && tx.type == TransactionType.PLAY_CONSUME) {
                        Text(
                            text = "原价 ${Formatters.formatCents(tx.calculatedCents)} → 实扣 ${Formatters.formatCents(tx.amountCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (segments.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        segments.forEach { seg ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${seg.label} ${seg.rangeText} (${seg.minutes}分)",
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
                    if (tx.note.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "备注：${tx.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (tx.entrySource == EntrySource.AI_ASSISTANT && tx.aiSourceText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "AI 原始描述：${tx.aiSourceText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = PrimaryIndigo
                        )
                    }
                    if (!isDeletedView && !tx.isVoided && onVoidClick != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { confirmVoid = true }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = null,
                                    tint = ArrearsRed
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("撤销", color = ArrearsRed)
                            }
                        }
                    } else if (!isDeletedView && tx.isVoided && !tx.isDeleted && onDeleteClick != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { confirmDelete = true }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteForever,
                                    contentDescription = null,
                                    tint = ArrearsRed
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("删除", color = ArrearsRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmVoid) {
        AlertDialog(
            onDismissRequest = { confirmVoid = false },
            title = { Text("确认撤销？") },
            text = {
                Text("将作废该笔${typeLabel}并回退「${item.memberName}」余额。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmVoid = false
                        onVoidClick?.invoke(tx.id)
                    }
                ) {
                    Text("确认", color = ArrearsRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmVoid = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("确认删除已撤销账单？") },
            text = {
                Text("删除后将从流水详情与客户明细中彻底隐藏，仅可在「配置 → 已删除账单」中回看。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDeleteClick?.invoke(tx.id)
                    }
                ) {
                    Text("确认删除", color = ArrearsRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleDatePickerDialog(
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val initialUtcMillis = remember(initialDate) {
        initialDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }
    val state = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val picked = Instant.ofEpochMilli(millis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onConfirm(picked)
                    } else {
                        onDismiss()
                    }
                }
            ) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    ) {
        DatePicker(state = state)
    }
}

@Composable
fun SimpleTimePickerDialog(
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit
) {
    ClockTimePickerDialog(
        initialTime = initialTime,
        title = "选择时间",
        onDismiss = onDismiss,
        onConfirm = onConfirm
    )
}

@Composable
fun DateTimePickerFlow(
    initialDateTime: LocalDateTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalDateTime) -> Unit
) {
    var pickedDate by remember { mutableStateOf<LocalDate?>(null) }

    if (pickedDate == null) {
        SimpleDatePickerDialog(
            initialDate = initialDateTime.toLocalDate(),
            onDismiss = onDismiss,
            onConfirm = { date -> pickedDate = date }
        )
    } else {
        SimpleTimePickerDialog(
            initialTime = initialDateTime.toLocalTime(),
            onDismiss = onDismiss,
            onConfirm = { time ->
                onConfirm(LocalDateTime.of(pickedDate!!, time))
            }
        )
    }
}

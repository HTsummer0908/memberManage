package com.membermanage.app.ui.billing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MemberSearchPickerSheet
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.SelectorTriggerRow
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualConsumeScreen(
    members: List<MemberEntity>,
    consumeCounts: Map<Long, Int>,
    preselectedMemberId: Long?,
    isSubmitting: Boolean = false,
    onBack: () -> Unit,
    onConfirm: (memberId: Long, amountCents: Long, paymentMode: String, note: String) -> Unit
) {
    val activeMembers = remember(members) { members.filter { !it.isArchived } }
    var selectedMemberId by remember(preselectedMemberId, activeMembers) {
        mutableStateOf(
            preselectedMemberId?.takeIf { id -> activeMembers.any { it.id == id } }
                ?: activeMembers.firstOrNull()?.id
        )
    }
    var showMemberSheet by remember { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }
    var amountInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val selectedMember = activeMembers.firstOrNull { it.id == selectedMemberId }
    var paymentMode by remember { mutableStateOf(PaymentMode.BALANCE) }
    LaunchedEffect(selectedMember?.id) {
        paymentMode = if (selectedMember?.customerType == CustomerType.WALK_IN) {
            PaymentMode.DIRECT_PAY
        } else {
            PaymentMode.BALANCE
        }
    }

    val parsedAmountCents = Formatters.parseYuanToCents(amountInput)
    val amountCents = parsedAmountCents ?: 0L
    val isAmountInvalid = amountInput.isNotBlank() && parsedAmountCents == null
    val canCombinedPay = selectedMember != null &&
        amountCents > 0L &&
        selectedMember.balanceCents > 0L &&
        amountCents > selectedMember.balanceCents

    LaunchedEffect(canCombinedPay, selectedMember?.balanceCents) {
        if (!canCombinedPay && paymentMode == PaymentMode.COMBINED) {
            paymentMode = if ((selectedMember?.balanceCents ?: 0L) <= 0L) {
                PaymentMode.DIRECT_PAY
            } else {
                PaymentMode.BALANCE
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("其他 / 手动消费", fontWeight = FontWeight.Bold) },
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
                LedgerCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("1. 选择客户", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        if (activeMembers.isEmpty()) {
                            Text("暂无可用客户", color = ArrearsRed)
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
                                    options = listOf("扣会员余额", "当场现结"),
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

            item {
                LedgerCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("2. 消费信息", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("消费金额 (元)") },
                            isError = isAmountInvalid,
                            supportingText = if (isAmountInvalid) {
                                { Text("请输入有效正数金额（最多两位小数）") }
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
                            label = { Text("消费说明（如饮料/包场）") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (selectedMember != null && amountCents > 0L) {
                            Spacer(modifier = Modifier.height(10.dp))
                            if (paymentMode == PaymentMode.DIRECT_PAY) {
                                Text(
                                    text = "当场现结 ${Formatters.formatCents(amountCents)}，不扣除账户余额。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryTeal
                                )
                            } else if (paymentMode == PaymentMode.COMBINED && canCombinedPay) {
                                val directPart = amountCents - selectedMember.balanceCents
                                Text(
                                    text = "组合支付：扣余额 ${Formatters.formatCents(selectedMember.balanceCents)}（余额归零）+ 当场现结 ${Formatters.formatCents(directPart)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryTeal,
                                    fontWeight = FontWeight.Medium
                                )
                            } else {
                                val afterBalance = selectedMember.balanceCents - amountCents
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("当前余额：${Formatters.formatCents(selectedMember.balanceCents)}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "扣款后余额：${Formatters.formatCents(afterBalance)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (afterBalance < 0) ArrearsRed else MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (afterBalance < 0L && canCombinedPay) {
                                    val directPart = amountCents - selectedMember.balanceCents
                                    TextButton(
                                        onClick = { paymentMode = PaymentMode.COMBINED },
                                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "改用组合支付：扣余额 ${Formatters.formatCents(selectedMember.balanceCents)} + 现结 ${Formatters.formatCents(directPart)}",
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

            item {
                val canSubmit = !isSubmitting &&
                    selectedMember != null &&
                    parsedAmountCents != null &&
                    parsedAmountCents > 0L
                Button(
                    onClick = { showConfirmDialog = true },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "正在保存..."
                            canSubmit && paymentMode == PaymentMode.DIRECT_PAY -> "确认现结 ${Formatters.formatCents(amountCents)}"
                            canSubmit && paymentMode == PaymentMode.COMBINED -> "确认组合支付 ${Formatters.formatCents(amountCents)}"
                            canSubmit -> "确认扣款 ${Formatters.formatCents(amountCents)}"
                            else -> "请输入有效消费金额"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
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

    if (showConfirmDialog && selectedMember != null && parsedAmountCents != null) {
        val afterBalance = selectedMember.balanceCents - parsedAmountCents
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("确认消费入账", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("客户：${selectedMember.name}", fontWeight = FontWeight.SemiBold)
                    Text("消费金额：${Formatters.formatCents(parsedAmountCents)}")
                    Text(
                        text = if (paymentMode == PaymentMode.DIRECT_PAY) {
                            "结算方式：当场现结（不扣余额）"
                        } else if (paymentMode == PaymentMode.COMBINED && canCombinedPay) {
                            val directPart = parsedAmountCents - selectedMember.balanceCents
                            "结算方式：组合支付（扣余额 ${Formatters.formatCents(selectedMember.balanceCents)} + 现结 ${Formatters.formatCents(directPart)}）"
                        } else {
                            "结算方式：扣会员余额（${Formatters.formatCents(selectedMember.balanceCents)} → ${Formatters.formatCents(afterBalance)}）"
                        },
                        color = if (paymentMode == PaymentMode.BALANCE && afterBalance < 0L) ArrearsRed else MaterialTheme.colorScheme.onSurface
                    )
                    if (note.isNotBlank()) {
                        Text("说明：${note.trim()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        onConfirm(selectedMember.id, parsedAmountCents, paymentMode, note)
                    }
                ) {
                    Text("确认入账", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("返回修改") }
            }
        )
    }
}

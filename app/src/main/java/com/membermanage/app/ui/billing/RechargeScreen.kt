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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MemberSearchPickerSheet
import com.membermanage.app.ui.components.SelectorTriggerRow
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RechargeScreen(
    members: List<MemberEntity>,
    consumeCounts: Map<Long, Int>,
    preselectedMemberId: Long?,
    isSubmitting: Boolean = false,
    onBack: () -> Unit,
    onConfirm: (memberId: Long, amountCents: Long, giftCents: Long, note: String) -> Unit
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
    var giftInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val selectedMember = activeMembers.firstOrNull { it.id == selectedMemberId }
    val parsedAmountCents = Formatters.parseYuanToCents(amountInput)
    val parsedGiftCents = if (giftInput.isBlank()) 0L else Formatters.parseYuanToCents(giftInput)
    val amountCents = parsedAmountCents ?: 0L
    val giftCents = parsedGiftCents ?: 0L
    val isAmountInvalid = amountInput.isNotBlank() && parsedAmountCents == null
    val isGiftInvalid = giftInput.isNotBlank() && parsedGiftCents == null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("成员充值", fontWeight = FontWeight.Bold) },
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
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "1. 充值成员",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (activeMembers.isEmpty()) {
                            Text("暂无可用成员，请先新增成员。", color = ArrearsRed)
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
                                label = "选择成员（支持搜索）",
                                value = selectedMember?.name ?: "",
                                placeholder = "点击搜索选择成员",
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
                }
            }

            item {
                LedgerCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "2. 充值金额",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Clean 3x2 grid instead of awkward FlowRow wrapping
                        val rows = listOf(listOf(50, 100, 200), listOf(300, 500, 1000))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowAmounts ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowAmounts.forEach { yuan ->
                                        OutlinedButton(
                                            onClick = { amountInput = yuan.toString() },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text("¥$yuan", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("实充金额 (元)") },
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
                            value = giftInput,
                            onValueChange = { giftInput = it },
                            label = { Text("赠送金额 (元，选填)") },
                            isError = isGiftInvalid,
                            supportingText = if (isGiftInvalid) {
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
                            label = { Text("备注") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (selectedMember != null && amountCents > 0L) {
                item {
                    val newBalance = selectedMember.balanceCents + amountCents + giftCents
                    LedgerCard(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("充值前余额")
                                Text(Formatters.formatCents(selectedMember.balanceCents))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("本次入账总额")
                                Text(
                                    "+${Formatters.formatCents(amountCents + giftCents)}",
                                    color = IncomeGreen,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("充值后余额")
                                Text(
                                    Formatters.formatCents(newBalance),
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item {
                val canSubmit = !isSubmitting &&
                    selectedMember != null &&
                    parsedAmountCents != null &&
                    parsedAmountCents > 0L &&
                    parsedGiftCents != null &&
                    parsedGiftCents >= 0L
                Button(
                    onClick = { showConfirmDialog = true },
                    enabled = canSubmit,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "正在保存..."
                            canSubmit -> "确认充值 ${Formatters.formatCents(amountCents)}"
                            else -> "请输入有效充值金额"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showMemberSheet) {
        MemberSearchPickerSheet(
            title = "选择充值成员",
            members = activeMembers,
            selectedMemberId = selectedMemberId,
            consumeCounts = consumeCounts,
            onSelect = { m -> selectedMemberId = m.id },
            onDismiss = { showMemberSheet = false }
        )
    }

    if (showConfirmDialog && selectedMember != null && parsedAmountCents != null && parsedGiftCents != null) {
        val afterBalance = selectedMember.balanceCents + parsedAmountCents + parsedGiftCents
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = { Text("确认充值入账", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("成员：${selectedMember.name}", fontWeight = FontWeight.SemiBold)
                    Text("实充金额：${Formatters.formatCents(parsedAmountCents)}")
                    if (parsedGiftCents > 0L) {
                        Text("赠送金额：${Formatters.formatCents(parsedGiftCents)}", color = IncomeGreen)
                    }
                    Text("余额变化：${Formatters.formatCents(selectedMember.balanceCents)} → ${Formatters.formatCents(afterBalance)}")
                    if (note.isNotBlank()) {
                        Text("备注：${note.trim()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDialog = false
                        onConfirm(selectedMember.id, parsedAmountCents, parsedGiftCents, note)
                    }
                ) {
                    Text("确认充值", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) { Text("返回修改") }
            }
        )
    }
}

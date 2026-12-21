package com.membermanage.app.ui.billing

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RechargeScreen(
    members: List<MemberEntity>,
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
    var memberSearch by remember { mutableStateOf("") }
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
                title = { Text("成员充值") },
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
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "1. 选择充值成员",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        if (activeMembers.isEmpty()) {
                            Text("暂无可用成员，请先新增成员。", color = ArrearsRed)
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
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeMembers
                                    .filter { memberSearch.isBlank() || it.name.contains(memberSearch, ignoreCase = true) }
                                    .forEach { m ->
                                        FilterChip(
                                            selected = m.id == selectedMemberId,
                                            onClick = { selectedMemberId = m.id },
                                            label = { Text("${m.name} (${Formatters.formatCents(m.balanceCents)})") }
                                        )
                                    }
                            }
                        }
                    }
                }
            }

            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "2. 充值金额",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(50, 100, 200, 300, 500, 1000).forEach { yuan ->
                                OutlinedButton(
                                    onClick = { amountInput = yuan.toString() },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("¥$yuan")
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("实充金额（元）") },
                            isError = isAmountInvalid,
                            supportingText = if (isAmountInvalid) {
                                { Text("请输入有效正数金额（最多两位小数）") }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = giftInput,
                            onValueChange = { giftInput = it },
                            label = { Text("赠送金额（元，选填）") },
                            isError = isGiftInvalid,
                            supportingText = if (isGiftInvalid) {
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
                            label = { Text("备注（选填，如微信/现金）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (selectedMember != null && amountCents > 0L) {
                item {
                    val newBalance = selectedMember.balanceCents + amountCents + giftCents
                    Card(modifier = Modifier.fillMaxWidth()) {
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
                    onClick = {
                        val member = selectedMember ?: return@Button
                        val amt = parsedAmountCents ?: return@Button
                        val gift = parsedGiftCents ?: return@Button
                        onConfirm(member.id, amt, gift, note)
                    },
                    enabled = canSubmit,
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
}

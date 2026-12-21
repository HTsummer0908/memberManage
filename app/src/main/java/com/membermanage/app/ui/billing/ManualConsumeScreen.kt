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
import com.membermanage.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManualConsumeScreen(
    members: List<MemberEntity>,
    preselectedMemberId: Long?,
    isSubmitting: Boolean = false,
    onBack: () -> Unit,
    onConfirm: (memberId: Long, amountCents: Long, note: String) -> Unit
) {
    val activeMembers = remember(members) { members.filter { !it.isArchived } }
    var selectedMemberId by remember(preselectedMemberId, activeMembers) {
        mutableStateOf(
            preselectedMemberId?.takeIf { id -> activeMembers.any { it.id == id } }
                ?: activeMembers.firstOrNull()?.id
        )
    }
    var amountInput by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val selectedMember = activeMembers.firstOrNull { it.id == selectedMemberId }
    val parsedAmountCents = Formatters.parseYuanToCents(amountInput)
    val amountCents = parsedAmountCents ?: 0L
    val isAmountInvalid = amountInput.isNotBlank() && parsedAmountCents == null

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("其他 / 手动消费") },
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
                        Text("1. 选择成员", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        if (activeMembers.isEmpty()) {
                            Text("暂无可用成员", color = ArrearsRed)
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                activeMembers.forEach { m ->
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
                        Text("2. 消费信息", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it },
                            label = { Text("消费金额（元）") },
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
                            value = note,
                            onValueChange = { note = it },
                            label = { Text("消费说明（如：饮料零食 / 一口价包场）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (selectedMember != null && amountCents > 0L) {
                            val afterBalance = selectedMember.balanceCents - amountCents
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("当前余额：${Formatters.formatCents(selectedMember.balanceCents)}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "扣款后余额：${Formatters.formatCents(afterBalance)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (afterBalance < 0) ArrearsRed else MaterialTheme.colorScheme.primary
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
                    parsedAmountCents > 0L
                Button(
                    onClick = {
                        val member = selectedMember ?: return@Button
                        val amt = parsedAmountCents ?: return@Button
                        onConfirm(member.id, amt, note)
                    },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().height(50.dp)
                ) {
                    Text(
                        text = when {
                            isSubmitting -> "正在保存..."
                            canSubmit -> "确认扣款 ${Formatters.formatCents(amountCents)}"
                            else -> "请输入有效消费金额"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

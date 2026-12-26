package com.membermanage.app.ui.ai

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MemberSearchPickerSheet
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.StatusPill
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter
import java.util.UUID

private data class AiQuickPromptSample(
    val tag: String,
    val prompt: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiAssistantScreen(
    accountDisplayName: String,
    members: List<MemberEntity>,
    billingConfigs: List<BillingConfigWithRules>,
    transactions: List<TransactionWithMember>,
    consumeCounts: Map<Long, Int>,
    onBack: () -> Unit,
    onNotify: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var providerConfig by remember { mutableStateOf(AiProviderConfig()) }
    var messages by remember { mutableStateOf<List<AiChatMessage>>(emptyList()) }
    var inputText by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }

    var showConfigSheet by remember { mutableStateOf(false) }
    var editingSegmentTarget by remember { mutableStateOf<Pair<String, AiBillDraft>?>(null) }
    var pickingMemberTarget by remember { mutableStateOf<Pair<String, AiBillDraft>?>(null) }
    var editingAmountTarget by remember { mutableStateOf<Pair<String, AiBillDraft>?>(null) }
    var previewTraceDraft by remember { mutableStateOf<AiBillDraft?>(null) }

    val quickSamples = remember(members, billingConfigs) {
        val m1 = members.firstOrNull()?.name ?: "张三"
        val m2 = members.getOrNull(1)?.name ?: "李四"
        val c1 = billingConfigs.firstOrNull()?.config?.name ?: "休闲模式"
        val c2 = billingConfigs.getOrNull(1)?.config?.name ?: "竞技模式"
        listOf(
            AiQuickPromptSample(
                tag = "交叉模式",
                prompt = "${m1}今晚7点到8点半${c1}，8点半到10点半转${c2}，加可乐，微信现结"
            ),
            AiQuickPromptSample(
                tag = "多笔连记",
                prompt = "${m2}充值300送30；散客小陈下午2点到4点${c1}现结；小王买水花16元"
            ),
            AiQuickPromptSample(
                tag = "自然查账",
                prompt = "今天营收多少？${m1}余额和回头客情况怎么样？"
            ),
            AiQuickPromptSample(
                tag = "未匹配新客",
                prompt = "新来的客人阿强，晚上8点到10点${c2}，现结"
            )
        )
    }

    LaunchedEffect(messages.size, isThinking) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun sendMessage(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || isThinking) return
        val userMsg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            role = AiMessageRole.USER,
            text = trimmed
        )
        messages = messages + userMsg
        inputText = ""
        isThinking = true
        scope.launch {
            delay(380)
            val reply = AiMockEngine.processInput(
                userText = trimmed,
                members = members,
                billingConfigs = billingConfigs,
                transactions = transactions
            )
            messages = messages + reply
            isThinking = false
        }
    }

    fun updateDraft(messageId: String, updatedDraft: AiBillDraft) {
        messages = messages.map { msg ->
            if (msg.id != messageId) msg
            else msg.copy(
                drafts = msg.drafts.map { d -> if (d.id == updatedDraft.id) updatedDraft else d }
            )
        }
    }

    fun confirmDraft(messageId: String, draft: AiBillDraft) {
        val confirmed = draft.copy(
            status = AiDraftStatus.CONFIRMED,
            confirmedAtMillis = System.currentTimeMillis()
        )
        updateDraft(messageId, confirmed)
        onNotify("原型演示：已确认入账「${draft.displayCustomerName} · ${Formatters.formatCents(draft.finalAmountCents)}」（AI记账标记）")
    }

    fun confirmAllInMessage(messageId: String) {
        val target = messages.firstOrNull { it.id == messageId } ?: return
        val pendingCount = target.drafts.count { it.status == AiDraftStatus.PENDING_VERIFY }
        if (pendingCount == 0) return
        val now = System.currentTimeMillis()
        messages = messages.map { msg ->
            if (msg.id != messageId) msg
            else msg.copy(
                drafts = msg.drafts.map { d ->
                    if (d.status == AiDraftStatus.PENDING_VERIFY) {
                        d.copy(status = AiDraftStatus.CONFIRMED, confirmedAtMillis = now)
                    } else d
                }
            )
        }
        onNotify("原型演示：已批量确认 $pendingCount 笔 AI 记账记录")
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("AI 记账助手", fontWeight = FontWeight.Bold)
                            StatusPill(
                                text = if (providerConfig.apiKey.isBlank()) "原型模拟" else providerConfig.preset.displayName,
                                containerColor = PrimaryIndigo.copy(alpha = 0.14f),
                                contentColor = PrimaryIndigo
                            )
                        }
                        if (accountDisplayName.isNotBlank()) {
                            Text(
                                text = "账本：$accountDisplayName",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                messages = emptyList()
                                onNotify("已开启新对话")
                            }
                        ) {
                            Icon(Icons.Default.AddComment, contentDescription = "新对话")
                        }
                    }
                    IconButton(onClick = { showConfigSheet = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "API 配置")
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = { Text("输入记账或查账内容（可用键盘语音输入）") },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = { sendMessage(inputText) },
                        enabled = inputText.isNotBlank() && !isThinking,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = PrimaryBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "发送")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "交互原型预览：可体验交叉模式、多笔核验与查账，入账不写入真实账本",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { showConfigSheet = true },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("预设Key", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            if (messages.isEmpty()) {
                AiEmptyWelcomeState(
                    samples = quickSamples,
                    onPickSample = { sample -> sendMessage(sample.prompt) },
                    onFillSample = { sample -> inputText = sample.prompt },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        if (msg.role == AiMessageRole.USER) {
                            AiUserBubble(text = msg.text)
                        } else {
                            AiAssistantBubbleGroup(
                                message = msg,
                                onConfirmDraft = { draft -> confirmDraft(msg.id, draft) },
                                onDismissDraft = { draft ->
                                    updateDraft(msg.id, draft.copy(status = AiDraftStatus.DISMISSED))
                                },
                                onConfirmAll = { confirmAllInMessage(msg.id) },
                                onEditSegments = { draft -> editingSegmentTarget = msg.id to draft },
                                onPickMember = { draft -> pickingMemberTarget = msg.id to draft },
                                onToggleWalkIn = { draft ->
                                    updateDraft(
                                        msg.id,
                                        draft.copy(createWalkInIfUnmatched = !draft.createWalkInIfUnmatched)
                                    )
                                },
                                onTogglePaymentMode = { draft, mode ->
                                    updateDraft(msg.id, draft.copy(paymentMode = mode))
                                },
                                onEditAmount = { draft -> editingAmountTarget = msg.id to draft },
                                onPreviewTrace = { draft -> previewTraceDraft = draft }
                            )
                        }
                    }

                    if (isThinking) {
                        item(key = "thinking") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 4.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = "正在解析语义与匹配账本套餐...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfigSheet) {
        AiProviderConfigSheet(
            config = providerConfig,
            onSave = { updated ->
                providerConfig = updated
                onNotify("已保存 ${updated.preset.displayName} 配置")
            },
            onDismiss = { showConfigSheet = false }
        )
    }

    editingSegmentTarget?.let { (msgId, targetDraft) ->
        AiSegmentEditorSheet(
            draft = targetDraft,
            billingConfigs = billingConfigs,
            onApply = { updated -> updateDraft(msgId, updated) },
            onDismiss = { editingSegmentTarget = null }
        )
    }

    pickingMemberTarget?.let { (msgId, targetDraft) ->
        MemberSearchPickerSheet(
            title = "匹配记账客户",
            members = members,
            selectedMemberId = targetDraft.matchedMemberId,
            consumeCounts = consumeCounts,
            onSelect = { chosen ->
                updateDraft(
                    msgId,
                    targetDraft.copy(
                        matchedMemberId = chosen.id,
                        displayCustomerName = chosen.name,
                        isMatchedMember = true,
                        memberBalanceCents = chosen.balanceCents,
                        createWalkInIfUnmatched = false
                    )
                )
            },
            onDismiss = { pickingMemberTarget = null }
        )
    }

    editingAmountTarget?.let { (msgId, targetDraft) ->
        AiAmountEditDialog(
            initialAmountCents = targetDraft.finalAmountCents,
            onDismiss = { editingAmountTarget = null },
            onConfirm = { cents ->
                updateDraft(msgId, targetDraft.copy(finalAmountCents = cents))
            }
        )
    }

    previewTraceDraft?.let { draft ->
        AiLedgerTracePreviewDialog(
            draft = draft,
            onDismiss = { previewTraceDraft = null }
        )
    }
}

@Composable
private fun AiEmptyWelcomeState(
    samples: List<AiQuickPromptSample>,
    onPickSample: (AiQuickPromptSample) -> Unit,
    onFillSample: (AiQuickPromptSample) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LedgerCard(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "自然语言记账 & 查账",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "说人话直接生成核验卡片，确认后带 AI 标记入账",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        text = "支持一次记录多笔流水、同一晚休闲/竞技交叉切换计费、以及随时查询今天/近一周营收和会员余额。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Text(
                text = "点下方示例直接体验交互",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(samples) { sample ->
            LedgerCard(
                onClick = { onPickSample(sample) }
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusPill(
                            text = sample.tag,
                            containerColor = PrimaryBlue.copy(alpha = 0.12f),
                            contentColor = PrimaryBlue
                        )
                        Text(
                            text = "点击发送 →",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { onFillSample(sample) }
                        )
                    }
                    Text(
                        text = sample.prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun AiUserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            color = PrimaryBlue,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun AiAssistantBubbleGroup(
    message: AiChatMessage,
    onConfirmDraft: (AiBillDraft) -> Unit,
    onDismissDraft: (AiBillDraft) -> Unit,
    onConfirmAll: () -> Unit,
    onEditSegments: (AiBillDraft) -> Unit,
    onPickMember: (AiBillDraft) -> Unit,
    onToggleWalkIn: (AiBillDraft) -> Unit,
    onTogglePaymentMode: (AiBillDraft, String) -> Unit,
    onEditAmount: (AiBillDraft) -> Unit,
    onPreviewTrace: (AiBillDraft) -> Unit
) {
    val pendingDrafts = message.drafts.count { it.status == AiDraftStatus.PENDING_VERIFY }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        message.queryCard?.let { card ->
            AiQueryResultCard(card = card)
        }

        message.drafts.forEach { draft ->
            AiBillDraftCard(
                draft = draft,
                onConfirm = { onConfirmDraft(draft) },
                onDismiss = { onDismissDraft(draft) },
                onEditSegments = { onEditSegments(draft) },
                onPickMember = { onPickMember(draft) },
                onToggleWalkIn = { onToggleWalkIn(draft) },
                onTogglePaymentMode = { mode -> onTogglePaymentMode(draft, mode) },
                onEditAmount = { onEditAmount(draft) },
                onPreviewTrace = { onPreviewTrace(draft) }
            )
        }

        if (pendingDrafts >= 2) {
            Button(
                onClick = onConfirmAll,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IncomeGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("全部确认入账 ($pendingDrafts 笔)", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiQueryResultCard(card: AiQuerySummaryCard) {
    LedgerCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = card.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = card.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            FlowRow(
                maxItemsInEachRow = 2,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                card.metrics.forEach { m ->
                    Surface(
                        color = if (m.isHighlight) {
                            PrimaryBlue.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(0.47f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = m.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = m.value,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (m.isHighlight) PrimaryBlue else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (card.footnote.isNotBlank()) {
                Text(
                    text = card.footnote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AiBillDraftCard(
    draft: AiBillDraft,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onEditSegments: () -> Unit,
    onPickMember: () -> Unit,
    onToggleWalkIn: () -> Unit,
    onTogglePaymentMode: (String) -> Unit,
    onEditAmount: () -> Unit,
    onPreviewTrace: () -> Unit
) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val isPending = draft.status == AiDraftStatus.PENDING_VERIFY
    val isConfirmed = draft.status == AiDraftStatus.CONFIRMED

    val borderColor = when (draft.status) {
        AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.65f)
        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.outlineVariant
        AiDraftStatus.PENDING_VERIFY -> if (!draft.isMatchedMember) {
            ExpenseOrange.copy(alpha = 0.7f)
        } else {
            PrimaryBlue.copy(alpha = 0.45f)
        }
    }

    LedgerCard(
        animateSize = true,
        borderColor = borderColor,
        containerColor = when (draft.status) {
            AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.05f)
            AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            AiDraftStatus.PENDING_VERIFY -> MaterialTheme.colorScheme.surface
        }
    ) {
        Column(
            modifier = Modifier
                .padding(14.dp)
                .animateContentSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header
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
                        text = draft.kind.label,
                        containerColor = if (draft.kind == AiDraftKind.RECHARGE) {
                            IncomeGreen.copy(alpha = 0.14f)
                        } else {
                            ExpenseOrange.copy(alpha = 0.14f)
                        },
                        contentColor = if (draft.kind == AiDraftKind.RECHARGE) IncomeGreen else ExpenseOrange
                    )
                    StatusPill(
                        text = "AI拟单",
                        containerColor = PrimaryIndigo.copy(alpha = 0.14f),
                        contentColor = PrimaryIndigo
                    )
                }

                StatusPill(
                    text = when (draft.status) {
                        AiDraftStatus.PENDING_VERIFY -> "待核验"
                        AiDraftStatus.CONFIRMED -> "已入账 ✓"
                        AiDraftStatus.DISMISSED -> "已忽略"
                    },
                    containerColor = when (draft.status) {
                        AiDraftStatus.PENDING_VERIFY -> PrimaryBlue.copy(alpha = 0.12f)
                        AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.16f)
                        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when (draft.status) {
                        AiDraftStatus.PENDING_VERIFY -> PrimaryBlue
                        AiDraftStatus.CONFIRMED -> IncomeGreen
                        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Customer Match Row
            Surface(
                onClick = { if (isPending) onPickMember() },
                shape = RoundedCornerShape(12.dp),
                color = if (draft.isMatchedMember) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                } else {
                    ExpenseOrange.copy(alpha = 0.1f)
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (draft.isMatchedMember) Icons.Default.Person else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = if (draft.isMatchedMember) PrimaryBlue else ExpenseOrange,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = draft.displayCustomerName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (draft.isMatchedMember) {
                                    "已匹配成员 · 余额 ${Formatters.formatCents(draft.memberBalanceCents)}"
                                } else if (draft.createWalkInIfUnmatched) {
                                    "未匹配到会员 · 确认时将自动新建临时客"
                                } else {
                                    "未匹配到会员 · 点击此处选择已有客户"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draft.isMatchedMember) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    ExpenseOrange
                                }
                            )
                        }
                    }

                    if (isPending) {
                        if (!draft.isMatchedMember) {
                            TextButton(
                                onClick = onToggleWalkIn,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = if (draft.createWalkInIfUnmatched) "建临时客" else "选会员",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        } else {
                            Text(
                                text = "更换",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimaryBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Play segments breakdown (including cross-mode multi-segment!)
            if (draft.kind == AiDraftKind.PLAY_CONSUME && draft.segments.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (draft.segments.size > 1) {
                                "交叉模式游玩 (${draft.segments.size}段 · 共${Formatters.formatDuration(draft.totalPlayMinutes)})"
                            } else {
                                "游玩明细 (${Formatters.formatDuration(draft.totalPlayMinutes)})"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isPending) {
                            TextButton(
                                onClick = onEditSegments,
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("编辑分段", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    draft.segments.forEachIndexed { idx, seg ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = "段${idx + 1}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryBlue,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${seg.startTime.format(timeFmt)}-${seg.endTime.format(timeFmt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium
                                    )
                                    StatusPill(
                                        text = seg.configName,
                                        containerColor = SecondaryTeal.copy(alpha = 0.14f),
                                        contentColor = SecondaryTeal
                                    )
                                }
                                Text(
                                    text = Formatters.formatCents(seg.baseAmountCents),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (draft.selectedAddonNames.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "整单附加：${draft.selectedAddonNames.joinToString("、")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "+${Formatters.formatCents(draft.addonTotalCents)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SecondaryTeal
                            )
                        }
                    }
                }
            }

            if (draft.kind == AiDraftKind.RECHARGE && draft.giftCents > 0) {
                Text(
                    text = "充值赠送：+${Formatters.formatCents(draft.giftCents)}（实际到账 ${Formatters.formatCents(draft.finalAmountCents + draft.giftCents)}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = IncomeGreen,
                    fontWeight = FontWeight.Medium
                )
            }

            // Payment mode & Final Amount
            if (draft.kind != AiDraftKind.RECHARGE && isPending) {
                SegmentedPillBar(
                    options = listOf("扣余额", "当场现结"),
                    selectedIndex = if (draft.paymentMode == PaymentMode.DIRECT_PAY) 1 else 0,
                    onSelect = { idx ->
                        onTogglePaymentMode(if (idx == 1) PaymentMode.DIRECT_PAY else PaymentMode.BALANCE)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (draft.kind == AiDraftKind.RECHARGE) "实收充值金额" else "核验结算金额",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (draft.sourceSnippet.isNotBlank()) {
                        Text(
                            text = "原话：${draft.sourceSnippet}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (isPending) Modifier.clickable(onClick = onEditAmount) else Modifier
                ) {
                    Text(
                        text = Formatters.formatCents(draft.finalAmountCents),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (draft.kind == AiDraftKind.RECHARGE) IncomeGreen else ExpenseOrange
                    )
                    if (isPending) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "改金额",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Action Buttons
            if (isPending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("忽略")
                    }
                    Button(
                        onClick = onConfirm,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.weight(1.6f)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("确认入账", fontWeight = FontWeight.Bold)
                    }
                }
            } else if (isConfirmed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已标为 AI 溯源账单 · 可在流水核验",
                        style = MaterialTheme.typography.labelSmall,
                        color = IncomeGreen
                    )
                    TextButton(
                        onClick = onPreviewTrace,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("流水样式预览", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

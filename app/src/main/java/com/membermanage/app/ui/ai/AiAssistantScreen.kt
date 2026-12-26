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
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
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
import java.time.format.DateTimeFormatter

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
    consumeCounts: Map<Long, Int>,
    messages: List<AiChatMessage>,
    providerConfig: AiProviderConfig,
    isThinking: Boolean,
    onSendMessage: (String) -> Unit,
    onUpdateDraft: (messageId: String, updated: AiBillDraft) -> Unit,
    onConfirmDraft: (messageId: String, draft: AiBillDraft) -> Unit,
    onConfirmAllDrafts: (messageId: String) -> Unit,
    onClearHistory: () -> Unit,
    onSaveProviderConfig: (AiProviderConfig) -> Unit,
    onTestProviderConnection: suspend (AiProviderConfig) -> Result<String>,
    onBack: () -> Unit
) {
    val listState = rememberLazyListState()

    var inputText by remember { mutableStateOf("") }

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
                tag = "补全追问",
                prompt = "${m1}昨晚玩了两个小时"
            ),
            AiQuickPromptSample(
                tag = "自然查账",
                prompt = "今天营收多少？${m1}余额和回头客情况怎么样？"
            )
        )
    }

    LaunchedEffect(messages.size, isThinking) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    fun submitInput(rawText: String) {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || isThinking) return
        inputText = ""
        onSendMessage(trimmed)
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
                                text = if (providerConfig.apiKey.isNotBlank()) {
                                    providerConfig.preset.displayName
                                } else {
                                    "离线规则"
                                },
                                containerColor = if (providerConfig.apiKey.isNotBlank()) {
                                    PrimaryIndigo.copy(alpha = 0.14f)
                                } else {
                                    SecondaryTeal.copy(alpha = 0.14f)
                                },
                                contentColor = if (providerConfig.apiKey.isNotBlank()) {
                                    PrimaryIndigo
                                } else {
                                    SecondaryTeal
                                }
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
                        IconButton(onClick = onClearHistory) {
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
                        placeholder = { Text("记一笔") },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.weight(1f)
                    )
                    FilledIconButton(
                        onClick = { submitInput(inputText) },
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
            if (messages.isEmpty()) {
                AiEmptyWelcomeState(
                    samples = quickSamples,
                    onPickSample = { sample -> submitInput(sample.prompt) },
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
                                onConfirmDraft = { draft -> onConfirmDraft(msg.id, draft) },
                                onDismissDraft = { draft ->
                                    onUpdateDraft(msg.id, draft.copy(status = AiDraftStatus.DISMISSED))
                                },
                                onConfirmAll = { onConfirmAllDrafts(msg.id) },
                                onEditSegments = { draft -> editingSegmentTarget = msg.id to draft },
                                onPickMember = { draft -> pickingMemberTarget = msg.id to draft },
                                onToggleWalkIn = { draft ->
                                    val nextCreate = !draft.createWalkInIfUnmatched
                                    onUpdateDraft(
                                        msg.id,
                                        draft.copy(
                                            createWalkInIfUnmatched = nextCreate,
                                            isCustomerConfirmed = nextCreate || draft.isMatchedMember
                                        )
                                    )
                                },
                                onTogglePaymentMode = { draft, mode ->
                                    onUpdateDraft(
                                        msg.id,
                                        draft.copy(
                                            paymentMode = mode,
                                            isPaymentModeConfirmed = true
                                        )
                                    )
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
                                    text = "正在整理...",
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
            onTestConnection = onTestProviderConnection,
            onSave = onSaveProviderConfig,
            onDismiss = { showConfigSheet = false }
        )
    }

    editingSegmentTarget?.let { (msgId, targetDraft) ->
        AiSegmentEditorSheet(
            draft = targetDraft,
            billingConfigs = billingConfigs,
            onApply = { updated -> onUpdateDraft(msgId, updated) },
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
                onUpdateDraft(
                    msgId,
                    targetDraft.copy(
                        matchedMemberId = chosen.id,
                        displayCustomerName = chosen.name,
                        isMatchedMember = true,
                        memberBalanceCents = chosen.balanceCents,
                        createWalkInIfUnmatched = false,
                        isCustomerConfirmed = true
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
                onUpdateDraft(
                    msgId,
                    targetDraft.copy(
                        finalAmountCents = cents,
                        calculatedAmountCents = if (targetDraft.kind == AiDraftKind.PLAY_CONSUME) targetDraft.calculatedAmountCents else cents,
                        isAmountConfirmed = cents > 0L
                    )
                )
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
                                text = "支持交叉模式、多笔连记与查账",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "试试这样说",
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
                    StatusPill(
                        text = sample.tag,
                        containerColor = PrimaryBlue.copy(alpha = 0.12f),
                        contentColor = PrimaryBlue
                    )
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
    val readyDraftsCount = message.drafts.count { it.status == AiDraftStatus.PENDING_VERIFY && !it.hasMissingFields }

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

        if (readyDraftsCount >= 2) {
            Button(
                onClick = onConfirmAll,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IncomeGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("全部确认入账 ($readyDraftsCount 笔)", fontWeight = FontWeight.Bold)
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

@OptIn(ExperimentalLayoutApi::class)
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
    val hasMissing = isPending && draft.hasMissingFields

    val borderColor = when (draft.status) {
        AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.65f)
        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.outlineVariant
        AiDraftStatus.PENDING_VERIFY -> if (hasMissing || !draft.isMatchedMember) {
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
                    text = when (draft.status) {
                        AiDraftStatus.PENDING_VERIFY -> if (hasMissing) "待补全 (${draft.missingFields.size}项)" else "待核验"
                        AiDraftStatus.CONFIRMED -> "已入账 ✓"
                        AiDraftStatus.DISMISSED -> "已忽略"
                    },
                    containerColor = when (draft.status) {
                        AiDraftStatus.PENDING_VERIFY -> if (hasMissing) ExpenseOrange.copy(alpha = 0.14f) else PrimaryBlue.copy(alpha = 0.12f)
                        AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.16f)
                        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when (draft.status) {
                        AiDraftStatus.PENDING_VERIFY -> if (hasMissing) ExpenseOrange else PrimaryBlue
                        AiDraftStatus.CONFIRMED -> IncomeGreen
                        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (hasMissing) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ExpenseOrange.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, ExpenseOrange.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "以下必填项还需确认或补全（点标签可快速填写）：",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = ExpenseOrange
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            draft.missingFields.mapNotNull { AiMissingField.fromKey(it) }.forEach { field ->
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        when (field) {
                                            AiMissingField.CUSTOMER, AiMissingField.CUSTOMER_CONFIRM -> onPickMember()
                                            AiMissingField.BILLING_CONFIG, AiMissingField.PLAY_TIME -> onEditSegments()
                                            AiMissingField.RECHARGE_AMOUNT, AiMissingField.CONSUME_AMOUNT -> onEditAmount()
                                            AiMissingField.PAYMENT_MODE -> onTogglePaymentMode(draft.paymentMode)
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = "缺：${field.label}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ExpenseOrange
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Customer Match Row — clear interactive affordance for switching or creating walk-in
            Surface(
                onClick = { if (isPending) onPickMember() },
                shape = RoundedCornerShape(12.dp),
                color = if (draft.isMatchedMember) {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                } else {
                    ExpenseOrange.copy(alpha = 0.08f)
                },
                border = if (isPending) {
                    BorderStroke(
                        1.dp,
                        if (draft.isMatchedMember) PrimaryBlue.copy(alpha = 0.28f) else ExpenseOrange.copy(alpha = 0.45f)
                    )
                } else null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                        "未匹配到会员 · 将自动建为临时客"
                                    } else {
                                        "未匹配到会员 · 请点击右侧选择成员"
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
                            Surface(
                                onClick = onPickMember,
                                shape = RoundedCornerShape(999.dp),
                                color = PrimaryBlue.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SwapHoriz,
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (draft.isMatchedMember) "换人" else "选人",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimaryBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (isPending && !draft.isMatchedMember) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = draft.createWalkInIfUnmatched,
                                onClick = onToggleWalkIn,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.PersonAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = "确认时自动建为临时客",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!draft.isPaymentModeConfirmed) {
                        Text(
                            text = "请确认结算方式（点击下方选项确认）",
                            style = MaterialTheme.typography.labelSmall,
                            color = ExpenseOrange,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    SegmentedPillBar(
                        options = listOf("扣余额", "当场现结"),
                        selectedIndex = if (draft.paymentMode == PaymentMode.DIRECT_PAY) 1 else 0,
                        onSelect = { idx ->
                            onTogglePaymentMode(if (idx == 1) PaymentMode.DIRECT_PAY else PaymentMode.BALANCE)
                        },
                        border = if (!draft.isPaymentModeConfirmed) {
                            BorderStroke(1.dp, ExpenseOrange.copy(alpha = 0.65f))
                        } else null
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (draft.kind == AiDraftKind.RECHARGE) "实收充值金额" else "结算金额",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (isPending) Modifier.clickable(onClick = onEditAmount) else Modifier
                ) {
                    Text(
                        text = if (!draft.isAmountConfirmed && draft.finalAmountCents <= 0L) {
                            "点击输入金额"
                        } else {
                            Formatters.formatCents(draft.finalAmountCents)
                        },
                        style = if (!draft.isAmountConfirmed && draft.finalAmountCents <= 0L) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !draft.isAmountConfirmed -> ExpenseOrange
                            draft.kind == AiDraftKind.RECHARGE -> IncomeGreen
                            else -> ExpenseOrange
                        }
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
                        enabled = !hasMissing,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.weight(1.6f)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (hasMissing) "补全后可入账" else "确认入账",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else if (isConfirmed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "已记录 · AI记账",
                        style = MaterialTheme.typography.labelSmall,
                        color = IncomeGreen
                    )
                    TextButton(
                        onClick = onPreviewTrace,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("查看流水", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

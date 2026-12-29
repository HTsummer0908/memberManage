package com.membermanage.app.ui.ai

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
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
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
import androidx.compose.runtime.CompositionLocalProvider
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
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.MemberSearchPickerSheet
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
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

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
    var pickingDateTarget by remember { mutableStateOf<Pair<String, AiBillDraft>?>(null) }
    var editingWalkInNameTarget by remember { mutableStateOf<Pair<String, AiBillDraft>?>(null) }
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
                                members = members,
                                billingConfigs = billingConfigs,
                                onConfirmDraft = { draft -> onConfirmDraft(msg.id, draft) },
                                onDismissDraft = { draft ->
                                    onUpdateDraft(msg.id, draft.copy(status = AiDraftStatus.DISMISSED))
                                },
                                onConfirmAll = { onConfirmAllDrafts(msg.id) },
                                onEditSegments = { draft -> editingSegmentTarget = msg.id to draft },
                                onPickMember = { draft -> pickingMemberTarget = msg.id to draft },
                                onPickDate = { draft -> pickingDateTarget = msg.id to draft },
                                onEditWalkInName = { draft -> editingWalkInNameTarget = msg.id to draft },
                                onToggleWalkIn = { draft ->
                                    val nextConfirmed = if (!draft.isCustomerConfirmed) {
                                        true
                                    } else {
                                        !draft.createWalkInIfUnmatched
                                    }
                                    onUpdateDraft(
                                        msg.id,
                                        draft.copy(
                                            createWalkInIfUnmatched = nextConfirmed,
                                            isCustomerConfirmed = nextConfirmed || draft.isMatchedMember
                                        )
                                    )
                                },
                                onToggleAddon = { draft, addonName ->
                                    val nextAddons = if (addonName in draft.selectedAddonNames) {
                                        draft.selectedAddonNames - addonName
                                    } else {
                                        draft.selectedAddonNames + addonName
                                    }
                                    val recalculated = AiDraftCalculator.recalculatePlayDraft(
                                        draft = draft.copy(selectedAddonNames = nextAddons),
                                        billingConfigs = billingConfigs,
                                        preserveCustomAmount = true
                                    )
                                    onUpdateDraft(msg.id, recalculated)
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

    pickingDateTarget?.let { (msgId, targetDraft) ->
        SimpleDatePickerDialog(
            initialDate = targetDraft.effectiveBillDate,
            onDismiss = { pickingDateTarget = null },
            onConfirm = { pickedDate ->
                onUpdateDraft(
                    msgId,
                    AiDraftCalculator.shiftDraftToDate(targetDraft, pickedDate, billingConfigs)
                )
                pickingDateTarget = null
            }
        )
    }

    editingWalkInNameTarget?.let { (msgId, targetDraft) ->
        AiWalkInNameDialog(
            initialName = targetDraft.displayCustomerName,
            onDismiss = { editingWalkInNameTarget = null },
            onConfirmName = { cleanName ->
                onUpdateDraft(
                    msgId,
                    targetDraft.copy(
                        matchedMemberId = null,
                        displayCustomerName = cleanName,
                        isMatchedMember = false,
                        memberBalanceCents = 0L,
                        createWalkInIfUnmatched = true,
                        isCustomerConfirmed = true
                    )
                )
            }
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
    val selectionColors = remember {
        TextSelectionColors(
            handleColor = Color.White,
            backgroundColor = Color.White.copy(alpha = 0.35f)
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            color = PrimaryBlue,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 4.dp, bottomStart = 18.dp, bottomEnd = 18.dp),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                SelectionContainer {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AiAssistantBubbleGroup(
    message: AiChatMessage,
    members: List<MemberEntity>,
    billingConfigs: List<BillingConfigWithRules>,
    onConfirmDraft: (AiBillDraft) -> Unit,
    onDismissDraft: (AiBillDraft) -> Unit,
    onConfirmAll: () -> Unit,
    onEditSegments: (AiBillDraft) -> Unit,
    onPickMember: (AiBillDraft) -> Unit,
    onPickDate: (AiBillDraft) -> Unit,
    onEditWalkInName: (AiBillDraft) -> Unit,
    onToggleWalkIn: (AiBillDraft) -> Unit,
    onToggleAddon: (AiBillDraft, String) -> Unit,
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
                SelectionContainer {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        message.queryCard?.let { card ->
            AiQueryResultCard(card = card)
        }

        message.drafts.forEach { draft ->
            AiBillDraftCard(
                draft = draft,
                members = members,
                billingConfigs = billingConfigs,
                onConfirm = { onConfirmDraft(draft) },
                onDismiss = { onDismissDraft(draft) },
                onEditSegments = { onEditSegments(draft) },
                onPickMember = { onPickMember(draft) },
                onPickDate = { onPickDate(draft) },
                onEditWalkInName = { onEditWalkInName(draft) },
                onToggleWalkIn = { onToggleWalkIn(draft) },
                onToggleAddon = { addonName -> onToggleAddon(draft, addonName) },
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
        SelectionContainer {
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiBillDraftCard(
    draft: AiBillDraft,
    members: List<MemberEntity>,
    billingConfigs: List<BillingConfigWithRules>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    onEditSegments: () -> Unit,
    onPickMember: () -> Unit,
    onPickDate: () -> Unit,
    onEditWalkInName: () -> Unit,
    onToggleWalkIn: () -> Unit,
    onToggleAddon: (String) -> Unit,
    onTogglePaymentMode: (String) -> Unit,
    onEditAmount: () -> Unit,
    onPreviewTrace: () -> Unit
) {
    val timeFmt = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val dateFmt = remember { DateTimeFormatter.ofPattern("MM-dd") }
    val isPending = draft.status == AiDraftStatus.PENDING_VERIFY
    val isConfirmed = draft.status == AiDraftStatus.CONFIRMED
    val hasMissing = isPending && draft.hasMissingFields

    val softWarnTint = Color(0xFFB45309)

    // Keep rule & addon previews fresh even when displaying historical drafts hydrated from Room
    val displayDraft = remember(draft, billingConfigs) {
        if (draft.kind == AiDraftKind.PLAY_CONSUME && draft.segments.isNotEmpty() &&
            (draft.segments.any { it.billingSegments.isEmpty() } || (draft.selectedAddonNames.isNotEmpty() && draft.addonSegments.isEmpty()))
        ) {
            AiDraftCalculator.recalculatePlayDraft(draft, billingConfigs, preserveCustomAmount = true)
        } else {
            draft
        }
    }
    val availableAddons = remember(displayDraft.segments, billingConfigs) {
        AiDraftCalculator.resolveAvailableAddons(displayDraft.segments, billingConfigs)
    }

    val billDate = displayDraft.effectiveBillDate
    val today = remember { LocalDate.now() }
    val dateBadgeLabel = when (billDate) {
        today -> "今日"
        today.minusDays(1) -> "昨日"
        else -> billDate.format(dateFmt)
    }
    val showDatePrefix = billDate != today || displayDraft.segments.any { it.startTime.toLocalDate() != billDate || it.endTime.toLocalDate() != billDate }

    val borderColor = when (displayDraft.status) {
        AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.5f)
        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.outlineVariant
        AiDraftStatus.PENDING_VERIFY -> if (!hasMissing) PrimaryBlue.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline
    }

    // animateSize = false avoids jarring abrupt shrinking/jumping while checking off fields
    LedgerCard(
        animateSize = false,
        borderColor = borderColor,
        containerColor = when (displayDraft.status) {
            AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.04f)
            AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            AiDraftStatus.PENDING_VERIFY -> MaterialTheme.colorScheme.surface
        }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header: Type + Date Picker Pill + Single Calm Status Badge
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
                        text = displayDraft.kind.label,
                        containerColor = if (displayDraft.kind == AiDraftKind.RECHARGE) {
                            IncomeGreen.copy(alpha = 0.14f)
                        } else {
                            ExpenseOrange.copy(alpha = 0.14f)
                        },
                        contentColor = if (displayDraft.kind == AiDraftKind.RECHARGE) IncomeGreen else ExpenseOrange
                    )
                    Surface(
                        onClick = { if (isPending) onPickDate() },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "账单日期",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = dateBadgeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                StatusPill(
                    text = when (displayDraft.status) {
                        AiDraftStatus.PENDING_VERIFY -> if (hasMissing) "待确认 ${displayDraft.missingFields.size} 项" else "可入账"
                        AiDraftStatus.CONFIRMED -> "已入账 ✓"
                        AiDraftStatus.DISMISSED -> "已忽略"
                    },
                    containerColor = when (displayDraft.status) {
                        AiDraftStatus.PENDING_VERIFY -> if (hasMissing) softWarnTint.copy(alpha = 0.1f) else PrimaryBlue.copy(alpha = 0.12f)
                        AiDraftStatus.CONFIRMED -> IncomeGreen.copy(alpha = 0.14f)
                        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = when (displayDraft.status) {
                        AiDraftStatus.PENDING_VERIFY -> if (hasMissing) softWarnTint else PrimaryBlue
                        AiDraftStatus.CONFIRMED -> IncomeGreen
                        AiDraftStatus.DISMISSED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Customer Row — calm neutral container, stable height while confirming in place
            val walkInConfirmed = !displayDraft.isMatchedMember && displayDraft.isCustomerConfirmed && displayDraft.createWalkInIfUnmatched
            Surface(
                onClick = { if (isPending) onPickMember() },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                border = if (isPending) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = if (displayDraft.isMatchedMember || walkInConfirmed) {
                                    PrimaryBlue
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = displayDraft.displayCustomerName.ifBlank { "未命名客户" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = when {
                                        displayDraft.isMatchedMember ->
                                            "已匹配成员 · 余额 ${Formatters.formatCents(displayDraft.memberBalanceCents)}"
                                        displayDraft.displayCustomerName.isBlank() ->
                                            "点右侧选人或输入新临时客"
                                        walkInConfirmed ->
                                            "已确认为新临时客 · 入账时自动建档"
                                        else ->
                                            "库内未匹配 · 可点下方按临时客或选人"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (!displayDraft.isMatchedMember && !walkInConfirmed) {
                                        softWarnTint
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        if (isPending) {
                            Surface(
                                onClick = onPickMember,
                                shape = RoundedCornerShape(999.dp),
                                color = PrimaryBlue.copy(alpha = 0.1f),
                                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.3f))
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
                                        text = if (displayDraft.isMatchedMember) "换人" else "选人",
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

                    if (isPending && !displayDraft.isMatchedMember) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (displayDraft.displayCustomerName.isBlank()) {
                                FilterChip(
                                    selected = false,
                                    onClick = onEditWalkInName,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = { Text("输入临时客姓名", style = MaterialTheme.typography.labelSmall) }
                                )
                            } else {
                                FilterChip(
                                    selected = walkInConfirmed,
                                    onClick = onToggleWalkIn,
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (walkInConfirmed) Icons.Default.CheckCircle else Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = if (walkInConfirmed) "已按新临时客" else "确认为新临时客",
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Play segments + triggered Time-Period Price Rule Breakdown + Inline Add-ons
            if (displayDraft.kind == AiDraftKind.PLAY_CONSUME && displayDraft.segments.isNotEmpty()) {
                val hasOverlap = AiDraftValidator.hasOverlappingSegments(displayDraft.segments)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (displayDraft.segments.size > 1) {
                                "分段游玩 (${displayDraft.segments.size}段 · 实玩${Formatters.formatDuration(displayDraft.totalPlayMinutes)})"
                            } else {
                                "游玩明细 (实玩${Formatters.formatDuration(displayDraft.totalPlayMinutes)})"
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

                    if (hasOverlap) {
                        Text(
                            text = "相邻时段有重叠，请点「编辑分段」修正起止时间",
                            style = MaterialTheme.typography.labelSmall,
                            color = softWarnTint,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    displayDraft.segments.forEachIndexed { idx, seg ->
                        val prevSeg = displayDraft.segments.getOrNull(idx - 1)
                        val gapMins = prevSeg?.let {
                            ChronoUnit.MINUTES.between(it.endTime, seg.startTime)
                        }
                        if (gapMins != null && gapMins != 0L) {
                            Text(
                                text = if (gapMins > 0L) {
                                    "  ↳ 中间间隔 ${Formatters.formatDuration(gapMins.toInt())}（不计费）"
                                } else {
                                    "  ↳ 与段$idx 重叠 ${Formatters.formatDuration((-gapMins).toInt())}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (gapMins > 0L) SecondaryTeal else softWarnTint
                            )
                        }

                        val segTimeText = if (seg.isTimeConfirmed) {
                            val sPrefix = if (showDatePrefix) "${seg.startTime.format(dateFmt)} " else ""
                            val ePrefix = if (seg.endTime.toLocalDate() != seg.startTime.toLocalDate()) {
                                "${seg.endTime.format(dateFmt)} "
                            } else ""
                            "$sPrefix${seg.startTime.format(timeFmt)}-${ePrefix}${seg.endTime.format(timeFmt)}"
                        } else {
                            "设置时间"
                        }

                        Surface(
                            onClick = { if (isPending) onEditSegments() },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.34f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                        Text(
                                            text = "段${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrimaryBlue,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = segTimeText,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = if (seg.isTimeConfirmed) MaterialTheme.colorScheme.onSurface else PrimaryBlue
                                        )
                                        StatusPill(
                                            text = if (seg.isConfigConfirmed) seg.configName else "选方案",
                                            containerColor = if (seg.isConfigConfirmed) {
                                                SecondaryTeal.copy(alpha = 0.14f)
                                            } else {
                                                PrimaryBlue.copy(alpha = 0.12f)
                                            },
                                            contentColor = if (seg.isConfigConfirmed) SecondaryTeal else PrimaryBlue
                                        )
                                    }
                                    Text(
                                        text = if (seg.isTimeConfirmed) Formatters.formatCents(seg.baseAmountCents) else "--",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                // Show exact unit rounding + triggered time-period rules (e.g., 凌晨场/晚场/默认时段)
                                if (seg.isTimeConfirmed && seg.billingSegments.isNotEmpty()) {
                                    if (seg.billedMinutes > 0 && seg.billedMinutes != seg.actualMinutes) {
                                        Text(
                                            text = "实玩 ${seg.actualMinutes} 分钟 → 计费取整 ${seg.billedMinutes} 分钟",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    seg.billingSegments.forEach { ruleSeg ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "· ${ruleSeg.label} ${ruleSeg.rangeText} (${ruleSeg.minutes}分 × ${Formatters.formatCents(ruleSeg.hourlyPriceCents)}/h)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = Formatters.formatCents(ruleSeg.amountCents),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Inline Order Add-ons section (direct toggle + exact trigger breakdown)
                    if (availableAddons.isNotEmpty() || displayDraft.selectedAddonNames.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "整单附加项",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "+${Formatters.formatCents(displayDraft.addonTotalCents)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (displayDraft.addonTotalCents > 0L) SecondaryTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (isPending && availableAddons.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        availableAddons.forEach { addon ->
                                            val checked = addon.name in displayDraft.selectedAddonNames
                                            val rangeTag = if (addon.hasTimeRange) {
                                                " ${BillingCalculator.formatMinute(addon.startMinuteOfDay)}~${BillingCalculator.formatMinute(addon.endMinuteOfDay)}"
                                            } else ""
                                            FilterChip(
                                                selected = checked,
                                                onClick = { onToggleAddon(addon.name) },
                                                label = {
                                                    Text(
                                                        text = "${addon.name}(+${Formatters.formatCents(addon.extraHourlyPriceCents)}/h$rangeTag)",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }

                                displayDraft.selectedAddonNames.forEach { addonName ->
                                    val matchedSeg = displayDraft.addonSegments.firstOrNull {
                                        it.label.removePrefix("[附加]").trim() == addonName
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (matchedSeg != null) {
                                                "+ $addonName ${matchedSeg.rangeText} (${matchedSeg.minutes}分 × ${Formatters.formatCents(matchedSeg.hourlyPriceCents)}/h)"
                                            } else {
                                                "+ $addonName · 当前游玩时段未触发 (0分)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (matchedSeg != null) SecondaryTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (matchedSeg != null) "+${Formatters.formatCents(matchedSeg.amountCents)}" else "¥0.00",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (matchedSeg != null) SecondaryTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (displayDraft.kind == AiDraftKind.RECHARGE && displayDraft.giftCents > 0) {
                Text(
                    text = "充值赠送：+${Formatters.formatCents(displayDraft.giftCents)}（实际到账 ${Formatters.formatCents(displayDraft.finalAmountCents + displayDraft.giftCents)}）",
                    style = MaterialTheme.typography.bodySmall,
                    color = IncomeGreen,
                    fontWeight = FontWeight.Medium
                )
            }

            // Payment mode row (static single-line header — ZERO vertical jump when clicked)
            if (displayDraft.kind != AiDraftKind.RECHARGE) {
                if (isPending) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val matchedMember = displayDraft.matchedMemberId?.let { mId ->
                            members.firstOrNull { it.id == mId }
                        }
                        val canCombined = displayDraft.isMatchedMember &&
                            matchedMember != null &&
                            matchedMember.balanceCents > 0L &&
                            displayDraft.finalAmountCents > matchedMember.balanceCents
                        val modeLabel = when (displayDraft.paymentMode) {
                            PaymentMode.DIRECT_PAY -> "当场现结"
                            PaymentMode.COMBINED -> if (canCombined) {
                                "组合(余${Formatters.formatCents(matchedMember!!.balanceCents)}+现${Formatters.formatCents(displayDraft.finalAmountCents - matchedMember.balanceCents)})"
                            } else {
                                "组合支付"
                            }
                            else -> "扣余额"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "结算方式",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (displayDraft.isPaymentModeConfirmed) {
                                    "已确认 · $modeLabel"
                                } else {
                                    "请点选确认"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (displayDraft.isPaymentModeConfirmed) SecondaryTeal else softWarnTint
                            )
                        }
                        if (canCombined) {
                            SegmentedPillBar(
                                options = listOf("扣余额", "组合支付", "当场现结"),
                                selectedIndex = when (displayDraft.paymentMode) {
                                    PaymentMode.COMBINED -> 1
                                    PaymentMode.DIRECT_PAY -> 2
                                    else -> 0
                                },
                                onSelect = { idx ->
                                    onTogglePaymentMode(
                                        when (idx) {
                                            1 -> PaymentMode.COMBINED
                                            2 -> PaymentMode.DIRECT_PAY
                                            else -> PaymentMode.BALANCE
                                        }
                                    )
                                }
                            )
                        } else {
                            SegmentedPillBar(
                                options = listOf("扣余额", "当场现结"),
                                selectedIndex = if (displayDraft.paymentMode == PaymentMode.DIRECT_PAY) 1 else 0,
                                onSelect = { idx ->
                                    onTogglePaymentMode(if (idx == 1) PaymentMode.DIRECT_PAY else PaymentMode.BALANCE)
                                }
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "结算方式",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        StatusPill(
                            text = when (displayDraft.paymentMode) {
                                PaymentMode.DIRECT_PAY -> "当场现结"
                                PaymentMode.COMBINED -> "组合支付"
                                else -> "扣余额"
                            },
                            containerColor = SecondaryTeal.copy(alpha = 0.14f),
                            contentColor = SecondaryTeal
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (displayDraft.kind == AiDraftKind.RECHARGE) "实收充值金额" else "结算金额",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (isPending) Modifier.clickable(onClick = onEditAmount) else Modifier
                ) {
                    Text(
                        text = if (!displayDraft.isAmountConfirmed && displayDraft.finalAmountCents <= 0L) {
                            "点击输入金额"
                        } else {
                            Formatters.formatCents(displayDraft.finalAmountCents)
                        },
                        style = if (!displayDraft.isAmountConfirmed && displayDraft.finalAmountCents <= 0L) {
                            MaterialTheme.typography.titleMedium
                        } else {
                            MaterialTheme.typography.titleLarge
                        },
                        fontWeight = FontWeight.Bold,
                        color = when {
                            !displayDraft.isAmountConfirmed -> softWarnTint
                            displayDraft.kind == AiDraftKind.RECHARGE -> IncomeGreen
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
                        onClick = { onPreviewTrace() },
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

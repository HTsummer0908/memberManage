package com.membermanage.app.data.ai

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.ui.ai.AiAuditReport
import com.membermanage.app.ui.ai.AiBillDraft
import com.membermanage.app.ui.ai.AiChatMessage
import com.membermanage.app.ui.ai.AiDraftCalculator
import com.membermanage.app.ui.ai.AiDraftKind
import com.membermanage.app.ui.ai.AiDraftValidator
import com.membermanage.app.ui.ai.AiInputSignals
import com.membermanage.app.ui.ai.AiMessageRole
import com.membermanage.app.ui.ai.AiMissingField
import com.membermanage.app.ui.ai.AiPlaySegmentDraft
import com.membermanage.app.ui.ai.AiProviderConfig
import com.membermanage.app.ui.ai.AiQueryMetric
import com.membermanage.app.ui.ai.AiQuerySummaryCard
import com.membermanage.app.ui.ai.AiTextNormalizer
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatCompletionMessage>,
    val temperature: Double = 0.1,
    val max_tokens: Int = 1600
)

@Serializable
private data class ChatCompletionMessage(
    val role: String,
    val content: String
)

@Serializable
private data class ChatCompletionResponse(
    val choices: List<ChatChoice> = emptyList(),
    val error: ApiErrorBody? = null
)

@Serializable
private data class ChatChoice(
    val message: ChatCompletionMessage? = null
)

@Serializable
private data class ApiErrorBody(
    val message: String = ""
)

@Serializable
internal data class LlmStructuredReply(
    val intent: String = "bookkeeping", // "bookkeeping" | "query" | "chat"
    val reply: String = "",
    val queryPeriod: String = "today", // "today" | "week" | "month"
    val queryMemberName: String = "",
    val items: List<LlmBookkeepingItem> = emptyList()
)

@Serializable
internal data class LlmBookkeepingItem(
    val kind: String = "PLAY_CONSUME", // "PLAY_CONSUME" | "RECHARGE" | "MANUAL_CONSUME"
    val customerName: String = "",
    val customerWalkInConfirmed: Boolean = false,
    val occurredDate: String = "", // "YYYY-MM-DD"
    val paymentMode: String = "", // "BALANCE" | "DIRECT_PAY" | ""
    val paymentModeProvided: Boolean = false,
    val amountYuan: Double = 0.0,
    val amountProvided: Boolean = false,
    val giftYuan: Double = 0.0,
    val note: String = "",
    val sourceQuote: String = "",
    val addons: List<String> = emptyList(),
    val segments: List<LlmPlaySegment> = emptyList()
)

@Serializable
internal data class LlmPlaySegment(
    val startTime: String = "", // "YYYY-MM-DD HH:mm"
    val endTime: String = "",
    val configName: String = "",
    val sourceQuote: String = "",
    val isContiguousFromPrev: Boolean = false,
    val timeProvided: Boolean = false,
    val configProvided: Boolean = false
)

class AiLlmClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val clockFormatter = DateTimeFormatter.ofPattern("HH:mm")

    suspend fun testConnection(config: AiProviderConfig): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = config.baseUrl.trim().trimEnd('/')
            val apiKey = config.apiKey.trim()
            val model = config.model.trim()
            if (baseUrl.isBlank()) throw IllegalArgumentException("请填写 Base URL")
            if (model.isBlank()) throw IllegalArgumentException("请填写 Model 名称")
            if (apiKey.isBlank()) throw IllegalArgumentException("请填写 API Key")

            val reqBody = json.encodeToString(
                ChatCompletionRequest(
                    model = model,
                    messages = listOf(ChatCompletionMessage("user", "ping")),
                    temperature = 0.0,
                    max_tokens = 4
                )
            )
            postChatCompletions(baseUrl, apiKey, reqBody)
            "连接成功：${config.preset.displayName} / $model"
        }
    }

    /**
     * Complete 5-stage closed-loop natural-language bookkeeping pipeline:
     * 1. Deterministic regex/Chinese-numeral pre-check ([AiTextNormalizer] + [AiDraftValidator])
     * 2. LLM structured slot extraction (no silent defaults, full rules/addons context)
     * 3. Deterministic verification + local billing computation ([AiDraftValidator.auditConsistency])
     * 4. Automatic AI Repair Pass if local regex detects segment timestamp/overlap discrepancies
     * 5. AI Clarification Pass if required bookkeeping fields are still missing
     */
    suspend fun processWithLlm(
        config: AiProviderConfig,
        userText: String,
        history: List<AiChatMessage>,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        transactions: List<TransactionWithMember>,
        pendingIncompleteDrafts: List<AiBillDraft> = emptyList(),
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Result<AiChatMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val baseUrl = config.baseUrl.trim().trimEnd('/')
            val apiKey = config.apiKey.trim()
            val model = config.model.trim()
            if (baseUrl.isBlank() || apiKey.isBlank() || model.isBlank()) {
                throw IllegalStateException("请先在右上角设置中配置 API Key")
            }

            // Stage 1: Analyze ONLY the current user message accurately, plus a combined-fragment check if pending exists
            val currentSignals = AiDraftValidator.inspectInputSignals(
                rawText = userText,
                members = members,
                billingConfigs = billingConfigs,
                now = now
            )

            val systemPrompt = buildSystemPrompt(
                members = members,
                billingConfigs = billingConfigs,
                signals = currentSignals,
                pendingIncompleteDrafts = pendingIncompleteDrafts,
                now = now
            )

            val recentHistory = history.takeLast(6).map { msg ->
                val role = if (msg.role == AiMessageRole.USER) "user" else "assistant"
                ChatCompletionMessage(role, msg.text)
            }

            val requestMessages = buildList {
                add(ChatCompletionMessage("system", systemPrompt))
                addAll(recentHistory)
                add(ChatCompletionMessage("user", userText))
            }

            // Stage 2: Extract structured JSON
            val rawResponse = postChatCompletions(
                baseUrl = baseUrl,
                apiKey = apiKey,
                bodyJson = json.encodeToString(
                    ChatCompletionRequest(
                        model = model,
                        messages = requestMessages,
                        temperature = 0.1,
                        max_tokens = 1600
                    )
                )
            )

            val parsedChat = json.decodeFromString<ChatCompletionResponse>(rawResponse)
            if (parsedChat.error != null && parsedChat.error.message.isNotBlank()) {
                throw IllegalStateException(parsedChat.error.message)
            }
            val content = parsedChat.choices.firstOrNull()?.message?.content?.trim().orEmpty()
            if (content.isBlank()) {
                throw IllegalStateException("模型未返回有效内容")
            }

            var structured = decodeStructuredReply(content)
            var (draftMessage, auditReport) = convertAndAudit(
                structured = structured,
                userText = userText,
                members = members,
                billingConfigs = billingConfigs,
                transactions = transactions,
                signals = currentSignals,
                pendingIncompleteDrafts = pendingIncompleteDrafts,
                now = now,
                zoneId = zoneId
            )

            // Stage 4: Closed-loop AI Repair Pass if local regex caught timestamp/overlap discrepancies
            if (auditReport.hasAnomalies && !structured.intent.equals("query", ignoreCase = true)) {
                val repairedRaw = repairExtractionWithLlm(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    model = model,
                    systemPrompt = systemPrompt,
                    userText = userText,
                    previousJsonContent = extractJsonObject(content),
                    anomalies = auditReport.anomalies
                )
                if (!repairedRaw.isNullOrBlank()) {
                    val repairedStructured = decodeStructuredReply(repairedRaw)
                    if (repairedStructured.items.isNotEmpty()) {
                        structured = repairedStructured
                        val repairedResult = convertAndAudit(
                            structured = structured,
                            userText = userText,
                            members = members,
                            billingConfigs = billingConfigs,
                            transactions = transactions,
                            signals = currentSignals,
                            pendingIncompleteDrafts = pendingIncompleteDrafts,
                            now = now,
                            zoneId = zoneId
                        )
                        draftMessage = repairedResult.first
                        auditReport = repairedResult.second
                    }
                }
            }

            // Stage 4b: Safety guard — if overlap still persists after repair, force PLAY_TIME unconfirmed
            if (auditReport.hasAnomalies) {
                val guardedDrafts = draftMessage.drafts.map { d ->
                    if (d.kind == AiDraftKind.PLAY_CONSUME && AiDraftValidator.hasOverlappingSegments(d.segments)) {
                        AiDraftValidator.revalidateDraft(d.copy(segments = d.segments.map { it.copy(isTimeConfirmed = false) }))
                    } else d
                }
                draftMessage = draftMessage.copy(drafts = guardedDrafts)
            }

            // Stage 5: Targeted AI Clarification Organizer when required fields remain unconfirmed
            if (draftMessage.drafts.any { it.hasMissingFields }) {
                val effectiveSourceText = draftMessage.drafts.joinToString("；") { it.sourceSnippet.ifBlank { userText } }
                val aiClarifiedText = clarifyMissingFieldsWithLlm(
                    baseUrl = baseUrl,
                    apiKey = apiKey,
                    model = model,
                    rawUserText = effectiveSourceText,
                    drafts = draftMessage.drafts,
                    billingConfigs = billingConfigs
                )
                if (!aiClarifiedText.isNullOrBlank()) {
                    return@runCatching draftMessage.copy(text = aiClarifiedText)
                }
            }

            draftMessage
        }
    }

    private fun repairExtractionWithLlm(
        baseUrl: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        userText: String,
        previousJsonContent: String,
        anomalies: List<String>
    ): String? {
        val repairPrompt = """
            你刚才从用户输入「$userText」提取的 JSON 如下：
            $previousJsonContent

            本地规则与正则核查发现以下问题：
            ${anomalies.joinToString("\n") { "- $it" }}

            请你严格对照用户原话中的每一个时间点、间断休息与模式名称，重新修正并只输出最终完整的 JSON（禁止修改用户原话中明确指出的开始/结束时间点，也禁止把两段之间的空档休息强行接上或把短于30分钟的时长拉长）。
        """.trimIndent()

        return runCatching {
            val raw = postChatCompletions(
                baseUrl = baseUrl,
                apiKey = apiKey,
                bodyJson = json.encodeToString(
                    ChatCompletionRequest(
                        model = model,
                        messages = listOf(
                            ChatCompletionMessage("system", systemPrompt),
                            ChatCompletionMessage("user", repairPrompt)
                        ),
                        temperature = 0.0,
                        max_tokens = 1600
                    )
                )
            )
            json.decodeFromString<ChatCompletionResponse>(raw)
                .choices.firstOrNull()?.message?.content?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    private fun clarifyMissingFieldsWithLlm(
        baseUrl: String,
        apiKey: String,
        model: String,
        rawUserText: String,
        drafts: List<AiBillDraft>,
        billingConfigs: List<BillingConfigWithRules>
    ): String? {
        val gapSummary = AiDraftValidator.buildClarificationSummary(drafts, billingConfigs)
        if (gapSummary.isBlank()) return null

        val draftStateDesc = drafts.mapIndexed { idx, d ->
            val missingLabels = d.missingFields.mapNotNull { AiMissingField.fromKey(it)?.label }
            val segDesc = if (d.segments.isNotEmpty()) {
                d.segments.joinToString("；") { s ->
                    val tOk = if (s.isTimeConfirmed) "${s.startTime.format(clockFormatter)}~${s.endTime.format(clockFormatter)}" else "时间未定"
                    val cOk = if (s.isConfigConfirmed) s.configName else "模式未定"
                    val ruleHint = if (s.billingSegments.isNotEmpty()) {
                        "[" + s.billingSegments.joinToString("+") { it.label } + " ¥${Formatters.formatCentsInput(s.baseAmountCents)}]"
                    } else ""
                    "$cOk($tOk$ruleHint)"
                }
            } else {
                "金额 ¥${Formatters.formatCentsInput(d.finalAmountCents)}"
            }
            val addonDesc = if (d.selectedAddonNames.isNotEmpty()) "，附加项=${d.selectedAddonNames.joinToString("、")}" else ""
            "${idx + 1}. 类型=${d.kind.label}, 客户=${d.displayCustomerName.ifBlank { "未确定" }}, 已有=$segDesc$addonDesc, 缺失=${missingLabels.joinToString("、")}"
        }.joinToString("\n")

        val prompt = """
            你是严谨的门店记账审核助手。完整上下文：「$rawUserText」
            经系统规则核查后，以下记账草稿仍缺少必填信息：
            $draftStateDesc

            本地规则缺失清单：
            $gapSummary

            请你用简洁、自然的中文向店长一次性列出「已精准识别的内容（包括客户、各游玩起止时段、方案与附加项）」和「还需补充/确认的必填项」，方便店长直接回复补全或点下方卡片快速操作。不要输出 JSON，不超过 150 字。
        """.trimIndent()

        return runCatching {
            val raw = postChatCompletions(
                baseUrl = baseUrl,
                apiKey = apiKey,
                bodyJson = json.encodeToString(
                    ChatCompletionRequest(
                        model = model,
                        messages = listOf(ChatCompletionMessage("user", prompt)),
                        temperature = 0.2,
                        max_tokens = 320
                    )
                )
            )
            json.decodeFromString<ChatCompletionResponse>(raw)
                .choices.firstOrNull()?.message?.content?.trim()
                ?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    internal fun decodeStructuredReply(rawContent: String): LlmStructuredReply {
        val cleaned = extractJsonObject(rawContent)
        return runCatching {
            json.decodeFromString<LlmStructuredReply>(cleaned)
        }.getOrElse {
            LlmStructuredReply(
                intent = "chat",
                reply = rawContent.trim()
            )
        }
    }

    internal fun convertStructuredReplyToChatMessage(
        structured: LlmStructuredReply,
        rawUserText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        transactions: List<TransactionWithMember>,
        signals: AiInputSignals = AiDraftValidator.inspectInputSignals(rawUserText, members, billingConfigs),
        pendingIncompleteDrafts: List<AiBillDraft> = emptyList(),
        now: LocalDateTime,
        zoneId: ZoneId
    ): AiChatMessage {
        return convertAndAudit(
            structured = structured,
            userText = rawUserText,
            members = members,
            billingConfigs = billingConfigs,
            transactions = transactions,
            signals = signals,
            pendingIncompleteDrafts = pendingIncompleteDrafts,
            now = now,
            zoneId = zoneId
        ).first
    }

    private fun convertAndAudit(
        structured: LlmStructuredReply,
        userText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        transactions: List<TransactionWithMember>,
        signals: AiInputSignals,
        pendingIncompleteDrafts: List<AiBillDraft>,
        now: LocalDateTime,
        zoneId: ZoneId
    ): Pair<AiChatMessage, AiAuditReport> {
        if (structured.intent.equals("query", ignoreCase = true)) {
            val queryMsg = buildLocalQueryReply(
                period = structured.queryPeriod,
                memberHint = structured.queryMemberName,
                llmReply = structured.reply,
                members = members,
                transactions = transactions,
                now = now,
                zoneId = zoneId
            )
            return queryMsg to AiAuditReport(emptyList(), emptyList())
        }

        if (structured.items.isEmpty()) {
            val emptyMsg = AiChatMessage(
                id = UUID.randomUUID().toString(),
                role = AiMessageRole.ASSISTANT,
                text = structured.reply.ifBlank { "未能识别出明确的记账明细，请补充客户、项目或时间段。" }
            )
            return emptyMsg to AiAuditReport(emptyList(), emptyList())
        }

        val rawDrafts = structured.items.mapIndexed { index, item ->
            val pendingMatch = findMatchingPendingDraft(item, index, pendingIncompleteDrafts, members)
            val effectiveSignals = if (pendingMatch != null && pendingMatch.sourceSnippet.isNotBlank()) {
                AiDraftValidator.inspectInputSignals(
                    rawText = "${pendingMatch.sourceSnippet}；$userText",
                    members = members,
                    billingConfigs = billingConfigs,
                    now = now
                )
            } else {
                signals
            }
            mapItemToDraft(
                item = item,
                rawUserText = userText,
                members = members,
                billingConfigs = billingConfigs,
                signals = effectiveSignals,
                pendingFallback = pendingMatch,
                now = now
            )
        }

        val auditReport = AiDraftValidator.auditConsistency(rawDrafts, signals)
        val drafts = auditReport.drafts

        val hasIncomplete = drafts.any { it.hasMissingFields }
        val replyText = if (hasIncomplete) {
            AiDraftValidator.buildClarificationSummary(drafts, billingConfigs)
        } else {
            structured.reply.ifBlank {
                buildString {
                    append("已识别 ${drafts.size} 笔完整记录")
                    if (drafts.any { it.kind == AiDraftKind.PLAY_CONSUME && it.segments.size > 1 }) {
                        append("（含分段/交叉模式）")
                    }
                    append("，请核对时段与金额后确认入账。")
                }
            }
        }

        val msg = AiChatMessage(
            id = UUID.randomUUID().toString(),
            role = AiMessageRole.ASSISTANT,
            text = replyText,
            drafts = drafts
        )
        return msg to auditReport
    }

    private fun findMatchingPendingDraft(
        item: LlmBookkeepingItem,
        index: Int,
        pendingIncompleteDrafts: List<AiBillDraft>,
        members: List<MemberEntity>
    ): AiBillDraft? {
        if (pendingIncompleteDrafts.isEmpty()) return null
        val itemCustomer = item.customerName.trim()
        if (itemCustomer.isNotBlank()) {
            val resolvedMember = members.firstOrNull { it.name.equals(itemCustomer, ignoreCase = true) }
            val byCustomer = pendingIncompleteDrafts.firstOrNull { p ->
                (resolvedMember != null && p.matchedMemberId == resolvedMember.id) ||
                    p.displayCustomerName.equals(itemCustomer, ignoreCase = true)
            }
            if (byCustomer != null) return byCustomer
            // If item explicitly names a DIFFERENT customer than a single pending draft, do not merge them!
            if (pendingIncompleteDrafts.size == 1) {
                val p = pendingIncompleteDrafts.first()
                if (p.displayCustomerName.isNotBlank() &&
                    !p.displayCustomerName.equals(itemCustomer, ignoreCase = true)
                ) {
                    return null
                }
            }
        }
        return pendingIncompleteDrafts.getOrNull(index)
    }

    private fun mapItemToDraft(
        item: LlmBookkeepingItem,
        rawUserText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        signals: AiInputSignals,
        pendingFallback: AiBillDraft?,
        now: LocalDateTime
    ): AiBillDraft {
        val rawName = item.customerName.trim().ifBlank { pendingFallback?.displayCustomerName.orEmpty() }
        val matchedMember = members.firstOrNull { it.name.equals(rawName, ignoreCase = true) }
            ?: members.filter { it.name.isNotBlank() && rawName.contains(it.name, ignoreCase = true) }
                .maxByOrNull { it.name.length }

        val kind = when (item.kind.uppercase()) {
            "RECHARGE" -> AiDraftKind.RECHARGE
            "MANUAL_CONSUME" -> AiDraftKind.MANUAL_CONSUME
            else -> AiDraftKind.PLAY_CONSUME
        }

        val effectiveSourceSnippet = buildString {
            if (pendingFallback != null && pendingFallback.sourceSnippet.isNotBlank()) {
                append(pendingFallback.sourceSnippet)
                append("；")
            }
            append(item.sourceQuote.trim().ifBlank { rawUserText })
        }

        val isCustomerConfirmed = matchedMember != null ||
            item.customerWalkInConfirmed ||
            signals.hasExplicitWalkInHint ||
            (pendingFallback?.isCustomerConfirmed == true)

        val paymentModeConfirmed = (item.paymentModeProvided && signals.hasExplicitPaymentMode) ||
            signals.hasExplicitPaymentMode ||
            (pendingFallback?.isPaymentModeConfirmed == true)

        val paymentMode = when {
            kind == AiDraftKind.RECHARGE -> PaymentMode.DIRECT_PAY
            item.paymentMode.equals("DIRECT_PAY", ignoreCase = true) -> PaymentMode.DIRECT_PAY
            item.paymentMode.equals("BALANCE", ignoreCase = true) -> PaymentMode.BALANCE
            pendingFallback != null && pendingFallback.isPaymentModeConfirmed -> pendingFallback.paymentMode
            matchedMember != null -> PaymentMode.BALANCE
            else -> PaymentMode.DIRECT_PAY
        }

        val itemDateFromQuote = item.sourceQuote.takeIf { it.isNotBlank() }?.let { q ->
            val (d, explicit) = AiTextNormalizer.extractExplicitDate(q, now)
            if (explicit) d else null
        }
        val llmDate = parseLocalDate(item.occurredDate)
        val resolvedDate = itemDateFromQuote
            ?: llmDate
            ?: if (signals.hasExplicitDate) signals.detectedDate else (pendingFallback?.effectiveBillDate ?: now.toLocalDate())
        val resolvedOccurredAt = LocalDateTime.of(resolvedDate, now.toLocalTime())

        val rawDraft = when (kind) {
            AiDraftKind.RECHARGE -> {
                val amountConfirmed = (item.amountProvided && signals.hasAmountSignal && item.amountYuan > 0.0) ||
                    (pendingFallback?.kind == AiDraftKind.RECHARGE && pendingFallback.isAmountConfirmed)
                val cents = if (item.amountYuan > 0.0 && signals.hasAmountSignal) {
                    (item.amountYuan * 100).toLong()
                } else {
                    pendingFallback?.finalAmountCents ?: 0L
                }
                val giftCents = (item.giftYuan * 100).toLong().coerceAtLeast(0L)
                AiBillDraft(
                    id = UUID.randomUUID().toString(),
                    kind = AiDraftKind.RECHARGE,
                    matchedMemberId = matchedMember?.id,
                    displayCustomerName = matchedMember?.name ?: rawName,
                    isMatchedMember = matchedMember != null,
                    memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                    createWalkInIfUnmatched = matchedMember == null,
                    paymentMode = PaymentMode.DIRECT_PAY,
                    giftCents = giftCents,
                    calculatedAmountCents = cents,
                    finalAmountCents = cents,
                    note = item.note.trim(),
                    sourceSnippet = effectiveSourceSnippet,
                    isCustomerConfirmed = isCustomerConfirmed,
                    isPaymentModeConfirmed = true,
                    isAmountConfirmed = amountConfirmed && cents > 0L,
                    occurredAt = resolvedOccurredAt
                )
            }

            AiDraftKind.MANUAL_CONSUME -> {
                val amountConfirmed = (item.amountProvided && signals.hasAmountSignal && item.amountYuan > 0.0) ||
                    (pendingFallback?.kind == AiDraftKind.MANUAL_CONSUME && pendingFallback.isAmountConfirmed)
                val cents = if (item.amountYuan > 0.0 && signals.hasAmountSignal) {
                    (item.amountYuan * 100).toLong()
                } else {
                    pendingFallback?.finalAmountCents ?: 0L
                }
                AiBillDraft(
                    id = UUID.randomUUID().toString(),
                    kind = AiDraftKind.MANUAL_CONSUME,
                    matchedMemberId = matchedMember?.id,
                    displayCustomerName = matchedMember?.name ?: rawName,
                    isMatchedMember = matchedMember != null,
                    memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                    createWalkInIfUnmatched = matchedMember == null,
                    paymentMode = paymentMode,
                    calculatedAmountCents = cents,
                    finalAmountCents = cents,
                    note = item.note.trim(),
                    sourceSnippet = effectiveSourceSnippet,
                    isCustomerConfirmed = isCustomerConfirmed,
                    isPaymentModeConfirmed = paymentModeConfirmed,
                    isAmountConfirmed = amountConfirmed && cents > 0L,
                    occurredAt = resolvedOccurredAt
                )
            }

            AiDraftKind.PLAY_CONSUME -> {
                val singleConfigOnly = billingConfigs.size <= 1
                val resolvedSegments = mutableListOf<AiPlaySegmentDraft>()
                val fallbackAnchor = LocalDateTime.of(resolvedDate, now.toLocalTime())

                item.segments.forEachIndexed { idx, seg ->
                    val prevResolvedEnd = resolvedSegments.lastOrNull()?.endTime
                    val prevSeg = pendingFallback?.segments?.getOrNull(idx)
                    val parsedStart = parseLocalDateTime(seg.startTime, fallbackAnchor)
                    val parsedEnd = parseLocalDateTime(seg.endTime, fallbackAnchor)

                    val hasExactTiming = parsedStart != null && parsedEnd != null
                    val timeConfirmed = (seg.timeProvided && signals.hasAnyPlayTiming && hasExactTiming) ||
                        (prevSeg?.isTimeConfirmed == true && hasExactTiming)

                    // IMPORTANT: Preserve explicit parsedStart/parsedEnd verbatim (even when there is a rest gap
                    // between segments or duration < 30 minutes). Only link to prevResolvedEnd if start was omitted!
                    var start = parsedStart
                        ?: if (seg.isContiguousFromPrev && prevResolvedEnd != null) prevResolvedEnd
                        else prevSeg?.startTime
                        ?: fallbackAnchor.minusHours(1).withSecond(0).withNano(0)

                    var end = parsedEnd ?: prevSeg?.endTime ?: start.plusHours(1)
                    // Guard: if LLM kept today's date even though item explicitly belongs to a historical date
                    if (signals.hasExplicitDate && start.toLocalDate() == now.toLocalDate() && resolvedDate != now.toLocalDate()) {
                        val deltaDays = java.time.temporal.ChronoUnit.DAYS.between(start.toLocalDate(), resolvedDate)
                        start = start.plusDays(deltaDays)
                        end = end.plusDays(deltaDays)
                    }
                    if (!end.isAfter(start)) {
                        end = end.plusDays(1)
                    }

                    val matchedCfg = findConfigForLlmSegment(seg.configName, seg.sourceQuote, billingConfigs)
                    val configConfirmed = (seg.configProvided && matchedCfg != null && (signals.matchedConfigNames.isNotEmpty() || singleConfigOnly)) ||
                        (matchedCfg != null && signals.matchedConfigNames.any { it.equals(matchedCfg.config.name, ignoreCase = true) }) ||
                        singleConfigOnly ||
                        (prevSeg?.isConfigConfirmed == true)

                    val resolvedCfg = matchedCfg
                        ?: prevSeg?.let { p -> billingConfigs.firstOrNull { it.config.id == p.configId } }
                        ?: billingConfigs.firstOrNull { it.config.isDefault }
                        ?: billingConfigs.firstOrNull()

                    resolvedSegments.add(
                        AiPlaySegmentDraft(
                            id = UUID.randomUUID().toString(),
                            configId = resolvedCfg?.config?.id,
                            configName = resolvedCfg?.config?.name ?: seg.configName.ifBlank { "未指定模式" },
                            startTime = start,
                            endTime = end,
                            actualMinutes = 0,
                            billedMinutes = 0,
                            baseAmountCents = 0L,
                            isTimeConfirmed = timeConfirmed,
                            isConfigConfirmed = configConfirmed
                        )
                    )
                }

                val finalSegments = if (resolvedSegments.isNotEmpty()) {
                    resolvedSegments
                } else {
                    val cfg = billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()
                    val end = now.withSecond(0).withNano(0)
                    listOf(
                        AiPlaySegmentDraft(
                            id = UUID.randomUUID().toString(),
                            configId = cfg?.config?.id,
                            configName = cfg?.config?.name ?: "未指定模式",
                            startTime = end.minusHours(1),
                            endTime = end,
                            actualMinutes = 0,
                            billedMinutes = 0,
                            baseAmountCents = 0L,
                            isTimeConfirmed = false,
                            isConfigConfirmed = singleConfigOnly
                        )
                    )
                }

                val availableAddons = AiDraftCalculator.resolveAvailableAddons(finalSegments, billingConfigs)
                val llmMatchedAddons = item.addons.mapNotNull { requested ->
                    val req = requested.trim()
                    if (req.isEmpty()) null else availableAddons.firstOrNull { addon ->
                        addon.name.equals(req, ignoreCase = true) ||
                            addon.name.contains(req, ignoreCase = true) ||
                            req.contains(addon.name, ignoreCase = true) ||
                            AiTextNormalizer.matchesAddonName(req, addon.name)
                    }?.name
                }
                val segConfigIds = finalSegments.mapNotNull { it.configId }.toSet()
                val defaultAddons = billingConfigs
                    .filter { it.config.id in segConfigIds }
                    .flatMap { it.addons }
                    .filter { it.defaultEnabled }
                    .map { it.name }
                val prevAddons = pendingFallback?.selectedAddonNames.orEmpty()
                val combinedAddons = (llmMatchedAddons + signals.matchedAddonNames + defaultAddons + prevAddons)
                    .distinct()
                    .filter { name -> availableAddons.any { it.name == name } }
                    .filterNot { it in signals.negatedAddonNames }

                val baseDraft = AiBillDraft(
                    id = UUID.randomUUID().toString(),
                    kind = AiDraftKind.PLAY_CONSUME,
                    matchedMemberId = matchedMember?.id,
                    displayCustomerName = matchedMember?.name ?: rawName,
                    isMatchedMember = matchedMember != null,
                    memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                    createWalkInIfUnmatched = matchedMember == null,
                    paymentMode = paymentMode,
                    segments = finalSegments,
                    selectedAddonNames = combinedAddons,
                    calculatedAmountCents = 0L,
                    finalAmountCents = 0L,
                    note = item.note.trim(),
                    sourceSnippet = effectiveSourceSnippet,
                    isCustomerConfirmed = isCustomerConfirmed,
                    isPaymentModeConfirmed = paymentModeConfirmed,
                    isAmountConfirmed = true,
                    occurredAt = finalSegments.firstOrNull()?.startTime ?: resolvedOccurredAt
                )
                AiDraftCalculator.recalculatePlayDraft(baseDraft, billingConfigs)
            }
        }

        return AiDraftValidator.revalidateDraft(rawDraft)
    }

    private fun findConfigForLlmSegment(
        rawConfigName: String,
        sourceQuote: String,
        configs: List<BillingConfigWithRules>
    ): BillingConfigWithRules? {
        val cleaned = rawConfigName.trim()
        if (cleaned.isNotBlank()) {
            AiTextNormalizer.findBestMatchingConfig(cleaned, configs)?.let { return it }
        }
        if (sourceQuote.isNotBlank()) {
            AiTextNormalizer.findBestMatchingConfig(sourceQuote, configs)?.let { return it }
        }
        return null
    }

    private fun buildLocalQueryReply(
        period: String,
        memberHint: String,
        llmReply: String,
        members: List<MemberEntity>,
        transactions: List<TransactionWithMember>,
        now: LocalDateTime,
        zoneId: ZoneId
    ): AiChatMessage {
        val startDate = when (period.lowercase()) {
            "month" -> now.toLocalDate().minusDays(29)
            "week" -> now.toLocalDate().minusDays(6)
            else -> now.toLocalDate()
        }
        val periodLabel = when (period.lowercase()) {
            "month" -> "近30天经营概况"
            "week" -> "近7天经营概况"
            else -> "今日经营概况"
        }

        val startMillis = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = now.toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1
        val summary = SummaryCalculator.calculateTimeRange(transactions, startMillis, endMillis)
        val repeatSummary = SummaryCalculator.calculateRepeatCustomerSummary(members, transactions)

        val matchedMember = memberHint.trim().takeIf { it.isNotEmpty() }?.let { hint ->
            members.firstOrNull { it.name.equals(hint, ignoreCase = true) }
                ?: members.firstOrNull { it.name.contains(hint, ignoreCase = true) }
        }

        val metrics = mutableListOf(
            AiQueryMetric("实际现金流入", Formatters.formatCents(summary.cashInflowCents), isHighlight = true),
            AiQueryMetric("消费总额", Formatters.formatCents(summary.totalConsumeCents)),
            AiQueryMetric("充值金额", Formatters.formatCents(summary.rechargeCents)),
            AiQueryMetric("累计游玩", Formatters.formatDuration(summary.totalPlayMinutes)),
            AiQueryMetric(
                "回头客占比",
                "${repeatSummary.repeatCustomers}/${repeatSummary.totalConsumingCustomers} (${"%.0f".format(repeatSummary.repeatRatePercent)}%)"
            ),
            AiQueryMetric("会员总余额", Formatters.formatCents(members.sumOf { it.balanceCents }))
        )
        if (matchedMember != null) {
            metrics.add(
                0,
                AiQueryMetric(
                    "${matchedMember.name} 当前余额",
                    Formatters.formatCents(matchedMember.balanceCents),
                    isHighlight = true
                )
            )
        }

        val reply = buildString {
            if (llmReply.isNotBlank()) {
                append(llmReply)
                append("\n")
            }
            if (matchedMember != null) {
                append("${matchedMember.name} 当前余额 ${Formatters.formatCents(matchedMember.balanceCents)}，累计消费 ${Formatters.formatCents(matchedMember.totalConsumeCents)}。\n")
            }
            append("${periodLabel}：实际现金流入 ${Formatters.formatCents(summary.cashInflowCents)}，消费总额 ${Formatters.formatCents(summary.totalConsumeCents)}。")
        }

        return AiChatMessage(
            id = UUID.randomUUID().toString(),
            role = AiMessageRole.ASSISTANT,
            text = reply.trim(),
            queryCard = AiQuerySummaryCard(
                title = periodLabel,
                subtitle = "${Formatters.formatDate(startDate)} ~ ${Formatters.formatDate(now.toLocalDate())}",
                metrics = metrics
            )
        )
    }

    private fun buildSystemPrompt(
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        signals: AiInputSignals,
        pendingIncompleteDrafts: List<AiBillDraft>,
        now: LocalDateTime
    ): String {
        val configsText = billingConfigs.joinToString("\n") { cwr ->
            val rulesText = if (cwr.rules.isEmpty()) {
                "无分时段规则（全天按兜底价）"
            } else {
                cwr.rules.joinToString("；") { r ->
                    "${r.label} ${BillingCalculator.formatMinute(r.startMinuteOfDay)}~${BillingCalculator.formatMinute(r.endMinuteOfDay)} ${Formatters.formatCents(r.hourlyPriceCents)}/h"
                }
            }
            val addonsText = if (cwr.addons.isEmpty()) {
                "无"
            } else {
                cwr.addons.joinToString("；") { a ->
                    val range = if (a.hasTimeRange) {
                        "${BillingCalculator.formatMinute(a.startMinuteOfDay)}~${BillingCalculator.formatMinute(a.endMinuteOfDay)}"
                    } else "全程"
                    val defTag = if (a.defaultEnabled) ",默认开启" else ""
                    "${a.name}(+${Formatters.formatCents(a.extraHourlyPriceCents)}/h,$range$defTag)"
                }
            }
            "- ${cwr.config.name}（计费单位 ${cwr.config.billingUnitMinutes}分钟，兜底 ${Formatters.formatCents(cwr.config.defaultHourlyPriceCents)}/h；分时段：$rulesText；附加项：$addonsText）"
        }.ifBlank { "- 默认方案" }

        val addonsSet = billingConfigs.flatMap { it.addons }.map { it.name }.distinct().joinToString("、").ifBlank { "无" }
        val membersText = members.filter { !it.isArchived }.take(40).joinToString("、") { m ->
            val tag = if (m.customerType == CustomerType.WALK_IN) "临时" else "会员"
            "${m.name}($tag)"
        }.ifBlank { "暂无" }

        val detectedSpansText = if (signals.detectedTimeSpans.isEmpty()) {
            "无明确起止时间段"
        } else {
            signals.detectedTimeSpans.joinToString("；") { s ->
                "${s.startTime.format(dateTimeFormatter)}~${s.endTime.format(dateTimeFormatter)}(原句:${s.rawSlice})"
            }
        }

        val pendingContext = if (pendingIncompleteDrafts.isEmpty()) {
            "无"
        } else {
            pendingIncompleteDrafts.joinToString("\n") { d ->
                val missing = d.missingFields.mapNotNull { AiMissingField.fromKey(it)?.label }.joinToString("、")
                "- 类型=${d.kind.label}, 客户=${d.displayCustomerName}, 缺失=$missing, 原记录=${d.sourceSnippet}"
            }
        }

        return """
            你是桌游/主机体验店记账助手，只负责把店长的自然语言精确提取成结构化 JSON，所有金额与时段计费均由本地计算引擎核算，不要自己瞎猜价格。
            当前时间：${now.format(dateTimeFormatter)}

            当前账本计费方案（含分时段规则与附加项定义）：
            $configsText

            可选整单附加项：$addonsSet
            已有客户名单：$membersText

            本地正则预检提取参考：
            - 识别到的账单日期：${signals.detectedDate}（是否明确提及历史/相对日期：${signals.hasExplicitDate}）
            - 识别到的起止时间段：$detectedSpansText
            - 检测到明确时长：${signals.hasDuration}
            - 检测到明确金额数字：${signals.hasAmountSignal}
            - 检测到明确结算方式：${signals.hasExplicitPaymentMode}
            - 检测到新客/散客词：${signals.hasExplicitWalkInHint}
            - 匹配到的计费方案：${signals.matchedConfigNames.joinToString("、").ifBlank { "无" }}
            - 匹配到的附加项：${signals.matchedAddonNames.joinToString("、").ifBlank { "无" }}

            上一轮待补全草稿（若用户本次在补充信息，请保留旧信息并合并补全）：
            $pendingContext

            请严格只输出一个 JSON 对象，不要包含 Markdown 代码块或多余文字：
            {
              "intent": "bookkeeping" 或 "query" 或 "chat",
              "reply": "简短中文确认语",
              "queryPeriod": "today" 或 "week" 或 "month",
              "queryMemberName": "仅query且询问特定人时填写，否则空字符串",
              "items": [
                {
                  "kind": "PLAY_CONSUME" 或 "RECHARGE" 或 "MANUAL_CONSUME",
                  "customerName": "纯人名(如小西/张三)，去掉'客户'/'散客'前缀，未提到则填空字符串",
                  "customerWalkInConfirmed": true或false,
                  "occurredDate": "YYYY-MM-DD（如果提到历史日期如12月20号、3天前、上周五，务必换算填准；未提则填今天）",
                  "paymentMode": "BALANCE" 或 "DIRECT_PAY" 或 "",
                  "paymentModeProvided": true或false,
                  "amountYuan": 0.0,
                  "amountProvided": true或false,
                  "giftYuan": 0.0,
                  "note": "备注",
                  "sourceQuote": "该条账单对应的原话片段",
                  "addons": ["匹配的附加项名称"],
                  "segments": [
                    {
                      "startTime": "YYYY-MM-DD HH:mm",
                      "endTime": "YYYY-MM-DD HH:mm",
                      "configName": "匹配的计费方案名称，未提及则填空字符串",
                      "sourceQuote": "该时间段对应的原话片段",
                      "isContiguousFromPrev": false,
                      "timeProvided": true或false,
                      "configProvided": true或false
                    }
                  ]
                }
              ]
            }

            严格规则（务必遵守）：
            1. 严禁编造或脑补用户未提供的信息！没说金额则 amountProvided=false, amountYuan=0；没说时间/时长则 timeProvided=false；没说计费方案则 configProvided=false；没说现结/微信/支付宝/扣余额则 paymentModeProvided=false；
            2. **精准保留每一段起止时间与中间休息空档**：例如“凌晨2点11分开竞技，到3点04，3点17分到3点24休闲”，必须严格拆成第1段 `02:11~03:04`（竞技）和第2段 `03:17~03:24`（休闲）！绝不允许把第2段起始改写成 `03:04`，也不允许把 7 分钟拉长成 30 分钟！
            3. **支持任意历史日期补录**：若用户提到 `2026-12-20`、`12月20号`、`3天前`、`上周五`、`前天` 等，务必将对应日期准确填进 `occurredDate`（`YYYY-MM-DD`）以及 `segments` 的 `startTime`/`endTime`；`凌晨`（00:00~05:59）请保持对应凌晨日期；若从 `23点` 跨到 `凌晨2点`，`endTime` 日期加 1 天；
            4. 如果同一个人在同一场游玩先后切换不同模式（哪怕中间有休息间隔），仍合并成 1 条 `PLAY_CONSUME`，按时间顺序放进 `segments` 数组；若一句话有不同人的账单，拆成 `items` 数组的多条；
            5. 如果用户是在查营收/统计/余额/回头客，`intent` 设为 `"query"`，`items` 留空。
        """.trimIndent()
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val firstBrace = trimmed.indexOf('{')
        val lastBrace = trimmed.lastIndexOf('}')
        return if (firstBrace >= 0 && lastBrace > firstBrace) {
            trimmed.substring(firstBrace, lastBrace + 1)
        } else {
            trimmed
        }
    }

    private fun parseLocalDate(raw: String): LocalDate? {
        val text = raw.trim()
        if (text.isBlank()) return null
        return runCatching { LocalDate.parse(text) }.getOrNull()
    }

    private fun parseLocalDateTime(raw: String, fallbackNow: LocalDateTime): LocalDateTime? {
        val text = raw.trim()
        if (text.isBlank()) return null
        return runCatching {
            LocalDateTime.parse(text, dateTimeFormatter)
        }.recoverCatching {
            val hm = Regex("""(\d{1,2}):(\d{2})""").find(text)
            if (hm != null) {
                val h = hm.groupValues[1].toInt().coerceIn(0, 23)
                val m = hm.groupValues[2].toInt().coerceIn(0, 59)
                fallbackNow.toLocalDate().atTime(h, m)
            } else null
        }.getOrNull()
    }

    private fun postChatCompletions(
        baseUrl: String,
        apiKey: String,
        bodyJson: String
    ): String {
        val endpoint = "$baseUrl/chat/completions"
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 35_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(bodyJson)
                writer.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, Charsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                val apiMsg = runCatching {
                    json.decodeFromString<ChatCompletionResponse>(body).error?.message
                }.getOrNull()?.takeIf { it.isNotBlank() }
                throw IllegalStateException(apiMsg ?: "接口请求失败 (HTTP $code)")
            }
            body
        } finally {
            conn.disconnect()
        }
    }
}

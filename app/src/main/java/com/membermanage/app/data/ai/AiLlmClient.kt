package com.membermanage.app.data.ai

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.ui.ai.AiBillDraft
import com.membermanage.app.ui.ai.AiChatMessage
import com.membermanage.app.ui.ai.AiDraftCalculator
import com.membermanage.app.ui.ai.AiDraftKind
import com.membermanage.app.ui.ai.AiMessageRole
import com.membermanage.app.ui.ai.AiPlaySegmentDraft
import com.membermanage.app.ui.ai.AiProviderConfig
import com.membermanage.app.ui.ai.AiQueryMetric
import com.membermanage.app.ui.ai.AiQuerySummaryCard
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
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.UUID

@Serializable
private data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatCompletionMessage>,
    val temperature: Double = 0.1,
    val max_tokens: Int = 1200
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
    val paymentMode: String = "BALANCE", // "BALANCE" | "DIRECT_PAY"
    val amountYuan: Double = 0.0,
    val giftYuan: Double = 0.0,
    val note: String = "",
    val addons: List<String> = emptyList(),
    val segments: List<LlmPlaySegment> = emptyList()
)

@Serializable
internal data class LlmPlaySegment(
    val startTime: String = "", // "YYYY-MM-DD HH:mm"
    val endTime: String = "",
    val configName: String = ""
)

class AiLlmClient {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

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

    suspend fun processWithLlm(
        config: AiProviderConfig,
        userText: String,
        history: List<AiChatMessage>,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        transactions: List<TransactionWithMember>,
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

            val systemPrompt = buildSystemPrompt(
                members = members,
                billingConfigs = billingConfigs,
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

            val rawResponse = postChatCompletions(
                baseUrl = baseUrl,
                apiKey = apiKey,
                bodyJson = json.encodeToString(
                    ChatCompletionRequest(
                        model = model,
                        messages = requestMessages,
                        temperature = 0.1,
                        max_tokens = 1400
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

            val structured = decodeStructuredReply(content)
            convertStructuredReplyToChatMessage(
                structured = structured,
                rawUserText = userText,
                members = members,
                billingConfigs = billingConfigs,
                transactions = transactions,
                now = now,
                zoneId = zoneId
            )
        }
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
        now: LocalDateTime,
        zoneId: ZoneId
    ): AiChatMessage {
        if (structured.intent.equals("query", ignoreCase = true)) {
            return buildLocalQueryReply(
                period = structured.queryPeriod,
                memberHint = structured.queryMemberName,
                llmReply = structured.reply,
                members = members,
                transactions = transactions,
                now = now,
                zoneId = zoneId
            )
        }

        if (structured.items.isEmpty()) {
            return AiChatMessage(
                id = UUID.randomUUID().toString(),
                role = AiMessageRole.ASSISTANT,
                text = structured.reply.ifBlank { "未能识别出明确的记账明细，请再补充一下客户、项目或时间段。" }
            )
        }

        val drafts = structured.items.map { item ->
            mapItemToDraft(
                item = item,
                rawUserText = rawUserText,
                members = members,
                billingConfigs = billingConfigs,
                now = now
            )
        }

        val defaultReply = buildString {
            append("已识别 ${drafts.size} 笔记录")
            val crossCount = drafts.count { it.kind == AiDraftKind.PLAY_CONSUME && it.segments.size > 1 }
            if (crossCount > 0) append("（含交叉模式）")
            val unmatched = drafts.count { !it.isMatchedMember }
            if (unmatched > 0) {
                append("，其中 $unmatched 位未匹配会员，可点击换人或按临时客入账。")
            } else {
                append("，请核对后确认入账。")
            }
        }

        return AiChatMessage(
            id = UUID.randomUUID().toString(),
            role = AiMessageRole.ASSISTANT,
            text = structured.reply.ifBlank { defaultReply },
            drafts = drafts
        )
    }

    private fun mapItemToDraft(
        item: LlmBookkeepingItem,
        rawUserText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): AiBillDraft {
        val rawName = item.customerName.trim().ifEmpty { "待确认客户" }
        val matchedMember = members.firstOrNull { it.name.equals(rawName, ignoreCase = true) }
            ?: members.filter { it.name.isNotBlank() && rawName.contains(it.name, ignoreCase = true) }
                .maxByOrNull { it.name.length }

        val kind = when (item.kind.uppercase()) {
            "RECHARGE" -> AiDraftKind.RECHARGE
            "MANUAL_CONSUME" -> AiDraftKind.MANUAL_CONSUME
            else -> AiDraftKind.PLAY_CONSUME
        }

        val paymentMode = when {
            kind == AiDraftKind.RECHARGE -> PaymentMode.DIRECT_PAY
            item.paymentMode.equals("DIRECT_PAY", ignoreCase = true) -> PaymentMode.DIRECT_PAY
            item.paymentMode.equals("BALANCE", ignoreCase = true) -> PaymentMode.BALANCE
            matchedMember != null -> PaymentMode.BALANCE
            else -> PaymentMode.DIRECT_PAY
        }

        return when (kind) {
            AiDraftKind.RECHARGE -> {
                val cents = (item.amountYuan * 100).toLong().coerceAtLeast(100L)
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
                    sourceSnippet = rawUserText
                )
            }

            AiDraftKind.MANUAL_CONSUME -> {
                val cents = (item.amountYuan * 100).toLong().coerceAtLeast(100L)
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
                    sourceSnippet = rawUserText
                )
            }

            AiDraftKind.PLAY_CONSUME -> {
                val parsedSegments = item.segments.mapIndexedNotNull { idx, seg ->
                    val start = parseLocalDateTime(seg.startTime, now)
                        ?: now.minusHours(2).withSecond(0).withNano(0)
                    var end = parseLocalDateTime(seg.endTime, now)
                        ?: start.plusHours(1)
                    if (!end.isAfter(start)) {
                        end = end.plusDays(1)
                    }
                    val cfg = billingConfigs.firstOrNull {
                        it.config.name.equals(seg.configName.trim(), ignoreCase = true)
                    } ?: billingConfigs.firstOrNull {
                        seg.configName.isNotBlank() && it.config.name.contains(seg.configName.trim(), ignoreCase = true)
                    } ?: billingConfigs.firstOrNull { it.config.isDefault }
                        ?: billingConfigs.getOrNull(idx % billingConfigs.size.coerceAtLeast(1))

                    AiPlaySegmentDraft(
                        id = UUID.randomUUID().toString(),
                        configId = cfg?.config?.id,
                        configName = cfg?.config?.name ?: seg.configName.ifBlank { "默认方案" },
                        startTime = start,
                        endTime = end,
                        actualMinutes = 0,
                        billedMinutes = 0,
                        baseAmountCents = 0L
                    )
                }.ifEmpty {
                    val cfg = billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()
                    val end = now.withSecond(0).withNano(0)
                    listOf(
                        AiPlaySegmentDraft(
                            id = UUID.randomUUID().toString(),
                            configId = cfg?.config?.id,
                            configName = cfg?.config?.name ?: "默认方案",
                            startTime = end.minusHours(1),
                            endTime = end,
                            actualMinutes = 0,
                            billedMinutes = 0,
                            baseAmountCents = 0L
                        )
                    )
                }

                val chainedSegments = AiDraftCalculator.chainContiguousSegments(parsedSegments)
                val availableAddons = billingConfigs.flatMap { it.addons }.map { it.name }.distinct()
                val matchedAddons = item.addons.mapNotNull { requested ->
                    availableAddons.firstOrNull {
                        it.equals(requested.trim(), ignoreCase = true) ||
                            it.contains(requested.trim(), ignoreCase = true) ||
                            requested.trim().contains(it, ignoreCase = true)
                    }
                }.distinct()

                val baseDraft = AiBillDraft(
                    id = UUID.randomUUID().toString(),
                    kind = AiDraftKind.PLAY_CONSUME,
                    matchedMemberId = matchedMember?.id,
                    displayCustomerName = matchedMember?.name ?: rawName,
                    isMatchedMember = matchedMember != null,
                    memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                    createWalkInIfUnmatched = matchedMember == null,
                    paymentMode = paymentMode,
                    segments = chainedSegments,
                    selectedAddonNames = matchedAddons,
                    calculatedAmountCents = 0L,
                    finalAmountCents = 0L,
                    note = item.note.trim(),
                    sourceSnippet = rawUserText
                )
                AiDraftCalculator.recalculatePlayDraft(baseDraft, billingConfigs)
            }
        }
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
        now: LocalDateTime
    ): String {
        val configsText = billingConfigs.joinToString("\n") { cwr ->
            val addons = cwr.addons.joinToString("、") { it.name }.ifBlank { "无" }
            "- ${cwr.config.name}（兜底 ${Formatters.formatCents(cwr.config.defaultHourlyPriceCents)}/h，附加项：$addons）"
        }.ifBlank { "- 默认方案" }

        val addonsSet = billingConfigs.flatMap { it.addons }.map { it.name }.distinct().joinToString("、").ifBlank { "无" }
        val membersText = members.filter { !it.isArchived }.take(40).joinToString("、") { m ->
            val tag = if (m.customerType == CustomerType.WALK_IN) "临时" else "会员"
            "${m.name}($tag)"
        }.ifBlank { "暂无" }

        return """
            你是桌游/主机体验店记账助手，只负责把店长的自然语言准确转成结构化 JSON，不要自己计算游玩金额（由本地系统精确计费）。
            当前时间：${now.format(dateTimeFormatter)}

            当前账本计费方案：
            $configsText

            可选整单附加项：$addonsSet
            已有客户名单：$membersText

            请严格只输出一个 JSON 对象，不要包含 Markdown 代码块或多余解释：
            {
              "intent": "bookkeeping" 或 "query" 或 "chat",
              "reply": "简短中文确认语",
              "queryPeriod": "today" 或 "week" 或 "month",
              "queryMemberName": "仅query且询问特定人时填写，否则空字符串",
              "items": [
                {
                  "kind": "PLAY_CONSUME" 或 "RECHARGE" 或 "MANUAL_CONSUME",
                  "customerName": "客户名字",
                  "paymentMode": "BALANCE" 或 "DIRECT_PAY",
                  "amountYuan": 0.0,
                  "giftYuan": 0.0,
                  "note": "备注",
                  "addons": ["附加项名称"],
                  "segments": [
                    {
                      "startTime": "YYYY-MM-DD HH:mm",
                      "endTime": "YYYY-MM-DD HH:mm",
                      "configName": "匹配的计费方案名称"
                    }
                  ]
                }
              ]
            }

            规则：
            1. 如果用户一句话包含多个人或多件事，拆成 items 数组里的多条；
            2. 如果同一个人在同一晚先后切换不同模式（例如先休闲再竞技），只生成 1 条 PLAY_CONSUME，把各时间段按顺序放进 segments 数组；
            3. 提到现结/微信/支付宝/现金支付时 paymentMode 设为 DIRECT_PAY；会员默认 BALANCE；
            4. 如果用户是在查营收/统计/余额/回头客，intent 设为 "query"，items 留空。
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

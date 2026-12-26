package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.util.Formatters
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

/**
 * Local mock parser for the UI interactive prototype.
 * Uses real active-account members, billing configs, add-ons, and summary stats so the owner can
 * experience realistic multi-bill extraction, cross-mode play segments, and local ledger queries.
 */
object AiMockEngine {

    private val timeRangeRegex = Regex("""(\d{1,2})[:：点时](\d{0,2})(分|半)?\s*[到至\-~—]\s*(\d{1,2})[:：点时](\d{0,2})(分|半)?""")
    private val durationHoursRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:个?小时|h|H)""")
    private val durationHalfHourRegex = Regex("""(\d+)\s*个半小时""")
    private val amountRegex = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:元|块|rmb|RMB)?""")
    private val giftRegex = Regex("""送\s*(\d+(?:\.\d{1,2})?)\s*(?:元|块)?""")

    fun processInput(
        userText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        transactions: List<TransactionWithMember>,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AiChatMessage {
        val trimmed = userText.trim()
        if (trimmed.isEmpty()) {
            return AiChatMessage(
                id = newId(),
                role = AiMessageRole.ASSISTANT,
                text = "请告诉我需要记的账，或者想查的营收与会员余额。"
            )
        }

        if (isQueryIntent(trimmed)) {
            return buildQueryReply(trimmed, members, transactions, now, zoneId)
        }

        val clauses = splitClauses(trimmed)
        val drafts = mutableListOf<AiBillDraft>()

        for (clause in clauses) {
            val parsed = parseClauseToDraft(
                clause = clause,
                fullText = trimmed,
                members = members,
                billingConfigs = billingConfigs,
                now = now
            )
            if (parsed != null) {
                drafts.add(parsed)
            }
        }

        if (drafts.isEmpty()) {
            drafts.add(buildFallbackCrossModeDraft(trimmed, members, billingConfigs, now))
        }

        val unmatchedCount = drafts.count { !it.isMatchedMember }
        val crossModeCount = drafts.count { it.kind == AiDraftKind.PLAY_CONSUME && it.segments.size > 1 }
        val replyText = buildString {
            append("已为你识别出 ${drafts.size} 笔待核验记账草稿")
            if (crossModeCount > 0) append("（含交叉游玩分段计费）")
            append("。")
            if (unmatchedCount > 0) {
                append("\n其中 $unmatchedCount 位客户未在会员库匹配到，可点击客户栏切换已有成员，或直接按临时散客自动建档入账。")
            } else {
                append("请核对下方卡片明细后点击确认入账。")
            }
        }

        return AiChatMessage(
            id = newId(),
            role = AiMessageRole.ASSISTANT,
            text = replyText,
            drafts = drafts
        )
    }

    private fun isQueryIntent(text: String): Boolean {
        val hasQueryWord = listOf("多少", "营收", "收入", "统计", "汇总", "查", "余额", "还剩", "回头客", "情况", "怎么样")
            .any { text.contains(it) }
        val hasExplicitBookkeepingTime = timeRangeRegex.containsMatchIn(text) ||
            text.contains("充值") ||
            text.contains("现结") ||
            text.contains("买了")
        return hasQueryWord && !hasExplicitBookkeepingTime
    }

    private fun buildQueryReply(
        query: String,
        members: List<MemberEntity>,
        transactions: List<TransactionWithMember>,
        now: LocalDateTime,
        zoneId: ZoneId
    ): AiChatMessage {
        val isWeek = query.contains("周") || query.contains("7天")
        val isMonth = query.contains("月") || query.contains("30天")
        val startDate = when {
            isMonth -> now.toLocalDate().minusDays(29)
            isWeek -> now.toLocalDate().minusDays(6)
            else -> now.toLocalDate()
        }
        val periodLabel = when {
            isMonth -> "近30天经营概况"
            isWeek -> "近7天经营概况"
            else -> "今日经营概况"
        }

        val startMillis = startDate.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = now.toLocalDate().plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1
        val summary = SummaryCalculator.calculateTimeRange(transactions, startMillis, endMillis)
        val repeatSummary = SummaryCalculator.calculateRepeatCustomerSummary(members, transactions)
        val matchedMember = members.firstOrNull { m -> query.contains(m.name, ignoreCase = true) }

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
            append("已为你查询本地账本的$periodLabel：")
            if (matchedMember != null) {
                append("\n• ${matchedMember.name} 当前账户余额 ${Formatters.formatCents(matchedMember.balanceCents)}，累计消费 ${Formatters.formatCents(matchedMember.totalConsumeCents)}。")
            }
            append("\n• 实际现金流入 ${Formatters.formatCents(summary.cashInflowCents)}（充值 ${Formatters.formatCents(summary.rechargeCents)} + 现结 ${Formatters.formatCents(summary.directPayConsumeCents)}），消费总额 ${Formatters.formatCents(summary.totalConsumeCents)}。")
        }

        return AiChatMessage(
            id = newId(),
            role = AiMessageRole.ASSISTANT,
            text = reply,
            queryCard = AiQuerySummaryCard(
                title = periodLabel,
                subtitle = "${Formatters.formatDate(startDate)} ~ ${Formatters.formatDate(now.toLocalDate())}",
                metrics = metrics,
                footnote = "数据由本地账本实时统计，未向云端上传完整流水明细"
            )
        )
    }

    private fun splitClauses(text: String): List<String> {
        val raw = text.split(Regex("""[;\n；。]+|(?:\s*另外\s*)|(?:\s*还有\s*)"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return if (raw.isEmpty()) listOf(text) else raw
    }

    private fun parseClauseToDraft(
        clause: String,
        fullText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): AiBillDraft? {
        val matchedMember = findBestMember(clause, members)
        val extractedName = matchedMember?.name ?: extractCustomerHint(clause)
        val paymentMode = detectPaymentMode(clause, fullText, matchedMember)

        // 1. Recharge intent
        if (clause.contains("充值") || Regex("""充\s*\d+""").containsMatchIn(clause)) {
            val cleanClause = giftRegex.replace(clause, " ")
            val rechargeYuan = amountRegex.findAll(cleanClause)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .firstOrNull { it > 0 } ?: 100.0
            val giftYuan = giftRegex.find(clause)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            val amountCents = (rechargeYuan * 100).toLong()
            val giftCents = (giftYuan * 100).toLong()

            return AiBillDraft(
                id = newId(),
                kind = AiDraftKind.RECHARGE,
                matchedMemberId = matchedMember?.id,
                displayCustomerName = extractedName,
                isMatchedMember = matchedMember != null,
                memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                createWalkInIfUnmatched = false,
                paymentMode = PaymentMode.DIRECT_PAY,
                giftCents = giftCents,
                calculatedAmountCents = amountCents,
                finalAmountCents = amountCents,
                note = if (giftCents > 0) "AI识别：充值赠送 ${Formatters.formatCents(giftCents)}" else "AI识别：会员充值",
                sourceSnippet = clause
            )
        }

        // 2. Manual consume intent (buying snacks/drinks without play duration)
        val hasPlayHint = timeRangeRegex.containsMatchIn(clause) ||
            durationHoursRegex.containsMatchIn(clause) ||
            durationHalfHourRegex.containsMatchIn(clause) ||
            clause.contains("模式") ||
            clause.contains("游玩") ||
            clause.contains("玩了") ||
            billingConfigs.any { clause.contains(it.config.name, ignoreCase = true) }

        if (!hasPlayHint && (clause.contains("买") || clause.contains("水") || clause.contains("饮料") || clause.contains("消费") || clause.contains("花"))) {
            val yuan = amountRegex.findAll(clause)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .lastOrNull { it > 0 } ?: 15.0
            val cents = (yuan * 100).toLong()
            return AiBillDraft(
                id = newId(),
                kind = AiDraftKind.MANUAL_CONSUME,
                matchedMemberId = matchedMember?.id,
                displayCustomerName = extractedName,
                isMatchedMember = matchedMember != null,
                memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                createWalkInIfUnmatched = true,
                paymentMode = paymentMode,
                calculatedAmountCents = cents,
                finalAmountCents = cents,
                note = clause.take(28),
                sourceSnippet = clause
            )
        }

        // 3. Play consume intent (supports cross-mode multiple segments!)
        val segments = parsePlaySegments(clause, billingConfigs, now)
        val allAddons = billingConfigs.flatMap { it.addons }.distinctBy { it.name }
        val matchedAddons = allAddons.filter { addon ->
            clause.contains(addon.name, ignoreCase = true)
        }.map { it.name }.toMutableList()
        if (matchedAddons.isEmpty() && (clause.contains("可乐") || clause.contains("饮料") || clause.contains("空调"))) {
            allAddons.firstOrNull()?.let { matchedAddons.add(it.name) }
        }

        val baseDraft = AiBillDraft(
            id = newId(),
            kind = AiDraftKind.PLAY_CONSUME,
            matchedMemberId = matchedMember?.id,
            displayCustomerName = extractedName,
            isMatchedMember = matchedMember != null,
            memberBalanceCents = matchedMember?.balanceCents ?: 0L,
            createWalkInIfUnmatched = matchedMember == null,
            paymentMode = paymentMode,
            segments = segments,
            selectedAddonNames = matchedAddons,
            calculatedAmountCents = 0L,
            finalAmountCents = 0L,
            note = if (segments.size > 1) "交叉模式组合游玩" else "",
            sourceSnippet = clause
        )
        return AiDraftCalculator.recalculatePlayDraft(baseDraft, billingConfigs)
    }

    private fun parsePlaySegments(
        clause: String,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): List<AiPlaySegmentDraft> {
        val baseDate = if (clause.contains("昨晚") || clause.contains("昨天")) {
            now.toLocalDate().minusDays(1)
        } else {
            now.toLocalDate()
        }

        val subParts = clause.split(Regex("""[,，]+|\s*(?:然后|接着|之后|再|转)\s*"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val timeMatches = timeRangeRegex.findAll(clause).toList()
        val configKeywords = listOf("竞技", "休闲", "包场", "畅玩", "会员", "普通")

        val segments = mutableListOf<AiPlaySegmentDraft>()
        if (timeMatches.size >= 2) {
            // Multiple explicit time ranges -> map each to its nearby mode / config
            var lastEnd: LocalDateTime? = null
            timeMatches.forEachIndexed { idx, m ->
                val (parsedStart, parsedEnd) = extractTimeRange(m, clause, baseDate)
                val startTime = lastEnd ?: parsedStart
                val endTime = if (lastEnd != null && !parsedEnd.isAfter(startTime)) {
                    val mins = java.time.Duration.between(parsedStart, parsedEnd).toMinutes().coerceAtLeast(30)
                    startTime.plusMinutes(mins)
                } else {
                    parsedEnd
                }
                lastEnd = endTime

                val windowEnd = timeMatches.getOrNull(idx + 1)?.range?.first ?: clause.length
                val localSlice = clause.substring(m.range.first, windowEnd)
                val cfg = matchConfigForSlice(localSlice, billingConfigs, idx, configKeywords)

                segments.add(
                    AiPlaySegmentDraft(
                        id = newId(),
                        configId = cfg?.config?.id,
                        configName = cfg?.config?.name ?: fallbackModeName(localSlice, idx),
                        startTime = startTime,
                        endTime = endTime,
                        actualMinutes = 0,
                        billedMinutes = 0,
                        baseAmountCents = 0L
                    )
                )
            }
        } else {
            // Check if cross-mode words appear in one clause (e.g. "休闲转竞技")
            val matchedSubParts = subParts.filter { part ->
                timeRangeRegex.containsMatchIn(part) ||
                    durationHoursRegex.containsMatchIn(part) ||
                    durationHalfHourRegex.containsMatchIn(part) ||
                    billingConfigs.any { part.contains(it.config.name, ignoreCase = true) } ||
                    configKeywords.any { part.contains(it) }
            }

            if (matchedSubParts.size >= 2) {
                var cursor = LocalDateTime.of(baseDate, LocalTime.of(19, 0))
                matchedSubParts.forEachIndexed { idx, part ->
                    val rangeMatch = timeRangeRegex.find(part)
                    val start: LocalDateTime
                    val end: LocalDateTime
                    if (rangeMatch != null) {
                        val (parsedStart, parsedEnd) = extractTimeRange(rangeMatch, part, baseDate)
                        start = if (idx == 0) parsedStart else cursor
                        end = if (idx > 0 && !parsedEnd.isAfter(start)) {
                            val mins = java.time.Duration.between(parsedStart, parsedEnd).toMinutes().coerceAtLeast(30)
                            start.plusMinutes(mins)
                        } else {
                            parsedEnd
                        }
                    } else {
                        start = cursor
                        val mins = parseDurationMinutes(part) ?: 90
                        end = start.plusMinutes(mins.toLong())
                    }
                    cursor = end
                    val cfg = matchConfigForSlice(part, billingConfigs, idx, configKeywords)
                    segments.add(
                        AiPlaySegmentDraft(
                            id = newId(),
                            configId = cfg?.config?.id,
                            configName = cfg?.config?.name ?: fallbackModeName(part, idx),
                            startTime = start,
                            endTime = end,
                            actualMinutes = 0,
                            billedMinutes = 0,
                            baseAmountCents = 0L
                        )
                    )
                }
            } else {
                val singleRange = timeMatches.firstOrNull()
                val start: LocalDateTime
                val end: LocalDateTime
                if (singleRange != null) {
                    val (parsedStart, parsedEnd) = extractTimeRange(singleRange, clause, baseDate)
                    start = parsedStart
                    end = parsedEnd
                } else {
                    val mins = parseDurationMinutes(clause) ?: 120
                    end = now.withSecond(0).withNano(0)
                    start = end.minusMinutes(mins.toLong())
                }
                val cfg = matchConfigForSlice(clause, billingConfigs, 0, configKeywords)
                segments.add(
                    AiPlaySegmentDraft(
                        id = newId(),
                        configId = cfg?.config?.id,
                        configName = cfg?.config?.name ?: "休闲模式",
                        startTime = start,
                        endTime = end,
                        actualMinutes = 0,
                        billedMinutes = 0,
                        baseAmountCents = 0L
                    )
                )
            }
        }

        return segments
    }

    private fun buildFallbackCrossModeDraft(
        text: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): AiBillDraft {
        val member = findBestMember(text, members) ?: members.firstOrNull()
        val firstCfg = billingConfigs.firstOrNull()
        val secondCfg = billingConfigs.getOrNull(1) ?: firstCfg
        val baseDate = now.toLocalDate()
        val s1 = LocalDateTime.of(baseDate, LocalTime.of(19, 0))
        val s2 = LocalDateTime.of(baseDate, LocalTime.of(20, 30))
        val s3 = LocalDateTime.of(baseDate, LocalTime.of(22, 0))
        val draft = AiBillDraft(
            id = newId(),
            kind = AiDraftKind.PLAY_CONSUME,
            matchedMemberId = member?.id,
            displayCustomerName = member?.name ?: "散客演示",
            isMatchedMember = member != null,
            memberBalanceCents = member?.balanceCents ?: 0L,
            createWalkInIfUnmatched = member == null,
            paymentMode = PaymentMode.BALANCE,
            segments = listOf(
                AiPlaySegmentDraft(newId(), firstCfg?.config?.id, firstCfg?.config?.name ?: "休闲模式", s1, s2, 0, 0, 0L),
                AiPlaySegmentDraft(newId(), secondCfg?.config?.id, secondCfg?.config?.name ?: "竞技模式", s2, s3, 0, 0, 0L)
            ),
            calculatedAmountCents = 0L,
            finalAmountCents = 0L,
            note = "AI模拟识别（可自由编辑或切换分段）",
            sourceSnippet = text
        )
        return AiDraftCalculator.recalculatePlayDraft(draft, billingConfigs)
    }

    private fun matchConfigForSlice(
        slice: String,
        configs: List<BillingConfigWithRules>,
        index: Int,
        keywords: List<String>
    ): BillingConfigWithRules? {
        if (configs.isEmpty()) return null
        configs.firstOrNull { slice.contains(it.config.name, ignoreCase = true) }?.let { return it }
        val matchedKw = keywords.firstOrNull { slice.contains(it) }
        if (matchedKw != null) {
            configs.firstOrNull { it.config.name.contains(matchedKw, ignoreCase = true) }?.let { return it }
        }
        return configs[index % configs.size]
    }

    private fun fallbackModeName(slice: String, idx: Int): String {
        return when {
            slice.contains("竞技") -> "竞技模式"
            slice.contains("休闲") -> "休闲模式"
            slice.contains("包场") -> "包场模式"
            idx % 2 == 0 -> "休闲模式"
            else -> "竞技模式"
        }
    }

    private fun findBestMember(clause: String, members: List<MemberEntity>): MemberEntity? {
        return members
            .filter { it.name.isNotBlank() && clause.contains(it.name, ignoreCase = true) }
            .maxByOrNull { it.name.length }
    }

    private fun extractCustomerHint(clause: String): String {
        val walkInMatch = Regex("""(?:散客|新客|客人)\s*([\u4e00-\u9fa5A-Za-z]{1,4}?)(?=[今昨上下晚中早充玩买花，,\d]|$)""").find(clause)
        if (walkInMatch != null) return walkInMatch.groupValues[1]
        val leadMatch = Regex("""^(?:给|帮)?([\u4e00-\u9fa5]{1,4}?)(?=[今昨上下晚中早充玩买花，,\d])""").find(clause)
        if (leadMatch != null) return leadMatch.groupValues[1]
        return "待确认新散客"
    }

    private fun detectPaymentMode(
        clause: String,
        fullText: String,
        member: MemberEntity?
    ): String {
        val combined = "$clause $fullText"
        return when {
            combined.contains("现结") || combined.contains("微信") || combined.contains("支付宝") || combined.contains("现金") ->
                PaymentMode.DIRECT_PAY
            combined.contains("扣余额") || combined.contains("刷卡") ->
                PaymentMode.BALANCE
            member != null -> PaymentMode.BALANCE
            else -> PaymentMode.DIRECT_PAY
        }
    }

    private fun extractTimeRange(
        m: MatchResult,
        text: String,
        baseDate: LocalDate
    ): Pair<LocalDateTime, LocalDateTime> {
        val startH = normalizeHour(m.groupValues[1].toIntOrNull() ?: 19, text, m.range.first)
        val startMin = if (m.groupValues[3] == "半") 30 else (m.groupValues[2].toIntOrNull() ?: 0)
        val endH = normalizeHour(m.groupValues[4].toIntOrNull() ?: (startH + 1), text, m.range.first)
        val endMin = if (m.groupValues[6] == "半") 30 else (m.groupValues[5].toIntOrNull() ?: 0)

        val startTime = LocalDateTime.of(baseDate, LocalTime.of(startH % 24, startMin.coerceIn(0, 59)))
        var endTime = LocalDateTime.of(baseDate, LocalTime.of(endH % 24, endMin.coerceIn(0, 59)))
        if (!endTime.isAfter(startTime)) {
            endTime = endTime.plusDays(1)
        }
        return startTime to endTime
    }

    private fun normalizeHour(rawHour: Int, text: String, nearIndex: Int): Int {
        val context = text.substring((nearIndex - 6).coerceAtLeast(0), nearIndex)
        val isEvening = context.contains("晚") || context.contains("下午") || text.contains("今晚") || text.contains("昨晚")
        return if (isEvening && rawHour in 1..11) rawHour + 12 else rawHour
    }

    private fun parseDurationMinutes(text: String): Int? {
        durationHalfHourRegex.find(text)?.let {
            val h = it.groupValues[1].toIntOrNull() ?: return null
            return h * 60 + 30
        }
        durationHoursRegex.find(text)?.let {
            val h = it.groupValues[1].toDoubleOrNull() ?: return null
            return (h * 60).toInt().coerceAtLeast(1)
        }
        return null
    }

    private fun newId(): String = UUID.randomUUID().toString()
}

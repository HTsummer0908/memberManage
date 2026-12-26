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
 * Local deterministic/regex parser & multi-turn slot-filling fallback.
 * Never fabricates silent defaults for missing required fields; every draft passes through
 * [AiDraftValidator] to surface exact missing fields for user confirmation.
 */
object AiMockEngine {

    private val timeRangeRegex = Regex("""(\d{1,2})[:：点时](\d{0,2})(分|半)?\s*[到至\-~—]\s*(\d{1,2})[:：点时](\d{0,2})(分|半)?""")
    private val durationHoursRegex = Regex("""(\d+(?:\.\d+)?)\s*(?:个?小时|h|H)""")
    private val durationHalfHourRegex = Regex("""(\d+)\s*个半小时""")
    private val durationMinutesRegex = Regex("""(\d+)\s*分钟""")
    private val amountRegex = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:元|块|rmb|RMB)?""")
    private val giftRegex = Regex("""送\s*(\d+(?:\.\d{1,2})?)\s*(?:元|块)?""")

    fun processInput(
        userText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        transactions: List<TransactionWithMember>,
        pendingIncompleteDrafts: List<AiBillDraft> = emptyList(),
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

        if (pendingIncompleteDrafts.isEmpty() && isQueryIntent(trimmed)) {
            return buildQueryReply(trimmed, members, transactions, now, zoneId)
        }

        // If the previous assistant message has an incomplete draft and the user replies with a short
        // slot-filling follow-up (without starting a brand new unrelated multi-clause bill), merge it!
        val clauses = splitClauses(trimmed)
        if (pendingIncompleteDrafts.size == 1 && clauses.size == 1 && isLikelyFollowUp(trimmed, pendingIncompleteDrafts.first())) {
            val merged = mergeFollowUpIntoDraft(
                pending = pendingIncompleteDrafts.first(),
                followUp = trimmed,
                members = members,
                billingConfigs = billingConfigs,
                now = now
            )
            return buildAssistantReplyForDrafts(listOf(merged), billingConfigs)
        }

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
            return AiChatMessage(
                id = newId(),
                role = AiMessageRole.ASSISTANT,
                text = "未能识别出清晰的消费、充值或查账意图。你可以这样说：\n「张三今晚7点到9点竞技模式，现结」或「李四充值200元」。"
            )
        }

        return buildAssistantReplyForDrafts(drafts, billingConfigs)
    }

    private fun buildAssistantReplyForDrafts(
        drafts: List<AiBillDraft>,
        billingConfigs: List<BillingConfigWithRules>
    ): AiChatMessage {
        val incompleteCount = drafts.count { it.hasMissingFields }
        val replyText = if (incompleteCount > 0) {
            val summary = AiDraftValidator.buildClarificationSummary(drafts, billingConfigs)
            "已识别 ${drafts.size} 笔记录，部分必填信息还需确认：\n$summary"
        } else {
            val crossModeCount = drafts.count { it.kind == AiDraftKind.PLAY_CONSUME && it.segments.size > 1 }
            buildString {
                append("已识别 ${drafts.size} 笔完整记录")
                if (crossModeCount > 0) append("（含交叉模式）")
                append("，请核对后确认入账。")
            }
        }
        return AiChatMessage(
            id = newId(),
            role = AiMessageRole.ASSISTANT,
            text = replyText,
            drafts = drafts
        )
    }

    private fun isLikelyFollowUp(text: String, pending: AiBillDraft): Boolean {
        val hasNewIntentVerb = text.contains("充值") && pending.kind != AiDraftKind.RECHARGE
        if (hasNewIntentVerb) return false
        if (text.contains("；") || text.contains(";")) return false
        // Short reply supplying missing slot(s) or confirming walk-in/payment
        return text.length <= 40
    }

    private fun mergeFollowUpIntoDraft(
        pending: AiBillDraft,
        followUp: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): AiBillDraft {
        val signals = AiDraftValidator.inspectInputSignals(followUp, members, billingConfigs)
        var updated = pending.copy(
            sourceSnippet = if (pending.sourceSnippet.isBlank()) followUp else "${pending.sourceSnippet}；$followUp"
        )

        // 1. Customer slot
        if (signals.matchedMembers.isNotEmpty()) {
            val m = signals.matchedMembers.maxByOrNull { it.name.length }!!
            updated = updated.copy(
                matchedMemberId = m.id,
                displayCustomerName = m.name,
                isMatchedMember = true,
                memberBalanceCents = m.balanceCents,
                createWalkInIfUnmatched = false,
                isCustomerConfirmed = true
            )
        } else if (AiMissingField.CUSTOMER.key in pending.missingFields || AiMissingField.CUSTOMER_CONFIRM.key in pending.missingFields) {
            val hintName = extractCustomerHint(followUp)
            val isWalkInConfirmed = signals.hasExplicitWalkInHint || followUp.contains("临时") || followUp.contains("新客")
            if (hintName.isNotBlank()) {
                updated = updated.copy(
                    displayCustomerName = hintName,
                    isCustomerConfirmed = isWalkInConfirmed || !pending.isMatchedMember
                )
            } else if (isWalkInConfirmed) {
                updated = updated.copy(
                    createWalkInIfUnmatched = true,
                    isCustomerConfirmed = true
                )
            }
        }

        // 2. Payment mode slot
        if (signals.hasExplicitPaymentMode) {
            updated = updated.copy(
                paymentMode = detectPaymentMode(followUp, followUp, null),
                isPaymentModeConfirmed = true
            )
        }

        // 3. Kind-specific slots
        when (updated.kind) {
            AiDraftKind.RECHARGE -> {
                if (signals.hasAmountSignal || Regex("""^\s*\d+(?:\.\d{1,2})?\s*$""").matches(followUp)) {
                    val clean = giftRegex.replace(followUp, " ")
                    val yuan = amountRegex.findAll(clean).mapNotNull { it.groupValues[1].toDoubleOrNull() }.firstOrNull { it > 0 }
                    val giftYuan = giftRegex.find(followUp)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                    if (yuan != null && yuan > 0) {
                        val cents = (yuan * 100).toLong()
                        val gCents = (giftYuan * 100).toLong()
                        updated = updated.copy(
                            calculatedAmountCents = cents,
                            finalAmountCents = cents,
                            giftCents = if (gCents > 0) gCents else updated.giftCents,
                            isAmountConfirmed = true
                        )
                    }
                }
            }

            AiDraftKind.MANUAL_CONSUME -> {
                if (signals.hasAmountSignal || Regex("""^\s*\d+(?:\.\d{1,2})?\s*$""").matches(followUp)) {
                    val yuan = amountRegex.findAll(followUp).mapNotNull { it.groupValues[1].toDoubleOrNull() }.lastOrNull { it > 0 }
                    if (yuan != null && yuan > 0) {
                        val cents = (yuan * 100).toLong()
                        updated = updated.copy(
                            calculatedAmountCents = cents,
                            finalAmountCents = cents,
                            isAmountConfirmed = true
                        )
                    }
                }
            }

            AiDraftKind.PLAY_CONSUME -> {
                val parsedSegs = parsePlaySegments(followUp, billingConfigs, signals, now)
                val newSegs = updated.segments.mapIndexed { idx, oldSeg ->
                    val candidate = parsedSegs.getOrNull(idx) ?: parsedSegs.firstOrNull()
                    var next = oldSeg
                    if (candidate != null && candidate.isTimeConfirmed) {
                        next = next.copy(
                            startTime = candidate.startTime,
                            endTime = candidate.endTime,
                            isTimeConfirmed = true
                        )
                    }
                    if (candidate != null && candidate.isConfigConfirmed) {
                        next = next.copy(
                            configId = candidate.configId,
                            configName = candidate.configName,
                            isConfigConfirmed = true
                        )
                    }
                    next
                }
                // Also append if user added a second mode in follow-up
                val finalSegs = if (parsedSegs.size > updated.segments.size && parsedSegs.all { it.isTimeConfirmed }) {
                    parsedSegs
                } else {
                    AiDraftCalculator.chainContiguousSegments(newSegs)
                }
                updated = AiDraftCalculator.recalculatePlayDraft(updated.copy(segments = finalSegs), billingConfigs)
            }
        }

        return AiDraftValidator.revalidateDraft(updated)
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
            if (matchedMember != null) {
                append("${matchedMember.name} 当前余额 ${Formatters.formatCents(matchedMember.balanceCents)}，累计消费 ${Formatters.formatCents(matchedMember.totalConsumeCents)}。\n")
            }
            append("${periodLabel}：实际现金流入 ${Formatters.formatCents(summary.cashInflowCents)}，消费总额 ${Formatters.formatCents(summary.totalConsumeCents)}。")
        }

        return AiChatMessage(
            id = newId(),
            role = AiMessageRole.ASSISTANT,
            text = reply,
            queryCard = AiQuerySummaryCard(
                title = periodLabel,
                subtitle = "${Formatters.formatDate(startDate)} ~ ${Formatters.formatDate(now.toLocalDate())}",
                metrics = metrics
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
        val signals = AiDraftValidator.inspectInputSignals(clause, members, billingConfigs)
        val matchedMember = findBestMember(clause, members)
        val extractedName = matchedMember?.name ?: extractCustomerHint(clause)
        val isCustomerConfirmed = matchedMember != null || signals.hasExplicitWalkInHint
        val paymentMode = detectPaymentMode(clause, fullText, matchedMember)
        val isPaymentModeConfirmed = signals.hasExplicitPaymentMode ||
            AiDraftValidator.inspectInputSignals(fullText, members, billingConfigs).hasExplicitPaymentMode

        // 1. Recharge intent
        if (clause.contains("充值") || Regex("""充\s*\d*""").containsMatchIn(clause) && clause.contains("充")) {
            val cleanClause = giftRegex.replace(clause, " ")
            val rechargeYuan = amountRegex.findAll(cleanClause)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .firstOrNull { it > 0 }
            val giftYuan = giftRegex.find(clause)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            val amountCents = if (rechargeYuan != null) (rechargeYuan * 100).toLong() else 0L
            val giftCents = (giftYuan * 100).toLong()

            val draft = AiBillDraft(
                id = newId(),
                kind = AiDraftKind.RECHARGE,
                matchedMemberId = matchedMember?.id,
                displayCustomerName = extractedName,
                isMatchedMember = matchedMember != null,
                memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                createWalkInIfUnmatched = matchedMember == null,
                paymentMode = PaymentMode.DIRECT_PAY,
                giftCents = giftCents,
                calculatedAmountCents = amountCents,
                finalAmountCents = amountCents,
                note = if (giftCents > 0) "充值赠送 ${Formatters.formatCents(giftCents)}" else "",
                sourceSnippet = clause,
                isCustomerConfirmed = isCustomerConfirmed,
                isPaymentModeConfirmed = true,
                isAmountConfirmed = rechargeYuan != null && amountCents > 0L
            )
            return AiDraftValidator.revalidateDraft(draft)
        }

        // 2. Manual consume intent
        val hasPlayHint = signals.hasAnyPlayTiming ||
            signals.matchedConfigNames.isNotEmpty() ||
            clause.contains("模式") ||
            clause.contains("游玩") ||
            clause.contains("玩了") ||
            clause.contains("玩")

        if (!hasPlayHint && (clause.contains("买") || clause.contains("水") || clause.contains("饮料") || clause.contains("消费") || clause.contains("花"))) {
            val yuan = amountRegex.findAll(clause)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .lastOrNull { it > 0 }
            val cents = if (yuan != null) (yuan * 100).toLong() else 0L
            val draft = AiBillDraft(
                id = newId(),
                kind = AiDraftKind.MANUAL_CONSUME,
                matchedMemberId = matchedMember?.id,
                displayCustomerName = extractedName,
                isMatchedMember = matchedMember != null,
                memberBalanceCents = matchedMember?.balanceCents ?: 0L,
                createWalkInIfUnmatched = matchedMember == null,
                paymentMode = paymentMode,
                calculatedAmountCents = cents,
                finalAmountCents = cents,
                note = clause.take(28),
                sourceSnippet = clause,
                isCustomerConfirmed = isCustomerConfirmed,
                isPaymentModeConfirmed = isPaymentModeConfirmed,
                isAmountConfirmed = yuan != null && cents > 0L
            )
            return AiDraftValidator.revalidateDraft(draft)
        }

        if (!hasPlayHint && matchedMember == null && !signals.hasAmountSignal) {
            return null
        }

        // 3. Play consume intent (supports cross-mode multiple segments)
        val segments = parsePlaySegments(clause, billingConfigs, signals, now)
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
            sourceSnippet = clause,
            isCustomerConfirmed = isCustomerConfirmed,
            isPaymentModeConfirmed = isPaymentModeConfirmed,
            isAmountConfirmed = true
        )
        return AiDraftValidator.revalidateDraft(
            AiDraftCalculator.recalculatePlayDraft(baseDraft, billingConfigs)
        )
    }

    private fun parsePlaySegments(
        clause: String,
        billingConfigs: List<BillingConfigWithRules>,
        signals: AiInputSignals,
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
        val singleConfigOnly = billingConfigs.size <= 1

        val segments = mutableListOf<AiPlaySegmentDraft>()
        if (timeMatches.size >= 2) {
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
                val matchedCfg = findExplicitConfigForSlice(localSlice, billingConfigs, configKeywords)
                val fallbackCfg = matchedCfg ?: billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()

                segments.add(
                    AiPlaySegmentDraft(
                        id = newId(),
                        configId = fallbackCfg?.config?.id,
                        configName = fallbackCfg?.config?.name ?: fallbackModeName(localSlice, idx),
                        startTime = startTime,
                        endTime = endTime,
                        actualMinutes = 0,
                        billedMinutes = 0,
                        baseAmountCents = 0L,
                        isTimeConfirmed = true,
                        isConfigConfirmed = matchedCfg != null || singleConfigOnly
                    )
                )
            }
        } else {
            val partsWithTiming = subParts.count {
                timeRangeRegex.containsMatchIn(it) || parseDurationMinutes(it) != null
            }
            val partsWithConfig = subParts.count { part ->
                findExplicitConfigForSlice(part, billingConfigs, configKeywords) != null ||
                    configKeywords.any { part.contains(it) }
            }
            val matchedSubParts = if (partsWithTiming >= 2 || partsWithConfig >= 2) {
                subParts.filter { part ->
                    timeRangeRegex.containsMatchIn(part) ||
                        parseDurationMinutes(part) != null ||
                        findExplicitConfigForSlice(part, billingConfigs, configKeywords) != null ||
                        configKeywords.any { part.contains(it) }
                }
            } else {
                emptyList()
            }

            if (matchedSubParts.size >= 2) {
                var cursor = LocalDateTime.of(baseDate, LocalTime.of(19, 0))
                matchedSubParts.forEachIndexed { idx, part ->
                    val rangeMatch = timeRangeRegex.find(part)
                    val parsedMins = parseDurationMinutes(part)
                    val hasTiming = rangeMatch != null || parsedMins != null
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
                        val mins = parsedMins ?: 60
                        end = start.plusMinutes(mins.toLong())
                    }
                    cursor = end
                    val matchedCfg = findExplicitConfigForSlice(part, billingConfigs, configKeywords)
                    val fallbackCfg = matchedCfg ?: billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()
                    segments.add(
                        AiPlaySegmentDraft(
                            id = newId(),
                            configId = fallbackCfg?.config?.id,
                            configName = fallbackCfg?.config?.name ?: fallbackModeName(part, idx),
                            startTime = start,
                            endTime = end,
                            actualMinutes = 0,
                            billedMinutes = 0,
                            baseAmountCents = 0L,
                            isTimeConfirmed = hasTiming,
                            isConfigConfirmed = matchedCfg != null || singleConfigOnly || configKeywords.any { part.contains(it) }
                        )
                    )
                }
            } else {
                val singleRange = timeMatches.firstOrNull()
                val parsedDuration = parseDurationMinutes(clause)
                val hasTiming = singleRange != null || parsedDuration != null
                val start: LocalDateTime
                val end: LocalDateTime
                if (singleRange != null) {
                    val (parsedStart, parsedEnd) = extractTimeRange(singleRange, clause, baseDate)
                    start = parsedStart
                    end = parsedEnd
                } else {
                    val mins = parsedDuration ?: 60
                    end = now.withSecond(0).withNano(0)
                    start = end.minusMinutes(mins.toLong())
                }
                val matchedCfg = findExplicitConfigForSlice(clause, billingConfigs, configKeywords)
                val fallbackCfg = matchedCfg ?: billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()
                val hasExplicitKeyword = matchedCfg != null || configKeywords.any { clause.contains(it) } || signals.matchedConfigNames.isNotEmpty()
                segments.add(
                    AiPlaySegmentDraft(
                        id = newId(),
                        configId = fallbackCfg?.config?.id,
                        configName = fallbackCfg?.config?.name ?: "未指定模式",
                        startTime = start,
                        endTime = end,
                        actualMinutes = 0,
                        billedMinutes = 0,
                        baseAmountCents = 0L,
                        isTimeConfirmed = hasTiming,
                        isConfigConfirmed = hasExplicitKeyword || singleConfigOnly
                    )
                )
            }
        }

        return segments
    }

    private fun findExplicitConfigForSlice(
        slice: String,
        configs: List<BillingConfigWithRules>,
        keywords: List<String>
    ): BillingConfigWithRules? {
        if (configs.isEmpty()) return null
        configs.firstOrNull { slice.contains(it.config.name, ignoreCase = true) }?.let { return it }
        val matchedKw = keywords.firstOrNull { slice.contains(it) }
        if (matchedKw != null) {
            configs.firstOrNull { it.config.name.contains(matchedKw, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun fallbackModeName(slice: String, idx: Int): String {
        return when {
            slice.contains("竞技") -> "竞技模式"
            slice.contains("休闲") -> "休闲模式"
            slice.contains("包场") -> "包场模式"
            else -> if (idx % 2 == 0) "休闲模式" else "竞技模式"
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
        return ""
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
        durationMinutesRegex.find(text)?.let {
            return it.groupValues[1].toIntOrNull()?.coerceAtLeast(1)
        }
        if (text.contains("半小时") || text.contains("半个小时")) return 30
        return null
    }

    private fun newId(): String = UUID.randomUUID().toString()
}

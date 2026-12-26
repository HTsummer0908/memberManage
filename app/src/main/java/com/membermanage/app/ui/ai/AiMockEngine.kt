package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.util.Formatters
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * Local deterministic/regex parser & multi-turn slot-filling engine/fallback.
 * Powered by [AiTextNormalizer] & [AiDraftValidator]: preserves exact timestamps and rest gaps,
 * respects billing time rules/add-ons, and never fabricates silent defaults for missing fields.
 */
object AiMockEngine {

    private val amountRegex = Regex("""(\d+(?:\.\d{1,2})?)\s*(?:元|块钱|块|rmb|RMB)?""")
    private val giftRegex = Regex("""送\s*(\d+(?:\.\d{1,2})?)\s*(?:元|块钱|块)?""")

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

        val clauses = splitClauses(trimmed, members)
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
                if (crossModeCount > 0) append("（含分段/交叉模式）")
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
        val hasRechargeSwitch = text.contains("充值") && pending.kind != AiDraftKind.RECHARGE
        if (hasRechargeSwitch) return false
        if (text.contains("；") || text.contains(";")) return false
        return text.length <= 90
    }

    private fun mergeFollowUpIntoDraft(
        pending: AiBillDraft,
        followUp: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): AiBillDraft {
        val analysis = AiTextNormalizer.analyze(followUp, members, billingConfigs, now)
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
            val hintName = extractCustomerHint(followUp, analysis.normalizedText)
            val isWalkInConfirmed = signals.hasExplicitWalkInHint ||
                followUp.contains("新客") || followUp.contains("散客") ||
                followUp.contains("确认") || followUp.contains("是的") || followUp == "是"
            if (hintName.isNotBlank()) {
                updated = updated.copy(
                    displayCustomerName = hintName,
                    createWalkInIfUnmatched = true,
                    isCustomerConfirmed = isWalkInConfirmed
                )
            } else if (isWalkInConfirmed) {
                updated = updated.copy(
                    createWalkInIfUnmatched = true,
                    isCustomerConfirmed = true
                )
            }
        }

        // Optional date adjustment in follow-up
        if (analysis.hasExplicitDate) {
            updated = AiDraftCalculator.shiftDraftToDate(updated, analysis.detectedDate, billingConfigs)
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
                val moneySearch = AiTextNormalizer.stripDateTokensForMoneySearch(analysis.normalizedText)
                val cleanNormalized = giftRegex.replace(moneySearch, " ")
                val yuan = amountRegex.findAll(cleanNormalized).mapNotNull { it.groupValues[1].toDoubleOrNull() }.firstOrNull { it > 0 }
                    ?: if (Regex("""^\s*\d+(?:\.\d{1,2})?\s*$""").matches(moneySearch)) moneySearch.trim().toDoubleOrNull() else null
                val giftYuan = giftRegex.find(moneySearch)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
                if ((signals.hasAmountSignal || Regex("""^\s*\d+(?:\.\d{1,2})?\s*$""").matches(moneySearch)) && yuan != null && yuan > 0) {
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

            AiDraftKind.MANUAL_CONSUME -> {
                val moneySearch = AiTextNormalizer.stripDateTokensForMoneySearch(analysis.normalizedText)
                val yuan = amountRegex.findAll(moneySearch).mapNotNull { it.groupValues[1].toDoubleOrNull() }.lastOrNull { it > 0 }
                    ?: if (Regex("""^\s*\d+(?:\.\d{1,2})?\s*$""").matches(moneySearch)) moneySearch.trim().toDoubleOrNull() else null
                if ((signals.hasAmountSignal || Regex("""^\s*\d+(?:\.\d{1,2})?\s*$""").matches(moneySearch)) && yuan != null && yuan > 0) {
                    val cents = (yuan * 100).toLong()
                    updated = updated.copy(
                        calculatedAmountCents = cents,
                        finalAmountCents = cents,
                        isAmountConfirmed = true
                    )
                }
            }

            AiDraftKind.PLAY_CONSUME -> {
                val parsedSegs = parsePlaySegments(analysis, billingConfigs, now)
                val hadUnconfirmedTimeOrConfig = updated.segments.any { !it.isTimeConfirmed || !it.isConfigConfirmed }
                val finalSegs = when {
                    // User replaced an unconfirmed single segment with multi-segment details in follow-up
                    hadUnconfirmedTimeOrConfig && parsedSegs.size >= updated.segments.size && parsedSegs.any { it.isTimeConfirmed } ->
                        parsedSegs.mapIndexed { idx, newSeg ->
                            val oldSeg = updated.segments.getOrNull(idx) ?: updated.segments.firstOrNull()
                            newSeg.copy(
                                configId = if (newSeg.isConfigConfirmed) newSeg.configId else (oldSeg?.configId ?: newSeg.configId),
                                configName = if (newSeg.isConfigConfirmed) newSeg.configName else (oldSeg?.configName ?: newSeg.configName),
                                isConfigConfirmed = newSeg.isConfigConfirmed || (oldSeg?.isConfigConfirmed == true)
                            )
                        }
                    // Pending segments already confirmed and follow-up clearly adds a new time span ("然后3点17到3点24休闲")
                    !hadUnconfirmedTimeOrConfig && analysis.timeSpans.isNotEmpty() ->
                        updated.segments + parsedSegs
                    else ->
                        updated.segments.mapIndexed { idx, oldSeg ->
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
                }

                // Update add-ons if user mentioned or negated any in follow-up
                val nextAddons = (updated.selectedAddonNames + analysis.matchedAddons.map { it.name })
                    .distinct()
                    .filterNot { it in analysis.negatedAddonNames }

                updated = AiDraftCalculator.recalculatePlayDraft(
                    updated.copy(segments = finalSegs, selectedAddonNames = nextAddons),
                    billingConfigs
                )
            }
        }

        return AiDraftValidator.revalidateDraft(updated)
    }

    private fun isQueryIntent(text: String): Boolean {
        val hasQueryWord = listOf("多少", "营收", "收入", "统计", "汇总", "查", "余额", "还剩", "回头客", "情况", "怎么样")
            .any { text.contains(it) }
        val hasExplicitBookkeepingTime = AiTextNormalizer.extractTimeSpans(AiTextNormalizer.normalizeText(text)).isNotEmpty() ||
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

    private fun splitClauses(text: String, members: List<MemberEntity>): List<String> {
        val raw = text.split(Regex("""[;\n；。]+|(?:\s*另外\s*)|(?:\s*还有\s*)"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (raw.size > 1) return raw

        // Split on comma ONLY when multiple distinct customers OR distinct top-level intents appear
        val commaParts = text.split(Regex("""[,，]+""")).map { it.trim() }.filter { it.isNotBlank() }
        if (commaParts.size >= 2) {
            val distinctMembersPerPart = commaParts.mapNotNull { part ->
                members.firstOrNull { it.name.isNotBlank() && part.contains(it.name, ignoreCase = true) }?.id
            }.distinct()
            val rechargePartsCount = commaParts.count { it.contains("充值") || Regex("""充\s*\d""").containsMatchIn(it) }
            if (distinctMembersPerPart.size >= 2 || (distinctMembersPerPart.isNotEmpty() && rechargePartsCount >= 1 && commaParts.size >= 2 && commaParts.all { p ->
                    p.contains("充值") || AiTextNormalizer.extractTimeSpans(AiTextNormalizer.normalizeText(p)).isNotEmpty() || p.contains("买")
                })) {
                return commaParts
            }
        }
        return if (raw.isEmpty()) listOf(text) else raw
    }

    private fun parseClauseToDraft(
        clause: String,
        fullText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): AiBillDraft? {
        val analysis = AiTextNormalizer.analyze(clause, members, billingConfigs, now)
        val normalized = analysis.normalizedText
        val matchedMember = analysis.matchedMembers.maxByOrNull { it.name.length }
        val extractedName = matchedMember?.name ?: extractCustomerHint(clause, normalized)
        val isCustomerConfirmed = matchedMember != null || analysis.hasExplicitWalkInHint
        val paymentMode = detectPaymentMode(clause, fullText, matchedMember)
        val fullAnalysis = if (clause == fullText) analysis else AiTextNormalizer.analyze(fullText, members, billingConfigs, now)
        val isPaymentModeConfirmed = analysis.hasExplicitPaymentMode || fullAnalysis.hasExplicitPaymentMode
        val resolvedDate = if (analysis.hasExplicitDate) analysis.detectedDate else fullAnalysis.detectedDate
        val draftOccurredAt = LocalDateTime.of(resolvedDate, now.toLocalTime())

        // 1. Recharge intent
        if (normalized.contains("充值") || (normalized.contains("充") && Regex("""充\s*\d""").containsMatchIn(normalized))) {
            val moneySearch = AiTextNormalizer.stripDateTokensForMoneySearch(normalized)
            val cleanClause = giftRegex.replace(moneySearch, " ")
            val rechargeYuan = amountRegex.findAll(cleanClause)
                .mapNotNull { it.groupValues[1].toDoubleOrNull() }
                .firstOrNull { it > 0 }
            val giftYuan = giftRegex.find(moneySearch)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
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
                isAmountConfirmed = rechargeYuan != null && amountCents > 0L,
                occurredAt = draftOccurredAt
            )
            return AiDraftValidator.revalidateDraft(draft)
        }

        // 2. Manual consume intent
        val hasPlayHint = analysis.timeSpans.isNotEmpty() ||
            analysis.standaloneDurationsMinutes.isNotEmpty() ||
            analysis.matchedConfigs.isNotEmpty() ||
            normalized.contains("模式") ||
            normalized.contains("游玩") ||
            normalized.contains("玩了") ||
            normalized.contains("开台") ||
            normalized.contains("开局") ||
            Regex("""开(?:休闲|竞技|包场|畅玩)""").containsMatchIn(normalized) ||
            normalized.contains("玩")

        if (!hasPlayHint && (normalized.contains("买") || normalized.contains("水") || normalized.contains("饮料") || normalized.contains("消费") || normalized.contains("花"))) {
            val moneySearch = AiTextNormalizer.stripDateTokensForMoneySearch(normalized)
            val yuan = amountRegex.findAll(moneySearch)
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
                isAmountConfirmed = yuan != null && cents > 0L,
                occurredAt = draftOccurredAt
            )
            return AiDraftValidator.revalidateDraft(draft)
        }

        if (!hasPlayHint && matchedMember == null && analysis.amountValuesYuan.isEmpty()) {
            return null
        }

        // 3. Play consume intent (supports exact timestamps with gaps AND multi-segment cross-mode)
        val effectiveAnalysis = if (analysis.hasExplicitDate || !fullAnalysis.hasExplicitDate) {
            analysis
        } else {
            val spansShifted = analysis.timeSpans.map { span ->
                val dayDelta = java.time.temporal.ChronoUnit.DAYS.between(span.startTime.toLocalDate(), resolvedDate)
                span.copy(
                    startTime = span.startTime.plusDays(dayDelta),
                    endTime = span.endTime.plusDays(dayDelta)
                )
            }
            analysis.copy(detectedDate = resolvedDate, hasExplicitDate = true, timeSpans = spansShifted)
        }
        val segments = parsePlaySegments(effectiveAnalysis, billingConfigs, draftOccurredAt)
        val segmentConfigs = segments.mapNotNull { seg -> billingConfigs.firstOrNull { it.config.id == seg.configId } }
        val defaultAddons = segmentConfigs
            .flatMap { it.addons }
            .filter { it.defaultEnabled && it.name !in analysis.negatedAddonNames }
            .map { it.name }
        val matchedAddonNames = (analysis.matchedAddons.map { it.name } + defaultAddons)
            .distinct()
            .filterNot { it in analysis.negatedAddonNames }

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
            selectedAddonNames = matchedAddonNames,
            calculatedAmountCents = 0L,
            finalAmountCents = 0L,
            note = if (segments.size > 1) "多段组合游玩" else "",
            sourceSnippet = clause,
            isCustomerConfirmed = isCustomerConfirmed,
            isPaymentModeConfirmed = isPaymentModeConfirmed,
            isAmountConfirmed = true,
            occurredAt = segments.firstOrNull()?.startTime ?: draftOccurredAt
        )
        return AiDraftValidator.revalidateDraft(
            AiDraftCalculator.recalculatePlayDraft(baseDraft, billingConfigs)
        )
    }

    private fun parsePlaySegments(
        analysis: AiNormalizedAnalysis,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime
    ): List<AiPlaySegmentDraft> {
        val singleConfigOnly = billingConfigs.size <= 1
        val spans = analysis.timeSpans
        val segments = mutableListOf<AiPlaySegmentDraft>()

        if (spans.isNotEmpty()) {
            spans.forEachIndexed { idx, span ->
                val sliceMatch = AiTextNormalizer.findBestMatchingConfig(span.rawSlice, billingConfigs)
                val fullMatch = if (spans.size == 1 && sliceMatch == null) {
                    AiTextNormalizer.findBestMatchingConfig(analysis.normalizedText, billingConfigs)
                } else null
                val matchedCfg = sliceMatch ?: fullMatch
                val resolvedCfg = matchedCfg
                    ?: billingConfigs.firstOrNull { it.config.isDefault }
                    ?: billingConfigs.firstOrNull()

                val hasTimeRules = resolvedCfg?.let { it.rules.isNotEmpty() || it.addons.any { a -> a.hasTimeRange } } == true
                val timeConfirmed = span.hasExplicitStartClock || (!hasTimeRules && span.durationMinutesOnly != null)

                segments.add(
                    AiPlaySegmentDraft(
                        id = newId(),
                        configId = resolvedCfg?.config?.id,
                        configName = resolvedCfg?.config?.name ?: fallbackModeName(span.rawSlice, idx),
                        startTime = span.startTime,
                        endTime = span.endTime,
                        actualMinutes = 0,
                        billedMinutes = 0,
                        baseAmountCents = 0L,
                        isTimeConfirmed = timeConfirmed,
                        isConfigConfirmed = matchedCfg != null || singleConfigOnly
                    )
                )
            }

            // Check if user appended an extra duration clause AFTER the last clock span ("...然后玩1小时竞技")
            val lastSpan = spans.last()
            if (lastSpan.rangeEnd in 1 until analysis.normalizedText.length) {
                val tail = analysis.normalizedText.substring(lastSpan.rangeEnd)
                val extraMins = AiTextNormalizer.parseFirstDurationMinutes(tail)
                val extraCfg = AiTextNormalizer.findBestMatchingConfig(tail, billingConfigs)
                if (extraMins != null && (tail.contains("转") || tail.contains("再") || tail.contains("然后") || tail.contains("接着") || extraCfg != null)) {
                    val start = lastSpan.endTime
                    val end = start.plusMinutes(extraMins.toLong())
                    val resolvedCfg = extraCfg ?: billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()
                    segments.add(
                        AiPlaySegmentDraft(
                            id = newId(),
                            configId = resolvedCfg?.config?.id,
                            configName = resolvedCfg?.config?.name ?: fallbackModeName(tail, segments.size),
                            startTime = start,
                            endTime = end,
                            actualMinutes = 0,
                            billedMinutes = 0,
                            baseAmountCents = 0L,
                            isTimeConfirmed = true,
                            isConfigConfirmed = extraCfg != null || singleConfigOnly
                        )
                    )
                }
            }
            return segments
        }

        // Fallback: no clock spans — check pure duration or unconfirmed placeholder
        val durMins = analysis.standaloneDurationsMinutes.firstOrNull()
        val end = now.withSecond(0).withNano(0)
        val start = end.minusMinutes((durMins ?: 60).toLong())
        val matchedCfg = AiTextNormalizer.findBestMatchingConfig(analysis.normalizedText, billingConfigs)
        val resolvedCfg = matchedCfg ?: billingConfigs.firstOrNull { it.config.isDefault } ?: billingConfigs.firstOrNull()
        val hasTimeRules = resolvedCfg?.let { it.rules.isNotEmpty() || it.addons.any { a -> a.hasTimeRange } } == true
        val timeConfirmed = durMins != null && !hasTimeRules

        segments.add(
            AiPlaySegmentDraft(
                id = newId(),
                configId = resolvedCfg?.config?.id,
                configName = resolvedCfg?.config?.name ?: "未指定模式",
                startTime = start,
                endTime = end,
                actualMinutes = 0,
                billedMinutes = 0,
                baseAmountCents = 0L,
                isTimeConfirmed = timeConfirmed,
                isConfigConfirmed = matchedCfg != null || singleConfigOnly
            )
        )
        return segments
    }

    private fun fallbackModeName(slice: String, idx: Int): String {
        return when {
            slice.contains("竞技") -> "竞技模式"
            slice.contains("休闲") -> "休闲模式"
            slice.contains("包场") -> "包场模式"
            else -> if (idx % 2 == 0) "休闲模式" else "竞技模式"
        }
    }

    internal fun extractCustomerHint(rawClause: String, normalizedClause: String = rawClause): String {
        val boundaryLookahead = "(?=[今昨前上下晚中早凌半夜开玩买充花付收从在，,、\\s\\d]|$)"
        val stopWords = setOf("今天", "今晚", "昨晚", "昨天", "前天", "大前天", "上周", "凌晨", "下午", "晚上", "上午", "早上", "中午", "休闲", "竞技", "包场", "畅玩", "现结", "微信", "充值", "消费", "买水", "游玩")

        for (candidateText in listOf(
            AiTextNormalizer.stripLeadingDatePhrases(normalizedClause),
            AiTextNormalizer.stripLeadingDatePhrases(rawClause)
        )) {
            val prefixedMatch = Regex("""(?:客户|会员|散客|新客|客人|顾客|朋友)\s*([\u4e00-\u9fa5A-Za-z0-9]{1,8}?)$boundaryLookahead""")
                .find(candidateText)
            if (prefixedMatch != null) {
                val cand = prefixedMatch.groupValues[1].trim()
                if (cand.isNotBlank() && cand !in stopWords) return cand
            }

            val leadMatch = Regex("""^(?:给|帮)?([\u4e00-\u9fa5]{1,4}?)$boundaryLookahead""")
                .find(candidateText.trim())
            if (leadMatch != null) {
                val cand = leadMatch.groupValues[1].trim()
                if (cand.isNotBlank() && cand !in stopWords && !cand.startsWith("开") && !cand.startsWith("玩") && !cand.startsWith("充")) {
                    return cand
                }
            }
        }
        return ""
    }

    private fun detectPaymentMode(
        clause: String,
        fullText: String,
        member: MemberEntity?
    ): String {
        val combined = "$clause $fullText"
        return when {
            listOf("现结", "微信", "支付宝", "现金", "转账", "扫码", "二维码", "付现", "直付", "直接付").any { combined.contains(it) } ->
                PaymentMode.DIRECT_PAY
            listOf("扣余额", "余额扣", "刷卡", "扣卡", "会员卡", "卡内", "挂账").any { combined.contains(it) } ||
                Regex("""(?<!无)余额""").containsMatchIn(combined) ->
                PaymentMode.BALANCE
            member != null -> PaymentMode.BALANCE
            else -> PaymentMode.DIRECT_PAY
        }
    }

    private fun newId(): String = UUID.randomUUID().toString()
}

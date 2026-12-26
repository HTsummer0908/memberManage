package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.util.Formatters
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class AiInputSignals(
    val detectedDate: LocalDate = LocalDate.now(),
    val hasExplicitDate: Boolean = false,
    val hasTimeRange: Boolean,
    val hasDuration: Boolean,
    val hasAmountSignal: Boolean,
    val hasExplicitPaymentMode: Boolean,
    val hasExplicitWalkInHint: Boolean,
    val matchedMembers: List<MemberEntity>,
    val matchedConfigNames: List<String>,
    val matchedAddonNames: List<String> = emptyList(),
    val negatedAddonNames: Set<String> = emptySet(),
    val detectedTimeSpans: List<ExtractedTimeSpan> = emptyList()
) {
    val hasAnyPlayTiming: Boolean
        get() = hasTimeRange || hasDuration || detectedTimeSpans.isNotEmpty()
}

data class AiAuditReport(
    val drafts: List<AiBillDraft>,
    val anomalies: List<String>
) {
    val hasAnomalies: Boolean get() = anomalies.isNotEmpty()
}

/**
 * Deterministic regex/rule auditor that prevents AI hallucinations or silent defaults on
 * required bookkeeping fields, flagging incomplete slots and extraction anomalies.
 */
object AiDraftValidator {

    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

    private val placeholderCustomerNames = setOf(
        "待确认客户", "待确认新散客", "客户", "客人", "散客", "新客", "临时客", "某人", "未知"
    )

    fun inspectInputSignals(
        rawText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>,
        now: LocalDateTime = LocalDateTime.now()
    ): AiInputSignals {
        val analysis = AiTextNormalizer.analyze(rawText, members, billingConfigs, now)
        return AiInputSignals(
            detectedDate = analysis.detectedDate,
            hasExplicitDate = analysis.hasExplicitDate,
            hasTimeRange = analysis.timeSpans.any { it.hasExplicitStartClock },
            hasDuration = analysis.standaloneDurationsMinutes.isNotEmpty(),
            hasAmountSignal = analysis.amountValuesYuan.isNotEmpty(),
            hasExplicitPaymentMode = analysis.hasExplicitPaymentMode,
            hasExplicitWalkInHint = analysis.hasExplicitWalkInHint,
            matchedMembers = analysis.matchedMembers,
            matchedConfigNames = analysis.matchedConfigs.map { it.config.name }.distinct(),
            matchedAddonNames = analysis.matchedAddons.map { it.name }.distinct(),
            negatedAddonNames = analysis.negatedAddonNames,
            detectedTimeSpans = analysis.timeSpans
        )
    }

    /**
     * Re-computes `missingFields` on a draft based on its current confirmed flags and field values.
     * Used both right after parsing and whenever the user edits any field on the draft card.
     */
    fun revalidateDraft(draft: AiBillDraft): AiBillDraft {
        val missing = mutableListOf<AiMissingField>()

        val cleanName = draft.displayCustomerName.trim()
        if (cleanName.isEmpty() || cleanName in placeholderCustomerNames) {
            missing.add(AiMissingField.CUSTOMER)
        } else if (!draft.isMatchedMember && !draft.isCustomerConfirmed) {
            missing.add(AiMissingField.CUSTOMER_CONFIRM)
        }

        when (draft.kind) {
            AiDraftKind.RECHARGE -> {
                if (!draft.isAmountConfirmed || draft.finalAmountCents <= 0L) {
                    missing.add(AiMissingField.RECHARGE_AMOUNT)
                }
            }

            AiDraftKind.MANUAL_CONSUME -> {
                if (!draft.isAmountConfirmed || draft.finalAmountCents <= 0L) {
                    missing.add(AiMissingField.CONSUME_AMOUNT)
                }
                if (!draft.isPaymentModeConfirmed) {
                    missing.add(AiMissingField.PAYMENT_MODE)
                }
            }

            AiDraftKind.PLAY_CONSUME -> {
                if (draft.segments.isEmpty() || draft.segments.any { !it.isConfigConfirmed || it.configName.isBlank() }) {
                    missing.add(AiMissingField.BILLING_CONFIG)
                }
                val hasInvalidTime = draft.segments.isEmpty() ||
                    draft.segments.any { !it.isTimeConfirmed || !it.endTime.isAfter(it.startTime) } ||
                    hasOverlappingSegments(draft.segments)
                if (hasInvalidTime) {
                    missing.add(AiMissingField.PLAY_TIME)
                }
                if (!draft.isPaymentModeConfirmed) {
                    missing.add(AiMissingField.PAYMENT_MODE)
                }
            }
        }

        return draft.copy(missingFields = missing.distinct().map { it.key })
    }

    fun hasOverlappingSegments(segments: List<AiPlaySegmentDraft>): Boolean {
        if (segments.size <= 1) return false
        return segments.zipWithNext().any { (a, b) -> b.startTime.isBefore(a.endTime) }
    }

    /**
     * Cross-checks extracted drafts against local regex time-span detections & chronological sanity.
     * Used by [AiLlmClient] to decide if a Repair Pass is needed before presenting to the user.
     */
    fun auditConsistency(
        drafts: List<AiBillDraft>,
        signals: AiInputSignals
    ): AiAuditReport {
        val anomalies = mutableListOf<String>()

        drafts.forEachIndexed { draftIdx, draft ->
            if (draft.kind == AiDraftKind.PLAY_CONSUME) {
                if (hasOverlappingSegments(draft.segments)) {
                    anomalies.add("第${draftIdx + 1}条存在相邻时段重叠（前段结束晚于后段开始），请核对每段真实的起止时间。")
                }
                val explicitRegexSpans = signals.detectedTimeSpans.filter { it.hasExplicitStartClock }
                if (drafts.size == 1 && explicitRegexSpans.size >= 2) {
                    val expectedPairs = explicitRegexSpans.map {
                        it.startTime.format(timeFmt) to it.endTime.format(timeFmt)
                    }
                    val actualPairs = draft.segments.filter { it.isTimeConfirmed }.map {
                        it.startTime.format(timeFmt) to it.endTime.format(timeFmt)
                    }
                    if (actualPairs != expectedPairs) {
                        val expStr = expectedPairs.joinToString("、") { "${it.first}~${it.second}" }
                        val actStr = actualPairs.joinToString("、") { "${it.first}~${it.second}" }.ifBlank { "无" }
                        anomalies.add("原文明确提到 ${explicitRegexSpans.size} 段起止时间 [$expStr]，当前提取为 [$actStr]，请严格保留每段起止时间与中间间隔，不要强行首尾相连或改动分钟数。")
                    }
                }
            }
        }

        val auditedDrafts = drafts.map { revalidateDraft(it) }
        return AiAuditReport(drafts = auditedDrafts, anomalies = anomalies)
    }

    /**
     * Builds a structured human-readable report of what was recognized and what required fields
     * are still missing across all drafts, for either direct display or LLM clarification.
     */
    fun buildClarificationSummary(
        drafts: List<AiBillDraft>,
        billingConfigs: List<BillingConfigWithRules>
    ): String {
        val incomplete = drafts.filter { it.hasMissingFields }
        if (incomplete.isEmpty()) return ""

        val configChoices = billingConfigs.joinToString(" / ") { it.config.name }
        return buildString {
            incomplete.forEachIndexed { idx, d ->
                val who = d.displayCustomerName.ifBlank { "未命名客户" }
                val recognized = buildRecognizedSnippet(d)
                if (incomplete.size > 1) {
                    append("${idx + 1}. 【${d.kind.label} · $who】")
                } else {
                    append("【${d.kind.label} · $who】")
                }
                if (recognized.isNotBlank()) {
                    append("已识别：$recognized；")
                }
                val questions = d.missingFields.mapNotNull { AiMissingField.fromKey(it) }.map { field ->
                    when (field) {
                        AiMissingField.BILLING_CONFIG ->
                            if (configChoices.isNotBlank()) "选择计费模式（可选：$configChoices）" else field.question
                        else -> field.question
                    }
                }
                append("还需确认：")
                append(questions.joinToString("；"))
                if (idx < incomplete.lastIndex) append("\n")
            }
            append("\n可直接回复补充上述信息，或在下方卡片点选完善。")
        }
    }

    private fun buildRecognizedSnippet(draft: AiBillDraft): String {
        return when (draft.kind) {
            AiDraftKind.PLAY_CONSUME -> {
                val segText = draft.segments.mapIndexedNotNull { idx, seg ->
                    val tStr = if (seg.isTimeConfirmed) "${seg.startTime.format(timeFmt)}~${seg.endTime.format(timeFmt)}" else "时间待定"
                    val cStr = if (seg.isConfigConfirmed) seg.configName else "模式待定"
                    if (!seg.isTimeConfirmed && !seg.isConfigConfirmed) null else "段${idx + 1} $tStr $cStr"
                }.joinToString(" + ")
                val addonText = if (draft.selectedAddonNames.isNotEmpty()) {
                    "（附加：${draft.selectedAddonNames.joinToString("、")}）"
                } else ""
                val feeHint = if (draft.segments.all { it.isTimeConfirmed && it.isConfigConfirmed }) {
                    " · 暂算 ${Formatters.formatCents(draft.finalAmountCents)}"
                } else ""
                "$segText$addonText$feeHint".trim()
            }
            AiDraftKind.RECHARGE -> if (draft.isAmountConfirmed) "充值 ¥${Formatters.formatCentsInput(draft.finalAmountCents)}" else ""
            AiDraftKind.MANUAL_CONSUME -> if (draft.isAmountConfirmed) "消费 ¥${Formatters.formatCentsInput(draft.finalAmountCents)}" else ""
        }
    }
}

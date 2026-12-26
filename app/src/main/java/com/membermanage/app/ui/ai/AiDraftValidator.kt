package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity

data class AiInputSignals(
    val hasTimeRange: Boolean,
    val hasDuration: Boolean,
    val hasAmountSignal: Boolean,
    val hasExplicitPaymentMode: Boolean,
    val hasExplicitWalkInHint: Boolean,
    val matchedMembers: List<MemberEntity>,
    val matchedConfigNames: List<String>
) {
    val hasAnyPlayTiming: Boolean
        get() = hasTimeRange || hasDuration
}

/**
 * Deterministic regex/rule auditor that prevents AI hallucinations or silent defaults on
 * required bookkeeping fields, flagging incomplete slots for user confirmation or follow-up.
 */
object AiDraftValidator {

    private val timeRangeRegex = Regex("""(\d{1,2})[:：点时](\d{0,2})(分|半)?\s*[到至\-~—]\s*(\d{1,2})[:：点时](\d{0,2})(分|半)?""")
    private val durationRegex = Regex("""(\d+(?:\.\d+)?\s*(?:个?小时|小时|分钟|分|h|H)|半个?小时|\d+\s*个半小时)""")
    private val explicitAmountRegex = Regex("""(?:(\d+(?:\.\d{1,2})?)\s*(?:元|块|rmb|RMB)|(?:充|充值|花|花了|消费|付|收|买.*花?)\s*(\d+(?:\.\d{1,2})?))""")
    private val paymentKeywordRegex = Regex("""(现结|微信|支付宝|现金|转账|扫码|扣余额|余额|刷卡|扣卡)""")
    private val walkInHintRegex = Regex("""(散客|新客|临时客|临时|新来的)""")
    private val configKeywordPool = listOf("竞技", "休闲", "包场", "畅玩", "会员", "普通")

    private val placeholderCustomerNames = setOf(
        "待确认客户", "待确认新散客", "客户", "客人", "散客", "新客", "临时客", "某人", "未知"
    )

    fun inspectInputSignals(
        rawText: String,
        members: List<MemberEntity>,
        billingConfigs: List<BillingConfigWithRules>
    ): AiInputSignals {
        val matchedMembers = members.filter { m ->
            m.name.isNotBlank() && rawText.contains(m.name, ignoreCase = true)
        }
        val matchedConfigNames = billingConfigs.map { it.config.name }.filter { name ->
            rawText.contains(name, ignoreCase = true) ||
                configKeywordPool.any { kw -> rawText.contains(kw) && name.contains(kw, ignoreCase = true) }
        }.distinct()

        return AiInputSignals(
            hasTimeRange = timeRangeRegex.containsMatchIn(rawText),
            hasDuration = durationRegex.containsMatchIn(rawText),
            hasAmountSignal = explicitAmountRegex.containsMatchIn(rawText),
            hasExplicitPaymentMode = paymentKeywordRegex.containsMatchIn(rawText),
            hasExplicitWalkInHint = walkInHintRegex.containsMatchIn(rawText),
            matchedMembers = matchedMembers,
            matchedConfigNames = matchedConfigNames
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
                if (draft.segments.isEmpty() || draft.segments.any { !it.isTimeConfirmed || !it.endTime.isAfter(it.startTime) }) {
                    missing.add(AiMissingField.PLAY_TIME)
                }
                if (!draft.isPaymentModeConfirmed) {
                    missing.add(AiMissingField.PAYMENT_MODE)
                }
            }
        }

        return draft.copy(missingFields = missing.distinct().map { it.key })
    }

    /**
     * Builds a structured human-readable report of what was recognized and what required fields
     * are still missing across all drafts, for either direct display or LLM Stage-2 clarification.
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
                if (incomplete.size > 1) {
                    append("${idx + 1}. 【${d.kind.label} · $who】")
                } else {
                    append("【${d.kind.label} · $who】")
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
            append("\n可直接回复补充上述信息，或在下方卡片点击缺失项快速完善。")
        }
    }
}

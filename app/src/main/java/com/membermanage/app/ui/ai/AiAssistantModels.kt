package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.BillingSegment
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

enum class AiProviderPreset(
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val hint: String
) {
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        defaultModel = "deepseek-chat",
        hint = "只需粘贴 DeepSeek API Key，性价比高，中文口语解析稳定"
    ),
    QWEN(
        displayName = "通义千问",
        defaultBaseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        defaultModel = "qwen-plus",
        hint = "阿里云百炼 OpenAI 兼容模式，只需粘贴 API Key"
    ),
    ZHIPU(
        displayName = "智谱 GLM",
        defaultBaseUrl = "https://open.bigmodel.cn/api/paas/v4",
        defaultModel = "glm-4-flash",
        hint = "智谱开放平台 API Key，响应快"
    ),
    CUSTOM(
        displayName = "自定义兼容接口",
        defaultBaseUrl = "",
        defaultModel = "",
        hint = "支持任何 OpenAI /v1/chat/completions 兼容服务"
    )
}

data class AiProviderConfig(
    val preset: AiProviderPreset = AiProviderPreset.DEEPSEEK,
    val baseUrl: String = AiProviderPreset.DEEPSEEK.defaultBaseUrl,
    val model: String = AiProviderPreset.DEEPSEEK.defaultModel,
    val apiKey: String = "",
    val isMockPreviewMode: Boolean = true
)

enum class AiDraftStatus {
    PENDING_VERIFY,
    CONFIRMED,
    DISMISSED
}

enum class AiDraftKind(val label: String) {
    PLAY_CONSUME("游玩计费"),
    RECHARGE("会员充值"),
    MANUAL_CONSUME("其他消费")
}

enum class AiMissingField(
    val key: String,
    val label: String,
    val question: String
) {
    CUSTOMER("customer", "客户姓名", "这位客户叫什么名字？"),
    CUSTOMER_CONFIRM("customer_confirm", "确认新客/选人", "会员库未找到此人，是新建临时客还是从已有会员中选择？"),
    BILLING_CONFIG("billing_config", "计费模式", "使用的是哪种计费模式/方案？"),
    PLAY_TIME("play_time", "游玩时间/时长", "游玩起止时间是几点到几点（或玩了多久）？"),
    PAYMENT_MODE("payment_mode", "结算方式", "这笔是「扣会员余额」还是「当场现结」？"),
    RECHARGE_AMOUNT("recharge_amount", "充值金额", "充值金额是多少元？"),
    CONSUME_AMOUNT("consume_amount", "消费金额", "这笔消费金额是多少元？");

    companion object {
        fun fromKey(key: String): AiMissingField? = entries.firstOrNull { it.key == key }
    }
}

data class AiPlaySegmentDraft(
    val id: String,
    val configId: Long?,
    val configName: String,
    val startTime: LocalDateTime,
    val endTime: LocalDateTime,
    val actualMinutes: Int,
    val billedMinutes: Int,
    val baseAmountCents: Long,
    val billingSegments: List<BillingSegment> = emptyList(),
    val isTimeConfirmed: Boolean = true,
    val isConfigConfirmed: Boolean = true
)

data class AiBillDraft(
    val id: String,
    val kind: AiDraftKind,
    val matchedMemberId: Long?,
    val displayCustomerName: String,
    val isMatchedMember: Boolean,
    val memberBalanceCents: Long = 0L,
    val createWalkInIfUnmatched: Boolean = true,
    val paymentMode: String = PaymentMode.BALANCE,
    val segments: List<AiPlaySegmentDraft> = emptyList(),
    val selectedAddonNames: List<String> = emptyList(),
    val addonTotalCents: Long = 0L,
    val giftCents: Long = 0L,
    val calculatedAmountCents: Long,
    val finalAmountCents: Long,
    val note: String = "",
    val sourceSnippet: String = "",
    val status: AiDraftStatus = AiDraftStatus.PENDING_VERIFY,
    val isCustomerConfirmed: Boolean = true,
    val isPaymentModeConfirmed: Boolean = true,
    val isAmountConfirmed: Boolean = true,
    val missingFields: List<String> = emptyList(),
    val confirmedTxId: Long? = null,
    val confirmedAtMillis: Long? = null
) {
    val totalPlayMinutes: Int
        get() = segments.sumOf { it.actualMinutes }

    val hasMissingFields: Boolean
        get() = missingFields.isNotEmpty()

    val combinedConfigTitle: String
        get() = when {
            segments.isEmpty() -> "游玩计费"
            segments.map { it.configName }.distinct().size == 1 -> segments.first().configName
            else -> segments.map { it.configName }.distinct().joinToString(" + ")
        }
}

data class AiQueryMetric(
    val label: String,
    val value: String,
    val isHighlight: Boolean = false
)

data class AiQuerySummaryCard(
    val title: String,
    val subtitle: String,
    val metrics: List<AiQueryMetric>,
    val footnote: String = ""
)

enum class AiMessageRole {
    USER,
    ASSISTANT
}

data class AiChatMessage(
    val id: String,
    val role: AiMessageRole,
    val text: String,
    val queryCard: AiQuerySummaryCard? = null,
    val drafts: List<AiBillDraft> = emptyList(),
    val createdAtMillis: Long = System.currentTimeMillis()
)

object AiDraftCalculator {

    /**
     * Recalculates every contiguous play segment and order-level add-ons using the real [BillingCalculator].
     */
    fun recalculatePlayDraft(
        draft: AiBillDraft,
        billingConfigs: List<BillingConfigWithRules>,
        preserveCustomAmount: Boolean = false
    ): AiBillDraft {
        if (draft.kind != AiDraftKind.PLAY_CONSUME || draft.segments.isEmpty()) return draft

        val previousTotal = draft.calculatedAmountCents
        val recalculatedSegments = draft.segments.map { seg ->
            val matchedCfg = billingConfigs.firstOrNull { it.config.id == seg.configId }
                ?: billingConfigs.firstOrNull { it.config.name == seg.configName }
                ?: billingConfigs.firstOrNull { it.config.isDefault }
                ?: billingConfigs.firstOrNull()

            if (matchedCfg != null) {
                val res = BillingCalculator.calculate(
                    rawStart = seg.startTime,
                    rawEnd = seg.endTime,
                    config = matchedCfg.config,
                    rules = matchedCfg.rules,
                    selectedAddons = emptyList()
                )
                seg.copy(
                    configId = matchedCfg.config.id,
                    configName = matchedCfg.config.name,
                    actualMinutes = res.actualMinutes,
                    billedMinutes = res.billedMinutes,
                    baseAmountCents = res.baseTotalCents,
                    billingSegments = res.segments
                )
            } else {
                val mins = ChronoUnit.MINUTES.between(seg.startTime, seg.endTime).toInt().coerceAtLeast(0)
                val fallbackCents = ((mins + 29) / 30) * 1000L
                seg.copy(
                    actualMinutes = mins,
                    billedMinutes = mins,
                    baseAmountCents = fallbackCents,
                    billingSegments = emptyList()
                )
            }
        }

        // Order-level add-ons are computed across the overall play duration using distinct add-on definitions
        val allAvailableAddons = billingConfigs
            .flatMap { it.addons }
            .distinctBy { it.name }
        val selectedAddons = allAvailableAddons.filter { it.name in draft.selectedAddonNames }
        val overallStart = recalculatedSegments.first().startTime
        val overallEnd = recalculatedSegments.last().endTime
        val overallMinutes = recalculatedSegments.sumOf { it.billedMinutes }
        val primaryConfig = billingConfigs.firstOrNull { it.config.id == recalculatedSegments.first().configId }
            ?: billingConfigs.firstOrNull()

        val addonCents = if (primaryConfig != null && selectedAddons.isNotEmpty() && overallMinutes > 0) {
            selectedAddons.sumOf { addon ->
                BillingCalculator.previewAddonForRange(
                    rawStart = overallStart,
                    rawEnd = overallEnd,
                    config = primaryConfig.config,
                    addon = addon
                ).amountCents
            }
        } else {
            draft.selectedAddonNames.size * 500L
        }

        val newCalculated = recalculatedSegments.sumOf { it.baseAmountCents } + addonCents
        val newFinal = if (preserveCustomAmount && draft.finalAmountCents != previousTotal) {
            draft.finalAmountCents
        } else {
            newCalculated
        }

        return draft.copy(
            segments = recalculatedSegments,
            addonTotalCents = addonCents,
            calculatedAmountCents = newCalculated,
            finalAmountCents = newFinal
        )
    }

    /**
     * Keeps contiguous segment timing consistent whenever a segment's duration or boundary changes.
     */
    fun chainContiguousSegments(segments: List<AiPlaySegmentDraft>): List<AiPlaySegmentDraft> {
        if (segments.size <= 1) return segments
        val result = mutableListOf<AiPlaySegmentDraft>()
        segments.forEachIndexed { idx, seg ->
            if (idx == 0) {
                result.add(seg)
            } else {
                val prevEnd = result[idx - 1].endTime
                val durationMinutes = ChronoUnit.MINUTES.between(seg.startTime, seg.endTime)
                    .toInt()
                    .coerceAtLeast(30)
                result.add(
                    seg.copy(
                        startTime = prevEnd,
                        endTime = prevEnd.plusMinutes(durationMinutes.toLong())
                    )
                )
            }
        }
        return result
    }
}

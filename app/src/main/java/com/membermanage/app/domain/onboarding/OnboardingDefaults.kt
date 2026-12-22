package com.membermanage.app.domain.onboarding

import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.repository.RuleDraft
import com.membermanage.app.domain.billing.BillingCalculator

data class InitialBillingConfig(
    val name: String = DEFAULT_CONFIG_NAME,
    val defaultHourlyPriceCents: Long = DEFAULT_HOURLY_PRICE_CENTS,
    val billingUnitMinutes: Int = DEFAULT_BILLING_UNIT_MINUTES,
    val rules: List<RuleDraft> = DEFAULT_PRICE_RULES
) {
    companion object {
        const val DEFAULT_CONFIG_NAME = "日常默认方案"
        const val DEFAULT_HOURLY_PRICE_CENTS = 2000L
        const val DEFAULT_BILLING_UNIT_MINUTES = 30

        val SUPPORTED_BILLING_UNITS = listOf(1, 15, 30, 60)

        val DEFAULT_PRICE_RULES: List<RuleDraft> = listOf(
            RuleDraft(
                label = "日场",
                startMinuteOfDay = 9 * 60,
                endMinuteOfDay = 18 * 60,
                hourlyPriceCents = 2000L
            ),
            RuleDraft(
                label = "晚场",
                startMinuteOfDay = 18 * 60,
                endMinuteOfDay = 24 * 60,
                hourlyPriceCents = 3000L
            )
        )

        fun simpleUniform(
            name: String = DEFAULT_CONFIG_NAME,
            hourlyPriceCents: Long = DEFAULT_HOURLY_PRICE_CENTS,
            billingUnitMinutes: Int = DEFAULT_BILLING_UNIT_MINUTES
        ): InitialBillingConfig = InitialBillingConfig(
            name = name.trim().ifEmpty { DEFAULT_CONFIG_NAME },
            defaultHourlyPriceCents = hourlyPriceCents,
            billingUnitMinutes = billingUnitMinutes,
            rules = emptyList()
        )
    }
}

data class InitialAccountConfig(
    val customerSources: List<String>,
    val gameTags: List<String>,
    val billingConfig: InitialBillingConfig = InitialBillingConfig()
) {
    companion object {
        fun legacyDefault(): InitialAccountConfig = InitialAccountConfig(
            customerSources = OnboardingDefaults.LEGACY_DEFAULT_SOURCES,
            gameTags = OnboardingDefaults.LEGACY_DEFAULT_GAMES,
            billingConfig = InitialBillingConfig()
        )

        fun fromCustom(
            customerSources: List<String>,
            gameTags: List<String>,
            billingConfig: InitialBillingConfig = InitialBillingConfig()
        ): InitialAccountConfig = InitialAccountConfig(
            customerSources = OnboardingTagHelper.normalizeList(customerSources),
            gameTags = OnboardingTagHelper.normalizeList(gameTags),
            billingConfig = billingConfig
        )
    }
}

object OnboardingDefaults {
    val LEGACY_DEFAULT_SOURCES = listOf("闲鱼", "小红书")
    val LEGACY_DEFAULT_GAMES = listOf("桌游", "Switch", "麻将", "剧本杀")

    val SUGGESTED_CUSTOMER_SOURCES = listOf(
        "闲鱼",
        "小红书",
        "微信",
        "QQ"
    )

    val SUGGESTED_GAME_TAGS = listOf(
        "守望先锋",
        "泰拉瑞亚",
        "Steam",
        "WeGame"
    )
}

object OnboardingTagHelper {
    fun normalizeList(raw: Collection<String>): List<String> {
        val result = mutableListOf<String>()
        val seenLower = HashSet<String>()
        for (item in raw) {
            val trimmed = item.trim()
            if (trimmed.isEmpty()) continue
            val key = trimmed.lowercase()
            if (seenLower.add(key)) {
                result.add(trimmed)
            }
        }
        return result
    }

    /**
     * Adds a tag if non-blank and not already present (case-insensitive).
     * Returns null on blank input or duplicate.
     */
    fun addTag(current: List<String>, rawTag: String): Result<List<String>> {
        val trimmed = rawTag.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("名称不能为空"))
        }
        if (current.any { it.equals(trimmed, ignoreCase = true) }) {
            return Result.failure(IllegalArgumentException("「$trimmed」已添加"))
        }
        return Result.success(current + trimmed)
    }

    fun toggleTag(current: List<String>, tag: String): List<String> {
        val trimmed = tag.trim()
        if (trimmed.isEmpty()) return current
        val existingIdx = current.indexOfFirst { it.equals(trimmed, ignoreCase = true) }
        return if (existingIdx >= 0) {
            current.toMutableList().apply { removeAt(existingIdx) }
        } else {
            current + trimmed
        }
    }

    fun removeTag(current: List<String>, tag: String): List<String> {
        return current.filterNot { it.equals(tag.trim(), ignoreCase = true) }
    }
}

object OnboardingBillingValidator {
    fun validate(config: InitialBillingConfig): String? {
        if (config.defaultHourlyPriceCents < 0L) {
            return "默认小时单价不能为负数"
        }
        if (config.billingUnitMinutes !in InitialBillingConfig.SUPPORTED_BILLING_UNITS) {
            return "不支持的计费粒度"
        }
        if (config.rules.isNotEmpty()) {
            val entities = config.rules.mapIndexed { idx, draft ->
                PriceRuleEntity(
                    accountId = 0L,
                    configId = 0L,
                    label = draft.label.trim().ifEmpty { "时段${idx + 1}" },
                    startMinuteOfDay = draft.startMinuteOfDay,
                    endMinuteOfDay = draft.endMinuteOfDay,
                    hourlyPriceCents = draft.hourlyPriceCents,
                    sortOrder = idx
                )
            }
            return BillingCalculator.validateRules(entities)
        }
        return null
    }
}

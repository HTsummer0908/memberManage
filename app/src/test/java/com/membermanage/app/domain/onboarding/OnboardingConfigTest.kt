package com.membermanage.app.domain.onboarding

import com.membermanage.app.data.repository.RuleDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingConfigTest {

    @Test
    fun `suggested candidate lists match expected presets`() {
        assertEquals(
            listOf("闲鱼", "小红书", "微信", "QQ"),
            OnboardingDefaults.SUGGESTED_CUSTOMER_SOURCES
        )
        assertEquals(
            listOf("守望先锋", "泰拉瑞亚", "Steam", "WeGame"),
            OnboardingDefaults.SUGGESTED_GAME_TAGS
        )
    }

    @Test
    fun `custom initial config preserves empty lists without injecting defaults`() {
        val cfg = InitialAccountConfig.fromCustom(
            customerSources = emptyList(),
            gameTags = listOf("   ", ""),
            billingConfig = InitialBillingConfig.simpleUniform(hourlyPriceCents = 2500L, billingUnitMinutes = 15)
        )
        assertTrue(cfg.customerSources.isEmpty())
        assertTrue(cfg.gameTags.isEmpty())
        assertEquals(2500L, cfg.billingConfig.defaultHourlyPriceCents)
        assertEquals(15, cfg.billingConfig.billingUnitMinutes)
        assertTrue(cfg.billingConfig.rules.isEmpty())
    }

    @Test
    fun `tag helper trims, deduplicates case-insensitively, toggles and removes`() {
        val added1 = OnboardingTagHelper.addTag(emptyList(), "  Steam  ").getOrThrow()
        assertEquals(listOf("Steam"), added1)

        val duplicate = OnboardingTagHelper.addTag(added1, "steam")
        assertTrue(duplicate.isFailure)

        val blank = OnboardingTagHelper.addTag(added1, "   ")
        assertTrue(blank.isFailure)

        val toggledOn = OnboardingTagHelper.toggleTag(added1, "守望先锋")
        assertEquals(listOf("Steam", "守望先锋"), toggledOn)

        val toggledOff = OnboardingTagHelper.toggleTag(toggledOn, "STEAM")
        assertEquals(listOf("守望先锋"), toggledOff)

        val removed = OnboardingTagHelper.removeTag(toggledOn, "守望先锋")
        assertEquals(listOf("Steam"), removed)
    }

    @Test
    fun `normalizeList preserves order while removing blanks and duplicates`() {
        val normalized = OnboardingTagHelper.normalizeList(
            listOf("闲鱼", " ", "QQ", "qq", "微信", "闲鱼", "小红书")
        )
        assertEquals(listOf("闲鱼", "QQ", "微信", "小红书"), normalized)
    }

    @Test
    fun `billing validator accepts valid default and uniform schemes`() {
        assertNull(OnboardingBillingValidator.validate(InitialBillingConfig()))
        assertNull(OnboardingBillingValidator.validate(InitialBillingConfig.simpleUniform(hourlyPriceCents = 0L, billingUnitMinutes = 1)))
    }

    @Test
    fun `billing validator rejects negative price, unsupported unit, and overlapping rules`() {
        assertNotNull(
            OnboardingBillingValidator.validate(
                InitialBillingConfig.simpleUniform(hourlyPriceCents = -100L)
            )
        )
        assertNotNull(
            OnboardingBillingValidator.validate(
                InitialBillingConfig.simpleUniform(billingUnitMinutes = 20)
            )
        )
        assertNotNull(
            OnboardingBillingValidator.validate(
                InitialBillingConfig(
                    rules = listOf(
                        RuleDraft("日场", 9 * 60, 19 * 60, 2000L),
                        RuleDraft("晚场", 18 * 60, 24 * 60, 3000L)
                    )
                )
            )
        )
    }
}

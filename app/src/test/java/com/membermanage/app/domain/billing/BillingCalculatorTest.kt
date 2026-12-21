package com.membermanage.app.domain.billing

import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class BillingCalculatorTest {

    private fun baseConfig(
        unitMinutes: Int = 30,
        defaultPriceCents: Long = 2000L
    ) = BillingConfigEntity(
        id = 1L,
        accountId = 1L,
        name = "测试方案",
        defaultHourlyPriceCents = defaultPriceCents,
        billingUnitMinutes = unitMinutes,
        isDefault = true,
        createdAt = 0L
    )

    private fun sampleRules() = listOf(
        PriceRuleEntity(
            id = 1L,
            accountId = 1L,
            configId = 1L,
            label = "日场",
            startMinuteOfDay = 9 * 60,
            endMinuteOfDay = 18 * 60,
            hourlyPriceCents = 2000L
        ),
        PriceRuleEntity(
            id = 2L,
            accountId = 1L,
            configId = 1L,
            label = "晚场",
            startMinuteOfDay = 18 * 60,
            endMinuteOfDay = 24 * 60,
            hourlyPriceCents = 3000L
        )
    )

    @Test
    fun `30-minute default billing unit rounds up 80 minutes to 90 minutes`() {
        val start = LocalDateTime.of(2026, 12, 21, 14, 0)
        val end = LocalDateTime.of(2026, 12, 21, 15, 20)

        val result = BillingCalculator.calculate(start, end, baseConfig(unitMinutes = 30), sampleRules())

        assertEquals(80, result.actualMinutes)
        assertEquals(90, result.billedMinutes)
        assertEquals(3000L, result.totalCents) // 1.5h * 20元 = 30元
        assertEquals(1, result.segments.size)
        assertEquals("日场", result.segments[0].label)
    }

    @Test
    fun `exact minute billing calculates proportionally across slots`() {
        val start = LocalDateTime.of(2026, 12, 21, 17, 30)
        val end = LocalDateTime.of(2026, 12, 21, 19, 15)

        val result = BillingCalculator.calculate(start, end, baseConfig(unitMinutes = 1), sampleRules())

        assertEquals(105, result.actualMinutes)
        assertEquals(105, result.billedMinutes)
        // 17:30-18:00 (30m @ 20元 = 1000分) + 18:00-19:15 (75m @ 30元 = 3750分)
        assertEquals(4750L, result.totalCents)
        assertEquals(2, result.segments.size)
        assertEquals("日场", result.segments[0].label)
        assertEquals(1000L, result.segments[0].amountCents)
        assertEquals("晚场", result.segments[1].label)
        assertEquals(3750L, result.segments[1].amountCents)
    }

    @Test
    fun `cross-midnight playtime falls back to default hourly price for uncovered dawn hours`() {
        val start = LocalDateTime.of(2026, 12, 21, 22, 30)
        val end = LocalDateTime.of(2026, 12, 22, 1, 30)

        val result = BillingCalculator.calculate(
            start,
            end,
            baseConfig(unitMinutes = 30, defaultPriceCents = 1500L),
            sampleRules()
        )

        assertEquals(180, result.actualMinutes)
        assertEquals(180, result.billedMinutes)
        // 22:30-24:00 (90m @ 30元 = 4500分) + 00:00-01:30 (90m @ 15元兜底 = 2250分)
        assertEquals(6750L, result.totalCents)
        assertEquals(2, result.segments.size)
        assertEquals("晚场", result.segments[0].label)
        assertEquals("默认时段", result.segments[1].label)
    }

    @Test
    fun `cross-midnight price rule matches both late night and early morning`() {
        val rules = listOf(
            PriceRuleEntity(
                accountId = 1L,
                configId = 1L,
                label = "通宵场",
                startMinuteOfDay = 22 * 60,
                endMinuteOfDay = 6 * 60,
                hourlyPriceCents = 1200L
            )
        )
        val start = LocalDateTime.of(2026, 12, 21, 23, 0)
        val end = LocalDateTime.of(2026, 12, 22, 2, 0)

        val result = BillingCalculator.calculate(start, end, baseConfig(unitMinutes = 30), rules)

        assertEquals(180, result.actualMinutes)
        assertEquals(3600L, result.totalCents) // 3h * 12元 = 36元
    }

    @Test
    fun `validateRules detects overlapping time intervals`() {
        val overlapping = listOf(
            PriceRuleEntity(accountId = 1L, configId = 1L, label = "A", startMinuteOfDay = 540, endMinuteOfDay = 1080, hourlyPriceCents = 2000L),
            PriceRuleEntity(accountId = 1L, configId = 1L, label = "B", startMinuteOfDay = 1020, endMinuteOfDay = 1200, hourlyPriceCents = 3000L)
        )
        assertNotNull(BillingCalculator.validateRules(overlapping))
        assertNull(BillingCalculator.validateRules(sampleRules()))
    }
}

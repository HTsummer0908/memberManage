package com.membermanage.app.domain.billing

import com.membermanage.app.data.local.entity.BillingAddonEntity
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

    @Test
    fun `stacking night surcharge addon and all-day competitive addon calculates totals accurately`() {
        val addons = listOf(
            BillingAddonEntity(
                id = 10L,
                accountId = 1L,
                configId = 1L,
                name = "夜场费",
                extraHourlyPriceCents = 500L,
                hasTimeRange = true,
                startMinuteOfDay = 18 * 60,
                endMinuteOfDay = 24 * 60,
                defaultEnabled = true
            ),
            BillingAddonEntity(
                id = 11L,
                accountId = 1L,
                configId = 1L,
                name = "竞技模式",
                extraHourlyPriceCents = 300L,
                hasTimeRange = false,
                defaultEnabled = false
            )
        )
        val start = LocalDateTime.of(2026, 12, 22, 17, 30)
        val end = LocalDateTime.of(2026, 12, 22, 19, 30)

        val result = BillingCalculator.calculate(
            start,
            end,
            baseConfig(unitMinutes = 30),
            sampleRules(),
            addons
        )

        assertEquals(120, result.actualMinutes)
        assertEquals(120, result.billedMinutes)
        assertEquals(5500L, result.baseTotalCents) // 30m @ 20元 + 90m @ 30元
        assertEquals(1350L, result.addonTotalCents) // 90m @ 5元 (750) + 120m @ 3元 (600)
        assertEquals(6850L, result.totalCents)
        assertEquals(2, result.addonPreviews.size)
        assertEquals(90, result.addonPreviews[0].matchedMinutes)
        assertEquals(750L, result.addonPreviews[0].amountCents)
        assertEquals(120, result.addonPreviews[1].matchedMinutes)
        assertEquals(600L, result.addonPreviews[1].amountCents)
        assertEquals(2, result.segments.count { it.isAddon })
    }

    @Test
    fun `cross-midnight time-ranged addon spans midnight and uses billed duration`() {
        val addon = BillingAddonEntity(
            id = 20L,
            accountId = 1L,
            configId = 1L,
            name = "通宵附加",
            extraHourlyPriceCents = 400L,
            hasTimeRange = true,
            startMinuteOfDay = 23 * 60,
            endMinuteOfDay = 2 * 60,
            defaultEnabled = true
        )
        // 22:40 -> 00:50 = 130 actual mins -> rounds to 150 mins -> effective end 01:10
        val start = LocalDateTime.of(2026, 12, 22, 22, 40)
        val end = LocalDateTime.of(2026, 12, 23, 0, 50)

        val preview = BillingCalculator.previewAddonForRange(start, end, baseConfig(unitMinutes = 30), addon)

        assertEquals(130, preview.matchedMinutes) // 23:00-24:00 (60m) + 00:00-01:10 (70m)
        assertEquals(867L, preview.amountCents) // (130 * 400 + 30) / 60 = 867
    }

    @Test
    fun `time-ranged addon outside playtime yields zero minutes and zero surcharge`() {
        val addon = BillingAddonEntity(
            id = 21L,
            accountId = 1L,
            configId = 1L,
            name = "夜场费",
            extraHourlyPriceCents = 500L,
            hasTimeRange = true,
            startMinuteOfDay = 18 * 60,
            endMinuteOfDay = 24 * 60,
            defaultEnabled = true
        )
        val start = LocalDateTime.of(2026, 12, 22, 14, 0)
        val end = LocalDateTime.of(2026, 12, 22, 16, 0)

        val result = BillingCalculator.calculate(
            start,
            end,
            baseConfig(unitMinutes = 30),
            sampleRules(),
            listOf(addon)
        )

        assertEquals(4000L, result.baseTotalCents)
        assertEquals(0L, result.addonTotalCents)
        assertEquals(4000L, result.totalCents)
        assertEquals(0, result.addonPreviews.single().matchedMinutes)
    }

    @Test
    fun `validateAddons allows overlapping ranges and rejects invalid inputs`() {
        val validStacking = listOf(
            BillingAddonEntity(accountId = 1L, configId = 1L, name = "夜场费", extraHourlyPriceCents = 500L, hasTimeRange = true, startMinuteOfDay = 18 * 60, endMinuteOfDay = 24 * 60),
            BillingAddonEntity(accountId = 1L, configId = 1L, name = "跨夜费", extraHourlyPriceCents = 600L, hasTimeRange = true, startMinuteOfDay = 22 * 60, endMinuteOfDay = 4 * 60)
        )
        assertNull(BillingCalculator.validateAddons(validStacking))

        val sameEndpoints = listOf(
            BillingAddonEntity(accountId = 1L, configId = 1L, name = "无效", extraHourlyPriceCents = 300L, hasTimeRange = true, startMinuteOfDay = 18 * 60, endMinuteOfDay = 18 * 60)
        )
        assertNotNull(BillingCalculator.validateAddons(sameEndpoints))

        val blankName = listOf(
            BillingAddonEntity(accountId = 1L, configId = 1L, name = "  ", extraHourlyPriceCents = 300L)
        )
        assertNotNull(BillingCalculator.validateAddons(blankName))
    }

    @Test
    fun `calculateMultiSegment sums cross-mode segments and order-level addons`() {
        val casualCfg = baseConfig(unitMinutes = 30, defaultPriceCents = 2000L).copy(id = 1L, name = "休闲模式")
        val competitiveCfg = baseConfig(unitMinutes = 30, defaultPriceCents = 3000L).copy(id = 2L, name = "竞技模式")
        val addon = BillingAddonEntity(
            id = 10L,
            accountId = 1L,
            configId = 1L,
            name = "可乐畅饮",
            extraHourlyPriceCents = 200L
        )
        val t0 = LocalDateTime.of(2026, 12, 26, 19, 0)
        val t1 = LocalDateTime.of(2026, 12, 26, 20, 30) // 1.5h * 20 = 3000
        val t2 = LocalDateTime.of(2026, 12, 26, 22, 30) // 2.0h * 30 = 6000

        val result = BillingCalculator.calculateMultiSegment(
            segments = listOf(
                PlaySegmentInput(t0, t1, casualCfg, emptyList()),
                PlaySegmentInput(t1, t2, competitiveCfg, emptyList())
            ),
            selectedAddons = listOf(addon)
        )

        assertEquals(210, result.actualMinutes)
        assertEquals(210, result.billedMinutes)
        assertEquals(9000L, result.baseTotalCents)
        assertEquals(700L, result.addonTotalCents) // 3.5h * 200
        assertEquals(9700L, result.totalCents)
        assertEquals(3, result.segments.size)
    }

    @Test
    fun `calculateMultiSegment with rest gap triggers dawn price rules and time-ranged addon accurately`() {
        val casualCfg = baseConfig(unitMinutes = 30, defaultPriceCents = 2000L).copy(id = 1L, name = "休闲模式")
        val competitiveCfg = baseConfig(unitMinutes = 30, defaultPriceCents = 3000L).copy(id = 2L, name = "竞技模式")
        val casualDawnRule = PriceRuleEntity(
            id = 1L,
            accountId = 1L,
            configId = 1L,
            label = "凌晨场",
            startMinuteOfDay = 0,
            endMinuteOfDay = 6 * 60,
            hourlyPriceCents = 1500L
        )
        val compDawnRule = PriceRuleEntity(
            id = 2L,
            accountId = 1L,
            configId = 2L,
            label = "凌晨场",
            startMinuteOfDay = 0,
            endMinuteOfDay = 6 * 60,
            hourlyPriceCents = 2500L
        )
        val dawnAddon = BillingAddonEntity(
            id = 10L,
            accountId = 1L,
            configId = 1L,
            name = "凌晨空调",
            extraHourlyPriceCents = 400L,
            hasTimeRange = true,
            startMinuteOfDay = 0,
            endMinuteOfDay = 6 * 60
        )

        val seg1Start = LocalDateTime.of(2026, 12, 27, 2, 11)
        val seg1End = LocalDateTime.of(2026, 12, 27, 3, 4) // 53m -> billed 60m @ 25元 = 2500
        val seg2Start = LocalDateTime.of(2026, 12, 27, 3, 17)
        val seg2End = LocalDateTime.of(2026, 12, 27, 3, 24) // 7m -> billed 30m @ 15元 = 750

        val result = BillingCalculator.calculateMultiSegment(
            segments = listOf(
                PlaySegmentInput(seg1Start, seg1End, competitiveCfg, listOf(compDawnRule)),
                PlaySegmentInput(seg2Start, seg2End, casualCfg, listOf(casualDawnRule))
            ),
            selectedAddons = listOf(dawnAddon)
        )

        assertEquals(60, result.actualMinutes) // 53 + 7 (13m gap ignored!)
        assertEquals(90, result.billedMinutes) // 60 + 30
        assertEquals(3250L, result.baseTotalCents) // 2500 + 750
        assertEquals(600L, result.addonTotalCents) // (60m + 30m) * 4元/h
        assertEquals(3850L, result.totalCents)
    }
}

package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.MemberEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class AiTextNormalizerTest {

    private val now = LocalDateTime.of(2026, 12, 27, 1, 20)

    private fun sampleConfigs(): List<BillingConfigWithRules> {
        val casual = BillingConfigEntity(1L, 1L, "休闲模式", 2000L, 30, true, 0L)
        val comp = BillingConfigEntity(2L, 1L, "竞技模式", 3000L, 30, false, 0L)
        val addon = BillingAddonEntity(10L, 1L, 1L, "凌晨空调", 400L, hasTimeRange = true, startMinuteOfDay = 0, endMinuteOfDay = 360)
        return listOf(
            BillingConfigWithRules(casual, emptyList(), listOf(addon)),
            BillingConfigWithRules(comp, emptyList(), emptyList())
        )
    }

    @Test
    fun `extracts two exact time spans with rest gap and split verb text`() {
        val raw = "客户小西凌晨2点11分开竞技，到3点04，3点17分到3点24休闲"
        val analysis = AiTextNormalizer.analyze(raw, emptyList(), sampleConfigs(), now)

        assertEquals(2, analysis.timeSpans.size)
        val s1 = analysis.timeSpans[0]
        val s2 = analysis.timeSpans[1]
        assertEquals(LocalDateTime.of(2026, 12, 27, 2, 11), s1.startTime)
        assertEquals(LocalDateTime.of(2026, 12, 27, 3, 4), s1.endTime)
        assertEquals(LocalDateTime.of(2026, 12, 27, 3, 17), s2.startTime)
        assertEquals(LocalDateTime.of(2026, 12, 27, 3, 24), s2.endTime)

        assertEquals("竞技模式", AiTextNormalizer.findBestMatchingConfig(s1.rawSlice, sampleConfigs())?.config?.name)
        assertEquals("休闲模式", AiTextNormalizer.findBestMatchingConfig(s2.rawSlice, sampleConfigs())?.config?.name)
    }

    @Test
    fun `normalizes chinese numerals for time and money without corrupting names`() {
        val raw = "张三昨晚两点十分开始玩，三点半结束，另外李四充两百送三十五块五"
        val normalized = AiTextNormalizer.normalizeText(raw)

        assertTrue(normalized.contains("张三"))
        assertTrue(normalized.contains("李四"))
        assertTrue(normalized.contains("2点10分"))
        assertTrue(normalized.contains("3点30分"))
        assertTrue(normalized.contains("200元"))
        assertTrue(normalized.contains("35.5元"))
    }

    @Test
    fun `handles shared boundary mode transition and clock plus duration`() {
        val transition = "张三昨晚7点开始休闲，8点半转竞技，到10点半结束"
        val tAnalysis = AiTextNormalizer.analyze(transition, emptyList(), sampleConfigs(), now)
        assertEquals(2, tAnalysis.timeSpans.size)
        assertEquals(19, tAnalysis.timeSpans[0].startTime.hour)
        assertEquals(20, tAnalysis.timeSpans[0].endTime.hour)
        assertEquals(30, tAnalysis.timeSpans[0].endTime.minute)
        assertEquals(20, tAnalysis.timeSpans[1].startTime.hour)
        assertEquals(22, tAnalysis.timeSpans[1].endTime.hour)

        val clockPlusDur = "小李晚上8点玩了一个半小时竞技"
        val dAnalysis = AiTextNormalizer.analyze(clockPlusDur, emptyList(), sampleConfigs(), now)
        assertEquals(1, dAnalysis.timeSpans.size)
        assertEquals(LocalDateTime.of(2026, 12, 27, 20, 0), dAnalysis.timeSpans[0].startTime)
        assertEquals(LocalDateTime.of(2026, 12, 27, 21, 30), dAnalysis.timeSpans[0].endTime)
    }

    @Test
    fun `detects negated addons without matching them as enabled`() {
        val analysis = AiTextNormalizer.analyze(
            "张三晚上7点到9点休闲，不要凌晨空调",
            listOf(MemberEntity(id = 1L, accountId = 1L, name = "张三", createdAt = 0L, updatedAt = 0L)),
            sampleConfigs(),
            now
        )
        assertTrue("凌晨空调" in analysis.negatedAddonNames)
        assertFalse(analysis.hasExplicitPaymentMode)
    }

    @Test
    fun `extracts historical calendar and relative dates accurately without amount false positives`() {
        val (mdDate, mdExplicit) = AiTextNormalizer.extractExplicitDate("12月20号小西晚上7点到9点", now)
        assertTrue(mdExplicit)
        assertEquals(LocalDate.of(2026, 12, 20), mdDate)

        val (isoDate, isoExplicit) = AiTextNormalizer.extractExplicitDate("2026-12-15 李四充值200", now)
        assertTrue(isoExplicit)
        assertEquals(LocalDate.of(2026, 12, 15), isoDate)

        val (relDate, relExplicit) = AiTextNormalizer.extractExplicitDate("三天前张三买水花16元", now)
        assertTrue(relExplicit)
        assertEquals(LocalDate.of(2026, 12, 24), relDate)

        // Last Friday relative to Sunday 2026-12-27 -> Dec 18
        val (wkDate, wkExplicit) = AiTextNormalizer.extractExplicitDate("上周五小西玩了两小时", now)
        assertTrue(wkExplicit)
        assertEquals(LocalDate.of(2026, 12, 18), wkDate)

        val analysis = AiTextNormalizer.analyze("12月20号小西玩竞技", emptyList(), sampleConfigs(), now)
        assertTrue(analysis.amountValuesYuan.isEmpty())
    }
}

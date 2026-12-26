package com.membermanage.app.ui.ai

import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AiMockEngineTest {

    private fun sampleMembers(): List<MemberEntity> = listOf(
        MemberEntity(
            id = 1L,
            accountId = 1L,
            name = "张三",
            customerType = CustomerType.MEMBER,
            balanceCents = 20000L,
            totalConsumeCents = 15000L,
            createdAt = 0L,
            updatedAt = 0L
        ),
        MemberEntity(
            id = 2L,
            accountId = 1L,
            name = "李四",
            customerType = CustomerType.MEMBER,
            balanceCents = 5000L,
            createdAt = 0L,
            updatedAt = 0L
        )
    )

    private fun sampleConfigs(): List<BillingConfigWithRules> {
        val casualCfg = BillingConfigEntity(
            id = 10L,
            accountId = 1L,
            name = "休闲模式",
            defaultHourlyPriceCents = 2000L,
            billingUnitMinutes = 30,
            isDefault = true,
            createdAt = 0L
        )
        val competitiveCfg = BillingConfigEntity(
            id = 20L,
            accountId = 1L,
            name = "竞技模式",
            defaultHourlyPriceCents = 3000L,
            billingUnitMinutes = 30,
            isDefault = false,
            createdAt = 0L
        )
        val addon = BillingAddonEntity(
            id = 100L,
            accountId = 1L,
            configId = 10L,
            name = "可乐",
            extraHourlyPriceCents = 200L
        )
        return listOf(
            BillingConfigWithRules(casualCfg, emptyList(), listOf(addon)),
            BillingConfigWithRules(competitiveCfg, emptyList(), emptyList())
        )
    }

    @Test
    fun `parses cross-mode play with order addon and direct pay`() {
        val now = LocalDateTime.of(2026, 12, 26, 22, 40)
        val reply = AiMockEngine.processInput(
            userText = "张三今晚7点到8点半休闲模式，8点半到10点半转竞技模式，加可乐，微信现结",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            now = now
        )

        assertEquals(1, reply.drafts.size)
        val draft = reply.drafts.first()
        assertEquals(AiDraftKind.PLAY_CONSUME, draft.kind)
        assertTrue(draft.isMatchedMember)
        assertEquals(1L, draft.matchedMemberId)
        assertEquals(PaymentMode.DIRECT_PAY, draft.paymentMode)
        assertEquals(2, draft.segments.size)
        assertEquals("休闲模式", draft.segments[0].configName)
        assertEquals(90, draft.segments[0].actualMinutes)
        assertEquals(3000L, draft.segments[0].baseAmountCents) // 1.5h * 20
        assertEquals("竞技模式", draft.segments[1].configName)
        assertEquals(120, draft.segments[1].actualMinutes)
        assertEquals(6000L, draft.segments[1].baseAmountCents) // 2h * 30
        assertEquals(listOf("可乐"), draft.selectedAddonNames)
        assertEquals(700L, draft.addonTotalCents) // 3.5h * 2
        assertEquals(9700L, draft.calculatedAmountCents)
    }

    @Test
    fun `parses multiple mixed bills in single sentence`() {
        val now = LocalDateTime.of(2026, 12, 26, 18, 0)
        val reply = AiMockEngine.processInput(
            userText = "李四充值300送30；散客小陈下午2点到4点休闲模式现结；散客小王买水花16元现金",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            now = now
        )

        assertEquals(3, reply.drafts.size)
        val recharge = reply.drafts[0]
        assertEquals(AiDraftKind.RECHARGE, recharge.kind)
        assertTrue(recharge.isMatchedMember)
        assertFalse(recharge.hasMissingFields)
        assertEquals(30000L, recharge.finalAmountCents)
        assertEquals(3000L, recharge.giftCents)

        val play = reply.drafts[1]
        assertEquals(AiDraftKind.PLAY_CONSUME, play.kind)
        assertFalse(play.isMatchedMember)
        assertFalse(play.hasMissingFields)
        assertEquals("小陈", play.displayCustomerName)
        assertEquals(PaymentMode.DIRECT_PAY, play.paymentMode)
        assertEquals(4000L, play.finalAmountCents)

        val manual = reply.drafts[2]
        assertEquals(AiDraftKind.MANUAL_CONSUME, manual.kind)
        assertFalse(manual.isMatchedMember)
        assertFalse(manual.hasMissingFields)
        assertEquals(1600L, manual.finalAmountCents)
    }

    @Test
    fun `incomplete input flags missing required fields and merges on follow-up`() {
        val now = LocalDateTime.of(2026, 12, 26, 22, 0)
        val firstReply = AiMockEngine.processInput(
            userText = "张三昨晚玩了",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            now = now
        )

        assertEquals(1, firstReply.drafts.size)
        val incomplete = firstReply.drafts.first()
        assertTrue(incomplete.hasMissingFields)
        assertTrue(AiMissingField.PLAY_TIME.key in incomplete.missingFields)
        assertTrue(AiMissingField.BILLING_CONFIG.key in incomplete.missingFields)
        assertTrue(AiMissingField.PAYMENT_MODE.key in incomplete.missingFields)

        val secondReply = AiMockEngine.processInput(
            userText = "7点到9点，竞技模式，现结",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            pendingIncompleteDrafts = listOf(incomplete),
            now = now
        )

        assertEquals(1, secondReply.drafts.size)
        val completed = secondReply.drafts.first()
        assertFalse(completed.hasMissingFields)
        assertEquals("竞技模式", completed.segments.first().configName)
        assertEquals(PaymentMode.DIRECT_PAY, completed.paymentMode)
        assertEquals(6000L, completed.finalAmountCents)
    }

    @Test
    fun `query intent returns real summary card without drafts`() {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.of(2026, 12, 26, 20, 0)
        val txMillis = now.minusHours(2).atZone(zone).toInstant().toEpochMilli()
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 1L,
                    accountId = 1L,
                    memberId = 1L,
                    type = TransactionType.RECHARGE,
                    paymentMode = PaymentMode.DIRECT_PAY,
                    amountCents = 10000L,
                    balanceAfterCents = 20000L,
                    createdAt = txMillis
                ),
                memberName = "张三"
            )
        )

        val reply = AiMockEngine.processInput(
            userText = "今天营收多少？张三余额怎么样？",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = txs,
            now = now,
            zoneId = zone
        )

        assertTrue(reply.drafts.isEmpty())
        assertNotNull(reply.queryCard)
        assertTrue(reply.queryCard!!.metrics.any { it.label.contains("张三") && it.value == "¥200.00" })
    }

    @Test
    fun `chainContiguousSegments shifts subsequent segments without changing their durations`() {
        val s1Start = LocalDateTime.of(2026, 12, 26, 19, 0)
        val s1End = LocalDateTime.of(2026, 12, 26, 21, 0) // changed to 2h
        val s2OldStart = LocalDateTime.of(2026, 12, 26, 20, 30)
        val s2OldEnd = LocalDateTime.of(2026, 12, 26, 22, 0) // 1.5h

        val chained = AiDraftCalculator.chainContiguousSegments(
            listOf(
                AiPlaySegmentDraft("1", 10L, "休闲模式", s1Start, s1End, 120, 120, 0L),
                AiPlaySegmentDraft("2", 20L, "竞技模式", s2OldStart, s2OldEnd, 90, 90, 0L)
            )
        )

        assertEquals(s1End, chained[1].startTime)
        assertEquals(LocalDateTime.of(2026, 12, 26, 22, 30), chained[1].endTime)
    }
}

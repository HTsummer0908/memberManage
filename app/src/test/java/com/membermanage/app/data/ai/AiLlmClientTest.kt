package com.membermanage.app.data.ai

import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.ui.ai.AiDraftKind
import com.membermanage.app.ui.ai.AiMissingField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AiLlmClientTest {

    private val client = AiLlmClient()

    private fun sampleMembers() = listOf(
        MemberEntity(
            id = 1L,
            accountId = 1L,
            name = "张三",
            customerType = CustomerType.MEMBER,
            balanceCents = 15000L,
            createdAt = 0L,
            updatedAt = 0L
        )
    )

    private fun sampleConfigs(): List<BillingConfigWithRules> {
        val c1 = BillingConfigEntity(10L, 1L, "休闲模式", 2000L, 30, true, 0L)
        val c2 = BillingConfigEntity(20L, 1L, "竞技模式", 3000L, 30, false, 0L)
        val addon = BillingAddonEntity(100L, 1L, 10L, "空调房", 400L)
        return listOf(
            BillingConfigWithRules(c1, emptyList(), listOf(addon)),
            BillingConfigWithRules(c2, emptyList(), emptyList())
        )
    }

    @Test
    fun `decodeStructuredReply strips markdown fences and maps cross-mode draft via local BillingCalculator`() {
        val rawModelOutput = """
            ```json
            {
              "intent": "bookkeeping",
              "reply": "已识别张三的交叉游玩记录：",
              "items": [
                {
                  "kind": "PLAY_CONSUME",
                  "customerName": "张三",
                  "paymentMode": "DIRECT_PAY",
                  "paymentModeProvided": true,
                  "addons": ["空调"],
                  "segments": [
                    { "startTime": "2026-12-26 19:00", "endTime": "2026-12-26 20:00", "configName": "休闲模式", "timeProvided": true, "configProvided": true },
                    { "startTime": "2026-12-26 20:00", "endTime": "2026-12-26 21:00", "configName": "竞技模式", "timeProvided": true, "configProvided": true }
                  ]
                },
                {
                  "kind": "RECHARGE",
                  "customerName": "新客小赵",
                  "customerWalkInConfirmed": true,
                  "amountYuan": 200,
                  "amountProvided": true,
                  "giftYuan": 20
                }
              ]
            }
            ```
        """.trimIndent()

        val structured = client.decodeStructuredReply(rawModelOutput)
        val message = client.convertStructuredReplyToChatMessage(
            structured = structured,
            rawUserText = "张三7点到8点休闲，8点到9点竞技，加空调现结；新客小赵充200送20",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            now = LocalDateTime.of(2026, 12, 26, 22, 0),
            zoneId = ZoneId.systemDefault()
        )

        assertEquals(2, message.drafts.size)

        val play = message.drafts[0]
        assertEquals(AiDraftKind.PLAY_CONSUME, play.kind)
        assertTrue(play.isMatchedMember)
        assertEquals(PaymentMode.DIRECT_PAY, play.paymentMode)
        assertEquals(2, play.segments.size)
        assertEquals(listOf("空调房"), play.selectedAddonNames)
        assertEquals(5800L, play.calculatedAmountCents) // 20 + 30 + 8(2h*4)

        val recharge = message.drafts[1]
        assertEquals(AiDraftKind.RECHARGE, recharge.kind)
        assertFalse(recharge.isMatchedMember)
        assertEquals(20000L, recharge.finalAmountCents)
        assertEquals(2000L, recharge.giftCents)
        assertFalse(play.hasMissingFields)
        assertFalse(recharge.hasMissingFields)
    }

    @Test
    fun `regex auditor rejects hallucinated amount and time when raw user input omitted them`() {
        val hallucinatedModelOutput = """
            {
              "intent": "bookkeeping",
              "reply": "已记录",
              "items": [
                {
                  "kind": "RECHARGE",
                  "customerName": "张三",
                  "amountYuan": 100.0,
                  "amountProvided": true
                },
                {
                  "kind": "PLAY_CONSUME",
                  "customerName": "张三",
                  "paymentMode": "BALANCE",
                  "paymentModeProvided": true,
                  "segments": [
                    { "startTime": "2026-12-26 19:00", "endTime": "2026-12-26 21:00", "configName": "休闲模式", "timeProvided": true, "configProvided": true }
                  ]
                }
              ]
            }
        """.trimIndent()

        val structured = client.decodeStructuredReply(hallucinatedModelOutput)
        val msg = client.convertStructuredReplyToChatMessage(
            structured = structured,
            rawUserText = "张三充个值，另外张三也玩了",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            now = LocalDateTime.of(2026, 12, 26, 22, 0),
            zoneId = ZoneId.systemDefault()
        )

        assertEquals(2, msg.drafts.size)
        val recharge = msg.drafts[0]
        assertTrue(recharge.hasMissingFields)
        assertTrue(AiMissingField.RECHARGE_AMOUNT.key in recharge.missingFields)
        assertEquals(0L, recharge.finalAmountCents)

        val play = msg.drafts[1]
        assertTrue(play.hasMissingFields)
        assertTrue(AiMissingField.PLAY_TIME.key in play.missingFields)
        assertTrue(AiMissingField.BILLING_CONFIG.key in play.missingFields)
        assertTrue(AiMissingField.PAYMENT_MODE.key in play.missingFields)
    }

    @Test
    fun `query intent computes accurate local stats`() {
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.of(2026, 12, 26, 20, 0)
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 1L,
                    accountId = 1L,
                    memberId = 1L,
                    type = TransactionType.MANUAL_CONSUME,
                    paymentMode = PaymentMode.DIRECT_PAY,
                    amountCents = 2500L,
                    balanceAfterCents = 15000L,
                    createdAt = now.minusHours(1).atZone(zone).toInstant().toEpochMilli()
                ),
                memberName = "张三"
            )
        )

        val structured = client.decodeStructuredReply(
            """{"intent":"query","queryPeriod":"today","queryMemberName":"张三","reply":""}"""
        )
        val msg = client.convertStructuredReplyToChatMessage(
            structured = structured,
            rawUserText = "今天收入多少，张三余额多少",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = txs,
            now = now,
            zoneId = zone
        )

        assertTrue(msg.drafts.isEmpty())
        assertNotNull(msg.queryCard)
        assertTrue(msg.queryCard!!.metrics.any { it.label.contains("张三") && it.value == "¥150.00" })
        assertTrue(msg.queryCard!!.metrics.any { it.label == "实际现金流入" && it.value == "¥25.00" })
    }
}

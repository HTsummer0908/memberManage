package com.membermanage.app.data.ai

import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.ui.ai.AiDraftKind
import com.membermanage.app.ui.ai.AiMissingField
import com.membermanage.app.ui.ai.AiProviderConfig
import com.membermanage.app.ui.ai.AiProviderPreset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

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

    @Test
    fun `closed-loop repair pass corrects distorted segment timestamps using regex audit and triggers dawn billing rules`() = runBlocking {
        val casualCfg = BillingConfigEntity(10L, 1L, "休闲模式", 2000L, 30, true, 0L)
        val competitiveCfg = BillingConfigEntity(20L, 1L, "竞技模式", 3000L, 30, false, 0L)
        val casualDawnRule = PriceRuleEntity(1L, 1L, 10L, "凌晨场", 0, 360, 1500L)
        val compDawnRule = PriceRuleEntity(2L, 1L, 20L, "凌晨场", 0, 360, 2500L)
        val configs = listOf(
            BillingConfigWithRules(casualCfg, listOf(casualDawnRule), emptyList()),
            BillingConfigWithRules(competitiveCfg, listOf(compDawnRule), emptyList())
        )

        val callCount = AtomicInteger(0)
        val running = AtomicBoolean(true)
        val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        val baseUrl = "http://127.0.0.1:${serverSocket.localPort}/v1"

        val serverThread = thread(isDaemon = true) {
            while (running.get()) {
                val socket = runCatching { serverSocket.accept() }.getOrNull() ?: break
                try {
                    val rawIn = socket.getInputStream()
                    val headerBytes = java.io.ByteArrayOutputStream()
                    var prev4 = 0
                    while (true) {
                        val b = rawIn.read()
                        if (b == -1) break
                        headerBytes.write(b)
                        prev4 = (prev4 shl 8) or (b and 0xFF)
                        if (prev4 == 0x0D0A0D0A) break // \r\n\r\n
                    }
                    val headerText = headerBytes.toString(Charsets.US_ASCII.name())
                    val contentLength = Regex("""Content-Length:\s*(\d+)""", RegexOption.IGNORE_CASE)
                        .find(headerText)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                    if (contentLength > 0) {
                        var remaining = contentLength
                        val buf = ByteArray(1024)
                        while (remaining > 0) {
                            val n = rawIn.read(buf, 0, minOf(buf.size, remaining))
                            if (n <= 0) break
                            remaining -= n
                        }
                    }

                    val step = callCount.incrementAndGet()
                    val assistantContent = when (step) {
                        // Call 1 (Pass 1): Intentionally wrong chained/clamped timestamps 03:04~03:34
                        1 -> """{"intent":"bookkeeping","reply":"","items":[{"kind":"PLAY_CONSUME","customerName":"小西","segments":[{"startTime":"2026-12-27 02:11","endTime":"2026-12-27 03:04","configName":"竞技模式","timeProvided":true,"configProvided":true},{"startTime":"2026-12-27 03:04","endTime":"2026-12-27 03:34","configName":"休闲模式","timeProvided":true,"configProvided":true}]}]}"""
                        // Call 2 (Stage 4 Repair Pass): Corrected timestamps keeping break gap & 7-min duration
                        2 -> """{"intent":"bookkeeping","reply":"","items":[{"kind":"PLAY_CONSUME","customerName":"小西","segments":[{"startTime":"2026-12-27 02:11","endTime":"2026-12-27 03:04","configName":"竞技模式","timeProvided":true,"configProvided":true},{"startTime":"2026-12-27 03:17","endTime":"2026-12-27 03:24","configName":"休闲模式","timeProvided":true,"configProvided":true}]}]}"""
                        // Call 3 (Stage 5 Clarification Pass): Lists missing customer confirmation & payment mode
                        else -> "已精准识别小西 02:11~03:04 竞技（凌晨场）与 03:17~03:24 休闲（凌晨场）。请确认是否建为临时客，以及扣余额或现结。"
                    }
                    val escaped = assistantContent.replace("\"", "\\\"")
                    val jsonBody = """{"choices":[{"message":{"role":"assistant","content":"$escaped"}}]}""".toByteArray(Charsets.UTF_8)
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${jsonBody.size}\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    out.write(jsonBody)
                    out.flush()
                } finally {
                    runCatching { socket.close() }
                }
            }
        }

        try {
            val cfg = AiProviderConfig(
                preset = AiProviderPreset.CUSTOM,
                baseUrl = baseUrl,
                model = "mock-model",
                apiKey = "sk-test"
            )
            val result = client.processWithLlm(
                config = cfg,
                userText = "客户小西凌晨2点11分开竞技，到3点04，3点17分到3点24休闲",
                history = emptyList(),
                members = sampleMembers(),
                billingConfigs = configs,
                transactions = emptyList(),
                now = LocalDateTime.of(2026, 12, 27, 4, 0)
            )

            assertTrue(result.isSuccess)
            assertEquals(3, callCount.get()) // Pass 1 -> Regex Audit Repair -> Missing-field Clarify
            val msg = result.getOrThrow()
            assertTrue(msg.text.contains("02:11~03:04"))
            val draft = msg.drafts.single()
            assertEquals(2, draft.segments.size)
            assertEquals(LocalDateTime.of(2026, 12, 27, 2, 11), draft.segments[0].startTime)
            assertEquals(LocalDateTime.of(2026, 12, 27, 3, 4), draft.segments[0].endTime)
            assertEquals(2500L, draft.segments[0].baseAmountCents)
            assertEquals("凌晨场", draft.segments[0].billingSegments.single().label)

            assertEquals(LocalDateTime.of(2026, 12, 27, 3, 17), draft.segments[1].startTime)
            assertEquals(LocalDateTime.of(2026, 12, 27, 3, 24), draft.segments[1].endTime)
            assertEquals(7, draft.segments[1].actualMinutes)
            assertEquals(750L, draft.segments[1].baseAmountCents)
            assertEquals("凌晨场", draft.segments[1].billingSegments.single().label)
            assertTrue(AiMissingField.CUSTOMER_CONFIRM.key in draft.missingFields)
            assertTrue(AiMissingField.PAYMENT_MODE.key in draft.missingFields)
        } finally {
            running.set(false)
            runCatching { serverSocket.close() }
            runCatching { serverThread.join(1000) }
        }
    }

    @Test
    fun `maps historical occurredDate onto recharge and play drafts`() {
        val structured = client.decodeStructuredReply(
            """
            {
              "intent": "bookkeeping",
              "reply": "已记录历史账单：",
              "items": [
                {
                  "kind": "RECHARGE",
                  "customerName": "张三",
                  "occurredDate": "2026-12-20",
                  "amountYuan": 200,
                  "amountProvided": true
                }
              ]
            }
            """.trimIndent()
        )
        val msg = client.convertStructuredReplyToChatMessage(
            structured = structured,
            rawUserText = "12月20号张三充值200元",
            members = sampleMembers(),
            billingConfigs = sampleConfigs(),
            transactions = emptyList(),
            now = LocalDateTime.of(2026, 12, 27, 2, 0),
            zoneId = ZoneId.systemDefault()
        )
        val draft = msg.drafts.single()
        assertEquals(LocalDate.of(2026, 12, 20), draft.effectiveBillDate)
        assertEquals(20000L, draft.finalAmountCents)
    }
}

package com.membermanage.app.data.backup

import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.EntrySource
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.domain.billing.BillingSegment
import com.membermanage.app.domain.billing.QuickDurationPresets
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCompatibilityTest {

    private val compatJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Test
    fun `legacy v1 and v2 backup JSON without addons or gameTags decodes with safe defaults`() {
        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "exportedAt": 1700000000000,
              "accountUsername": "old_shop",
              "accountDisplayName": "老店长",
              "members": [
                {
                  "originalId": 1,
                  "name": "张三",
                  "balanceCents": 5000,
                  "totalRechargeCents": 10000,
                  "totalConsumeCents": 5000,
                  "totalPlayMinutes": 120,
                  "createdAt": 1700000000000,
                  "updatedAt": 1700000000000
                }
              ],
              "billingConfigs": [
                {
                  "originalId": 10,
                  "name": "老版本标准方案",
                  "defaultHourlyPriceCents": 2000,
                  "billingUnitMinutes": 30,
                  "isDefault": true,
                  "createdAt": 1700000000000,
                  "rules": [
                    {
                      "label": "日场",
                      "startMinuteOfDay": 540,
                      "endMinuteOfDay": 1080,
                      "hourlyPriceCents": 2000,
                      "sortOrder": 0
                    }
                  ]
                }
              ],
              "transactions": [
                {
                  "originalMemberId": 1,
                  "type": "PLAY_CONSUME",
                  "amountCents": 2000,
                  "balanceAfterCents": 5000,
                  "createdAt": 1700000000000
                }
              ]
            }
        """.trimIndent()

        val decoded = compatJson.decodeFromString<AccountBackupPayload>(legacyV1Json)

        assertEquals(1, decoded.schemaVersion)
        assertEquals(6, decoded.formatRevision)
        assertTrue(decoded.gameTags.isEmpty())
        assertTrue(decoded.customerSources.isEmpty())
        assertEquals(QuickDurationPresets.DEFAULT_MINUTES, decoded.quickDurations)
        assertEquals(CustomerType.MEMBER, decoded.members.single().customerType)
        assertEquals("", decoded.members.single().favoriteGame)
        assertTrue(decoded.billingConfigs.single().addons.isEmpty())
        assertEquals(PaymentMode.BALANCE, decoded.transactions.single().paymentMode)
        assertEquals(false, decoded.transactions.single().isDeleted)
        assertEquals(null, decoded.transactions.single().deletedAt)
        assertEquals("", decoded.transactions.single().selectedAddonNamesJson)
        assertEquals(EntrySource.MANUAL, decoded.transactions.single().entrySource)
        assertEquals("", decoded.transactions.single().aiSourceText)
        assertEquals("", decoded.transactions.single().playSegmentsJson)
    }

    @Test
    fun `v6 backup payload exports schemaVersion 2 and preserves addons, quickDurations, aiSource, and deleted flags`() {
        val segments = listOf(
            BillingSegment(label = "日场", rangeText = "17:00-18:00", minutes = 60, hourlyPriceCents = 2000L, amountCents = 2000L),
            BillingSegment(label = "[附加] 夜场费", rangeText = "18:00-19:00", minutes = 60, hourlyPriceCents = 500L, amountCents = 500L, isAddon = true)
        )
        val payload = AccountBackupPayload(
            exportedAt = 1734864000000L,
            accountUsername = "owner",
            accountDisplayName = "新店长",
            members = listOf(
                BackupMember(
                    originalId = 1L,
                    name = "测试会员",
                    balanceCents = 10000L,
                    totalRechargeCents = 10000L,
                    totalConsumeCents = 0L,
                    totalPlayMinutes = 0,
                    createdAt = 1L,
                    updatedAt = 1L
                )
            ),
            billingConfigs = listOf(
                BackupBillingConfig(
                    originalId = 1L,
                    name = "标准方案",
                    defaultHourlyPriceCents = 2000L,
                    billingUnitMinutes = 30,
                    isDefault = true,
                    createdAt = 1L,
                    rules = listOf(
                        BackupPriceRule("日场", 540, 1080, 2000L, 0)
                    ),
                    addons = listOf(
                        BackupBillingAddon(
                            name = "夜场费",
                            extraHourlyPriceCents = 500L,
                            hasTimeRange = true,
                            startMinuteOfDay = 18 * 60,
                            endMinuteOfDay = 24 * 60,
                            defaultEnabled = true,
                            sortOrder = 0
                        ),
                        BackupBillingAddon(
                            name = "竞技模式",
                            extraHourlyPriceCents = 300L,
                            hasTimeRange = false,
                            startMinuteOfDay = 0,
                            endMinuteOfDay = 1440,
                            defaultEnabled = false,
                            sortOrder = 1
                        )
                    )
                )
            ),
            transactions = listOf(
                BackupTransaction(
                    originalMemberId = 1L,
                    type = "PLAY_CONSUME",
                    amountCents = 2500L,
                    balanceAfterCents = 7500L,
                    configName = "标准方案",
                    configId = 1L,
                    selectedAddonNamesJson = "[\"夜场费\"]",
                    feeBreakdownJson = compatJson.encodeToString(segments),
                    entrySource = EntrySource.AI_ASSISTANT,
                    aiSourceText = "昨晚玩了1小时",
                    playSegmentsJson = "[{\"configName\":\"标准方案\"}]",
                    isVoided = true,
                    isDeleted = true,
                    deletedAt = 1734864005000L,
                    createdAt = 2L
                )
            ),
            quickDurations = listOf(30, 60, 120, 240)
        )

        val encoded = compatJson.encodeToString(payload)
        assertTrue(encoded.contains("\"schemaVersion\":2"))
        assertTrue(encoded.contains("\"formatRevision\":6"))
        // Exported backup holds single-ledger metadata (username/displayName) and never account secrets
        assertTrue(!encoded.contains("passwordHash"))
        assertTrue(!encoded.contains("\"salt\""))
        assertTrue(!encoded.contains("passwordHint"))

        val decoded = compatJson.decodeFromString<AccountBackupPayload>(encoded)
        assertEquals(2, decoded.schemaVersion)
        assertEquals(6, decoded.formatRevision)
        assertEquals(listOf(30, 60, 120, 240), decoded.quickDurations)
        assertEquals(2, decoded.billingConfigs.single().addons.size)
        assertEquals("夜场费", decoded.billingConfigs.single().addons[0].name)
        assertTrue(decoded.billingConfigs.single().addons[0].defaultEnabled)
        assertTrue(decoded.transactions.single().isDeleted)
        assertEquals(1734864005000L, decoded.transactions.single().deletedAt)
        assertEquals(1L, decoded.transactions.single().configId)
        assertEquals("[\"夜场费\"]", decoded.transactions.single().selectedAddonNamesJson)
        assertEquals(EntrySource.AI_ASSISTANT, decoded.transactions.single().entrySource)
        assertEquals("昨晚玩了1小时", decoded.transactions.single().aiSourceText)
        assertEquals("[{\"configName\":\"标准方案\"}]", decoded.transactions.single().playSegmentsJson)

        val decodedSegments = compatJson.decodeFromString<List<BillingSegment>>(decoded.transactions.single().feeBreakdownJson)
        assertEquals(2, decodedSegments.size)
        assertTrue(decodedSegments[1].isAddon)
    }
}

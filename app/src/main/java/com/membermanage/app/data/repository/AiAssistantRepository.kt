package com.membermanage.app.data.repository

import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.AiChatMessageEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.domain.billing.BillingSegment
import com.membermanage.app.ui.ai.AiBillDraft
import com.membermanage.app.ui.ai.AiChatMessage
import com.membermanage.app.ui.ai.AiDraftKind
import com.membermanage.app.ui.ai.AiDraftStatus
import com.membermanage.app.ui.ai.AiMessageRole
import com.membermanage.app.ui.ai.AiPlaySegmentDraft
import com.membermanage.app.ui.ai.AiQueryMetric
import com.membermanage.app.ui.ai.AiQuerySummaryCard
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

@Serializable
private data class StoredQueryMetric(
    val label: String,
    val value: String,
    val isHighlight: Boolean = false
)

@Serializable
private data class StoredQueryCard(
    val title: String,
    val subtitle: String,
    val metrics: List<StoredQueryMetric> = emptyList(),
    val footnote: String = ""
)

@Serializable
private data class StoredPlaySegmentDraft(
    val id: String,
    val configId: Long? = null,
    val configName: String,
    val startMillis: Long,
    val endMillis: Long,
    val actualMinutes: Int = 0,
    val billedMinutes: Int = 0,
    val baseAmountCents: Long = 0L,
    val billingSegments: List<BillingSegment> = emptyList(),
    val isTimeConfirmed: Boolean = true,
    val isConfigConfirmed: Boolean = true
)

@Serializable
private data class StoredBillDraft(
    val id: String,
    val kind: String,
    val matchedMemberId: Long? = null,
    val displayCustomerName: String,
    val isMatchedMember: Boolean = false,
    val memberBalanceCents: Long = 0L,
    val createWalkInIfUnmatched: Boolean = true,
    val paymentMode: String = PaymentMode.BALANCE,
    val segments: List<StoredPlaySegmentDraft> = emptyList(),
    val selectedAddonNames: List<String> = emptyList(),
    val addonSegments: List<BillingSegment> = emptyList(),
    val addonTotalCents: Long = 0L,
    val giftCents: Long = 0L,
    val calculatedAmountCents: Long = 0L,
    val finalAmountCents: Long = 0L,
    val note: String = "",
    val sourceSnippet: String = "",
    val status: String = AiDraftStatus.PENDING_VERIFY.name,
    val isCustomerConfirmed: Boolean = true,
    val isPaymentModeConfirmed: Boolean = true,
    val isAmountConfirmed: Boolean = true,
    val missingFields: List<String> = emptyList(),
    val occurredAtMillis: Long? = null,
    val confirmedTxId: Long? = null,
    val confirmedAtMillis: Long? = null
)

class AiAssistantRepository(private val db: AppDatabase) {
    private val dao = db.aiMessageDao()
    private val zone = ZoneId.systemDefault()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun observeMessages(accountId: Long): Flow<List<AiChatMessage>> {
        return dao.observeMessages(accountId).map { list ->
            list.map { it.toDomain() }
        }
    }

    suspend fun appendMessage(accountId: Long, message: AiChatMessage) {
        val queryJson = message.queryCard?.let { card ->
            json.encodeToString(
                StoredQueryCard(
                    title = card.title,
                    subtitle = card.subtitle,
                    metrics = card.metrics.map { StoredQueryMetric(it.label, it.value, it.isHighlight) },
                    footnote = card.footnote
                )
            )
        }.orEmpty()

        val draftsJson = if (message.drafts.isEmpty()) {
            ""
        } else {
            json.encodeToString(message.drafts.map { it.toStored() })
        }

        dao.insert(
            AiChatMessageEntity(
                accountId = accountId,
                clientId = message.id,
                role = message.role.name,
                text = message.text,
                queryCardJson = queryJson,
                draftsJson = draftsJson,
                createdAt = message.createdAtMillis
            )
        )
    }

    suspend fun updateMessageDrafts(accountId: Long, messageId: String, drafts: List<AiBillDraft>) {
        val draftsJson = if (drafts.isEmpty()) {
            ""
        } else {
            json.encodeToString(drafts.map { it.toStored() })
        }
        dao.updateDraftsJson(accountId = accountId, clientId = messageId, draftsJson = draftsJson)
    }

    suspend fun clearHistory(accountId: Long) {
        dao.deleteAllForAccount(accountId)
    }

    private fun AiChatMessageEntity.toDomain(): AiChatMessage {
        val parsedCard = if (queryCardJson.isBlank()) {
            null
        } else {
            runCatching {
                val c = json.decodeFromString<StoredQueryCard>(queryCardJson)
                AiQuerySummaryCard(
                    title = c.title,
                    subtitle = c.subtitle,
                    metrics = c.metrics.map { AiQueryMetric(it.label, it.value, it.isHighlight) },
                    footnote = c.footnote
                )
            }.getOrNull()
        }

        val parsedDrafts = if (draftsJson.isBlank()) {
            emptyList()
        } else {
            runCatching {
                json.decodeFromString<List<StoredBillDraft>>(draftsJson).map { it.toDomain() }
            }.getOrDefault(emptyList())
        }

        return AiChatMessage(
            id = clientId,
            role = AiMessageRole.entries.firstOrNull { it.name == role } ?: AiMessageRole.ASSISTANT,
            text = text,
            queryCard = parsedCard,
            drafts = parsedDrafts,
            createdAtMillis = createdAt
        )
    }

    private fun AiBillDraft.toStored(): StoredBillDraft {
        return StoredBillDraft(
            id = id,
            kind = kind.name,
            matchedMemberId = matchedMemberId,
            displayCustomerName = displayCustomerName,
            isMatchedMember = isMatchedMember,
            memberBalanceCents = memberBalanceCents,
            createWalkInIfUnmatched = createWalkInIfUnmatched,
            paymentMode = paymentMode,
            segments = segments.map { seg ->
                StoredPlaySegmentDraft(
                    id = seg.id,
                    configId = seg.configId,
                    configName = seg.configName,
                    startMillis = seg.startTime.atZone(zone).toInstant().toEpochMilli(),
                    endMillis = seg.endTime.atZone(zone).toInstant().toEpochMilli(),
                    actualMinutes = seg.actualMinutes,
                    billedMinutes = seg.billedMinutes,
                    baseAmountCents = seg.baseAmountCents,
                    billingSegments = seg.billingSegments,
                    isTimeConfirmed = seg.isTimeConfirmed,
                    isConfigConfirmed = seg.isConfigConfirmed
                )
            },
            selectedAddonNames = selectedAddonNames,
            addonSegments = addonSegments,
            addonTotalCents = addonTotalCents,
            giftCents = giftCents,
            calculatedAmountCents = calculatedAmountCents,
            finalAmountCents = finalAmountCents,
            note = note,
            sourceSnippet = sourceSnippet,
            status = status.name,
            isCustomerConfirmed = isCustomerConfirmed,
            isPaymentModeConfirmed = isPaymentModeConfirmed,
            isAmountConfirmed = isAmountConfirmed,
            missingFields = missingFields,
            occurredAtMillis = occurredAt.atZone(zone).toInstant().toEpochMilli(),
            confirmedTxId = confirmedTxId,
            confirmedAtMillis = confirmedAtMillis
        )
    }

    private fun StoredBillDraft.toDomain(): AiBillDraft {
        return AiBillDraft(
            id = id,
            kind = AiDraftKind.entries.firstOrNull { it.name == kind } ?: AiDraftKind.PLAY_CONSUME,
            matchedMemberId = matchedMemberId,
            displayCustomerName = displayCustomerName,
            isMatchedMember = isMatchedMember,
            memberBalanceCents = memberBalanceCents,
            createWalkInIfUnmatched = createWalkInIfUnmatched,
            paymentMode = paymentMode,
            segments = segments.map { seg ->
                AiPlaySegmentDraft(
                    id = seg.id,
                    configId = seg.configId,
                    configName = seg.configName,
                    startTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(seg.startMillis), zone),
                    endTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(seg.endMillis), zone),
                    actualMinutes = seg.actualMinutes,
                    billedMinutes = seg.billedMinutes,
                    baseAmountCents = seg.baseAmountCents,
                    billingSegments = seg.billingSegments,
                    isTimeConfirmed = seg.isTimeConfirmed,
                    isConfigConfirmed = seg.isConfigConfirmed
                )
            },
            selectedAddonNames = selectedAddonNames,
            addonSegments = addonSegments,
            addonTotalCents = addonTotalCents,
            giftCents = giftCents,
            calculatedAmountCents = calculatedAmountCents,
            finalAmountCents = finalAmountCents,
            note = note,
            sourceSnippet = sourceSnippet,
            status = AiDraftStatus.entries.firstOrNull { it.name == status } ?: AiDraftStatus.PENDING_VERIFY,
            isCustomerConfirmed = isCustomerConfirmed,
            isPaymentModeConfirmed = isPaymentModeConfirmed,
            isAmountConfirmed = isAmountConfirmed,
            missingFields = missingFields,
            occurredAt = occurredAtMillis?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone) }
                ?: LocalDateTime.ofInstant(Instant.ofEpochMilli(System.currentTimeMillis()), zone),
            confirmedTxId = confirmedTxId,
            confirmedAtMillis = confirmedAtMillis
        )
    }
}

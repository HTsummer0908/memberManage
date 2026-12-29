package com.membermanage.app.domain.billing

import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class PlayBillWindowState {
    NOT_ELIGIBLE,
    IN_PROGRESS,
    GRACE_PERIOD
}

object PlayBillPolicy {
    const val GRACE_WINDOW_MILLIS = 60L * 60L * 1000L // 1 hour

    private val json = Json { ignoreUnknownKeys = true }

    fun windowState(tx: TransactionEntity, nowMillis: Long): PlayBillWindowState {
        if (tx.type != TransactionType.PLAY_CONSUME || tx.isVoided || tx.isDeleted) {
            return PlayBillWindowState.NOT_ELIGIBLE
        }
        val start = tx.startTimeMillis ?: return PlayBillWindowState.NOT_ELIGIBLE
        val end = tx.endTimeMillis ?: return PlayBillWindowState.NOT_ELIGIBLE
        if (end <= start) return PlayBillWindowState.NOT_ELIGIBLE
        return when {
            nowMillis < start -> PlayBillWindowState.NOT_ELIGIBLE
            nowMillis <= end -> PlayBillWindowState.IN_PROGRESS
            nowMillis <= end + GRACE_WINDOW_MILLIS -> PlayBillWindowState.GRACE_PERIOD
            else -> PlayBillWindowState.NOT_ELIGIBLE
        }
    }

    fun canModifyOrExtend(tx: TransactionEntity, nowMillis: Long): Boolean {
        return windowState(tx, nowMillis) != PlayBillWindowState.NOT_ELIGIBLE
    }

    fun encodeAddonNames(names: List<String>): String {
        val cleaned = names.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        return if (cleaned.isEmpty()) "" else json.encodeToString(cleaned)
    }

    fun decodeAddonNames(
        selectedAddonNamesJson: String,
        feeBreakdownJson: String = ""
    ): List<String> {
        if (selectedAddonNamesJson.isNotBlank()) {
            val decoded = runCatching {
                json.decodeFromString<List<String>>(selectedAddonNamesJson)
            }.getOrNull()
            if (decoded != null) {
                return decoded.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            }
        }
        if (feeBreakdownJson.isNotBlank()) {
            val segments = runCatching {
                json.decodeFromString<List<BillingSegment>>(feeBreakdownJson)
            }.getOrDefault(emptyList())
            return segments
                .filter { it.isAddon }
                .map { it.label.removePrefix("[附加]").trim() }
                .filter { it.isNotEmpty() }
                .distinct()
        }
        return emptyList()
    }

    fun resolveConfigForTransaction(
        tx: TransactionEntity,
        configs: List<BillingConfigWithRules>
    ): BillingConfigWithRules? {
        if (configs.isEmpty()) return null
        val byId = tx.configId?.let { id -> configs.firstOrNull { it.config.id == id } }
        if (byId != null) return byId
        if (tx.configName.isNotBlank()) {
            val byName = configs.firstOrNull { it.config.name == tx.configName }
            if (byName != null) return byName
        }
        return null
    }

    fun calculateExtendedAmountCents(
        oldCalculatedCents: Long,
        oldAmountCents: Long,
        newCalculatedCents: Long
    ): Long {
        if (oldCalculatedCents > 0L && oldAmountCents != oldCalculatedCents) {
            val offset = oldAmountCents - oldCalculatedCents
            return (newCalculatedCents + offset).coerceAtLeast(0L)
        }
        return newCalculatedCents.coerceAtLeast(0L)
    }

    fun calculateAdjustedBalance(
        memberBalanceCents: Long,
        oldPaymentMode: String,
        oldAmountCents: Long,
        newPaymentMode: String,
        newAmountCents: Long,
        oldDirectPayCents: Long = 0L
    ): Long {
        val reverted = memberBalanceCents + PaymentMode.balanceDeductedCents(
            paymentMode = oldPaymentMode,
            amountCents = oldAmountCents,
            directPayCents = oldDirectPayCents
        )
        val allocation = PaymentMode.resolveAllocation(
            requestedMode = newPaymentMode,
            availableBalanceCents = reverted,
            amountCents = newAmountCents
        )
        return reverted - allocation.balanceDeductedCents
    }

    fun calculateAdjustedBalanceAfter(
        oldTxBalanceAfterCents: Long,
        memberBalanceCents: Long,
        newMemberBalanceCents: Long
    ): Long {
        val balanceDelta = newMemberBalanceCents - memberBalanceCents
        return oldTxBalanceAfterCents + balanceDelta
    }
}

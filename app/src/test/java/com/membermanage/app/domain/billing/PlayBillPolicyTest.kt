package com.membermanage.app.domain.billing

import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayBillPolicyTest {

    private fun playTx(
        start: Long = 10_000_000L,
        end: Long = 17_200_000L, // 2h later
        isVoided: Boolean = false,
        isDeleted: Boolean = false,
        type: String = TransactionType.PLAY_CONSUME,
        configId: Long? = 1L,
        configName: String = "标准方案",
        selectedAddonNamesJson: String = "",
        feeBreakdownJson: String = ""
    ) = TransactionEntity(
        id = 1L,
        accountId = 1L,
        memberId = 1L,
        type = type,
        paymentMode = PaymentMode.BALANCE,
        amountCents = 4000L,
        balanceAfterCents = 6000L,
        configName = configName,
        startTimeMillis = start,
        endTimeMillis = end,
        durationMinutes = 120,
        billedMinutes = 120,
        calculatedCents = 4000L,
        feeBreakdownJson = feeBreakdownJson,
        isVoided = isVoided,
        isDeleted = isDeleted,
        createdAt = start,
        configId = configId,
        selectedAddonNamesJson = selectedAddonNamesJson
    )

    @Test
    fun `windowState allows editing and extending during bill and up to 1 hour after end`() {
        val start = 10_000_000L
        val end = start + 2 * PlayBillPolicy.GRACE_WINDOW_MILLIS
        val tx = playTx(start = start, end = end)

        assertEquals(PlayBillWindowState.NOT_ELIGIBLE, PlayBillPolicy.windowState(tx, start - 1L))
        assertEquals(PlayBillWindowState.IN_PROGRESS, PlayBillPolicy.windowState(tx, start))
        assertEquals(PlayBillWindowState.IN_PROGRESS, PlayBillPolicy.windowState(tx, start + PlayBillPolicy.GRACE_WINDOW_MILLIS))
        assertEquals(PlayBillWindowState.IN_PROGRESS, PlayBillPolicy.windowState(tx, end))
        assertEquals(PlayBillWindowState.GRACE_PERIOD, PlayBillPolicy.windowState(tx, end + 1L))
        assertEquals(PlayBillWindowState.GRACE_PERIOD, PlayBillPolicy.windowState(tx, end + PlayBillPolicy.GRACE_WINDOW_MILLIS))
        assertEquals(PlayBillWindowState.NOT_ELIGIBLE, PlayBillPolicy.windowState(tx, end + PlayBillPolicy.GRACE_WINDOW_MILLIS + 1L))

        assertFalse(PlayBillPolicy.canModifyOrExtend(tx.copy(isVoided = true), end))
        assertFalse(PlayBillPolicy.canModifyOrExtend(tx.copy(isDeleted = true), end))
        assertFalse(PlayBillPolicy.canModifyOrExtend(tx.copy(type = TransactionType.MANUAL_CONSUME), end))
        assertFalse(PlayBillPolicy.canModifyOrExtend(tx.copy(type = TransactionType.RECHARGE), end))
        assertTrue(PlayBillPolicy.canModifyOrExtend(tx, end + PlayBillPolicy.GRACE_WINDOW_MILLIS))
    }

    @Test
    fun `decodeAddonNames prefers explicit json and falls back to fee breakdown segments`() {
        val encoded = PlayBillPolicy.encodeAddonNames(listOf("夜场费", " 竞技模式 ", "夜场费"))
        assertEquals(listOf("夜场费", "竞技模式"), PlayBillPolicy.decodeAddonNames(encoded, ""))

        val segs = listOf(
            BillingSegment("日场", "14:00-16:00", 120, 2000L, 4000L, isAddon = false),
            BillingSegment("[附加] 包厢空调", "14:00-16:00", 120, 500L, 1000L, isAddon = true)
        )
        val segJson = Json.encodeToString(segs)
        assertEquals(listOf("包厢空调"), PlayBillPolicy.decodeAddonNames("", segJson))
    }

    @Test
    fun `resolveConfigForTransaction matches by id first then name`() {
        val cfgA = BillingConfigWithRules(
            config = BillingConfigEntity(id = 10L, accountId = 1L, name = "A方案", defaultHourlyPriceCents = 2000L, isDefault = true, createdAt = 0L),
            rules = emptyList()
        )
        val cfgB = BillingConfigWithRules(
            config = BillingConfigEntity(id = 20L, accountId = 1L, name = "B方案", defaultHourlyPriceCents = 3000L, isDefault = false, createdAt = 0L),
            rules = emptyList()
        )
        val list = listOf(cfgA, cfgB)

        assertEquals(20L, PlayBillPolicy.resolveConfigForTransaction(playTx(configId = 20L, configName = "旧名称"), list)?.config?.id)
        assertEquals(20L, PlayBillPolicy.resolveConfigForTransaction(playTx(configId = null, configName = "B方案"), list)?.config?.id)
        assertNull(PlayBillPolicy.resolveConfigForTransaction(playTx(configId = 99L, configName = "已删除方案"), list))
    }

    @Test
    fun `calculateExtendedAmountCents preserves prior manual discount offset`() {
        assertEquals(6000L, PlayBillPolicy.calculateExtendedAmountCents(4000L, 4000L, 6000L))
        // User originally discounted 5元 (40元 -> 35元); extending to 60元 yields 55元
        assertEquals(5500L, PlayBillPolicy.calculateExtendedAmountCents(4000L, 3500L, 6000L))
        assertEquals(0L, PlayBillPolicy.calculateExtendedAmountCents(5000L, 0L, 4000L))
    }

    @Test
    fun `calculateAdjustedBalance handles balance and direct pay transitions accurately`() {
        // BALANCE 40 -> BALANCE 55 (member currently has 60 after original 40 deduction)
        assertEquals(4500L, PlayBillPolicy.calculateAdjustedBalance(6000L, PaymentMode.BALANCE, 4000L, PaymentMode.BALANCE, 5500L))
        // BALANCE 40 -> DIRECT_PAY 55 (refunds original 40 back to member balance)
        assertEquals(10000L, PlayBillPolicy.calculateAdjustedBalance(6000L, PaymentMode.BALANCE, 4000L, PaymentMode.DIRECT_PAY, 5500L))
        // DIRECT_PAY 40 -> BALANCE 55 (deducts full new 55 from member balance)
        assertEquals(4500L, PlayBillPolicy.calculateAdjustedBalance(10000L, PaymentMode.DIRECT_PAY, 4000L, PaymentMode.BALANCE, 5500L))
        // DIRECT_PAY 40 -> DIRECT_PAY 55 (balance untouched)
        assertEquals(10000L, PlayBillPolicy.calculateAdjustedBalance(10000L, PaymentMode.DIRECT_PAY, 4000L, PaymentMode.DIRECT_PAY, 5500L))

        // Historical tx balanceAfter shifts by the same delta when later txs exist
        assertEquals(5000L, PlayBillPolicy.calculateAdjustedBalanceAfter(oldTxBalanceAfterCents = 6000L, memberBalanceCents = 8000L, newMemberBalanceCents = 7000L))
    }

    @Test
    fun `resolveAllocation and calculateAdjustedBalance support combined payment`() {
        // Balance 30元 < Consume 50元 -> COMBINED (deduct 30元, directPay 20元)
        val combined = PaymentMode.resolveAllocation(PaymentMode.COMBINED, availableBalanceCents = 3000L, amountCents = 5000L)
        assertEquals(PaymentMode.COMBINED, combined.actualPaymentMode)
        assertEquals(3000L, combined.balanceDeductedCents)
        assertEquals(2000L, combined.directPayCents)

        // Balance 60元 >= Consume 50元 -> falls back to BALANCE
        val sufficient = PaymentMode.resolveAllocation(PaymentMode.COMBINED, availableBalanceCents = 6000L, amountCents = 5000L)
        assertEquals(PaymentMode.BALANCE, sufficient.actualPaymentMode)
        assertEquals(5000L, sufficient.balanceDeductedCents)
        assertEquals(0L, sufficient.directPayCents)

        // Balance 0元 -> falls back to DIRECT_PAY
        val empty = PaymentMode.resolveAllocation(PaymentMode.COMBINED, availableBalanceCents = 0L, amountCents = 5000L)
        assertEquals(PaymentMode.DIRECT_PAY, empty.actualPaymentMode)
        assertEquals(0L, empty.balanceDeductedCents)
        assertEquals(5000L, empty.directPayCents)

        // Editing COMBINED (30 balance + 20 direct = 50) to new total 70 -> balance stays 0
        assertEquals(
            0L,
            PlayBillPolicy.calculateAdjustedBalance(
                memberBalanceCents = 0L,
                oldPaymentMode = PaymentMode.COMBINED,
                oldAmountCents = 5000L,
                newPaymentMode = PaymentMode.COMBINED,
                newAmountCents = 7000L,
                oldDirectPayCents = 2000L
            )
        )
        // Editing COMBINED (30 balance + 20 direct = 50) to DIRECT_PAY -> restores 30元 balance
        assertEquals(
            3000L,
            PlayBillPolicy.calculateAdjustedBalance(
                memberBalanceCents = 0L,
                oldPaymentMode = PaymentMode.COMBINED,
                oldAmountCents = 5000L,
                newPaymentMode = PaymentMode.DIRECT_PAY,
                newAmountCents = 5000L,
                oldDirectPayCents = 2000L
            )
        )
    }
}

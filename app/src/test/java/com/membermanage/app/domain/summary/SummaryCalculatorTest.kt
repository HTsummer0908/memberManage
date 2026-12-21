package com.membermanage.app.domain.summary

import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import org.junit.Assert.assertEquals
import org.junit.Test

class SummaryCalculatorTest {

    private val memberA = MemberEntity(
        id = 1L,
        accountId = 1L,
        name = "张三",
        balanceCents = 5000L,
        totalRechargeCents = 10000L,
        totalConsumeCents = 5000L,
        totalPlayMinutes = 120,
        createdAt = 1000L,
        updatedAt = 2000L
    )

    private val memberB = MemberEntity(
        id = 2L,
        accountId = 1L,
        name = "李四",
        balanceCents = -1000L,
        totalRechargeCents = 2000L,
        totalConsumeCents = 3000L,
        totalPlayMinutes = 60,
        createdAt = 1000L,
        updatedAt = 2000L
    )

    @Test
    fun `all users summary aggregates balance, recharge, consume, and arrears`() {
        val summary = SummaryCalculator.calculateAllUsers(listOf(memberA, memberB))

        assertEquals(2, summary.totalMembers)
        assertEquals(1, summary.arrearsMembers)
        assertEquals(4000L, summary.totalBalanceCents)
        assertEquals(12000L, summary.totalRechargeCents)
        assertEquals(8000L, summary.totalConsumeCents)
        assertEquals(180, summary.totalPlayMinutes)
    }

    @Test
    fun `time range summary excludes voided transactions and groups by member`() {
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 1L, accountId = 1L, memberId = 1L,
                    type = TransactionType.RECHARGE,
                    amountCents = 10000L, giftCents = 1000L, balanceAfterCents = 11000L,
                    createdAt = 1000L
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 2L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 3000L, balanceAfterCents = 8000L,
                    durationMinutes = 90, billedMinutes = 90,
                    createdAt = 2000L
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 3L, accountId = 1L, memberId = 2L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 5000L, balanceAfterCents = 0L,
                    durationMinutes = 120, billedMinutes = 120,
                    isVoided = true,
                    createdAt = 2500L
                ),
                memberName = "李四"
            )
        )

        val summary = SummaryCalculator.calculateTimeRange(txs, 500L, 3000L)

        assertEquals(10000L, summary.rechargeCents)
        assertEquals(1000L, summary.giftCents)
        assertEquals(3000L, summary.totalConsumeCents)
        assertEquals(7000L, summary.netChangeCents)
        assertEquals(90, summary.totalPlayMinutes)
        assertEquals(1, summary.memberBreakdowns.size)
        assertEquals("张三", summary.memberBreakdowns[0].memberName)
    }

    @Test
    fun `single user summary computes averages accurately`() {
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 1L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 2000L, balanceAfterCents = 8000L,
                    durationMinutes = 60, createdAt = 1000L
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 2L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 4000L, balanceAfterCents = 4000L,
                    durationMinutes = 120, createdAt = 2000L
                ),
                memberName = "张三"
            )
        )

        val summary = SummaryCalculator.calculateSingleUser(memberA, txs, null, null)

        assertEquals(6000L, summary.periodConsumeCents)
        assertEquals(180, summary.periodPlayMinutes)
        assertEquals(2, summary.consumeCount)
        assertEquals(3000L, summary.avgConsumeCents)
        assertEquals(90, summary.avgPlayMinutes)
    }

    @Test
    fun `play consume uses startTimeMillis instead of createdAt for range filtering`() {
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 10L,
                    accountId = 1L,
                    memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 2000L,
                    balanceAfterCents = 3000L,
                    startTimeMillis = 1000L,
                    endTimeMillis = 4600_000L,
                    durationMinutes = 60,
                    billedMinutes = 60,
                    createdAt = 50_000L
                ),
                memberName = "张三"
            )
        )

        val todayOnly = SummaryCalculator.calculateTimeRange(txs, 40_000L, 60_000L)
        assertEquals(0L, todayOnly.totalConsumeCents)
        assertEquals(0, todayOnly.totalPlayMinutes)

        val historicalRange = SummaryCalculator.calculateTimeRange(txs, 500L, 2000L)
        assertEquals(2000L, historicalRange.totalConsumeCents)
        assertEquals(60, historicalRange.totalPlayMinutes)

        val singleToday = SummaryCalculator.calculateSingleUser(memberA, txs, 40_000L, 60_000L)
        assertEquals(0L, singleToday.periodConsumeCents)
        assertEquals(0, singleToday.periodPlayMinutes)
    }
}

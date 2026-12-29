package com.membermanage.app.domain.summary

import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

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

    @Test
    fun `trend chart buckets week, month, and year properly`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val today = LocalDate.of(2026, 12, 21)
        val todayStart = today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val threeDaysAgo = today.minusDays(3).atTime(15, 0).atZone(zone).toInstant().toEpochMilli()
        val twoMonthsAgo = today.minusMonths(2).atTime(14, 0).atZone(zone).toInstant().toEpochMilli()

        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 1L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 2000L, balanceAfterCents = 8000L,
                    startTimeMillis = todayStart, durationMinutes = 60, createdAt = todayStart
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 2L, accountId = 1L, memberId = 1L,
                    type = TransactionType.MANUAL_CONSUME,
                    amountCents = 1500L, balanceAfterCents = 6500L,
                    createdAt = threeDaysAgo
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 3L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 5000L, balanceAfterCents = 1500L,
                    startTimeMillis = twoMonthsAgo, durationMinutes = 120, createdAt = twoMonthsAgo
                ),
                memberName = "张三"
            )
        )

        val week = SummaryCalculator.calculateTrend(txs, TrendPeriod.WEEK, today, zone)
        assertEquals(7, week.points.size)
        assertEquals(3500L, week.totalConsumeCents)
        assertEquals(2000L, week.points.last().consumeCents)

        val month = SummaryCalculator.calculateTrend(txs, TrendPeriod.MONTH, today, zone)
        assertEquals(30, month.points.size)
        assertEquals(3500L, month.totalConsumeCents)

        val year = SummaryCalculator.calculateTrend(txs, TrendPeriod.YEAR, today, zone)
        assertEquals(12, year.points.size)
        assertEquals(8500L, year.totalConsumeCents)
    }

    @Test
    fun `source breakdown groups members by customer source`() {
        val m1 = memberA.copy(source = "闲鱼")
        val m2 = memberB.copy(source = "小红书")
        val m3 = memberA.copy(id = 3L, name = "王五", source = "")

        val sources = SummaryCalculator.calculateSourceBreakdown(listOf(m1, m2, m3))
        assertEquals(3, sources.size)
        assertEquals(1, sources.first { it.sourceName == "闲鱼" }.memberCount)
        assertEquals(1, sources.first { it.sourceName == "小红书" }.memberCount)
        assertEquals(1, sources.first { it.sourceName == "未填写" }.memberCount)
    }

    @Test
    fun `repeat customer, game breakdown, and direct pay cash inflow calculate accurately`() {
        val walkInRepeat = memberB.copy(
            id = 2L,
            name = "闲鱼散客A",
            source = "闲鱼",
            customerType = CustomerType.WALK_IN,
            favoriteGame = "桌游",
            balanceCents = 0L,
            totalRechargeCents = 0L,
            totalConsumeCents = 6000L,
            totalPlayMinutes = 120
        )
        val walkInOnce = MemberEntity(
            id = 3L,
            accountId = 1L,
            name = "闲鱼散客B",
            source = "闲鱼",
            customerType = CustomerType.WALK_IN,
            favoriteGame = "Switch",
            totalConsumeCents = 3000L,
            totalPlayMinutes = 60,
            createdAt = 1000L,
            updatedAt = 2000L
        )
        val formalMember = memberA.copy(
            source = "小红书",
            favoriteGame = "桌游"
        )

        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 10L, accountId = 1L, memberId = formalMember.id,
                    type = TransactionType.RECHARGE, paymentMode = PaymentMode.BALANCE,
                    amountCents = 10000L, balanceAfterCents = 10000L, createdAt = 1000L
                ),
                memberName = formalMember.name
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 11L, accountId = 1L, memberId = formalMember.id,
                    type = TransactionType.PLAY_CONSUME, paymentMode = PaymentMode.BALANCE,
                    amountCents = 5000L, balanceAfterCents = 5000L,
                    startTimeMillis = 1500L, durationMinutes = 90, createdAt = 1500L
                ),
                memberName = formalMember.name
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 12L, accountId = 1L, memberId = walkInRepeat.id,
                    type = TransactionType.PLAY_CONSUME, paymentMode = PaymentMode.DIRECT_PAY,
                    amountCents = 3000L, balanceAfterCents = 0L,
                    startTimeMillis = 2000L, durationMinutes = 60, createdAt = 2000L
                ),
                memberName = walkInRepeat.name
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 13L, accountId = 1L, memberId = walkInRepeat.id,
                    type = TransactionType.PLAY_CONSUME, paymentMode = PaymentMode.DIRECT_PAY,
                    amountCents = 3000L, balanceAfterCents = 0L,
                    startTimeMillis = 3000L, durationMinutes = 60, createdAt = 3000L
                ),
                memberName = walkInRepeat.name
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 14L, accountId = 1L, memberId = walkInOnce.id,
                    type = TransactionType.PLAY_CONSUME, paymentMode = PaymentMode.DIRECT_PAY,
                    amountCents = 3000L, balanceAfterCents = 0L,
                    startTimeMillis = 4000L, durationMinutes = 60, createdAt = 4000L
                ),
                memberName = walkInOnce.name
            )
        )

        val members = listOf(formalMember, walkInRepeat, walkInOnce)
        val repeat = SummaryCalculator.calculateRepeatCustomerSummary(members, txs)
        assertEquals(3, repeat.totalConsumingCustomers)
        assertEquals(1, repeat.repeatCustomers)
        assertEquals(2, repeat.walkInCustomerCount)
        assertEquals(1, repeat.walkInRepeatCount)
        assertEquals(50.0, repeat.walkInRepeatRatePercent, 0.01)

        val sources = SummaryCalculator.calculateSourceBreakdown(members, txs)
        val xianyu = sources.first { it.sourceName == "闲鱼" }
        assertEquals(2, xianyu.walkInCount)
        assertEquals(1, xianyu.repeatCount)
        assertEquals(50.0, xianyu.repeatRatePercent, 0.01)

        val games = SummaryCalculator.calculateGameBreakdown(members, txs)
        val boardGame = games.first { it.gameName == "桌游" }
        assertEquals(2, boardGame.customerCount)
        assertEquals(1, boardGame.repeatCount)
        assertEquals(11000L, boardGame.totalConsumeCents)

        val range = SummaryCalculator.calculateTimeRange(txs, 500L, 5000L)
        assertEquals(10000L, range.rechargeCents)
        assertEquals(9000L, range.directPayConsumeCents)
        assertEquals(5000L, range.balanceConsumeCents)
        assertEquals(19000L, range.cashInflowCents)
    }

    @Test
    fun `deleted transactions are excluded from all summaries and repeat counts`() {
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 20L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 2000L, balanceAfterCents = 8000L,
                    durationMinutes = 60, createdAt = 1000L,
                    isVoided = true, isDeleted = true, deletedAt = 1500L
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 21L, accountId = 1L, memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    amountCents = 3000L, balanceAfterCents = 5000L,
                    durationMinutes = 60, createdAt = 2000L
                ),
                memberName = "张三"
            )
        )

        val range = SummaryCalculator.calculateTimeRange(txs, null, null)
        assertEquals(3000L, range.totalConsumeCents)
        assertEquals(1, range.playConsumeCount)

        val single = SummaryCalculator.calculateSingleUser(memberA, txs, null, null)
        assertEquals(1, single.consumeCount)
        assertEquals(3000L, single.periodConsumeCents)

        val counts = SummaryCalculator.consumeCountsByMember(txs)
        assertEquals(1, counts[1L])
    }

    @Test
    fun `combined payment splits balance and direct pay in summary`() {
        val txs = listOf(
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 30L,
                    accountId = 1L,
                    memberId = 1L,
                    type = TransactionType.PLAY_CONSUME,
                    paymentMode = PaymentMode.COMBINED,
                    amountCents = 5000L,
                    directPayCents = 2000L,
                    balanceAfterCents = 0L,
                    durationMinutes = 90,
                    createdAt = 1000L
                ),
                memberName = "张三"
            ),
            TransactionWithMember(
                transaction = TransactionEntity(
                    id = 31L,
                    accountId = 1L,
                    memberId = 1L,
                    type = TransactionType.MANUAL_CONSUME,
                    paymentMode = PaymentMode.COMBINED,
                    amountCents = 1500L,
                    directPayCents = 500L,
                    balanceAfterCents = 0L,
                    createdAt = 2000L
                ),
                memberName = "张三"
            )
        )

        val range = SummaryCalculator.calculateTimeRange(txs, null, null)
        assertEquals(6500L, range.totalConsumeCents)
        assertEquals(4000L, range.balanceConsumeCents)
        assertEquals(2500L, range.directPayConsumeCents)
        assertEquals(2, range.directPayCount)
        assertEquals(2500L, range.cashInflowCents)
    }
}

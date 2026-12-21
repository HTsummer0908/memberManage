package com.membermanage.app.domain.summary

import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember

data class AllUsersSummary(
    val totalMembers: Int,
    val activeMembers: Int,
    val arrearsMembers: Int,
    val totalBalanceCents: Long,
    val totalRechargeCents: Long,
    val totalConsumeCents: Long,
    val totalPlayMinutes: Int,
    val members: List<MemberEntity>
)

data class MemberPeriodSummary(
    val memberId: Long,
    val memberName: String,
    val rechargeCents: Long,
    val giftCents: Long,
    val consumeCents: Long,
    val playMinutes: Int,
    val txCount: Int
)

data class TimeRangeSummary(
    val rechargeCents: Long,
    val giftCents: Long,
    val rechargeCount: Int,
    val playConsumeCents: Long,
    val playConsumeCount: Int,
    val manualConsumeCents: Long,
    val manualConsumeCount: Int,
    val totalConsumeCents: Long,
    val netChangeCents: Long,
    val totalPlayMinutes: Int,
    val memberBreakdowns: List<MemberPeriodSummary>
)

data class SingleUserSummary(
    val member: MemberEntity,
    val periodRechargeCents: Long,
    val periodGiftCents: Long,
    val periodConsumeCents: Long,
    val periodPlayMinutes: Int,
    val consumeCount: Int,
    val avgConsumeCents: Long,
    val avgPlayMinutes: Int
)

object SummaryCalculator {

    fun calculateAllUsers(members: List<MemberEntity>): AllUsersSummary {
        return AllUsersSummary(
            totalMembers = members.size,
            activeMembers = members.count { !it.isArchived },
            arrearsMembers = members.count { it.balanceCents < 0L },
            totalBalanceCents = members.sumOf { it.balanceCents },
            totalRechargeCents = members.sumOf { it.totalRechargeCents },
            totalConsumeCents = members.sumOf { it.totalConsumeCents },
            totalPlayMinutes = members.sumOf { it.totalPlayMinutes },
            members = members
        )
    }

    fun effectiveTimeMillis(tx: TransactionEntity): Long {
        return if (tx.type == TransactionType.PLAY_CONSUME) {
            tx.startTimeMillis ?: tx.createdAt
        } else {
            tx.createdAt
        }
    }

    fun calculateTimeRange(
        transactions: List<TransactionWithMember>,
        startMillis: Long?,
        endMillis: Long?
    ): TimeRangeSummary {
        val filtered = transactions.filter { item ->
            val tx = item.transaction
            val bizTime = effectiveTimeMillis(tx)
            !tx.isVoided &&
                (startMillis == null || bizTime >= startMillis) &&
                (endMillis == null || bizTime <= endMillis)
        }

        var rechargeCents = 0L
        var giftCents = 0L
        var rechargeCount = 0
        var playConsumeCents = 0L
        var playConsumeCount = 0
        var manualConsumeCents = 0L
        var manualConsumeCount = 0
        var totalPlayMinutes = 0

        val memberMap = linkedMapOf<Long, MutableMemberAccumulator>()

        for (item in filtered) {
            val tx = item.transaction
            val acc = memberMap.getOrPut(tx.memberId) {
                MutableMemberAccumulator(tx.memberId, item.memberName)
            }
            acc.txCount++

            when (tx.type) {
                TransactionType.RECHARGE -> {
                    rechargeCents += tx.amountCents
                    giftCents += tx.giftCents
                    rechargeCount++
                    acc.rechargeCents += tx.amountCents
                    acc.giftCents += tx.giftCents
                }

                TransactionType.PLAY_CONSUME -> {
                    playConsumeCents += tx.amountCents
                    playConsumeCount++
                    totalPlayMinutes += tx.durationMinutes
                    acc.consumeCents += tx.amountCents
                    acc.playMinutes += tx.durationMinutes
                }

                TransactionType.MANUAL_CONSUME -> {
                    manualConsumeCents += tx.amountCents
                    manualConsumeCount++
                    acc.consumeCents += tx.amountCents
                }
            }
        }

        val totalConsumeCents = playConsumeCents + manualConsumeCents
        val breakdowns = memberMap.values
            .map {
                MemberPeriodSummary(
                    memberId = it.memberId,
                    memberName = it.memberName,
                    rechargeCents = it.rechargeCents,
                    giftCents = it.giftCents,
                    consumeCents = it.consumeCents,
                    playMinutes = it.playMinutes,
                    txCount = it.txCount
                )
            }
            .sortedByDescending { it.consumeCents + it.rechargeCents }

        return TimeRangeSummary(
            rechargeCents = rechargeCents,
            giftCents = giftCents,
            rechargeCount = rechargeCount,
            playConsumeCents = playConsumeCents,
            playConsumeCount = playConsumeCount,
            manualConsumeCents = manualConsumeCents,
            manualConsumeCount = manualConsumeCount,
            totalConsumeCents = totalConsumeCents,
            netChangeCents = rechargeCents - totalConsumeCents,
            totalPlayMinutes = totalPlayMinutes,
            memberBreakdowns = breakdowns
        )
    }

    fun calculateSingleUser(
        member: MemberEntity,
        transactions: List<TransactionWithMember>,
        startMillis: Long?,
        endMillis: Long?
    ): SingleUserSummary {
        val filtered = transactions.filter { item ->
            val tx = item.transaction
            val bizTime = effectiveTimeMillis(tx)
            !tx.isVoided &&
                tx.memberId == member.id &&
                (startMillis == null || bizTime >= startMillis) &&
                (endMillis == null || bizTime <= endMillis)
        }

        var rechargeCents = 0L
        var giftCents = 0L
        var consumeCents = 0L
        var playMinutes = 0
        var consumeCount = 0
        var playCount = 0

        for (item in filtered) {
            val tx = item.transaction
            when (tx.type) {
                TransactionType.RECHARGE -> {
                    rechargeCents += tx.amountCents
                    giftCents += tx.giftCents
                }
                TransactionType.PLAY_CONSUME -> {
                    consumeCents += tx.amountCents
                    playMinutes += tx.durationMinutes
                    consumeCount++
                    playCount++
                }
                TransactionType.MANUAL_CONSUME -> {
                    consumeCents += tx.amountCents
                    consumeCount++
                }
            }
        }

        return SingleUserSummary(
            member = member,
            periodRechargeCents = rechargeCents,
            periodGiftCents = giftCents,
            periodConsumeCents = consumeCents,
            periodPlayMinutes = playMinutes,
            consumeCount = consumeCount,
            avgConsumeCents = if (consumeCount > 0) consumeCents / consumeCount else 0L,
            avgPlayMinutes = if (playCount > 0) playMinutes / playCount else 0
        )
    }

    private class MutableMemberAccumulator(
        val memberId: Long,
        val memberName: String,
        var rechargeCents: Long = 0L,
        var giftCents: Long = 0L,
        var consumeCents: Long = 0L,
        var playMinutes: Int = 0,
        var txCount: Int = 0
    )
}

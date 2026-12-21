package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.billing.BillingResult
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TransactionRepository(private val db: AppDatabase) {
    private val memberDao = db.memberDao()
    private val txDao = db.transactionDao()
    private val json = Json { ignoreUnknownKeys = true }

    fun observeAllTransactions(accountId: Long): Flow<List<TransactionWithMember>> =
        txDao.observeTransactionsWithMember(accountId)

    fun observeMemberTransactions(accountId: Long, memberId: Long): Flow<List<TransactionWithMember>> =
        txDao.observeMemberTransactions(accountId, memberId)

    suspend fun recharge(
        accountId: Long,
        memberId: Long,
        amountCents: Long,
        giftCents: Long = 0L,
        note: String = ""
    ): Result<Long> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("充值金额必须大于 0"))
        }
        if (giftCents < 0L) {
            return Result.failure(IllegalArgumentException("赠送金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val member = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                val now = System.currentTimeMillis()
                val newBalance = member.balanceCents + amountCents + giftCents
                memberDao.update(
                    member.copy(
                        balanceCents = newBalance,
                        totalRechargeCents = member.totalRechargeCents + amountCents,
                        updatedAt = now
                    )
                )
                txDao.insert(
                    TransactionEntity(
                        accountId = accountId,
                        memberId = memberId,
                        type = TransactionType.RECHARGE,
                        amountCents = amountCents,
                        giftCents = giftCents,
                        balanceAfterCents = newBalance,
                        note = note.trim(),
                        createdAt = now
                    )
                )
            }
        }
    }

    suspend fun recordPlayConsume(
        accountId: Long,
        memberId: Long,
        configName: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        note: String = ""
    ): Result<Long> {
        if (endTimeMillis <= startTimeMillis) {
            return Result.failure(IllegalArgumentException("结束时间必须晚于开始时间"))
        }
        if (finalAmountCents < 0L) {
            return Result.failure(IllegalArgumentException("消费金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val member = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                val now = System.currentTimeMillis()
                val newBalance = member.balanceCents - finalAmountCents
                memberDao.update(
                    member.copy(
                        balanceCents = newBalance,
                        totalConsumeCents = member.totalConsumeCents + finalAmountCents,
                        totalPlayMinutes = member.totalPlayMinutes + billingResult.actualMinutes,
                        updatedAt = now
                    )
                )
                txDao.insert(
                    TransactionEntity(
                        accountId = accountId,
                        memberId = memberId,
                        type = TransactionType.PLAY_CONSUME,
                        amountCents = finalAmountCents,
                        balanceAfterCents = newBalance,
                        configName = configName,
                        startTimeMillis = startTimeMillis,
                        endTimeMillis = endTimeMillis,
                        durationMinutes = billingResult.actualMinutes,
                        billedMinutes = billingResult.billedMinutes,
                        calculatedCents = billingResult.totalCents,
                        feeBreakdownJson = json.encodeToString(billingResult.segments),
                        note = note.trim(),
                        createdAt = now
                    )
                )
            }
        }
    }

    suspend fun recordManualConsume(
        accountId: Long,
        memberId: Long,
        amountCents: Long,
        note: String = ""
    ): Result<Long> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("消费金额必须大于 0"))
        }
        return runCatching {
            db.withTransaction {
                val member = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                val now = System.currentTimeMillis()
                val newBalance = member.balanceCents - amountCents
                memberDao.update(
                    member.copy(
                        balanceCents = newBalance,
                        totalConsumeCents = member.totalConsumeCents + amountCents,
                        updatedAt = now
                    )
                )
                txDao.insert(
                    TransactionEntity(
                        accountId = accountId,
                        memberId = memberId,
                        type = TransactionType.MANUAL_CONSUME,
                        amountCents = amountCents,
                        balanceAfterCents = newBalance,
                        calculatedCents = amountCents,
                        note = note.trim(),
                        createdAt = now
                    )
                )
            }
        }
    }

    suspend fun voidTransaction(accountId: Long, txId: Long): Result<Unit> {
        return runCatching {
            db.withTransaction {
                val tx = txDao.getTransaction(accountId, txId)
                    ?: throw IllegalArgumentException("流水记录不存在")
                if (tx.isVoided) {
                    throw IllegalArgumentException("该记录已撤销")
                }
                val member = memberDao.getMember(accountId, tx.memberId)
                    ?: throw IllegalArgumentException("关联成员不存在")

                val now = System.currentTimeMillis()
                val updatedMember = when (tx.type) {
                    TransactionType.RECHARGE -> member.copy(
                        balanceCents = member.balanceCents - tx.amountCents - tx.giftCents,
                        totalRechargeCents = (member.totalRechargeCents - tx.amountCents).coerceAtLeast(0L),
                        updatedAt = now
                    )

                    TransactionType.PLAY_CONSUME, TransactionType.MANUAL_CONSUME -> member.copy(
                        balanceCents = member.balanceCents + tx.amountCents,
                        totalConsumeCents = (member.totalConsumeCents - tx.amountCents).coerceAtLeast(0L),
                        totalPlayMinutes = (member.totalPlayMinutes - tx.durationMinutes).coerceAtLeast(0),
                        updatedAt = now
                    )

                    else -> throw IllegalArgumentException("未知交易类型")
                }
                memberDao.update(updatedMember)
                txDao.markVoided(accountId, txId)
            }
        }
    }
}

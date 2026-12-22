package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import kotlinx.coroutines.flow.Flow

class MemberRepository(private val db: AppDatabase) {
    private val memberDao = db.memberDao()
    private val txDao = db.transactionDao()
    private val gameTagDao = db.gameTagDao()

    fun observeMembers(accountId: Long): Flow<List<MemberEntity>> =
        memberDao.observeMembers(accountId)

    fun observeMember(accountId: Long, memberId: Long): Flow<MemberEntity?> =
        memberDao.observeMember(accountId, memberId)

    suspend fun addMember(
        accountId: Long,
        name: String,
        phone: String,
        note: String,
        initialBalanceCents: Long = 0L,
        source: String = "",
        customerType: String = CustomerType.MEMBER,
        favoriteGame: String = ""
    ): Result<Long> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("成员姓名不能为空"))
        }
        if (initialBalanceCents < 0L) {
            return Result.failure(IllegalArgumentException("初始余额不能为负数"))
        }
        val trimmedGame = favoriteGame.trim()
        return runCatching {
            db.withTransaction {
                val now = System.currentTimeMillis()
                ensureGameTagLocked(accountId, trimmedGame)
                val id = memberDao.insert(
                    MemberEntity(
                        accountId = accountId,
                        name = trimmed,
                        phone = phone.trim(),
                        source = source.trim(),
                        customerType = customerType,
                        favoriteGame = trimmedGame,
                        note = note.trim(),
                        balanceCents = initialBalanceCents,
                        totalRechargeCents = initialBalanceCents,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (initialBalanceCents > 0L) {
                    txDao.insert(
                        TransactionEntity(
                            accountId = accountId,
                            memberId = id,
                            type = TransactionType.RECHARGE,
                            amountCents = initialBalanceCents,
                            balanceAfterCents = initialBalanceCents,
                            note = "新增成员初始余额",
                            createdAt = now
                        )
                    )
                }
                id
            }
        }
    }

    suspend fun updateMemberInfo(
        accountId: Long,
        memberId: Long,
        name: String,
        phone: String,
        note: String,
        source: String = "",
        favoriteGame: String = "",
        customerType: String? = null
    ): Result<Unit> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("成员姓名不能为空"))
        }
        val trimmedGame = favoriteGame.trim()
        return runCatching {
            db.withTransaction {
                val existing = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                ensureGameTagLocked(accountId, trimmedGame)
                memberDao.update(
                    existing.copy(
                        name = trimmed,
                        phone = phone.trim(),
                        source = source.trim(),
                        favoriteGame = trimmedGame,
                        customerType = customerType ?: existing.customerType,
                        note = note.trim(),
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun promoteToMember(accountId: Long, memberId: Long): Result<Unit> {
        return runCatching {
            val existing = memberDao.getMember(accountId, memberId)
                ?: throw IllegalArgumentException("成员不存在")
            memberDao.update(
                existing.copy(
                    customerType = CustomerType.MEMBER,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun setArchived(accountId: Long, memberId: Long, archived: Boolean): Result<Unit> {
        return runCatching {
            val existing = memberDao.getMember(accountId, memberId)
                ?: throw IllegalArgumentException("成员不存在")
            memberDao.update(
                existing.copy(
                    isArchived = archived,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteMember(accountId: Long, memberId: Long): Result<Unit> {
        return runCatching {
            memberDao.deleteById(accountId, memberId)
        }
    }

    private suspend fun ensureGameTagLocked(accountId: Long, gameName: String) {
        if (gameName.isBlank()) return
        val existing = gameTagDao.getGameTagsOnce(accountId)
        if (existing.none { it.name.equals(gameName, ignoreCase = true) }) {
            val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            gameTagDao.insert(
                GameTagEntity(
                    accountId = accountId,
                    name = gameName,
                    sortOrder = nextOrder
                )
            )
        }
    }
}

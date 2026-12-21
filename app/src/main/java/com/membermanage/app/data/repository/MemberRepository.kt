package com.membermanage.app.data.repository

import com.membermanage.app.data.local.dao.MemberDao
import com.membermanage.app.data.local.entity.MemberEntity
import kotlinx.coroutines.flow.Flow

class MemberRepository(private val memberDao: MemberDao) {

    fun observeMembers(accountId: Long): Flow<List<MemberEntity>> =
        memberDao.observeMembers(accountId)

    fun observeMember(accountId: Long, memberId: Long): Flow<MemberEntity?> =
        memberDao.observeMember(accountId, memberId)

    suspend fun addMember(
        accountId: Long,
        name: String,
        phone: String,
        note: String,
        initialBalanceCents: Long = 0L
    ): Result<Long> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("成员姓名不能为空"))
        }
        val now = System.currentTimeMillis()
        val id = memberDao.insert(
            MemberEntity(
                accountId = accountId,
                name = trimmed,
                phone = phone.trim(),
                note = note.trim(),
                balanceCents = initialBalanceCents,
                totalRechargeCents = if (initialBalanceCents > 0) initialBalanceCents else 0L,
                createdAt = now,
                updatedAt = now
            )
        )
        return Result.success(id)
    }

    suspend fun updateMemberInfo(
        accountId: Long,
        memberId: Long,
        name: String,
        phone: String,
        note: String
    ): Result<Unit> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("成员姓名不能为空"))
        }
        val existing = memberDao.getMember(accountId, memberId)
            ?: return Result.failure(IllegalArgumentException("成员不存在"))
        memberDao.update(
            existing.copy(
                name = trimmed,
                phone = phone.trim(),
                note = note.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }

    suspend fun setArchived(accountId: Long, memberId: Long, archived: Boolean): Result<Unit> {
        val existing = memberDao.getMember(accountId, memberId)
            ?: return Result.failure(IllegalArgumentException("成员不存在"))
        memberDao.update(
            existing.copy(
                isArchived = archived,
                updatedAt = System.currentTimeMillis()
            )
        )
        return Result.success(Unit)
    }
}

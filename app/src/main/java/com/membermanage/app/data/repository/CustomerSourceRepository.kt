package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import kotlinx.coroutines.flow.Flow

class CustomerSourceRepository(private val db: AppDatabase) {
    private val sourceDao = db.customerSourceDao()
    private val memberDao = db.memberDao()

    fun observeSources(accountId: Long): Flow<List<CustomerSourceEntity>> =
        sourceDao.observeSources(accountId)

    suspend fun addSource(accountId: Long, name: String): Result<Long> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("来源名称不能为空"))
        }
        return runCatching {
            db.withTransaction {
                val existing = sourceDao.getSourcesOnce(accountId)
                if (existing.any { it.name.equals(trimmed, ignoreCase = true) }) {
                    throw IllegalArgumentException("来源「$trimmed」已存在")
                }
                val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
                sourceDao.insert(
                    CustomerSourceEntity(
                        accountId = accountId,
                        name = trimmed,
                        sortOrder = nextOrder
                    )
                )
            }
        }
    }

    suspend fun renameSource(accountId: Long, sourceId: Long, newName: String): Result<Unit> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("来源名称不能为空"))
        }
        return runCatching {
            db.withTransaction {
                val existing = sourceDao.getSourcesOnce(accountId)
                val target = existing.firstOrNull { it.id == sourceId }
                    ?: throw IllegalArgumentException("来源不存在")
                if (existing.any { it.id != sourceId && it.name.equals(trimmed, ignoreCase = true) }) {
                    throw IllegalArgumentException("来源「$trimmed」已存在")
                }
                if (target.name != trimmed) {
                    sourceDao.update(target.copy(name = trimmed))
                    memberDao.renameMemberSource(accountId, target.name, trimmed)
                }
            }
        }
    }

    suspend fun deleteSource(accountId: Long, sourceId: Long): Result<Unit> {
        return runCatching {
            sourceDao.deleteById(accountId, sourceId)
        }
    }
}

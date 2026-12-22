package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.GameTagEntity
import kotlinx.coroutines.flow.Flow

class GameTagRepository(private val db: AppDatabase) {
    private val gameTagDao = db.gameTagDao()
    private val memberDao = db.memberDao()

    fun observeGameTags(accountId: Long): Flow<List<GameTagEntity>> =
        gameTagDao.observeGameTags(accountId)

    suspend fun addGameTag(accountId: Long, name: String): Result<Long> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("游戏标签不能为空"))
        }
        return runCatching {
            db.withTransaction {
                val existing = gameTagDao.getGameTagsOnce(accountId)
                if (existing.any { it.name.equals(trimmed, ignoreCase = true) }) {
                    throw IllegalArgumentException("游戏「$trimmed」已存在")
                }
                val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
                gameTagDao.insert(
                    GameTagEntity(
                        accountId = accountId,
                        name = trimmed,
                        sortOrder = nextOrder
                    )
                )
            }
        }
    }

    suspend fun renameGameTag(accountId: Long, tagId: Long, newName: String): Result<Unit> {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("游戏标签不能为空"))
        }
        return runCatching {
            db.withTransaction {
                val existing = gameTagDao.getGameTagsOnce(accountId)
                val target = existing.firstOrNull { it.id == tagId }
                    ?: throw IllegalArgumentException("标签不存在")
                if (existing.any { it.id != tagId && it.name.equals(trimmed, ignoreCase = true) }) {
                    throw IllegalArgumentException("游戏「$trimmed」已存在")
                }
                if (target.name != trimmed) {
                    gameTagDao.update(target.copy(name = trimmed))
                    memberDao.renameMemberFavoriteGame(accountId, target.name, trimmed)
                }
            }
        }
    }

    suspend fun deleteGameTag(accountId: Long, tagId: Long): Result<Unit> {
        return runCatching {
            gameTagDao.deleteById(accountId, tagId)
        }
    }
}

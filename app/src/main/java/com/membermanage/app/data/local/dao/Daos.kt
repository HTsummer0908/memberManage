package com.membermanage.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.AiChatMessageEntity
import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionWithMember
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id ASC")
    fun observeAllAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id ASC")
    suspend fun getAllAccountsOnce(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
    fun observeAccountById(accountId: Long): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE username = :username LIMIT 1")
    suspend fun getAccountByUsername(username: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)
}

@Dao
interface MemberDao {
    @Query("SELECT * FROM members WHERE account_id = :accountId ORDER BY is_archived ASC, updated_at DESC")
    fun observeMembers(accountId: Long): Flow<List<MemberEntity>>

    @Query("SELECT * FROM members WHERE account_id = :accountId")
    suspend fun getMembersOnce(accountId: Long): List<MemberEntity>

    @Query("SELECT * FROM members WHERE id = :memberId AND account_id = :accountId LIMIT 1")
    fun observeMember(accountId: Long, memberId: Long): Flow<MemberEntity?>

    @Query("SELECT * FROM members WHERE id = :memberId AND account_id = :accountId LIMIT 1")
    suspend fun getMember(accountId: Long, memberId: Long): MemberEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(member: MemberEntity): Long

    @Update
    suspend fun update(member: MemberEntity)

    @Query("DELETE FROM members WHERE id = :memberId AND account_id = :accountId")
    suspend fun deleteById(accountId: Long, memberId: Long)

    @Query("DELETE FROM members WHERE account_id = :accountId")
    suspend fun deleteAllForAccount(accountId: Long)

    @Query("UPDATE members SET source = :newName WHERE account_id = :accountId AND source = :oldName")
    suspend fun renameMemberSource(accountId: Long, oldName: String, newName: String)

    @Query("UPDATE members SET favorite_game = :newName WHERE account_id = :accountId AND favorite_game = :oldName")
    suspend fun renameMemberFavoriteGame(accountId: Long, oldName: String, newName: String)
}

@Dao
interface CustomerSourceDao {
    @Query("SELECT * FROM customer_sources WHERE account_id = :accountId ORDER BY sort_order ASC, id ASC")
    fun observeSources(accountId: Long): Flow<List<CustomerSourceEntity>>

    @Query("SELECT * FROM customer_sources WHERE account_id = :accountId ORDER BY sort_order ASC, id ASC")
    suspend fun getSourcesOnce(accountId: Long): List<CustomerSourceEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(source: CustomerSourceEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(sources: List<CustomerSourceEntity>)

    @Update
    suspend fun update(source: CustomerSourceEntity)

    @Query("DELETE FROM customer_sources WHERE id = :sourceId AND account_id = :accountId")
    suspend fun deleteById(accountId: Long, sourceId: Long)

    @Query("DELETE FROM customer_sources WHERE account_id = :accountId")
    suspend fun deleteAllForAccount(accountId: Long)
}

@Dao
interface GameTagDao {
    @Query("SELECT * FROM game_tags WHERE account_id = :accountId ORDER BY sort_order ASC, id ASC")
    fun observeGameTags(accountId: Long): Flow<List<GameTagEntity>>

    @Query("SELECT * FROM game_tags WHERE account_id = :accountId ORDER BY sort_order ASC, id ASC")
    suspend fun getGameTagsOnce(accountId: Long): List<GameTagEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(tag: GameTagEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(tags: List<GameTagEntity>)

    @Update
    suspend fun update(tag: GameTagEntity)

    @Query("DELETE FROM game_tags WHERE id = :tagId AND account_id = :accountId")
    suspend fun deleteById(accountId: Long, tagId: Long)

    @Query("DELETE FROM game_tags WHERE account_id = :accountId")
    suspend fun deleteAllForAccount(accountId: Long)
}

@Dao
interface BillingDao {
    @Transaction
    @Query("SELECT * FROM billing_configs WHERE account_id = :accountId ORDER BY is_default DESC, id ASC")
    fun observeConfigsWithRules(accountId: Long): Flow<List<BillingConfigWithRules>>

    @Transaction
    @Query("SELECT * FROM billing_configs WHERE account_id = :accountId ORDER BY is_default DESC, id ASC")
    suspend fun getConfigsWithRulesOnce(accountId: Long): List<BillingConfigWithRules>

    @Transaction
    @Query("SELECT * FROM billing_configs WHERE id = :configId AND account_id = :accountId LIMIT 1")
    suspend fun getConfigWithRules(accountId: Long, configId: Long): BillingConfigWithRules?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertConfig(config: BillingConfigEntity): Long

    @Update
    suspend fun updateConfig(config: BillingConfigEntity)

    @Query("UPDATE billing_configs SET is_default = 0 WHERE account_id = :accountId")
    suspend fun clearDefaultForAccount(accountId: Long)

    @Query("UPDATE billing_configs SET is_default = 1 WHERE id = :configId AND account_id = :accountId")
    suspend fun markDefault(accountId: Long, configId: Long)

    @Query("DELETE FROM billing_configs WHERE id = :configId AND account_id = :accountId")
    suspend fun deleteConfig(accountId: Long, configId: Long)

    @Query("DELETE FROM billing_configs WHERE account_id = :accountId")
    suspend fun deleteAllConfigsForAccount(accountId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRules(rules: List<PriceRuleEntity>)

    @Query("DELETE FROM price_rules WHERE config_id = :configId AND account_id = :accountId")
    suspend fun deleteRulesForConfig(accountId: Long, configId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAddons(addons: List<BillingAddonEntity>)

    @Query("DELETE FROM billing_addons WHERE config_id = :configId AND account_id = :accountId")
    suspend fun deleteAddonsForConfig(accountId: Long, configId: Long)
}

@Dao
interface TransactionDao {
    @Query(
        """
        SELECT t.*, m.name AS member_name
        FROM transactions t
        INNER JOIN members m ON t.member_id = m.id
        WHERE t.account_id = :accountId AND t.is_deleted = 0
        ORDER BY t.created_at DESC, t.id DESC
        """
    )
    fun observeTransactionsWithMember(accountId: Long): Flow<List<TransactionWithMember>>

    @Query(
        """
        SELECT t.*, m.name AS member_name
        FROM transactions t
        INNER JOIN members m ON t.member_id = m.id
        WHERE t.account_id = :accountId AND t.member_id = :memberId AND t.is_deleted = 0
        ORDER BY t.created_at DESC, t.id DESC
        """
    )
    fun observeMemberTransactions(accountId: Long, memberId: Long): Flow<List<TransactionWithMember>>

    @Query(
        """
        SELECT t.*, m.name AS member_name
        FROM transactions t
        INNER JOIN members m ON t.member_id = m.id
        WHERE t.account_id = :accountId AND t.is_deleted = 1
        ORDER BY COALESCE(t.deleted_at, t.created_at) DESC, t.id DESC
        """
    )
    fun observeDeletedTransactionsWithMember(accountId: Long): Flow<List<TransactionWithMember>>

    @Query("SELECT * FROM transactions WHERE account_id = :accountId ORDER BY created_at ASC, id ASC")
    suspend fun getTransactionsOnce(accountId: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :txId AND account_id = :accountId LIMIT 1")
    suspend fun getTransaction(accountId: Long, txId: Long): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity): Long

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET is_voided = 1 WHERE id = :txId AND account_id = :accountId AND is_deleted = 0")
    suspend fun markVoided(accountId: Long, txId: Long)

    @Query("UPDATE transactions SET is_deleted = 1, deleted_at = :deletedAt WHERE id = :txId AND account_id = :accountId AND is_voided = 1 AND is_deleted = 0")
    suspend fun markDeleted(accountId: Long, txId: Long, deletedAt: Long)

    @Query("DELETE FROM transactions WHERE account_id = :accountId")
    suspend fun deleteAllForAccount(accountId: Long)
}

@Dao
interface AiMessageDao {
    @Query("SELECT * FROM ai_messages WHERE account_id = :accountId ORDER BY created_at ASC, id ASC")
    fun observeMessages(accountId: Long): Flow<List<AiChatMessageEntity>>

    @Query("SELECT * FROM ai_messages WHERE account_id = :accountId ORDER BY created_at ASC, id ASC")
    suspend fun getMessagesOnce(accountId: Long): List<AiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: AiChatMessageEntity): Long

    @Query("UPDATE ai_messages SET drafts_json = :draftsJson WHERE account_id = :accountId AND client_id = :clientId")
    suspend fun updateDraftsJson(accountId: Long, clientId: String, draftsJson: String)

    @Query("DELETE FROM ai_messages WHERE account_id = :accountId")
    suspend fun deleteAllForAccount(accountId: Long)
}

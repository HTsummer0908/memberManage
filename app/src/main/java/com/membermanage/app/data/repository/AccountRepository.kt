package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.session.SessionPreferences
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class AccountRepository(
    private val db: AppDatabase,
    private val sessionPreferences: SessionPreferences
) {
    private val accountDao = db.accountDao()
    private val billingDao = db.billingDao()
    private val customerSourceDao = db.customerSourceDao()
    private val gameTagDao = db.gameTagDao()

    val currentAccountId: Flow<Long?> = sessionPreferences.currentAccountId

    fun observeAllAccounts(): Flow<List<AccountEntity>> = accountDao.observeAllAccounts()

    fun observeAccount(accountId: Long): Flow<AccountEntity?> = accountDao.observeAccountById(accountId)

    suspend fun register(
        username: String,
        password: String,
        displayName: String
    ): Result<AccountEntity> {
        val trimmedUser = username.trim()
        val trimmedDisplay = displayName.trim().ifEmpty { trimmedUser }
        if (trimmedUser.length < 2) {
            return Result.failure(IllegalArgumentException("用户名至少需要 2 个字符"))
        }
        if (password.length < 4) {
            return Result.failure(IllegalArgumentException("密码至少需要 4 位"))
        }
        return runCatching {
            val existing = accountDao.getAccountByUsername(trimmedUser)
            if (existing != null) {
                throw IllegalArgumentException("用户名「$trimmedUser」已存在")
            }

            val salt = generateSalt()
            val hash = hashPassword(password, salt)
            val now = System.currentTimeMillis()

            val createdAccount = db.withTransaction {
                val id = accountDao.insert(
                    AccountEntity(
                        username = trimmedUser,
                        passwordHash = hash,
                        salt = salt,
                        displayName = trimmedDisplay,
                        createdAt = now
                    )
                )
                // Initialize a default billing scheme with 30-minute billing unit
                val configId = billingDao.insertConfig(
                    BillingConfigEntity(
                        accountId = id,
                        name = "日常默认方案",
                        defaultHourlyPriceCents = 2000L,
                        billingUnitMinutes = 30,
                        isDefault = true,
                        createdAt = now
                    )
                )
                billingDao.insertRules(
                    listOf(
                        PriceRuleEntity(
                            accountId = id,
                            configId = configId,
                            label = "日场",
                            startMinuteOfDay = 9 * 60,
                            endMinuteOfDay = 18 * 60,
                            hourlyPriceCents = 2000L,
                            sortOrder = 0
                        ),
                        PriceRuleEntity(
                            accountId = id,
                            configId = configId,
                            label = "晚场",
                            startMinuteOfDay = 18 * 60,
                            endMinuteOfDay = 24 * 60,
                            hourlyPriceCents = 3000L,
                            sortOrder = 1
                        )
                    )
                )
                customerSourceDao.insertAll(
                    listOf(
                        CustomerSourceEntity(accountId = id, name = "闲鱼", sortOrder = 0),
                        CustomerSourceEntity(accountId = id, name = "小红书", sortOrder = 1)
                    )
                )
                gameTagDao.insertAll(
                    listOf(
                        GameTagEntity(accountId = id, name = "桌游", sortOrder = 0),
                        GameTagEntity(accountId = id, name = "Switch", sortOrder = 1),
                        GameTagEntity(accountId = id, name = "麻将", sortOrder = 2),
                        GameTagEntity(accountId = id, name = "剧本杀", sortOrder = 3)
                    )
                )
                AccountEntity(
                    id = id,
                    username = trimmedUser,
                    passwordHash = hash,
                    salt = salt,
                    displayName = trimmedDisplay,
                    createdAt = now
                )
            }

            sessionPreferences.setCurrentAccountId(createdAccount.id)
            createdAccount
        }
    }

    suspend fun login(username: String, password: String): Result<AccountEntity> {
        val trimmedUser = username.trim()
        if (trimmedUser.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入用户名"))
        }
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入密码"))
        }
        return runCatching {
            val account = accountDao.getAccountByUsername(trimmedUser)
                ?: throw IllegalArgumentException("账号不存在")
            val computedHash = hashPassword(password, account.salt)
            if (computedHash != account.passwordHash) {
                throw IllegalArgumentException("密码错误")
            }
            sessionPreferences.setCurrentAccountId(account.id)
            account
        }
    }

    suspend fun changePassword(
        accountId: Long,
        oldPassword: String,
        newPassword: String
    ): Result<Unit> {
        if (oldPassword.isEmpty()) {
            return Result.failure(IllegalArgumentException("请输入原密码"))
        }
        if (newPassword.length < 4) {
            return Result.failure(IllegalArgumentException("新密码至少需要 4 位"))
        }
        return runCatching {
            val account = accountDao.getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            if (hashPassword(oldPassword, account.salt) != account.passwordHash) {
                throw IllegalArgumentException("原密码错误")
            }
            val newSalt = generateSalt()
            val newHash = hashPassword(newPassword, newSalt)
            accountDao.update(account.copy(passwordHash = newHash, salt = newSalt))
        }
    }

    suspend fun updateDisplayName(accountId: Long, newDisplayName: String): Result<Unit> {
        val trimmed = newDisplayName.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("账本名称不能为空"))
        }
        return runCatching {
            val account = accountDao.getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            accountDao.update(account.copy(displayName = trimmed))
        }
    }

    suspend fun logout() {
        runCatching {
            sessionPreferences.setCurrentAccountId(null)
        }
    }

    private fun generateSalt(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    private fun hashPassword(password: String, saltBase64: String): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val spec = PBEKeySpec(password.toCharArray(), salt, 10000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val hash = factory.generateSecret(spec).encoded
        return Base64.getEncoder().encodeToString(hash)
    }
}

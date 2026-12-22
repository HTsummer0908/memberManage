package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.local.entity.hasPassword
import com.membermanage.app.data.session.SessionPreferences
import kotlinx.coroutines.flow.Flow
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordCodec {
    fun createCredentials(password: String): Pair<String, String> {
        if (password.isEmpty()) return "" to ""
        val salt = generateSalt()
        return hashPassword(password, salt) to salt
    }

    fun verify(password: String, passwordHash: String, salt: String): Boolean {
        if (passwordHash.isEmpty()) return true
        if (password.isEmpty() || salt.isEmpty()) return false
        return hashPassword(password, salt) == passwordHash
    }

    fun resolveHint(password: String, hint: String): String {
        return if (password.isEmpty()) "" else hint.trim()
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

fun suggestUniqueUsername(base: String, existingUsernames: Collection<String>): String {
    val cleanBase = base.trim().takeIf { it.length >= 2 } ?: "imported_ledger"
    val taken = existingUsernames.toHashSet()
    if (cleanBase !in taken) return cleanBase
    var suffix = 2
    while ("${cleanBase}_$suffix" in taken) {
        suffix++
    }
    return "${cleanBase}_$suffix"
}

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
        displayName: String,
        passwordHint: String = ""
    ): Result<AccountEntity> {
        val trimmedUser = username.trim()
        val trimmedDisplay = displayName.trim().ifEmpty { trimmedUser }
        if (trimmedUser.length < 2) {
            return Result.failure(IllegalArgumentException("用户名至少需要 2 个字符"))
        }
        return runCatching {
            val existing = accountDao.getAccountByUsername(trimmedUser)
            if (existing != null) {
                throw IllegalArgumentException("用户名「$trimmedUser」已存在")
            }

            val (hash, salt) = PasswordCodec.createCredentials(password)
            val resolvedHint = PasswordCodec.resolveHint(password, passwordHint)
            val now = System.currentTimeMillis()

            val createdAccount = db.withTransaction {
                val id = accountDao.insert(
                    AccountEntity(
                        username = trimmedUser,
                        passwordHash = hash,
                        salt = salt,
                        passwordHint = resolvedHint,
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
                    passwordHint = resolvedHint,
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
        return runCatching {
            val account = accountDao.getAccountByUsername(trimmedUser)
                ?: throw IllegalArgumentException("账号不存在")
            if (account.hasPassword) {
                if (password.isEmpty()) {
                    throw IllegalArgumentException("请输入密码")
                }
                if (!PasswordCodec.verify(password, account.passwordHash, account.salt)) {
                    throw IllegalArgumentException("密码错误")
                }
            }
            sessionPreferences.setCurrentAccountId(account.id)
            account
        }
    }

    suspend fun verifyPasswordForAccount(accountId: Long, password: String): Result<AccountEntity> {
        return runCatching {
            val account = accountDao.getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            if (account.hasPassword) {
                if (password.isEmpty()) {
                    throw IllegalArgumentException("请输入目标账号密码")
                }
                if (!PasswordCodec.verify(password, account.passwordHash, account.salt)) {
                    throw IllegalArgumentException("密码错误")
                }
            }
            account
        }
    }

    suspend fun activateAccountSession(accountId: Long) {
        sessionPreferences.setCurrentAccountId(accountId)
    }

    suspend fun updatePasswordAndHint(
        accountId: Long,
        oldPassword: String,
        newPassword: String,
        passwordHint: String
    ): Result<Boolean> {
        return runCatching {
            val account = accountDao.getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            if (account.hasPassword) {
                if (oldPassword.isEmpty()) {
                    throw IllegalArgumentException("请输入原密码")
                }
                if (!PasswordCodec.verify(oldPassword, account.passwordHash, account.salt)) {
                    throw IllegalArgumentException("原密码错误")
                }
            }
            val (newHash, newSalt) = PasswordCodec.createCredentials(newPassword)
            val resolvedHint = PasswordCodec.resolveHint(newPassword, passwordHint)
            accountDao.update(
                account.copy(
                    passwordHash = newHash,
                    salt = newSalt,
                    passwordHint = resolvedHint
                )
            )
            newPassword.isNotEmpty()
        }
    }

    suspend fun updatePasswordHint(accountId: Long, newHint: String): Result<Unit> {
        return runCatching {
            val account = accountDao.getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            if (!account.hasPassword) {
                throw IllegalArgumentException("请先设置登录密码后再配置密码提示")
            }
            accountDao.update(account.copy(passwordHint = newHint.trim()))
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
}

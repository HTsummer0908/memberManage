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
import com.membermanage.app.domain.billing.QuickDurationPresets
import com.membermanage.app.domain.onboarding.InitialAccountConfig
import com.membermanage.app.domain.onboarding.InitialBillingConfig
import com.membermanage.app.domain.onboarding.OnboardingBillingValidator
import com.membermanage.app.domain.onboarding.OnboardingTagHelper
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
        passwordHint: String = "",
        initialConfig: InitialAccountConfig = InitialAccountConfig.legacyDefault(),
        activateSession: Boolean = true
    ): Result<AccountEntity> {
        val trimmedUser = username.trim()
        val trimmedDisplay = displayName.trim().ifEmpty { trimmedUser }
        if (trimmedUser.length < 2) {
            return Result.failure(IllegalArgumentException("用户名至少需要 2 个字符"))
        }
        val billingError = OnboardingBillingValidator.validate(initialConfig.billingConfig)
        if (billingError != null) {
            return Result.failure(IllegalArgumentException(billingError))
        }
        return runCatching {
            val existing = accountDao.getAccountByUsername(trimmedUser)
            if (existing != null) {
                throw IllegalArgumentException("用户名「$trimmedUser」已存在")
            }

            val (hash, salt) = PasswordCodec.createCredentials(password)
            val resolvedHint = PasswordCodec.resolveHint(password, passwordHint)
            val now = System.currentTimeMillis()
            val billingCfg = initialConfig.billingConfig
            val normalizedSources = OnboardingTagHelper.normalizeList(initialConfig.customerSources)
            val normalizedGames = OnboardingTagHelper.normalizeList(initialConfig.gameTags)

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
                val configId = billingDao.insertConfig(
                    BillingConfigEntity(
                        accountId = id,
                        name = billingCfg.name.trim().ifEmpty { InitialBillingConfig.DEFAULT_CONFIG_NAME },
                        defaultHourlyPriceCents = billingCfg.defaultHourlyPriceCents,
                        billingUnitMinutes = billingCfg.billingUnitMinutes,
                        isDefault = true,
                        createdAt = now
                    )
                )
                if (billingCfg.rules.isNotEmpty()) {
                    billingDao.insertRules(
                        billingCfg.rules.mapIndexed { idx, rule ->
                            PriceRuleEntity(
                                accountId = id,
                                configId = configId,
                                label = rule.label.trim().ifEmpty { "时段${idx + 1}" },
                                startMinuteOfDay = rule.startMinuteOfDay,
                                endMinuteOfDay = rule.endMinuteOfDay,
                                hourlyPriceCents = rule.hourlyPriceCents,
                                sortOrder = idx
                            )
                        }
                    )
                }
                if (normalizedSources.isNotEmpty()) {
                    customerSourceDao.insertAll(
                        normalizedSources.mapIndexed { idx, name ->
                            CustomerSourceEntity(accountId = id, name = name, sortOrder = idx)
                        }
                    )
                }
                if (normalizedGames.isNotEmpty()) {
                    gameTagDao.insertAll(
                        normalizedGames.mapIndexed { idx, name ->
                            GameTagEntity(accountId = id, name = name, sortOrder = idx)
                        }
                    )
                }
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

            if (activateSession) {
                sessionPreferences.setCurrentAccountId(createdAccount.id)
            }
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
                ?: throw IllegalArgumentException("账本不存在")
            accountDao.update(account.copy(displayName = trimmed))
        }
    }

    suspend fun updateQuickDurations(accountId: Long, durations: List<Int>): Result<List<Int>> {
        val normalized = QuickDurationPresets.normalize(durations)
        if (normalized.isEmpty()) {
            return Result.failure(IllegalArgumentException("至少需要保留一个快捷时长选项"))
        }
        return runCatching {
            val account = accountDao.getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            accountDao.update(
                account.copy(quickDurationsCsv = QuickDurationPresets.toCsv(normalized))
            )
            normalized
        }
    }

    suspend fun logout() {
        runCatching {
            sessionPreferences.setCurrentAccountId(null)
        }
    }
}

package com.membermanage.app.data.backup

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.EntrySource
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.repository.PasswordCodec
import com.membermanage.app.domain.billing.QuickDurationPresets
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class BackupCustomerSource(
    val name: String,
    val sortOrder: Int = 0
)

@Serializable
data class BackupGameTag(
    val name: String,
    val sortOrder: Int = 0
)

/**
 * Keeps schemaVersion = 2 on export so older v2/v3 apps with ignoreUnknownKeys = true
 * can still import backups cleanly without rejecting "备份文件版本过高", while formatRevision
 * tracks the additive field set (v4 add-ons, walk-ins, game tags).
 */
@Serializable
data class AccountBackupPayload(
    val schemaVersion: Int = 2,
    val formatRevision: Int = 6,
    val exportedAt: Long,
    val accountUsername: String,
    val accountDisplayName: String,
    val members: List<BackupMember>,
    val billingConfigs: List<BackupBillingConfig>,
    val transactions: List<BackupTransaction>,
    val customerSources: List<BackupCustomerSource> = emptyList(),
    val gameTags: List<BackupGameTag> = emptyList(),
    val quickDurations: List<Int> = QuickDurationPresets.DEFAULT_MINUTES
)

@Serializable
data class BackupMember(
    val originalId: Long,
    val name: String,
    val phone: String = "",
    val source: String = "",
    val customerType: String = CustomerType.MEMBER,
    val favoriteGame: String = "",
    val note: String = "",
    val balanceCents: Long,
    val totalRechargeCents: Long,
    val totalConsumeCents: Long,
    val totalPlayMinutes: Int,
    val isArchived: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
data class BackupBillingConfig(
    val originalId: Long,
    val name: String,
    val defaultHourlyPriceCents: Long,
    val billingUnitMinutes: Int,
    val isDefault: Boolean,
    val createdAt: Long,
    val rules: List<BackupPriceRule>,
    val addons: List<BackupBillingAddon> = emptyList()
)

@Serializable
data class BackupPriceRule(
    val label: String,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val hourlyPriceCents: Long,
    val sortOrder: Int
)

@Serializable
data class BackupBillingAddon(
    val name: String,
    val extraHourlyPriceCents: Long,
    val hasTimeRange: Boolean = false,
    val startMinuteOfDay: Int = 0,
    val endMinuteOfDay: Int = 1440,
    val defaultEnabled: Boolean = false,
    val sortOrder: Int = 0
)

@Serializable
data class BackupTransaction(
    val originalMemberId: Long,
    val type: String,
    val paymentMode: String = PaymentMode.BALANCE,
    val amountCents: Long,
    val directPayCents: Long = 0L,
    val giftCents: Long = 0L,
    val balanceAfterCents: Long,
    val configName: String = "",
    val startTimeMillis: Long? = null,
    val endTimeMillis: Long? = null,
    val durationMinutes: Int = 0,
    val billedMinutes: Int = 0,
    val calculatedCents: Long = 0L,
    val feeBreakdownJson: String = "",
    val note: String = "",
    val isVoided: Boolean = false,
    val createdAt: Long,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null,
    val updatedAt: Long? = null,
    val configId: Long? = null,
    val selectedAddonNamesJson: String = "",
    val entrySource: String = EntrySource.MANUAL,
    val aiSourceText: String = "",
    val playSegmentsJson: String = ""
)

data class BackupPreviewInfo(
    val accountUsername: String,
    val accountDisplayName: String,
    val exportedAt: Long,
    val schemaVersion: Int,
    val formatRevision: Int,
    val memberCount: Int,
    val configCount: Int,
    val addonCount: Int,
    val transactionCount: Int
)

class BackupManager(private val db: AppDatabase) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun inspectBackupSummary(rawJson: String): Result<BackupPreviewInfo> {
        return runCatching {
            val payload = json.decodeFromString<AccountBackupPayload>(rawJson)
            if (payload.schemaVersion > 4) {
                throw IllegalArgumentException("备份文件版本过高，请升级应用后导入")
            }
            BackupPreviewInfo(
                accountUsername = payload.accountUsername,
                accountDisplayName = payload.accountDisplayName,
                exportedAt = payload.exportedAt,
                schemaVersion = payload.schemaVersion,
                formatRevision = payload.formatRevision,
                memberCount = payload.members.size,
                configCount = payload.billingConfigs.size,
                addonCount = payload.billingConfigs.sumOf { it.addons.size },
                transactionCount = payload.transactions.size
            )
        }
    }

    suspend fun exportAccountPayload(accountId: Long): Result<AccountBackupPayload> {
        return runCatching {
            val account = db.accountDao().getAccountById(accountId)
                ?: throw IllegalArgumentException("账号不存在")
            val members = db.memberDao().getMembersOnce(accountId)
            val configs = db.billingDao().getConfigsWithRulesOnce(accountId)
            val transactions = db.transactionDao().getTransactionsOnce(accountId)
            val sources = db.customerSourceDao().getSourcesOnce(accountId)
            val gameTags = db.gameTagDao().getGameTagsOnce(accountId)

            AccountBackupPayload(
                schemaVersion = 2,
                formatRevision = 6,
                exportedAt = System.currentTimeMillis(),
                accountUsername = account.username,
                accountDisplayName = account.displayName,
                members = members.map {
                    BackupMember(
                        originalId = it.id,
                        name = it.name,
                        phone = it.phone,
                        source = it.source,
                        customerType = it.customerType,
                        favoriteGame = it.favoriteGame,
                        note = it.note,
                        balanceCents = it.balanceCents,
                        totalRechargeCents = it.totalRechargeCents,
                        totalConsumeCents = it.totalConsumeCents,
                        totalPlayMinutes = it.totalPlayMinutes,
                        isArchived = it.isArchived,
                        createdAt = it.createdAt,
                        updatedAt = it.updatedAt
                    )
                },
                billingConfigs = configs.map { cwr ->
                    BackupBillingConfig(
                        originalId = cwr.config.id,
                        name = cwr.config.name,
                        defaultHourlyPriceCents = cwr.config.defaultHourlyPriceCents,
                        billingUnitMinutes = cwr.config.billingUnitMinutes,
                        isDefault = cwr.config.isDefault,
                        createdAt = cwr.config.createdAt,
                        rules = cwr.rules.sortedBy { it.sortOrder }.map { r ->
                            BackupPriceRule(
                                label = r.label,
                                startMinuteOfDay = r.startMinuteOfDay,
                                endMinuteOfDay = r.endMinuteOfDay,
                                hourlyPriceCents = r.hourlyPriceCents,
                                sortOrder = r.sortOrder
                            )
                        },
                        addons = cwr.addons.sortedBy { it.sortOrder }.map { a ->
                            BackupBillingAddon(
                                name = a.name,
                                extraHourlyPriceCents = a.extraHourlyPriceCents,
                                hasTimeRange = a.hasTimeRange,
                                startMinuteOfDay = a.startMinuteOfDay,
                                endMinuteOfDay = a.endMinuteOfDay,
                                defaultEnabled = a.defaultEnabled,
                                sortOrder = a.sortOrder
                            )
                        }
                    )
                },
                transactions = transactions.map { t ->
                    BackupTransaction(
                        originalMemberId = t.memberId,
                        type = t.type,
                        paymentMode = t.paymentMode,
                        amountCents = t.amountCents,
                        directPayCents = t.directPayCents,
                        giftCents = t.giftCents,
                        balanceAfterCents = t.balanceAfterCents,
                        configName = t.configName,
                        startTimeMillis = t.startTimeMillis,
                        endTimeMillis = t.endTimeMillis,
                        durationMinutes = t.durationMinutes,
                        billedMinutes = t.billedMinutes,
                        calculatedCents = t.calculatedCents,
                        feeBreakdownJson = t.feeBreakdownJson,
                        note = t.note,
                        isVoided = t.isVoided,
                        createdAt = t.createdAt,
                        isDeleted = t.isDeleted,
                        deletedAt = t.deletedAt,
                        updatedAt = t.updatedAt,
                        configId = t.configId,
                        selectedAddonNamesJson = t.selectedAddonNamesJson,
                        entrySource = t.entrySource,
                        aiSourceText = t.aiSourceText,
                        playSegmentsJson = t.playSegmentsJson
                    )
                },
                customerSources = sources.map { s ->
                    BackupCustomerSource(name = s.name, sortOrder = s.sortOrder)
                },
                gameTags = gameTags.map { g ->
                    BackupGameTag(name = g.name, sortOrder = g.sortOrder)
                },
                quickDurations = QuickDurationPresets.parseCsv(account.quickDurationsCsv)
            )
        }
    }

    suspend fun exportAccountJson(accountId: Long): Result<String> {
        return exportAccountPayload(accountId).map { json.encodeToString(it) }
    }

    fun inspectPayloadSummary(payload: AccountBackupPayload): BackupPreviewInfo {
        return BackupPreviewInfo(
            accountUsername = payload.accountUsername,
            accountDisplayName = payload.accountDisplayName,
            exportedAt = payload.exportedAt,
            schemaVersion = payload.schemaVersion,
            formatRevision = payload.formatRevision,
            memberCount = payload.members.size,
            configCount = payload.billingConfigs.size,
            addonCount = payload.billingConfigs.sumOf { it.addons.size },
            transactionCount = payload.transactions.size
        )
    }

    private fun decodeAndValidatePayload(rawJson: String): AccountBackupPayload {
        val payload = json.decodeFromString<AccountBackupPayload>(rawJson)
        if (payload.schemaVersion > 4) {
            throw IllegalArgumentException("备份文件版本过高，请升级应用后导入")
        }
        return payload
    }

    suspend fun importAccountJson(accountId: Long, rawJson: String): Result<String> {
        return runCatching {
            val payload = decodeAndValidatePayload(rawJson)
            db.withTransaction {
                restorePayloadIntoAccount(accountId, payload)
            }
        }
    }

    suspend fun importBackupAsNewAccount(
        rawJson: String,
        username: String,
        password: String,
        displayName: String,
        passwordHint: String = ""
    ): Result<Pair<AccountEntity, String>> {
        val trimmedUser = username.trim()
        val trimmedDisplay = displayName.trim().ifEmpty { trimmedUser }
        if (trimmedUser.length < 2) {
            return Result.failure(IllegalArgumentException("用户名至少需要 2 个字符"))
        }
        return runCatching {
            val payload = decodeAndValidatePayload(rawJson)
            db.withTransaction {
                val accountDao = db.accountDao()
                if (accountDao.getAccountByUsername(trimmedUser) != null) {
                    throw IllegalArgumentException("用户名「$trimmedUser」已存在，请修改用户名或切换为覆盖已有账号")
                }
                val (hash, salt) = PasswordCodec.createCredentials(password)
                val resolvedHint = PasswordCodec.resolveHint(password, passwordHint)
                val now = System.currentTimeMillis()
                val newAccountId = accountDao.insert(
                    AccountEntity(
                        username = trimmedUser,
                        passwordHash = hash,
                        salt = salt,
                        passwordHint = resolvedHint,
                        displayName = trimmedDisplay,
                        createdAt = now
                    )
                )
                val account = AccountEntity(
                    id = newAccountId,
                    username = trimmedUser,
                    passwordHash = hash,
                    salt = salt,
                    passwordHint = resolvedHint,
                    displayName = trimmedDisplay,
                    createdAt = now
                )
                val summaryMsg = restorePayloadIntoAccount(newAccountId, payload)
                account to summaryMsg
            }
        }
    }

    private suspend fun restorePayloadIntoAccount(
        accountId: Long,
        payload: AccountBackupPayload
    ): String {
        val txDao = db.transactionDao()
        val memberDao = db.memberDao()
        val billingDao = db.billingDao()
        val sourceDao = db.customerSourceDao()
        val gameTagDao = db.gameTagDao()

        // Clear target account data before restoring
        txDao.deleteAllForAccount(accountId)
        memberDao.deleteAllForAccount(accountId)
        billingDao.deleteAllConfigsForAccount(accountId)
        sourceDao.deleteAllForAccount(accountId)
        gameTagDao.deleteAllForAccount(accountId)

        db.accountDao().getAccountById(accountId)?.let { account ->
            db.accountDao().update(
                account.copy(quickDurationsCsv = QuickDurationPresets.toCsv(payload.quickDurations))
            )
        }

        val sourceEntities = if (payload.customerSources.isEmpty()) {
            listOf(
                CustomerSourceEntity(accountId = accountId, name = "闲鱼", sortOrder = 0),
                CustomerSourceEntity(accountId = accountId, name = "小红书", sortOrder = 1)
            )
        } else {
            payload.customerSources.mapIndexed { idx, s ->
                CustomerSourceEntity(accountId = accountId, name = s.name, sortOrder = idx)
            }
        }
        sourceDao.insertAll(sourceEntities)

        val tagEntities = if (payload.gameTags.isEmpty()) {
            val fromMembers = payload.members
                .map { it.favoriteGame.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val base = listOf("桌游", "Switch", "麻将", "剧本杀")
            (base + fromMembers).distinct().mapIndexed { idx, g ->
                GameTagEntity(accountId = accountId, name = g, sortOrder = idx)
            }
        } else {
            payload.gameTags.mapIndexed { idx, g ->
                GameTagEntity(accountId = accountId, name = g.name, sortOrder = idx)
            }
        }
        gameTagDao.insertAll(tagEntities)

        val memberIdMap = mutableMapOf<Long, Long>()
        for (m in payload.members) {
            val newMemberId = memberDao.insert(
                MemberEntity(
                    accountId = accountId,
                    name = m.name,
                    phone = m.phone,
                    source = m.source,
                    customerType = m.customerType,
                    favoriteGame = m.favoriteGame,
                    note = m.note,
                    balanceCents = m.balanceCents,
                    totalRechargeCents = m.totalRechargeCents,
                    totalConsumeCents = m.totalConsumeCents,
                    totalPlayMinutes = m.totalPlayMinutes,
                    isArchived = m.isArchived,
                    createdAt = m.createdAt,
                    updatedAt = m.updatedAt
                )
            )
            memberIdMap[m.originalId] = newMemberId
        }

        val configIdMap = mutableMapOf<Long, Long>()
        var restoredAddons = 0
        if (payload.billingConfigs.isEmpty()) {
            billingDao.insertConfig(
                BillingConfigEntity(
                    accountId = accountId,
                    name = "日常默认方案",
                    defaultHourlyPriceCents = 2000L,
                    billingUnitMinutes = 30,
                    isDefault = true,
                    createdAt = System.currentTimeMillis()
                )
            )
        } else {
            var hasDefault = false
            for ((index, cfg) in payload.billingConfigs.withIndex()) {
                val isDef = cfg.isDefault && !hasDefault
                if (isDef) hasDefault = true
                val newConfigId = billingDao.insertConfig(
                    BillingConfigEntity(
                        accountId = accountId,
                        name = cfg.name,
                        defaultHourlyPriceCents = cfg.defaultHourlyPriceCents,
                        billingUnitMinutes = cfg.billingUnitMinutes,
                        isDefault = isDef || (!hasDefault && index == payload.billingConfigs.lastIndex),
                        createdAt = cfg.createdAt
                    )
                )
                configIdMap[cfg.originalId] = newConfigId
                if (cfg.rules.isNotEmpty()) {
                    billingDao.insertRules(
                        cfg.rules.map { r ->
                            PriceRuleEntity(
                                accountId = accountId,
                                configId = newConfigId,
                                label = r.label,
                                startMinuteOfDay = r.startMinuteOfDay,
                                endMinuteOfDay = r.endMinuteOfDay,
                                hourlyPriceCents = r.hourlyPriceCents,
                                sortOrder = r.sortOrder
                            )
                        }
                    )
                }
                if (cfg.addons.isNotEmpty()) {
                    billingDao.insertAddons(
                        cfg.addons.mapIndexed { idx, a ->
                            BillingAddonEntity(
                                accountId = accountId,
                                configId = newConfigId,
                                name = a.name,
                                extraHourlyPriceCents = a.extraHourlyPriceCents,
                                hasTimeRange = a.hasTimeRange,
                                startMinuteOfDay = a.startMinuteOfDay,
                                endMinuteOfDay = a.endMinuteOfDay,
                                defaultEnabled = a.defaultEnabled,
                                sortOrder = idx
                            )
                        }
                    )
                    restoredAddons += cfg.addons.size
                }
            }
        }

        var restoredTxCount = 0
        for (t in payload.transactions) {
            val mappedMemberId = memberIdMap[t.originalMemberId] ?: continue
            val mappedConfigId = t.configId?.let { configIdMap[it] }
            txDao.insert(
                TransactionEntity(
                    accountId = accountId,
                    memberId = mappedMemberId,
                    type = t.type,
                    paymentMode = t.paymentMode,
                    amountCents = t.amountCents,
                    directPayCents = t.directPayCents,
                    giftCents = t.giftCents,
                    balanceAfterCents = t.balanceAfterCents,
                    configName = t.configName,
                    startTimeMillis = t.startTimeMillis,
                    endTimeMillis = t.endTimeMillis,
                    durationMinutes = t.durationMinutes,
                    billedMinutes = t.billedMinutes,
                    calculatedCents = t.calculatedCents,
                    feeBreakdownJson = t.feeBreakdownJson,
                    note = t.note,
                    isVoided = t.isVoided,
                    createdAt = t.createdAt,
                    isDeleted = t.isDeleted,
                    deletedAt = t.deletedAt,
                    updatedAt = t.updatedAt,
                    configId = mappedConfigId,
                    selectedAddonNamesJson = t.selectedAddonNamesJson,
                    entrySource = t.entrySource,
                    aiSourceText = t.aiSourceText,
                    playSegmentsJson = t.playSegmentsJson
                )
            )
            restoredTxCount++
        }
        val addonPart = if (restoredAddons > 0) "（含 $restoredAddons 个附加项）" else ""
        return "导入成功：${payload.members.size} 位客户，${payload.billingConfigs.size} 套计费方案$addonPart，$restoredTxCount 条流水"
    }
}

package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.BillingAddonEntity
import com.membermanage.app.data.local.entity.BillingConfigEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.PriceRuleEntity
import com.membermanage.app.domain.billing.BillingCalculator
import kotlinx.coroutines.flow.Flow

data class RuleDraft(
    val label: String,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val hourlyPriceCents: Long
)

data class AddonDraft(
    val name: String,
    val extraHourlyPriceCents: Long,
    val hasTimeRange: Boolean,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val defaultEnabled: Boolean
)

class BillingRepository(private val db: AppDatabase) {
    private val billingDao = db.billingDao()

    fun observeConfigs(accountId: Long): Flow<List<BillingConfigWithRules>> =
        billingDao.observeConfigsWithRules(accountId)

    suspend fun saveConfig(
        accountId: Long,
        configId: Long?,
        name: String,
        defaultHourlyPriceCents: Long,
        billingUnitMinutes: Int,
        isDefault: Boolean,
        rules: List<RuleDraft>,
        addons: List<AddonDraft> = emptyList()
    ): Result<Long> {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            return Result.failure(IllegalArgumentException("方案名称不能为空"))
        }
        if (defaultHourlyPriceCents < 0L) {
            return Result.failure(IllegalArgumentException("默认单价不能为负数"))
        }
        if (billingUnitMinutes !in listOf(1, 15, 30, 60)) {
            return Result.failure(IllegalArgumentException("不支持的计费粒度"))
        }

        val ruleEntitiesForValidation = rules.mapIndexed { idx, draft ->
            PriceRuleEntity(
                accountId = accountId,
                configId = configId ?: 0L,
                label = draft.label.trim().ifEmpty { "时段${idx + 1}" },
                startMinuteOfDay = draft.startMinuteOfDay,
                endMinuteOfDay = draft.endMinuteOfDay,
                hourlyPriceCents = draft.hourlyPriceCents,
                sortOrder = idx
            )
        }
        val validationError = BillingCalculator.validateRules(ruleEntitiesForValidation)
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }

        val addonEntitiesForValidation = addons.mapIndexed { idx, draft ->
            BillingAddonEntity(
                accountId = accountId,
                configId = configId ?: 0L,
                name = draft.name.trim(),
                extraHourlyPriceCents = draft.extraHourlyPriceCents,
                hasTimeRange = draft.hasTimeRange,
                startMinuteOfDay = if (draft.hasTimeRange) draft.startMinuteOfDay else 0,
                endMinuteOfDay = if (draft.hasTimeRange) draft.endMinuteOfDay else 1440,
                defaultEnabled = draft.defaultEnabled,
                sortOrder = idx
            )
        }
        val addonError = BillingCalculator.validateAddons(addonEntitiesForValidation)
        if (addonError != null) {
            return Result.failure(IllegalArgumentException(addonError))
        }

        return runCatching {
            db.withTransaction {
                val existingList = billingDao.getConfigsWithRulesOnce(accountId)
                val shouldBeDefault = isDefault || existingList.isEmpty()
                if (shouldBeDefault) {
                    billingDao.clearDefaultForAccount(accountId)
                }

                val finalId = if (configId == null || configId <= 0L) {
                    billingDao.insertConfig(
                        BillingConfigEntity(
                            accountId = accountId,
                            name = trimmedName,
                            defaultHourlyPriceCents = defaultHourlyPriceCents,
                            billingUnitMinutes = billingUnitMinutes,
                            isDefault = shouldBeDefault,
                            createdAt = System.currentTimeMillis()
                        )
                    )
                } else {
                    val old = billingDao.getConfigWithRules(accountId, configId)?.config
                        ?: throw IllegalArgumentException("计费方案不存在")
                    billingDao.updateConfig(
                        old.copy(
                            name = trimmedName,
                            defaultHourlyPriceCents = defaultHourlyPriceCents,
                            billingUnitMinutes = billingUnitMinutes,
                            isDefault = shouldBeDefault
                        )
                    )
                    billingDao.deleteRulesForConfig(accountId, configId)
                    billingDao.deleteAddonsForConfig(accountId, configId)
                    configId
                }

                if (ruleEntitiesForValidation.isNotEmpty()) {
                    billingDao.insertRules(
                        ruleEntitiesForValidation.map { it.copy(configId = finalId) }
                    )
                }

                if (addonEntitiesForValidation.isNotEmpty()) {
                    billingDao.insertAddons(
                        addonEntitiesForValidation.map { it.copy(configId = finalId) }
                    )
                }

                val refreshed = billingDao.getConfigsWithRulesOnce(accountId)
                if (refreshed.isNotEmpty() && refreshed.none { it.config.isDefault }) {
                    billingDao.markDefault(accountId, refreshed.first().config.id)
                }
                finalId
            }
        }
    }

    suspend fun setDefaultConfig(accountId: Long, configId: Long): Result<Unit> {
        return runCatching {
            db.withTransaction {
                billingDao.clearDefaultForAccount(accountId)
                billingDao.markDefault(accountId, configId)
            }
        }
    }

    suspend fun deleteConfig(accountId: Long, configId: Long): Result<Unit> {
        return runCatching {
            val list = billingDao.getConfigsWithRulesOnce(accountId)
            if (list.size <= 1) {
                throw IllegalArgumentException("至少需要保留一套计费方案")
            }
            db.withTransaction {
                billingDao.deleteConfig(accountId, configId)
                val remaining = billingDao.getConfigsWithRulesOnce(accountId)
                if (remaining.isNotEmpty() && remaining.none { it.config.isDefault }) {
                    billingDao.markDefault(accountId, remaining.first().config.id)
                }
            }
        }
    }
}

package com.membermanage.app.data.repository

import androidx.room.withTransaction
import com.membermanage.app.data.local.AppDatabase
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.EntrySource
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionEntity
import com.membermanage.app.data.local.entity.TransactionType
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.BillingResult
import com.membermanage.app.domain.billing.PlayBillPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class TransactionRepository(private val db: AppDatabase) {
    private val memberDao = db.memberDao()
    private val txDao = db.transactionDao()
    private val gameTagDao = db.gameTagDao()
    private val json = Json { ignoreUnknownKeys = true }

    fun observeAllTransactions(accountId: Long): Flow<List<TransactionWithMember>> =
        txDao.observeTransactionsWithMember(accountId)

    fun observeMemberTransactions(accountId: Long, memberId: Long): Flow<List<TransactionWithMember>> =
        txDao.observeMemberTransactions(accountId, memberId)

    fun observeDeletedTransactions(accountId: Long): Flow<List<TransactionWithMember>> =
        txDao.observeDeletedTransactionsWithMember(accountId)

    suspend fun recharge(
        accountId: Long,
        memberId: Long,
        amountCents: Long,
        giftCents: Long = 0L,
        note: String = "",
        entrySource: String = EntrySource.MANUAL,
        aiSourceText: String = "",
        occurredAtMillis: Long? = null
    ): Result<Long> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("充值金额必须大于 0"))
        }
        if (giftCents < 0L) {
            return Result.failure(IllegalArgumentException("赠送金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val member = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                insertRechargeLocked(
                    accountId = accountId,
                    member = member,
                    amountCents = amountCents,
                    giftCents = giftCents,
                    note = note,
                    entrySource = entrySource,
                    aiSourceText = aiSourceText,
                    occurredAtMillis = occurredAtMillis
                )
            }
        }
    }

    suspend fun createWalkInAndRecharge(
        accountId: Long,
        name: String,
        amountCents: Long,
        giftCents: Long = 0L,
        note: String = "",
        entrySource: String = EntrySource.MANUAL,
        aiSourceText: String = "",
        occurredAtMillis: Long? = null
    ): Result<Long> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("充值金额必须大于 0"))
        }
        if (giftCents < 0L) {
            return Result.failure(IllegalArgumentException("赠送金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val member = createWalkInMemberLocked(accountId = accountId, name = name)
                insertRechargeLocked(
                    accountId = accountId,
                    member = member,
                    amountCents = amountCents,
                    giftCents = giftCents,
                    note = note,
                    entrySource = entrySource,
                    aiSourceText = aiSourceText,
                    occurredAtMillis = occurredAtMillis
                )
            }
        }
    }

    private suspend fun insertRechargeLocked(
        accountId: Long,
        member: MemberEntity,
        amountCents: Long,
        giftCents: Long,
        note: String,
        entrySource: String,
        aiSourceText: String,
        occurredAtMillis: Long?
    ): Long {
        val now = System.currentTimeMillis()
        val txCreatedAt = occurredAtMillis ?: now
        val newBalance = member.balanceCents + amountCents + giftCents
        memberDao.update(
            member.copy(
                balanceCents = newBalance,
                totalRechargeCents = member.totalRechargeCents + amountCents,
                updatedAt = now
            )
        )
        return txDao.insert(
            TransactionEntity(
                accountId = accountId,
                memberId = member.id,
                type = TransactionType.RECHARGE,
                paymentMode = PaymentMode.BALANCE,
                amountCents = amountCents,
                giftCents = giftCents,
                balanceAfterCents = newBalance,
                note = note.trim(),
                createdAt = txCreatedAt,
                entrySource = entrySource,
                aiSourceText = aiSourceText
            )
        )
    }

    suspend fun recordPlayConsume(
        accountId: Long,
        memberId: Long,
        configName: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String = PaymentMode.BALANCE,
        note: String = "",
        configId: Long? = null,
        selectedAddonNames: List<String> = emptyList(),
        entrySource: String = EntrySource.MANUAL,
        aiSourceText: String = "",
        playSegmentsJson: String = "",
        occurredAtMillis: Long? = null
    ): Result<Long> {
        if (endTimeMillis <= startTimeMillis) {
            return Result.failure(IllegalArgumentException("结束时间必须晚于开始时间"))
        }
        if (finalAmountCents < 0L) {
            return Result.failure(IllegalArgumentException("消费金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val member = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                insertPlayConsumeLocked(
                    accountId = accountId,
                    member = member,
                    configId = configId,
                    configName = configName,
                    selectedAddonNames = selectedAddonNames,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    billingResult = billingResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = paymentMode,
                    note = note,
                    entrySource = entrySource,
                    aiSourceText = aiSourceText,
                    playSegmentsJson = playSegmentsJson,
                    occurredAtMillis = occurredAtMillis
                )
            }
        }
    }

    suspend fun createWalkInAndRecordPlayConsume(
        accountId: Long,
        name: String,
        phone: String = "",
        source: String = "",
        favoriteGame: String = "",
        memberNote: String = "",
        configName: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String = PaymentMode.DIRECT_PAY,
        txNote: String = "",
        configId: Long? = null,
        selectedAddonNames: List<String> = emptyList(),
        entrySource: String = EntrySource.MANUAL,
        aiSourceText: String = "",
        playSegmentsJson: String = "",
        occurredAtMillis: Long? = null
    ): Result<Long> {
        if (endTimeMillis <= startTimeMillis) {
            return Result.failure(IllegalArgumentException("结束时间必须晚于开始时间"))
        }
        if (finalAmountCents < 0L) {
            return Result.failure(IllegalArgumentException("消费金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val insertedMember = createWalkInMemberLocked(
                    accountId = accountId,
                    name = name,
                    phone = phone,
                    source = source,
                    favoriteGame = favoriteGame,
                    memberNote = memberNote
                )
                insertPlayConsumeLocked(
                    accountId = accountId,
                    member = insertedMember,
                    configId = configId,
                    configName = configName,
                    selectedAddonNames = selectedAddonNames,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    billingResult = billingResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = paymentMode,
                    note = txNote,
                    entrySource = entrySource,
                    aiSourceText = aiSourceText,
                    playSegmentsJson = playSegmentsJson,
                    occurredAtMillis = occurredAtMillis
                )
            }
        }
    }

    private suspend fun createWalkInMemberLocked(
        accountId: Long,
        name: String,
        phone: String = "",
        source: String = "",
        favoriteGame: String = "",
        memberNote: String = ""
    ): MemberEntity {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) {
            throw IllegalArgumentException("临时客名称不能为空")
        }
        val trimmedGame = favoriteGame.trim()
        val now = System.currentTimeMillis()
        if (trimmedGame.isNotBlank()) {
            val existingTags = gameTagDao.getGameTagsOnce(accountId)
            if (existingTags.none { it.name.equals(trimmedGame, ignoreCase = true) }) {
                val nextOrder = (existingTags.maxOfOrNull { it.sortOrder } ?: -1) + 1
                gameTagDao.insert(
                    GameTagEntity(
                        accountId = accountId,
                        name = trimmedGame,
                        sortOrder = nextOrder
                    )
                )
            }
        }
        val newMember = MemberEntity(
            accountId = accountId,
            name = trimmedName,
            phone = phone.trim(),
            source = source.trim(),
            customerType = CustomerType.WALK_IN,
            favoriteGame = trimmedGame,
            note = memberNote.trim(),
            balanceCents = 0L,
            totalRechargeCents = 0L,
            totalConsumeCents = 0L,
            totalPlayMinutes = 0,
            isArchived = false,
            createdAt = now,
            updatedAt = now
        )
        val newId = memberDao.insert(newMember)
        return newMember.copy(id = newId)
    }

    private suspend fun insertPlayConsumeLocked(
        accountId: Long,
        member: MemberEntity,
        configId: Long?,
        configName: String,
        selectedAddonNames: List<String>,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        note: String,
        entrySource: String,
        aiSourceText: String,
        playSegmentsJson: String,
        occurredAtMillis: Long?
    ): Long {
        val now = System.currentTimeMillis()
        val txCreatedAt = occurredAtMillis ?: now
        val allocation = PaymentMode.resolveAllocation(
            requestedMode = paymentMode,
            availableBalanceCents = member.balanceCents,
            amountCents = finalAmountCents
        )
        val newBalance = member.balanceCents - allocation.balanceDeductedCents
        memberDao.update(
            member.copy(
                balanceCents = newBalance,
                totalConsumeCents = member.totalConsumeCents + finalAmountCents,
                totalPlayMinutes = member.totalPlayMinutes + billingResult.actualMinutes,
                updatedAt = now
            )
        )
        return txDao.insert(
            TransactionEntity(
                accountId = accountId,
                memberId = member.id,
                type = TransactionType.PLAY_CONSUME,
                paymentMode = allocation.actualPaymentMode,
                amountCents = finalAmountCents,
                directPayCents = allocation.directPayCents,
                balanceAfterCents = newBalance,
                configName = configName,
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                durationMinutes = billingResult.actualMinutes,
                billedMinutes = billingResult.billedMinutes,
                calculatedCents = billingResult.totalCents,
                feeBreakdownJson = json.encodeToString(billingResult.segments),
                note = note.trim(),
                createdAt = txCreatedAt,
                configId = configId,
                selectedAddonNamesJson = PlayBillPolicy.encodeAddonNames(selectedAddonNames),
                entrySource = entrySource,
                aiSourceText = aiSourceText,
                playSegmentsJson = playSegmentsJson
            )
        )
    }

    suspend fun updatePlayConsume(
        accountId: Long,
        txId: Long,
        configId: Long?,
        configName: String,
        selectedAddonNames: List<String>,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        note: String,
        playSegmentsJson: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (endTimeMillis <= startTimeMillis) {
            return Result.failure(IllegalArgumentException("结束时间必须晚于开始时间"))
        }
        if (finalAmountCents < 0L) {
            return Result.failure(IllegalArgumentException("消费金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val oldTx = txDao.getTransaction(accountId, txId)
                    ?: throw IllegalArgumentException("账单记录不存在")
                if (!PlayBillPolicy.canModifyOrExtend(oldTx, nowMillis)) {
                    throw IllegalArgumentException("该账单不在可修改时间窗内（仅支持进行中或结束1小时内）")
                }
                val member = memberDao.getMember(accountId, oldTx.memberId)
                    ?: throw IllegalArgumentException("关联成员不存在")
                updatePlayConsumeLocked(
                    member = member,
                    oldTx = oldTx,
                    configId = configId,
                    configName = configName,
                    selectedAddonNames = selectedAddonNames,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    billingResult = billingResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = paymentMode,
                    note = note,
                    playSegmentsJson = playSegmentsJson.ifBlank { oldTx.playSegmentsJson },
                    nowMillis = nowMillis
                )
            }
        }
    }

    suspend fun extendPlayConsume(
        accountId: Long,
        txId: Long,
        addMinutes: Int,
        config: BillingConfigWithRules,
        finalAmountOverrideCents: Long? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): Result<Unit> {
        if (addMinutes !in 1..1440) {
            return Result.failure(IllegalArgumentException("加时时长需在 1 分钟 ~ 24 小时之间"))
        }
        if (finalAmountOverrideCents != null && finalAmountOverrideCents < 0L) {
            return Result.failure(IllegalArgumentException("实收金额不能为负数"))
        }
        return runCatching {
            db.withTransaction {
                val oldTx = txDao.getTransaction(accountId, txId)
                    ?: throw IllegalArgumentException("账单记录不存在")
                if (!PlayBillPolicy.canModifyOrExtend(oldTx, nowMillis)) {
                    throw IllegalArgumentException("该账单不在可加时时间窗内（仅支持进行中或结束1小时内）")
                }
                val startMillis = oldTx.startTimeMillis
                    ?: throw IllegalArgumentException("原账单缺少开始时间")
                val endMillis = oldTx.endTimeMillis
                    ?: throw IllegalArgumentException("原账单缺少结束时间")
                val member = memberDao.getMember(accountId, oldTx.memberId)
                    ?: throw IllegalArgumentException("关联成员不存在")

                val addonNames = PlayBillPolicy.decodeAddonNames(
                    selectedAddonNamesJson = oldTx.selectedAddonNamesJson,
                    feeBreakdownJson = oldTx.feeBreakdownJson
                )
                val selectedAddons = config.addons.filter { it.name in addonNames }
                val newEndMillis = endMillis + addMinutes * 60_000L
                val newResult = BillingCalculator.calculate(
                    startMillis = startMillis,
                    endMillis = newEndMillis,
                    config = config.config,
                    rules = config.rules,
                    selectedAddons = selectedAddons
                )
                val finalAmountCents = finalAmountOverrideCents
                    ?: PlayBillPolicy.calculateExtendedAmountCents(
                        oldCalculatedCents = oldTx.calculatedCents,
                        oldAmountCents = oldTx.amountCents,
                        newCalculatedCents = newResult.totalCents
                    )

                updatePlayConsumeLocked(
                    member = member,
                    oldTx = oldTx,
                    configId = config.config.id,
                    configName = config.config.name,
                    selectedAddonNames = selectedAddons.map { it.name },
                    startTimeMillis = startMillis,
                    endTimeMillis = newEndMillis,
                    billingResult = newResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = oldTx.paymentMode,
                    note = oldTx.note,
                    playSegmentsJson = oldTx.playSegmentsJson,
                    nowMillis = nowMillis
                )
            }
        }
    }

    private suspend fun updatePlayConsumeLocked(
        member: MemberEntity,
        oldTx: TransactionEntity,
        configId: Long?,
        configName: String,
        selectedAddonNames: List<String>,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String,
        note: String,
        playSegmentsJson: String,
        nowMillis: Long
    ) {
        val revertedBalance = member.balanceCents + PaymentMode.balanceDeductedCents(
            paymentMode = oldTx.paymentMode,
            amountCents = oldTx.amountCents,
            directPayCents = oldTx.directPayCents
        )
        val allocation = PaymentMode.resolveAllocation(
            requestedMode = paymentMode,
            availableBalanceCents = revertedBalance,
            amountCents = finalAmountCents
        )
        val newBalance = revertedBalance - allocation.balanceDeductedCents
        val newTotalConsume = (member.totalConsumeCents - oldTx.amountCents).coerceAtLeast(0L) + finalAmountCents
        val newTotalPlayMinutes = (member.totalPlayMinutes - oldTx.durationMinutes).coerceAtLeast(0) + billingResult.actualMinutes
        val newBalanceAfter = PlayBillPolicy.calculateAdjustedBalanceAfter(
            oldTxBalanceAfterCents = oldTx.balanceAfterCents,
            memberBalanceCents = member.balanceCents,
            newMemberBalanceCents = newBalance
        )

        memberDao.update(
            member.copy(
                balanceCents = newBalance,
                totalConsumeCents = newTotalConsume,
                totalPlayMinutes = newTotalPlayMinutes,
                updatedAt = nowMillis
            )
        )
        txDao.update(
            oldTx.copy(
                paymentMode = allocation.actualPaymentMode,
                amountCents = finalAmountCents,
                directPayCents = allocation.directPayCents,
                balanceAfterCents = newBalanceAfter,
                configId = configId,
                configName = configName,
                selectedAddonNamesJson = PlayBillPolicy.encodeAddonNames(selectedAddonNames),
                startTimeMillis = startTimeMillis,
                endTimeMillis = endTimeMillis,
                durationMinutes = billingResult.actualMinutes,
                billedMinutes = billingResult.billedMinutes,
                calculatedCents = billingResult.totalCents,
                feeBreakdownJson = json.encodeToString(billingResult.segments),
                note = note.trim(),
                playSegmentsJson = playSegmentsJson,
                updatedAt = nowMillis
            )
        )
    }

    suspend fun recordManualConsume(
        accountId: Long,
        memberId: Long,
        amountCents: Long,
        paymentMode: String = PaymentMode.BALANCE,
        note: String = "",
        entrySource: String = EntrySource.MANUAL,
        aiSourceText: String = "",
        occurredAtMillis: Long? = null
    ): Result<Long> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("消费金额必须大于 0"))
        }
        return runCatching {
            db.withTransaction {
                val member = memberDao.getMember(accountId, memberId)
                    ?: throw IllegalArgumentException("成员不存在")
                insertManualConsumeLocked(
                    accountId = accountId,
                    member = member,
                    amountCents = amountCents,
                    paymentMode = paymentMode,
                    note = note,
                    entrySource = entrySource,
                    aiSourceText = aiSourceText,
                    occurredAtMillis = occurredAtMillis
                )
            }
        }
    }

    suspend fun createWalkInAndManualConsume(
        accountId: Long,
        name: String,
        amountCents: Long,
        paymentMode: String = PaymentMode.DIRECT_PAY,
        note: String = "",
        entrySource: String = EntrySource.MANUAL,
        aiSourceText: String = "",
        occurredAtMillis: Long? = null
    ): Result<Long> {
        if (amountCents <= 0L) {
            return Result.failure(IllegalArgumentException("消费金额必须大于 0"))
        }
        return runCatching {
            db.withTransaction {
                val member = createWalkInMemberLocked(accountId = accountId, name = name)
                insertManualConsumeLocked(
                    accountId = accountId,
                    member = member,
                    amountCents = amountCents,
                    paymentMode = paymentMode,
                    note = note,
                    entrySource = entrySource,
                    aiSourceText = aiSourceText,
                    occurredAtMillis = occurredAtMillis
                )
            }
        }
    }

    private suspend fun insertManualConsumeLocked(
        accountId: Long,
        member: MemberEntity,
        amountCents: Long,
        paymentMode: String,
        note: String,
        entrySource: String,
        aiSourceText: String,
        occurredAtMillis: Long?
    ): Long {
        val now = System.currentTimeMillis()
        val txCreatedAt = occurredAtMillis ?: now
        val allocation = PaymentMode.resolveAllocation(
            requestedMode = paymentMode,
            availableBalanceCents = member.balanceCents,
            amountCents = amountCents
        )
        val newBalance = member.balanceCents - allocation.balanceDeductedCents
        memberDao.update(
            member.copy(
                balanceCents = newBalance,
                totalConsumeCents = member.totalConsumeCents + amountCents,
                updatedAt = now
            )
        )
        return txDao.insert(
            TransactionEntity(
                accountId = accountId,
                memberId = member.id,
                type = TransactionType.MANUAL_CONSUME,
                paymentMode = allocation.actualPaymentMode,
                amountCents = amountCents,
                directPayCents = allocation.directPayCents,
                balanceAfterCents = newBalance,
                calculatedCents = amountCents,
                note = note.trim(),
                createdAt = txCreatedAt,
                entrySource = entrySource,
                aiSourceText = aiSourceText
            )
        )
    }

    suspend fun voidTransaction(accountId: Long, txId: Long): Result<Unit> {
        return runCatching {
            db.withTransaction {
                val tx = txDao.getTransaction(accountId, txId)
                    ?: throw IllegalArgumentException("流水记录不存在")
                if (tx.isVoided) {
                    throw IllegalArgumentException("该记录已撤销")
                }
                val member = memberDao.getMember(accountId, tx.memberId)
                    ?: throw IllegalArgumentException("关联成员不存在")

                val now = System.currentTimeMillis()
                val updatedMember = when (tx.type) {
                    TransactionType.RECHARGE -> member.copy(
                        balanceCents = member.balanceCents - tx.amountCents - tx.giftCents,
                        totalRechargeCents = (member.totalRechargeCents - tx.amountCents).coerceAtLeast(0L),
                        updatedAt = now
                    )

                    TransactionType.PLAY_CONSUME, TransactionType.MANUAL_CONSUME -> {
                        val restoredBalance = member.balanceCents + PaymentMode.balanceDeductedCents(
                            paymentMode = tx.paymentMode,
                            amountCents = tx.amountCents,
                            directPayCents = tx.directPayCents
                        )
                        member.copy(
                            balanceCents = restoredBalance,
                            totalConsumeCents = (member.totalConsumeCents - tx.amountCents).coerceAtLeast(0L),
                            totalPlayMinutes = (member.totalPlayMinutes - tx.durationMinutes).coerceAtLeast(0),
                            updatedAt = now
                        )
                    }

                    else -> throw IllegalArgumentException("未知交易类型")
                }
                memberDao.update(updatedMember)
                txDao.markVoided(accountId, txId)
            }
        }
    }

    suspend fun deleteVoidedTransaction(accountId: Long, txId: Long): Result<Unit> {
        return runCatching {
            db.withTransaction {
                val tx = txDao.getTransaction(accountId, txId)
                    ?: throw IllegalArgumentException("流水记录不存在")
                if (!tx.isVoided) {
                    throw IllegalArgumentException("仅支持删除已撤销的账单")
                }
                if (tx.isDeleted) {
                    throw IllegalArgumentException("该记录已在已删除账单中")
                }
                txDao.markDeleted(accountId, txId, System.currentTimeMillis())
            }
        }
    }
}

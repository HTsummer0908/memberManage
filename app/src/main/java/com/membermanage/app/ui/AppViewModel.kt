package com.membermanage.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.membermanage.app.AppContainer
import com.membermanage.app.data.backup.BackupPreviewInfo
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.BillingConfigWithRules
import com.membermanage.app.data.local.entity.CustomerSourceEntity
import com.membermanage.app.data.local.entity.CustomerType
import com.membermanage.app.data.local.entity.GameTagEntity
import com.membermanage.app.data.local.entity.MemberEntity
import com.membermanage.app.data.local.entity.PaymentMode
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.data.repository.AddonDraft
import com.membermanage.app.data.repository.RuleDraft
import com.membermanage.app.domain.billing.BillingResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AuthViewModel(private val container: AppContainer) : ViewModel() {
    val currentAccountId: StateFlow<Long?> = container.accountRepository.currentAccountId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allAccounts: StateFlow<List<AccountEntity>> = container.accountRepository.observeAllAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage

    fun clearMessage() {
        _authMessage.value = null
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            val result = container.accountRepository.login(username, password)
            result.onFailure { _authMessage.value = it.message ?: "登录失败" }
        }
    }

    fun register(username: String, password: String, displayName: String) {
        viewModelScope.launch {
            val result = container.accountRepository.register(username, password, displayName)
            result.onFailure { _authMessage.value = it.message ?: "注册失败" }
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WorkspaceViewModel(private val container: AppContainer) : ViewModel() {

    val currentAccountId: StateFlow<Long?> = container.accountRepository.currentAccountId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val currentAccount: StateFlow<AccountEntity?> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(null) else container.accountRepository.observeAccount(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val members: StateFlow<List<MemberEntity>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.memberRepository.observeMembers(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val customerSources: StateFlow<List<CustomerSourceEntity>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.customerSourceRepository.observeSources(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val gameTags: StateFlow<List<GameTagEntity>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.gameTagRepository.observeGameTags(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val billingConfigs: StateFlow<List<BillingConfigWithRules>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.billingRepository.observeConfigs(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val transactions: StateFlow<List<TransactionWithMember>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.transactionRepository.observeAllTransactions(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedTutorialAccountIds: StateFlow<Set<Long>> =
        container.sessionPreferences.completedTutorialAccountIds
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _tutorialStep = MutableStateFlow<Int?>(null)
    val tutorialStep: StateFlow<Int?> = _tutorialStep

    private val _tutorialMemberId = MutableStateFlow<Long?>(null)
    val tutorialMemberId: StateFlow<Long?> = _tutorialMemberId

    init {
        viewModelScope.launch {
            val pending = container.sessionPreferences.pendingTutorialCleanup.firstOrNull()
            if (pending != null && _tutorialStep.value == null) {
                container.memberRepository.deleteMember(pending.first, pending.second)
                container.sessionPreferences.setPendingTutorialMember(null, null)
            }
        }
    }

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents = _toastEvents.asSharedFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting

    private fun requireAccountId(): Long? {
        val id = currentAccountId.value
        if (id == null) {
            _toastEvents.tryEmit("请先登录账号")
        }
        return id
    }

    fun addMember(
        name: String,
        phone: String,
        note: String,
        initialBalanceCents: Long,
        source: String = "",
        customerType: String = CustomerType.MEMBER,
        favoriteGame: String = "",
        onSuccess: (Long) -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.memberRepository.addMember(
                accountId = accountId,
                name = name,
                phone = phone,
                note = note,
                initialBalanceCents = initialBalanceCents,
                source = source,
                customerType = customerType,
                favoriteGame = favoriteGame
            )
                .onSuccess { newId ->
                    _toastEvents.emit("已添加「${name.trim()}」")
                    onSuccess(newId)
                }
                .onFailure { _toastEvents.emit(it.message ?: "添加失败") }
        }
    }

    fun updateMemberInfo(
        memberId: Long,
        name: String,
        phone: String,
        note: String,
        source: String = "",
        favoriteGame: String = "",
        customerType: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.memberRepository.updateMemberInfo(
                accountId = accountId,
                memberId = memberId,
                name = name,
                phone = phone,
                note = note,
                source = source,
                favoriteGame = favoriteGame,
                customerType = customerType
            )
                .onSuccess {
                    _toastEvents.emit("已更新客户信息")
                    onSuccess()
                }
                .onFailure { _toastEvents.emit(it.message ?: "更新失败") }
        }
    }

    fun promoteToMember(memberId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.memberRepository.promoteToMember(accountId, memberId)
                .onSuccess { _toastEvents.emit("已转为正式会员") }
                .onFailure { _toastEvents.emit(it.message ?: "操作失败") }
        }
    }

    fun addCustomerSource(name: String) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.customerSourceRepository.addSource(accountId, name)
                .onSuccess { _toastEvents.emit("已添加来源「${name.trim()}」") }
                .onFailure { _toastEvents.emit(it.message ?: "添加失败") }
        }
    }

    fun renameCustomerSource(sourceId: Long, newName: String) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.customerSourceRepository.renameSource(accountId, sourceId, newName)
                .onSuccess { _toastEvents.emit("已更新来源") }
                .onFailure { _toastEvents.emit(it.message ?: "修改失败") }
        }
    }

    fun deleteCustomerSource(sourceId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.customerSourceRepository.deleteSource(accountId, sourceId)
                .onSuccess { _toastEvents.emit("已删除来源") }
                .onFailure { _toastEvents.emit(it.message ?: "删除失败") }
        }
    }

    fun addGameTag(name: String) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.gameTagRepository.addGameTag(accountId, name)
                .onSuccess { _toastEvents.emit("已添加游戏「${name.trim()}」") }
                .onFailure { _toastEvents.emit(it.message ?: "添加失败") }
        }
    }

    fun renameGameTag(tagId: Long, newName: String) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.gameTagRepository.renameGameTag(accountId, tagId, newName)
                .onSuccess { _toastEvents.emit("已更新游戏标签") }
                .onFailure { _toastEvents.emit(it.message ?: "修改失败") }
        }
    }

    fun deleteGameTag(tagId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.gameTagRepository.deleteGameTag(accountId, tagId)
                .onSuccess { _toastEvents.emit("已删除游戏标签") }
                .onFailure { _toastEvents.emit(it.message ?: "删除失败") }
        }
    }

    fun setMemberArchived(memberId: Long, archived: Boolean) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.memberRepository.setArchived(accountId, memberId, archived)
                .onSuccess { _toastEvents.emit(if (archived) "已归档" else "已恢复") }
                .onFailure { _toastEvents.emit(it.message ?: "操作失败") }
        }
    }

    fun recharge(
        memberId: Long,
        amountCents: Long,
        giftCents: Long,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                container.transactionRepository.recharge(accountId, memberId, amountCents, giftCents, note)
                    .onSuccess {
                        _toastEvents.emit("充值成功")
                        onSuccess()
                    }
                    .onFailure { _toastEvents.emit(it.message ?: "充值失败") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun recordPlayConsume(
        memberId: Long,
        configName: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String = PaymentMode.BALANCE,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                container.transactionRepository.recordPlayConsume(
                    accountId = accountId,
                    memberId = memberId,
                    configName = configName,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    billingResult = billingResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = paymentMode,
                    note = note
                )
                    .onSuccess {
                        _toastEvents.emit("游玩计费已记账")
                        onSuccess()
                    }
                    .onFailure { _toastEvents.emit(it.message ?: "记账失败") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun createWalkInAndRecordPlayConsume(
        name: String,
        phone: String,
        source: String,
        favoriteGame: String,
        memberNote: String,
        configName: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        billingResult: BillingResult,
        finalAmountCents: Long,
        paymentMode: String = PaymentMode.DIRECT_PAY,
        txNote: String,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                container.transactionRepository.createWalkInAndRecordPlayConsume(
                    accountId = accountId,
                    name = name,
                    phone = phone,
                    source = source,
                    favoriteGame = favoriteGame,
                    memberNote = memberNote,
                    configName = configName,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    billingResult = billingResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = paymentMode,
                    txNote = txNote
                )
                    .onSuccess {
                        _toastEvents.emit("临时客游玩已记账")
                        onSuccess()
                    }
                    .onFailure { _toastEvents.emit(it.message ?: "记账失败") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun recordManualConsume(
        memberId: Long,
        amountCents: Long,
        paymentMode: String = PaymentMode.BALANCE,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                container.transactionRepository.recordManualConsume(
                    accountId = accountId,
                    memberId = memberId,
                    amountCents = amountCents,
                    paymentMode = paymentMode,
                    note = note
                )
                    .onSuccess {
                        _toastEvents.emit("消费已记账")
                        onSuccess()
                    }
                    .onFailure { _toastEvents.emit(it.message ?: "记账失败") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun voidTransaction(txId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.transactionRepository.voidTransaction(accountId, txId)
                .onSuccess { _toastEvents.emit("已撤销该笔记录并同步更新统计") }
                .onFailure { _toastEvents.emit(it.message ?: "撤销失败") }
        }
    }

    fun saveBillingConfig(
        configId: Long?,
        name: String,
        defaultHourlyPriceCents: Long,
        billingUnitMinutes: Int,
        isDefault: Boolean,
        rules: List<RuleDraft>,
        addons: List<AddonDraft> = emptyList(),
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.billingRepository.saveConfig(
                accountId = accountId,
                configId = configId,
                name = name,
                defaultHourlyPriceCents = defaultHourlyPriceCents,
                billingUnitMinutes = billingUnitMinutes,
                isDefault = isDefault,
                rules = rules,
                addons = addons
            )
                .onSuccess {
                    _toastEvents.emit("计费方案已保存")
                    onSuccess()
                }
                .onFailure { _toastEvents.emit(it.message ?: "保存失败") }
        }
    }

    fun setDefaultBillingConfig(configId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.billingRepository.setDefaultConfig(accountId, configId)
                .onSuccess { _toastEvents.emit("已设为默认计费方案") }
                .onFailure { _toastEvents.emit(it.message ?: "设置失败") }
        }
    }

    fun deleteBillingConfig(configId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.billingRepository.deleteConfig(accountId, configId)
                .onSuccess { _toastEvents.emit("计费方案已删除") }
                .onFailure { _toastEvents.emit(it.message ?: "删除失败") }
        }
    }

    fun updateDisplayName(newDisplayName: String, onSuccess: () -> Unit = {}) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.accountRepository.updateDisplayName(accountId, newDisplayName)
                .onSuccess {
                    _toastEvents.emit("账本名称已更新")
                    onSuccess()
                }
                .onFailure { _toastEvents.emit(it.message ?: "更新失败") }
        }
    }

    fun changePassword(oldPassword: String, newPassword: String, onSuccess: () -> Unit = {}) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.accountRepository.changePassword(accountId, oldPassword, newPassword)
                .onSuccess {
                    _toastEvents.emit("密码修改成功")
                    onSuccess()
                }
                .onFailure { _toastEvents.emit(it.message ?: "修改失败") }
        }
    }

    fun logout() {
        viewModelScope.launch {
            container.accountRepository.logout()
        }
    }

    suspend fun exportBackupJson(): Result<String> {
        val accountId = currentAccountId.value
            ?: return Result.failure(IllegalStateException("请先登录账号"))
        return container.backupManager.exportAccountJson(accountId)
    }

    fun inspectBackupSummary(rawJson: String): Result<BackupPreviewInfo> {
        return container.backupManager.inspectBackupSummary(rawJson)
    }

    fun importBackupJson(rawJson: String) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.backupManager.importAccountJson(accountId, rawJson)
                .onSuccess { msg -> _toastEvents.emit(msg) }
                .onFailure { _toastEvents.emit("导入失败：${it.message ?: "格式无效"}") }
        }
    }

    fun notifyUser(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun startTutorial() {
        val accountId = currentAccountId.value ?: return
        if (_tutorialStep.value != null) return
        viewModelScope.launch {
            val existingPending = _tutorialMemberId.value
            if (existingPending != null) {
                container.memberRepository.deleteMember(accountId, existingPending)
            }
            val res = container.memberRepository.addMember(
                accountId = accountId,
                name = "体验客·小明",
                phone = "",
                note = "教程演示（完成后自动删除）",
                initialBalanceCents = 10000L,
                source = "闲鱼",
                customerType = CustomerType.MEMBER,
                favoriteGame = "桌游"
            )
            res.onSuccess { memberId ->
                _tutorialMemberId.value = memberId
                _tutorialStep.value = 0
                container.sessionPreferences.setPendingTutorialMember(accountId, memberId)
            }.onFailure {
                _toastEvents.emit("启动教程失败")
            }
        }
    }

    fun advanceTutorialTo(step: Int) {
        if (_tutorialStep.value != null) {
            _tutorialStep.value = step
        }
    }

    fun completeOrSkipTutorial(skipped: Boolean) {
        val accountId = currentAccountId.value
        val demoMemberId = _tutorialMemberId.value
        _tutorialStep.value = null
        _tutorialMemberId.value = null
        if (accountId == null) return
        viewModelScope.launch {
            if (demoMemberId != null) {
                container.memberRepository.deleteMember(accountId, demoMemberId)
            }
            container.sessionPreferences.setPendingTutorialMember(null, null)
            container.sessionPreferences.markTutorialCompleted(accountId)
            _toastEvents.emit(if (skipped) "已跳过教程，演示数据已清理" else "教程完成，演示数据已自动清理")
        }
    }
}

class AppViewModelFactory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return when {
            modelClass.isAssignableFrom(AuthViewModel::class.java) -> AuthViewModel(container) as T
            modelClass.isAssignableFrom(WorkspaceViewModel::class.java) -> WorkspaceViewModel(container) as T
            else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}

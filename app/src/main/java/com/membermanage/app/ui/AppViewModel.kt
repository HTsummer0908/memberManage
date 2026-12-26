package com.membermanage.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.membermanage.app.AppContainer
import com.membermanage.app.data.backup.AccountBackupPayload
import com.membermanage.app.data.backup.AutoBackupEntry
import com.membermanage.app.data.backup.BackupPreviewInfo
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.local.entity.EntrySource
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.billing.PlaySegmentInput
import com.membermanage.app.domain.billing.PlaySegmentRecord
import com.membermanage.app.domain.billing.QuickDurationPresets
import com.membermanage.app.domain.update.AppUpdateInfo
import com.membermanage.app.domain.update.UpdateDownloadState
import com.membermanage.app.domain.update.UpdatePreferencesState
import com.membermanage.app.ui.ai.AiBillDraft
import com.membermanage.app.ui.ai.AiChatMessage
import com.membermanage.app.ui.ai.AiDraftCalculator
import com.membermanage.app.ui.ai.AiDraftKind
import com.membermanage.app.ui.ai.AiDraftStatus
import com.membermanage.app.ui.ai.AiDraftValidator
import com.membermanage.app.ui.ai.AiMessageRole
import com.membermanage.app.ui.ai.AiMissingField
import com.membermanage.app.ui.ai.AiMockEngine
import com.membermanage.app.ui.ai.AiProviderConfig
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID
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
import com.membermanage.app.domain.onboarding.InitialAccountConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AuthStartupState {
    data object Loading : AuthStartupState
    data object Welcome : AuthStartupState
    data object Auth : AuthStartupState
    data class SignedIn(val accountId: Long) : AuthStartupState
}

class AuthViewModel(private val container: AppContainer) : ViewModel() {
    val currentAccountId: StateFlow<Long?> = container.accountRepository.currentAccountId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allAccounts: StateFlow<List<AccountEntity>> = container.accountRepository.observeAllAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val startupState: StateFlow<AuthStartupState> = combine(
        container.accountRepository.currentAccountId,
        container.accountRepository.observeAllAccounts(),
        container.sessionPreferences.hasSeenWelcome
    ) { accountId, accounts, hasSeenWelcome ->
        when {
            accountId != null -> AuthStartupState.SignedIn(accountId)
            accounts.isEmpty() && !hasSeenWelcome -> AuthStartupState.Welcome
            else -> AuthStartupState.Auth
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuthStartupState.Loading)

    private val _pendingOnboardingAccount = MutableStateFlow<AccountEntity?>(null)
    val pendingOnboardingAccount: StateFlow<AccountEntity?> = _pendingOnboardingAccount

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage

    fun clearMessage() {
        _authMessage.value = null
    }

    fun dismissWelcomeToAuth() {
        viewModelScope.launch {
            container.sessionPreferences.markWelcomeSeen()
        }
    }

    fun completeOnboardingAccount(
        username: String,
        password: String,
        displayName: String,
        passwordHint: String,
        initialConfig: InitialAccountConfig,
        onSuccess: (AccountEntity) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            container.accountRepository.register(
                username = username,
                password = password,
                displayName = displayName,
                passwordHint = passwordHint,
                initialConfig = initialConfig,
                activateSession = false
            ).onSuccess { account ->
                _pendingOnboardingAccount.value = account
                container.sessionPreferences.markWelcomeSeen()
                onSuccess(account)
            }.onFailure { err ->
                onError(err.message ?: "创建账号失败")
            }
        }
    }

    fun enterWorkspaceFromOnboarding(accountId: Long, startTutorial: Boolean) {
        viewModelScope.launch {
            if (!startTutorial) {
                container.sessionPreferences.markTutorialCompleted(accountId)
            }
            container.accountRepository.activateAccountSession(accountId)
            _pendingOnboardingAccount.value = null
        }
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            val result = container.accountRepository.login(username, password)
            result.onSuccess {
                container.sessionPreferences.markWelcomeSeen()
            }.onFailure { _authMessage.value = it.message ?: "登录失败" }
        }
    }

    fun register(
        username: String,
        password: String,
        displayName: String,
        passwordHint: String = ""
    ) {
        viewModelScope.launch {
            val result = container.accountRepository.register(username, password, displayName, passwordHint)
            result.onSuccess {
                container.sessionPreferences.markWelcomeSeen()
            }.onFailure { _authMessage.value = it.message ?: "注册失败" }
        }
    }

    fun inspectBackupSummary(rawJson: String): Result<BackupPreviewInfo> {
        return container.backupManager.inspectBackupSummary(rawJson)
    }

    fun importBackupAsNewAccount(
        rawJson: String,
        username: String,
        password: String,
        displayName: String,
        passwordHint: String = "",
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            container.backupManager.importBackupAsNewAccount(
                rawJson = rawJson,
                username = username,
                password = password,
                displayName = displayName,
                passwordHint = passwordHint
            ).onSuccess { (account, msg) ->
                container.sessionPreferences.markWelcomeSeen()
                container.sessionPreferences.markTutorialCompleted(account.id)
                container.accountRepository.activateAccountSession(account.id)
                onSuccess(msg)
            }.onFailure { err ->
                onError(err.message ?: "导入失败")
            }
        }
    }

    fun importBackupIntoExistingAccount(
        accountId: Long,
        password: String,
        rawJson: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        viewModelScope.launch {
            container.accountRepository.verifyPasswordForAccount(accountId, password)
                .onFailure { err ->
                    onError(err.message ?: "密码校验失败")
                }
                .onSuccess { account ->
                    container.backupManager.importAccountJson(account.id, rawJson)
                        .onSuccess { msg ->
                            container.sessionPreferences.markWelcomeSeen()
                            container.accountRepository.activateAccountSession(account.id)
                            onSuccess(msg)
                        }
                        .onFailure { err ->
                            onError("导入失败：${err.message ?: "格式无效"}")
                        }
                }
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

    val deletedTransactions: StateFlow<List<TransactionWithMember>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.transactionRepository.observeDeletedTransactions(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val quickDurations: StateFlow<List<Int>> = currentAccount
        .map { acc ->
            if (acc == null) QuickDurationPresets.DEFAULT_MINUTES
            else QuickDurationPresets.parseCsv(acc.quickDurationsCsv)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), QuickDurationPresets.DEFAULT_MINUTES)

    val lastAutoBackupDate: StateFlow<String> = container.sessionPreferences.lastAutoBackupDate
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val aiProviderConfig: StateFlow<AiProviderConfig> = container.sessionPreferences.aiProviderConfig
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiProviderConfig())

    val aiMessages: StateFlow<List<AiChatMessage>> = currentAccountId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.aiAssistantRepository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isAiThinking = MutableStateFlow(false)
    val isAiThinking: StateFlow<Boolean> = _isAiThinking

    private val aiSegmentJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _autoBackups = MutableStateFlow<List<AutoBackupEntry>>(emptyList())
    val autoBackups: StateFlow<List<AutoBackupEntry>> = _autoBackups

    val completedTutorialAccountIds: StateFlow<Set<Long>> =
        container.sessionPreferences.completedTutorialAccountIds
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val currentVersionName: String
        get() = container.appUpdateManager.currentVersionName

    val updatePreferences: StateFlow<UpdatePreferencesState> =
        container.sessionPreferences.updatePreferences
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UpdatePreferencesState())

    private val _availableUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val availableUpdate: StateFlow<AppUpdateInfo?> = _availableUpdate

    val hasPendingUpdateBadge: StateFlow<Boolean> =
        combine(_availableUpdate, updatePreferences) { update, prefs ->
            update != null &&
                update.hasNewVersion &&
                !update.versionName.equals(prefs.ignoredVersion, ignoreCase = true)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _lastCheckedUpdate = MutableStateFlow<AppUpdateInfo?>(null)
    val lastCheckedUpdate: StateFlow<AppUpdateInfo?> = _lastCheckedUpdate

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate

    private val _updateCheckError = MutableStateFlow<String?>(null)
    val updateCheckError: StateFlow<String?> = _updateCheckError

    private val _downloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val downloadState: StateFlow<UpdateDownloadState> = _downloadState

    private var downloadJob: Job? = null
    private var silentCheckRanInProcess = false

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

    private val _pendingEntryNotice = MutableStateFlow<String?>(null)
    val pendingEntryNotice: StateFlow<String?> = _pendingEntryNotice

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
        configId: Long? = null,
        selectedAddonNames: List<String> = emptyList(),
        playSegmentsJson: String = "",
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
                    note = note,
                    configId = configId,
                    selectedAddonNames = selectedAddonNames,
                    playSegmentsJson = playSegmentsJson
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
        configId: Long? = null,
        selectedAddonNames: List<String> = emptyList(),
        playSegmentsJson: String = "",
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
                    txNote = txNote,
                    configId = configId,
                    selectedAddonNames = selectedAddonNames,
                    playSegmentsJson = playSegmentsJson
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

    fun updatePlayConsume(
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
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                container.transactionRepository.updatePlayConsume(
                    accountId = accountId,
                    txId = txId,
                    configId = configId,
                    configName = configName,
                    selectedAddonNames = selectedAddonNames,
                    startTimeMillis = startTimeMillis,
                    endTimeMillis = endTimeMillis,
                    billingResult = billingResult,
                    finalAmountCents = finalAmountCents,
                    paymentMode = paymentMode,
                    note = note,
                    playSegmentsJson = playSegmentsJson
                )
                    .onSuccess {
                        _toastEvents.emit("账单已修改并同步更新余额")
                        onSuccess()
                    }
                    .onFailure { _toastEvents.emit(it.message ?: "修改账单失败") }
            } finally {
                _isSubmitting.value = false
            }
        }
    }

    fun extendPlayConsume(
        txId: Long,
        addMinutes: Int,
        config: BillingConfigWithRules,
        finalAmountOverrideCents: Long? = null,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            try {
                container.transactionRepository.extendPlayConsume(
                    accountId = accountId,
                    txId = txId,
                    addMinutes = addMinutes,
                    config = config,
                    finalAmountOverrideCents = finalAmountOverrideCents
                )
                    .onSuccess {
                        _toastEvents.emit("已加时并同步更新账单")
                        onSuccess()
                    }
                    .onFailure { _toastEvents.emit(it.message ?: "加时失败") }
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

    fun deleteVoidedTransaction(txId: Long) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.transactionRepository.deleteVoidedTransaction(accountId, txId)
                .onSuccess { _toastEvents.emit("已删除，仅可在「配置 → 已删除账单」中回看") }
                .onFailure { _toastEvents.emit(it.message ?: "删除失败") }
        }
    }

    fun addQuickDuration(minutes: Int) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            QuickDurationPresets.addPreset(quickDurations.value, minutes)
                .fold(
                    onSuccess = { updated ->
                        container.accountRepository.updateQuickDurations(accountId, updated)
                            .onSuccess {
                                _toastEvents.emit("已添加快捷时长「${QuickDurationPresets.formatLabel(minutes)}」")
                            }
                            .onFailure { _toastEvents.emit(it.message ?: "保存失败") }
                    },
                    onFailure = { _toastEvents.emit(it.message ?: "添加失败") }
                )
        }
    }

    fun removeQuickDuration(minutes: Int) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            QuickDurationPresets.removePreset(quickDurations.value, minutes)
                .fold(
                    onSuccess = { updated ->
                        container.accountRepository.updateQuickDurations(accountId, updated)
                            .onSuccess {
                                _toastEvents.emit("已移除「${QuickDurationPresets.formatLabel(minutes)}」")
                            }
                            .onFailure { _toastEvents.emit(it.message ?: "保存失败") }
                    },
                    onFailure = { _toastEvents.emit(it.message ?: "移除失败") }
                )
        }
    }

    fun resetQuickDurations() {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.accountRepository.updateQuickDurations(accountId, QuickDurationPresets.DEFAULT_MINUTES)
                .onSuccess { _toastEvents.emit("已恢复默认快捷时长选项") }
                .onFailure { _toastEvents.emit(it.message ?: "恢复失败") }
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

    fun updatePasswordAndHint(
        oldPassword: String,
        newPassword: String,
        passwordHint: String,
        onSuccess: () -> Unit = {}
    ) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.accountRepository.updatePasswordAndHint(accountId, oldPassword, newPassword, passwordHint)
                .onSuccess { hasPwd ->
                    _toastEvents.emit(if (hasPwd) "密码设置已更新" else "已清除密码，后续可免密登录")
                    onSuccess()
                }
                .onFailure { _toastEvents.emit(it.message ?: "修改失败") }
        }
    }

    fun updatePasswordHint(passwordHint: String, onSuccess: () -> Unit = {}) {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.accountRepository.updatePasswordHint(accountId, passwordHint)
                .onSuccess {
                    _toastEvents.emit(if (passwordHint.trim().isEmpty()) "密码提示已清空" else "密码提示已更新")
                    onSuccess()
                }
                .onFailure { _toastEvents.emit(it.message ?: "更新失败") }
        }
    }

    fun postEntryNotice(message: String) {
        _pendingEntryNotice.value = message
    }

    fun consumeEntryNotice(): String? {
        val msg = _pendingEntryNotice.value
        _pendingEntryNotice.value = null
        return msg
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

    fun maybeRunDailyAutoBackup() {
        viewModelScope.launch {
            container.autoBackupManager.runDailyBackupIfNeeded()
            _autoBackups.value = container.autoBackupManager.listBackups()
        }
    }

    fun refreshAutoBackups() {
        viewModelScope.launch {
            _autoBackups.value = container.autoBackupManager.listBackups()
        }
    }

    fun encodeAutoBackupSingleAccountJson(payload: AccountBackupPayload): String {
        return container.autoBackupManager.encodeSingleAccountJson(payload)
    }

    fun inspectBackupPayloadSummary(payload: AccountBackupPayload): BackupPreviewInfo {
        return container.backupManager.inspectPayloadSummary(payload)
    }

    fun restoreAutoBackupAccount(payload: AccountBackupPayload) {
        val raw = container.autoBackupManager.encodeSingleAccountJson(payload)
        importBackupJson(raw)
    }

    fun notifyUser(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun saveAiProviderConfig(config: AiProviderConfig) {
        viewModelScope.launch {
            container.sessionPreferences.saveAiProviderConfig(config)
            _toastEvents.emit("已保存 ${config.preset.displayName} 配置")
        }
    }

    suspend fun testAiProviderConnection(config: AiProviderConfig): Result<String> {
        return container.aiLlmClient.testConnection(config)
    }

    fun clearAiChatHistory() {
        val accountId = requireAccountId() ?: return
        viewModelScope.launch {
            container.aiAssistantRepository.clearHistory(accountId)
            _toastEvents.emit("已开启新对话")
        }
    }

    fun sendAiMessage(rawText: String) {
        val accountId = requireAccountId() ?: return
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || _isAiThinking.value) return

        viewModelScope.launch {
            val userMsg = AiChatMessage(
                id = UUID.randomUUID().toString(),
                role = AiMessageRole.USER,
                text = trimmed
            )
            val historySnapshot = aiMessages.value
            container.aiAssistantRepository.appendMessage(accountId, userMsg)

            _isAiThinking.value = true
            try {
                val cfg = aiProviderConfig.value
                val currentMembers = members.value
                val currentConfigs = billingConfigs.value
                val currentTxs = transactions.value
                val latestPendingIncompleteMsg = historySnapshot.lastOrNull { msg ->
                    msg.role == AiMessageRole.ASSISTANT &&
                        msg.drafts.any { it.status == AiDraftStatus.PENDING_VERIFY && it.hasMissingFields }
                }
                val pendingIncompleteDrafts = latestPendingIncompleteMsg?.drafts
                    ?.filter { it.status == AiDraftStatus.PENDING_VERIFY && it.hasMissingFields }
                    .orEmpty()

                val replyMsg = if (cfg.apiKey.isNotBlank()) {
                    container.aiLlmClient.processWithLlm(
                        config = cfg,
                        userText = trimmed,
                        history = historySnapshot,
                        members = currentMembers,
                        billingConfigs = currentConfigs,
                        transactions = currentTxs,
                        pendingIncompleteDrafts = pendingIncompleteDrafts
                    ).getOrElse { err ->
                        val fallback = AiMockEngine.processInput(
                            userText = trimmed,
                            members = currentMembers,
                            billingConfigs = currentConfigs,
                            transactions = currentTxs,
                            pendingIncompleteDrafts = pendingIncompleteDrafts
                        )
                        fallback.copy(
                            text = "云端接口调用失败（${err.message ?: "网络异常"}），已使用本地规则解析：\n${fallback.text}"
                        )
                    }
                } else {
                    AiMockEngine.processInput(
                        userText = trimmed,
                        members = currentMembers,
                        billingConfigs = currentConfigs,
                        transactions = currentTxs,
                        pendingIncompleteDrafts = pendingIncompleteDrafts
                    )
                }

                // If the new reply produced drafts that superseded the previous incomplete draft(s),
                // mark the superseded incomplete draft(s) as DISMISSED so only the updated card remains active.
                if (latestPendingIncompleteMsg != null && replyMsg.drafts.isNotEmpty()) {
                    val supersededDrafts = latestPendingIncompleteMsg.drafts.map { d ->
                        if (d.status == AiDraftStatus.PENDING_VERIFY && d.hasMissingFields) {
                            d.copy(status = AiDraftStatus.DISMISSED)
                        } else d
                    }
                    container.aiAssistantRepository.updateMessageDrafts(
                        accountId = accountId,
                        messageId = latestPendingIncompleteMsg.id,
                        drafts = supersededDrafts
                    )
                }
                container.aiAssistantRepository.appendMessage(accountId, replyMsg)
            } finally {
                _isAiThinking.value = false
            }
        }
    }

    fun updateAiDraft(messageId: String, updatedDraft: AiBillDraft) {
        val accountId = requireAccountId() ?: return
        val msg = aiMessages.value.firstOrNull { it.id == messageId } ?: return
        val revalidated = AiDraftValidator.revalidateDraft(updatedDraft)
        val updatedDrafts = msg.drafts.map { d -> if (d.id == revalidated.id) revalidated else d }
        viewModelScope.launch {
            container.aiAssistantRepository.updateMessageDrafts(accountId, messageId, updatedDrafts)
        }
    }

    fun confirmAiDraft(messageId: String, draft: AiBillDraft) {
        val accountId = requireAccountId() ?: return
        val normalizedDraft = if (draft.kind == AiDraftKind.PLAY_CONSUME && draft.segments.isNotEmpty()) {
            AiDraftCalculator.recalculatePlayDraft(draft, billingConfigs.value, preserveCustomAmount = true)
        } else draft
        val audited = AiDraftValidator.revalidateDraft(normalizedDraft)
        if (audited.status != AiDraftStatus.PENDING_VERIFY) return
        if (audited.hasMissingFields) {
            val firstMissing = AiMissingField.fromKey(audited.missingFields.first())?.label ?: "关键字段"
            notifyUser("请先补全必填项：$firstMissing")
            return
        }
        viewModelScope.launch {
            val result = persistSingleAiDraft(accountId, audited)
            result.onSuccess { txId ->
                val updatedDraft = audited.copy(
                    status = AiDraftStatus.CONFIRMED,
                    confirmedTxId = txId,
                    confirmedAtMillis = System.currentTimeMillis()
                )
                val msg = aiMessages.value.firstOrNull { it.id == messageId } ?: return@onSuccess
                val updatedDrafts = msg.drafts.map { d -> if (d.id == updatedDraft.id) updatedDraft else d }
                container.aiAssistantRepository.updateMessageDrafts(accountId, messageId, updatedDrafts)
                _toastEvents.emit("已入账：${audited.displayCustomerName} ${Formatters.formatCents(audited.finalAmountCents)}")
            }.onFailure { err ->
                _toastEvents.emit("入账失败：${err.message ?: "请检查明细"}")
            }
        }
    }

    fun confirmAllAiDrafts(messageId: String) {
        val accountId = requireAccountId() ?: return
        val msg = aiMessages.value.firstOrNull { it.id == messageId } ?: return
        val pending = msg.drafts.filter { it.status == AiDraftStatus.PENDING_VERIFY && !it.hasMissingFields }
        if (pending.isEmpty()) {
            notifyUser("请先补全待确认卡片中的缺失必填项")
            return
        }

        viewModelScope.launch {
            var successCount = 0
            var failMessage: String? = null
            val updatedList = msg.drafts.toMutableList()
            for (idx in updatedList.indices) {
                val baseDraft = updatedList[idx]
                val recalculated = if (baseDraft.kind == AiDraftKind.PLAY_CONSUME && baseDraft.segments.isNotEmpty()) {
                    AiDraftCalculator.recalculatePlayDraft(baseDraft, billingConfigs.value, preserveCustomAmount = true)
                } else baseDraft
                val d = AiDraftValidator.revalidateDraft(recalculated)
                if (d.status != AiDraftStatus.PENDING_VERIFY || d.hasMissingFields) continue
                persistSingleAiDraft(accountId, d)
                    .onSuccess { txId ->
                        updatedList[idx] = d.copy(
                            status = AiDraftStatus.CONFIRMED,
                            confirmedTxId = txId,
                            confirmedAtMillis = System.currentTimeMillis()
                        )
                        successCount++
                    }
                    .onFailure { err ->
                        failMessage = err.message
                    }
            }
            container.aiAssistantRepository.updateMessageDrafts(accountId, messageId, updatedList)
            if (successCount > 0) {
                _toastEvents.emit("已确认入账 $successCount 笔记录")
            } else if (failMessage != null) {
                _toastEvents.emit("入账失败：$failMessage")
            }
        }
    }

    private suspend fun persistSingleAiDraft(accountId: Long, draft: AiBillDraft): Result<Long> {
        val txRepo = container.transactionRepository
        val zone = ZoneId.systemDefault()
        val isHistorical = draft.effectiveBillDate != LocalDate.now(zone)
        val historicalOccurredMillis = if (isHistorical) {
            draft.occurredAt.atZone(zone).toInstant().toEpochMilli()
        } else null

        return when (draft.kind) {
            AiDraftKind.RECHARGE -> {
                val mId = draft.matchedMemberId
                if (mId != null && draft.isMatchedMember) {
                    txRepo.recharge(
                        accountId = accountId,
                        memberId = mId,
                        amountCents = draft.finalAmountCents,
                        giftCents = draft.giftCents,
                        note = draft.note,
                        entrySource = EntrySource.AI_ASSISTANT,
                        aiSourceText = draft.sourceSnippet,
                        occurredAtMillis = historicalOccurredMillis
                    )
                } else {
                    txRepo.createWalkInAndRecharge(
                        accountId = accountId,
                        name = draft.displayCustomerName.ifBlank { "临时散客" },
                        amountCents = draft.finalAmountCents,
                        giftCents = draft.giftCents,
                        note = draft.note,
                        entrySource = EntrySource.AI_ASSISTANT,
                        aiSourceText = draft.sourceSnippet,
                        occurredAtMillis = historicalOccurredMillis
                    )
                }
            }

            AiDraftKind.MANUAL_CONSUME -> {
                val mId = draft.matchedMemberId
                if (mId != null && draft.isMatchedMember) {
                    txRepo.recordManualConsume(
                        accountId = accountId,
                        memberId = mId,
                        amountCents = draft.finalAmountCents,
                        paymentMode = draft.paymentMode,
                        note = draft.note,
                        entrySource = EntrySource.AI_ASSISTANT,
                        aiSourceText = draft.sourceSnippet,
                        occurredAtMillis = historicalOccurredMillis
                    )
                } else {
                    txRepo.createWalkInAndManualConsume(
                        accountId = accountId,
                        name = draft.displayCustomerName.ifBlank { "临时散客" },
                        amountCents = draft.finalAmountCents,
                        paymentMode = draft.paymentMode,
                        note = draft.note,
                        entrySource = EntrySource.AI_ASSISTANT,
                        aiSourceText = draft.sourceSnippet,
                        occurredAtMillis = historicalOccurredMillis
                    )
                }
            }

            AiDraftKind.PLAY_CONSUME -> {
                val configs = billingConfigs.value
                val defaultCfg = configs.firstOrNull { it.config.isDefault } ?: configs.firstOrNull()
                    ?: return Result.failure(IllegalStateException("当前账本暂无计费方案，请先配置计费方案"))
                val segmentInputs = draft.segments.map { seg ->
                    val cfg = configs.firstOrNull { it.config.id == seg.configId }
                        ?: configs.firstOrNull { it.config.name == seg.configName }
                        ?: defaultCfg
                    PlaySegmentInput(
                        start = seg.startTime,
                        end = seg.endTime,
                        config = cfg.config,
                        rules = cfg.rules
                    )
                }
                if (segmentInputs.isEmpty()) {
                    return Result.failure(IllegalStateException("缺少有效游玩时间段"))
                }
                val allAddons = configs.flatMap { it.addons }.distinctBy { it.name }
                val selectedAddons = allAddons.filter { it.name in draft.selectedAddonNames }
                val calcResult = BillingCalculator.calculateMultiSegment(segmentInputs, selectedAddons)

                val records = draft.segments.mapIndexed { idx, seg ->
                    val input = segmentInputs[idx]
                    PlaySegmentRecord(
                        configId = input.config.id,
                        configName = input.config.name,
                        startMillis = input.start.atZone(zone).toInstant().toEpochMilli(),
                        endMillis = input.end.atZone(zone).toInstant().toEpochMilli(),
                        actualMinutes = seg.actualMinutes,
                        billedMinutes = seg.billedMinutes,
                        baseAmountCents = seg.baseAmountCents
                    )
                }
                val segmentsJson = if (records.size > 1) aiSegmentJson.encodeToString(records) else ""
                val startMillis = segmentInputs.first().start.atZone(zone).toInstant().toEpochMilli()
                val endMillis = segmentInputs.last().end.atZone(zone).toInstant().toEpochMilli()
                val playOccurredMillis = if (isHistorical) startMillis else null
                val primaryConfigId = segmentInputs.first().config.id
                val combinedName = draft.combinedConfigTitle

                val mId = draft.matchedMemberId
                if (mId != null && draft.isMatchedMember) {
                    txRepo.recordPlayConsume(
                        accountId = accountId,
                        memberId = mId,
                        configName = combinedName,
                        startTimeMillis = startMillis,
                        endTimeMillis = endMillis,
                        billingResult = calcResult,
                        finalAmountCents = draft.finalAmountCents,
                        paymentMode = draft.paymentMode,
                        note = draft.note,
                        configId = primaryConfigId,
                        selectedAddonNames = draft.selectedAddonNames,
                        entrySource = EntrySource.AI_ASSISTANT,
                        aiSourceText = draft.sourceSnippet,
                        playSegmentsJson = segmentsJson,
                        occurredAtMillis = playOccurredMillis
                    )
                } else {
                    txRepo.createWalkInAndRecordPlayConsume(
                        accountId = accountId,
                        name = draft.displayCustomerName.ifBlank { "临时散客" },
                        configName = combinedName,
                        startTimeMillis = startMillis,
                        endTimeMillis = endMillis,
                        billingResult = calcResult,
                        finalAmountCents = draft.finalAmountCents,
                        paymentMode = draft.paymentMode,
                        txNote = draft.note,
                        configId = primaryConfigId,
                        selectedAddonNames = draft.selectedAddonNames,
                        entrySource = EntrySource.AI_ASSISTANT,
                        aiSourceText = draft.sourceSnippet,
                        playSegmentsJson = segmentsJson,
                        occurredAtMillis = playOccurredMillis
                    )
                }
            }
        }
    }

    fun maybeRunSilentUpdateCheck() {
        if (silentCheckRanInProcess) return
        silentCheckRanInProcess = true
        viewModelScope.launch {
            container.appUpdateManager.cleanupCache()
            val prefs = container.sessionPreferences.updatePreferences.first()
            if (!prefs.autoCheckEnabled) return@launch
            val now = System.currentTimeMillis()
            val dayMs = 24L * 60L * 60L * 1000L
            if (prefs.lastSilentCheckAt > 0L && now - prefs.lastSilentCheckAt < dayMs) {
                return@launch
            }
            container.appUpdateManager.checkForUpdate(
                useMirror = prefs.useMirror,
                mirrorPrefix = prefs.mirrorPrefix
            ).onSuccess { info ->
                container.sessionPreferences.setLastSilentCheckAt(System.currentTimeMillis())
                _lastCheckedUpdate.value = info
                if (info.hasNewVersion) {
                    _availableUpdate.value = info
                }
            }
        }
    }

    fun openAvailableUpdateDialog() {
        _lastCheckedUpdate.value = _availableUpdate.value ?: _lastCheckedUpdate.value
        _updateCheckError.value = null
        _showUpdateDialog.value = true
    }

    fun checkUpdateManually(overrideUseMirror: Boolean? = null) {
        if (_isCheckingUpdate.value) return
        _showUpdateDialog.value = true
        _updateCheckError.value = null
        _isCheckingUpdate.value = true
        viewModelScope.launch {
            try {
                if (overrideUseMirror != null) {
                    container.sessionPreferences.setUseMirrorAcceleration(overrideUseMirror)
                }
                val prefs = container.sessionPreferences.updatePreferences.first()
                val effectiveMirror = overrideUseMirror ?: prefs.useMirror
                container.appUpdateManager.checkForUpdate(
                    useMirror = effectiveMirror,
                    mirrorPrefix = prefs.mirrorPrefix
                ).onSuccess { info ->
                    container.sessionPreferences.setLastSilentCheckAt(System.currentTimeMillis())
                    _lastCheckedUpdate.value = info
                    if (info.hasNewVersion) {
                        _availableUpdate.value = info
                    } else {
                        _availableUpdate.value = null
                    }
                }.onFailure { err ->
                    _updateCheckError.value = err.message ?: "无法获取 GitHub Release 信息"
                }
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun startUpdateDownload(overrideUseMirror: Boolean? = null) {
        val target = _lastCheckedUpdate.value ?: _availableUpdate.value ?: return
        if (_downloadState.value is UpdateDownloadState.Downloading) return
        downloadJob?.cancel()
        _downloadState.value = UpdateDownloadState.Downloading(0L, target.apkSizeBytes)
        downloadJob = viewModelScope.launch {
            if (overrideUseMirror != null) {
                container.sessionPreferences.setUseMirrorAcceleration(overrideUseMirror)
            }
            val prefs = container.sessionPreferences.updatePreferences.first()
            val effectiveMirror = overrideUseMirror ?: prefs.useMirror
            val result = container.appUpdateManager.downloadApk(
                update = target,
                useMirror = effectiveMirror,
                mirrorPrefix = prefs.mirrorPrefix,
                onProgress = { downloaded, total ->
                    if (_downloadState.value is UpdateDownloadState.Downloading) {
                        _downloadState.value = UpdateDownloadState.Downloading(downloaded, total)
                    }
                }
            )
            result.onSuccess { file ->
                _downloadState.value = UpdateDownloadState.ReadyToInstall(file.absolutePath)
            }.onFailure { err ->
                if (err is CancellationException || err is InterruptedException) {
                    _downloadState.value = UpdateDownloadState.Idle
                } else {
                    _downloadState.value = UpdateDownloadState.Error(
                        message = err.message ?: "下载失败",
                        canRetryWithMirror = !effectiveMirror
                    )
                }
            }
        }
    }

    fun cancelUpdateDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _downloadState.value = UpdateDownloadState.Idle
        container.appUpdateManager.cleanupCache()
    }

    fun resetDownloadStateAfterInstallLaunch() {
        _downloadState.value = UpdateDownloadState.Idle
    }

    fun ignoreUpdateVersion(versionName: String) {
        viewModelScope.launch {
            container.sessionPreferences.setIgnoredUpdateVersion(versionName)
            _showUpdateDialog.value = false
            _toastEvents.emit("已忽略 v$versionName 的提示，仍可在配置页手动检查")
        }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch {
            container.sessionPreferences.setAutoCheckUpdates(enabled)
        }
    }

    fun setUseMirrorAcceleration(enabled: Boolean) {
        viewModelScope.launch {
            container.sessionPreferences.setUseMirrorAcceleration(enabled)
        }
    }

    fun setMirrorPrefix(prefix: String) {
        viewModelScope.launch {
            container.sessionPreferences.setMirrorPrefix(prefix)
        }
    }

    fun canInstallPackages(): Boolean = container.appUpdateManager.canInstallPackages()

    fun buildInstallIntent(file: File) = container.appUpdateManager.buildInstallIntent(file)

    fun buildInstallPermissionIntent() = container.appUpdateManager.buildInstallPermissionIntent()

    fun buildOpenBrowserIntent(url: String? = null) =
        if (url.isNullOrBlank()) {
            container.appUpdateManager.buildOpenBrowserIntent()
        } else {
            container.appUpdateManager.buildOpenBrowserIntent(url)
        }

    fun maybeAutoStartTutorial(accountId: Long, onTriggered: () -> Unit) {
        viewModelScope.launch {
            val completed = container.sessionPreferences.completedTutorialAccountIds.first()
            if (accountId in completed) return@launch
            val existingMembers = container.memberRepository.observeMembers(accountId).first()
            val existingTxs = container.transactionRepository.observeAllTransactions(accountId).first()
            if (existingMembers.isEmpty() && existingTxs.isEmpty()) {
                onTriggered()
                startTutorial()
            }
        }
    }

    fun startTutorial() {
        val accountId = currentAccountId.value ?: return
        if (_tutorialStep.value != null) return
        viewModelScope.launch {
            val existingPending = _tutorialMemberId.value
            if (existingPending != null) {
                container.memberRepository.deleteMember(accountId, existingPending)
            }
            val demoSource = container.customerSourceRepository.observeSources(accountId)
                .firstOrNull()
                ?.firstOrNull()
                ?.name
                .orEmpty()
            val demoGame = container.gameTagRepository.observeGameTags(accountId)
                .firstOrNull()
                ?.firstOrNull()
                ?.name
                .orEmpty()
            val res = container.memberRepository.addMember(
                accountId = accountId,
                name = "体验客·小明",
                phone = "",
                note = "教程演示（完成后自动删除）",
                initialBalanceCents = 10000L,
                source = demoSource,
                customerType = CustomerType.MEMBER,
                favoriteGame = demoGame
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

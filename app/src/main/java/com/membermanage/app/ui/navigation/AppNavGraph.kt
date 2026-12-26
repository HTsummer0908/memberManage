package com.membermanage.app.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.membermanage.app.data.local.entity.TransactionWithMember
import com.membermanage.app.domain.summary.SummaryCalculator
import com.membermanage.app.domain.update.UpdateDownloadState
import com.membermanage.app.ui.AuthStartupState
import com.membermanage.app.ui.AuthViewModel
import com.membermanage.app.ui.WorkspaceViewModel
import com.membermanage.app.ui.auth.AuthScreen
import com.membermanage.app.ui.ai.AiAssistantScreen
import com.membermanage.app.ui.onboarding.WelcomeOnboardingScreen
import com.membermanage.app.ui.billing.ManualConsumeScreen
import com.membermanage.app.ui.billing.PlayConsumeScreen
import com.membermanage.app.ui.billing.QuickExtendDialog
import com.membermanage.app.ui.billing.RechargeScreen
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.TopNotificationOverlay
import com.membermanage.app.ui.components.UpdateCenterDialog
import com.membermanage.app.ui.components.rememberTopNotificationState
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.ui.details.TransactionDetailsScreen
import com.membermanage.app.ui.members.AddMemberDialog
import com.membermanage.app.ui.members.MemberDetailScreen
import com.membermanage.app.ui.members.MembersScreen
import com.membermanage.app.ui.settings.AutoBackupsScreen
import com.membermanage.app.ui.settings.BillingConfigEditScreen
import com.membermanage.app.ui.settings.BillingConfigsScreen
import com.membermanage.app.ui.settings.CustomerSourcesScreen
import com.membermanage.app.ui.settings.DeletedTransactionsScreen
import com.membermanage.app.ui.settings.GameTagsScreen
import com.membermanage.app.ui.settings.QuickDurationsScreen
import com.membermanage.app.ui.settings.SettingsScreen
import com.membermanage.app.ui.summary.SummaryScreen
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo

private object Routes {
    const val MAIN = "main"
    const val PLAY_CONSUME = "play_consume?memberId={memberId}&editTxId={editTxId}"
    const val RECHARGE = "recharge?memberId={memberId}"
    const val MANUAL_CONSUME = "manual_consume?memberId={memberId}"
    const val MEMBER_DETAIL = "member_detail/{memberId}"
    const val BILLING_CONFIGS = "billing_configs"
    const val BILLING_CONFIG_EDIT = "billing_config_edit?configId={configId}"
    const val QUICK_DURATIONS = "quick_durations"
    const val CUSTOMER_SOURCES = "customer_sources"
    const val GAME_TAGS = "game_tags"
    const val DELETED_TRANSACTIONS = "deleted_transactions"
    const val AUTO_BACKUPS = "auto_backups"
    const val AI_ASSISTANT = "ai_assistant"

    fun playConsume(memberId: Long? = null, editTxId: Long? = null) =
        "play_consume?memberId=${memberId ?: -1L}&editTxId=${editTxId ?: -1L}"

    fun recharge(memberId: Long? = null) =
        if (memberId != null) "recharge?memberId=$memberId" else "recharge?memberId=-1"

    fun manualConsume(memberId: Long? = null) =
        if (memberId != null) "manual_consume?memberId=$memberId" else "manual_consume?memberId=-1"

    fun memberDetail(memberId: Long) = "member_detail/$memberId"

    fun billingConfigEdit(configId: Long? = null) =
        if (configId != null) "billing_config_edit?configId=$configId" else "billing_config_edit?configId=-1"
}

private object MainTab {
    const val MEMBERS = 0
    const val DETAILS = 1
    const val SUMMARY = 2
    const val SETTINGS = 3
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberManageRoot(
    authViewModel: AuthViewModel,
    workspaceViewModel: WorkspaceViewModel
) {
    val startupState by authViewModel.startupState.collectAsStateWithLifecycle()
    val pendingOnboardingAccount by authViewModel.pendingOnboardingAccount.collectAsStateWithLifecycle()
    val allAccounts by authViewModel.allAccounts.collectAsStateWithLifecycle()
    val authMessage by authViewModel.authMessage.collectAsStateWithLifecycle()

    val state = startupState
    if (state !is AuthStartupState.SignedIn) {
        if (pendingOnboardingAccount != null || state is AuthStartupState.Welcome) {
            WelcomeOnboardingScreen(
                existingAccounts = allAccounts,
                completedAccount = pendingOnboardingAccount,
                onSkipToAuth = { authViewModel.dismissWelcomeToAuth() },
                onCompleteAccountCreation = { u, p, d, hint, cfg, onDone, onErr ->
                    authViewModel.completeOnboardingAccount(
                        username = u,
                        password = p,
                        displayName = d,
                        passwordHint = hint,
                        initialConfig = cfg,
                        onSuccess = { onDone() },
                        onError = onErr
                    )
                },
                onEnterWorkspace = { accId, startTutorial ->
                    authViewModel.enterWorkspaceFromOnboarding(accId, startTutorial)
                },
                onInspectBackup = { rawJson -> authViewModel.inspectBackupSummary(rawJson) },
                onImportAsNewAccount = { rawJson, u, p, d, hint, onOk, onErr ->
                    authViewModel.importBackupAsNewAccount(rawJson, u, p, d, hint, onOk, onErr)
                },
                onImportIntoExistingAccount = { accId, pwd, rawJson, onOk, onErr ->
                    authViewModel.importBackupIntoExistingAccount(accId, pwd, rawJson, onOk, onErr)
                },
                onImportSuccessNotice = { msg -> workspaceViewModel.postEntryNotice(msg) }
            )
            return
        }
        when (state) {
            AuthStartupState.Loading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                )
                return
            }

            AuthStartupState.Auth -> {
                AuthScreen(
                    existingAccounts = allAccounts,
                    errorMessage = authMessage,
                    onClearError = { authViewModel.clearMessage() },
                    onLogin = { u, p -> authViewModel.login(u, p) },
                    onRegister = { u, p, d, hint -> authViewModel.register(u, p, d, hint) },
                    onInspectBackup = { rawJson -> authViewModel.inspectBackupSummary(rawJson) },
                    onImportAsNewAccount = { rawJson, u, p, d, hint, onOk, onErr ->
                        authViewModel.importBackupAsNewAccount(rawJson, u, p, d, hint, onOk, onErr)
                    },
                    onImportIntoExistingAccount = { accId, pwd, rawJson, onOk, onErr ->
                        authViewModel.importBackupIntoExistingAccount(accId, pwd, rawJson, onOk, onErr)
                    },
                    onImportSuccessNotice = { msg -> workspaceViewModel.postEntryNotice(msg) }
                )
                return
            }

            AuthStartupState.Welcome, is AuthStartupState.SignedIn -> Unit
        }
        return
    }

    val currentAccountId = state.accountId

    val navController = rememberNavController()
    val topNotificationState = rememberTopNotificationState()

    val account by workspaceViewModel.currentAccount.collectAsStateWithLifecycle()
    val members by workspaceViewModel.members.collectAsStateWithLifecycle()
    val customerSources by workspaceViewModel.customerSources.collectAsStateWithLifecycle()
    val gameTags by workspaceViewModel.gameTags.collectAsStateWithLifecycle()
    val billingConfigs by workspaceViewModel.billingConfigs.collectAsStateWithLifecycle()
    val transactions by workspaceViewModel.transactions.collectAsStateWithLifecycle()
    val deletedTransactions by workspaceViewModel.deletedTransactions.collectAsStateWithLifecycle()
    val quickDurations by workspaceViewModel.quickDurations.collectAsStateWithLifecycle()
    val autoBackups by workspaceViewModel.autoBackups.collectAsStateWithLifecycle()
    val lastAutoBackupDate by workspaceViewModel.lastAutoBackupDate.collectAsStateWithLifecycle()
    val aiProviderConfig by workspaceViewModel.aiProviderConfig.collectAsStateWithLifecycle()
    val aiMessages by workspaceViewModel.aiMessages.collectAsStateWithLifecycle()
    val isAiThinking by workspaceViewModel.isAiThinking.collectAsStateWithLifecycle()
    val consumeCounts = remember(transactions) { SummaryCalculator.consumeCountsByMember(transactions) }
    val allGameNames = remember(members) {
        members.map { it.favoriteGame.trim() }.filter { it.isNotBlank() }.distinct()
    }
    val isSubmitting by workspaceViewModel.isSubmitting.collectAsStateWithLifecycle()
    val completedTutorialIds by workspaceViewModel.completedTutorialAccountIds.collectAsStateWithLifecycle()
    val tutorialStep by workspaceViewModel.tutorialStep.collectAsStateWithLifecycle()
    val tutorialMemberId by workspaceViewModel.tutorialMemberId.collectAsStateWithLifecycle()
    val updatePreferences by workspaceViewModel.updatePreferences.collectAsStateWithLifecycle()
    val availableUpdate by workspaceViewModel.availableUpdate.collectAsStateWithLifecycle()
    val hasPendingUpdateBadge by workspaceViewModel.hasPendingUpdateBadge.collectAsStateWithLifecycle()
    val lastCheckedUpdate by workspaceViewModel.lastCheckedUpdate.collectAsStateWithLifecycle()
    val showUpdateDialog by workspaceViewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val isCheckingUpdate by workspaceViewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val updateCheckError by workspaceViewModel.updateCheckError.collectAsStateWithLifecycle()
    val downloadState by workspaceViewModel.downloadState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var pendingInstallPath by remember { mutableStateOf<String?>(null) }
    var showInstallPermDialogForPath by remember { mutableStateOf<String?>(null) }
    var bannerDismissedForSession by remember { mutableStateOf(false) }

    fun launchApkInstall(filePath: String) {
        val file = File(filePath)
        if (!file.exists()) {
            workspaceViewModel.notifyUser("安装包缓存已失效，请重新下载")
            return
        }
        if (!workspaceViewModel.canInstallPackages()) {
            pendingInstallPath = filePath
            showInstallPermDialogForPath = filePath
            return
        }
        runCatching {
            context.startActivity(workspaceViewModel.buildInstallIntent(file))
            workspaceViewModel.dismissUpdateDialog()
            workspaceViewModel.resetDownloadStateAfterInstallLaunch()
        }.onFailure { err ->
            workspaceViewModel.notifyUser("调起系统安装失败：${err.message ?: "未知错误"}")
        }
    }

    val installPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val path = pendingInstallPath ?: return@rememberLauncherForActivityResult
        pendingInstallPath = null
        if (workspaceViewModel.canInstallPackages()) {
            launchApkInstall(path)
        } else {
            workspaceViewModel.notifyUser("尚未授予“安装未知应用”权限，授权后可点立即安装")
        }
    }

    LaunchedEffect(Unit) {
        workspaceViewModel.maybeRunSilentUpdateCheck()
    }

    LaunchedEffect(currentAccountId) {
        workspaceViewModel.maybeRunDailyAutoBackup()
    }

    LaunchedEffect(downloadState) {
        val ready = downloadState as? UpdateDownloadState.ReadyToInstall ?: return@LaunchedEffect
        launchApkInstall(ready.filePath)
    }

    var activeTab by rememberSaveable { mutableIntStateOf(MainTab.SUMMARY) }
    var showQuickAddSheet by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }
    var quickExtendTarget by remember { mutableStateOf<TransactionWithMember?>(null) }
    var checkedTutorialAccountId by remember { mutableStateOf<Long?>(null) }

    // Auto-start interactive tutorial for newly created / empty accounts on first entry (reading real DB/prefs without stateIn race)
    LaunchedEffect(currentAccountId, account) {
        if (account != null && checkedTutorialAccountId != currentAccountId) {
            checkedTutorialAccountId = currentAccountId
            workspaceViewModel.maybeAutoStartTutorial(currentAccountId) {
                activeTab = MainTab.SUMMARY
            }
        }
    }

    val pendingEntryNotice by workspaceViewModel.pendingEntryNotice.collectAsStateWithLifecycle()

    LaunchedEffect(currentAccountId, pendingEntryNotice) {
        val msg = workspaceViewModel.consumeEntryNotice()
        if (!msg.isNullOrBlank()) {
            topNotificationState.show(msg)
        }
    }

    LaunchedEffect(Unit) {
        workspaceViewModel.toastEvents.collect { msg ->
            topNotificationState.show(msg)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isOnMain = currentRoute == Routes.MAIN || currentRoute == null

    val saveableStateHolder = rememberSaveableStateHolder()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
            if (isOnMain) {
                FiveSlotBottomDock(
                    activeTab = activeTab,
                    isQuickAddOpen = showQuickAddSheet,
                    tutorialStep = tutorialStep,
                    hasSettingsBadge = hasPendingUpdateBadge,
                    onSelectTab = { tab ->
                        activeTab = tab
                        if (tutorialStep == 3 && tab == MainTab.DETAILS) {
                            workspaceViewModel.advanceTutorialTo(4)
                        }
                    },
                    onQuickAddClick = {
                        showQuickAddSheet = true
                        if (tutorialStep == 1) {
                            workspaceViewModel.advanceTutorialTo(2)
                        }
                    },
                    onQuickAddLongClick = {
                        showQuickAddSheet = false
                        navController.navigate(Routes.AI_ASSISTANT)
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.MAIN,
                enterTransition = { EnterTransition.None },
                exitTransition = { ExitTransition.None }
            ) {
                composable(Routes.MAIN) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        saveableStateHolder.SaveableStateProvider(activeTab) {
                            when (activeTab) {
                                MainTab.MEMBERS -> {
                                    MembersScreen(
                                        members = members,
                                        customerSources = customerSources,
                                        gameTags = gameTags,
                                        consumeCounts = consumeCounts,
                                        onMemberClick = { memberId ->
                                            navController.navigate(Routes.memberDetail(memberId))
                                        },
                                        onQuickPlayConsume = { memberId ->
                                            navController.navigate(Routes.playConsume(memberId))
                                        },
                                        onQuickRecharge = { memberId ->
                                            navController.navigate(Routes.recharge(memberId))
                                        },
                                        onAddMember = { name, phone, note, initCents, source, customerType, favoriteGame ->
                                            workspaceViewModel.addMember(
                                                name = name,
                                                phone = phone,
                                                note = note,
                                                initialBalanceCents = initCents,
                                                source = source,
                                                customerType = customerType,
                                                favoriteGame = favoriteGame
                                            )
                                        }
                                    )
                                }

                                MainTab.DETAILS -> {
                                    TransactionDetailsScreen(
                                        transactions = transactions,
                                        onVoidTransaction = { txId -> workspaceViewModel.voidTransaction(txId) },
                                        onDeleteTransaction = { txId -> workspaceViewModel.deleteVoidedTransaction(txId) },
                                        onEditTransaction = { txId ->
                                            navController.navigate(Routes.playConsume(editTxId = txId))
                                        },
                                        onQuickExtendTransaction = { item -> quickExtendTarget = item }
                                    )
                                }

                                MainTab.SUMMARY -> {
                                    SummaryScreen(
                                        account = account,
                                        members = members,
                                        transactions = transactions,
                                        consumeCounts = consumeCounts,
                                        highlightTrendSwitcher = tutorialStep == 0,
                                        onTrendPeriodInteracted = {
                                            if (tutorialStep == 0) {
                                                workspaceViewModel.advanceTutorialTo(1)
                                            }
                                        },
                                        onMemberClick = { memberId ->
                                            navController.navigate(Routes.memberDetail(memberId))
                                        },
                                        onSwitchAccount = { workspaceViewModel.logout() }
                                    )
                                }

                                MainTab.SETTINGS -> {
                                    SettingsScreen(
                                        account = account,
                                        billingConfigs = billingConfigs,
                                        customerSources = customerSources,
                                        gameTags = gameTags,
                                        quickDurations = quickDurations,
                                        deletedCount = deletedTransactions.size,
                                        autoBackupCount = autoBackups.size,
                                        lastAutoBackupDate = lastAutoBackupDate,
                                        currentVersionName = workspaceViewModel.currentVersionName,
                                        availableUpdate = availableUpdate,
                                        hasUpdateBadge = hasPendingUpdateBadge,
                                        onNavigateToBillingConfigs = {
                                            navController.navigate(Routes.BILLING_CONFIGS)
                                        },
                                        onNavigateToQuickDurations = {
                                            navController.navigate(Routes.QUICK_DURATIONS)
                                        },
                                        onNavigateToCustomerSources = {
                                            navController.navigate(Routes.CUSTOMER_SOURCES)
                                        },
                                        onNavigateToGameTags = {
                                            navController.navigate(Routes.GAME_TAGS)
                                        },
                                        onNavigateToDeletedTransactions = {
                                            navController.navigate(Routes.DELETED_TRANSACTIONS)
                                        },
                                        onNavigateToAutoBackups = {
                                            navController.navigate(Routes.AUTO_BACKUPS)
                                        },
                                        onCheckUpdate = {
                                            workspaceViewModel.checkUpdateManually()
                                        },
                                        onStartTutorial = {
                                            activeTab = MainTab.SUMMARY
                                            workspaceViewModel.startTutorial()
                                        },
                                        onUpdateDisplayName = { newName ->
                                            workspaceViewModel.updateDisplayName(newName)
                                        },
                                        onUpdatePasswordAndHint = { oldPwd, newPwd, hint ->
                                            workspaceViewModel.updatePasswordAndHint(oldPwd, newPwd, hint)
                                        },
                                        onUpdatePasswordHint = { hint ->
                                            workspaceViewModel.updatePasswordHint(hint)
                                        },
                                        onExportJson = { workspaceViewModel.exportBackupJson() },
                                        onInspectBackup = { rawJson -> workspaceViewModel.inspectBackupSummary(rawJson) },
                                        onImportJson = { rawJson -> workspaceViewModel.importBackupJson(rawJson) },
                                        onNotify = { msg -> workspaceViewModel.notifyUser(msg) },
                                        onLogout = { workspaceViewModel.logout() }
                                    )
                                }
                            }
                        }

                        // Silent update non-intrusive banner on Summary tab
                        val silentUpdate = availableUpdate
                        if (hasPendingUpdateBadge &&
                            silentUpdate != null &&
                            !bannerDismissedForSession &&
                            tutorialStep == null &&
                            !showQuickAddSheet &&
                            !showUpdateDialog &&
                            activeTab == MainTab.SUMMARY
                        ) {
                            UpdateAvailableBanner(
                                versionName = silentUpdate.versionName,
                                onViewUpdate = { workspaceViewModel.openAvailableUpdateDialog() },
                                onDismissForSession = { bannerDismissedForSession = true },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }

                        // Tutorial coachmark overlay on Main Tabs (always positioned cleanly above bottom dock)
                        tutorialStep?.let { step ->
                            if (!showQuickAddSheet) {
                                TutorialCoachmarkBanner(
                                    step = step,
                                    activeTab = activeTab,
                                    onNext = {
                                        when (step) {
                                            0 -> workspaceViewModel.advanceTutorialTo(1)
                                            1 -> {
                                                showQuickAddSheet = true
                                                workspaceViewModel.advanceTutorialTo(2)
                                            }
                                            2 -> {
                                                showQuickAddSheet = true
                                            }
                                            3 -> {
                                                activeTab = MainTab.DETAILS
                                                workspaceViewModel.advanceTutorialTo(4)
                                            }
                                            4 -> {
                                                if (activeTab != MainTab.MEMBERS) {
                                                    activeTab = MainTab.MEMBERS
                                                } else {
                                                    workspaceViewModel.completeOrSkipTutorial(skipped = false)
                                                }
                                            }
                                        }
                                    },
                                    onFinish = { workspaceViewModel.completeOrSkipTutorial(skipped = false) },
                                    onSkip = { workspaceViewModel.completeOrSkipTutorial(skipped = true) },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                )
                            }
                        }
                    }
                }

                composable(
                    route = Routes.PLAY_CONSUME,
                    arguments = listOf(
                        navArgument("memberId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("editTxId") { type = NavType.LongType; defaultValue = -1L }
                    ),
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) { entry ->
                    val argId = entry.arguments?.getLong("memberId")?.takeIf { it > 0L }
                    val editTxId = entry.arguments?.getLong("editTxId")?.takeIf { it > 0L }
                    val editingTx = editTxId?.let { id -> transactions.firstOrNull { it.transaction.id == id } }
                    val isTutorial = tutorialStep == 2 && editingTx == null
                    PlayConsumeScreen(
                        members = members,
                        customerSources = customerSources,
                        gameTags = gameTags,
                        billingConfigs = billingConfigs,
                        consumeCounts = consumeCounts,
                        preselectedMemberId = argId ?: tutorialMemberId,
                        quickDurations = quickDurations,
                        editingTransaction = editingTx,
                        isSubmitting = isSubmitting,
                        isTutorialMode = isTutorial,
                        onSkipTutorial = { workspaceViewModel.completeOrSkipTutorial(skipped = true) },
                        onBack = { navController.popBackStack() },
                        onConfirmExisting = { memberId, cfgId, cfgName, addonNames, startMs, endMs, res, finalCents, payMode, note, segmentsJson ->
                            workspaceViewModel.recordPlayConsume(
                                memberId = memberId,
                                configName = cfgName,
                                startTimeMillis = startMs,
                                endTimeMillis = endMs,
                                billingResult = res,
                                finalAmountCents = finalCents,
                                paymentMode = payMode,
                                note = note,
                                configId = cfgId,
                                selectedAddonNames = addonNames,
                                playSegmentsJson = segmentsJson
                            ) {
                                if (tutorialStep == 2) {
                                    workspaceViewModel.advanceTutorialTo(3)
                                }
                                navController.popBackStack()
                            }
                        },
                        onConfirmWalkIn = { name, phone, source, favGame, memberNote, cfgId, cfgName, addonNames, startMs, endMs, res, finalCents, payMode, txNote, segmentsJson ->
                            workspaceViewModel.createWalkInAndRecordPlayConsume(
                                name = name,
                                phone = phone,
                                source = source,
                                favoriteGame = favGame,
                                memberNote = memberNote,
                                configName = cfgName,
                                startTimeMillis = startMs,
                                endTimeMillis = endMs,
                                billingResult = res,
                                finalAmountCents = finalCents,
                                paymentMode = payMode,
                                txNote = txNote,
                                configId = cfgId,
                                selectedAddonNames = addonNames,
                                playSegmentsJson = segmentsJson
                            ) {
                                if (tutorialStep == 2) {
                                    workspaceViewModel.advanceTutorialTo(3)
                                }
                                navController.popBackStack()
                            }
                        },
                        onConfirmEdit = { txId, cfgId, cfgName, addonNames, startMs, endMs, res, finalCents, payMode, note, segmentsJson ->
                            workspaceViewModel.updatePlayConsume(
                                txId = txId,
                                configId = cfgId,
                                configName = cfgName,
                                selectedAddonNames = addonNames,
                                startTimeMillis = startMs,
                                endTimeMillis = endMs,
                                billingResult = res,
                                finalAmountCents = finalCents,
                                paymentMode = payMode,
                                note = note,
                                playSegmentsJson = segmentsJson
                            ) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(
                    route = Routes.RECHARGE,
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L }),
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) { entry ->
                    val argId = entry.arguments?.getLong("memberId")?.takeIf { it > 0L }
                    RechargeScreen(
                        members = members,
                        consumeCounts = consumeCounts,
                        preselectedMemberId = argId,
                        isSubmitting = isSubmitting,
                        onBack = { navController.popBackStack() },
                        onConfirm = { memberId, amountCents, giftCents, note ->
                            workspaceViewModel.recharge(memberId, amountCents, giftCents, note) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(
                    route = Routes.MANUAL_CONSUME,
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L }),
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) { entry ->
                    val argId = entry.arguments?.getLong("memberId")?.takeIf { it > 0L }
                    ManualConsumeScreen(
                        members = members,
                        consumeCounts = consumeCounts,
                        preselectedMemberId = argId,
                        isSubmitting = isSubmitting,
                        onBack = { navController.popBackStack() },
                        onConfirm = { memberId, amountCents, payMode, note ->
                            workspaceViewModel.recordManualConsume(memberId, amountCents, payMode, note) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(
                    route = Routes.MEMBER_DETAIL,
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType }),
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) { entry ->
                    val memberId = entry.arguments?.getLong("memberId") ?: -1L
                    val member = members.firstOrNull { it.id == memberId }
                    MemberDetailScreen(
                        member = member,
                        customerSources = customerSources,
                        gameTags = gameTags,
                        allGameNames = allGameNames,
                        allTransactions = transactions,
                        consumeCount = consumeCounts[memberId] ?: 0,
                        onBack = { navController.popBackStack() },
                        onPlayConsume = { id -> navController.navigate(Routes.playConsume(id)) },
                        onRecharge = { id -> navController.navigate(Routes.recharge(id)) },
                        onManualConsume = { id -> navController.navigate(Routes.manualConsume(id)) },
                        onPromoteToMember = { id -> workspaceViewModel.promoteToMember(id) },
                        onUpdateMember = { id, n, p, note, src, game, cType ->
                            workspaceViewModel.updateMemberInfo(id, n, p, note, src, game, cType)
                        },
                        onSetArchived = { id, archived -> workspaceViewModel.setMemberArchived(id, archived) },
                        onVoidTransaction = { txId -> workspaceViewModel.voidTransaction(txId) },
                        onDeleteTransaction = { txId -> workspaceViewModel.deleteVoidedTransaction(txId) },
                        onEditTransaction = { txId ->
                            navController.navigate(Routes.playConsume(editTxId = txId))
                        },
                        onQuickExtendTransaction = { item -> quickExtendTarget = item }
                    )
                }

                composable(
                    route = Routes.BILLING_CONFIGS,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    BillingConfigsScreen(
                        configs = billingConfigs,
                        onBack = { navController.popBackStack() },
                        onCreateConfig = { navController.navigate(Routes.billingConfigEdit()) },
                        onEditConfig = { cfgId -> navController.navigate(Routes.billingConfigEdit(cfgId)) },
                        onSetDefault = { cfgId -> workspaceViewModel.setDefaultBillingConfig(cfgId) },
                        onDeleteConfig = { cfgId -> workspaceViewModel.deleteBillingConfig(cfgId) }
                    )
                }

                composable(
                    route = Routes.BILLING_CONFIG_EDIT,
                    arguments = listOf(navArgument("configId") { type = NavType.LongType; defaultValue = -1L }),
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) { entry ->
                    val cfgId = entry.arguments?.getLong("configId")?.takeIf { it > 0L }
                    val existing = cfgId?.let { id -> billingConfigs.firstOrNull { it.config.id == id } }
                    BillingConfigEditScreen(
                        existingConfig = existing,
                        onBack = { navController.popBackStack() },
                        onSave = { id, name, defaultCents, unitMinutes, isDefault, rules, addons ->
                            workspaceViewModel.saveBillingConfig(
                                configId = id,
                                name = name,
                                defaultHourlyPriceCents = defaultCents,
                                billingUnitMinutes = unitMinutes,
                                isDefault = isDefault,
                                rules = rules,
                                addons = addons
                            ) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(
                    route = Routes.CUSTOMER_SOURCES,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    CustomerSourcesScreen(
                        sources = customerSources,
                        onBack = { navController.popBackStack() },
                        onAddSource = { name -> workspaceViewModel.addCustomerSource(name) },
                        onRenameSource = { id, name -> workspaceViewModel.renameCustomerSource(id, name) },
                        onDeleteSource = { id -> workspaceViewModel.deleteCustomerSource(id) }
                    )
                }

                composable(
                    route = Routes.GAME_TAGS,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    GameTagsScreen(
                        gameTags = gameTags,
                        onBack = { navController.popBackStack() },
                        onAddTag = { name -> workspaceViewModel.addGameTag(name) },
                        onRenameTag = { id, name -> workspaceViewModel.renameGameTag(id, name) },
                        onDeleteTag = { id -> workspaceViewModel.deleteGameTag(id) }
                    )
                }

                composable(
                    route = Routes.QUICK_DURATIONS,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    QuickDurationsScreen(
                        durations = quickDurations,
                        onBack = { navController.popBackStack() },
                        onAddDuration = { mins -> workspaceViewModel.addQuickDuration(mins) },
                        onRemoveDuration = { mins -> workspaceViewModel.removeQuickDuration(mins) },
                        onResetDefault = { workspaceViewModel.resetQuickDurations() }
                    )
                }

                composable(
                    route = Routes.DELETED_TRANSACTIONS,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    DeletedTransactionsScreen(
                        deletedTransactions = deletedTransactions,
                        onBack = { navController.popBackStack() }
                    )
                }

                composable(
                    route = Routes.AUTO_BACKUPS,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    AutoBackupsScreen(
                        currentAccount = account,
                        lastAutoBackupDate = lastAutoBackupDate,
                        backups = autoBackups,
                        onRefresh = { workspaceViewModel.refreshAutoBackups() },
                        onBack = { navController.popBackStack() },
                        onEncodeSingleAccountJson = { payload ->
                            workspaceViewModel.encodeAutoBackupSingleAccountJson(payload)
                        },
                        onInspectPayloadSummary = { payload ->
                            workspaceViewModel.inspectBackupPayloadSummary(payload)
                        },
                        onRestoreAccountPayload = { payload ->
                            workspaceViewModel.restoreAutoBackupAccount(payload)
                        },
                        onNotify = { msg -> workspaceViewModel.notifyUser(msg) }
                    )
                }

                composable(
                    route = Routes.AI_ASSISTANT,
                    enterTransition = { slideInHorizontally(tween(180)) { it / 4 } + fadeIn(tween(150)) },
                    exitTransition = { slideOutHorizontally(tween(150)) { it / 4 } + fadeOut(tween(120)) }
                ) {
                    AiAssistantScreen(
                        accountDisplayName = account?.displayName.orEmpty(),
                        members = members,
                        billingConfigs = billingConfigs,
                        consumeCounts = consumeCounts,
                        messages = aiMessages,
                        providerConfig = aiProviderConfig,
                        isThinking = isAiThinking,
                        onSendMessage = { text -> workspaceViewModel.sendAiMessage(text) },
                        onUpdateDraft = { msgId, updated -> workspaceViewModel.updateAiDraft(msgId, updated) },
                        onConfirmDraft = { msgId, draft -> workspaceViewModel.confirmAiDraft(msgId, draft) },
                        onConfirmAllDrafts = { msgId -> workspaceViewModel.confirmAllAiDrafts(msgId) },
                        onClearHistory = { workspaceViewModel.clearAiChatHistory() },
                        onSaveProviderConfig = { cfg -> workspaceViewModel.saveAiProviderConfig(cfg) },
                        onTestProviderConnection = { cfg -> workspaceViewModel.testAiProviderConnection(cfg) },
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
    }

        TopNotificationOverlay(
            state = topNotificationState,
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showQuickAddSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQuickAddSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "快捷记账",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    if (tutorialStep == 2) {
                        TextButton(onClick = {
                            showQuickAddSheet = false
                            workspaceViewModel.completeOrSkipTutorial(skipped = true)
                        }) {
                            Text("跳过教程")
                        }
                    }
                }

                if (tutorialStep == 2) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "引导 3/5 · 点击下方「游玩计费」体验自动分段算费",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                val playHighlightMod = if (tutorialStep == 2) {
                    Modifier.border(2.5.dp, Color(0xFF93C5FD), RoundedCornerShape(18.dp))
                } else Modifier

                // Top featured entry: AI 记账助手
                Surface(
                    onClick = {
                        showQuickAddSheet = false
                        navController.navigate(Routes.AI_ASSISTANT)
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, PrimaryIndigo.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                color = PrimaryIndigo,
                                shape = CircleShape,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "AI 记账助手",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "一句话记多笔 · 交叉模式 · 查营收",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = PrimaryIndigo
                        )
                    }
                }

                // Primary featured action: 游玩计费
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(playHighlightMod)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo)))
                        .clickable {
                            showQuickAddSheet = false
                            val targetId = if (tutorialStep == 2) tutorialMemberId else null
                            navController.navigate(Routes.playConsume(targetId))
                        }
                        .padding(horizontal = 18.dp, vertical = 18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = Color.White.copy(alpha = 0.2f),
                                shape = CircleShape,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Timer,
                                        contentDescription = null,
                                        tint = Color.White
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column {
                                Text(
                                    text = "游玩计费",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "自动分段算费扣款",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Text(
                            text = "常用",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                // Secondary quick tiles: 成员充值 / 其他消费 / 新客建档
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionTile(
                        icon = Icons.Default.AddCard,
                        label = "成员充值",
                        tint = IncomeGreen,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showQuickAddSheet = false
                            navController.navigate(Routes.recharge())
                        }
                    )
                    QuickActionTile(
                        icon = Icons.Default.ShoppingBag,
                        label = "其他消费",
                        tint = ExpenseOrange,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showQuickAddSheet = false
                            navController.navigate(Routes.manualConsume())
                        }
                    )
                    QuickActionTile(
                        icon = Icons.Default.PersonAdd,
                        label = "新客建档",
                        tint = PrimaryBlue,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showQuickAddSheet = false
                            showAddMemberDialog = true
                        }
                    )
                }
            }
        }
    }

    if (showAddMemberDialog) {
        AddMemberDialog(
            customerSources = customerSources,
            gameTags = gameTags,
            existingGameNames = allGameNames,
            onDismiss = { showAddMemberDialog = false },
            onConfirm = { name, phone, note, initCents, source, customerType, favoriteGame ->
                workspaceViewModel.addMember(
                    name = name,
                    phone = phone,
                    note = note,
                    initialBalanceCents = initCents,
                    source = source,
                    customerType = customerType,
                    favoriteGame = favoriteGame
                )
                showAddMemberDialog = false
            }
        )
    }

    quickExtendTarget?.let { target ->
        val latestMember = members.firstOrNull { it.id == target.transaction.memberId }
        QuickExtendDialog(
            item = target,
            member = latestMember,
            billingConfigs = billingConfigs,
            quickDurations = quickDurations,
            isSubmitting = isSubmitting,
            onDismiss = { quickExtendTarget = null },
            onRequestEditInstead = { txId ->
                navController.navigate(Routes.playConsume(editTxId = txId))
            },
            onConfirmExtend = { txId, addMinutes, config, finalAmountOverrideCents ->
                workspaceViewModel.extendPlayConsume(
                    txId = txId,
                    addMinutes = addMinutes,
                    config = config,
                    finalAmountOverrideCents = finalAmountOverrideCents
                ) {
                    quickExtendTarget = null
                }
            }
        )
    }

    if (showUpdateDialog) {
        val activeInfo = lastCheckedUpdate ?: availableUpdate
        UpdateCenterDialog(
            currentVersionName = workspaceViewModel.currentVersionName,
            updateInfo = activeInfo,
            isChecking = isCheckingUpdate,
            checkError = updateCheckError,
            downloadState = downloadState,
            preferences = updatePreferences,
            onDismiss = { workspaceViewModel.dismissUpdateDialog() },
            onRecheck = { mirrorOverride -> workspaceViewModel.checkUpdateManually(mirrorOverride) },
            onStartDownload = { mirrorOverride -> workspaceViewModel.startUpdateDownload(mirrorOverride) },
            onCancelDownload = { workspaceViewModel.cancelUpdateDownload() },
            onInstallReadyApk = { filePath -> launchApkInstall(filePath) },
            onOpenBrowser = {
                val targetUrl = activeInfo?.htmlUrl?.takeIf { it.isNotBlank() }
                runCatching {
                    context.startActivity(workspaceViewModel.buildOpenBrowserIntent(targetUrl))
                }.onFailure {
                    workspaceViewModel.notifyUser("未找到可用的系统浏览器")
                }
            },
            onIgnoreVersion = { ver -> workspaceViewModel.ignoreUpdateVersion(ver) },
            onToggleAutoCheck = { enabled -> workspaceViewModel.setAutoCheckUpdates(enabled) },
            onToggleMirror = { enabled -> workspaceViewModel.setUseMirrorAcceleration(enabled) },
            onSaveMirrorPrefix = { prefix -> workspaceViewModel.setMirrorPrefix(prefix) }
        )
    }

    if (showInstallPermDialogForPath != null) {
        AlertDialog(
            onDismissRequest = { showInstallPermDialogForPath = null },
            title = { Text("需要安装应用权限") },
            text = {
                Text("请开启「允许来自此来源的安装」权限，开启后将自动调起系统安装器完成覆盖升级，本地账本数据会完整保留。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showInstallPermDialogForPath = null
                        runCatching {
                            installPermLauncher.launch(workspaceViewModel.buildInstallPermissionIntent())
                        }.onFailure {
                            workspaceViewModel.notifyUser("无法打开系统权限设置，请到系统设置中开启安装权限")
                        }
                    }
                ) {
                    Text("去开启")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingInstallPath = null
                        showInstallPermDialogForPath = null
                    }
                ) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun UpdateAvailableBanner(
    versionName: String,
    onViewUpdate: () -> Unit,
    onDismissForSession: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null,
                tint = SecondaryTeal,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "发现新版本 v$versionName",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.inverseOnSurface
                )
                Text(
                    text = "查看更新说明并一键升级",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.8f)
                )
            }
            TextButton(onClick = onDismissForSession) {
                Text("稍后", color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.75f))
            }
            Button(
                onClick = onViewUpdate,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("更新")
            }
        }
    }
}

@Composable
private fun TutorialCoachmarkBanner(
    step: Int,
    activeTab: Int,
    onNext: () -> Unit,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (title, desc, actionText) = when (step) {
        0 -> Triple("引导 1/5 · 消费趋势", "点击上方「近一月 / 近一年」切换消费图表", "下一步")
        1 -> Triple("引导 2/5 · 快捷记账", "点击底部中央「+」随时记账或新建成员", "打开 +")
        2 -> Triple("引导 3/5 · 游玩计费", "打开「+」后点「游玩计费」体验自动算费", "去打开")
        3 -> Triple("引导 4/5 · 流水详情", "点击底部「详情」查看刚记录的分段消费明细", "去详情")
        else -> {
            if (activeTab != MainTab.MEMBERS) {
                Triple("引导 5/5 · 成员与来源", "点击底部「成员」查看成员档案与来源筛选", "去成员")
            } else {
                Triple("引导完成 5/5", "已完成全部核心流程，体验数据将自动删除", "完成")
            }
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.inverseOnSurface
                )
                TextButton(onClick = onSkip) {
                    Text(
                        text = "跳过",
                        color = MaterialTheme.colorScheme.inversePrimary
                    )
                }
            }
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.85f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        if (step == 4 && activeTab == MainTab.MEMBERS) onFinish() else onNext()
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(actionText)
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    LedgerCard(
        modifier = modifier,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                color = tint.copy(alpha = 0.12f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(imageVector = icon, contentDescription = null, tint = tint)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FiveSlotBottomDock(
    activeTab: Int,
    isQuickAddOpen: Boolean,
    tutorialStep: Int?,
    hasSettingsBadge: Boolean = false,
    onSelectTab: (Int) -> Unit,
    onQuickAddClick: () -> Unit,
    onQuickAddLongClick: () -> Unit
) {
    val plusRotation by animateFloatAsState(
        targetValue = if (isQuickAddOpen) 45f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "plusRotate"
    )
    val plusScale by animateFloatAsState(
        targetValue = if (isQuickAddOpen) 1.06f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "plusScale"
    )
    val pulseAlpha = if (tutorialStep in listOf(1, 3, 4)) {
        val inf = rememberInfiniteTransition(label = "dockPulse")
        inf.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
            label = "dockPulseAlpha"
        ).value
    } else 0f

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockTabItem(
                    icon = Icons.Default.Group,
                    label = "成员",
                    selected = activeTab == MainTab.MEMBERS,
                    highlighted = tutorialStep == 4 && activeTab != MainTab.MEMBERS,
                    pulseAlpha = pulseAlpha,
                    onClick = { onSelectTab(MainTab.MEMBERS) },
                    modifier = Modifier.weight(1f)
                )
                DockTabItem(
                    icon = Icons.Default.ReceiptLong,
                    label = "详情",
                    selected = activeTab == MainTab.DETAILS,
                    highlighted = tutorialStep == 3,
                    pulseAlpha = pulseAlpha,
                    onClick = { onSelectTab(MainTab.DETAILS) },
                    modifier = Modifier.weight(1f)
                )
                // Center elevated "+" action
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    val ringModifier = if (tutorialStep == 1) {
                        Modifier.border(2.5.dp, PrimaryBlue.copy(alpha = pulseAlpha), CircleShape)
                    } else Modifier
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .scale(plusScale)
                            .then(ringModifier)
                            .shadow(6.dp, CircleShape, ambientColor = PrimaryBlue, spotColor = PrimaryBlue)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo)))
                            .combinedClickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onQuickAddClick,
                                onLongClick = onQuickAddLongClick
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "快捷记账",
                            tint = Color.White,
                            modifier = Modifier
                                .size(28.dp)
                                .rotate(plusRotation)
                        )
                    }
                }
                DockTabItem(
                    icon = Icons.Default.BarChart,
                    label = "总结",
                    selected = activeTab == MainTab.SUMMARY,
                    highlighted = false,
                    pulseAlpha = 0f,
                    onClick = { onSelectTab(MainTab.SUMMARY) },
                    modifier = Modifier.weight(1f)
                )
                DockTabItem(
                    icon = Icons.Default.Settings,
                    label = "配置",
                    selected = activeTab == MainTab.SETTINGS,
                    highlighted = false,
                    pulseAlpha = 0f,
                    showBadgeDot = hasSettingsBadge,
                    onClick = { onSelectTab(MainTab.SETTINGS) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DockTabItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    highlighted: Boolean,
    pulseAlpha: Float,
    showBadgeDot: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val highlightMod = if (highlighted) {
        Modifier.border(BorderStroke(2.dp, PrimaryBlue.copy(alpha = pulseAlpha)), RoundedCornerShape(14.dp))
    } else Modifier
    Column(
        modifier = modifier
            .then(highlightMod)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            if (showBadgeDot) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(ArrearsRed)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor
        )
    }
}

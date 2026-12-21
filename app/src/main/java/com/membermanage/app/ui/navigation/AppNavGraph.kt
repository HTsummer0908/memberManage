package com.membermanage.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.membermanage.app.ui.AuthViewModel
import com.membermanage.app.ui.WorkspaceViewModel
import com.membermanage.app.ui.auth.AuthScreen
import com.membermanage.app.ui.billing.ManualConsumeScreen
import com.membermanage.app.ui.billing.PlayConsumeScreen
import com.membermanage.app.ui.billing.RechargeScreen
import com.membermanage.app.ui.home.HomeScreen
import com.membermanage.app.ui.members.MemberDetailScreen
import com.membermanage.app.ui.members.MembersScreen
import com.membermanage.app.ui.settings.BillingConfigEditScreen
import com.membermanage.app.ui.settings.BillingConfigsScreen
import com.membermanage.app.ui.settings.SettingsScreen
import com.membermanage.app.ui.summary.SummaryScreen

private object Routes {
    const val HOME = "home"
    const val MEMBERS = "members"
    const val SUMMARY = "summary"
    const val SETTINGS = "settings"
    const val PLAY_CONSUME = "play_consume?memberId={memberId}"
    const val RECHARGE = "recharge?memberId={memberId}"
    const val MANUAL_CONSUME = "manual_consume?memberId={memberId}"
    const val MEMBER_DETAIL = "member_detail/{memberId}"
    const val BILLING_CONFIGS = "billing_configs"
    const val BILLING_CONFIG_EDIT = "billing_config_edit?configId={configId}"

    fun playConsume(memberId: Long? = null) =
        if (memberId != null) "play_consume?memberId=$memberId" else "play_consume?memberId=-1"

    fun recharge(memberId: Long? = null) =
        if (memberId != null) "recharge?memberId=$memberId" else "recharge?memberId=-1"

    fun manualConsume(memberId: Long? = null) =
        if (memberId != null) "manual_consume?memberId=$memberId" else "manual_consume?memberId=-1"

    fun memberDetail(memberId: Long) = "member_detail/$memberId"

    fun billingConfigEdit(configId: Long? = null) =
        if (configId != null) "billing_config_edit?configId=$configId" else "billing_config_edit?configId=-1"
}

@Composable
fun MemberManageRoot(
    authViewModel: AuthViewModel,
    workspaceViewModel: WorkspaceViewModel
) {
    val currentAccountId by authViewModel.currentAccountId.collectAsStateWithLifecycle()
    val allAccounts by authViewModel.allAccounts.collectAsStateWithLifecycle()
    val authMessage by authViewModel.authMessage.collectAsStateWithLifecycle()

    if (currentAccountId == null) {
        AuthScreen(
            existingAccounts = allAccounts,
            errorMessage = authMessage,
            onClearError = { authViewModel.clearMessage() },
            onLogin = { u, p -> authViewModel.login(u, p) },
            onRegister = { u, p, d -> authViewModel.register(u, p, d) }
        )
        return
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val account by workspaceViewModel.currentAccount.collectAsStateWithLifecycle()
    val members by workspaceViewModel.members.collectAsStateWithLifecycle()
    val billingConfigs by workspaceViewModel.billingConfigs.collectAsStateWithLifecycle()
    val transactions by workspaceViewModel.transactions.collectAsStateWithLifecycle()
    val isSubmitting by workspaceViewModel.isSubmitting.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        workspaceViewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(Routes.HOME, Routes.MEMBERS, Routes.SUMMARY, Routes.SETTINGS)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    listOf(
                        Triple(Routes.HOME, "首页", Icons.Default.Home),
                        Triple(Routes.MEMBERS, "成员", Icons.Default.Group),
                        Triple(Routes.SUMMARY, "总结", Icons.Default.BarChart),
                        Triple(Routes.SETTINGS, "配置", Icons.Default.Settings)
                    ).forEach { (route, label, icon) ->
                        NavigationBarItem(
                            selected = currentRoute == route,
                            onClick = {
                                if (currentRoute != route) {
                                    navController.navigate(route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(icon, contentDescription = label) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = Routes.HOME
            ) {
                composable(Routes.HOME) {
                    HomeScreen(
                        account = account,
                        members = members,
                        transactions = transactions,
                        onNavigateToPlayConsume = { navController.navigate(Routes.playConsume()) },
                        onNavigateToRecharge = { navController.navigate(Routes.recharge()) },
                        onNavigateToManualConsume = { navController.navigate(Routes.manualConsume()) },
                        onAddMember = { name, phone, note, initCents ->
                            workspaceViewModel.addMember(name, phone, note, initCents)
                        },
                        onVoidTransaction = { txId -> workspaceViewModel.voidTransaction(txId) },
                        onSwitchAccount = { workspaceViewModel.logout() }
                    )
                }

                composable(Routes.MEMBERS) {
                    MembersScreen(
                        members = members,
                        onMemberClick = { memberId -> navController.navigate(Routes.memberDetail(memberId)) },
                        onQuickPlayConsume = { memberId -> navController.navigate(Routes.playConsume(memberId)) },
                        onQuickRecharge = { memberId -> navController.navigate(Routes.recharge(memberId)) },
                        onAddMember = { name, phone, note, initCents ->
                            workspaceViewModel.addMember(name, phone, note, initCents)
                        }
                    )
                }

                composable(Routes.SUMMARY) {
                    SummaryScreen(
                        members = members,
                        transactions = transactions,
                        onMemberClick = { memberId -> navController.navigate(Routes.memberDetail(memberId)) }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        account = account,
                        billingConfigs = billingConfigs,
                        onNavigateToBillingConfigs = { navController.navigate(Routes.BILLING_CONFIGS) },
                        onUpdateDisplayName = { newName -> workspaceViewModel.updateDisplayName(newName) },
                        onChangePassword = { oldPwd, newPwd -> workspaceViewModel.changePassword(oldPwd, newPwd) },
                        onExportJson = { workspaceViewModel.exportBackupJson() },
                        onImportJson = { rawJson -> workspaceViewModel.importBackupJson(rawJson) },
                        onNotify = { msg -> workspaceViewModel.notifyUser(msg) },
                        onLogout = { workspaceViewModel.logout() }
                    )
                }

                composable(
                    route = Routes.PLAY_CONSUME,
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L })
                ) { entry ->
                    val argId = entry.arguments?.getLong("memberId")?.takeIf { it > 0L }
                    PlayConsumeScreen(
                        members = members,
                        billingConfigs = billingConfigs,
                        preselectedMemberId = argId,
                        isSubmitting = isSubmitting,
                        onBack = { navController.popBackStack() },
                        onConfirm = { memberId, cfgName, startMs, endMs, res, finalCents, note ->
                            workspaceViewModel.recordPlayConsume(
                                memberId = memberId,
                                configName = cfgName,
                                startTimeMillis = startMs,
                                endTimeMillis = endMs,
                                billingResult = res,
                                finalAmountCents = finalCents,
                                note = note
                            ) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(
                    route = Routes.RECHARGE,
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L })
                ) { entry ->
                    val argId = entry.arguments?.getLong("memberId")?.takeIf { it > 0L }
                    RechargeScreen(
                        members = members,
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
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L })
                ) { entry ->
                    val argId = entry.arguments?.getLong("memberId")?.takeIf { it > 0L }
                    ManualConsumeScreen(
                        members = members,
                        preselectedMemberId = argId,
                        isSubmitting = isSubmitting,
                        onBack = { navController.popBackStack() },
                        onConfirm = { memberId, amountCents, note ->
                            workspaceViewModel.recordManualConsume(memberId, amountCents, note) {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(
                    route = Routes.MEMBER_DETAIL,
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType })
                ) { entry ->
                    val memberId = entry.arguments?.getLong("memberId") ?: -1L
                    val member = members.firstOrNull { it.id == memberId }
                    MemberDetailScreen(
                        member = member,
                        allTransactions = transactions,
                        onBack = { navController.popBackStack() },
                        onPlayConsume = { id -> navController.navigate(Routes.playConsume(id)) },
                        onRecharge = { id -> navController.navigate(Routes.recharge(id)) },
                        onManualConsume = { id -> navController.navigate(Routes.manualConsume(id)) },
                        onUpdateMember = { id, n, p, note -> workspaceViewModel.updateMemberInfo(id, n, p, note) },
                        onSetArchived = { id, archived -> workspaceViewModel.setMemberArchived(id, archived) },
                        onVoidTransaction = { txId -> workspaceViewModel.voidTransaction(txId) }
                    )
                }

                composable(Routes.BILLING_CONFIGS) {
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
                    arguments = listOf(navArgument("configId") { type = NavType.LongType; defaultValue = -1L })
                ) { entry ->
                    val cfgId = entry.arguments?.getLong("configId")?.takeIf { it > 0L }
                    val existing = cfgId?.let { id -> billingConfigs.firstOrNull { it.config.id == id } }
                    BillingConfigEditScreen(
                        existingConfig = existing,
                        onBack = { navController.popBackStack() },
                        onSave = { id, name, defaultCents, unitMinutes, isDefault, rules ->
                            workspaceViewModel.saveBillingConfig(
                                configId = id,
                                name = name,
                                defaultHourlyPriceCents = defaultCents,
                                billingUnitMinutes = unitMinutes,
                                isDefault = isDefault,
                                rules = rules
                            ) {
                                navController.popBackStack()
                            }
                        }
                    )
                }
            }
        }
    }
}

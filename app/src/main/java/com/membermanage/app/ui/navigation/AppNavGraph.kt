package com.membermanage.app.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.details.TransactionDetailsScreen
import com.membermanage.app.ui.members.AddMemberDialog
import com.membermanage.app.ui.members.MemberDetailScreen
import com.membermanage.app.ui.members.MembersScreen
import com.membermanage.app.ui.settings.BillingConfigEditScreen
import com.membermanage.app.ui.settings.BillingConfigsScreen
import com.membermanage.app.ui.settings.CustomerSourcesScreen
import com.membermanage.app.ui.settings.SettingsScreen
import com.membermanage.app.ui.summary.SummaryScreen
import com.membermanage.app.ui.theme.ExpenseOrange
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo

private object Routes {
    const val MEMBERS = "members"
    const val DETAILS = "details"
    const val SUMMARY = "summary"
    const val SETTINGS = "settings"
    const val PLAY_CONSUME = "play_consume?memberId={memberId}"
    const val RECHARGE = "recharge?memberId={memberId}"
    const val MANUAL_CONSUME = "manual_consume?memberId={memberId}"
    const val MEMBER_DETAIL = "member_detail/{memberId}"
    const val BILLING_CONFIGS = "billing_configs"
    const val BILLING_CONFIG_EDIT = "billing_config_edit?configId={configId}"
    const val CUSTOMER_SOURCES = "customer_sources"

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

@OptIn(ExperimentalMaterial3Api::class)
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
    val customerSources by workspaceViewModel.customerSources.collectAsStateWithLifecycle()
    val billingConfigs by workspaceViewModel.billingConfigs.collectAsStateWithLifecycle()
    val transactions by workspaceViewModel.transactions.collectAsStateWithLifecycle()
    val isSubmitting by workspaceViewModel.isSubmitting.collectAsStateWithLifecycle()

    var showQuickAddSheet by remember { mutableStateOf(false) }
    var showAddMemberDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        workspaceViewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute in setOf(Routes.MEMBERS, Routes.DETAILS, Routes.SUMMARY, Routes.SETTINGS)

    fun navigateToTab(route: String) {
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(Routes.SUMMARY) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                FiveSlotBottomDock(
                    currentRoute = currentRoute,
                    isQuickAddOpen = showQuickAddSheet,
                    onSelectTab = { route -> navigateToTab(route) },
                    onQuickAddClick = { showQuickAddSheet = true }
                )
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
                startDestination = Routes.SUMMARY,
                enterTransition = { fadeIn(tween(180)) },
                exitTransition = { fadeOut(tween(140)) }
            ) {
                composable(Routes.MEMBERS) {
                    MembersScreen(
                        members = members,
                        customerSources = customerSources,
                        onMemberClick = { memberId -> navController.navigate(Routes.memberDetail(memberId)) },
                        onQuickPlayConsume = { memberId -> navController.navigate(Routes.playConsume(memberId)) },
                        onQuickRecharge = { memberId -> navController.navigate(Routes.recharge(memberId)) },
                        onAddMember = { name, phone, note, initCents, source ->
                            workspaceViewModel.addMember(name, phone, note, initCents, source)
                        }
                    )
                }

                composable(Routes.DETAILS) {
                    TransactionDetailsScreen(
                        transactions = transactions,
                        onVoidTransaction = { txId -> workspaceViewModel.voidTransaction(txId) }
                    )
                }

                composable(Routes.SUMMARY) {
                    SummaryScreen(
                        account = account,
                        members = members,
                        transactions = transactions,
                        onMemberClick = { memberId -> navController.navigate(Routes.memberDetail(memberId)) },
                        onSwitchAccount = { workspaceViewModel.logout() }
                    )
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        account = account,
                        billingConfigs = billingConfigs,
                        customerSources = customerSources,
                        onNavigateToBillingConfigs = { navController.navigate(Routes.BILLING_CONFIGS) },
                        onNavigateToCustomerSources = { navController.navigate(Routes.CUSTOMER_SOURCES) },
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
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L }),
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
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
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L }),
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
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
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType; defaultValue = -1L }),
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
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
                    arguments = listOf(navArgument("memberId") { type = NavType.LongType }),
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
                ) { entry ->
                    val memberId = entry.arguments?.getLong("memberId") ?: -1L
                    val member = members.firstOrNull { it.id == memberId }
                    MemberDetailScreen(
                        member = member,
                        customerSources = customerSources,
                        allTransactions = transactions,
                        onBack = { navController.popBackStack() },
                        onPlayConsume = { id -> navController.navigate(Routes.playConsume(id)) },
                        onRecharge = { id -> navController.navigate(Routes.recharge(id)) },
                        onManualConsume = { id -> navController.navigate(Routes.manualConsume(id)) },
                        onUpdateMember = { id, n, p, note, src ->
                            workspaceViewModel.updateMemberInfo(id, n, p, note, src)
                        },
                        onSetArchived = { id, archived -> workspaceViewModel.setMemberArchived(id, archived) },
                        onVoidTransaction = { txId -> workspaceViewModel.voidTransaction(txId) }
                    )
                }

                composable(
                    route = Routes.BILLING_CONFIGS,
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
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
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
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

                composable(
                    route = Routes.CUSTOMER_SOURCES,
                    enterTransition = { slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(180)) }
                ) {
                    CustomerSourcesScreen(
                        sources = customerSources,
                        onBack = { navController.popBackStack() },
                        onAddSource = { name -> workspaceViewModel.addCustomerSource(name) },
                        onRenameSource = { id, name -> workspaceViewModel.renameCustomerSource(id, name) },
                        onDeleteSource = { id -> workspaceViewModel.deleteCustomerSource(id) }
                    )
                }
            }
        }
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
                Text(
                    text = "快捷记账",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Primary featured action: 游玩计费
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo)))
                        .clickable {
                            showQuickAddSheet = false
                            navController.navigate(Routes.playConsume())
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
            onDismiss = { showAddMemberDialog = false },
            onConfirm = { name, phone, note, initCents, source ->
                workspaceViewModel.addMember(name, phone, note, initCents, source)
                showAddMemberDialog = false
            }
        )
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

@Composable
private fun FiveSlotBottomDock(
    currentRoute: String?,
    isQuickAddOpen: Boolean,
    onSelectTab: (String) -> Unit,
    onQuickAddClick: () -> Unit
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
                    selected = currentRoute == Routes.MEMBERS,
                    onClick = { onSelectTab(Routes.MEMBERS) },
                    modifier = Modifier.weight(1f)
                )
                DockTabItem(
                    icon = Icons.Default.ReceiptLong,
                    label = "详情",
                    selected = currentRoute == Routes.DETAILS,
                    onClick = { onSelectTab(Routes.DETAILS) },
                    modifier = Modifier.weight(1f)
                )
                // Center elevated "+" action
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .scale(plusScale)
                            .shadow(6.dp, CircleShape, ambientColor = PrimaryBlue, spotColor = PrimaryBlue)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo)))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onQuickAddClick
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
                    selected = currentRoute == Routes.SUMMARY,
                    onClick = { onSelectTab(Routes.SUMMARY) },
                    modifier = Modifier.weight(1f)
                )
                DockTabItem(
                    icon = Icons.Default.Settings,
                    label = "配置",
                    selected = currentRoute == Routes.SETTINGS,
                    onClick = { onSelectTab(Routes.SETTINGS) },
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
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(180),
        label = "dockColor"
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor
        )
    }
}

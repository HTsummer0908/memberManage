package com.membermanage.app.ui.onboarding

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.membermanage.app.data.backup.BackupPreviewInfo
import com.membermanage.app.data.local.entity.AccountEntity
import com.membermanage.app.data.repository.RuleDraft
import com.membermanage.app.domain.billing.BillingCalculator
import com.membermanage.app.domain.onboarding.InitialAccountConfig
import com.membermanage.app.domain.onboarding.InitialBillingConfig
import com.membermanage.app.domain.onboarding.OnboardingBillingValidator
import com.membermanage.app.domain.onboarding.OnboardingDefaults
import com.membermanage.app.domain.onboarding.OnboardingTagHelper
import com.membermanage.app.ui.auth.AuthBackupImportDialog
import com.membermanage.app.ui.components.LedgerCard
import com.membermanage.app.ui.components.SegmentedPillBar
import com.membermanage.app.ui.components.WheelTimePickerDialog
import com.membermanage.app.ui.theme.ArrearsRed
import com.membermanage.app.ui.theme.IncomeGreen
import com.membermanage.app.ui.theme.PrimaryBlue
import com.membermanage.app.ui.theme.PrimaryIndigo
import com.membermanage.app.ui.theme.SecondaryTeal
import com.membermanage.app.util.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

private const val STEP_WELCOME = 0
private const val STEP_ACCOUNT = 1
private const val STEP_TAGS = 2
private const val STEP_BILLING = 3
private const val STEP_COMPLETE = 4

@Composable
fun WelcomeOnboardingScreen(
    existingAccounts: List<AccountEntity>,
    completedAccount: AccountEntity?,
    onSkipToAuth: () -> Unit,
    onCompleteAccountCreation: (
        username: String,
        password: String,
        displayName: String,
        passwordHint: String,
        initialConfig: InitialAccountConfig,
        onDone: () -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onEnterWorkspace: (accountId: Long, startTutorial: Boolean) -> Unit,
    onInspectBackup: (String) -> Result<BackupPreviewInfo>,
    onImportAsNewAccount: (
        rawJson: String,
        username: String,
        password: String,
        displayName: String,
        passwordHint: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onImportIntoExistingAccount: (
        accountId: Long,
        password: String,
        rawJson: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) -> Unit,
    onImportSuccessNotice: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentStep by rememberSaveable { mutableIntStateOf(STEP_WELCOME) }
    val activeStep = if (completedAccount != null) STEP_COMPLETE else currentStep

    // Draft Step 1: Account
    var username by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordHint by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var accountError by remember { mutableStateOf<String?>(null) }

    // Draft Step 2: Customer sources & game tags (empty by default per requirement)
    var selectedSources by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var selectedGames by rememberSaveable { mutableStateOf(ArrayList<String>()) }

    // Draft Step 3: Basic billing scheme
    var billingName by rememberSaveable { mutableStateOf(InitialBillingConfig.DEFAULT_CONFIG_NAME) }
    var defaultPriceText by rememberSaveable {
        mutableStateOf(Formatters.formatCentsInput(InitialBillingConfig.DEFAULT_HOURLY_PRICE_CENTS))
    }
    var billingUnitIndex by rememberSaveable { mutableIntStateOf(2) } // 30 minutes
    var enableSplitRules by rememberSaveable { mutableStateOf(false) }
    var dayStartMinute by rememberSaveable { mutableIntStateOf(9 * 60) }
    var dayEndMinute by rememberSaveable { mutableIntStateOf(18 * 60) }
    var dayPriceText by rememberSaveable { mutableStateOf("20") }
    var nightStartMinute by rememberSaveable { mutableIntStateOf(18 * 60) }
    var nightEndMinute by rememberSaveable { mutableIntStateOf(24 * 60) }
    var nightPriceText by rememberSaveable { mutableStateOf("30") }
    var billingError by remember { mutableStateOf<String?>(null) }
    var isSavingAccount by remember { mutableStateOf(false) }

    // Summary saved for completion screen
    var savedBillingSummary by rememberSaveable { mutableStateOf("") }
    var savedSourcesCount by rememberSaveable { mutableIntStateOf(0) }
    var savedGamesCount by rememberSaveable { mutableIntStateOf(0) }
    var savedSourcesPreview by rememberSaveable { mutableStateOf("") }
    var savedGamesPreview by rememberSaveable { mutableStateOf("") }

    // Backup restore states
    var pendingImportJson by remember { mutableStateOf<String?>(null) }
    var pendingPreview by remember { mutableStateOf<BackupPreviewInfo?>(null) }
    var fileLoadError by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            fileLoadError = null
            val readResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: throw IllegalStateException("无法读取文件")
                }
            }
            readResult
                .onSuccess { content ->
                    onInspectBackup(content)
                        .onSuccess { preview ->
                            pendingPreview = preview
                            pendingImportJson = content
                        }
                        .onFailure {
                            fileLoadError = "解析备份失败：${it.message ?: "格式无效"}"
                        }
                }
                .onFailure {
                    fileLoadError = "读取失败：${it.message ?: "未知错误"}"
                }
        }
    }

    // Intercept hardware back during setup steps; disable going back once account is created
    BackHandler(enabled = activeStep in STEP_ACCOUNT..STEP_BILLING && !isSavingAccount) {
        currentStep = (currentStep - 1).coerceAtLeast(STEP_WELCOME)
    }

    fun submitAccountWithConfig(billingConfig: InitialBillingConfig) {
        if (isSavingAccount) return
        val initialConfig = InitialAccountConfig.fromCustom(
            customerSources = selectedSources,
            gameTags = selectedGames,
            billingConfig = billingConfig
        )
        savedSourcesCount = initialConfig.customerSources.size
        savedGamesCount = initialConfig.gameTags.size
        savedSourcesPreview = initialConfig.customerSources.take(4).joinToString("、")
        savedGamesPreview = initialConfig.gameTags.take(4).joinToString("、")
        savedBillingSummary = buildBillingSummaryText(billingConfig)

        billingError = null
        isSavingAccount = true
        onCompleteAccountCreation(
            username,
            password,
            displayName,
            if (password.isNotEmpty()) passwordHint else "",
            initialConfig,
            {
                isSavingAccount = false
                currentStep = STEP_COMPLETE
            },
            { err ->
                isSavingAccount = false
                billingError = err
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Subtle ambient animated background glow
        AmbientOnboardingBackdrop(
            activeStep = activeStep,
            modifier = Modifier.fillMaxSize()
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top stepper bar for configuration steps 1..3
            AnimatedVisibility(
                visible = activeStep in STEP_ACCOUNT..STEP_BILLING,
                enter = fadeIn(tween(240)) + expandVertically(tween(260)),
                exit = fadeOut(tween(180)) + shrinkVertically(tween(220))
            ) {
                OnboardingStepHeader(
                    step = activeStep.coerceIn(STEP_ACCOUNT, STEP_BILLING),
                    canGoBack = !isSavingAccount,
                    onBack = { currentStep = (currentStep - 1).coerceAtLeast(STEP_WELCOME) },
                    onSkipAllToAuth = if (activeStep == STEP_ACCOUNT) onSkipToAuth else null
                )
            }

            AnimatedContent(
                targetState = activeStep,
                transitionSpec = {
                    val forward = targetState >= initialState
                    if (forward) {
                        (slideInHorizontally(
                            animationSpec = tween(320, easing = FastOutSlowInEasing)
                        ) { it / 3 } + fadeIn(tween(260)))
                            .togetherWith(
                                slideOutHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                                ) { -it / 4 } + fadeOut(tween(180))
                            )
                    } else {
                        (slideInHorizontally(
                            animationSpec = tween(320, easing = FastOutSlowInEasing)
                        ) { -it / 3 } + fadeIn(tween(260)))
                            .togetherWith(
                                slideOutHorizontally(
                                    animationSpec = tween(260, easing = FastOutSlowInEasing)
                                ) { it / 4 } + fadeOut(tween(180))
                            )
                    }.using(SizeTransform(clip = false))
                },
                label = "onboardingStepTransition",
                modifier = Modifier.weight(1f)
            ) { step ->
                when (step) {
                    STEP_WELCOME -> {
                        WelcomeHeroStep(
                            fileLoadError = fileLoadError,
                            onStartSetup = {
                                fileLoadError = null
                                currentStep = STEP_ACCOUNT
                            },
                            onRestoreBackup = {
                                fileLoadError = null
                                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            },
                            onSkipToAuth = onSkipToAuth
                        )
                    }

                    STEP_ACCOUNT -> {
                        AccountDraftStep(
                            username = username,
                            displayName = displayName,
                            password = password,
                            passwordHint = passwordHint,
                            showPassword = showPassword,
                            errorMessage = accountError,
                            onUsernameChange = {
                                username = it
                                accountError = null
                            },
                            onDisplayNameChange = { displayName = it },
                            onPasswordChange = {
                                password = it
                                accountError = null
                            },
                            onPasswordHintChange = { passwordHint = it },
                            onToggleShowPassword = { showPassword = !showPassword },
                            onNext = {
                                val trimmed = username.trim()
                                when {
                                    trimmed.length < 2 -> accountError = "用户名至少需要 2 个字符"
                                    existingAccounts.any { it.username == trimmed } ->
                                        accountError = "用户名「$trimmed」已存在"
                                    else -> {
                                        accountError = null
                                        currentStep = STEP_TAGS
                                    }
                                }
                            }
                        )
                    }

                    STEP_TAGS -> {
                        TagsSetupStep(
                            selectedSources = selectedSources,
                            selectedGames = selectedGames,
                            onUpdateSources = { selectedSources = ArrayList(it) },
                            onUpdateGames = { selectedGames = ArrayList(it) },
                            onNext = { currentStep = STEP_BILLING }
                        )
                    }

                    STEP_BILLING -> {
                        BillingSetupStep(
                            billingName = billingName,
                            defaultPriceText = defaultPriceText,
                            billingUnitIndex = billingUnitIndex,
                            enableSplitRules = enableSplitRules,
                            dayStartMinute = dayStartMinute,
                            dayEndMinute = dayEndMinute,
                            dayPriceText = dayPriceText,
                            nightStartMinute = nightStartMinute,
                            nightEndMinute = nightEndMinute,
                            nightPriceText = nightPriceText,
                            errorMessage = billingError,
                            isSubmitting = isSavingAccount,
                            onBillingNameChange = {
                                billingName = it
                                billingError = null
                            },
                            onDefaultPriceChange = {
                                defaultPriceText = it
                                billingError = null
                            },
                            onBillingUnitSelect = {
                                billingUnitIndex = it
                                billingError = null
                            },
                            onToggleSplitRules = {
                                enableSplitRules = it
                                billingError = null
                            },
                            onDayStartChange = {
                                dayStartMinute = it
                                billingError = null
                            },
                            onDayEndChange = {
                                dayEndMinute = it
                                billingError = null
                            },
                            onDayPriceChange = {
                                dayPriceText = it
                                billingError = null
                            },
                            onNightStartChange = {
                                nightStartMinute = it
                                billingError = null
                            },
                            onNightEndChange = {
                                nightEndMinute = it
                                billingError = null
                            },
                            onNightPriceChange = {
                                nightPriceText = it
                                billingError = null
                            },
                            onUseDefaultAndFinish = {
                                submitAccountWithConfig(InitialBillingConfig())
                            },
                            onFinish = {
                                val defaultCents = Formatters.parseYuanToCents(defaultPriceText)
                                if (defaultCents == null || defaultCents < 0L) {
                                    billingError = "请输入有效的默认小时单价（如 20 或 25.5）"
                                    return@BillingSetupStep
                                }
                                val unitMinutes = InitialBillingConfig.SUPPORTED_BILLING_UNITS
                                    .getOrElse(billingUnitIndex) { 30 }
                                val rules = if (enableSplitRules) {
                                    val dayCents = Formatters.parseYuanToCents(dayPriceText)
                                    val nightCents = Formatters.parseYuanToCents(nightPriceText)
                                    if (dayCents == null || dayCents < 0L) {
                                        billingError = "请输入有效的日场小时单价"
                                        return@BillingSetupStep
                                    }
                                    if (nightCents == null || nightCents < 0L) {
                                        billingError = "请输入有效的晚场小时单价"
                                        return@BillingSetupStep
                                    }
                                    listOf(
                                        RuleDraft(
                                            label = "日场",
                                            startMinuteOfDay = dayStartMinute,
                                            endMinuteOfDay = dayEndMinute,
                                            hourlyPriceCents = dayCents
                                        ),
                                        RuleDraft(
                                            label = "晚场",
                                            startMinuteOfDay = nightStartMinute,
                                            endMinuteOfDay = nightEndMinute,
                                            hourlyPriceCents = nightCents
                                        )
                                    )
                                } else {
                                    emptyList()
                                }
                                val cfg = InitialBillingConfig(
                                    name = billingName.trim().ifEmpty { InitialBillingConfig.DEFAULT_CONFIG_NAME },
                                    defaultHourlyPriceCents = defaultCents,
                                    billingUnitMinutes = unitMinutes,
                                    rules = rules
                                )
                                val validationErr = OnboardingBillingValidator.validate(cfg)
                                if (validationErr != null) {
                                    billingError = validationErr
                                    return@BillingSetupStep
                                }
                                submitAccountWithConfig(cfg)
                            }
                        )
                    }

                    else -> {
                        val acc = completedAccount
                        OnboardingCompleteStep(
                            accountDisplayName = acc?.displayName ?: displayName.trim().ifEmpty { username.trim() },
                            accountUsername = acc?.username ?: username.trim(),
                            sourcesCount = savedSourcesCount,
                            sourcesPreview = savedSourcesPreview,
                            gamesCount = savedGamesCount,
                            gamesPreview = savedGamesPreview,
                            billingSummary = savedBillingSummary.ifBlank {
                                buildBillingSummaryText(InitialBillingConfig())
                            },
                            onStartTutorial = {
                                if (acc != null) onEnterWorkspace(acc.id, true)
                            },
                            onEnterDirectly = {
                                if (acc != null) onEnterWorkspace(acc.id, false)
                            }
                        )
                    }
                }
            }
        }
    }

    val rawJson = pendingImportJson
    val preview = pendingPreview
    if (rawJson != null && preview != null) {
        AuthBackupImportDialog(
            preview = preview,
            existingAccounts = existingAccounts,
            onDismiss = {
                pendingImportJson = null
                pendingPreview = null
            },
            onConfirmCreateAccount = { targetUser, targetPwd, targetDisplay, targetHint, setLoading, setError ->
                onImportAsNewAccount(
                    rawJson,
                    targetUser,
                    targetPwd,
                    targetDisplay,
                    targetHint,
                    { successMsg ->
                        setLoading(false)
                        pendingImportJson = null
                        pendingPreview = null
                        onImportSuccessNotice(successMsg)
                    },
                    { errMsg ->
                        setLoading(false)
                        setError(errMsg)
                    }
                )
            },
            onConfirmOverwriteExisting = { targetAccountId, verifyPwd, setLoading, setError ->
                onImportIntoExistingAccount(
                    targetAccountId,
                    verifyPwd,
                    rawJson,
                    { successMsg ->
                        setLoading(false)
                        pendingImportJson = null
                        pendingPreview = null
                        onImportSuccessNotice(successMsg)
                    },
                    { errMsg ->
                        setLoading(false)
                        setError(errMsg)
                    }
                )
            }
        )
    }
}

@Composable
private fun AmbientOnboardingBackdrop(
    activeStep: Int,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "onboardingGlow")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowDrift"
    )
    val accentShift by animateFloatAsState(
        targetValue = activeStep.toFloat() / 4f,
        animationSpec = tween(durationMillis = 600, easing = FastOutSlowInEasing),
        label = "accentShift"
    )

    val topGlow = PrimaryBlue.copy(alpha = 0.13f)
    val secondaryGlow = SecondaryTeal.copy(alpha = 0.10f)
    val indigoGlow = PrimaryIndigo.copy(alpha = 0.08f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val r1 = w * 0.72f
        val r2 = w * 0.58f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(topGlow, Color.Transparent),
                center = Offset(
                    x = w * (0.20f + 0.45f * accentShift + 0.06f * drift),
                    y = h * (0.10f + 0.03f * drift)
                ),
                radius = r1
            ),
            radius = r1,
            center = Offset(
                x = w * (0.20f + 0.45f * accentShift + 0.06f * drift),
                y = h * (0.10f + 0.03f * drift)
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    if (activeStep == STEP_COMPLETE) secondaryGlow else indigoGlow,
                    Color.Transparent
                ),
                center = Offset(
                    x = w * (0.88f - 0.18f * accentShift - 0.05f * drift),
                    y = h * (0.34f + 0.05f * drift)
                ),
                radius = r2
            ),
            radius = r2,
            center = Offset(
                x = w * (0.88f - 0.18f * accentShift - 0.05f * drift),
                y = h * (0.34f + 0.05f * drift)
            )
        )
    }
}

@Composable
private fun OnboardingStepHeader(
    step: Int,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onSkipAllToAuth: (() -> Unit)?
) {
    val progress by animateFloatAsState(
        targetValue = step.toFloat() / 3f,
        animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        label = "stepProgress"
    )
    val labels = listOf("创建账号", "来源与游戏", "计费方案")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                enabled = canGoBack
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "上一步"
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "初始化配置 · $step/3",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = labels.getOrElse(step - 1) { "" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onSkipAllToAuth != null) {
                TextButton(onClick = onSkipAllToAuth) {
                    Text("直接注册")
                }
            } else {
                Spacer(modifier = Modifier.width(64.dp))
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(Brush.horizontalGradient(listOf(PrimaryBlue, PrimaryIndigo)))
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            labels.forEachIndexed { idx, label ->
                val itemStep = idx + 1
                val isDone = itemStep < step
                val isCurrent = itemStep == step
                val dotColor by animateColorAsState(
                    targetValue = when {
                        isDone -> IncomeGreen
                        isCurrent -> PrimaryBlue
                        else -> MaterialTheme.colorScheme.outline
                    },
                    animationSpec = tween(250),
                    label = "stepDotColor"
                )
                val textColor by animateColorAsState(
                    targetValue = when {
                        isDone -> IncomeGreen
                        isCurrent -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    animationSpec = tween(250),
                    label = "stepLabelColor"
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isDone) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (isCurrent) 1f else 0.6f))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = textColor
                    )
                }
            }
        }
    }
}

@Composable
private fun StaggeredEntrance(
    visible: Boolean,
    delayMs: Int,
    offsetY: Float = 26f,
    content: @Composable () -> Unit
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            delay(delayMs.toLong())
            shown = true
        }
    }
    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "staggerAlpha"
    )
    val translateY by animateFloatAsState(
        targetValue = if (shown) 0f else offsetY,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "staggerY"
    )
    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha
            this.translationY = translateY
        }
    ) {
        content()
    }
}

@Composable
private fun WelcomeHeroStep(
    fileLoadError: String?,
    onStartSetup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onSkipToAuth: () -> Unit
) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }

    val infinite = rememberInfiniteTransition(label = "heroFloat")
    val floatY by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroFloatY"
    )
    val haloScale by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "heroHaloScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        StaggeredEntrance(visible = entered, delayMs = 40, offsetY = 20f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(124.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .graphicsLayer {
                            scaleX = haloScale
                            scaleY = haloScale
                        }
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(PrimaryBlue.copy(alpha = 0.22f), Color.Transparent)
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .graphicsLayer { translationY = floatY }
                        .shadow(
                            elevation = 14.dp,
                            shape = RoundedCornerShape(26.dp),
                            ambientColor = PrimaryBlue,
                            spotColor = PrimaryIndigo
                        )
                        .clip(RoundedCornerShape(26.dp))
                        .background(Brush.linearGradient(listOf(PrimaryBlue, PrimaryIndigo))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        StaggeredEntrance(visible = entered, delayMs = 140) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "欢迎使用会员记账本",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "花半分钟完成基础配置，\n打开就能按您自己的店铺规则轻松记账",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        StaggeredEntrance(visible = entered, delayMs = 240) {
            LedgerCard {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    WelcomeFeatureRow(
                        icon = Icons.Default.CloudOff,
                        tint = SecondaryTeal,
                        title = "100% 离线本地存储",
                        subtitle = "核心数据仅存于您的设备，无网络也可流畅记账"
                    )
                    WelcomeFeatureRow(
                        icon = Icons.Default.Timer,
                        tint = PrimaryBlue,
                        title = "灵活分段计费与附加项",
                        subtitle = "支持跨午夜时段、按粒度向上取整与叠加加收"
                    )
                    WelcomeFeatureRow(
                        icon = Icons.Default.BarChart,
                        tint = PrimaryIndigo,
                        title = "会员 / 散客与经营统计",
                        subtitle = "储值余额与现结分开核算，自动汇总回头客"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        StaggeredEntrance(visible = entered, delayMs = 340) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onStartSetup,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text(
                        text = "开始初始化设置",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                LedgerCard(onClick = onRestoreBackup) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = PrimaryBlue.copy(alpha = 0.1f),
                            shape = CircleShape,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Upload,
                                    contentDescription = null,
                                    tint = PrimaryBlue,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "从 JSON 备份恢复",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "换设备老用户可直接导入，跳过初始化配置",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!fileLoadError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = fileLoadError,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                TextButton(onClick = onSkipToAuth) {
                    Text(
                        text = "跳过引导，使用默认配置直接注册",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun WelcomeFeatureRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = tint.copy(alpha = 0.12f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccountDraftStep(
    username: String,
    displayName: String,
    password: String,
    passwordHint: String,
    showPassword: Boolean,
    errorMessage: String?,
    onUsernameChange: (String) -> Unit,
    onDisplayNameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onPasswordHintChange: (String) -> Unit,
    onToggleShowPassword: () -> Unit,
    onNext: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "先创建您的本地账本",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "数据仅保存在本机，后续也可创建多个互相隔离的账本。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            LedgerCard(animateSize = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = username,
                        onValueChange = onUsernameChange,
                        label = { Text("用户名 *") },
                        placeholder = { Text("至少 2 个字符，如 shop01") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = onDisplayNameChange,
                        label = { Text("账本名称（选填）") },
                        placeholder = { Text("不填则默认与用户名相同，如「晚风桌游店」") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = onPasswordChange,
                        label = { Text("登录密码（选填，默认免密）") },
                        placeholder = { Text("留空则直接免密进入，后续随时可开启") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (password.isNotEmpty()) ImeAction.Next else ImeAction.Done
                        ),
                        trailingIcon = {
                            IconButton(onClick = onToggleShowPassword) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "隐藏密码" else "显示密码"
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    AnimatedVisibility(
                        visible = password.isNotEmpty(),
                        enter = expandVertically(tween(240)) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(200)) + fadeOut(tween(150))
                    ) {
                        OutlinedTextField(
                            value = passwordHint,
                            onValueChange = onPasswordHintChange,
                            label = { Text("密码提示信息（选填）") },
                            placeholder = { Text("例如：常用尾号 / 纪念日，防止遗忘") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    AnimatedVisibility(
                        visible = password.isEmpty(),
                        enter = fadeIn(tween(200)),
                        exit = fadeOut(tween(140))
                    ) {
                        Surface(
                            color = SecondaryTeal.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LockOpen,
                                    contentDescription = null,
                                    tint = SecondaryTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "未设置密码时下次打开可免密直进，也可在设置中随时添加密码。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryTeal
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }

        BottomActionBar {
            Button(
                onClick = onNext,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text("下一步：来源与游戏", fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun TagsSetupStep(
    selectedSources: List<String>,
    selectedGames: List<String>,
    onUpdateSources: (List<String>) -> Unit,
    onUpdateGames: (List<String>) -> Unit,
    onNext: () -> Unit
) {
    val allEmpty = selectedSources.isEmpty() && selectedGames.isEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "配置常用渠道与游戏",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "按您门店的真实业务勾选或添加，不会强塞用不到的默认选项。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            InfoHintBanner(
                text = "默认不勾选任何项，您可自行点选常用标签或输入自定义名称；也可暂时留空，进入后随时在「配置」中增删修改。"
            )

            TagSelectorCard(
                icon = Icons.Default.Label,
                iconTint = SecondaryTeal,
                title = "常用客户来源",
                placeholder = "输入自定义来源，如：抖音 / 线下自然客",
                suggestedTags = OnboardingDefaults.SUGGESTED_CUSTOMER_SOURCES,
                selectedTags = selectedSources,
                onUpdateTags = onUpdateSources
            )

            TagSelectorCard(
                icon = Icons.Default.SportsEsports,
                iconTint = PrimaryIndigo,
                title = "常玩游戏标签",
                placeholder = "输入自定义游戏，如：CS2 / 桌游",
                suggestedTags = OnboardingDefaults.SUGGESTED_GAME_TAGS,
                selectedTags = selectedGames,
                onUpdateTags = onUpdateGames
            )

            Spacer(modifier = Modifier.height(10.dp))
        }

        BottomActionBar {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (allEmpty) {
                    OutlinedButton(
                        onClick = onNext,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(0.42f)
                            .height(50.dp)
                    ) {
                        Text("暂不配置")
                    }
                }
                Button(
                    onClick = onNext,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(if (allEmpty) 0.58f else 1f)
                        .height(50.dp)
                ) {
                    Text("下一步：计费方案", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagSelectorCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    placeholder: String,
    suggestedTags: List<String>,
    selectedTags: List<String>,
    onUpdateTags: (List<String>) -> Unit
) {
    var input by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    val customTags = remember(selectedTags, suggestedTags) {
        selectedTags.filter { tag -> suggestedTags.none { it.equals(tag, ignoreCase = true) } }
    }

    fun tryAddCustom() {
        OnboardingTagHelper.addTag(selectedTags, input)
            .onSuccess { updated ->
                onUpdateTags(updated)
                input = ""
                inputError = null
            }
            .onFailure { err ->
                inputError = err.message
            }
    }

    LedgerCard(animateSize = true) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        color = iconTint.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                val badgeBg by animateColorAsState(
                    targetValue = if (selectedTags.isNotEmpty()) iconTint.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    animationSpec = tween(220),
                    label = "tagCountBg"
                )
                val badgeFg by animateColorAsState(
                    targetValue = if (selectedTags.isNotEmpty()) iconTint
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(220),
                    label = "tagCountFg"
                )
                Surface(color = badgeBg, shape = RoundedCornerShape(999.dp)) {
                    Text(
                        text = if (selectedTags.isEmpty()) "未选择" else "已选 ${selectedTags.size} 项",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        inputError = null
                    },
                    placeholder = {
                        Text(
                            text = placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { tryAddCustom() }),
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    color = if (input.isNotBlank()) iconTint else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { tryAddCustom() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "添加",
                            tint = if (input.isNotBlank()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            AnimatedVisibility(visible = !inputError.isNullOrBlank()) {
                Text(
                    text = inputError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            AnimatedVisibility(
                visible = customTags.isNotEmpty(),
                enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "自定义已添加（点击可移除）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        customTags.forEach { tag ->
                            Surface(
                                color = iconTint.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, iconTint.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        onUpdateTags(OnboardingTagHelper.removeTag(selectedTags, tag))
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = tag,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = iconTint,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "移除",
                                        tint = iconTint,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "常用推荐（点击可选中 / 取消）",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestedTags.forEach { tag ->
                    val selected = selectedTags.any { it.equals(tag, ignoreCase = true) }
                    AnimatedSelectableTagChip(
                        label = tag,
                        selected = selected,
                        accentColor = iconTint,
                        onClick = {
                            onUpdateTags(OnboardingTagHelper.toggleTag(selectedTags, tag))
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AnimatedSelectableTagChip(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "chipScale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        animationSpec = tween(200),
        label = "chipBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor else MaterialTheme.colorScheme.outline,
        animationSpec = tween(200),
        label = "chipBorder"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(200),
        label = "chipText"
    )

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(if (selected) 1.4.dp else 1.dp, borderColor),
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy)) + fadeIn(tween(140)),
                exit = scaleOut(tween(120)) + fadeOut(tween(100))
            ) {
                Row {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
private fun BillingSetupStep(
    billingName: String,
    defaultPriceText: String,
    billingUnitIndex: Int,
    enableSplitRules: Boolean,
    dayStartMinute: Int,
    dayEndMinute: Int,
    dayPriceText: String,
    nightStartMinute: Int,
    nightEndMinute: Int,
    nightPriceText: String,
    errorMessage: String?,
    isSubmitting: Boolean,
    onBillingNameChange: (String) -> Unit,
    onDefaultPriceChange: (String) -> Unit,
    onBillingUnitSelect: (Int) -> Unit,
    onToggleSplitRules: (Boolean) -> Unit,
    onDayStartChange: (Int) -> Unit,
    onDayEndChange: (Int) -> Unit,
    onDayPriceChange: (String) -> Unit,
    onNightStartChange: (Int) -> Unit,
    onNightEndChange: (Int) -> Unit,
    onNightPriceChange: (String) -> Unit,
    onUseDefaultAndFinish: () -> Unit,
    onFinish: () -> Unit
) {
    var pickingSlot by remember { mutableStateOf<String?>(null) }

    val unitMinutes = InitialBillingConfig.SUPPORTED_BILLING_UNITS.getOrElse(billingUnitIndex) { 30 }
    val previewName = billingName.trim().ifEmpty { InitialBillingConfig.DEFAULT_CONFIG_NAME }
    val previewDefault = Formatters.parseYuanToCents(defaultPriceText)
    val previewDay = Formatters.parseYuanToCents(dayPriceText)
    val previewNight = Formatters.parseYuanToCents(nightPriceText)

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "设置基础计费方案",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "系统需要保留至少一套计费方案用于游玩计时自动算费。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            InfoHintBanner(
                text = "您可自行调整单价、取整粒度或分时段定价，也可直接点「跳过用默认」；后续可随时在「配置 → 计费方案」中添加多套方案及空调/夜场等附加项。"
            )

            // Live animated preview card
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.Transparent,
                border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.linearGradient(
                            listOf(
                                PrimaryBlue.copy(alpha = 0.12f),
                                PrimaryIndigo.copy(alpha = 0.08f)
                            )
                        ),
                        shape = RoundedCornerShape(18.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "实时预览 · $previewName",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlue
                    )
                    Text(
                        text = if (enableSplitRules) {
                            val d = previewDay?.let { Formatters.formatCents(it) } ?: "—"
                            val n = previewNight?.let { Formatters.formatCents(it) } ?: "—"
                            "日场 ${BillingCalculator.formatMinute(dayStartMinute)}~${BillingCalculator.formatMinute(dayEndMinute)} $d/h · 晚场 ${BillingCalculator.formatMinute(nightStartMinute)}~${BillingCalculator.formatMinute(nightEndMinute)} $n/h"
                        } else {
                            val p = previewDefault?.let { Formatters.formatCents(it) } ?: "—"
                            "统一单价 $p / 小时"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = Formatters.formatBillingUnit(unitMinutes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            LedgerCard(animateSize = true) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OutlinedTextField(
                        value = billingName,
                        onValueChange = onBillingNameChange,
                        label = { Text("方案名称") },
                        placeholder = { Text(InitialBillingConfig.DEFAULT_CONFIG_NAME) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = defaultPriceText,
                        onValueChange = onDefaultPriceChange,
                        label = {
                            Text(if (enableSplitRules) "未覆盖时段兜底单价（元/小时）" else "小时单价（元/小时）")
                        },
                        placeholder = { Text("例如：20 或 25.5") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "计费取整粒度",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        SegmentedPillBar(
                            options = listOf("1分钟", "15分钟", "30分钟", "60分钟"),
                            selectedIndex = billingUnitIndex,
                            onSelect = onBillingUnitSelect
                        )
                    }

                    // Whole row tappable for switch ergonomics
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onToggleSplitRules(!enableSplitRules) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "启用分时段定价（日场 / 晚场）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "不同时间段可设置不同小时单价，支持跨午夜",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = enableSplitRules,
                            onCheckedChange = onToggleSplitRules
                        )
                    }

                    AnimatedVisibility(
                        visible = enableSplitRules,
                        enter = expandVertically(tween(260)) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(220)) + fadeOut(tween(150))
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            SplitRuleEditorRow(
                                label = "日场",
                                startMinute = dayStartMinute,
                                endMinute = dayEndMinute,
                                priceText = dayPriceText,
                                onPickStart = { pickingSlot = "dayStart" },
                                onPickEnd = { pickingSlot = "dayEnd" },
                                onPriceChange = onDayPriceChange
                            )
                            SplitRuleEditorRow(
                                label = "晚场",
                                startMinute = nightStartMinute,
                                endMinute = nightEndMinute,
                                priceText = nightPriceText,
                                onPickStart = { pickingSlot = "nightStart" },
                                onPickEnd = { pickingSlot = "nightEnd" },
                                onPriceChange = onNightPriceChange
                            )
                        }
                    }

                    AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ArrearsRed
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        BottomActionBar {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onUseDefaultAndFinish,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.42f)
                        .height(50.dp)
                ) {
                    Text("跳过用默认", maxLines = 1)
                }
                Button(
                    onClick = onFinish,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.58f)
                        .height(50.dp)
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("创建中...")
                    } else {
                        Text("完成初始化", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    when (pickingSlot) {
        "dayStart" -> {
            val safe = dayStartMinute.coerceIn(0, 1439)
            WheelTimePickerDialog(
                initialTime = LocalTime.of(safe / 60, safe % 60),
                title = "日场开始时间",
                onDismiss = { pickingSlot = null },
                onConfirm = { t ->
                    onDayStartChange(t.hour * 60 + t.minute)
                    pickingSlot = null
                }
            )
        }
        "dayEnd" -> {
            val safe = (dayEndMinute % 1440).coerceIn(0, 1439)
            WheelTimePickerDialog(
                initialTime = LocalTime.of(safe / 60, safe % 60),
                title = "日场结束时间",
                onDismiss = { pickingSlot = null },
                onConfirm = { t ->
                    val m = t.hour * 60 + t.minute
                    onDayEndChange(if (m == 0) 24 * 60 else m)
                    pickingSlot = null
                }
            )
        }
        "nightStart" -> {
            val safe = nightStartMinute.coerceIn(0, 1439)
            WheelTimePickerDialog(
                initialTime = LocalTime.of(safe / 60, safe % 60),
                title = "晚场开始时间",
                onDismiss = { pickingSlot = null },
                onConfirm = { t ->
                    onNightStartChange(t.hour * 60 + t.minute)
                    pickingSlot = null
                }
            )
        }
        "nightEnd" -> {
            val safe = (nightEndMinute % 1440).coerceIn(0, 1439)
            WheelTimePickerDialog(
                initialTime = LocalTime.of(safe / 60, safe % 60),
                title = "晚场结束时间",
                onDismiss = { pickingSlot = null },
                onConfirm = { t ->
                    val m = t.hour * 60 + t.minute
                    onNightEndChange(if (m == 0) 24 * 60 else m)
                    pickingSlot = null
                }
            )
        }
    }
}

@Composable
private fun SplitRuleEditorRow(
    label: String,
    startMinute: Int,
    endMinute: Int,
    priceText: String,
    onPickStart: () -> Unit,
    onPickEnd: () -> Unit,
    onPriceChange: (String) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimePillButton(
                    text = BillingCalculator.formatMinute(startMinute),
                    onClick = onPickStart,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "~",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TimePillButton(
                    text = BillingCalculator.formatMinute(endMinute),
                    onClick = onPickEnd,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = onPriceChange,
                    label = { Text("元/时") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.width(96.dp)
                )
            }
        }
    }
}

@Composable
private fun TimePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun OnboardingCompleteStep(
    accountDisplayName: String,
    accountUsername: String,
    sourcesCount: Int,
    sourcesPreview: String,
    gamesCount: Int,
    gamesPreview: String,
    billingSummary: String,
    onStartTutorial: () -> Unit,
    onEnterDirectly: () -> Unit
) {
    val badgeScale = remember { Animatable(0.35f) }
    var entered by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        entered = true
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    val infinite = rememberInfiniteTransition(label = "completeHalo")
    val ringScale by infinite.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "completeRingScale"
    )
    val ringAlpha by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "completeRingAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(22.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(124.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .graphicsLayer {
                        scaleX = ringScale
                        scaleY = ringScale
                        alpha = ringAlpha
                    }
                    .clip(CircleShape)
                    .background(IncomeGreen)
            )
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                    }
                    .border(3.dp, Color.White.copy(alpha = 0.55f), CircleShape)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(SecondaryTeal, IncomeGreen))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        StaggeredEntrance(visible = entered, delayMs = 120) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "初始化配置已完成",
                    style = MaterialTheme.typography.labelLarge,
                    color = IncomeGreen,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "欢迎使用，需要开始教程吗？",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "（后续可在设置中随时进入教程）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        StaggeredEntrance(visible = entered, delayMs = 240) {
            LedgerCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "本次已为您准备好",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    SummaryItemRow(
                        label = "账本账号",
                        value = "$accountDisplayName ($accountUsername)"
                    )
                    SummaryItemRow(
                        label = "客户来源",
                        value = if (sourcesCount > 0) {
                            val suffix = if (sourcesCount > 4) " 等" else ""
                            "已添加 $sourcesCount 项（$sourcesPreview$suffix）"
                        } else {
                            "暂未配置，可随时在「配置」中添加"
                        }
                    )
                    SummaryItemRow(
                        label = "常玩游戏",
                        value = if (gamesCount > 0) {
                            val suffix = if (gamesCount > 4) " 等" else ""
                            "已添加 $gamesCount 项（$gamesPreview$suffix）"
                        } else {
                            "暂未配置，可随时在「配置」中添加"
                        }
                    )
                    SummaryItemRow(
                        label = "计费方案",
                        value = billingSummary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        StaggeredEntrance(visible = entered, delayMs = 340) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onStartTutorial,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "开始教程",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = onEnterDirectly,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = "直接进入账本",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryItemRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(68.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun InfoHintBanner(text: String) {
    Surface(
        color = PrimaryBlue.copy(alpha = 0.08f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Lightbulb,
                contentDescription = null,
                tint = PrimaryBlue,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun BottomActionBar(content: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            content()
        }
    }
}

private fun buildBillingSummaryText(config: InitialBillingConfig): String {
    val name = config.name.trim().ifEmpty { InitialBillingConfig.DEFAULT_CONFIG_NAME }
    val unit = Formatters.formatBillingUnit(config.billingUnitMinutes)
    return if (config.rules.isEmpty()) {
        "$name · ${Formatters.formatCents(config.defaultHourlyPriceCents)}/时 · $unit"
    } else {
        val segs = config.rules.joinToString(" / ") {
            "${it.label} ${Formatters.formatCents(it.hourlyPriceCents)}/时"
        }
        "$name · $segs · $unit"
    }
}

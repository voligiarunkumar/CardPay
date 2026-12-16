package com.example

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.audio.PaymentSoundEffect
import com.example.domain.audio.PaymentSoundPlayer
import com.example.domain.model.PaymentApp
import com.example.domain.payment.PaymentAppLauncher
import com.example.notifications.NotificationHelper
import android.provider.Settings
import com.example.notifications.BankNotificationListenerService
import com.example.ui.CardPayViewModel
import com.example.ui.CardPayViewModelFactory
import com.example.ui.MerchantScannerUiState
import com.example.ui.UiEvent
import com.example.ui.components.AddEditCardDialog
import com.example.ui.components.AddMonthlyStatementDialog
import com.example.ui.components.CardPayLaunchOverlay
import com.example.ui.components.EditDueScheduleDialog
import com.example.ui.components.ImportStatementDialog
import com.example.ui.components.PayNowReturnConfirmDialog
import com.example.ui.components.RecordPaymentDialog
import com.example.ui.screens.CardDetailScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.MccDirectoryScreen
import com.example.ui.screens.MerchantIdentificationScreen
import com.example.ui.screens.MerchantQrScannerScreen
import com.example.ui.screens.MyCardsScreen
import com.example.ui.screens.PayNowScreen
import com.example.ui.screens.PaymentsHistoryScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CardPayTheme
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val CARDS = "cards"
    const val PAYMENTS = "payments"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"
    const val PAY_NOW = "pay_now/{billId}"
    const val CARD_DETAIL = "card_detail/{cardId}"
    const val QR_SCANNER = "qr_scanner"
    const val MERCHANT_DETAIL = "merchant_detail"
    const val MCC_DIRECTORY = "mcc_directory"

    fun payNow(billId: Long) = "pay_now/$billId"
    fun cardDetail(cardId: Long) = "card_detail/$cardId"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val bottomNavTabs = listOf(
    BottomNavTab(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavTab(Routes.CARDS, "My Cards", Icons.Filled.CreditCard, Icons.Outlined.CreditCard),
    BottomNavTab(Routes.PAYMENTS, "Payments", Icons.AutoMirrored.Filled.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong),
    BottomNavTab(Routes.REPORTS, "Reports", Icons.Filled.BarChart, Icons.Outlined.BarChart),
    BottomNavTab(Routes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {
    private var sharedAlertState = mutableStateOf<String?>(null)
    private var deepLinkCardIdState = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractIntentExtras(intent)

        val app = application as CardPayApplication
        val factory = CardPayViewModelFactory(
            repository = app.repository,
            preferencesRepository = app.preferencesRepository,
            backupManager = app.encryptedBackupManager
        )

        setContent {
            val viewModel: CardPayViewModel = viewModel(factory = factory)
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            var showLaunchAnimation by rememberSaveable { mutableStateOf(true) }

            CardPayTheme(darkTheme = uiState.settings.darkModeEnabled) {
                Box(modifier = Modifier.fillMaxSize()) {
                    CardPayRootApp(
                        viewModel = viewModel,
                        incomingSharedText = sharedAlertState.value,
                        onConsumeSharedText = { sharedAlertState.value = null },
                        deepLinkCardId = deepLinkCardIdState.value,
                        onConsumeDeepLinkCardId = { deepLinkCardIdState.value = null }
                    )
                    CardPayLaunchOverlay(
                        visible = showLaunchAnimation,
                        onFinished = { showLaunchAnimation = false }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIntentExtras(intent)
    }

    private fun extractIntentExtras(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) {
                sharedAlertState.value = text
            }
        }
        val extraCardId = intent?.getLongExtra("extra_card_id", -1L) ?: -1L
        if (extraCardId > 0L) {
            deepLinkCardIdState.value = extraCardId
        }
    }
}

@Composable
fun CardPayRootApp(
    viewModel: CardPayViewModel,
    incomingSharedText: String? = null,
    onConsumeSharedText: () -> Unit = {},
    deepLinkCardId: Long? = null,
    onConsumeDeepLinkCardId: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val confirmSuccessDraft by viewModel.confirmSuccessDraft.collectAsStateWithLifecycle()
    val scannerState by viewModel.scannerState.collectAsStateWithLifecycle()
    val mccMappings by viewModel.mccMappings.collectAsStateWithLifecycle()
    val qrScanHistory by viewModel.qrScanHistory.collectAsStateWithLifecycle()
    val notificationActivity by viewModel.notificationActivity.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    // Lifecycle resume tracking so returning from external payment app prompts confirmation
    var isAppForegrounded by remember { mutableStateOf(true) }
    var showPayReturnPrompt by remember { mutableStateOf(false) }
    var notificationAccessEnabled by remember {
        mutableStateOf(BankNotificationListenerService.isEnabled(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, uiState.pendingPayNowSession) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isAppForegrounded = true
                    notificationAccessEnabled = BankNotificationListenerService.isEnabled(context)
                    if (notificationAccessEnabled) {
                        BankNotificationListenerService.requestRebindIfEnabled(context)
                    }
                    if (uiState.pendingPayNowSession != null) {
                        showPayReturnPrompt = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isAppForegrounded = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Modal state
    var showAddCardDialog by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var editingDueScheduleCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var statementDialogCard by remember { mutableStateOf<CreditCardEntity?>(null) }
    var showImportAlertDialog by remember { mutableStateOf(false) }
    var importInitialText by remember { mutableStateOf("") }

    LaunchedEffect(incomingSharedText) {
        if (!incomingSharedText.isNullOrBlank()) {
            importInitialText = incomingSharedText
            showImportAlertDialog = true
            onConsumeSharedText()
        }
    }

    LaunchedEffect(deepLinkCardId) {
        if (deepLinkCardId != null && deepLinkCardId > 0L) {
            navController.navigate(Routes.cardDetail(deepLinkCardId)) {
                launchSingleTop = true
            }
            onConsumeDeepLinkCardId()
        }
    }

    var showRecordPaymentDialog by remember { mutableStateOf(false) }
    var recordPaymentInitialBillId by remember { mutableStateOf<Long?>(null) }
    var recordPaymentInitialAmount by remember { mutableStateOf<Double?>(null) }
    var recordPaymentInitialApp by remember { mutableStateOf<PaymentApp?>(null) }

    var manualGuideDialog by remember { mutableStateOf<UiEvent.ShowManualPaymentGuide?>(null) }
    var notInstalledDialog by remember { mutableStateOf<UiEvent.ShowAppNotInstalled?>(null) }

    // Zero-permission Photo Picker for payment screenshots
    var pendingScreenshotCallback by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingScreenshotCallback?.invoke(uri.toString())
        }
        pendingScreenshotCallback = null
    }

    // Runtime notification permission launcher (Android 13+)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.setNotificationsEnabled(context, granted)
        if (!granted) {
            coroutineScope.launch {
                snackbarHostState.showSnackbar("Notification permission denied. Reminders won't appear in status bar.")
            }
        }
    }

    // Encrypted .cpbak export/import via SAF
    var pendingExportPassphrase by remember { mutableStateOf<String?>(null) }
    var pendingImportPassphrase by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        val passphrase = pendingExportPassphrase
        pendingExportPassphrase = null
        if (uri != null && passphrase != null) {
            coroutineScope.launch {
                val res = viewModel.exportEncryptedPassphraseJson(passphrase)
                res.fold(
                    onSuccess = { json ->
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        }
                        snackbarHostState.showSnackbar("Encrypted backup exported.")
                    },
                    onFailure = { e ->
                        snackbarHostState.showSnackbar(e.localizedMessage ?: "Export failed.")
                    }
                )
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val passphrase = pendingImportPassphrase
        pendingImportPassphrase = null
        if (uri != null && passphrase != null) {
            coroutineScope.launch {
                try {
                    val content = context.contentResolver.openInputStream(uri)?.use {
                        it.bufferedReader(Charsets.UTF_8).readText()
                    } ?: ""
                    viewModel.importEncryptedPassphraseJson(content, passphrase)
                } catch (e: Exception) {
                    snackbarHostState.showSnackbar(e.localizedMessage ?: "Unable to read backup file.")
                }
            }
        }
    }

    val currentSoundEnabled by rememberUpdatedState(uiState.settings.soundEffectsEnabled)

    // Collect ViewModel one-off UI events
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.ShowManualPaymentGuide -> {
                    manualGuideDialog = event
                }
                is UiEvent.ShowAppNotInstalled -> {
                    notInstalledDialog = event
                }
                is UiEvent.PlaySound -> {
                    if (currentSoundEnabled) {
                        PaymentSoundPlayer.play(context, event.effect)
                    }
                }
            }
        }
    }

    // When user clicks "Payment Successful" from return prompt, open pre-filled confirmation sheet
    LaunchedEffect(confirmSuccessDraft) {
        confirmSuccessDraft?.let { draft ->
            recordPaymentInitialBillId = draft.billId
            recordPaymentInitialAmount = draft.remainingAmount
            recordPaymentInitialApp = draft.selectedApp
            showRecordPaymentDialog = true
            viewModel.dismissConfirmSuccessDraft()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val showBottomNav = currentDestination?.route in bottomNavTabs.map { it.route }

    fun openAddPayment(bill: BillWithDetails?) {
        recordPaymentInitialBillId = bill?.bill?.billId
        recordPaymentInitialAmount = bill?.bill?.remainingAmount?.takeIf { it > 0.0 }
        recordPaymentInitialApp = null
        showRecordPaymentDialog = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
            ),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showBottomNav && !useNavRail) {
                    NavigationBar {
                        bottomNavTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.route}")
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
            ) {
                if (showBottomNav && useNavRail) {
                    NavigationRail {
                        bottomNavTabs.forEach { tab ->
                            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) }
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.HOME) {
                        HomeDashboardScreen(
                            uiState = uiState,
                            onSelectMonth = viewModel::selectBillingMonth,
                            onPayNowClick = { bill ->
                                navController.navigate(Routes.payNow(bill.bill.billId))
                            },
                            onViewDetailsClick = { cardId ->
                                navController.navigate(Routes.cardDetail(cardId))
                            },
                            onAddPaymentClick = { bill -> openAddPayment(bill) },
                            onAddCardClick = {
                                editingCard = null
                                showAddCardDialog = true
                            },
                            onImportAlertClick = {
                                importInitialText = ""
                                showImportAlertDialog = true
                            },
                            onScanQrClick = {
                                viewModel.clearScannerState()
                                navController.navigate(Routes.QR_SCANNER) {
                                    launchSingleTop = true
                                }
                            },
                            onApplyDetectedAlert = viewModel::applyDetectedAlert,
                            onDismissDetectedAlert = viewModel::dismissDetectedAlert
                        )
                    }

                    composable(Routes.CARDS) {
                        MyCardsScreen(
                            uiState = uiState,
                            onAddCardClick = {
                                editingCard = null
                                showAddCardDialog = true
                            },
                            onEditCardClick = { card ->
                                editingCard = card
                                showAddCardDialog = true
                            },
                            onEditDueScheduleClick = { card ->
                                editingDueScheduleCard = card
                            },
                            onDeleteCardConfirmed = viewModel::deleteCard,
                            onAddStatementClick = { card -> statementDialogCard = card },
                            onCardClick = { cardId ->
                                navController.navigate(Routes.cardDetail(cardId))
                            }
                        )
                    }

                    composable(Routes.PAYMENTS) {
                        PaymentsHistoryScreen(
                            uiState = uiState,
                            onAddPaymentClick = { openAddPayment(null) },
                            onConfirmPendingTransaction = viewModel::confirmPendingTransaction,
                            onMarkPendingTransactionFailed = viewModel::markPendingTransactionFailed,
                            onDeleteTransaction = viewModel::deleteTransaction
                        )
                    }

                    composable(Routes.REPORTS) {
                        ReportsScreen(uiState = uiState)
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            uiState = uiState,
                            notificationAccessEnabled = notificationAccessEnabled,
                            notificationActivity = notificationActivity,
                            onOpenNotificationAccessSettings = {
                                try {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    )
                                } catch (_: Exception) {
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Notification access settings unavailable on this device.")
                                    }
                                }
                            },
                            onClearNotificationActivity = viewModel::clearNotificationActivityLog,
                            onToggleDarkMode = viewModel::setDarkMode,
                            onToggleSoundEffects = viewModel::setSoundEffectsEnabled,
                            onPreviewSound = { effect ->
                                PaymentSoundPlayer.play(context, effect)
                            },
                            onToggleNotifications = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.setNotificationsEnabled(context, enabled)
                                }
                            },
                            onToggleAutoRecordPayments = viewModel::setAutoRecordPaymentsEnabled,
                            onTriggerTestReminder = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !NotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    viewModel.triggerSampleDueReminder(context)
                                }
                            },
                            onSaveLocalVault = viewModel::saveEncryptedLocalVault,
                            onRestoreLocalVault = viewModel::restoreEncryptedLocalVault,
                            onExportPassphraseBackup = { passphrase ->
                                pendingExportPassphrase = passphrase
                                exportBackupLauncher.launch("cardpay_backup.cpbak")
                            },
                            onImportPassphraseBackup = { passphrase ->
                                pendingImportPassphrase = passphrase
                                importBackupLauncher.launch(arrayOf("*/*"))
                            }
                        )
                    }

                    composable(
                        route = Routes.PAY_NOW,
                        arguments = listOf(navArgument("billId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val billId = backStackEntry.arguments?.getLong("billId") ?: 0L
                        val billDetails = uiState.allBills.firstOrNull { it.bill.billId == billId }
                        val availability = remember(billDetails?.card?.bankName) {
                            PaymentAppLauncher.checkAvailability(
                                context,
                                billDetails?.card?.bankName ?: ""
                            )
                        }
                        PayNowScreen(
                            billWithDetails = billDetails,
                            appAvailability = availability,
                            onBack = { navController.popBackStack() },
                            onLaunchPaymentApp = { app, amount, vpa ->
                                billDetails?.let {
                                    viewModel.launchExternalPaymentApp(context, it, app, amount, vpa)
                                }
                            },
                            onRecordAlreadyPaid = { amount, app ->
                                recordPaymentInitialBillId = billId
                                recordPaymentInitialAmount = amount
                                recordPaymentInitialApp = app
                                showRecordPaymentDialog = true
                            }
                        )
                    }

                    composable(
                        route = Routes.CARD_DETAIL,
                        arguments = listOf(navArgument("cardId") { type = NavType.LongType })
                    ) { backStackEntry ->
                        val cardId = backStackEntry.arguments?.getLong("cardId") ?: 0L
                        val cardWithBills = uiState.cardsWithBills.firstOrNull { it.card.cardId == cardId }
                        CardDetailScreen(
                            cardWithBills = cardWithBills,
                            onBack = { navController.popBackStack() },
                            onPayNowClick = { bill ->
                                navController.navigate(Routes.payNow(bill.bill.billId))
                            },
                            onAddPaymentClick = { bill -> openAddPayment(bill) },
                            onAddMonthlyStatementClick = { card -> statementDialogCard = card },
                            onEditDueScheduleClick = { card -> editingDueScheduleCard = card },
                            onConfirmPendingTransaction = viewModel::confirmPendingTransaction,
                            onMarkPendingTransactionFailed = viewModel::markPendingTransactionFailed,
                            onDeleteTransaction = viewModel::deleteTransaction
                        )
                    }

                    composable(Routes.QR_SCANNER) {
                        MerchantQrScannerScreen(
                            scannerState = scannerState,
                            scanHistory = qrScanHistory,
                            onBack = { navController.popBackStack() },
                            onQrPayloadDetected = { raw ->
                                viewModel.processScannedQrPayload(
                                    rawPayload = raw,
                                    saveToHistory = true,
                                    onParsedSuccess = {
                                        navController.navigate(Routes.MERCHANT_DETAIL) {
                                            launchSingleTop = true
                                        }
                                    }
                                )
                            },
                            onDecodingStarted = viewModel::setScannerDecoding,
                            onDecodingError = { msg -> viewModel.setScannerError(msg) },
                            onDismissError = viewModel::clearScannerState,
                            onHistoryItemClick = { item ->
                                viewModel.reopenScanHistoryItem(item) {
                                    navController.navigate(Routes.MERCHANT_DETAIL) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onDeleteHistoryItem = viewModel::deleteQrScanHistoryItem,
                            onClearAllHistory = viewModel::clearQrScanHistory,
                            onOpenMccDirectory = {
                                navController.navigate(Routes.MCC_DIRECTORY) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(Routes.MERCHANT_DETAIL) {
                        val activeReport = (scannerState as? MerchantScannerUiState.Result)?.report
                        MerchantIdentificationScreen(
                            report = activeReport,
                            verificationProviderName = viewModel.merchantVerificationProviderName,
                            onBack = { navController.popBackStack() },
                            onScanAnother = {
                                viewModel.clearScannerState()
                                val popped = navController.popBackStack(Routes.QR_SCANNER, inclusive = false)
                                if (!popped) {
                                    navController.navigate(Routes.QR_SCANNER) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onOpenMccDirectory = {
                                navController.navigate(Routes.MCC_DIRECTORY) {
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(Routes.MCC_DIRECTORY) {
                        MccDirectoryScreen(
                            mccMappings = mccMappings,
                            onBack = { navController.popBackStack() },
                            onSaveMcc = { code, name, spendCat, onComplete ->
                                viewModel.upsertMccMapping(code, name, spendCat, onComplete)
                            },
                            onDeleteMcc = viewModel::deleteMccMapping
                        )
                    }
                }
            }
        }
    }

    // Add / Edit Card Dialog
    if (showAddCardDialog) {
        var latestBenefitJson by remember(editingCard) { mutableStateOf(editingCard?.benefitProfileJson) }
        AddEditCardDialog(
            existingCard = editingCard,
            defaultBillingMonth = uiState.selectedBillingMonth,
            onDismiss = { showAddCardDialog = false; editingCard = null },
            onBenefitProfilePrepared = { json -> latestBenefitJson = json },
            onSaveNewCard = { bank, name, last4, limit, colorIdx, month, stmtAmt, minDue, stmtDate, dueDate, genDay, genStart, genEnd, dueDay, rangeStart, rangeEnd ->
                viewModel.addCreditCard(
                    bankName = bank,
                    cardName = name,
                    lastFourDigits = last4,
                    creditLimit = limit,
                    cardColorIndex = colorIdx,
                    billingMonth = month,
                    statementAmount = stmtAmt,
                    minimumDue = minDue,
                    statementDate = stmtDate,
                    dueDate = dueDate,
                    billGenDayOfMonth = genDay,
                    billGenDayRangeStart = genStart,
                    billGenDayRangeEnd = genEnd,
                    dueDayOfMonth = dueDay,
                    dueDayRangeStart = rangeStart,
                    dueDayRangeEnd = rangeEnd,
                    benefitProfileJson = latestBenefitJson
                ) { ok ->
                    if (ok) {
                        showAddCardDialog = false
                        editingCard = null
                    }
                }
            },
            onUpdateCard = { cardId, bank, name, last4, limit, colorIdx, genDay, genStart, genEnd, dueDay, rangeStart, rangeEnd ->
                viewModel.updateCreditCard(
                    cardId = cardId,
                    bankName = bank,
                    cardName = name,
                    lastFourDigits = last4,
                    creditLimit = limit,
                    cardColorIndex = colorIdx,
                    billGenDayOfMonth = genDay,
                    billGenDayRangeStart = genStart,
                    billGenDayRangeEnd = genEnd,
                    dueDayOfMonth = dueDay,
                    dueDayRangeStart = rangeStart,
                    dueDayRangeEnd = rangeEnd,
                    benefitProfileJson = latestBenefitJson
                ) { ok ->
                    if (ok) {
                        showAddCardDialog = false
                        editingCard = null
                    }
                }
            }
        )
    }

    // Quick Edit Bill Generation & Due Date Schedule Dialog
    editingDueScheduleCard?.let { card ->
        EditDueScheduleDialog(
            card = card,
            onDismiss = { editingDueScheduleCard = null },
            onSaveSchedule = { dueDay, rangeStart, rangeEnd, genDay, genStart, genEnd ->
                viewModel.updateCardDueSchedule(
                    cardId = card.cardId,
                    dueDayOfMonth = dueDay,
                    dueDayRangeStart = rangeStart,
                    dueDayRangeEnd = rangeEnd,
                    billGenDayOfMonth = genDay,
                    billGenDayRangeStart = genStart,
                    billGenDayRangeEnd = genEnd,
                    context = context
                ) { ok ->
                    if (ok) editingDueScheduleCard = null
                }
            }
        )
    }

    // Add / Update Monthly Statement Dialog
    statementDialogCard?.let { card ->
        AddMonthlyStatementDialog(
            card = card,
            initialMonth = uiState.selectedBillingMonth,
            onDismiss = { statementDialogCard = null },
            onSave = { month, total, minDue, stmtDate, dueDate ->
                viewModel.saveMonthlyStatement(
                    cardId = card.cardId,
                    billingMonth = month,
                    totalAmount = total,
                    minimumDue = minDue,
                    statementDate = stmtDate,
                    dueDate = dueDate
                ) { ok ->
                    if (ok) statementDialogCard = null
                }
            }
        )
    }

    // Import SMS / Email Statement or Payment Alert Dialog
    if (showImportAlertDialog) {
        ImportStatementDialog(
            cards = uiState.cardsWithBills.map { it.card },
            openBills = uiState.allBills,
            initialText = importInitialText,
            initialBillingMonth = uiState.selectedBillingMonth,
            onDismiss = { showImportAlertDialog = false },
            onSaveParsedStatement = { cardId, month, total, minDue, dueDateMillis ->
                viewModel.saveMonthlyStatement(
                    cardId = cardId,
                    billingMonth = month,
                    totalAmount = total,
                    minimumDue = minDue,
                    statementDate = System.currentTimeMillis(),
                    dueDate = dueDateMillis
                ) { ok ->
                    if (ok) showImportAlertDialog = false
                }
            },
            onSaveParsedPayment = { cardId, month, amount, app, ref ->
                viewModel.recordPaymentForCardMonth(
                    cardId = cardId,
                    billingMonth = month,
                    amount = amount,
                    paymentApp = app,
                    transactionReference = ref
                ) { ok ->
                    if (ok) showImportAlertDialog = false
                }
            }
        )
    }

    // Record Payment Dialog (used both manually and after Pay Now confirmation)
    if (showRecordPaymentDialog) {
        RecordPaymentDialog(
            bills = uiState.allBills,
            initialBillId = recordPaymentInitialBillId,
            initialAmount = recordPaymentInitialAmount,
            initialApp = recordPaymentInitialApp,
            onPickScreenshot = { callback ->
                pendingScreenshotCallback = callback
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = { showRecordPaymentDialog = false },
            onSubmitPayment = { billId, amount, app, utr, date, status, screenshot, notes ->
                viewModel.recordPayment(
                    billId = billId,
                    amount = amount,
                    paymentApp = app,
                    transactionReference = utr,
                    paymentDate = date,
                    paymentStatus = status,
                    screenshotUriOrPath = screenshot,
                    notes = notes
                ) { ok ->
                    if (ok) showRecordPaymentDialog = false
                }
            }
        )
    }

    // Return from external payment app confirmation prompt
    val pendingSession = uiState.pendingPayNowSession
    if (showPayReturnPrompt && pendingSession != null) {
        PayNowReturnConfirmDialog(
            bankName = pendingSession.bankName,
            cardName = pendingSession.cardName,
            amount = pendingSession.remainingAmount,
            app = pendingSession.selectedApp,
            onSuccessful = {
                showPayReturnPrompt = false
                manualGuideDialog = null
                viewModel.onConfirmPayNowSuccessful(pendingSession)
            },
            onProcessing = {
                showPayReturnPrompt = false
                manualGuideDialog = null
                viewModel.onConfirmPayNowProcessing(pendingSession)
            },
            onFailed = {
                showPayReturnPrompt = false
                manualGuideDialog = null
                viewModel.onConfirmPayNowFailed(pendingSession, recordFailedEntry = true)
            },
            onLater = {
                showPayReturnPrompt = false
                manualGuideDialog = null
                viewModel.onConfirmPayNowLater()
            }
        )
    }

    // Manual payment guide modal (also gives direct confirmation action if user didn't leave)
    manualGuideDialog?.let { guide ->
        val session = uiState.pendingPayNowSession
        AlertDialog(
            onDismissRequest = { manualGuideDialog = null },
            title = { Text("Paying via ${guide.app.displayName}") },
            text = { Text(guide.guide) },
            confirmButton = {
                Button(
                    onClick = {
                        manualGuideDialog = null
                        if (session != null) {
                            showPayReturnPrompt = true
                        }
                    }
                ) {
                    Text("Update Payment Status")
                }
            },
            dismissButton = {
                TextButton(onClick = { manualGuideDialog = null }) {
                    Text("OK")
                }
            }
        )
    }

    // App not installed fallback dialog
    notInstalledDialog?.let { notInstalled ->
        AlertDialog(
            onDismissRequest = { notInstalledDialog = null },
            title = { Text("${notInstalled.app.displayName} Not Installed") },
            text = {
                Text("${notInstalled.app.displayName} is not installed on this device. You can select another installed payment app or install it from Google Play.")
            },
            confirmButton = {
                if (notInstalled.playStoreIntent != null) {
                    Button(
                        onClick = {
                            val intent = notInstalled.playStoreIntent
                            notInstalledDialog = null
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("Play Store unavailable on this device.")
                                }
                            }
                        }
                    ) {
                        Text("Open Play Store")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { notInstalledDialog = null }) {
                    Text("Choose Another App")
                }
            }
        )
    }
}

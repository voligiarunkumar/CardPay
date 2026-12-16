package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.dao.BillWithDetails
import com.example.data.local.dao.CardWithBills
import com.example.data.local.entity.CreditCardEntity
import com.example.data.local.entity.PaymentTransactionEntity
import com.example.data.local.entity.QrScanHistoryEntity
import com.example.data.preferences.AppSettingsState
import com.example.data.preferences.DetectedAlertDraft
import com.example.data.preferences.NotificationActivityEntry
import com.example.data.preferences.PendingPayNowSession
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CardPayRepository
import com.example.data.repository.RecordPaymentOutcome
import com.example.data.repository.SaveCardOutcome
import com.example.data.security.BackupSnapshot
import com.example.data.security.EncryptedBackupManager
import com.example.domain.audio.PaymentSoundEffect
import com.example.domain.logic.ParsedMessageType
import com.example.domain.merchant.BestCardRecommendationEngine
import com.example.domain.merchant.LocalOnlyMerchantVerificationProvider
import com.example.domain.merchant.MccMapping
import com.example.domain.merchant.MerchantIdentificationReport
import com.example.domain.merchant.MerchantSpendCategory
import com.example.domain.merchant.MerchantVerificationService
import com.example.domain.merchant.UpiQrErrorCode
import com.example.domain.merchant.UpiQrParseOutcome
import com.example.domain.merchant.UpiQrParser
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.ReminderMilestone
import com.example.domain.model.TransactionStatus
import com.example.domain.payment.PaymentAppAvailability
import com.example.domain.payment.PaymentAppLauncher
import com.example.domain.payment.PaymentLaunchOutcome
import com.example.domain.util.Formatters
import com.example.notifications.BillReminderWorker
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransactionItemUi(
    val transaction: PaymentTransactionEntity,
    val billId: Long,
    val billingMonth: String,
    val cardId: Long,
    val bankName: String,
    val cardName: String,
    val lastFourDigits: String
)

data class DashboardSummary(
    val totalBillsAmount: Double = 0.0,
    val totalPaidAmount: Double = 0.0,
    val totalPendingAmount: Double = 0.0,
    val upcomingDueAmount: Double = 0.0,
    val activeCardsCount: Int = 0,
    val overdueCount: Int = 0
)

data class CardPayUiState(
    val cardsWithBills: List<CardWithBills> = emptyList(),
    val allBills: List<BillWithDetails> = emptyList(),
    val selectedBillingMonth: String = Formatters.toYearMonth(System.currentTimeMillis()),
    val availableMonths: List<String> = emptyList(),
    val currentMonthBills: List<BillWithDetails> = emptyList(),
    val dashboardSummary: DashboardSummary = DashboardSummary(),
    val allTransactions: List<TransactionItemUi> = emptyList(),
    val settings: AppSettingsState = AppSettingsState(),
    val pendingPayNowSession: PendingPayNowSession? = null,
    val hasLocalVaultBackup: Boolean = false,
    val detectedAlerts: List<DetectedAlertDraft> = emptyList()
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class ShowManualPaymentGuide(
        val app: PaymentApp,
        val guide: String,
        val isDeepLink: Boolean
    ) : UiEvent

    data class ShowAppNotInstalled(
        val app: PaymentApp,
        val playStoreIntent: android.content.Intent?
    ) : UiEvent

    data class PlaySound(val effect: PaymentSoundEffect) : UiEvent
}

sealed interface MerchantScannerUiState {
    data object Idle : MerchantScannerUiState
    data object Decoding : MerchantScannerUiState
    data class Error(
        val message: String,
        val errorCode: UpiQrErrorCode? = null
    ) : MerchantScannerUiState

    data class Result(val report: MerchantIdentificationReport) : MerchantScannerUiState
}

class CardPayViewModel(
    private val repository: CardPayRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val backupManager: EncryptedBackupManager,
    private val merchantVerificationService: MerchantVerificationService = LocalOnlyMerchantVerificationProvider()
) : ViewModel() {

    private val _selectedMonth = MutableStateFlow(Formatters.toYearMonth(System.currentTimeMillis()))
    private val _hasLocalVault = MutableStateFlow(backupManager.hasLocalEncryptedVault())
    private val _events = MutableSharedFlow<UiEvent>()
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    val merchantVerificationProviderName: String
        get() = merchantVerificationService.providerName

    private val _scannerState = MutableStateFlow<MerchantScannerUiState>(MerchantScannerUiState.Idle)
    val scannerState: StateFlow<MerchantScannerUiState> = _scannerState.asStateFlow()

    val mccMappings: StateFlow<List<MccMapping>> = repository.observeAllMccMappings()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val qrScanHistory: StateFlow<List<QrScanHistoryEntity>> = repository.observeQrScanHistory()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val notificationActivity: StateFlow<List<NotificationActivityEntry>> =
        preferencesRepository.notificationActivityFlow
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    // Triggers confirmation form pre-filled after returning from external payment app
    private val _confirmSuccessDraft = MutableStateFlow<PendingPayNowSession?>(null)
    val confirmSuccessDraft: StateFlow<PendingPayNowSession?> = _confirmSuccessDraft.asStateFlow()

    val uiState: StateFlow<CardPayUiState> = combine(
        repository.observeCardsWithBills(),
        repository.observeAllBillsWithDetails(),
        _selectedMonth,
        preferencesRepository.settingsFlow,
        preferencesRepository.pendingPayNowSessionFlow,
        _hasLocalVault,
        preferencesRepository.detectedAlertsFlow
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val cardsWithBills = values[0] as List<CardWithBills>
        @Suppress("UNCHECKED_CAST")
        val allBills = values[1] as List<BillWithDetails>
        val selectedMonth = values[2] as String
        val settings = values[3] as AppSettingsState
        val pendingSession = values[4] as PendingPayNowSession?
        val hasVault = values[5] as Boolean
        @Suppress("UNCHECKED_CAST")
        val detectedAlerts = values[6] as List<DetectedAlertDraft>

        val currentMonth = Formatters.toYearMonth(System.currentTimeMillis())
        val months = (allBills.map { it.bill.billingMonth } + currentMonth)
            .distinct()
            .sortedDescending()

        val activeMonth = if (selectedMonth in months) selectedMonth else months.firstOrNull() ?: currentMonth
        val monthBills = allBills.filter { it.bill.billingMonth == activeMonth }

        val totalBills = monthBills.sumOf { it.bill.totalAmount }
        val totalPaid = monthBills.sumOf { it.bill.paidAmount }
        val totalPending = monthBills.sumOf { it.bill.remainingAmount }
        val upcomingDue = monthBills
            .filter { it.bill.paymentStatus != BillStatus.PAID }
            .sumOf { it.bill.remainingAmount }
        val overdueCount = allBills.count { it.bill.paymentStatus == BillStatus.OVERDUE }

        val txItems = allBills.flatMap { billDetails ->
            billDetails.transactions.map { tx ->
                TransactionItemUi(
                    transaction = tx,
                    billId = billDetails.bill.billId,
                    billingMonth = billDetails.bill.billingMonth,
                    cardId = billDetails.card.cardId,
                    bankName = billDetails.card.bankName,
                    cardName = billDetails.card.cardName,
                    lastFourDigits = billDetails.card.lastFourDigits
                )
            }
        }.sortedByDescending { it.transaction.paymentDate }

        CardPayUiState(
            cardsWithBills = cardsWithBills,
            allBills = allBills,
            selectedBillingMonth = activeMonth,
            availableMonths = months,
            currentMonthBills = monthBills,
            dashboardSummary = DashboardSummary(
                totalBillsAmount = totalBills,
                totalPaidAmount = totalPaid,
                totalPendingAmount = totalPending,
                upcomingDueAmount = upcomingDue,
                activeCardsCount = monthBills.size.takeIf { it > 0 } ?: cardsWithBills.size,
                overdueCount = overdueCount
            ),
            allTransactions = txItems,
            settings = settings,
            pendingPayNowSession = pendingSession,
            hasLocalVaultBackup = hasVault,
            detectedAlerts = detectedAlerts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CardPayUiState()
    )

    init {
        viewModelScope.launch {
            repository.seedSampleDataIfEmpty()
            repository.seedMccCatalogIfEmpty()
            repository.refreshAllBillStatuses()
        }
    }

    fun setScannerDecoding() {
        _scannerState.value = MerchantScannerUiState.Decoding
    }

    fun setScannerError(message: String, errorCode: UpiQrErrorCode? = null) {
        _scannerState.value = MerchantScannerUiState.Error(message = message, errorCode = errorCode)
    }

    fun clearScannerState() {
        _scannerState.value = MerchantScannerUiState.Idle
    }

    fun processScannedQrPayload(
        rawPayload: String,
        saveToHistory: Boolean = true,
        onParsedSuccess: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            _scannerState.value = MerchantScannerUiState.Decoding
            when (val parsed = UpiQrParser.parse(rawPayload)) {
                is UpiQrParseOutcome.Invalid -> {
                    _scannerState.value = MerchantScannerUiState.Error(
                        message = parsed.message,
                        errorCode = parsed.errorCode
                    )
                }
                is UpiQrParseOutcome.Success -> {
                    val catalog = repository.getMccCatalogMapOnce()
                    val verificationResult = merchantVerificationService.verifyMerchant(parsed.payload)
                    val cards = repository.getAllCardsOnce()
                    val report = BestCardRecommendationEngine.buildReport(
                        payload = parsed.payload,
                        mccCatalog = catalog,
                        verificationResult = verificationResult,
                        savedCards = cards
                    )
                    if (saveToHistory) {
                        repository.saveQrScanHistory(report)
                    }
                    _scannerState.value = MerchantScannerUiState.Result(report)
                    onParsedSuccess?.invoke()
                }
            }
        }
    }

    fun reopenScanHistoryItem(
        item: QrScanHistoryEntity,
        onReady: () -> Unit
    ) {
        processScannedQrPayload(
            rawPayload = item.rawPayload,
            saveToHistory = false,
            onParsedSuccess = onReady
        )
    }

    fun upsertMccMapping(
        code: String,
        categoryName: String,
        spendCategory: MerchantSpendCategory,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            repository.upsertMccMapping(code, categoryName, spendCategory).fold(
                onSuccess = {
                    _events.emit(UiEvent.ShowMessage("MCC $code saved."))
                    // Refresh active scan result if it matches the updated MCC
                    val active = _scannerState.value
                    if (active is MerchantScannerUiState.Result) {
                        processScannedQrPayload(
                            rawPayload = active.report.payload.rawPayload,
                            saveToHistory = false
                        )
                    }
                    onComplete(true)
                },
                onFailure = { e ->
                    _events.emit(UiEvent.ShowMessage(e.message ?: "Unable to save MCC mapping."))
                    onComplete(false)
                }
            )
        }
    }

    fun deleteMccMapping(code: String) {
        viewModelScope.launch {
            repository.deleteMccMapping(code)
            _events.emit(UiEvent.ShowMessage("MCC $code removed."))
        }
    }

    fun deleteQrScanHistoryItem(scanId: Long) {
        viewModelScope.launch {
            repository.deleteQrScanHistoryItem(scanId)
            _events.emit(UiEvent.ShowMessage("Scan history entry deleted."))
        }
    }

    fun clearQrScanHistory() {
        viewModelScope.launch {
            repository.clearQrScanHistory()
            _events.emit(UiEvent.ShowMessage("Scan history cleared."))
        }
    }

    fun selectBillingMonth(month: String) {
        _selectedMonth.value = month
    }

    fun refreshStatuses() {
        viewModelScope.launch {
            repository.refreshAllBillStatuses()
        }
    }

    fun getAppAvailability(context: Context, bankName: String): List<PaymentAppAvailability> {
        return PaymentAppLauncher.checkAvailability(context, bankName)
    }

    fun launchExternalPaymentApp(
        context: Context,
        billDetails: BillWithDetails,
        app: PaymentApp,
        amountToPay: Double,
        optionalUpiVpa: String
    ) {
        viewModelScope.launch {
            val outcome = PaymentAppLauncher.launchPaymentApp(
                context = context,
                app = app,
                bankName = billDetails.card.bankName,
                cardName = billDetails.card.cardName,
                lastFourDigits = billDetails.card.lastFourDigits,
                amountToPay = amountToPay,
                optionalUpiVpa = optionalUpiVpa
            )
            when (outcome) {
                is PaymentLaunchOutcome.LaunchedViaDeepLink -> {
                    preferencesRepository.savePendingPayNowSession(
                        PendingPayNowSession(
                            billId = billDetails.bill.billId,
                            bankName = billDetails.card.bankName,
                            cardName = billDetails.card.cardName,
                            remainingAmount = amountToPay,
                            selectedApp = app,
                            launchedAtMillis = System.currentTimeMillis()
                        )
                    )
                    _events.emit(
                        UiEvent.ShowManualPaymentGuide(
                            app = app,
                            guide = outcome.instructions,
                            isDeepLink = true
                        )
                    )
                }
                is PaymentLaunchOutcome.LaunchedAppManually -> {
                    preferencesRepository.savePendingPayNowSession(
                        PendingPayNowSession(
                            billId = billDetails.bill.billId,
                            bankName = billDetails.card.bankName,
                            cardName = billDetails.card.cardName,
                            remainingAmount = amountToPay,
                            selectedApp = app,
                            launchedAtMillis = System.currentTimeMillis()
                        )
                    )
                    _events.emit(
                        UiEvent.ShowManualPaymentGuide(
                            app = app,
                            guide = outcome.instructions,
                            isDeepLink = false
                        )
                    )
                }
                is PaymentLaunchOutcome.AppNotInstalled -> {
                    _events.emit(UiEvent.ShowAppNotInstalled(outcome.app, outcome.playStoreIntent))
                }
                is PaymentLaunchOutcome.LaunchError -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                }
            }
        }
    }

    fun onConfirmPayNowSuccessful(session: PendingPayNowSession) {
        viewModelScope.launch {
            preferencesRepository.clearPendingPayNowSession()
            _confirmSuccessDraft.value = session
        }
    }

    fun dismissConfirmSuccessDraft() {
        _confirmSuccessDraft.value = null
    }

    fun onConfirmPayNowFailed(session: PendingPayNowSession, recordFailedEntry: Boolean) {
        viewModelScope.launch {
            preferencesRepository.clearPendingPayNowSession()
            if (recordFailedEntry) {
                repository.recordPayment(
                    billId = session.billId,
                    amount = session.remainingAmount,
                    paymentApp = session.selectedApp,
                    transactionReference = "",
                    paymentDate = System.currentTimeMillis(),
                    paymentStatus = TransactionStatus.FAILED,
                    screenshotUriOrPath = null,
                    notes = "Payment attempt failed in ${session.selectedApp.displayName}"
                )
            }
            _events.emit(UiEvent.PlaySound(PaymentSoundEffect.PAYMENT_FAILED))
            _events.emit(
                UiEvent.ShowMessage("Payment marked failed. Bill remains pending.")
            )
        }
    }

    fun onConfirmPayNowProcessing(session: PendingPayNowSession) {
        viewModelScope.launch {
            preferencesRepository.clearPendingPayNowSession()
            repository.recordPayment(
                billId = session.billId,
                amount = session.remainingAmount,
                paymentApp = session.selectedApp,
                transactionReference = "",
                paymentDate = System.currentTimeMillis(),
                paymentStatus = TransactionStatus.PENDING,
                screenshotUriOrPath = null,
                notes = "Processing via ${session.selectedApp.displayName} • Awaiting bank SMS"
            )
            _events.emit(UiEvent.PlaySound(PaymentSoundEffect.PARTIAL_PAYMENT))
            _events.emit(
                UiEvent.ShowMessage("Marked as Processing — will auto-confirm when bank SMS arrives.")
            )
        }
    }

    fun onConfirmPayNowLater() {
        viewModelScope.launch {
            preferencesRepository.clearPendingPayNowSession()
            _events.emit(UiEvent.PlaySound(PaymentSoundEffect.UPDATE_LATER))
        }
    }

    fun addCreditCard(
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        creditLimit: Double?,
        cardColorIndex: Int,
        billingMonth: String,
        statementAmount: Double,
        minimumDue: Double,
        statementDate: Long,
        dueDate: Long,
        billGenDayOfMonth: Int? = null,
        billGenDayRangeStart: Int? = null,
        billGenDayRangeEnd: Int? = null,
        dueDayOfMonth: Int? = null,
        dueDayRangeStart: Int? = null,
        dueDayRangeEnd: Int? = null,
        benefitProfileJson: String? = null,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = repository.addCardWithInitialBill(
                bankName = bankName,
                cardName = cardName,
                lastFourDigits = lastFourDigits,
                creditLimit = creditLimit,
                cardColorIndex = cardColorIndex,
                billingMonth = billingMonth,
                statementAmount = statementAmount,
                minimumDue = minimumDue,
                statementDate = statementDate,
                dueDate = dueDate,
                billGenDayOfMonth = billGenDayOfMonth,
                billGenDayRangeStart = billGenDayRangeStart,
                billGenDayRangeEnd = billGenDayRangeEnd,
                dueDayOfMonth = dueDayOfMonth,
                dueDayRangeStart = dueDayRangeStart,
                dueDayRangeEnd = dueDayRangeEnd,
                benefitProfileJson = benefitProfileJson
            )) {
                is SaveCardOutcome.Success -> {
                    _selectedMonth.value = billingMonth
                    _events.emit(UiEvent.ShowMessage("$bankName $cardName added."))
                    onComplete(true)
                }
                is SaveCardOutcome.Error -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
            }
        }
    }

    fun updateCreditCard(
        cardId: Long,
        bankName: String,
        cardName: String,
        lastFourDigits: String,
        creditLimit: Double?,
        cardColorIndex: Int,
        billGenDayOfMonth: Int? = null,
        billGenDayRangeStart: Int? = null,
        billGenDayRangeEnd: Int? = null,
        dueDayOfMonth: Int? = null,
        dueDayRangeStart: Int? = null,
        dueDayRangeEnd: Int? = null,
        benefitProfileJson: String? = null,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = repository.updateCard(
                cardId = cardId,
                bankName = bankName,
                cardName = cardName,
                lastFourDigits = lastFourDigits,
                creditLimit = creditLimit,
                cardColorIndex = cardColorIndex,
                billGenDayOfMonth = billGenDayOfMonth,
                billGenDayRangeStart = billGenDayRangeStart,
                billGenDayRangeEnd = billGenDayRangeEnd,
                dueDayOfMonth = dueDayOfMonth,
                dueDayRangeStart = dueDayRangeStart,
                dueDayRangeEnd = dueDayRangeEnd,
                benefitProfileJson = benefitProfileJson
            )) {
                is SaveCardOutcome.Success -> {
                    _events.emit(UiEvent.ShowMessage("Card updated."))
                    onComplete(true)
                }
                is SaveCardOutcome.Error -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
            }
        }
    }

    fun updateCardDueSchedule(
        cardId: Long,
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?,
        billGenDayOfMonth: Int? = null,
        billGenDayRangeStart: Int? = null,
        billGenDayRangeEnd: Int? = null,
        context: Context? = null,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = repository.updateCardDueSchedule(
                cardId = cardId,
                dueDayOfMonth = dueDayOfMonth,
                dueDayRangeStart = dueDayRangeStart,
                dueDayRangeEnd = dueDayRangeEnd,
                billGenDayOfMonth = billGenDayOfMonth,
                billGenDayRangeStart = billGenDayRangeStart,
                billGenDayRangeEnd = billGenDayRangeEnd
            )) {
                is SaveCardOutcome.Success -> {
                    if (context != null && uiState.value.settings.notificationsEnabled) {
                        BillReminderWorker.runImmediateCheck(context)
                    }
                    _events.emit(UiEvent.ShowMessage("Billing dates updated."))
                    onComplete(true)
                }
                is SaveCardOutcome.Error -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
            }
        }
    }

    fun deleteCard(card: CreditCardEntity) {
        viewModelScope.launch {
            repository.deleteCard(card.cardId)
            _events.emit(UiEvent.ShowMessage("${card.bankName} ${card.cardName} deleted."))
        }
    }

    fun saveMonthlyStatement(
        cardId: Long,
        billingMonth: String,
        totalAmount: Double,
        minimumDue: Double,
        statementDate: Long,
        dueDate: Long,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.addOrUpdateMonthlyBill(
                cardId = cardId,
                billingMonth = billingMonth,
                totalAmount = totalAmount,
                minimumDue = minimumDue,
                statementDate = statementDate,
                dueDate = dueDate
            )
            result.fold(
                onSuccess = {
                    _selectedMonth.value = billingMonth
                    _events.emit(UiEvent.ShowMessage("Statement for ${Formatters.formatBillingMonth(billingMonth)} saved."))
                    onComplete(true)
                },
                onFailure = { err ->
                    _events.emit(UiEvent.ShowMessage(err.message ?: "Failed to save statement."))
                    onComplete(false)
                }
            )
        }
    }

    fun recordPayment(
        billId: Long,
        amount: Double,
        paymentApp: PaymentApp,
        transactionReference: String,
        paymentDate: Long,
        paymentStatus: TransactionStatus,
        screenshotUriOrPath: String?,
        notes: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            when (val outcome = repository.recordPayment(
                billId = billId,
                amount = amount,
                paymentApp = paymentApp,
                transactionReference = transactionReference,
                paymentDate = paymentDate,
                paymentStatus = paymentStatus,
                screenshotUriOrPath = screenshotUriOrPath,
                notes = notes
            )) {
                is RecordPaymentOutcome.Success -> {
                    val remainingStr = Formatters.formatInr(outcome.updatedBill.remainingAmount)
                    val sound = when {
                        paymentStatus == TransactionStatus.FAILED -> PaymentSoundEffect.PAYMENT_FAILED
                        outcome.updatedBill.paymentStatus == BillStatus.PAID -> PaymentSoundEffect.FULL_PAYMENT
                        paymentStatus == TransactionStatus.SUCCESSFUL -> PaymentSoundEffect.PARTIAL_PAYMENT
                        else -> null
                    }
                    if (sound != null) {
                        _events.emit(UiEvent.PlaySound(sound))
                    }
                    _events.emit(
                        UiEvent.ShowMessage(
                            "Payment saved! Remaining bill: $remainingStr (${outcome.updatedBill.paymentStatus.label})"
                        )
                    )
                    onComplete(true)
                }
                is RecordPaymentOutcome.Duplicate -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
                is RecordPaymentOutcome.Error -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
            }
        }
    }

    fun confirmPendingTransaction(tx: PaymentTransactionEntity) {
        viewModelScope.launch {
            val updatedBill = repository.updateTransactionStatus(
                transactionId = tx.transactionId,
                billId = tx.billId,
                newStatus = TransactionStatus.SUCCESSFUL
            )
            if (updatedBill != null) {
                val sound = if (updatedBill.paymentStatus == BillStatus.PAID) {
                    PaymentSoundEffect.FULL_PAYMENT
                } else {
                    PaymentSoundEffect.PARTIAL_PAYMENT
                }
                _events.emit(UiEvent.PlaySound(sound))
                _events.emit(
                    UiEvent.ShowMessage(
                        "Payment confirmed! Remaining bill: ${Formatters.formatInr(updatedBill.remainingAmount)}"
                    )
                )
            }
        }
    }

    fun markPendingTransactionFailed(tx: PaymentTransactionEntity) {
        viewModelScope.launch {
            val updatedBill = repository.updateTransactionStatus(
                transactionId = tx.transactionId,
                billId = tx.billId,
                newStatus = TransactionStatus.FAILED
            )
            if (updatedBill != null) {
                _events.emit(UiEvent.PlaySound(PaymentSoundEffect.PAYMENT_FAILED))
                _events.emit(UiEvent.ShowMessage("Payment marked failed. Bill remains pending."))
            }
        }
    }

    fun deleteTransaction(tx: PaymentTransactionEntity) {
        viewModelScope.launch {
            repository.deleteTransaction(tx.transactionId, tx.billId)
            _events.emit(UiEvent.ShowMessage("Transaction deleted and bill balance recalculated."))
        }
    }

    fun clearNotificationActivityLog() {
        viewModelScope.launch {
            preferencesRepository.clearNotificationActivityLog()
            _events.emit(UiEvent.ShowMessage("Notification activity log cleared."))
        }
    }

    fun recordPaymentForCardMonth(
        cardId: Long,
        billingMonth: String,
        amount: Double,
        paymentApp: PaymentApp,
        transactionReference: String,
        onComplete: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            val existingBill = uiState.value.allBills.firstOrNull {
                it.bill.cardId == cardId && it.bill.billingMonth == billingMonth
            }?.bill
            val targetBillId = if (existingBill != null) {
                existingBill.billId
            } else {
                val now = System.currentTimeMillis()
                repository.addOrUpdateMonthlyBill(
                    cardId = cardId,
                    billingMonth = billingMonth,
                    totalAmount = amount,
                    minimumDue = amount * 0.05,
                    statementDate = now,
                    dueDate = now + 15L * 24L * 60L * 60L * 1000L
                ).getOrNull() ?: 0L
            }

            if (targetBillId == 0L) {
                _events.emit(UiEvent.ShowMessage("Could not locate bill for that card."))
                onComplete(false)
                return@launch
            }

            when (val outcome = repository.recordPayment(
                billId = targetBillId,
                amount = amount,
                paymentApp = paymentApp,
                transactionReference = transactionReference,
                paymentDate = System.currentTimeMillis(),
                paymentStatus = TransactionStatus.SUCCESSFUL,
                screenshotUriOrPath = null,
                notes = "Imported from SMS/Email alert"
            )) {
                is RecordPaymentOutcome.Success -> {
                    _selectedMonth.value = billingMonth
                    val sound = if (outcome.updatedBill.paymentStatus == BillStatus.PAID) {
                        PaymentSoundEffect.FULL_PAYMENT
                    } else {
                        PaymentSoundEffect.PARTIAL_PAYMENT
                    }
                    _events.emit(UiEvent.PlaySound(sound))
                    _events.emit(
                        UiEvent.ShowMessage(
                            "Payment imported! Remaining: ${Formatters.formatInr(outcome.updatedBill.remainingAmount)}"
                        )
                    )
                    onComplete(true)
                }
                is RecordPaymentOutcome.Duplicate -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
                is RecordPaymentOutcome.Error -> {
                    _events.emit(UiEvent.ShowMessage(outcome.message))
                    onComplete(false)
                }
            }
        }
    }

    fun applyDetectedAlert(draft: DetectedAlertDraft) {
        viewModelScope.launch {
            if (draft.messageType == ParsedMessageType.BILL_STATEMENT) {
                val now = System.currentTimeMillis()
                val matchedCard = uiState.value.cardsWithBills
                    .firstOrNull { it.card.cardId == draft.matchedCardId }
                    ?.card
                val due = draft.dueDateMillis
                    ?: matchedCard?.let {
                        com.example.domain.logic.BillingCalculator.resolveScheduledDueDateMillis(it, now)
                    }
                    ?: (now + 15L * 24L * 60L * 60L * 1000L)
                val minDue = draft.minimumDue ?: (draft.amount * 0.05)
                repository.addOrUpdateMonthlyBill(
                    cardId = draft.matchedCardId,
                    billingMonth = draft.billingMonth,
                    totalAmount = draft.amount,
                    minimumDue = minDue,
                    statementDate = now,
                    dueDate = due
                ).fold(
                    onSuccess = {
                        preferencesRepository.removeDetectedAlertDraft(draft.id)
                        _selectedMonth.value = draft.billingMonth
                        _events.emit(
                            UiEvent.ShowMessage(
                                "${draft.bankName} bill updated to ${Formatters.formatInr(draft.amount)} for ${Formatters.formatBillingMonth(draft.billingMonth)}."
                            )
                        )
                    },
                    onFailure = { e ->
                        _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Failed to update bill."))
                    }
                )
            } else {
                recordPaymentForCardMonth(
                    cardId = draft.matchedCardId,
                    billingMonth = draft.billingMonth,
                    amount = draft.amount,
                    paymentApp = draft.paymentApp ?: PaymentApp.OTHER,
                    transactionReference = draft.transactionRef.orEmpty()
                ) { ok ->
                    if (ok) {
                        viewModelScope.launch {
                            preferencesRepository.removeDetectedAlertDraft(draft.id)
                        }
                    }
                }
            }
        }
    }

    fun dismissDetectedAlert(id: String) {
        viewModelScope.launch {
            preferencesRepository.removeDetectedAlertDraft(id)
        }
    }

    fun setDarkMode(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setDarkMode(enabled)
        }
    }

    fun setSoundEffectsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setSoundEffectsEnabled(enabled)
        }
    }

    fun setAutoRecordPaymentsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setAutoRecordPaymentsEnabled(enabled)
        }
    }

    fun setNotificationsEnabled(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setNotificationsEnabled(enabled)
            if (enabled) {
                BillReminderWorker.runImmediateCheck(context)
            }
        }
    }

    fun triggerSampleDueReminder(context: Context) {
        viewModelScope.launch {
            val target = uiState.value.allBills.firstOrNull {
                it.bill.paymentStatus != BillStatus.PAID && it.bill.remainingAmount > 0.0
            }
            if (target == null) {
                _events.emit(UiEvent.ShowMessage("All bills are currently paid!"))
                return@launch
            }
            val milestone = if (target.bill.paymentStatus == BillStatus.OVERDUE) {
                ReminderMilestone.OVERDUE
            } else {
                ReminderMilestone.FIVE_DAYS_BEFORE
            }
            val posted = NotificationHelper.showBillDueNotification(
                context = context,
                billId = target.bill.billId,
                bankName = target.card.bankName,
                remainingAmount = target.bill.remainingAmount,
                dueDateMillis = target.bill.dueDate,
                milestone = milestone
            )
            _events.emit(
                UiEvent.ShowMessage(
                    if (posted) "Due reminder notification sent for ${target.card.bankName}."
                    else "Enable notification permission in system settings to receive alerts."
                )
            )
        }
    }

    fun saveEncryptedLocalVault() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val snapshot = BackupSnapshot(
                exportedAtMillis = now,
                cards = repository.getAllCardsOnce(),
                bills = repository.getAllBillsOnce(),
                transactions = repository.getAllTransactionsOnce()
            )
            backupManager.saveToLocalKeystoreVault(snapshot).fold(
                onSuccess = { ts ->
                    preferencesRepository.setLastVaultBackupMillis(ts)
                    _hasLocalVault.value = true
                    _events.emit(UiEvent.ShowMessage("Encrypted vault backup saved using Android Keystore."))
                },
                onFailure = { e ->
                    _events.emit(UiEvent.ShowMessage("Backup failed: ${e.localizedMessage}"))
                }
            )
        }
    }

    fun restoreEncryptedLocalVault() {
        viewModelScope.launch {
            backupManager.restoreFromLocalKeystoreVault().fold(
                onSuccess = { snapshot ->
                    repository.replaceAllDataFromBackup(
                        cards = snapshot.cards,
                        bills = snapshot.bills,
                        transactions = snapshot.transactions
                    )
                    _events.emit(UiEvent.ShowMessage("Encrypted vault restored (${snapshot.cards.size} cards)."))
                },
                onFailure = { e ->
                    _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Restore failed."))
                }
            )
        }
    }

    suspend fun exportEncryptedPassphraseJson(passphrase: String): Result<String> {
        val snapshot = BackupSnapshot(
            exportedAtMillis = System.currentTimeMillis(),
            cards = repository.getAllCardsOnce(),
            bills = repository.getAllBillsOnce(),
            transactions = repository.getAllTransactionsOnce()
        )
        return backupManager.encryptWithPassphrase(snapshot, passphrase)
    }

    fun importEncryptedPassphraseJson(encryptedJson: String, passphrase: String) {
        viewModelScope.launch {
            backupManager.decryptWithPassphrase(encryptedJson, passphrase).fold(
                onSuccess = { snapshot ->
                    repository.replaceAllDataFromBackup(
                        cards = snapshot.cards,
                        bills = snapshot.bills,
                        transactions = snapshot.transactions
                    )
                    _events.emit(UiEvent.ShowMessage("Encrypted backup restored (${snapshot.cards.size} cards, ${snapshot.transactions.size} payments)."))
                },
                onFailure = { e ->
                    _events.emit(UiEvent.ShowMessage(e.localizedMessage ?: "Decryption failed."))
                }
            )
        }
    }
}

class CardPayViewModelFactory(
    private val repository: CardPayRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val backupManager: EncryptedBackupManager
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(CardPayViewModel::class.java)) {
            return CardPayViewModel(repository, preferencesRepository, backupManager) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}

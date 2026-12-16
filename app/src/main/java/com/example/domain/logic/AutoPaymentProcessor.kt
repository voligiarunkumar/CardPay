package com.example.domain.logic

import com.example.data.local.entity.CreditCardBillEntity
import com.example.data.local.entity.CreditCardEntity
import com.example.data.preferences.DetectedAlertDraft
import com.example.data.preferences.NotificationActivityEntry
import com.example.data.preferences.PendingPayNowSession
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.AutoRecordPaymentOutcome
import com.example.data.repository.CardPayRepository
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import kotlinx.coroutines.flow.first
import java.util.Locale
import java.util.UUID

sealed interface NotificationProcessResult {
    data object Ignored : NotificationProcessResult
    data object DuplicatePaymentSkipped : NotificationProcessResult
    data class StatementDraftSaved(val card: CreditCardEntity, val amount: Double) : NotificationProcessResult
    data class PaymentDraftSaved(
        val card: CreditCardEntity,
        val paymentApp: PaymentApp,
        val amount: Double
    ) : NotificationProcessResult

    data class PaymentAutoRecorded(
        val card: CreditCardEntity,
        val updatedBill: CreditCardBillEntity,
        val paymentApp: PaymentApp,
        val amount: Double,
        val status: TransactionStatus,
        val wasEnrichedExisting: Boolean,
        val wasSettledFromPending: Boolean = false
    ) : NotificationProcessResult
}

/**
 * Processes incoming Android status-bar notifications (from UPI apps, bill-pay gateways, SMS, and
 * email clients) using [StatementTextParser.classify]:
 * - Strictly ignores savings/current bank account debits & credits, retail card spends, and OTPs.
 * - Records immediate UPI/gateway bill payment alerts as PENDING ("Processing • Awaiting Bank SMS"),
 *   supporting both full and partial amounts during an active 30-minute Pay Now session.
 * - Automatically reconciles delayed credit card bank SMS confirmations (up to 72 hours later)
 *   into the matching PENDING entry without double-counting.
 * - Logs sanitized classification outcomes to the on-device Notification Activity log.
 */
object AutoPaymentProcessor {
    private const val PENDING_SESSION_CORRELATION_WINDOW_MS = 30L * 60L * 1000L

    private val amountFallbackRegex = Regex("""(?i)(?:rs\.?|inr|₹)\s*(?:(?:dr\.?|cr\.?)\s*)?([\d,]+(?:\.\d{1,2})?)""")

    suspend fun processIncomingNotification(
        packageName: String,
        title: String,
        bodyText: String,
        repository: CardPayRepository,
        preferencesRepository: UserPreferencesRepository,
        nowMillis: Long = System.currentTimeMillis()
    ): NotificationProcessResult {
        val combined = listOf(title.trim(), bodyText.trim())
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (combined.length < 10) return NotificationProcessResult.Ignored

        val savedCards = repository.getAllCardsOnce()
        if (savedCards.isEmpty()) return NotificationProcessResult.Ignored

        val settings = preferencesRepository.settingsFlow.first()
        val pendingSession = preferencesRepository.pendingPayNowSessionFlow.first()
        val activeSession = pendingSession?.takeIf {
            val age = nowMillis - it.launchedAtMillis
            age in 0L..PENDING_SESSION_CORRELATION_WINDOW_MS
        }

        val openBills = repository.getAllBillsWithDetailsOnce()
        val classified = StatementTextParser.classify(
            text = combined,
            savedCards = savedCards,
            nowMillis = nowMillis,
            sourcePackageName = packageName,
            openBills = openBills
        )

        val pkgApp = PaymentApp.fromPackageName(packageName)
        val isThirdPartyGateway = pkgApp != null &&
            pkgApp != PaymentApp.BANK_APP &&
            pkgApp != PaymentApp.OTHER

        // STRICT RULE: Always ignore savings/current bank account debits & credits, card spends,
        // and OTPs — NEVER correlate them with an active Pay Now session or treat them as bills.
        when (classified.classification) {
            MessageClassification.IGNORED_BANK_ACCOUNT_DEBIT,
            MessageClassification.IGNORED_BANK_ACCOUNT_CREDIT,
            MessageClassification.IGNORED_CARD_SPEND,
            MessageClassification.IGNORED_OTP_OR_PROMO -> {
                if (shouldLogDiagnosticEntry(classified, pkgApp)) {
                    logActivity(
                        preferencesRepository = preferencesRepository,
                        timestampMillis = nowMillis,
                        sourceLabel = buildSourceLabel(packageName, title, classified.detectedApp ?: pkgApp),
                        classification = classified.classification,
                        matchedCardLabel = null,
                        paymentAppName = classified.detectedApp?.displayName,
                        amount = classified.amount,
                        reason = classified.reason
                    )
                }
                return NotificationProcessResult.Ignored
            }
            else -> Unit
        }

        val parsed = classified.parsed

        // Active Pay Now Session Correlation (STRICTLY for recognized third-party UPI / bill-pay
        // gateway apps — NEVER for savings bank debit SMS). Supports both partial and full payments
        // when a gateway posts a short alert like "Paid ₹5,000" or "Bill payment processing" without
        // repeating the card's last 4 digits.
        if (parsed == null || (parsed.matchedCardId == null && parsed.messageType == ParsedMessageType.PAYMENT_CONFIRMATION)) {
            val correlated = if (isThirdPartyGateway && pkgApp != null) {
                tryCorrelateGatewayWithActiveSession(
                    combined = combined,
                    pkgApp = pkgApp,
                    parsed = parsed,
                    activeSession = activeSession,
                    savedCards = savedCards,
                    repository = repository,
                    nowMillis = nowMillis
                )
            } else {
                null
            }

            if (correlated == null) {
                if (shouldLogDiagnosticEntry(classified, pkgApp)) {
                    logActivity(
                        preferencesRepository = preferencesRepository,
                        timestampMillis = nowMillis,
                        sourceLabel = buildSourceLabel(packageName, title, classified.detectedApp ?: pkgApp),
                        classification = classified.classification,
                        matchedCardLabel = null,
                        paymentAppName = classified.detectedApp?.displayName,
                        amount = classified.amount,
                        reason = classified.reason
                    )
                }
                return NotificationProcessResult.Ignored
            }

            val sourceLabel = buildSourceLabel(packageName, title, correlated.paymentApp)
            val result = handlePaymentConfirmation(
                card = correlated.card,
                preferredBillId = correlated.billId,
                amount = correlated.amount,
                billingMonth = correlated.billingMonth,
                paymentApp = correlated.paymentApp,
                transactionRef = correlated.transactionRef,
                paymentStatus = correlated.paymentStatus,
                sourceLabel = sourceLabel,
                rawSnippet = combined.take(280),
                autoRecordEnabled = settings.autoRecordPaymentsEnabled,
                activeSession = activeSession,
                repository = repository,
                preferencesRepository = preferencesRepository,
                nowMillis = nowMillis
            )

            val logClass = if (correlated.paymentStatus == TransactionStatus.FAILED) {
                MessageClassification.PAYMENT_FAILED
            } else {
                MessageClassification.PAYMENT_GATEWAY_PROCESSING
            }
            logActivity(
                preferencesRepository = preferencesRepository,
                timestampMillis = nowMillis,
                sourceLabel = sourceLabel,
                classification = logClass,
                matchedCardLabel = "${correlated.card.bankName} ••${correlated.card.lastFourDigits}",
                paymentAppName = correlated.paymentApp.displayName,
                amount = correlated.amount,
                reason = buildOutcomeReason(result, "Matched active Pay Now session via ${correlated.paymentApp.displayName}")
            )
            return result
        }

        val matchedCardId = parsed.matchedCardId
        val amount = parsed.amount
        val matchedCard = matchedCardId?.let { id -> savedCards.firstOrNull { it.cardId == id } }
        if (matchedCard == null || amount == null) {
            if (shouldLogDiagnosticEntry(classified, pkgApp)) {
                logActivity(
                    preferencesRepository = preferencesRepository,
                    timestampMillis = nowMillis,
                    sourceLabel = buildSourceLabel(packageName, title, parsed.detectedPaymentApp ?: pkgApp),
                    classification = classified.classification,
                    matchedCardLabel = null,
                    paymentAppName = parsed.detectedPaymentApp?.displayName,
                    amount = amount,
                    reason = classified.reason
                )
            }
            return NotificationProcessResult.Ignored
        }

        val cardLabel = "${matchedCard.bankName} ••${matchedCard.lastFourDigits}"

        if (parsed.messageType == ParsedMessageType.PAYMENT_CONFIRMATION) {
            val resolvedApp = resolvePaymentApp(
                pkgApp = pkgApp,
                parsedApp = parsed.detectedPaymentApp,
                activeSession = activeSession,
                matchedCard = matchedCard
            )
            val preferredBillId = if (activeSession != null && matchesSessionCard(activeSession, matchedCard)) {
                activeSession.billId
            } else {
                parsed.matchedBillId
            }
            val sourceLabel = buildSourceLabel(packageName, title, resolvedApp)

            val result = handlePaymentConfirmation(
                card = matchedCard,
                preferredBillId = preferredBillId,
                amount = amount,
                billingMonth = parsed.billingMonth,
                paymentApp = resolvedApp,
                transactionRef = parsed.transactionRef.orEmpty(),
                paymentStatus = parsed.paymentStatus,
                sourceLabel = sourceLabel,
                rawSnippet = combined.take(280),
                autoRecordEnabled = settings.autoRecordPaymentsEnabled,
                activeSession = activeSession,
                repository = repository,
                preferencesRepository = preferencesRepository,
                nowMillis = nowMillis
            )

            logActivity(
                preferencesRepository = preferencesRepository,
                timestampMillis = nowMillis,
                sourceLabel = sourceLabel,
                classification = classified.classification,
                matchedCardLabel = cardLabel,
                paymentAppName = resolvedApp.displayName,
                amount = amount,
                reason = buildOutcomeReason(
                    result = result,
                    fallback = classified.reason,
                    confidencePercent = parsed.confidencePercent,
                    coverage = parsed.paymentCoverage
                )
            )
            return result
        }

        // BILL_STATEMENT flow: verified credit card statement draft on Home dashboard
        val inBillGenWindow = BillingCalculator.isWithinBillGenWindow(
            card = matchedCard,
            nowMillis = nowMillis,
            leadDays = 1
        )
        val inDueWindow = BillingCalculator.isWithinCardDueWindow(
            card = matchedCard,
            nowMillis = nowMillis,
            leadDays = 3
        )
        val resolvedDueDate = parsed.dueDateMillis
            ?: BillingCalculator.resolveScheduledDueDateMillis(matchedCard, nowMillis)

        val baseSourceLabel = when {
            packageName.contains("gm") || packageName.contains("mail") || packageName.contains("outlook") -> "Email Notification"
            packageName.contains("messaging") || packageName.contains("sms") -> "SMS Notification"
            else -> title.ifBlank { "Bank Notification" }
        }
        val sourceLabel = when {
            inBillGenWindow -> "Bill Gen Window • $baseSourceLabel"
            inDueWindow -> "Due Window • $baseSourceLabel"
            else -> baseSourceLabel
        }

        preferencesRepository.addDetectedAlertDraft(
            DetectedAlertDraft(
                id = UUID.randomUUID().toString(),
                sourceLabel = sourceLabel,
                messageType = ParsedMessageType.BILL_STATEMENT,
                matchedCardId = matchedCard.cardId,
                bankName = matchedCard.bankName,
                lastFourDigits = matchedCard.lastFourDigits,
                amount = amount,
                minimumDue = parsed.minimumDue,
                dueDateMillis = resolvedDueDate,
                billingMonth = parsed.billingMonth,
                paymentApp = null,
                transactionRef = parsed.transactionRef,
                rawSnippet = combined.take(280),
                detectedAtMillis = nowMillis
            )
        )
        logActivity(
            preferencesRepository = preferencesRepository,
            timestampMillis = nowMillis,
            sourceLabel = baseSourceLabel,
            classification = MessageClassification.BILL_STATEMENT,
            matchedCardLabel = cardLabel,
            paymentAppName = null,
            amount = amount,
            reason = "On-device engine (${parsed.confidencePercent}%): Saved 1-tap statement banner on Home"
        )
        return NotificationProcessResult.StatementDraftSaved(card = matchedCard, amount = amount)
    }

    private suspend fun handlePaymentConfirmation(
        card: CreditCardEntity,
        preferredBillId: Long?,
        amount: Double,
        billingMonth: String,
        paymentApp: PaymentApp,
        transactionRef: String,
        paymentStatus: TransactionStatus,
        sourceLabel: String,
        rawSnippet: String,
        autoRecordEnabled: Boolean,
        activeSession: PendingPayNowSession?,
        repository: CardPayRepository,
        preferencesRepository: UserPreferencesRepository,
        nowMillis: Long
    ): NotificationProcessResult {
        if (!autoRecordEnabled) {
            preferencesRepository.addDetectedAlertDraft(
                DetectedAlertDraft(
                    id = UUID.randomUUID().toString(),
                    sourceLabel = sourceLabel,
                    messageType = ParsedMessageType.PAYMENT_CONFIRMATION,
                    matchedCardId = card.cardId,
                    bankName = card.bankName,
                    lastFourDigits = card.lastFourDigits,
                    amount = amount,
                    minimumDue = null,
                    dueDateMillis = null,
                    billingMonth = billingMonth,
                    paymentApp = paymentApp,
                    transactionRef = transactionRef.takeIf { it.isNotBlank() },
                    rawSnippet = rawSnippet,
                    detectedAtMillis = nowMillis
                )
            )
            return NotificationProcessResult.PaymentDraftSaved(card, paymentApp, amount)
        }

        val outcome = repository.recordAutoDetectedPayment(
            cardId = card.cardId,
            preferredBillId = preferredBillId,
            billingMonth = billingMonth,
            amount = amount,
            paymentApp = paymentApp,
            transactionReference = transactionRef,
            paymentStatus = paymentStatus,
            sourceDescription = sourceLabel,
            nowMillis = nowMillis
        )

        return when (outcome) {
            is AutoRecordPaymentOutcome.Recorded -> {
                if (activeSession != null && (activeSession.billId == outcome.updatedBill.billId || matchesSessionCard(activeSession, card))) {
                    preferencesRepository.clearPendingPayNowSession()
                }
                NotificationProcessResult.PaymentAutoRecorded(
                    card = outcome.card,
                    updatedBill = outcome.updatedBill,
                    paymentApp = outcome.paymentApp,
                    amount = outcome.amount,
                    status = outcome.status,
                    wasEnrichedExisting = false,
                    wasSettledFromPending = false
                )
            }
            is AutoRecordPaymentOutcome.SettledPending -> {
                if (activeSession != null && (activeSession.billId == outcome.updatedBill.billId || matchesSessionCard(activeSession, card))) {
                    preferencesRepository.clearPendingPayNowSession()
                }
                NotificationProcessResult.PaymentAutoRecorded(
                    card = outcome.card,
                    updatedBill = outcome.updatedBill,
                    paymentApp = outcome.paymentApp,
                    amount = outcome.amount,
                    status = outcome.status,
                    wasEnrichedExisting = false,
                    wasSettledFromPending = true
                )
            }
            is AutoRecordPaymentOutcome.EnrichedExisting -> {
                if (activeSession != null && (activeSession.billId == outcome.updatedBill.billId || matchesSessionCard(activeSession, card))) {
                    preferencesRepository.clearPendingPayNowSession()
                }
                NotificationProcessResult.PaymentAutoRecorded(
                    card = outcome.card,
                    updatedBill = outcome.updatedBill,
                    paymentApp = outcome.paymentApp,
                    amount = outcome.amount,
                    status = paymentStatus,
                    wasEnrichedExisting = true,
                    wasSettledFromPending = false
                )
            }
            is AutoRecordPaymentOutcome.DuplicateSkipped -> NotificationProcessResult.DuplicatePaymentSkipped
            is AutoRecordPaymentOutcome.Ignored -> NotificationProcessResult.Ignored
        }
    }

    private data class CorrelatedSessionPayment(
        val card: CreditCardEntity,
        val billId: Long,
        val amount: Double,
        val billingMonth: String,
        val paymentApp: PaymentApp,
        val transactionRef: String,
        val paymentStatus: TransactionStatus
    )

    private suspend fun tryCorrelateGatewayWithActiveSession(
        combined: String,
        pkgApp: PaymentApp,
        parsed: ParsedBankMessage?,
        activeSession: PendingPayNowSession?,
        savedCards: List<CreditCardEntity>,
        repository: CardPayRepository,
        nowMillis: Long
    ): CorrelatedSessionPayment? {
        if (activeSession == null) return null
        val lower = combined.lowercase(Locale.US)
        if (lower.contains("otp") || lower.contains("one time password")) return null

        val fromExpectedApp = pkgApp == activeSession.selectedApp
        val mentionsPaymentProgress = lower.contains("paid") ||
            lower.contains("payment successful") ||
            lower.contains("payment completed") ||
            lower.contains("bill paid") ||
            lower.contains("bill payment") ||
            lower.contains("payment received") ||
            lower.contains("processing") ||
            lower.contains("initiated") ||
            lower.contains("submitted") ||
            lower.contains("transaction successful")
        val mentionsPaymentFailure = lower.contains("payment failed") ||
            lower.contains("payment declined") ||
            lower.contains("unsuccessful") ||
            lower.contains("reversed")

        if (!mentionsPaymentProgress && !mentionsPaymentFailure) return null

        val extractedAmount = parsed?.amount
            ?: amountFallbackRegex.find(combined)?.groupValues?.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            ?: return null
        if (extractedAmount <= 0.0) return null

        // Support BOTH full and partial payments from the exact launched payment app!
        // If another gateway app fired, require close amount match to the launched session.
        val plausiblePartialOrFull = extractedAmount <= (activeSession.remainingAmount * 1.10 + 100.0)
        val exactAmountMatch = kotlin.math.abs(extractedAmount - activeSession.remainingAmount) <= 1.0
        if (fromExpectedApp && !plausiblePartialOrFull) return null
        if (!fromExpectedApp && !exactAmountMatch) return null

        val billDetails = repository.getAllBillsWithDetailsOnce()
            .firstOrNull { it.bill.billId == activeSession.billId }
        val card = billDetails?.card
            ?: savedCards.firstOrNull { matchesSessionCard(activeSession, it) }
            ?: return null

        val status = if (mentionsPaymentFailure) {
            TransactionStatus.FAILED
        } else {
            TransactionStatus.PENDING
        }

        return CorrelatedSessionPayment(
            card = card,
            billId = activeSession.billId,
            amount = extractedAmount,
            billingMonth = billDetails?.bill?.billingMonth ?: Formatters.toYearMonth(nowMillis),
            paymentApp = pkgApp,
            transactionRef = parsed?.transactionRef.orEmpty(),
            paymentStatus = status
        )
    }

    private fun resolvePaymentApp(
        pkgApp: PaymentApp?,
        parsedApp: PaymentApp?,
        activeSession: PendingPayNowSession?,
        matchedCard: CreditCardEntity
    ): PaymentApp {
        if (pkgApp != null && pkgApp != PaymentApp.OTHER && pkgApp != PaymentApp.BANK_APP) {
            return pkgApp
        }
        if (parsedApp != null && parsedApp != PaymentApp.OTHER && parsedApp != PaymentApp.BANK_APP) {
            return parsedApp
        }
        if (activeSession != null && matchesSessionCard(activeSession, matchedCard)) {
            return activeSession.selectedApp
        }
        return parsedApp ?: pkgApp ?: PaymentApp.OTHER
    }

    private fun matchesSessionCard(session: PendingPayNowSession, card: CreditCardEntity): Boolean {
        return card.bankName.equals(session.bankName, ignoreCase = true) &&
            card.cardName.equals(session.cardName, ignoreCase = true)
    }

    private fun shouldLogDiagnosticEntry(
        classified: ClassifiedNotification,
        pkgApp: PaymentApp?
    ): Boolean {
        if (classified.classification == MessageClassification.IGNORED_OTP_OR_PROMO) return false
        return classified.classification != MessageClassification.IGNORED_UNCLASSIFIED ||
            classified.detectedBank != null ||
            classified.amount != null ||
            pkgApp != null
    }

    private fun buildOutcomeReason(
        result: NotificationProcessResult,
        fallback: String,
        confidencePercent: Int = 0,
        coverage: PaymentCoverage = PaymentCoverage.NOT_APPLICABLE
    ): String {
        val confPrefix = if (confidencePercent > 0) "[$confidencePercent%] " else ""
        val covSuffix = if (coverage != PaymentCoverage.NOT_APPLICABLE) " • ${coverage.label}" else ""
        return when (result) {
            is NotificationProcessResult.PaymentAutoRecorded -> when {
                result.wasSettledFromPending -> "${confPrefix}Confirmed pending ${result.paymentApp.displayName} payment with bank SMS$covSuffix"
                result.wasEnrichedExisting -> "${confPrefix}Enriched existing payment with ${result.paymentApp.displayName} / UTR"
                result.status == TransactionStatus.PENDING -> "${confPrefix}Recorded as Processing via ${result.paymentApp.displayName}$covSuffix (awaiting bank SMS)"
                result.status == TransactionStatus.FAILED -> "${confPrefix}Logged failed payment via ${result.paymentApp.displayName}"
                else -> "${confPrefix}Auto-recorded confirmed payment via ${result.paymentApp.displayName}$covSuffix"
            }
            is NotificationProcessResult.DuplicatePaymentSkipped -> "Duplicate payment alert skipped"
            is NotificationProcessResult.PaymentDraftSaved -> "${confPrefix}Saved 1-tap review banner (auto-record off)$covSuffix"
            is NotificationProcessResult.StatementDraftSaved -> "${confPrefix}Saved 1-tap bill statement banner"
            is NotificationProcessResult.Ignored -> fallback
        }
    }

    private suspend fun logActivity(
        preferencesRepository: UserPreferencesRepository,
        timestampMillis: Long,
        sourceLabel: String,
        classification: MessageClassification,
        matchedCardLabel: String?,
        paymentAppName: String?,
        amount: Double?,
        reason: String
    ) {
        preferencesRepository.addNotificationActivityEntry(
            NotificationActivityEntry(
                id = UUID.randomUUID().toString(),
                timestampMillis = timestampMillis,
                sourceLabel = sourceLabel.take(48),
                classification = classification,
                matchedCardLabel = matchedCardLabel,
                paymentAppName = paymentAppName,
                amount = amount,
                reason = reason.take(140)
            )
        )
    }

    private fun buildSourceLabel(packageName: String, title: String, app: PaymentApp?): String {
        val pkgLower = packageName.lowercase(Locale.US)
        return when {
            app != null && PaymentApp.fromPackageName(packageName) != null -> app.displayName
            pkgLower.contains("gm") || pkgLower.contains("mail") || pkgLower.contains("outlook") -> "Email Alert"
            pkgLower.contains("messaging") || pkgLower.contains("sms") -> "SMS Alert"
            title.isNotBlank() -> title.take(28)
            else -> "Notification"
        }
    }
}

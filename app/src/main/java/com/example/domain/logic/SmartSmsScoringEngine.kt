package com.example.domain.logic

import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class PaymentCoverage(val label: String) {
    FULL("Full Payment"),
    PARTIAL("Partial Payment"),
    MINIMUM_DUE("Minimum Due Paid"),
    OVERPAYMENT("Full Payment (Excess)"),
    NOT_APPLICABLE("")
}

enum class AmountContextRole {
    TOTAL_DUE,
    MIN_DUE,
    PAYMENT,
    BALANCE_OR_LIMIT,
    DEBIT_OR_SPEND,
    UNLABELED
}

data class ExtractedAmount(
    val value: Double,
    val startIndex: Int,
    val endIndex: Int,
    val role: AmountContextRole,
    val isCreditBalance: Boolean = false
)

data class ExtractedDate(
    val rawToken: String,
    val millis: Long,
    val isDueDate: Boolean,
    val startIndex: Int
)

data class ExtractedSuffix(
    val digits: String,
    val isBankAccount: Boolean,
    val isCreditCard: Boolean,
    val startIndex: Int
)

data class SmartMessageSignals(
    val cleaned: String,
    val lower: String,
    val detectedBank: String?,
    val detectedApp: PaymentApp?,
    val pkgApp: PaymentApp?,
    val isFromThirdPartyGateway: Boolean,
    val amounts: List<ExtractedAmount>,
    val dates: List<ExtractedDate>,
    val suffixes: List<ExtractedSuffix>,
    val utr: String?,
    val hasBankAccountContext: Boolean,
    val hasCreditCardContext: Boolean,
    val hasOfficialCardPaymentReceipt: Boolean,
    val hasExplicitDebitVerb: Boolean
)

/**
 * 100% On-Device, Zero-Internet Smart Financial Message Scoring Engine.
 *
 * Replaces brittle exact-phrase bank templates with a multi-stage local reasoning pipeline:
 * 1. Universal signal extraction (amounts with local context windows, dates, masked 4-digit suffixes,
 *    issuer names/domains, UPI apps, and reference numbers).
 * 2. Weighted probabilistic intent scoring (Bill Statement vs. Bank-Confirmed Payment vs. Gateway
 *    Processing vs. Payment Failed vs. Ignored Bank Account Debit/Credit/Card Spend/OTP).
 * 3. Smart Total Due vs. Minimum Due vs. Payment amount resolution (excluding Available Limit/Balance).
 * 4. Multi-signal open-bill & card ranking (last-4 suffix + bank + billing/due window + open balance)
 *    with automatic Full / Partial / Minimum Due payment coverage inference.
 */
object SmartSmsScoringEngine {

    private val bankDomainHints = listOf(
        "axis.bank.in" to "Axis Bank",
        "axisbk" to "Axis Bank",
        "axisbank" to "Axis Bank",
        "hdfcbk" to "HDFC Bank",
        "hdfcbank" to "HDFC Bank",
        "icicib" to "ICICI Bank",
        "icicibank" to "ICICI Bank",
        "sbicard" to "SBI Card",
        "sbicrd" to "SBI Card",
        "yesbnk" to "YES Bank",
        "yesbank" to "YES Bank",
        "kotak" to "Kotak Mahindra Bank",
        "indusind" to "IndusInd Bank",
        "idfcfirst" to "IDFC FIRST Bank",
        "rblbank" to "RBL Bank",
        "bobcard" to "Bank of Baroda (BOBCARD)",
        "federalbank" to "Federal Bank",
        "aubank" to "AU Small Finance Bank",
        "hsbc" to "HSBC Bank",
        "americanexpress" to "American Express",
        "getonecard" to "OneCard / Co-Branded"
    )

    // Matches any INR / Rs. / ₹ amount (including Axis "INR  Dr. 943.00" or trailing "943.00 Dr.")
    private val currencyAmountRegex = Regex(
        """(?i)(?:(?:dr\.?|cr\.?)\s*)?(?:rs\.?|inr|₹)\s*(?:(?:dr\.?|cr\.?)\s*)?([\d,]+(?:\.\d{1,2})?)(?:\s*(dr\.?|cr\.?))?"""
    )

    // Matches bare amounts immediately following explicit financial labels when bank omits Rs./INR
    private val labeledBareAmountRegex = Regex(
        """(?i)\b(?:total\s*(?:amt|amount)?\s*(?:due)?|min(?:imum)?\s*(?:amt|amount)?\s*(?:due)?|tad|mad|due\s*(?:amt|amount)?|paid|payment\s*(?:of)?|outstanding)\s*[:\-=]\s*(?:dr\.?|cr\.?)?\s*([\d,]+(?:\.\d{1,2})?)\b"""
    )

    private val dateTokenRegex = Regex(
        """\b(\d{1,2}[-/\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-zA-Z]*[-/\s]\d{2,4}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4}|\d{4}-\d{2}-\d{2}|(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-zA-Z]*\s+\d{1,2},?\s+\d{2,4})\b""",
        RegexOption.IGNORE_CASE
    )

    private val suffixRegex = Regex(
        """(?i)(?:ending\s*(?:with|in)?\s*|card\s*(?:no\.?|number)?\s*[:#]?\s*(?:x+|\*+)?|a/?c\.?\s*(?:no\.?|ending)?\s*(?:x+|\*+)?|(?:x{1,4}|\*{1,4}))\s*(\d{4})\b(?!\S*@)"""
    )

    private val bankAccountContextRegex = Regex(
        """(?i)\b(?:a/c|a\.c\.|acct\.?|ac\s*(?:no\.?|ending|\*|x)|savings\s*(?:a/c|account)|current\s*(?:a/c|account)|bank\s*account|salary\s*account|bank\s+a/c)\b"""
    )

    private val bankDebitCueRegex = Regex(
        """(?i)\b(?:debited\s*from|sent\s*(?:rs\.?|inr|₹)|transferred\s*from|withdrawn\s*from|atm\s*withdrawal|paid\s*from\s*(?:your\s*)?(?:a/c|acct|account|bank)|auto[\-\s]?debited|nach\s*debit|ecs\s*debit|upi\s*debit|money\s*sent|fund\s*transfer)\b"""
    )

    private val bankCreditCueRegex = Regex(
        """(?i)\b(?:credited\s*(?:to|in)\s*(?:your\s*)?(?:a/c|acct|ac\b|account|bank|savings)|deposited\s*(?:in|to)|salary\s*credited|received\s*(?:rs\.?|inr|₹)\s*[\d,.]+\s*(?:from|in\s*your\s*(?:a/c|account))|neft\s*cr|imps\s*cr|upi\s*cr|interest\s*credited|refund\s*credited\s*to\s*(?:your\s*)?(?:a/c|account))\b"""
    )

    private val cardSpendCueRegex = Regex(
        """(?i)\b(?:spent\s*(?:rs\.?|inr|₹)?|used\s*(?:for|at)\s*|charged\s*(?:rs\.?|inr|₹)?\s*[\d,.]+\s*on|debited\s*for\s*|purchase\s*(?:of|at)\s*|pos\s*txn|ecom\s*txn|merchant\s*txn|transaction\s*(?:of\s*(?:rs\.?|inr|₹)\s*[\d,.]+\s*)?on\s*your\s*(?:.*?)card|txn\s*of\s*(?:rs\.?|inr|₹))\b"""
    )

    private val statementActionRegex = Regex(
        """(?i)(?:\b(?:statement|stmt|e-statement|estatement)\b.{0,95}\b(?:is\s+|has\s+been\s+)?(?:generated|ready|sent|emailed|dispatched|available|out|dated)\b|\bbill\b.{0,65}\b(?:is\s+|has\s+been\s+)?(?:generated|ready|available|out)\b)"""
    )

    private val utrRegex = Regex(
        """(?i)(?:utr|ref(?:erence)?(?:\s*no\.?|\s*id)?|txn(?:\s*id)?|rrn)\s*[:#\-]?\s*([A-Z0-9]{6,24})"""
    )

    private val balanceOrLimitCueRegex = Regex(
        """(?i)\b(?:avl\.?\s*(?:bal|lmt|limit)|avail(?:able)?\s*(?:bal|balance|lmt|limit|credit)|credit\s*limit|curr(?:ent)?\s*bal|clr\s*bal|rem(?:aining)?\s*lmt|total\s*limit)\b"""
    )

    private val minDueCueRegex = Regex(
        """(?i)\b(?:min(?:imum)?\s*(?:amt|amount)?\s*(?:due|payable|of)?|mad)\b"""
    )

    private val totalDueCueRegex = Regex(
        """(?i)\b(?:total\s*(?:amt|amount)?\s*(?:due|payable|of)?|total\s*bill|statement\s*(?:amt|amount|balance|total)|bill\s*(?:amt|amount)|outstanding\s*(?:amt|amount|bal|balance)?|amt\s*due|amount\s*due|tad|payable\s*(?:amt|amount)?)\b"""
    )

    private val paymentCueRegex = Regex(
        """(?i)\b(?:payment|paid|received|credited|settled|bill\s*pay|towards|thank\s*you)\b"""
    )

    private val dueDateCueRegex = Regex(
        """(?i)\b(?:(?:payment\s*)?due\s*(?:date|by|on)?|pdd|pay\s*(?:by|before)|before|last\s*date)\b"""
    )

    fun analyze(
        text: String,
        savedCards: List<CreditCardEntity>,
        openBills: List<BillWithDetails> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        sourcePackageName: String? = null
    ): ClassifiedNotification {
        val cleaned = text.trim()
        if (cleaned.length < 8) {
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_UNCLASSIFIED,
                parsed = null,
                reason = "Message too short to classify",
                confidencePercent = 0
            )
        }

        val signals = extractSignals(cleaned, sourcePackageName)
        val firstSuffix = signals.suffixes.firstOrNull()?.digits
        val quickAmount = signals.amounts.firstOrNull { it.role != AmountContextRole.BALANCE_OR_LIMIT }?.value

        // Gate 1: OTP / Verification / Promotional alerts
        if (isOtpOrPromo(signals.lower)) {
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_OTP_OR_PROMO,
                parsed = null,
                reason = "OTP, security code, or promotional alert ignored",
                detectedBank = signals.detectedBank,
                detectedApp = signals.detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix,
                confidencePercent = 98
            )
        }

        // Gate 2: Savings / Current Bank Account CREDIT (STRICT — always ignored)
        if (isBankAccountCredit(signals)) {
            val suffixNote = firstSuffix?.let { " (A/C *$it)" }.orEmpty()
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_BANK_ACCOUNT_CREDIT,
                parsed = null,
                reason = "Bank account credit ignored$suffixNote",
                detectedBank = signals.detectedBank,
                detectedApp = signals.detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix,
                confidencePercent = 96
            )
        }

        // Gate 3: Savings / Current Bank Account DEBIT (STRICT — always ignored, even if paying a CC bill)
        if (isBankAccountDebit(signals)) {
            val suffixNote = firstSuffix?.let { " (A/C *$it)" }.orEmpty()
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_BANK_ACCOUNT_DEBIT,
                parsed = null,
                reason = "Bank account debit ignored$suffixNote",
                detectedBank = signals.detectedBank,
                detectedApp = signals.detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix,
                confidencePercent = 96
            )
        }

        // Weighted multi-class scoring across all actionable financial intents
        val billScore = computeBillStatementScore(signals)
        val failedScore = computePaymentFailedScore(signals)
        val gatewayScore = computeGatewayProcessingScore(signals)
        val bankPaymentScore = computeBankPaymentConfirmedScore(signals)
        val spendScore = computeCardSpendScore(signals, billScore)

        // Gate 4: Credit Card Retail Spend / Merchant Purchase (STRICT — always ignored)
        if (spendScore >= 55 && spendScore > billScore && spendScore > bankPaymentScore && spendScore > gatewayScore) {
            val suffixNote = firstSuffix?.let { " (Card *$it)" }.orEmpty()
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_CARD_SPEND,
                parsed = null,
                reason = "Credit card retail spend/debit ignored$suffixNote",
                detectedBank = signals.detectedBank,
                detectedApp = signals.detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix,
                confidencePercent = spendScore.coerceIn(60, 99)
            )
        }

        // Select winning actionable class (NO permissive fallback to BILL_STATEMENT!)
        val (classification, winningScore) = selectWinningClassification(
            billScore = billScore,
            failedScore = failedScore,
            gatewayScore = gatewayScore,
            bankPaymentScore = bankPaymentScore,
            signals = signals
        ) ?: return ClassifiedNotification(
            classification = MessageClassification.IGNORED_UNCLASSIFIED,
            parsed = null,
            reason = "Not a recognized credit card statement or bill payment",
            detectedBank = signals.detectedBank,
            detectedApp = signals.detectedApp,
            amount = quickAmount,
            extractedSuffix = firstSuffix,
            confidencePercent = maxOf(billScore, bankPaymentScore, gatewayScore, failedScore).coerceIn(0, 50)
        )

        val messageType = if (classification == MessageClassification.BILL_STATEMENT) {
            ParsedMessageType.BILL_STATEMENT
        } else {
            ParsedMessageType.PAYMENT_CONFIRMATION
        }

        val paymentStatus = when (classification) {
            MessageClassification.PAYMENT_FAILED -> TransactionStatus.FAILED
            MessageClassification.PAYMENT_GATEWAY_PROCESSING -> TransactionStatus.PENDING
            else -> TransactionStatus.SUCCESSFUL
        }

        // Resolve Total Due / Minimum Due / Payment amount using contextual scoring
        val resolvedAmounts = resolveAmounts(signals, messageType)
        val amount = resolvedAmounts.primaryAmount
        if (amount == null) {
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_UNCLASSIFIED,
                parsed = null,
                reason = "No valid ₹ amount found in ${classification.label.lowercase(Locale.US)}",
                detectedBank = signals.detectedBank,
                detectedApp = signals.detectedApp,
                amount = null,
                extractedSuffix = firstSuffix,
                confidencePercent = 35
            )
        }

        // Rank saved cards AND open bills using suffix + bank + schedule + balance similarity
        val match = rankCardsAndOpenBills(
            signals = signals,
            messageType = messageType,
            amount = amount,
            savedCards = savedCards,
            openBills = openBills,
            nowMillis = nowMillis
        )

        val matchedCard = match.card
        val matchedBill = match.bill
        val matchedSuffix = match.matchedSuffix ?: firstSuffix

        val resolvedDueDate = signals.dates.firstOrNull { it.isDueDate }?.millis
            ?: signals.dates.firstOrNull()?.millis
            ?: matchedCard?.let { BillingCalculator.resolveScheduledDueDateMillis(it, nowMillis) }

        val billingMonth = if (messageType == ParsedMessageType.PAYMENT_CONFIRMATION && matchedBill != null) {
            matchedBill.bill.billingMonth
        } else {
            Formatters.toYearMonth(resolvedDueDate ?: nowMillis)
        }

        // Determine Full vs. Partial vs. Minimum Due coverage against matched open bill
        val (coverage, remainingAfter) = if (messageType == ParsedMessageType.PAYMENT_CONFIRMATION && matchedBill != null) {
            evaluatePaymentCoverage(amount = amount, openBill = matchedBill)
        } else {
            PaymentCoverage.NOT_APPLICABLE to null
        }

        val finalConfidence = computeFinalConfidence(
            baseScore = winningScore,
            matchedCard = matchedCard != null,
            matchedBill = matchedBill != null,
            hasDueDate = resolvedDueDate != null,
            hasMinDue = resolvedAmounts.minimumDue != null,
            messageType = messageType,
            coverage = coverage
        )

        val parsed = ParsedBankMessage(
            rawText = cleaned,
            messageType = messageType,
            classification = classification,
            detectedBank = signals.detectedBank ?: matchedCard?.bankName,
            lastFourDigits = matchedSuffix ?: matchedCard?.lastFourDigits,
            matchedCardId = matchedCard?.cardId,
            matchedBillId = matchedBill?.bill?.billId,
            amount = amount,
            minimumDue = resolvedAmounts.minimumDue,
            dueDateMillis = resolvedDueDate,
            billingMonth = billingMonth,
            detectedPaymentApp = signals.detectedApp,
            transactionRef = signals.utr,
            paymentStatus = paymentStatus,
            confidencePercent = finalConfidence,
            paymentCoverage = coverage,
            remainingAfterPayment = remainingAfter
        )

        val reason = buildExplainableReason(
            classification = classification,
            signals = signals,
            matchedCard = matchedCard,
            matchedBill = matchedBill,
            coverage = coverage,
            remainingAfter = remainingAfter,
            confidence = finalConfidence
        )

        return ClassifiedNotification(
            classification = classification,
            parsed = parsed,
            reason = reason,
            detectedBank = parsed.detectedBank,
            detectedApp = signals.detectedApp,
            amount = amount,
            extractedSuffix = parsed.lastFourDigits,
            confidencePercent = finalConfidence,
            paymentCoverage = coverage,
            matchedBillId = matchedBill?.bill?.billId
        )
    }

    private fun extractSignals(cleaned: String, sourcePackageName: String?): SmartMessageSignals {
        val lower = cleaned.lowercase(Locale.US)
        val upper = cleaned.uppercase(Locale.US)

        val detectedBank = StatementTextParser.detectBankName(upper)
            ?: bankDomainHints.firstOrNull { (hint, _) -> lower.contains(hint) }?.second

        val pkgApp = PaymentApp.fromPackageName(sourcePackageName)
        val isFromThirdPartyGateway = pkgApp != null &&
            pkgApp != PaymentApp.BANK_APP &&
            pkgApp != PaymentApp.OTHER
        val detectedApp = StatementTextParser.detectPaymentApp(cleaned, sourcePackageName)

        // Extract all masked 4-digit suffixes with left-context tagging
        val suffixes = mutableListOf<ExtractedSuffix>()
        val seenDigits = mutableSetOf<String>()
        suffixRegex.findAll(cleaned).forEach { match ->
            val digits = match.groupValues.getOrNull(1) ?: return@forEach
            val leftStart = max(0, match.range.first - 24)
            val leftContext = cleaned.substring(leftStart, match.range.first).lowercase(Locale.US)
            val isAcct = leftContext.contains("a/c") ||
                leftContext.contains("acct") ||
                leftContext.contains("account") ||
                leftContext.contains("savings") ||
                leftContext.contains("current")
            val isCard = leftContext.contains("card") ||
                leftContext.contains("cc ") ||
                leftContext.contains("credit")
            if (seenDigits.add(digits)) {
                suffixes.add(
                    ExtractedSuffix(
                        digits = digits,
                        isBankAccount = isAcct && !isCard,
                        isCreditCard = isCard,
                        startIndex = match.range.first
                    )
                )
            }
        }

        // Extract all currency amounts with surrounding context window tagging
        val amounts = mutableListOf<ExtractedAmount>()
        val usedSpans = mutableListOf<IntRange>()

        fun addAmountCandidate(rawNum: String, start: Int, end: Int, isCr: Boolean) {
            val value = rawNum.replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 } ?: return
            if (usedSpans.any { start <= it.last && end >= it.first }) return
            usedSpans.add(start..end)
            val role = classifyAmountRole(cleaned, start, end)
            amounts.add(
                ExtractedAmount(
                    value = value,
                    startIndex = start,
                    endIndex = end,
                    role = role,
                    isCreditBalance = isCr
                )
            )
        }

        currencyAmountRegex.findAll(cleaned).forEach { m ->
            val rawNum = m.groupValues.getOrNull(1) ?: return@forEach
            val full = m.value.lowercase(Locale.US)
            val isCr = full.contains("cr.") || full.endsWith(" cr") || full.startsWith("cr ")
            addAmountCandidate(rawNum, m.range.first, m.range.last, isCr)
        }

        labeledBareAmountRegex.findAll(cleaned).forEach { m ->
            val rawNum = m.groupValues.getOrNull(1) ?: return@forEach
            val full = m.value.lowercase(Locale.US)
            val isCr = full.contains("cr.") || full.contains(" cr ")
            addAmountCandidate(rawNum, m.range.first, m.range.last, isCr)
        }

        // Extract all dates and tag whether each is near a due-date cue
        val dates = mutableListOf<ExtractedDate>()
        dateTokenRegex.findAll(cleaned).forEach { m ->
            val token = m.groupValues.getOrNull(1) ?: return@forEach
            val millis = StatementTextParser.parseFlexibleDate(token) ?: return@forEach
            val leftStart = max(0, m.range.first - 30)
            val leftWindow = cleaned.substring(leftStart, m.range.first)
            val isDue = dueDateCueRegex.containsMatchIn(leftWindow)
            dates.add(
                ExtractedDate(
                    rawToken = token,
                    millis = millis,
                    isDueDate = isDue,
                    startIndex = m.range.first
                )
            )
        }

        val hasBankAccountContext = bankAccountContextRegex.containsMatchIn(cleaned) ||
            lower.contains("from hdfc bank") ||
            lower.contains("from sbi") ||
            lower.contains("from icici bank") ||
            lower.contains("from axis bank") ||
            lower.contains("from kotak") ||
            lower.contains("from yes bank") ||
            lower.contains("from your account") ||
            lower.contains("from your bank")

        val hasCreditCardContext = lower.contains("credit card") ||
            lower.contains("cc bill") ||
            lower.contains("card bill") ||
            lower.contains("creditcard") ||
            lower.contains("sbi card") ||
            lower.contains("bobcard") ||
            lower.contains("onecard") ||
            Regex("""(?i)\bcard\s*(?:no\.?|number|ending|xx|\*)\s*""").containsMatchIn(cleaned) ||
            suffixes.any { it.isCreditCard }

        val hasOfficialCardPaymentReceipt = !hasBankAccountContext && (
            lower.contains("payment received") ||
                lower.contains("credited to your credit card") ||
                lower.contains("credited to credit card") ||
                lower.contains("credited towards your credit card") ||
                lower.contains("credited to your card") ||
                lower.contains("received towards") ||
                lower.contains("thank you for your payment") ||
                lower.contains("thank you for paying") ||
                lower.contains("payment has been received") ||
                lower.contains("payment has been credited") ||
                (lower.contains("payment") && lower.contains("credited") && hasCreditCardContext) ||
                (lower.contains("payment") && lower.contains("received") && hasCreditCardContext)
            )

        val hasExplicitDebitVerb = lower.contains("debited") ||
            lower.contains("sent ") ||
            lower.contains("withdrawn") ||
            lower.contains("transferred from") ||
            lower.contains("paid from") ||
            lower.contains("atm withdrawal") ||
            lower.contains("auto-debit") ||
            lower.contains("auto debit")

        val utr = utrRegex.find(cleaned)?.groupValues?.getOrNull(1)

        return SmartMessageSignals(
            cleaned = cleaned,
            lower = lower,
            detectedBank = detectedBank,
            detectedApp = detectedApp,
            pkgApp = pkgApp,
            isFromThirdPartyGateway = isFromThirdPartyGateway,
            amounts = amounts.sortedBy { it.startIndex },
            dates = dates.sortedBy { it.startIndex },
            suffixes = suffixes,
            utr = utr,
            hasBankAccountContext = hasBankAccountContext,
            hasCreditCardContext = hasCreditCardContext,
            hasOfficialCardPaymentReceipt = hasOfficialCardPaymentReceipt,
            hasExplicitDebitVerb = hasExplicitDebitVerb
        )
    }

    private fun classifyAmountRole(text: String, start: Int, end: Int): AmountContextRole {
        val leftStart = max(0, start - 36)
        val rightEnd = min(text.length, end + 24)
        val leftWindow = text.substring(leftStart, start)
        val fullWindow = text.substring(leftStart, rightEnd)

        if (balanceOrLimitCueRegex.containsMatchIn(leftWindow)) return AmountContextRole.BALANCE_OR_LIMIT
        if (minDueCueRegex.containsMatchIn(leftWindow)) return AmountContextRole.MIN_DUE
        if (totalDueCueRegex.containsMatchIn(leftWindow)) return AmountContextRole.TOTAL_DUE
        if (cardSpendCueRegex.containsMatchIn(leftWindow) || bankDebitCueRegex.containsMatchIn(leftWindow)) {
            return AmountContextRole.DEBIT_OR_SPEND
        }
        if (paymentCueRegex.containsMatchIn(leftWindow)) return AmountContextRole.PAYMENT
        if (balanceOrLimitCueRegex.containsMatchIn(fullWindow)) return AmountContextRole.BALANCE_OR_LIMIT
        if (minDueCueRegex.containsMatchIn(fullWindow)) return AmountContextRole.MIN_DUE
        if (totalDueCueRegex.containsMatchIn(fullWindow)) return AmountContextRole.TOTAL_DUE
        return AmountContextRole.UNLABELED
    }

    private fun isOtpOrPromo(lower: String): Boolean {
        return lower.contains("otp") ||
            lower.contains("one time password") ||
            lower.contains("verification code") ||
            lower.contains("do not share") ||
            lower.contains("pre-approved") ||
            lower.contains("apply now")
    }

    private fun isBankAccountCredit(signals: SmartMessageSignals): Boolean {
        val lower = signals.lower
        return !signals.isFromThirdPartyGateway &&
            !signals.hasOfficialCardPaymentReceipt &&
            !signals.hasExplicitDebitVerb && (
            bankCreditCueRegex.containsMatchIn(signals.cleaned) ||
                (signals.hasBankAccountContext && (
                    lower.contains("credited") ||
                        lower.contains("deposited") ||
                        lower.contains("received") ||
                        lower.contains("salary")
                    )) ||
                (lower.contains("credited to") && !signals.hasCreditCardContext) ||
                (lower.contains("received from") && !signals.hasCreditCardContext)
            )
    }

    private fun isBankAccountDebit(signals: SmartMessageSignals): Boolean {
        val lower = signals.lower
        return !signals.isFromThirdPartyGateway &&
            !signals.hasOfficialCardPaymentReceipt && (
            (signals.hasBankAccountContext && (
                signals.hasExplicitDebitVerb ||
                    lower.contains("transferred") ||
                    lower.contains("paid ") ||
                    lower.contains("atm") ||
                    lower.contains("ecs") ||
                    lower.contains("nach")
                )) ||
                bankDebitCueRegex.containsMatchIn(signals.cleaned)
            )
    }

    private fun computeBillStatementScore(signals: SmartMessageSignals): Int {
        if (signals.hasBankAccountContext) return 0
        val lower = signals.lower
        var score = 0

        if (statementActionRegex.containsMatchIn(signals.cleaned)) score += 45
        else if (lower.contains("e-statement") || lower.contains("statement") || lower.contains("stmt")) score += 20

        if (signals.hasCreditCardContext) score += 20
        if (signals.detectedBank != null) score += 10

        val nonLimitAmounts = signals.amounts.filter { it.role != AmountContextRole.BALANCE_OR_LIMIT }
        val hasTotalCue = nonLimitAmounts.any { it.role == AmountContextRole.TOTAL_DUE }
        val hasMinCue = nonLimitAmounts.any { it.role == AmountContextRole.MIN_DUE }
        val hasDueDate = signals.dates.any { it.isDueDate }
        val mentionsDue = lower.contains("due") || lower.contains("pay by") || lower.contains("pdd") || lower.contains("outstanding")

        if (hasTotalCue) score += 25
        if (hasMinCue) score += 25
        if (hasDueDate) score += 25
        else if (mentionsDue) score += 10

        // Unseen bank format booster: two distinct bill-like amounts (total & min) + due cue
        if (nonLimitAmounts.size >= 2 && (hasDueDate || mentionsDue) && signals.hasCreditCardContext) {
            score += 20
        }

        // Penalize if clearly a payment receipt or failure
        if (signals.hasOfficialCardPaymentReceipt) score -= 60
        if (lower.contains("payment failed") || lower.contains("declined")) score -= 60
        if (cardSpendCueRegex.containsMatchIn(signals.cleaned) && !hasTotalCue && !hasMinCue && !hasDueDate) {
            score -= 55
        }
        return score.coerceAtLeast(0)
    }

    private fun computeCardSpendScore(signals: SmartMessageSignals, billScore: Int): Int {
        if (signals.hasOfficialCardPaymentReceipt || signals.isFromThirdPartyGateway) return 0
        if (billScore >= 65) return 0
        val lower = signals.lower
        var score = 0
        if (cardSpendCueRegex.containsMatchIn(signals.cleaned)) score += 65
        if (lower.contains("debited") && !lower.contains("bill payment") && !lower.contains("payment received")) score += 55
        if (lower.contains("avl lmt") || lower.contains("available limit") || lower.contains("avl. limit")) score += 20
        if (signals.hasCreditCardContext) score += 10
        return score.coerceAtLeast(0)
    }

    private fun computePaymentFailedScore(signals: SmartMessageSignals): Int {
        val lower = signals.lower
        val hasPayOrBill = lower.contains("payment") || lower.contains("bill") || lower.contains("txn") || lower.contains("transaction")
        val hasFailWord = lower.contains("failed") ||
            lower.contains("declined") ||
            lower.contains("unsuccessful") ||
            lower.contains("could not be processed") ||
            lower.contains("reversed") ||
            lower.contains("bounced")
        if (!hasPayOrBill || !hasFailWord) return 0
        if (!signals.hasCreditCardContext && !signals.isFromThirdPartyGateway && signals.detectedApp == null) return 0
        return 92
    }

    private fun computeGatewayProcessingScore(signals: SmartMessageSignals): Int {
        val lower = signals.lower
        val hasProcessingPhrase = lower.contains("processing") ||
            lower.contains("initiated") ||
            lower.contains("submitted") ||
            lower.contains("in progress") ||
            lower.contains("awaiting confirmation") ||
            lower.contains("will be credited")

        val hasActionVerb = lower.contains("paid") ||
            lower.contains("payment") ||
            lower.contains("bill pay") ||
            lower.contains("successful") ||
            lower.contains("completed") ||
            lower.contains("processed") ||
            hasProcessingPhrase

        var score = 0
        if (signals.isFromThirdPartyGateway && hasActionVerb &&
            (signals.hasCreditCardContext || lower.contains("bill") || lower.contains("card") || signals.detectedBank != null)
        ) {
            score += 82
        } else if (!signals.isFromThirdPartyGateway && hasProcessingPhrase &&
            (signals.hasCreditCardContext || lower.contains("bill payment"))
        ) {
            score += 78
        }
        if (signals.amounts.any { it.role != AmountContextRole.BALANCE_OR_LIMIT }) score += 8
        return score
    }

    private fun computeBankPaymentConfirmedScore(signals: SmartMessageSignals): Int {
        if (signals.isFromThirdPartyGateway) return 0
        val lower = signals.lower
        var score = 0
        if (signals.hasOfficialCardPaymentReceipt) score += 75
        if (signals.hasCreditCardContext && (
                (lower.contains("payment") && (
                    lower.contains("received") ||
                        lower.contains("credited") ||
                        lower.contains("successful") ||
                        lower.contains("completed") ||
                        lower.contains("processed") ||
                        lower.contains("settled") ||
                        lower.contains("adjusted") ||
                        lower.contains("realised") ||
                        lower.contains("realized")
                    )) ||
                    lower.contains("bill paid") ||
                    lower.contains("towards your card") ||
                    lower.contains("towards your credit card")
                )
        ) {
            score += 65
        }
        if (signals.amounts.any { it.role == AmountContextRole.PAYMENT }) score += 12
        if (signals.utr != null) score += 8
        if (signals.detectedBank != null) score += 6
        return score
    }

    private fun selectWinningClassification(
        billScore: Int,
        failedScore: Int,
        gatewayScore: Int,
        bankPaymentScore: Int,
        signals: SmartMessageSignals
    ): Pair<MessageClassification, Int>? {
        if (failedScore >= 75) return MessageClassification.PAYMENT_FAILED to failedScore
        if (gatewayScore >= 75 && gatewayScore >= billScore) {
            return MessageClassification.PAYMENT_GATEWAY_PROCESSING to gatewayScore
        }
        if (bankPaymentScore >= 65 && bankPaymentScore >= billScore) {
            return MessageClassification.PAYMENT_BANK_CONFIRMED to bankPaymentScore
        }
        val hasEntityAnchor = signals.hasCreditCardContext || signals.suffixes.isNotEmpty() || signals.detectedBank != null
        if (billScore >= 55 && hasEntityAnchor) {
            return MessageClassification.BILL_STATEMENT to billScore
        }
        return null
    }

    private data class ResolvedAmounts(
        val primaryAmount: Double?,
        val minimumDue: Double?
    )

    private fun resolveAmounts(
        signals: SmartMessageSignals,
        messageType: ParsedMessageType
    ): ResolvedAmounts {
        val candidates = signals.amounts.filter { it.role != AmountContextRole.BALANCE_OR_LIMIT }
        if (candidates.isEmpty()) return ResolvedAmounts(null, null)

        if (messageType == ParsedMessageType.PAYMENT_CONFIRMATION) {
            val paymentAmt = candidates.firstOrNull { it.role == AmountContextRole.PAYMENT }?.value
                ?: candidates.firstOrNull { it.role != AmountContextRole.MIN_DUE }?.value
                ?: candidates.first().value
            return ResolvedAmounts(primaryAmount = paymentAmt, minimumDue = null)
        }

        // BILL_STATEMENT: resolve Total Due and Minimum Due smartly
        val explicitTotal = candidates.firstOrNull { it.role == AmountContextRole.TOTAL_DUE }
        val explicitMin = candidates.firstOrNull { it.role == AmountContextRole.MIN_DUE && it != explicitTotal }

        if (explicitTotal != null) {
            val inferredMin = explicitMin?.value ?: candidates
                .filter { it != explicitTotal && it.value < explicitTotal.value }
                .minByOrNull { it.value }
                ?.takeIf { candidates.size == 2 }
                ?.value
            return ResolvedAmounts(primaryAmount = explicitTotal.value, minimumDue = inferredMin)
        }

        if (explicitMin != null) {
            val otherLarger = candidates
                .filter { it != explicitMin && it.value >= explicitMin.value }
                .maxByOrNull { it.value }
            return ResolvedAmounts(
                primaryAmount = otherLarger?.value ?: explicitMin.value,
                minimumDue = if (otherLarger != null) explicitMin.value else null
            )
        }

        // Unseen bank format fallback: when 2+ bill amounts exist without recognized labels,
        // larger amount is Total Due and smaller amount is Minimum Due.
        if (candidates.size >= 2) {
            val sortedDesc = candidates.map { it.value }.distinct().sortedDescending()
            val total = sortedDesc.first()
            val minCandidate = sortedDesc.getOrNull(1)?.takeIf { it < total }
            return ResolvedAmounts(primaryAmount = total, minimumDue = minCandidate)
        }

        return ResolvedAmounts(primaryAmount = candidates.first().value, minimumDue = null)
    }

    private data class CardBillMatch(
        val card: CreditCardEntity?,
        val bill: BillWithDetails?,
        val matchedSuffix: String?,
        val score: Int
    )

    /**
     * Multi-signal ranking across saved cards and open bills:
     * - STRICT RULE: If 4-digit suffix(es) appear in the message, ONLY cards matching one of those
     *   suffixes are eligible (never falsely attribute an unrecognized card to another card of the
     *   same bank).
     * - Scores bank match, bill-gen/due window, and open bill balance/minimum-due/pending-payment
     *   alignment so payments automatically pinpoint the exact bill!
     */
    private fun rankCardsAndOpenBills(
        signals: SmartMessageSignals,
        messageType: ParsedMessageType,
        amount: Double,
        savedCards: List<CreditCardEntity>,
        openBills: List<BillWithDetails>,
        nowMillis: Long
    ): CardBillMatch {
        if (savedCards.isEmpty()) return CardBillMatch(null, null, signals.suffixes.firstOrNull()?.digits, 0)

        val cardSuffixes = signals.suffixes.filterNot { it.isBankAccount }.map { it.digits }
            .ifEmpty { signals.suffixes.map { it.digits } }

        val eligibleCards: List<Pair<CreditCardEntity, String?>> = if (cardSuffixes.isNotEmpty()) {
            val exactMatches = savedCards.mapNotNull { card ->
                val matched = cardSuffixes.firstOrNull { it == card.lastFourDigits }
                matched?.let { card to it }
            }
            if (exactMatches.isEmpty()) {
                // Explicit suffix present in SMS did NOT match any saved card -> strict reject!
                return CardBillMatch(null, null, cardSuffixes.first(), 0)
            }
            exactMatches
        } else {
            // No suffix in message: filter by bank if detected, else evaluate all cards for open-bill match
            val bankToken = signals.detectedBank?.substringBefore(" ")?.lowercase(Locale.US)
            val bankFiltered = if (bankToken != null) {
                savedCards.filter { it.bankName.lowercase(Locale.US).contains(bankToken) }
            } else {
                emptyList()
            }
            (bankFiltered.ifEmpty { savedCards }).map { it to null }
        }

        val candidates = mutableListOf<CardBillMatch>()

        for ((card, suffix) in eligibleCards) {
            var cardScore = 0
            if (suffix != null) cardScore += 60
            val bankToken = signals.detectedBank?.substringBefore(" ")?.lowercase(Locale.US)
            val bankMatched = bankToken != null && card.bankName.lowercase(Locale.US).contains(bankToken)
            if (bankMatched) {
                cardScore += 25
            }
            val inBillGenWindow = messageType == ParsedMessageType.BILL_STATEMENT &&
                BillingCalculator.isWithinBillGenWindow(card, nowMillis, leadDays = 2)
            val inDueWindow = messageType == ParsedMessageType.PAYMENT_CONFIRMATION &&
                BillingCalculator.isWithinCardDueWindow(card, nowMillis, leadDays = 5)
            if (inBillGenWindow) cardScore += 15
            if (inDueWindow) cardScore += 12

            val cardBills = openBills.filter { it.card.cardId == card.cardId }
            val unpaidBills = cardBills.filter { it.bill.paymentStatus != BillStatus.PAID && it.bill.remainingAmount > 0.01 }

            if (unpaidBills.isEmpty()) {
                val acceptable = suffix != null ||
                    (bankMatched && (eligibleCards.size == 1 || inBillGenWindow || inDueWindow))
                if (acceptable) {
                    val latestBill = cardBills.maxByOrNull { it.bill.dueDate }
                    candidates.add(CardBillMatch(card, latestBill, suffix, cardScore))
                }
                continue
            }

            for (billDetails in unpaidBills) {
                var billScore = cardScore
                val bill = billDetails.bill
                if (messageType == ParsedMessageType.PAYMENT_CONFIRMATION) {
                    val hasMatchingPending = billDetails.transactions.any { tx ->
                        tx.paymentStatus == TransactionStatus.PENDING &&
                            abs(tx.paymentAmount - amount) <= 1.0 &&
                            abs(nowMillis - tx.paymentDate) <= 72L * 60L * 60L * 1000L
                    }
                    when {
                        hasMatchingPending -> billScore += 40
                        abs(bill.remainingAmount - amount) <= 1.0 -> billScore += 35
                        bill.minimumDue > 0.0 && abs(bill.minimumDue - amount) <= 1.0 -> billScore += 22
                        amount < bill.remainingAmount -> billScore += 15
                    }
                } else {
                    val extractedDue = signals.dates.firstOrNull { it.isDueDate }?.millis ?: signals.dates.firstOrNull()?.millis
                    if (extractedDue != null && bill.billingMonth == Formatters.toYearMonth(extractedDue)) {
                        billScore += 15
                    }
                }

                val acceptable = suffix != null ||
                    bankMatched ||
                    (messageType == ParsedMessageType.PAYMENT_CONFIRMATION && billScore >= 40)

                if (acceptable) {
                    candidates.add(CardBillMatch(card, billDetails, suffix, billScore))
                }
            }
        }

        if (candidates.isEmpty()) {
            return CardBillMatch(null, null, cardSuffixes.firstOrNull(), 0)
        }

        val sorted = candidates.sortedByDescending { it.score }
        val top = sorted.first()
        val runnerUpOtherCard = sorted.firstOrNull { it.card?.cardId != top.card?.cardId }

        // If no 4-digit suffix was present and two different cards tie, refuse to guess
        if (cardSuffixes.isEmpty() && runnerUpOtherCard != null && top.score - runnerUpOtherCard.score < 10) {
            return CardBillMatch(null, null, null, 0)
        }

        return top
    }

    private fun evaluatePaymentCoverage(
        amount: Double,
        openBill: BillWithDetails
    ): Pair<PaymentCoverage, Double> {
        val remaining = openBill.bill.remainingAmount.coerceAtLeast(0.0)
        val after = (remaining - amount).coerceAtLeast(0.0)
        val coverage = when {
            remaining <= 0.01 -> PaymentCoverage.OVERPAYMENT
            amount >= remaining + 1.0 -> PaymentCoverage.OVERPAYMENT
            abs(amount - remaining) <= 1.0 -> PaymentCoverage.FULL
            openBill.bill.minimumDue > 0.0 && abs(amount - openBill.bill.minimumDue) <= 1.0 && amount < remaining - 1.0 ->
                PaymentCoverage.MINIMUM_DUE
            else -> PaymentCoverage.PARTIAL
        }
        return coverage to after
    }

    private fun computeFinalConfidence(
        baseScore: Int,
        matchedCard: Boolean,
        matchedBill: Boolean,
        hasDueDate: Boolean,
        hasMinDue: Boolean,
        messageType: ParsedMessageType,
        coverage: PaymentCoverage
    ): Int {
        var conf = baseScore.coerceIn(55, 86)
        if (matchedCard) conf += 8
        if (matchedBill) conf += 4
        if (messageType == ParsedMessageType.BILL_STATEMENT) {
            if (hasDueDate) conf += 3
            if (hasMinDue) conf += 2
        } else if (coverage == PaymentCoverage.FULL || coverage == PaymentCoverage.MINIMUM_DUE) {
            conf += 4
        }
        return conf.coerceIn(60, 99)
    }

    private fun buildExplainableReason(
        classification: MessageClassification,
        signals: SmartMessageSignals,
        matchedCard: CreditCardEntity?,
        matchedBill: BillWithDetails?,
        coverage: PaymentCoverage,
        remainingAfter: Double?,
        confidence: Int
    ): String {
        val allSuffixes = signals.suffixes.map { it.digits }
        if (matchedCard == null && allSuffixes.isNotEmpty()) {
            return "${classification.label} ($confidence%) for unrecognized card *${allSuffixes.first()} (not matched to saved cards)"
        }
        return when (classification) {
            MessageClassification.BILL_STATEMENT ->
                "On-device engine ($confidence%): Statement for ${matchedCard?.bankName ?: signals.detectedBank ?: "card"}"
            MessageClassification.PAYMENT_GATEWAY_PROCESSING -> {
                val covText = coverageLabelSuffix(coverage, remainingAfter)
                "On-device engine ($confidence%): Gateway processing via ${signals.detectedApp?.displayName ?: "payment app"}$covText"
            }
            MessageClassification.PAYMENT_BANK_CONFIRMED -> {
                val covText = coverageLabelSuffix(coverage, remainingAfter)
                val monthNote = matchedBill?.bill?.billingMonth?.let { " • ${Formatters.formatBillingMonth(it)}" }.orEmpty()
                "On-device engine ($confidence%): Bank-confirmed payment$covText$monthNote"
            }
            MessageClassification.PAYMENT_FAILED ->
                "On-device engine ($confidence%): Failed credit card payment"
            else -> "${classification.label} ($confidence%)"
        }
    }

    private fun coverageLabelSuffix(coverage: PaymentCoverage, remainingAfter: Double?): String {
        return when (coverage) {
            PaymentCoverage.FULL -> " • Full Bill Paid"
            PaymentCoverage.PARTIAL -> remainingAfter?.let { " • Partial (${Formatters.formatInr(it)} left)" } ?: " • Partial Payment"
            PaymentCoverage.MINIMUM_DUE -> remainingAfter?.let { " • Min Due Paid (${Formatters.formatInr(it)} left)" } ?: " • Min Due Paid"
            PaymentCoverage.OVERPAYMENT -> " • Full Bill Paid"
            PaymentCoverage.NOT_APPLICABLE -> ""
        }
    }
}

package com.example.domain.logic

import com.example.data.local.entity.CreditCardEntity
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class ParsedMessageType {
    BILL_STATEMENT,
    PAYMENT_CONFIRMATION
}

enum class MessageClassification(val label: String) {
    BILL_STATEMENT("Bill Statement"),
    PAYMENT_BANK_CONFIRMED("Payment Confirmed"),
    PAYMENT_GATEWAY_PROCESSING("Payment Processing"),
    PAYMENT_FAILED("Payment Failed"),
    IGNORED_BANK_ACCOUNT_DEBIT("Ignored: Account Debit"),
    IGNORED_BANK_ACCOUNT_CREDIT("Ignored: Account Credit"),
    IGNORED_CARD_SPEND("Ignored: Card Spend"),
    IGNORED_OTP_OR_PROMO("Ignored: OTP / Promo"),
    IGNORED_UNCLASSIFIED("Ignored: Unclassified")
}

data class ParsedBankMessage(
    val rawText: String,
    val messageType: ParsedMessageType,
    val classification: MessageClassification = MessageClassification.BILL_STATEMENT,
    val detectedBank: String?,
    val lastFourDigits: String?,
    val matchedCardId: Long?,
    val amount: Double?,
    val minimumDue: Double?,
    val dueDateMillis: Long?,
    val billingMonth: String,
    val detectedPaymentApp: PaymentApp?,
    val transactionRef: String?,
    val paymentStatus: TransactionStatus = TransactionStatus.SUCCESSFUL
)

data class ClassifiedNotification(
    val classification: MessageClassification,
    val parsed: ParsedBankMessage?,
    val reason: String,
    val detectedBank: String? = parsed?.detectedBank,
    val detectedApp: PaymentApp? = parsed?.detectedPaymentApp,
    val amount: Double? = parsed?.amount,
    val extractedSuffix: String? = parsed?.lastFourDigits
)

object StatementTextParser {

    private val bankKeywords = listOf(
        "HDFC" to "HDFC Bank",
        "SBI" to "SBI Card",
        "ICICI" to "ICICI Bank",
        "AXIS" to "Axis Bank",
        "KOTAK" to "Kotak Mahindra Bank",
        "INDUSIND" to "IndusInd Bank",
        "IDFC" to "IDFC FIRST Bank",
        "YES BANK" to "YES Bank",
        "RBL" to "RBL Bank",
        "AMEX" to "American Express",
        "AMERICAN EXPRESS" to "American Express",
        "HSBC" to "HSBC Bank",
        "STANDARD CHARTERED" to "Standard Chartered",
        "AU BANK" to "AU Small Finance Bank",
        "AU SMALL" to "AU Small Finance Bank",
        "FEDERAL" to "Federal Bank",
        "SCAPIA" to "Federal Bank",
        "BOBCARD" to "Bank of Baroda (BOBCARD)",
        "BANK OF BARODA" to "Bank of Baroda (BOBCARD)",
        "PNB" to "Punjab National Bank (PNB)",
        "PUNJAB NATIONAL" to "Punjab National Bank (PNB)",
        "CANARA" to "Canara Bank",
        "UNION BANK" to "Union Bank of India",
        "BANK OF INDIA" to "Bank of India",
        "INDIAN BANK" to "Indian Bank",
        "DBS" to "DBS Bank India",
        "SOUTH INDIAN" to "South Indian Bank",
        "KARUR VYSYA" to "Karur Vysya Bank",
        "KARNATAKA BANK" to "Karnataka Bank",
        "ONECARD" to "OneCard / Co-Branded"
    )

    // Matches masked 4-digit suffixes such as XX4821, x4821, *9876, **4821, ending 4821, card no 4821
    // Excludes masked email addresses such as vo********1234@gmail.com
    private val lastFourRegex = Regex(
        """(?i)(?:ending\s*(?:with|in)?\s*|card\s*(?:no\.?|number)?\s*[:#]?\s*(?:x+|\*+)?|(?:x{1,4}|\*{1,4}))\s*(\d{4})\b(?!\S*@)"""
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

    private val totalDueRegex = Regex(
        """(?i)(?:total\s*(?:amt|amount)?\s*due|total\s*(?:amt|amount)|total\s+of|tad\b|statement\s*(?:amount|balance|total)|total\s*bill|bill\s*(?:amt|amount)\s*(?:of|is)?|amt\s*due)\s*[:\-is]*\s*(?:(?:dr\.?|cr\.?)\s*)?(?:rs\.?|inr|₹)?\s*(?:(?:dr\.?|cr\.?)\s*)?([\d,]+(?:\.\d{1,2})?)"""
    )

    private val paymentAmtRegex = Regex(
        """(?i)(?:payment\s*(?:of)?|received\s*(?:rs\.?|inr|₹)|paid\s*(?:rs\.?|inr|₹)?|credited\s*(?:with)?|bill\s*payment\s*(?:of)?)\s*[:\-is]*\s*(?:(?:dr\.?|cr\.?)\s*)?(?:rs\.?|inr|₹)?\s*(?:(?:dr\.?|cr\.?)\s*)?([\d,]+(?:\.\d{1,2})?)"""
    )

    private val genericCurrencyRegex = Regex(
        """(?i)(?:rs\.?|inr|₹)\s*(?:(?:dr\.?|cr\.?)\s*)?([\d,]+(?:\.\d{1,2})?)"""
    )

    private val minDueRegex = Regex(
        """(?i)(?:min(?:imum)?\s*(?:amt|amount)?\s*due|min(?:imum)?\s*(?:amt|amount)|min(?:imum)?\s+of|mad\b)\s*[:\-is]*\s*(?:(?:dr\.?|cr\.?)\s*)?(?:rs\.?|inr|₹)?\s*(?:(?:dr\.?|cr\.?)\s*)?([\d,]+(?:\.\d{1,2})?)"""
    )

    private val statementGeneratedPhraseRegex = Regex(
        """(?i)(?:\b(?:statement|stmt)\b.{0,90}\b(?:is\s+|has\s+been\s+)?(?:generated|ready|sent|emailed|dispatched|available)\b|\bbill\b.{0,60}\b(?:is\s+|has\s+been\s+)?(?:generated|ready)\b)"""
    )

    private val dueDateRegex = Regex(
        """(?i)(?:(?:payment\s*)?due\s*(?:date|by|on)|pdd\b|pay\s*by|before)\s*[:\-is]*\s*(\d{1,2}[-/\s](?:[a-zA-Z]{3,9}|\d{1,2})[-/\s]\d{2,4}|\d{4}-\d{2}-\d{2})"""
    )

    private val standaloneDateRegex = Regex(
        """\b(\d{1,2}[-/\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-zA-Z]*[-/\s]\d{2,4}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4}|\d{4}-\d{2}-\d{2})\b""",
        RegexOption.IGNORE_CASE
    )

    private val utrRegex = Regex(
        """(?i)(?:utr|ref(?:erence)?(?:\s*no\.?|\s*id)?|txn(?:\s*id)?)\s*[:#\-]?\s*([A-Z0-9]{6,24})"""
    )

    /**
     * Backward-compatible entry point returning an actionable [ParsedBankMessage] for verified
     * credit card bill statements or credit card payment alerts, or null for ignored/non-actionable
     * notifications (such as bank account debits/credits, card spends, OTPs, and promos).
     */
    fun parse(
        text: String,
        savedCards: List<CreditCardEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        sourcePackageName: String? = null
    ): ParsedBankMessage? {
        return classify(
            text = text,
            savedCards = savedCards,
            nowMillis = nowMillis,
            sourcePackageName = sourcePackageName
        ).parsed
    }

    /**
     * Strict multi-class financial notification classifier with ZERO permissive fallback to
     * BILL_STATEMENT. Always distinguishes credit card statements, official bank payment receipts,
     * payment gateway processing alerts, failures, savings/current bank account debits/credits,
     * and retail card spends.
     */
    fun classify(
        text: String,
        savedCards: List<CreditCardEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        sourcePackageName: String? = null
    ): ClassifiedNotification {
        val cleaned = text.trim()
        if (cleaned.length < 8) {
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_UNCLASSIFIED,
                parsed = null,
                reason = "Message too short to classify"
            )
        }

        val lower = cleaned.lowercase(Locale.US)
        val detectedBank = bankKeywords.firstOrNull { (key, _) ->
            cleaned.uppercase(Locale.US).contains(key)
        }?.second
        val pkgApp = PaymentApp.fromPackageName(sourcePackageName)
        val isFromThirdPartyGateway = pkgApp != null &&
            pkgApp != PaymentApp.BANK_APP &&
            pkgApp != PaymentApp.OTHER
        val detectedApp = detectPaymentApp(cleaned, sourcePackageName)

        val allSuffixes = lastFourRegex.findAll(cleaned)
            .mapNotNull { it.groupValues.getOrNull(1) }
            .distinct()
            .toList()
        val firstSuffix = allSuffixes.firstOrNull()
        val quickAmount = parseNumeric(genericCurrencyRegex.find(cleaned)?.groupValues?.getOrNull(1))

        // 1. OTP / Verification / Promotional alerts
        if (lower.contains("otp") ||
            lower.contains("one time password") ||
            lower.contains("verification code") ||
            lower.contains("do not share") ||
            lower.contains("pre-approved") ||
            lower.contains("apply now")
        ) {
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_OTP_OR_PROMO,
                parsed = null,
                reason = "OTP, security code, or promotional alert ignored",
                detectedBank = detectedBank,
                detectedApp = detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix
            )
        }

        val hasBankAccountContext = bankAccountContextRegex.containsMatchIn(cleaned) ||
            lower.contains("from hdfc bank") ||
            lower.contains("from sbi") ||
            lower.contains("from icici bank") ||
            lower.contains("from axis bank") ||
            lower.contains("from kotak") ||
            lower.contains("from your account") ||
            lower.contains("from your bank")

        val hasCreditCardContext = lower.contains("credit card") ||
            lower.contains("cc bill") ||
            lower.contains("card bill") ||
            lower.contains("creditcard") ||
            lower.contains("sbi card") ||
            lower.contains("bobcard") ||
            lower.contains("onecard") ||
            Regex("""(?i)\bcard\s*(?:no\.?|number|ending|xx|\*)\s*""").containsMatchIn(cleaned)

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

        // 2. Savings / Current Bank Account CREDIT (STRICT — always ignored)
        val hasExplicitDebitVerb = lower.contains("debited") ||
            lower.contains("sent ") ||
            lower.contains("withdrawn") ||
            lower.contains("transferred from") ||
            lower.contains("paid from") ||
            lower.contains("atm withdrawal") ||
            lower.contains("auto-debit") ||
            lower.contains("auto debit")

        val isBankAccountCredit = !isFromThirdPartyGateway && !hasOfficialCardPaymentReceipt && !hasExplicitDebitVerb && (
            bankCreditCueRegex.containsMatchIn(cleaned) ||
                (hasBankAccountContext && (
                    lower.contains("credited") ||
                        lower.contains("deposited") ||
                        lower.contains("received") ||
                        lower.contains("salary")
                    )) ||
                (lower.contains("credited to") && !hasCreditCardContext) ||
                (lower.contains("received from") && !hasCreditCardContext)
            )

        if (isBankAccountCredit) {
            val suffixNote = firstSuffix?.let { " (A/C *$it)" }.orEmpty()
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_BANK_ACCOUNT_CREDIT,
                parsed = null,
                reason = "Bank account credit ignored$suffixNote",
                detectedBank = detectedBank,
                detectedApp = detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix
            )
        }

        // 3. Savings / Current Bank Account DEBIT (STRICT — always ignored, even if paying a CC bill)
        val isBankAccountDebit = !isFromThirdPartyGateway && !hasOfficialCardPaymentReceipt && (
            (hasBankAccountContext && (
                hasExplicitDebitVerb ||
                    lower.contains("transferred") ||
                    lower.contains("paid ") ||
                    lower.contains("atm") ||
                    lower.contains("ecs") ||
                    lower.contains("nach")
                )) ||
                bankDebitCueRegex.containsMatchIn(cleaned)
            )

        if (isBankAccountDebit) {
            val suffixNote = firstSuffix?.let { " (A/C *$it)" }.orEmpty()
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_BANK_ACCOUNT_DEBIT,
                parsed = null,
                reason = "Bank account debit ignored$suffixNote",
                detectedBank = detectedBank,
                detectedApp = detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix
            )
        }

        // Strict positive evidence required for a genuine credit card bill statement
        val hasStrictStatementEvidence = !hasBankAccountContext && (
            lower.contains("statement generated") ||
                lower.contains("statement is generated") ||
                lower.contains("statement is ready") ||
                lower.contains("e-statement") ||
                lower.contains("bill generated") ||
                lower.contains("bill is generated") ||
                lower.contains("bill is ready") ||
                statementGeneratedPhraseRegex.containsMatchIn(cleaned) ||
                lower.contains("total amount due") ||
                lower.contains("total amt due") ||
                lower.contains("total due") ||
                lower.contains("minimum amount due") ||
                lower.contains("min amount due") ||
                lower.contains("min amt due") ||
                lower.contains("min due") ||
                lower.contains("statement balance") ||
                ((lower.contains("credit card bill") ||
                    lower.contains("card statement") ||
                    lower.contains("bill amount") ||
                    lower.contains("total amt") ||
                    lower.contains("total amount") ||
                    lower.contains("total of") ||
                    lower.contains("minimum of") ||
                    lower.contains("tad")) &&
                    (lower.contains("due") || lower.contains("pay by") || lower.contains("pdd")))
            )

        // 4. Credit Card Retail Spend / Merchant Purchase (STRICT — always ignored)
        val isCardRetailSpend = !hasStrictStatementEvidence &&
            !hasOfficialCardPaymentReceipt &&
            !isFromThirdPartyGateway &&
            (cardSpendCueRegex.containsMatchIn(cleaned) ||
                (lower.contains("debited") && !lower.contains("bill payment") && !lower.contains("payment received")))

        if (isCardRetailSpend) {
            val suffixNote = firstSuffix?.let { " (Card *$it)" }.orEmpty()
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_CARD_SPEND,
                parsed = null,
                reason = "Credit card retail spend/debit ignored$suffixNote",
                detectedBank = detectedBank,
                detectedApp = detectedApp,
                amount = quickAmount,
                extractedSuffix = firstSuffix
            )
        }

        // 5. Explicit Payment Failed
        val isPaymentFailed = (lower.contains("payment") || lower.contains("bill") || lower.contains("txn") || lower.contains("transaction")) &&
            (lower.contains("failed") ||
                lower.contains("declined") ||
                lower.contains("unsuccessful") ||
                lower.contains("could not be processed") ||
                lower.contains("reversed") ||
                lower.contains("bounced")) &&
            (hasCreditCardContext || isFromThirdPartyGateway || detectedApp != null)

        // 6. Gateway Processing / Initiated / Third-party UPI Bill Payment Alert
        val hasGatewayProcessingPhrase = lower.contains("processing") ||
            lower.contains("initiated") ||
            lower.contains("submitted") ||
            lower.contains("in progress") ||
            lower.contains("awaiting confirmation") ||
            lower.contains("will be credited")

        val hasPaymentActionVerb = lower.contains("paid") ||
            lower.contains("payment") ||
            lower.contains("bill pay") ||
            lower.contains("successful") ||
            lower.contains("completed") ||
            lower.contains("processed") ||
            hasGatewayProcessingPhrase

        val isGatewayProcessingAlert = !hasStrictStatementEvidence && !isPaymentFailed && (
            (isFromThirdPartyGateway && hasPaymentActionVerb && (hasCreditCardContext || lower.contains("bill") || lower.contains("card") || detectedBank != null)) ||
                (!isFromThirdPartyGateway && hasGatewayProcessingPhrase && (hasCreditCardContext || lower.contains("bill payment")))
            )

        // 7. Official Credit Card Bank Payment Confirmation
        val isBankConfirmedPayment = !hasStrictStatementEvidence &&
            !isPaymentFailed &&
            !isGatewayProcessingAlert && (
                hasOfficialCardPaymentReceipt ||
                    (hasCreditCardContext && !isFromThirdPartyGateway && (
                        (lower.contains("payment") &&
                            (lower.contains("received") ||
                                lower.contains("credited") ||
                                lower.contains("successful") ||
                                lower.contains("completed") ||
                                lower.contains("processed") ||
                                lower.contains("settled"))) ||
                            lower.contains("bill paid")
                        ))
                )

        // 8. Determine strict classification — NO fallback to BILL_STATEMENT!
        val classification = when {
            isPaymentFailed -> MessageClassification.PAYMENT_FAILED
            isGatewayProcessingAlert -> MessageClassification.PAYMENT_GATEWAY_PROCESSING
            isBankConfirmedPayment -> MessageClassification.PAYMENT_BANK_CONFIRMED
            hasStrictStatementEvidence && (hasCreditCardContext || allSuffixes.isNotEmpty() || detectedBank != null) ->
                MessageClassification.BILL_STATEMENT
            else -> {
                return ClassifiedNotification(
                    classification = MessageClassification.IGNORED_UNCLASSIFIED,
                    parsed = null,
                    reason = "Not a recognized credit card statement or bill payment",
                    detectedBank = detectedBank,
                    detectedApp = detectedApp,
                    amount = quickAmount,
                    extractedSuffix = firstSuffix
                )
            }
        }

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

        // Strict Card Matching: if 4-digit suffix(es) exist in message, NEVER fall back to bank name on mismatch
        val matchResult = findMatchingCardStrict(
            cards = savedCards,
            extractedSuffixes = allSuffixes,
            detectedBank = detectedBank,
            nowMillis = nowMillis
        )
        val matchedCard = matchResult.card
        val matchedSuffix = matchResult.matchedSuffix ?: firstSuffix

        val amount = if (messageType == ParsedMessageType.PAYMENT_CONFIRMATION) {
            parseNumeric(paymentAmtRegex.find(cleaned)?.groupValues?.getOrNull(1))
                ?: quickAmount
        } else {
            parseNumeric(totalDueRegex.find(cleaned)?.groupValues?.getOrNull(1))
                ?: quickAmount
        }

        if (amount == null) {
            return ClassifiedNotification(
                classification = MessageClassification.IGNORED_UNCLASSIFIED,
                parsed = null,
                reason = "No valid ₹ amount found in ${classification.label.lowercase(Locale.US)}",
                detectedBank = detectedBank ?: matchedCard?.bankName,
                detectedApp = detectedApp,
                amount = null,
                extractedSuffix = matchedSuffix
            )
        }

        val minimumDue = parseNumeric(minDueRegex.find(cleaned)?.groupValues?.getOrNull(1))

        val dateToken = dueDateRegex.find(cleaned)?.groupValues?.getOrNull(1)
            ?: standaloneDateRegex.find(cleaned)?.groupValues?.getOrNull(1)
        val parsedDueDate = dateToken?.let { parseFlexibleDate(it) }
            ?: matchedCard?.let { BillingCalculator.resolveScheduledDueDateMillis(it, nowMillis) }

        val billingMonth = Formatters.toYearMonth(parsedDueDate ?: nowMillis)
        val utr = utrRegex.find(cleaned)?.groupValues?.getOrNull(1)

        val parsed = ParsedBankMessage(
            rawText = cleaned,
            messageType = messageType,
            classification = classification,
            detectedBank = detectedBank ?: matchedCard?.bankName,
            lastFourDigits = matchedSuffix ?: matchedCard?.lastFourDigits,
            matchedCardId = matchedCard?.cardId,
            amount = amount,
            minimumDue = minimumDue,
            dueDateMillis = parsedDueDate,
            billingMonth = billingMonth,
            detectedPaymentApp = detectedApp,
            transactionRef = utr,
            paymentStatus = paymentStatus
        )

        val reason = when {
            matchedCard == null && allSuffixes.isNotEmpty() ->
                "${classification.label} for unrecognized card *${allSuffixes.first()} (not matched to saved cards)"
            classification == MessageClassification.BILL_STATEMENT ->
                "Statement detected for ${matchedCard?.bankName ?: detectedBank ?: "card"}"
            classification == MessageClassification.PAYMENT_GATEWAY_PROCESSING ->
                "Gateway payment processing via ${detectedApp?.displayName ?: "payment app"}"
            classification == MessageClassification.PAYMENT_BANK_CONFIRMED ->
                "Bank-confirmed credit card payment"
            classification == MessageClassification.PAYMENT_FAILED ->
                "Failed credit card payment detected"
            else -> classification.label
        }

        return ClassifiedNotification(
            classification = classification,
            parsed = parsed,
            reason = reason,
            detectedBank = parsed.detectedBank,
            detectedApp = detectedApp,
            amount = amount,
            extractedSuffix = parsed.lastFourDigits
        )
    }

    fun detectPaymentApp(text: String, sourcePackageName: String? = null): PaymentApp? {
        // Priority 1: Exact sending UPI / bill-pay app package name (most accurate)
        val fromPkg = PaymentApp.fromPackageName(sourcePackageName)
        if (fromPkg != null && fromPkg != PaymentApp.BANK_APP && fromPkg != PaymentApp.OTHER) {
            return fromPkg
        }

        // Priority 2: Explicit payment app keyword inside the bank SMS / email / notification text
        val lower = text.lowercase(Locale.US)
        val fromText = when {
            Regex("""\bcred\b""").containsMatchIn(lower) -> PaymentApp.CRED
            lower.contains("cheq") -> PaymentApp.CHEQ
            lower.contains("super.money") || lower.contains("supermoney") -> PaymentApp.SUPER_MONEY
            lower.contains("pop upi") || lower.contains("popclub") -> PaymentApp.POP_UPI
            lower.contains("indmoney") -> PaymentApp.INDMONEY
            lower.contains("phonepe") -> PaymentApp.PHONEPE
            lower.contains("google pay") || lower.contains("gpay") || lower.contains("tez") -> PaymentApp.GOOGLE_PAY
            lower.contains("paytm") -> PaymentApp.PAYTM
            lower.contains("amazon pay") || lower.contains("amazonpay") -> PaymentApp.AMAZON_PAY
            lower.contains("mobikwik") -> PaymentApp.MOBIKWIK
            lower.contains("freecharge") -> PaymentApp.FREECHARGE
            lower.contains("bhim") -> PaymentApp.BHIM
            lower.contains("kiwi") -> PaymentApp.KIWI
            lower.contains("jupiter") -> PaymentApp.JUPITER
            lower.contains("fi money") || lower.contains("epifi") -> PaymentApp.FI_MONEY
            lower.contains("payzapp") -> PaymentApp.HDFC_PAYZAPP
            lower.contains("unipay") -> PaymentApp.SBI_UNIPAY
            lower.contains("imobile") -> PaymentApp.ICICI_IMOBILE
            lower.contains("axis mobile") -> PaymentApp.AXIS_MOBILE
            lower.contains("kotak811") || lower.contains("kotak 811") -> PaymentApp.KOTAK_811
            lower.contains("sbi card app") -> PaymentApp.SBI_CARD
            lower.contains("navi upi") || lower.contains("via navi") -> PaymentApp.NAVI
            lower.contains("netbanking") || lower.contains("mobile banking") || lower.contains("neft") || lower.contains("imps") -> PaymentApp.BANK_APP
            else -> null
        }

        return fromText ?: fromPkg
    }

    private data class CardMatchResult(
        val card: CreditCardEntity?,
        val matchedSuffix: String?
    )

    /**
     * Strict card identity matching:
     * - If the message specifies one or more 4-digit masked suffixes (e.g., XX4821 or *9876),
     *   ONLY match a saved credit card whose lastFourDigits matches one of those suffixes.
     *   If none match, return null (never fall back to an unrelated card from the same bank).
     * - Bank-name fallback is only permitted when NO 4-digit suffix appears in the message.
     */
    private fun findMatchingCardStrict(
        cards: List<CreditCardEntity>,
        extractedSuffixes: List<String>,
        detectedBank: String?,
        nowMillis: Long
    ): CardMatchResult {
        if (extractedSuffixes.isNotEmpty()) {
            for (suffix in extractedSuffixes) {
                val byDigits = cards.firstOrNull { it.lastFourDigits == suffix }
                if (byDigits != null) {
                    return CardMatchResult(card = byDigits, matchedSuffix = suffix)
                }
            }
            // Suffix(es) were explicitly present in the message, and none matched a saved card!
            return CardMatchResult(card = null, matchedSuffix = extractedSuffixes.first())
        }

        if (detectedBank != null) {
            val token = detectedBank.substringBefore(" ").lowercase(Locale.US)
            val bankMatches = cards.filter {
                it.bankName.lowercase(Locale.US).contains(token)
            }
            if (bankMatches.size == 1) {
                return CardMatchResult(card = bankMatches.first(), matchedSuffix = null)
            }
            if (bankMatches.size > 1) {
                val windowMatch = bankMatches.firstOrNull {
                    BillingCalculator.isWithinBillGenWindow(it, nowMillis, leadDays = 1)
                } ?: bankMatches.firstOrNull {
                    BillingCalculator.isWithinCardDueWindow(it, nowMillis, leadDays = 3)
                }
                return CardMatchResult(card = windowMatch, matchedSuffix = null)
            }
        }
        return CardMatchResult(card = null, matchedSuffix = null)
    }

    private fun parseNumeric(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        return raw.replace(",", "").toDoubleOrNull()?.takeIf { it > 0.0 }
    }

    fun parseFlexibleDate(token: String): Long? {
        val normalized = token.trim().replace(Regex("""\s+"""), " ")
        val patterns = listOf(
            "dd-MMM-yyyy",
            "d-MMM-yyyy",
            "dd MMM yyyy",
            "d MMM yyyy",
            "dd MMMM yyyy",
            "d MMMM yyyy",
            "dd-MMMM-yyyy",
            "dd/MM/yyyy",
            "d/M/yyyy",
            "dd-MM-yyyy",
            "d-M-yyyy",
            "dd/MM/yy",
            "dd-MM-yy",
            "dd-MMM-yy",
            "dd MMM yy",
            "yyyy-MM-dd"
        )
        for (pattern in patterns) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val date = sdf.parse(normalized)
                if (date != null) {
                    val cal = Calendar.getInstance().apply { time = date }
                    if (cal.get(Calendar.YEAR) in 2020..2099) {
                        return cal.timeInMillis
                    }
                }
            } catch (_: Exception) {
                // Try next format
            }
        }
        return null
    }
}

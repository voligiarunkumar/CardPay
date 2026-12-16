package com.example.domain.logic

import com.example.data.local.dao.BillWithDetails
import com.example.data.local.entity.CreditCardEntity
import com.example.domain.model.PaymentApp
import com.example.domain.model.TransactionStatus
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
    val matchedBillId: Long? = null,
    val amount: Double?,
    val minimumDue: Double?,
    val dueDateMillis: Long?,
    val billingMonth: String,
    val detectedPaymentApp: PaymentApp?,
    val transactionRef: String?,
    val paymentStatus: TransactionStatus = TransactionStatus.SUCCESSFUL,
    val confidencePercent: Int = 0,
    val paymentCoverage: PaymentCoverage = PaymentCoverage.NOT_APPLICABLE,
    val remainingAfterPayment: Double? = null
)

data class ClassifiedNotification(
    val classification: MessageClassification,
    val parsed: ParsedBankMessage?,
    val reason: String,
    val detectedBank: String? = parsed?.detectedBank,
    val detectedApp: PaymentApp? = parsed?.detectedPaymentApp,
    val amount: Double? = parsed?.amount,
    val extractedSuffix: String? = parsed?.lastFourDigits,
    val confidencePercent: Int = parsed?.confidencePercent ?: 0,
    val paymentCoverage: PaymentCoverage = parsed?.paymentCoverage ?: PaymentCoverage.NOT_APPLICABLE,
    val matchedBillId: Long? = parsed?.matchedBillId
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

    /**
     * Backward-compatible entry point returning an actionable [ParsedBankMessage] via the
     * 100% on-device [SmartSmsScoringEngine], or null for ignored/non-actionable alerts.
     */
    fun parse(
        text: String,
        savedCards: List<CreditCardEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        sourcePackageName: String? = null,
        openBills: List<BillWithDetails> = emptyList()
    ): ParsedBankMessage? {
        return classify(
            text = text,
            savedCards = savedCards,
            nowMillis = nowMillis,
            sourcePackageName = sourcePackageName,
            openBills = openBills
        ).parsed
    }

    /**
     * Multi-class 100% on-device smart financial scoring classifier.
     * Scores Bill Statements, Bank-Confirmed Payments, Gateway Processing alerts, Payment Failures,
     * and strictly filters out savings/current account debits & credits, retail card spends, and OTPs.
     * When [openBills] is supplied, automatically ranks open bills and infers Full vs. Partial vs.
     * Minimum Due payment coverage.
     */
    fun classify(
        text: String,
        savedCards: List<CreditCardEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        sourcePackageName: String? = null,
        openBills: List<BillWithDetails> = emptyList()
    ): ClassifiedNotification {
        return SmartSmsScoringEngine.analyze(
            text = text,
            savedCards = savedCards,
            openBills = openBills,
            nowMillis = nowMillis,
            sourcePackageName = sourcePackageName
        )
    }

    fun detectBankName(upperText: String): String? {
        return bankKeywords.firstOrNull { (key, _) ->
            upperText.contains(key)
        }?.second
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
            "d-MMM-yy",
            "dd MMM yy",
            "d MMM yy",
            "MMM dd, yyyy",
            "MMM d, yyyy",
            "MMM dd yyyy",
            "MMMM dd, yyyy",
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

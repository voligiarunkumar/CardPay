package com.example.domain.logic

import com.example.data.local.entity.CreditCardEntity
import com.example.domain.model.PaymentApp
import com.example.domain.util.Formatters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class ParsedMessageType {
    BILL_STATEMENT,
    PAYMENT_CONFIRMATION
}

data class ParsedBankMessage(
    val rawText: String,
    val messageType: ParsedMessageType,
    val detectedBank: String?,
    val lastFourDigits: String?,
    val matchedCardId: Long?,
    val amount: Double?,
    val minimumDue: Double?,
    val dueDateMillis: Long?,
    val billingMonth: String,
    val detectedPaymentApp: PaymentApp?,
    val transactionRef: String?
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

    private val lastFourRegex = Regex(
        """(?i)(?:ending\s*(?:with|in)?\s*|card\s*(?:no\.?|number)?\s*[:#]?\s*(?:x+|\*+)?|(?:xx|x{2,4}|\*{2,4}))\s*(\d{4})\b"""
    )

    private val totalDueRegex = Regex(
        """(?i)(?:total\s*(?:amt|amount)?\s*due|statement\s*(?:amount|balance|total)|total\s*bill|bill\s*(?:amt|amount)\s*(?:of|is)?|amt\s*due)\s*[:\-is]*\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)"""
    )

    private val paymentAmtRegex = Regex(
        """(?i)(?:payment\s*(?:of)?|received\s*(?:rs\.?|inr|₹)|paid\s*(?:rs\.?|inr|₹)?|credited\s*(?:with)?)\s*[:\-is]*\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)"""
    )

    private val genericCurrencyRegex = Regex(
        """(?i)(?:rs\.?|inr|₹)\s*([\d,]+(?:\.\d{1,2})?)"""
    )

    private val minDueRegex = Regex(
        """(?i)(?:min(?:imum)?\s*(?:amt|amount)?\s*due|mad)\s*[:\-is]*\s*(?:rs\.?|inr|₹)?\s*([\d,]+(?:\.\d{1,2})?)"""
    )

    private val dueDateRegex = Regex(
        """(?i)(?:due\s*(?:date|by|on)|pay\s*by|before)\s*[:\-is]*\s*(\d{1,2}[-/\s](?:[a-zA-Z]{3,9}|\d{1,2})[-/\s]\d{2,4}|\d{4}-\d{2}-\d{2})"""
    )

    private val standaloneDateRegex = Regex(
        """\b(\d{1,2}[-/\s](?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-zA-Z]*[-/\s]\d{2,4}|\d{1,2}[-/]\d{1,2}[-/]\d{2,4}|\d{4}-\d{2}-\d{2})\b""",
        RegexOption.IGNORE_CASE
    )

    private val utrRegex = Regex(
        """(?i)(?:utr|ref(?:erence)?(?:\s*no\.?|\s*id)?|txn(?:\s*id)?)\s*[:#\-]?\s*([A-Z0-9]{6,24})"""
    )

    fun parse(
        text: String,
        savedCards: List<CreditCardEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): ParsedBankMessage? {
        val cleaned = text.trim()
        if (cleaned.length < 8) return null

        val lower = cleaned.lowercase(Locale.US)
        val isPaymentMsg = (lower.contains("payment") &&
            (lower.contains("received") || lower.contains("credited") || lower.contains("thank you for") || lower.contains("paid"))) &&
            !lower.contains("statement generated") &&
            !lower.contains("total amount due") &&
            !lower.contains("min due")

        val messageType = if (isPaymentMsg) {
            ParsedMessageType.PAYMENT_CONFIRMATION
        } else {
            ParsedMessageType.BILL_STATEMENT
        }

        val lastFour = lastFourRegex.find(cleaned)?.groupValues?.getOrNull(1)
        val detectedBank = bankKeywords.firstOrNull { (key, _) ->
            cleaned.uppercase(Locale.US).contains(key)
        }?.second

        val matchedCard = findMatchingCard(savedCards, lastFour, detectedBank, nowMillis)

        val amount = if (messageType == ParsedMessageType.PAYMENT_CONFIRMATION) {
            parseNumeric(paymentAmtRegex.find(cleaned)?.groupValues?.getOrNull(1))
                ?: parseNumeric(genericCurrencyRegex.find(cleaned)?.groupValues?.getOrNull(1))
        } else {
            parseNumeric(totalDueRegex.find(cleaned)?.groupValues?.getOrNull(1))
                ?: parseNumeric(genericCurrencyRegex.find(cleaned)?.groupValues?.getOrNull(1))
        }

        val minimumDue = parseNumeric(minDueRegex.find(cleaned)?.groupValues?.getOrNull(1))

        val dateToken = dueDateRegex.find(cleaned)?.groupValues?.getOrNull(1)
            ?: standaloneDateRegex.find(cleaned)?.groupValues?.getOrNull(1)
        val parsedDueDate = dateToken?.let { parseFlexibleDate(it) }
            ?: matchedCard?.let { BillingCalculator.resolveScheduledDueDateMillis(it, nowMillis) }

        val billingMonth = Formatters.toYearMonth(parsedDueDate ?: nowMillis)

        val detectedApp = when {
            lower.contains("cred") -> PaymentApp.CRED
            lower.contains("cheq") -> PaymentApp.CHEQ
            lower.contains("super.money") || lower.contains("supermoney") -> PaymentApp.SUPER_MONEY
            lower.contains("pop upi") || lower.contains("popclub") -> PaymentApp.POP_UPI
            lower.contains("indmoney") -> PaymentApp.INDMONEY
            lower.contains("phonepe") -> PaymentApp.PHONEPE
            lower.contains("google pay") || lower.contains("gpay") -> PaymentApp.GOOGLE_PAY
            lower.contains("paytm") -> PaymentApp.PAYTM
            lower.contains("amazon pay") -> PaymentApp.AMAZON_PAY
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
            lower.contains("sbi card") -> PaymentApp.SBI_CARD
            lower.contains("navi") -> PaymentApp.NAVI
            lower.contains("netbanking") || lower.contains("mobile banking") -> PaymentApp.BANK_APP
            else -> null
        }

        val utr = utrRegex.find(cleaned)?.groupValues?.getOrNull(1)

        // Ensure there is at least some actionable financial signal
        if (amount == null && lastFour == null && detectedBank == null) {
            return null
        }

        return ParsedBankMessage(
            rawText = cleaned,
            messageType = messageType,
            detectedBank = detectedBank ?: matchedCard?.bankName,
            lastFourDigits = lastFour ?: matchedCard?.lastFourDigits,
            matchedCardId = matchedCard?.cardId,
            amount = amount,
            minimumDue = minimumDue,
            dueDateMillis = parsedDueDate,
            billingMonth = billingMonth,
            detectedPaymentApp = detectedApp,
            transactionRef = utr
        )
    }

    private fun findMatchingCard(
        cards: List<CreditCardEntity>,
        lastFour: String?,
        detectedBank: String?,
        nowMillis: Long
    ): CreditCardEntity? {
        if (lastFour != null) {
            val byDigits = cards.firstOrNull { it.lastFourDigits == lastFour }
            if (byDigits != null) return byDigits
        }
        if (detectedBank != null) {
            val token = detectedBank.substringBefore(" ").lowercase(Locale.US)
            val bankMatches = cards.filter {
                it.bankName.lowercase(Locale.US).contains(token)
            }
            if (bankMatches.isNotEmpty()) {
                return bankMatches.firstOrNull {
                    BillingCalculator.isWithinBillGenWindow(it, nowMillis, leadDays = 1)
                } ?: bankMatches.firstOrNull {
                    BillingCalculator.isWithinCardDueWindow(it, nowMillis, leadDays = 3)
                } ?: bankMatches.first()
            }
        }
        return null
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

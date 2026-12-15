package com.example.domain.logic

import com.example.data.local.entity.CreditCardEntity
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.ReminderMilestone
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

data class TransactionSummaryInput(
    val amount: Double,
    val status: TransactionStatus,
    val paymentApp: PaymentApp,
    val transactionReference: String,
    val paymentDate: Long,
    val createdAt: Long
)

data class BillBalanceResult(
    val paidAmount: Double,
    val remainingAmount: Double,
    val status: BillStatus
)

sealed interface CardValidationResult {
    data object Valid : CardValidationResult
    data class Invalid(val message: String) : CardValidationResult
}

sealed interface PaymentValidationResult {
    data object Valid : PaymentValidationResult
    data class Invalid(val message: String) : PaymentValidationResult
    data class Duplicate(val message: String) : PaymentValidationResult
}

object BillingCalculator {

    private fun roundCurrency(value: Double): Double =
        (value * 100.0).roundToLong() / 100.0

    fun calculateBillBalance(
        totalAmount: Double,
        dueDateMillis: Long,
        transactions: List<TransactionSummaryInput>,
        nowMillis: Long = System.currentTimeMillis()
    ): BillBalanceResult {
        val safeTotal = max(0.0, roundCurrency(totalAmount))
        val successfulPaid = roundCurrency(
            transactions
                .filter { it.status == TransactionStatus.SUCCESSFUL && it.amount > 0.0 }
                .sumOf { it.amount }
        )
        val remaining = roundCurrency(max(0.0, safeTotal - successfulPaid))

        val status = when {
            safeTotal > 0.0 && remaining <= 0.01 -> BillStatus.PAID
            safeTotal == 0.0 -> BillStatus.PAID
            nowMillis > Formatters.endOfDayMillis(dueDateMillis) && remaining > 0.01 -> BillStatus.OVERDUE
            successfulPaid > 0.0 -> BillStatus.PARTIALLY_PAID
            else -> BillStatus.UNPAID
        }

        return BillBalanceResult(
            paidAmount = successfulPaid,
            remainingAmount = if (remaining <= 0.01) 0.0 else remaining,
            status = status
        )
    }

    fun evaluateReminderMilestone(
        status: BillStatus,
        dueDateMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): ReminderMilestone? {
        if (status == BillStatus.PAID) return null
        val days = Formatters.daysUntilDue(dueDateMillis, nowMillis)
        return when {
            days < 0L -> ReminderMilestone.OVERDUE
            days == 0L -> ReminderMilestone.DUE_TODAY
            days == 1L -> ReminderMilestone.ONE_DAY_BEFORE
            days == 3L -> ReminderMilestone.THREE_DAYS_BEFORE
            days == 5L -> ReminderMilestone.FIVE_DAYS_BEFORE
            else -> null
        }
    }

    fun validateDueSchedule(
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?
    ): CardValidationResult = validateMonthlyDaySchedule(
        exactDay = dueDayOfMonth,
        rangeStart = dueDayRangeStart,
        rangeEnd = dueDayRangeEnd,
        label = "Due"
    )

    fun validateBillGenSchedule(
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?
    ): CardValidationResult = validateMonthlyDaySchedule(
        exactDay = billGenDayOfMonth,
        rangeStart = billGenDayRangeStart,
        rangeEnd = billGenDayRangeEnd,
        label = "Bill generation"
    )

    private fun validateMonthlyDaySchedule(
        exactDay: Int?,
        rangeStart: Int?,
        rangeEnd: Int?,
        label: String
    ): CardValidationResult {
        if (exactDay != null && exactDay !in 1..31) {
            return CardValidationResult.Invalid("$label day of month must be between 1 and 31.")
        }
        val hasStart = rangeStart != null
        val hasEnd = rangeEnd != null
        if (hasStart != hasEnd) {
            return CardValidationResult.Invalid("Enter both start and end days for a $label date range.")
        }
        if (rangeStart != null && rangeEnd != null) {
            if (rangeStart !in 1..31 || rangeEnd !in 1..31) {
                return CardValidationResult.Invalid("$label date range days must be between 1 and 31.")
            }
        }
        return CardValidationResult.Valid
    }

    fun isDayInRange(dayOfMonth: Int, startDay: Int, endDay: Int): Boolean {
        val safeDay = dayOfMonth.coerceIn(1, 31)
        val safeStart = startDay.coerceIn(1, 31)
        val safeEnd = endDay.coerceIn(1, 31)
        return if (safeStart <= safeEnd) {
            safeDay in safeStart..safeEnd
        } else {
            safeDay >= safeStart || safeDay <= safeEnd
        }
    }

    fun isWithinBillGenWindow(
        card: CreditCardEntity,
        nowMillis: Long = System.currentTimeMillis(),
        leadDays: Int = 0
    ): Boolean = isWithinCardDueWindow(
        dueDayOfMonth = card.billGenDayOfMonth,
        dueDayRangeStart = card.billGenDayRangeStart,
        dueDayRangeEnd = card.billGenDayRangeEnd,
        nowMillis = nowMillis,
        leadDays = leadDays
    )

    fun isWithinBillGenWindow(
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?,
        nowMillis: Long = System.currentTimeMillis(),
        leadDays: Int = 0
    ): Boolean = isWithinCardDueWindow(
        dueDayOfMonth = billGenDayOfMonth,
        dueDayRangeStart = billGenDayRangeStart,
        dueDayRangeEnd = billGenDayRangeEnd,
        nowMillis = nowMillis,
        leadDays = leadDays
    )

    fun isWithinCardDueWindow(
        card: CreditCardEntity,
        nowMillis: Long = System.currentTimeMillis(),
        leadDays: Int = 0
    ): Boolean = isWithinCardDueWindow(
        dueDayOfMonth = card.dueDayOfMonth,
        dueDayRangeStart = card.dueDayRangeStart,
        dueDayRangeEnd = card.dueDayRangeEnd,
        nowMillis = nowMillis,
        leadDays = leadDays
    )

    fun isWithinCardDueWindow(
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?,
        nowMillis: Long = System.currentTimeMillis(),
        leadDays: Int = 0
    ): Boolean {
        val startDay = dueDayOfMonth ?: dueDayRangeStart ?: return false
        val endDay = dueDayOfMonth ?: dueDayRangeEnd ?: return false
        val safeLead = leadDays.coerceAtLeast(0)
        val todayStart = Formatters.startOfDayMillis(nowMillis)

        for (monthOffset in -1..1) {
            val startCal = Calendar.getInstance().apply {
                timeInMillis = todayStart
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, monthOffset)
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, startDay.coerceIn(1, maxDay))
                add(Calendar.DAY_OF_YEAR, -safeLead)
            }
            val endCal = Calendar.getInstance().apply {
                timeInMillis = todayStart
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, monthOffset + if (endDay < startDay) 1 else 0)
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, endDay.coerceIn(1, maxDay))
            }
            val startMillis = Formatters.startOfDayMillis(startCal.timeInMillis)
            val endMillis = Formatters.endOfDayMillis(endCal.timeInMillis)
            if (nowMillis in startMillis..endMillis) {
                return true
            }
        }
        return false
    }

    fun resolveScheduledBillGenDateMillis(
        card: CreditCardEntity,
        referenceMillis: Long = System.currentTimeMillis()
    ): Long? = resolveScheduledBillGenDateMillis(
        billGenDayOfMonth = card.billGenDayOfMonth,
        billGenDayRangeStart = card.billGenDayRangeStart,
        billGenDayRangeEnd = card.billGenDayRangeEnd,
        referenceMillis = referenceMillis
    )

    fun resolveScheduledBillGenDateMillis(
        billGenDayOfMonth: Int?,
        billGenDayRangeStart: Int?,
        billGenDayRangeEnd: Int?,
        referenceMillis: Long = System.currentTimeMillis()
    ): Long? {
        val targetDay = billGenDayOfMonth ?: billGenDayRangeStart ?: billGenDayRangeEnd ?: return null
        val refStart = Formatters.startOfDayMillis(referenceMillis)
        val candidateCal = Calendar.getInstance().apply {
            timeInMillis = refStart
            set(Calendar.DAY_OF_MONTH, 1)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, maxDay))
        }
        if (candidateCal.timeInMillis > Formatters.endOfDayMillis(referenceMillis) + 5L * 86_400_000L) {
            candidateCal.apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, -1)
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, maxDay))
            }
        }
        return candidateCal.timeInMillis
    }

    fun resolveScheduledDueDateMillis(
        card: CreditCardEntity,
        referenceMillis: Long = System.currentTimeMillis()
    ): Long? = resolveScheduledDueDateMillis(
        dueDayOfMonth = card.dueDayOfMonth,
        dueDayRangeStart = card.dueDayRangeStart,
        dueDayRangeEnd = card.dueDayRangeEnd,
        referenceMillis = referenceMillis
    )

    fun resolveScheduledDueDateMillis(
        dueDayOfMonth: Int?,
        dueDayRangeStart: Int?,
        dueDayRangeEnd: Int?,
        referenceMillis: Long = System.currentTimeMillis()
    ): Long? {
        val targetDay = dueDayOfMonth ?: dueDayRangeEnd ?: dueDayRangeStart ?: return null
        val refStart = Formatters.startOfDayMillis(referenceMillis)
        val candidateCal = Calendar.getInstance().apply {
            timeInMillis = refStart
            set(Calendar.DAY_OF_MONTH, 1)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, maxDay))
        }
        val twelveDaysAgo = refStart - 12L * 24L * 60L * 60L * 1000L
        if (candidateCal.timeInMillis < twelveDaysAgo) {
            candidateCal.apply {
                set(Calendar.DAY_OF_MONTH, 1)
                add(Calendar.MONTH, 1)
                val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
                set(Calendar.DAY_OF_MONTH, targetDay.coerceIn(1, maxDay))
            }
        }
        return candidateCal.timeInMillis
    }

    fun validateCardInput(
        bankName: String,
        cardName: String,
        lastFourDigits: String
    ): CardValidationResult {
        if (bankName.isBlank()) {
            return CardValidationResult.Invalid("Bank name is required.")
        }
        if (cardName.isBlank()) {
            return CardValidationResult.Invalid("Credit card name is required.")
        }
        val trimmedDigits = lastFourDigits.trim()
        if (trimmedDigits.length != 4 || !trimmedDigits.all { it.isDigit() }) {
            return CardValidationResult.Invalid("Enter only the last 4 digits of your card.")
        }
        return CardValidationResult.Valid
    }

    fun validatePaymentAndCheckDuplicate(
        amount: Double,
        paymentApp: PaymentApp,
        transactionReference: String,
        status: TransactionStatus,
        existingTransactions: List<TransactionSummaryInput>,
        nowMillis: Long = System.currentTimeMillis()
    ): PaymentValidationResult {
        if (amount.isNaN() || amount.isInfinite() || amount <= 0.0) {
            return PaymentValidationResult.Invalid("Payment amount must be greater than ₹0.")
        }

        val normalizedRef = transactionReference.trim().uppercase()
        if (status == TransactionStatus.SUCCESSFUL && normalizedRef.isNotEmpty()) {
            val sameRefExists = existingTransactions.any {
                it.status == TransactionStatus.SUCCESSFUL &&
                    it.transactionReference.trim().uppercase() == normalizedRef
            }
            if (sameRefExists) {
                return PaymentValidationResult.Duplicate(
                    "Transaction reference '$transactionReference' is already recorded for this bill."
                )
            }
        }

        // Guard against accidental double-tap submission of identical amount + app within 60 seconds
        if (status == TransactionStatus.SUCCESSFUL) {
            val recentIdentical = existingTransactions.any {
                it.status == TransactionStatus.SUCCESSFUL &&
                    it.paymentApp == paymentApp &&
                    abs(it.amount - amount) < 0.01 &&
                    abs(nowMillis - it.createdAt) < 60_000L
            }
            if (recentIdentical) {
                return PaymentValidationResult.Duplicate(
                    "An identical ${paymentApp.displayName} payment of ${Formatters.formatInr(amount)} was just recorded."
                )
            }
        }

        return PaymentValidationResult.Valid
    }
}

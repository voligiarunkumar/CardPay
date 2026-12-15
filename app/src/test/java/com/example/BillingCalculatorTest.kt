package com.example

import com.example.domain.logic.BillingCalculator
import com.example.domain.logic.CardValidationResult
import com.example.domain.logic.PaymentValidationResult
import com.example.domain.logic.TransactionSummaryInput
import com.example.domain.model.BillStatus
import com.example.domain.model.PaymentApp
import com.example.domain.model.ReminderMilestone
import com.example.domain.model.TransactionStatus
import com.example.domain.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BillingCalculatorTest {

    private val baseDayMillis = 1_797_300_000_000L // Dec 2026 reference
    private val oneDayMillis = 24L * 60L * 60L * 1000L

    @Test
    fun `partial payments across multiple apps compute exact paid and remaining`() {
        val txs = listOf(
            TransactionSummaryInput(10000.0, TransactionStatus.SUCCESSFUL, PaymentApp.CRED, "UTR1", baseDayMillis, baseDayMillis),
            TransactionSummaryInput(5000.0, TransactionStatus.SUCCESSFUL, PaymentApp.GOOGLE_PAY, "UTR2", baseDayMillis, baseDayMillis),
            TransactionSummaryInput(3000.0, TransactionStatus.SUCCESSFUL, PaymentApp.PHONEPE, "UTR3", baseDayMillis, baseDayMillis)
        )
        val result = BillingCalculator.calculateBillBalance(
            totalAmount = 25000.0,
            dueDateMillis = baseDayMillis + 5 * oneDayMillis,
            transactions = txs,
            nowMillis = baseDayMillis
        )
        assertEquals(18000.0, result.paidAmount, 0.01)
        assertEquals(7000.0, result.remainingAmount, 0.01)
        assertEquals(BillStatus.PARTIALLY_PAID, result.status)
    }

    @Test
    fun `failed and pending payments do not reduce remaining balance`() {
        val txs = listOf(
            TransactionSummaryInput(10000.0, TransactionStatus.FAILED, PaymentApp.GOOGLE_PAY, "FAIL1", baseDayMillis, baseDayMillis),
            TransactionSummaryInput(5000.0, TransactionStatus.PENDING, PaymentApp.PAYTM, "PEND1", baseDayMillis, baseDayMillis)
        )
        val result = BillingCalculator.calculateBillBalance(
            totalAmount = 20000.0,
            dueDateMillis = baseDayMillis + 3 * oneDayMillis,
            transactions = txs,
            nowMillis = baseDayMillis
        )
        assertEquals(0.0, result.paidAmount, 0.01)
        assertEquals(20000.0, result.remainingAmount, 0.01)
        assertEquals(BillStatus.UNPAID, result.status)
    }

    @Test
    fun `full payment marks bill as PAID with zero remaining`() {
        val txs = listOf(
            TransactionSummaryInput(10000.0, TransactionStatus.SUCCESSFUL, PaymentApp.PHONEPE, "PP1", baseDayMillis, baseDayMillis),
            TransactionSummaryInput(8000.0, TransactionStatus.SUCCESSFUL, PaymentApp.GOOGLE_PAY, "GP1", baseDayMillis, baseDayMillis)
        )
        val result = BillingCalculator.calculateBillBalance(
            totalAmount = 18000.0,
            dueDateMillis = baseDayMillis + 2 * oneDayMillis,
            transactions = txs,
            nowMillis = baseDayMillis
        )
        assertEquals(18000.0, result.paidAmount, 0.01)
        assertEquals(0.0, result.remainingAmount, 0.01)
        assertEquals(BillStatus.PAID, result.status)
    }

    @Test
    fun `past due date with pending amount marks bill OVERDUE`() {
        val txs = listOf(
            TransactionSummaryInput(5000.0, TransactionStatus.SUCCESSFUL, PaymentApp.PAYTM, "PTM1", baseDayMillis, baseDayMillis)
        )
        val result = BillingCalculator.calculateBillBalance(
            totalAmount = 12000.0,
            dueDateMillis = baseDayMillis - 2 * oneDayMillis,
            transactions = txs,
            nowMillis = baseDayMillis
        )
        assertEquals(7000.0, result.remainingAmount, 0.01)
        assertEquals(BillStatus.OVERDUE, result.status)
    }

    @Test
    fun `duplicate UTR reference is rejected`() {
        val existing = listOf(
            TransactionSummaryInput(10000.0, TransactionStatus.SUCCESSFUL, PaymentApp.CRED, "UTR998877", baseDayMillis, baseDayMillis - 120_000L)
        )
        val check = BillingCalculator.validatePaymentAndCheckDuplicate(
            amount = 5000.0,
            paymentApp = PaymentApp.GOOGLE_PAY,
            transactionReference = "utr998877",
            status = TransactionStatus.SUCCESSFUL,
            existingTransactions = existing,
            nowMillis = baseDayMillis
        )
        assertTrue(check is PaymentValidationResult.Duplicate)
    }

    @Test
    fun `rapid identical submission within 60 seconds is flagged as duplicate`() {
        val existing = listOf(
            TransactionSummaryInput(5000.0, TransactionStatus.SUCCESSFUL, PaymentApp.GOOGLE_PAY, "", baseDayMillis, baseDayMillis - 10_000L)
        )
        val check = BillingCalculator.validatePaymentAndCheckDuplicate(
            amount = 5000.0,
            paymentApp = PaymentApp.GOOGLE_PAY,
            transactionReference = "",
            status = TransactionStatus.SUCCESSFUL,
            existingTransactions = existing,
            nowMillis = baseDayMillis
        )
        assertTrue(check is PaymentValidationResult.Duplicate)
    }

    @Test
    fun `card validation enforces last four digits only`() {
        assertTrue(BillingCalculator.validateCardInput("HDFC Bank", "Regalia", "4821") is CardValidationResult.Valid)
        assertTrue(BillingCalculator.validateCardInput("HDFC Bank", "Regalia", "123") is CardValidationResult.Invalid)
        assertTrue(BillingCalculator.validateCardInput("HDFC Bank", "Regalia", "48a1") is CardValidationResult.Invalid)
    }

    @Test
    fun `reminder milestones trigger at 5d 3d 1d 0d and overdue but never for paid`() {
        val due = Formatters.startOfDayMillis(baseDayMillis) + 5 * oneDayMillis
        assertEquals(
            ReminderMilestone.FIVE_DAYS_BEFORE,
            BillingCalculator.evaluateReminderMilestone(BillStatus.PARTIALLY_PAID, due, Formatters.startOfDayMillis(baseDayMillis))
        )
        assertEquals(
            ReminderMilestone.THREE_DAYS_BEFORE,
            BillingCalculator.evaluateReminderMilestone(BillStatus.UNPAID, due, Formatters.startOfDayMillis(baseDayMillis) + 2 * oneDayMillis)
        )
        assertEquals(
            ReminderMilestone.ONE_DAY_BEFORE,
            BillingCalculator.evaluateReminderMilestone(BillStatus.UNPAID, due, Formatters.startOfDayMillis(baseDayMillis) + 4 * oneDayMillis)
        )
        assertEquals(
            ReminderMilestone.DUE_TODAY,
            BillingCalculator.evaluateReminderMilestone(BillStatus.UNPAID, due, due)
        )
        assertEquals(
            ReminderMilestone.OVERDUE,
            BillingCalculator.evaluateReminderMilestone(BillStatus.OVERDUE, due, due + oneDayMillis)
        )
        assertNull(BillingCalculator.evaluateReminderMilestone(BillStatus.PAID, due, due))
    }

    @Test
    fun `indian rupee formatting uses lakh grouping`() {
        val formatted = Formatters.formatInr(125000.0)
        assertTrue(formatted.contains("1,25,000"))
        assertTrue(formatted.contains("₹"))
    }

    @Test
    fun `due date range matches normal and month-boundary windows accurately`() {
        val dec19 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 19, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dec25 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 25, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val jan2 = java.util.Calendar.getInstance().apply {
            set(2027, java.util.Calendar.JANUARY, 2, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Normal range 18..22
        assertTrue(BillingCalculator.isWithinCardDueWindow(null, 18, 22, dec19, leadDays = 0))
        assertTrue(!BillingCalculator.isWithinCardDueWindow(null, 18, 22, dec25, leadDays = 0))

        // Wrap-around range 28..3 matches Jan 2
        assertTrue(BillingCalculator.isWithinCardDueWindow(null, 28, 3, jan2, leadDays = 0))

        // Exact day 20 with leadDays = 2 matches Dec 19
        assertTrue(BillingCalculator.isWithinCardDueWindow(20, null, null, dec19, leadDays = 2))

        // Formatters
        assertEquals("Due 18th–22nd every month", Formatters.formatCardDueSchedule(null, 18, 22))
        assertEquals("Due 20th every month", Formatters.formatCardDueSchedule(20, null, null))
    }

    @Test
    fun `resolveScheduledDueDateMillis clamps month-end day 31 in shorter months`() {
        val feb10 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.FEBRUARY, 10, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val resolved = BillingCalculator.resolveScheduledDueDateMillis(31, null, null, feb10)!!
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = resolved }
        assertEquals(2026, cal.get(java.util.Calendar.YEAR))
        assertEquals(java.util.Calendar.FEBRUARY, cal.get(java.util.Calendar.MONTH))
        assertEquals(28, cal.get(java.util.Calendar.DAY_OF_MONTH))
    }

    @Test
    fun `bill generation date and range window validation resolution and formatting`() {
        val dec5 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 5, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val dec12 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 12, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val jan2 = java.util.Calendar.getInstance().apply {
            set(2027, java.util.Calendar.JANUARY, 2, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Range 3..7 matches Dec 5, not Dec 12
        assertTrue(BillingCalculator.isWithinBillGenWindow(null, 3, 7, dec5, leadDays = 0))
        assertTrue(!BillingCalculator.isWithinBillGenWindow(null, 3, 7, dec12, leadDays = 0))

        // Wrap-around range 29..3 matches Jan 2
        assertTrue(BillingCalculator.isWithinBillGenWindow(null, 29, 3, jan2, leadDays = 0))

        // Validation rejects incomplete ranges or out-of-bound days
        assertTrue(BillingCalculator.validateBillGenSchedule(2, null, null) is CardValidationResult.Valid)
        assertTrue(BillingCalculator.validateBillGenSchedule(32, null, null) is CardValidationResult.Invalid)
        assertTrue(BillingCalculator.validateBillGenSchedule(null, 5, null) is CardValidationResult.Invalid)

        // Resolve scheduled bill generation date
        val resolved = BillingCalculator.resolveScheduledBillGenDateMillis(null, 3, 7, dec5)!!
        val cal = java.util.Calendar.getInstance().apply { timeInMillis = resolved }
        assertEquals(3, cal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.DECEMBER, cal.get(java.util.Calendar.MONTH))

        // Formatters
        assertEquals("Bill Gen 3rd–7th every month", Formatters.formatCardBillGenSchedule(null, 3, 7))
        assertEquals("Bill Gen 2nd every month", Formatters.formatCardBillGenSchedule(2, null, null))
        assertEquals("3rd–7th monthly", Formatters.formatCardBillGenScheduleShort(null, 3, 7))
    }
}
